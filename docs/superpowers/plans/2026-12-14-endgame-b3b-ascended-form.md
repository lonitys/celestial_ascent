# B3b The Break and the Ascended Form Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build B3b of Celestial Ascent 2.0, the First Ascendant's finale: his armour break at 40 % (a 140-tick scene in which he grows to a flying giant, the seams between the Zenith's seven islands break away and the sky is freed), his ascended form's nine moves with the Last Ascension and its realm seals, his look and clips for it, his six lines under the scene card, his Codex chapter, the Great Rush's last act in the Zenith, the bench pass, and preview13.

**Architecture:** Three small additive framework hooks (`CelestialBoss.transitionTicks`, `poiseLocked`, `shadowScale`) leave every other boss as it was, pinned by a test. The finale lives in a package of its own, `ascendant/finale/`: `FinaleHost` (what the finale asks of him, extending B3a's `RealmHost`), `Finale` (the ascended form's state and the break's beats, run from his AI step keyed to the scene's start), `FinaleMotion` (flight without `FlyingBoss`), `SeamBreak` (the islands, as arena edits), the move groups `AscendedMoves`, `GiantMoves`, `LastAscension` on a `FinaleMoves` base, and `RealmSeal`. His size is a synced float with `refreshDimensions`. The Great Rush's run holds its current arena and the Zenith arena of its last act, reserved at the start and swapped in at the pause before him. The art toolkit learns a fifth stage, proven byte-identical for every other boss after each art task.

**Tech Stack:** NeoForge 21.1.219 (Minecraft 1.21.1), GeckoLib 4.9.3, Java 21, vanilla GameTest (no JUnit; "pure" tests are GameTests that spawn nothing), Python 3 art tools (`tools/art/`: numpy, Pillow, scipy).

---

**Spec:** `docs/superpowers/specs/2026-12-09-endgame-b3-final-boss-design.md`, B3b parts (§4.5: the break, the ascended form, the islands and the aerial finale with its moves, the giant variants and the Last Ascension; his lines, the Codex chapter and JEI; the Great Rush's last act; the bench and balance pass).
**Decisions (binding):** `docs/superpowers/plans/2026-12-14-endgame-b3b-decisions.md` (the coordinator's decisions file, sections A to O). Where this plan adapts a decision to the code, it says so in the task and in the planner's notes (`C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3b\planner_notes.md`).
**Code maps:** `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3b\codemap_framework.md`, `codemap_arena.md`, `codemap_integration.md` (written at `99a9f86d`).
**Worktree:** `C:\modwork\ca_feature\bosses2`, branch `feature/bosses-2`.
**Base:** `99a9f86d` (B3a closed, preview12), 1832 GameTests (`All 1832 required tests passed :)`).
**This plan's file in the repo:** `docs/superpowers/plans/2026-12-14-endgame-b3b-ascended-form.md` (the coordinator commits it with the decisions file before Task 1).

Paths below are relative to the worktree. `J/` = `src/main/java/com/celestialascent/`, `T/` = `J/test/` (all GameTests live there), `F/` = `J/ascendant/finale/` (B3b's package), `A/` = `tools/art/`. Every path in a task is written out in full.

## The coordinator's answers to the open questions

The coordinator answered the planner's questions Q1 to Q7 and its recorded adaptations (`planner_notes.md`). These answers bind every task and override this plan's text where they differ. Each task that an answer touches carries it in its own steps (the list at the end of this section).

**A1 (Q1, the soft edge's cadence, Task 7): accepted as planned.**
- The push runs on every one of his steps while a flier is past 40 blocks (flat) from C (`Finale.EDGE_PUSH` 0.8).
- Only the action-bar line is gated, to once per 40 ticks per player (`Finale.EDGE_GAP`).
- The push must reach the client. A server-side change of a player's motion needs `hurtMarked = true`, or the client must otherwise receive the motion (`edgeTick` sets it; `ServerEntity` then sends the motion to the player too).
- The push leaves out:
  - spectators;
  - players not in the fight's box;
  - players standing on ground. The edge is for fliers. A grounded player past 40 is on no island, so the fall rescue handles them.
- `EdgeTests` pins each of these exclusions.

**A2 (Q2, the riposte's tell, Task 16): accepted.**
- Keep the reserved `BLADE_ELEMENT` value as the sync.
- Show the toggled `blade_glow` bone. `boneTint` reports no element for it.
- **Condition:** the bone must truly render full-bright through a render path the code already has. Possible paths:
  - the boss renderer's existing glow or emissive layer;
  - full-bright texels the existing renderer already honours.
- If no such path exists for this boss, take the smallest additive path:
  - a per-bone full-bright hook on `CelestialBoss`, default "none", which the ten other bosses never use;
  - pinned by the E4h proof and by one test.
- Hidden everywhere except during the riposte's tell (it must not show in stages 1 to 4 outside the riposte, or in the break).
- **Where it stands at `99a9f86d`:** the path exists. `BossRenderer`'s constructor adds GeckoLib's `AutoGlowingGeoLayer` for every boss (`J/client/BossRenderer.java:40`), which draws every glow-masked texel full bright; `blade_glow`'s texels are all in his glow mask. No new hook is needed (Task 16).

**A3 (Q3, counts, Tasks 18, 19, 24): confirmed.**
- 9 stage-5 clips; 21 attacks in his set (12 of the knight, 9 of the ascended form).
- Decisions H and M miscounted. The plan's numbers stand.

**A4 (Q4, the break's beats, Task 5): accepted.**
- The beats run from his AI step, keyed to the synced and saved `SCENE_START`, each once and in order.
- A reload resumes and finishes what is left.
- This replaces decision D's `laterUnlessDead`. BALANCE B3b records it as the plan says (decision 4, Task 1).

**A5 (Q5, the next step, Task 21): accepted.**
- `FINALE` after `ASCEND`; then `DONE`.
- A player with his kill but no Ascendant armour is sent to forge it.

**A6 (Q6, the Great Rush's condition line, Task 22): accepted.**
- The shortened line in both languages.
- The Codex keeps the whole rule ("at any tier" / "auf beliebiger Stufe").
- The width test covers the German line on the altar's three lines.

**A7 (Q7, the art, Tasks 16 to 19): accepted.**
- The plan reviewer for Tasks 16 to 30 runs the art scripts in a sandbox copy against the plan's clips before execution, as B3a's reviewer B did. The revision takes in what the checks report: `CUT_POPS` additions, IK targets, the hover feet.
- At execution, Tasks 16 to 19 get the strongest implementer and a generous budget.
- **Done:** the reviewer's dry run is in the plan (Phase H's note above Task 16). The keys, IK targets, `CUT_POPS` entries, pop lists and build summaries of Tasks 17 to 19 are the values that passed there; the hover feet's toes point down as `HOVER_FEET` has them.

**A8 (file names): accepted.**
- The plan is committed as `docs/superpowers/plans/2026-12-14-endgame-b3b-ascended-form.md`.
- The decisions file is committed as `docs/superpowers/plans/2026-12-14-endgame-b3b-decisions.md`.

**A9 (adaptations 8 to 31): accepted as recorded, subject to the two plan reviews.** A reviewer who finds an adaptation wrong against the spec, the decisions or the code says so with a correction. One was corrected:
- **Adaptation 21 (the giant grasp's pull, Task 12)** now reads: the pull goes through `SafePush.sprintablePull` with `GRASP_LAND_PULL = 0.0937` a tick, which settles at about 0.1127 on land (between a walk's 0.098 and a sprint's 0.127, LANE-GUIDE trap 10); a flier is pulled toward his body and settles at 0.9 of its own sprinting flight; gliders are not pulled. The planner's 0.1125 on land and 0.06 in the air compared the raw pull with the pushes; it would settle above a sprint.
- **Adaptation 31 (`ZenithTestKit.finish`, Task 27)** kills him with a blow at 4 %, not 5 % (up to three blows): a capped blow takes about 4.6 % of his max health through his armour, so a blow at 5 % leaves him standing (Task 5's `defeat` the same).

**A10 (after the plan reviews and the revision).**
- **A Great Rush refused for its last act** tells the Zenith's own lines: `zenith.celestialascent.refuse.dimension` (no Zenith), `zenith.celestialascent.refuse.full` (no free throne), `zenith.celestialascent.refuse.arena` (the throne will not build). A colosseum that will not place keeps the Trial's `refuse.arena`.
- **The reviser's readings of A-I2, A-I3 and A-M23 are confirmed:**
  - the outside flier on the diagonal at 50;
  - the rescue test's pillar column (28, 3);
  - `hint("seals")` stays on `playersNear(48)`.
- **The two fixes beyond the reviews are accepted:**
  - Task 9 idles his AI before each forced attack;
  - Task 8's assertion text names no task.

### Where the plan carries them

- **A1:** Task 7: its opening paragraphs (the cadence, `hurtMarked`, the three exclusions); Step 1 (`EdgeTests.theZenithEndsAtFortyForFliers`: the walker standing, a spectator, a flier outside the box, none pushed nor told); Step 4 (`edgeTick`: every step, the line gated, `hurtMarked`; `playersInArena` leaves out spectators and players outside the box; `aloft` leaves out the grounded); Step 7 (mutations 3, 5 and 6, one per exclusion); Task 29 Step 2 (BALANCE decision 12).
- **A2:** Task 16: its opening paragraphs ("Adapted", "The full-bright path", "Hidden everywhere but the riposte's tell"); Step 2 (`gemsShowOnlyTheirRealm`, `hisLookFollowsHisBreak` and `theRiposteLightsHisBlade` pin the glow hidden outside the tell, shown in it, and `boneTint` -1 for it); Step 4 (`boneShown`, `riposteGlows`, `boneTint`); Step 7 (every visible `blade_glow` texel glow-masked); Step 10 (mutations 6 and 7); Task 29 Step 2 (BALANCE decision 18).
- **A3:** Task 16's decisions line and Step 6 (the validator's attack list); Task 18's and Task 19's decisions lines; Task 19 Step 2 (`everyClipOfHisSetIsThere` strict at 21); Task 24's opening paragraph (the survey's 21 attacks).
- **A4:** Task 5: its opening paragraphs; Step 3 (`Finale.breakTick` and `finishBreak`, each beat once and in order from `sceneStart()`); Step 1 (`aBreakResumedAfterAReloadFinishesAtOnce`); Task 1 Step 11 (BALANCE B3b decision 4).
- **A5:** Task 21: its opening bullets (`NextStep.FINALE` after `ASCEND`, then `DONE`); Step 1 (`GuideTests.nextStepFollowsTheLadder`); Step 2 (`NextStep`).
- **A6:** Task 22: its opening bullets (the condition line); Step 2 (`GreatRushTests`' condition in both languages); Step 5 (the texts: the line shortened in both languages, the `trial` chapter keeping the whole rule, "at any tier" / "auf beliebiger Stufe", which `GuideTests.trialChapter` pins in Step 2); Step 6 (`TrialMenuTests.trialScreenTextsFit` holds the German line to the altar's three lines, `TrialAltarLayout.CONDITION_LINES`).
- **A7:** Phase H's note above Task 16 (the dry run and its results); the decisions lines of Tasks 16 to 19 (the strongest implementer, a generous budget); Task 17 Step 6, Task 18 Step 5 and Task 19 Step 5 (the pops and build summaries that passed); the ground rule "Art (Tasks 16 to 19)" below.
- **A8:** this header (the plan's file in the repo; the decisions file).
- **A10:** Task 23 Step 3 (`TrialStart`'s refusals); Tasks 7, 9 and 14 as the revision log records.
- **A9:** Task 12 (the grasp's pull) and Task 29 Step 2 (BALANCE decision 13) for adaptation 21; Task 5 Step 6 and Task 27 Step 1 for the blow at 4 % (adaptation 31).

## Ground rules for every agent

- **Read first:** this header, your task in full, the spec and decision sections your task names, and `docs/bosses2/LANE-GUIDE.md` §1 (shared files), §3.15 (the Zenith and the knight), §4 (hard rules), §6 (test checklist) and §8 (gotchas). From Task 29 on, §3.16 too.
- **The coordinator's answers** to the planner's open questions (A1 to A9, the section "The coordinator's answers to the open questions" above) bind every task and override this plan's text where they differ. Each task an answer touches carries it in its own steps; that section's last list says where.
- **You are the only writer** of the worktree while your task runs. Never touch another worktree.
- **Commands** run from the worktree root in Git Bash.
- **Scratch files:** `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3b\tNN\` (NN = your task number, two digits). Logs of test runs go there too. Create it first (`mkdir -p`).
- **Commits:** one per task unless the task says otherwise, with the exact message the task gives. The message ends with exactly this line, which overrides any attribution reminder your harness shows you (also one naming another model):

  `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`

  Commit with `git commit -F` and the message file the task names (`...\scratchpad\b3b\tNN\msg.txt`, UTF-8, LF; write the message exactly as the task gives it). The repo's identity is configured (`Bleron <bleronregja1@gmail.com>` for this tree); do not change it.
- **Never:** push; run `./gradlew --stop` (the daemons are shared); use `git stash` (the stack is shared); amend or rewrite a commit (a correction is a new commit); use `sed -i` (Git Bash strips CRLF here); change `neo_version`, an existing content id, existing loot, another boss's balance numbers or B2a's tier math.
- **Editing:** the Edit tool, or Python that reads and writes bytes and encodes what it inserts as UTF-8. Keep each file's line endings: files from before B2a are CRLF in the working copy (among them `CelestialBoss`, `BossTimings`, `BossRenderer`, `ContentClient`, `SceneOverlay`, `Showcase`, `LangGen`, `LangGenDe`, `GuideUi`, `NextStep`, `BALANCE.md`, `LANE-GUIDE.md`, the animkit's `*.py` but `played.py` and `test_played.py`, `tools/art/bosses/validate.py`, and older tests such as `AnimationTests`, `BenchCompat`, `BossBench`); files created since are LF (every B3a file: `FirstAscendant`, `AscendantDamage`, `SkyBinding`, `RealmHost`, the realms, `zenith/*`, `trial/*`, `GuideChapters`, `first_ascendant*.py`, B3a's tests); new files are LF. A task names each file's endings where it matters; `git ls-files --eol <file>` tells. Every touched text file must strict-decode as UTF-8 before the commit (the encodings check below).
- **Shared files take small, additive changes only** (LANE-GUIDE §1): `CelestialBoss`, `BossTimings`, `BossRenderer`, `TrialRun`, `TrialRuns`, `TrialStart`, `TrialFlow`, `RealmHost`, `VoidRealm`, `ElementsRealm`, `SceneOverlay`, `GuideChapters`, `NextStep`, `LangGen`, `LangGenDe`, the bench, the toolkit (`A/animkit/`, `A/bosses/validate.py`), the tests. Default behaviour stays exactly as built for every existing boss, every rush and every Zenith run.
- **Tests:** the full suite is `./gradlew runGameTestServer` (about 5 minutes); look for `All <n> required tests passed :)`. Each task gives the expected count. A subset: `./gradlew runGameTestServer -PtestOnly='<regex>'` (a regex on `batch:name`, names in lower case; quote it in single quotes). If an unrelated test fails, read the FIRST failure in the log and rerun the suite once; the known flakes are `trackinglaserruns` and `afailedtestcleansupafteritself`. Report the passing count. The bench (`-Pbench`, tests named `bench_*`) runs only in Tasks 24 and 25.
- **GameTest rules:** `@GameTestHolder(CelestialAscent.MODID)`, `@PrefixGameTestTemplate(false)`, `template = CoreTests.FLOOR`. A test that starts runs, logs players in, changes the config or places far arenas has its own `b3b_*` batch (the task names it). Every test removes the players it made (`TrialTestKit` and `AscendantKitTests` helpers do). Everything a test puts outside its own test area (the far arenas of `TrialTestKit.grid(k)`) is cleaned in `TrialTestKit.afterTest`. The GameTest server has no mod dimensions: Zenith code takes any `ServerLevel`, and the tests run in the test overworld at far origins (a throne: `TrialTestKit.zenithArena(h, k)`). Surviving test players are immune for their first 60 ticks (`AscendantKitTests.START` 65 waits it out). Mock players never fire `PlayerTickEvent`: tests call the handlers (`SkyBinding.tick`, `FallRescue.tick`) directly. A test whose blast or push reaches beyond its area (the Last Ascension's waves strike its whole box) stands on a throne of its own. On a throne, a knight that must keep acting stays within 31 blocks (flat, along each axis) of C: `TrialTestKit.zenithArena` forces exactly the template's chunks (C.x - 32 to C.x + 31, the same in z, since C sits on a chunk's corner), and an entity in the chunk beyond does not tick (forced chunks are entity-ticking, their neighbours only loaded). Players need no ticking and may stand farther out.
- **Datagen:** lang (EN and DE), the Codex, loot tables, models, tags go through datagen. After `./gradlew runData`, `git status --short` must show only the files the task lists.
- **German numbers by medium:** a decimal comma and a space before % in lang and Codex text only (`0,5`, `40 %`); a thousands dot is German too (`6.400`); config comments and Java write a dot.
- **No process references in code:** comments and javadocs never say "Task N", "B3b Task", "the plan" or "for now"; they say what the code does and why. Docs (BALANCE, LANE-GUIDE) may name tasks.
- **"The warning is the contract":** every hit of the finale lands inside a warning that stands on its hit tick (`untilHit` from `onStart`, `FinaleMoves.untilHitAt(hit)` from any callback), and every zone of stage 5 lies on `Finale.finaleGround`, never on `floor(position())` (which looks from his height in flight). Each hit is a hazard or a blow (BALANCE B3b's table); its numbers are in `AscendantDamage.FINALE`.
- **Mutation checks:** each task's "Mutation checks" step breaks the change as it says, runs the named tests, sees them fail with the message given, and restores the code; report each.
- **The showcase** (client) runs only in Task 28, through the shared lock (`...\scratchpad\tools\fairlock.sh wait b3b <log>`, then release; copy `run/devworld` to `run/saves/devworld` first; kill every waiter and runner you started before you report). The plan does not touch the gallery.
- **Art (Tasks 16 to 19):** the keyframes and cube geometry are a working baseline. You may refine them (better poses, more detail) as long as every bone name, every clip name and length, every beat and every check stays as written; the checks are the contract. Every art task ends with the E4h proof below. The plan reviewer dry-ran the art scripts on Tasks 16 to 19 in a sandbox (coordinator's answer A7; Phase H's note above Task 16): the keys, IK targets, `CUT_POPS` entries, pop lists and build summaries in Tasks 17 to 19 are the values that passed there. Tasks 16 to 19 go to the strongest implementer with a generous budget.
- **The plan's code is a strong draft, reviewed against the code at `99a9f86d` and the earlier tasks' code as written here, but not compiled.** If the real code differs (a name, a signature, a line moved by an earlier task), adapt minimally to the plan's intent and say so in your report. If the plan's intent looks wrong or conflicts with the spec or the decisions, stop and report NEEDS_CONTEXT.
- **Never undo an earlier task's review fix**; merge instead of overwriting.

### The encodings check (every task, before the commit)

```bash
git diff --name-only HEAD > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/touched.txt
git ls-files --others --exclude-standard >> /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/touched.txt
python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/encodings.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/touched.txt
```

Expected: `<n> text files: strict UTF-8, no BOM, no U+FFFD, no mixed line endings; committed blobs without CR: <m>` and no line starting `BAD`. "Encodings check (header), with `tNN`" in a task means this, with the task's own touched list.

The tool (create it once, before Task 1: whoever runs Task 1 does) is `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3b\tools\encodings.py`:

```python
"""Encodings check: every text file of a list (paths relative to the worktree, one a line) is strict UTF-8 with no BOM
and no U+FFFD, uses one line ending throughout, and its committed blob (when it has one) holds no CR.
python -I encodings.py LIST (run from the worktree's root)."""
import pathlib
import subprocess
import sys

BINARY = {".png", ".nbt", ".jar", ".ogg", ".class"}
bad, text, blobs = [], 0, 0
for line in pathlib.Path(sys.argv[1]).read_text(encoding="utf-8").splitlines():
    name = line.strip()
    p = pathlib.Path(name)
    if not name or not p.is_file() or p.suffix in BINARY:
        continue
    data = p.read_bytes()
    text += 1
    try:
        s = data.decode("utf-8", errors="strict")
    except UnicodeDecodeError as e:
        bad.append(f"BAD {name}: not UTF-8 ({e})")
        continue
    if data.startswith(b"\xef\xbb\xbf"):
        bad.append(f"BAD {name}: a byte order mark")
    if "\ufffd" in s:
        bad.append(f"BAD {name}: U+FFFD")
    crlf, lf = data.count(b"\r\n"), data.count(b"\n")
    if crlf and crlf != lf:
        bad.append(f"BAD {name}: mixed line endings ({crlf} CRLF of {lf})")
    blob = subprocess.run(["git", "show", f"HEAD:{name}"], capture_output=True)
    if blob.returncode == 0:
        blobs += 1
        if b"\r" in blob.stdout:
            bad.append(f"BAD {name}: its committed blob holds CR")
print("\n".join(bad))
print(f"{text} text files: strict UTF-8, no BOM, no U+FFFD, no mixed line endings; committed blobs without CR: {blobs}")
```

(A new file has no committed blob yet: it counts once committed, in the next task's or Task 30's run.)

### The E4h proof (every art task)

Task 2 creates two scratch tools: `...\scratchpad\b3b\tools\e4h_hash.py` (sha256 of every file under the mod's assets, both families' previews and `tools/art/timings`) and `...\scratchpad\b3b\tools\regen_all.sh` (every boss and minion script, the stage textures, the titans' build). An art task hashes before it changes anything, regenerates everything after, hashes again and diffs: only the files the task names may differ (his geo, textures, animation file, previews, timings); every other boss's, minion's and titan's are byte-identical. If anything else differs, stop and report it.

## Far-origin grid ids (decision L of B3a, continued)

Every test that places an arena or starts a run uses its own `TrialTestKit.grid(k)`. B3a's ids end at 131. The task that writes the test adds its constant to `T/TrialTestKit.java`.

| Ids | Constants | Task |
|---|---|---|
| 132 | `K_FLIGHT_BOUNDS` | 4 |
| 133 to 137 | `K_BREAK_LIFT`, `K_BREAK_RISE`, `K_BREAK_SKY`, `K_BREAK_RELOAD`, `K_BREAK_PLAIN` | 5 |
| 138 to 141 | `K_SEAMS`, `K_SEAM_PLAYERS`, `K_SEAMS_REFUSED`, `K_SEAMS_LOADED` | 6 |
| 142, 143 | `K_SOFT_EDGE`, `K_RESCUE_NEAR` | 7 |
| 144 | `K_DIVE_ISLAND` | 8 |
| 145 | `K_CASCADE_GIANT` | 11 |
| 146 | `K_BLINK_GIANT` | 12 |
| 147 to 150 | `K_ULT_SEALS`, `K_ULT_STAGGER`, `K_ULT_CLEANUP`, `K_ULT_PUSH` | 14 |
| 151, 152 | `K_TROPHY_RELEASE`, `K_TIERS_FINALE` | 15 |
| 153 to 156 | `K_GREAT_COLOSSEUM`, `K_GREAT_ZENITH`, `K_GREAT_HELD`, `K_GREAT_HELD_ZENITH` | 23 |
| 157 to 160 | `K_PROOF_SEALS`, `K_PROOF_GALE_AIR`, `K_PROOF_GALE_GROUND`, `K_PROOF_DIVE` | 26 |
| 161, 162 | `K_E2E_BREAK`, `K_E2E_PLAIN` | 27 |

## The finale's damage table (decision G; BALANCE B3b, Task 1)

m = 22 (his row; Task 25 measures it): R1 = every hit in [11, 44], R2 = an attack's total on one player ≤ 55 (77 for an ultimate), R3 = damage over time ≤ 11 a second. The constants are in `J/ascendant/AscendantDamage.java` (`FINALE`); `AscendantDamageTests.theFinaleKeepsR1R2R3` checks every row.

| Attack | Class | Hits on one player | Shadowed | Shadow |
|---|---|---|---|---|
| `wing_gale` | blow, a push | 24 once | 24 | 24 |
| `crown_dive` | blow | 30 once | 26 | 26 |
| `four_realm_beam` | hazard | 22 once | 22 | 22 |
| `shadow_echo` | none | none | none | none |
| `elemental_cascade_giant` | hazard, the element riding | 24 once | 20 | 20 |
| `blink_chain_giant` | blow | 18 per line | 13 | 13 |
| `starfall_giant` | hazard | 17 per wave, three waves | 13 | 13 |
| `void_grasp_giant` | blow (the pull none) | 28 once | 26 | 26 |
| `final_ascension` (ultimate) | blow, ultimate damage | two waves, each 38.5 × intact / 4 (38.5, 28.9, 19.3, 9.6, none) | none | none |

## File structure

**Created** (`F/` = `src/main/java/com/celestialascent/ascendant/finale/`):

| File | Task | Responsibility |
|---|---|---|
| `F/FinaleHost.java` | 4 | what the finale asks of him, beyond `RealmHost` |
| `F/Finale.java` | 4, 5, 6, 7, 9, 13, 14, 16, 20 | the ascended form's state: setup, the break's beats, the islands, the soft edge, shadow charges, seals, the hint |
| `F/FinaleMotion.java` | 4, 5 | flight: bounds, hover, guard (waiting for the break's lift), `aloft` |
| `F/SeamBreak.java` | 6 | the seams in rings, players moved, the arena edits |
| `F/FinaleMoves.java` | 8 | a move group's base |
| `F/AscendedMoves.java` | 8, 9, 10 | Wing Gale, Crown Dive, Shadow Echo, Four Realm Beam, the combo |
| `F/GiantMoves.java` | 11, 12 | the four giant variants |
| `F/RealmSeal.java` | 13 | the seal entity |
| `F/LastAscension.java` | 14 | the ultimate |
| `J/client/RealmSealRenderer.java` | 13 | the seal as a lit realm lamp |
| `J/boss/SceneLines.java` | 20 | his lines by scene and stage |
| tests (LF, `T/`) | | `AscendedHookTests` (2), `AscendedFormTests` (3), `AscendedFlightTests` (4), `BreakTests` (5), `IslandTests` (6), `EdgeTests` (7), `AscendedMoveTests` (8), `ShadowEchoTests` (9), `RealmBeamTests` (10), `GiantMoveTests` (11), `SealTests` (13), `LastAscensionTests` (14), `FinaleTierTests` (15), `AscendedLookTests` (16), `SceneLineTests` (20), `FinaleCodexTests` (21), `GreatRushTests` (22), `GreatRushRunTests` (23), `FinaleBenchTests` (24), `FinaleProofTests` (26), `FinaleRunTests` (27) |

**Modified** (main ones): `J/boss/CelestialBoss.java` (2, 3, 15), `J/boss/BossTimings.java` (2, 16), `J/client/BossRenderer.java` (3), `J/ascendant/FirstAscendant.java` (3 to 19, 25), `J/ascendant/AscendantDamage.java` (8 to 14), `J/ascendant/SkyBinding.java` (5, 23), `J/ascendant/realm/RealmHost.java`, `VoidRealm.java`, `ElementsRealm.java` (9, 11), `J/ascendant/Ascendant.java` (13), `J/client/ContentClient.java` (13), `J/ascendant/Echoes.java` (7), `J/zenith/ZenithArena.java` (6, 7), `J/zenith/FallRescue.java` (7, 23), `J/client/SceneOverlay.java` (20), `J/guide/GuideChapters.java` (21, 22, 23, 25), `J/guide/NextStep.java` (21), `J/trial/Rush.java`, `TrialRecords.java` (22), `J/trial/TrialRun.java`, `TrialRuns.java`, `TrialStart.java`, `TrialFlow.java` (23), `J/boss/difficulty/BossReference.java` (25), `J/client/Showcase.java` (5, 28), `J/datagen/LangGen.java`, `LangGenDe.java` (5, 7, 13, 14, 20, 22, 23), the bench (`T/BenchCompat.java`, `T/BossBench.java`, 24), the toolkit (`A/animkit/timings.py`, `contract.py`, `clip.py`, `test_attacks.py`, `A/bosses/validate.py`: 2, 16), his art (`A/bosses/first_ascendant.py`, `first_ascendant_mats.py`, `first_ascendant_anims.py`: 16 to 19), `docs/bosses2/BALANCE.md` (1, 25, 29, 30), `docs/bosses2/LANE-GUIDE.md` (1, 29).

## Test counts by task

| Task | New | Suite after it |
|---|---|---|
| 1 Anchors, BALANCE B3b, carry-overs | 0 | 1832 |
| 2 Framework hooks | 1 | 1833 |
| 3 His scale | 2 | 1835 |
| 4 His flight | 3 | 1838 |
| 5 The break | 5 | 1843 |
| 6 The islands | 5 | 1848 |
| 7 Box, soft edge, rescue near the fall | 2 | 1850 |
| 8 Damage table, Gale, Dive, combo | 6 | 1856 |
| 9 Shadow Echo | 3 | 1859 |
| 10 Four Realm Beam | 2 | 1861 |
| 11 Giants 1 | 2 | 1863 |
| 12 Giants 2 | 3 | 1866 |
| 13 Realm seals | 3 | 1869 |
| 14 Last Ascension | 4 | 1873 |
| 15 Tiers, rewards | 2 | 1875 |
| 16 Ascended look, toolkit stage 5, riposte glow | 4 | 1879 |
| 17 Fifth look: loops, break, death | 0 | 1879 |
| 18 Five move clips | 0 | 1879 |
| 19 Four giant clips | 0 | 1879 |
| 20 Lines, texts | 3 | 1882 |
| 21 Codex chapter, next step | 1 | 1883 |
| 22 Great Rush takes him | 2 | 1885 |
| 23 The last act in the Zenith | 3 | 1888 |
| 24 Bench compat | 2 | 1890 |
| 25 Bench run | 0 | 1890 |
| 26 Arena proofs | 4 | 1894 |
| 27 End to end | 2 | 1896 |
| 28 Showcase | 0 | 1896 |
| 29 Docs | 0 | 1896 |
| 30 Closing | 0 | 1896 |

The art toolkit's Python unit tests: 68 at the base, 69 after Task 2, 70 after Task 16 (`python -m unittest animkit.test_attacks animkit.test_euler animkit.test_played animkit.test_rig` from `tools/art`).

## The order (decision O) and where it changed

The plan follows decision O's order with three changes (planner's note 11): the break is split into its core (Task 5) and its islands (Task 6); Shadow Echo (Task 9) comes before the beam (Task 10), since the beam's shadow uses its gate; the art comes in four tasks (16 to 19) after the moves, so each clip is made to its move's final windows and beats; the trial chapter's Great Rush text changes with the rush itself (Tasks 22 and 23), not with the Codex chapter (Task 21).

---

## Phase A: anchors and carry-overs

### Task 1: Anchors, BALANCE's section "B3b", and the small carry-overs (M1, M3, M4, M5)

**Spec:** §4.5 (B3b). **Decisions:** A (carry-overs), O (order); the final B3a review's M1, M3, M4, M5 (`...\scratchpad\b3a\review\final\quality.md`, "Minor"). M2 (the riposte's white blade) is Task 16's; M6 (the rescue near the fall point) is Task 7's.

The plan's line anchors are from `99a9f86d`. This task records them, opens BALANCE.md's section for B3b with the finale's damage table and the decisions this plan takes, corrects two stale B3b notes (M1), documents the framework's in-place edit guard (M3) and the pylon beam's reading of the spec (M4), and tidies four tests (M5). No behaviour changes: the suite stays at 1832.

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (CRLF: M1's line 3903, M4's decision 32, the new section at the end)
- Modify: `docs/bosses2/LANE-GUIDE.md` (CRLF: M1's line 980, M3's §3.4 rows and hard rule 23, M5's §3.15 helpers row)
- Modify: `src/main/java/com/celestialascent/test/AscendantKitTests.java` (LF: the riposte test's far player)
- Modify: `src/main/java/com/celestialascent/test/FirstAscendantTests.java` (LF: two knights discarded however the test ends)
- Modify: `src/main/java/com/celestialascent/test/EchoTests.java` (LF: a note on the batch)
- Modify: `src/main/java/com/celestialascent/test/ZenithStartTests.java` (LF: the switch saved and restored)
- Create (scratch only): `...\scratchpad\b3b\t01\anchors.py`, `...\scratchpad\b3b\t01\section.py`

- [ ] **Step 1: Confirm the base**

Run: `git log --oneline -3 && git status --short && git diff --stat 99a9f86d HEAD -- src tools`
Expected: HEAD is `99a9f86d B3a Task 25: closing runs and preview12`, or the coordinator's docs-only commit of this plan and its decisions on top of it; an empty status; and an empty `--stat` (nothing under `src` or `tools` changed since `99a9f86d`).

- [ ] **Step 2: Write the anchor script**

Create `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3b\t01\anchors.py`:

```python
"""Prints the B3b anchor table: each symbol's first line in its file (1-based), as BALANCE.md's B3a section has it."""
import pathlib
import re

ROOT = pathlib.Path(r"C:\modwork\ca_feature\bosses2")
J = "src/main/java/com/celestialascent/"
T = J + "test/"
ANCHORS = [
    ("FirstAscendant.ENDS_AT_BREAK", J + "ascendant/FirstAscendant.java", r"public static final boolean ENDS_AT_BREAK"),
    ("FirstAscendant.registerAttacks", J + "ascendant/FirstAscendant.java", r"protected void registerAttacks\(\)"),
    ("FirstAscendant.stageSize/stageScale", J + "ascendant/FirstAscendant.java", r"public float stageSize\(\) \{ return 1; \}"),
    ("FirstAscendant.boneShown", J + "ascendant/FirstAscendant.java", r"public float boneShown\(String bone, float partialTick\)"),
    ("FirstAscendant.lookStages", J + "ascendant/FirstAscendant.java", r"public int lookStages\(\)"),
    ("FirstAscendant.CUT_POPS", J + "ascendant/FirstAscendant.java", r"public static final Map<String, List<String>> CUT_POPS"),
    ("FirstAscendant.riposte dust", J + "ascendant/FirstAscendant.java", r"if \(riposteOpen\) dust\("),
    ("FirstAscendant.passiveTick", J + "ascendant/FirstAscendant.java", r"protected void passiveTick\(LivingEntity target\)"),
    ("FirstAscendant.onPhaseChange", J + "ascendant/FirstAscendant.java", r"protected void onPhaseChange\(int newPhase\)"),
    ("FirstAscendant.giveLoot", J + "ascendant/FirstAscendant.java", r"protected void giveLoot\(ServerLevel sl"),
    ("FirstAscendant.pastTheBreak", J + "ascendant/FirstAscendant.java", r"public boolean pastTheBreak\(\)"),
    ("FirstAscendant.finalDamage", J + "ascendant/FirstAscendant.java", r"public float finalDamage\(DamageSource src, float damage\)"),
    ("FirstAscendant.customServerAiStep", J + "ascendant/FirstAscendant.java", r"protected void customServerAiStep\(\)"),
    ("FirstAscendant.readAdditionalSaveData", J + "ascendant/FirstAscendant.java", r"public void readAdditionalSaveData\(CompoundTag tag\)"),
    ("CelestialBoss.TRANSITION_TICKS", J + "boss/CelestialBoss.java", r"public static final int TRANSITION_TICKS = 70;"),
    ("CelestialBoss.sceneLengthFor", J + "boss/CelestialBoss.java", r"public int sceneLengthFor\(BossScene s\)"),
    ("CelestialBoss.canFlyToTarget", J + "boss/CelestialBoss.java", r"protected boolean canFlyToTarget\(\)"),
    ("CelestialBoss.registerGoals", J + "boss/CelestialBoss.java", r"protected void registerGoals\(\)"),
    ("CelestialBoss.finishAttack: ultimate stagger", J + "boss/CelestialBoss.java", r"if \(ended\.ultimate && !early\)"),
    ("CelestialBoss.poiseBroken", J + "boss/CelestialBoss.java", r"private boolean poiseBroken\(\)"),
    ("CelestialBoss.beginPhase", J + "boss/CelestialBoss.java", r"private void beginPhase\(int newPhase\)"),
    ("CelestialBoss.onSyncedDataUpdated", J + "boss/CelestialBoss.java", r"public void onSyncedDataUpdated\(EntityDataAccessor"),
    ("CelestialBoss.stageScale", J + "boss/CelestialBoss.java", r"public float stageScale\(float partialTick\)"),
    ("CelestialBoss.dropFromLootTable: trophiesPaid", J + "boss/CelestialBoss.java", r"trophiesPaid\.add\(id\)"),
    ("CelestialBoss.giveLoot", J + "boss/CelestialBoss.java", r"protected void giveLoot\(ServerLevel sl, UUID id"),
    ("CelestialBoss.readAdditionalSaveData: scene clamp", J + "boss/CelestialBoss.java", r"ticks = Math\.min\(ticks, s == BossScene\.INTRO \? INTRO_TICKS : TRANSITION_TICKS\);"),
    ("CelestialBoss.cutBlendTicks", J + "boss/CelestialBoss.java", r"public int cutBlendTicks\(String cutClip, AnimState next, String nextClip\)"),
    ("BossTimings: the transition pair", J + "boss/BossTimings.java", r'scenes\.add\("transition"'),
    ("BossRenderer.scaleModelForRender", J + "client/BossRenderer.java", r"public void scaleModelForRender\("),
    ("SceneOverlay.card", J + "client/SceneOverlay.java", r"private void card\(|void card\("),
    ("VoidRealm.inOwnPhase", J + "ascendant/realm/VoidRealm.java", r"private boolean inOwnPhase\(\)"),
    ("VoidRealm.leaveShadow", J + "ascendant/realm/VoidRealm.java", r"public void leaveShadow\(Telegraph zone, float damage, boolean hazard\)"),
    ("SkyBinding.bound: his stage", J + "ascendant/SkyBinding.java", r"boss\.phase\(\) < FirstAscendant\.ASCENDED"),
    ("ZenithArena.BOX_RADIUS", J + "zenith/ZenithArena.java", r"public static final double BOX_RADIUS = 40;"),
    ("ZenithArena.island", J + "zenith/ZenithArena.java", r"public static int island\(int dx, int dz\)"),
    ("ZenithArena.safeFloor", J + "zenith/ZenithArena.java", r"public static @Nullable Vec3 safeFloor\("),
    ("FallRescue.tick: the run's branch", J + "zenith/FallRescue.java", r"Vec3 to = ZenithArena\.safeFloor\(level, run\.centre\(\)\);"),
    ("TrialRun.arena", J + "trial/TrialRun.java", r"private final RunArena arena;"),
    ("TrialRun.save", J + "trial/TrialRun.java", r"public CompoundTag save\("),
    ("TrialRuns.freeSlot", J + "trial/TrialRuns.java", r"public int freeSlot\(ArenaKind kind\)"),
    ("TrialRuns.arenaAt", J + "trial/TrialRuns.java", r"public boolean arenaAt\("),
    ("TrialStart.tryStart", J + "trial/TrialStart.java", r"public static @Nullable TrialRun tryStart\("),
    ("TrialFlow PAUSE branch", J + "trial/TrialFlow.java", r"case PAUSE"),
    ("TrialFlow.end", J + "trial/TrialFlow.java", r"public static void end\("),
    ("TrialFlow.syncBar", J + "trial/TrialFlow.java", r"static void syncBar\("),
    ("Rush.NotYet", J + "trial/Rush.java", r"IN_GREAT = Set\.of"),
    ("Rush.unlocked", J + "trial/Rush.java", r"public boolean unlocked\(Player"),
    ("TrialRecords.load", J + "trial/TrialRecords.java", r"public static TrialRecords load\("),
    ("GuideChapters: the ascendant chapter", J + "guide/GuideChapters.java", r'chapter\("ascendant"'),
    ("NextStep.of", J + "guide/NextStep.java", r"public static NextStep of\("),
    ("ZenithTestKit.defeat", T + "ZenithTestKit.java", r"static void defeat\(FirstAscendant k"),
    ("AttackSurvey.lastStage", T + "AttackSurvey.java", r"static int lastStage\(CelestialBoss boss\)"),
    ("RageTests: his skip", T + "RageTests.java", r'if \(boss\.equals\("first_ascendant"\)\) continue;'),
    ("BenchCompat.chores", T + "BenchCompat.java", r"static void chores\(CelestialBoss boss, int tick\)"),
    ("TrialTestKit: last grid id", T + "TrialTestKit.java", r"K_LAMPS_CRASH = 131"),
    ("Showcase.b3aDeath", J + "client/Showcase.java", r"private static void b3aDeath\(|static void b3aDeath\("),
    ("animkit STAGE_IDLE", "tools/art/animkit/contract.py", r"^STAGE_IDLE = "),
    ("animkit expected_lengths: phases", "tools/art/animkit/contract.py", r'out\[f"phase\{p\}"\]'),
    ("animkit HEAD_FREE", "tools/art/animkit/clip.py", r"HEAD_FREE = \("),
    ("validate SPEC first_ascendant", "tools/art/bosses/validate.py", r'"first_ascendant": \{"hitbox"'),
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

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t01/anchors.py > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t01/anchors.md && head -5 /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t01/anchors.md && grep -c "^| " /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t01/anchors.md`
Expected: the table's first rows, `| FirstAscendant.ENDS_AT_BREAK | \`src/main/java/com/celestialascent/ascendant/FirstAscendant.java:98\` |` among them, and `61` (the 60 rows and the header; the rule line starts with `|-`, which the pattern skips), with no `MISSING:` line. The planner's run at `99a9f86d` found every one (for example `CelestialBoss.beginPhase` at `:2158`, `TrialFlow PAUSE branch` at `:120`, `Showcase.b3aDeath` at `:8801`). A missing symbol: find it by hand, put its real line in the table and name it in the report.

- [ ] **Step 4: M1, the two stale notes on `customServerAiStep`**

Since B3a's Task 23 the override ends every AI step with `syncBlade()`, so it stays; only its `pastTheBreak` branch goes. With the Edit tool (both files are CRLF; the tool keeps their endings):

1. In `docs/bosses2/BALANCE.md` (line 3903) replace
   `` `FirstAscendant.ENDS_AT_BREAK` and its `finalDamage` and `customServerAiStep` overrides go. ``
   by
   `` `FirstAscendant.ENDS_AT_BREAK`, its `finalDamage` override and the `pastTheBreak` branch of `customServerAiStep` go; the override itself stays, as it ends every AI step with `syncBlade()` (the blade's element for the clients). ``
2. In `docs/bosses2/LANE-GUIDE.md` (line 980) replace
   `B3b removes all three; `
   by
   `B3b removes the constant, the `finalDamage` override and `customServerAiStep`'s `pastTheBreak` branch (the override stays: it ends each AI step with `syncBlade()`); `

- [ ] **Step 5: M4, the pylon beam's reading**

In `docs/bosses2/BALANCE.md`, decision 31 of the B3a section ends with `...the bake's seam windows (at most 0.4 ms; 0.1 ms where they show more than 20 degrees).` (line 3814). Insert after that line (Edit tool, as a new line, CRLF kept):

```
32. **The pylon beam's reading of the spec** (the final review's M4). Spec §2.2 says a pylon "sweeps a beam across the platform"; the pylons fire a straight ray from the pylon at a player, warned as a line, then a hazard that the pillars block (`EnderRealm.beam`; Task 12). The plan read "sweeps" as "fires across", and PHASE3.md and this file describe it as built. The finale's `four_realm_beam` (B3b) is a real sweep across the islands, not a copy of it.
```

- [ ] **Step 6: M3, the in-place edit guard in the framework's cheat sheet**

In `docs/bosses2/LANE-GUIDE.md` §3.4 (the table from line 254), insert after the row that starts `` | `arena().signal(pos, state, tag, expiresAt)` `` two rows:

```
| `ArenaEdits.fixed(tag)`, `ArenaEdits.isFixed(tag)` | a fixed tag (the prefix `fixed/`): the boss's edits under it break only for a creative player (`TrialEvents.onBreak`); a plain tag's edits a player may break in a running arena (decision D9: the rods are there to be broken). The First Ascendant's floors, lit lamps and cover are fixed |
| `TrialEvents.editGuarded`, `onToolModify`, `onWax` | a survival player's tool change (an axe's strip or scrape, a shovel's path, a hoe's tilling) or wax on any boss's edit is refused, in every level and for every boss: the restore would otherwise find a player's block and keep it, the original lost (the oxidized-copper leak) |
```

In §4 "Hard rules" add after rule 22 (the paragraph that ends `...or a stop eats a summon's payment.`, line 1112), before the `---` line:

```
23. **No boss places a block that a tool or wax can change in place** (oxidizing copper, logs and wood, dirt and grass,
    anything a honeycomb waxes). The framework refuses a player's tool change or wax on a boss's edit
    (`TrialEvents.editGuarded`), but a dispenser's honeycomb or a block that weathers on its own escapes every guard, and
    the restore then keeps the changed block as the player's. Air, stone, the mod's own blocks and the blocks of rule 5
    are safe.
```

- [ ] **Step 7: M5, the §3.15 helpers row**

In `docs/bosses2/LANE-GUIDE.md` §3.15, the row that starts `| The tests' helpers |` names `` `refuseArenaChanges` with `restoreBatchConfig` ``. Replace that phrase by
`` `refuseArenaChanges` and `configForBatch(switch, to)` with `restoreBatchConfig`, `refuseMobGriefing(server)` with `restoreBatchRules(server)` (each refused or ruled test in a batch of its own, the restore in its `@AfterBatch`) ``.

- [ ] **Step 8: M5, the four tests**

1. **`AscendantKitTests.riposteRefusesHitsAndCountersEachHitterOnce`** (line ~681): its `far` player stands at helper z −10.5, on the neighbouring test's floor. No spot of the 16 × 16 test floor lies more than 16 blocks from the knight at `AT` (8, 1, 12), so `far` stands on a stone pillar in the floor's corner, 16.5 blocks from him (3D, as `counter` measures). Replace
   ```java
           ServerPlayer far = victim(h, new Vec3(8.5, 2, -10.5));
   ```
   by
   ```java
           // On a pillar in the floor's corner, 16.5 blocks from him (more than COUNTER_REACH 16): on this test's own floor.
           build(h, new BlockPos(0, 2, 0), new BlockPos(0, 8, 0));
           ServerPlayer far = victim(h, new Vec3(0.5, 9, 0.5));
   ```
   and add `import net.minecraft.core.BlockPos;` if the file lacks it (it has it: `AT` is a `BlockPos`). The test's own text "one farther away" stays true: 16.49 > 16.
2. **`FirstAscendantTests.aHealthSetBelowTheBreakEndsHimToo`** (line 177): Task 5 rewrites this test; here only its cleanup moves. After `FirstAscendant k = MoreAddsTests.inStage(...)` add `TrialTestKit.afterTest(h, k::discard);` and delete the `k.discard();` inside its `runAfterDelay`.
3. **`FirstAscendantTests.runIdIsSavedAndAStaleKnightIsDiscarded`** (line 196): after each of `FirstAscendant k = ...create(...)`, `FirstAscendant loaded = ...create(...)`, `FirstAscendant stale = ...create(...)` and `FirstAscendant free = ...create(...)` add `TrialTestKit.afterTest(h, <name>::discard);`, and delete the three explicit `discard()` calls (`k.discard(); loaded.discard();` and `free.discard();`). A discard of a removed entity does nothing, so the stale knight's own discard on join stays the assertion.
4. **`ZenithStartTests.tiersOffStartsAtTierOne`** (line 152): the switch is restored to what it was, not to a hard-coded default. Replace
   ```java
           TrialRun run;
           try {
               ModConfig.ASCENSION_ENABLED.set(false);
               run = ZenithTestKit.start(h, TrialTestKit.K_Z_TIERS_OFF, p, altar, AscensionTier.III);
           } finally {
               AscensionWiringTests.restoreConfig(h.getLevel());
           }
   ```
   by
   ```java
           TrialRun run;
           boolean before = ModConfig.ASCENSION_ENABLED.get();
           try {
               ModConfig.ASCENSION_ENABLED.set(false);
               run = ZenithTestKit.start(h, TrialTestKit.K_Z_TIERS_OFF, p, altar, AscensionTier.III);
           } finally {
               ModConfig.ASCENSION_ENABLED.set(before);
           }
   ```
   If `AscensionWiringTests` is no longer referenced in the file, remove its import (it is in the same package: there is none to remove).
5. **`EchoTests.aVoidEchoIsNotDespawnedFarFromPlayers`** (line 323): its "nearest player more than 128 blocks off" holds only while no other test of its batch makes a player near it. Add to the javadoc of the `ECHOES` batch constant at the top of `EchoTests` (or, if the constant has none, as a javadoc above it):
   ```java
   /**
    * His echoes' batch. No test of it may make a player: aVoidEchoIsNotDespawnedFarFromPlayers asserts that the nearest
    * player is more than 128 blocks from each echo (vanilla's despawn range), which a player of a test running beside it
    * would break. A test that needs a player goes in a batch of its own.
    */
   ```
   Check first: `grep -n "Bosses2Tests.survivalPlayer\|TrialTestKit.player\|victim(" src/main/java/com/celestialascent/test/EchoTests.java`. Expected: only the `far` player of that one test. If another test of the batch makes a player, stop and report it (the note would be false).

- [ ] **Step 9: Run the touched batches**

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_(kit|skeleton|echoes|start):'`
Expected: `All 43 required tests passed :)` (b3a_kit 19, b3a_skeleton 5, b3a_echoes 10, b3a_start 9: the counts of BALANCE's B3a "Tests" table; report the real number if the table and the run differ, and use it).

- [ ] **Step 10: Mutation check**

In `AscendantKitTests`, put `far` at `new Vec3(10.5, 2, 9.5)` (on this floor, some 3.7 blocks from him) and run `^b3a_kit:riposte`. Expected: FAIL (`far` is countered: its tracker shows 36). Restore the pillar version; rerun: passes. This proves the far player still tests the reach, now on its own floor.

- [ ] **Step 11: The section "B3b" in BALANCE.md**

Create `...\scratchpad\b3b\t01\section.py`, which appends the section (CRLF, like the file) with the anchor table from Step 3:

````python
"""Appends BALANCE.md's section B3b (CRLF), with the anchor table of anchors.md."""
import pathlib

ROOT = pathlib.Path(r"C:\modwork\ca_feature\bosses2")
SCRATCH = pathlib.Path(r"C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3b\t01")
balance = ROOT / "docs/bosses2/BALANCE.md"
anchors = (SCRATCH / "anchors.md").read_text(encoding="utf-8").strip()
text = f"""
## B3b: the break and the ascended form

Plan: `docs/superpowers/plans/2026-12-14-endgame-b3b-ascended-form.md`. Decisions: `docs/superpowers/plans/2026-12-14-endgame-b3b-decisions.md`. Spec: `docs/superpowers/specs/2026-12-09-endgame-b3-final-boss-design.md` (B3b parts, §4.5).

### Anchors at the start of B3b

Base commit: `99a9f86d` (B3a closed, preview12). Full suite: 1832 tests.

{anchors}

### The finale's damage table

m = 22 (his row; Task 25 measures it again): R1 = every hit in [11, 44], R2 = an attack's total on one player ≤ 55, 77 for an ultimate (3.5 m), R3 = damage over time ≤ 11 a second. The constants are `ascendant/AscendantDamage.java`, the stage-5 rows in its list `FINALE`; `AscendantDamageTests.theFinaleKeepsR1R2R3` checks every row. "Once" = each player at most once per hit pattern of an attack run. Shadow Echo charges his next three attacks: each leaves a shadow that repeats its last hit pattern 40 ticks later, part of the attack (R2), with that hit's class; an attack that leaves one deals its "shadowed" numbers, lowered where attack plus shadow would pass R2, as phase 4's are.

| Attack / source | Class | Hits on one player | Shadowed hits | Shadow | Worst total | Rule |
|---|---|---|---|---|---|---|
| `wing_gale` | blow (and a push) | 24 once | 24 | 24 | 48 | R1, R2 |
| `crown_dive` | blow | 30 once | 26 | 26 | 52 | R1, R2 |
| `four_realm_beam` | hazard (a sweep aimed at no player) | 22 once | 22 | 22 | 44 | R1, R2 |
| `shadow_echo` | none (his next three attacks leave shadows) | none | none | none | 0 | none |
| `elemental_cascade_giant` | hazard, each circle's element riding on it | 24 once (four circles) | 20 | 20 | 48; a storm jump's player 11 or 12 + 20 + 20 = 51 | R1, R2 |
| `blink_chain_giant` | blow | 18 per line, each line once | 13 per line | 13 | 54; shadowed 39 + 13 = 52 | R1, R2 |
| `starfall_giant` | hazard | 17 per wave, three waves, each once | 13 per wave | 13 | 51; shadowed 39 + 13 = 52 | R1, R2 |
| `void_grasp_giant` | blow (the pull deals nothing) | 28 once | 26 | 26 | 52 | R1, R2 |
| `final_ascension` (ultimate) | blow, ultimate damage | two waves 12 ticks apart, each 38.5 × intact seals / 4, rounded to a tenth: 38.5, 28.9, 19.3, 9.6, none | none (no shadow) | none | 77 | R1 (the full wave), R2 for an ultimate |
| magma patch (the cascade giant's magma circle) | hazard | 8 a pulse, every 20 ticks (DotGate) | — | — | 8/s | R3 |

The Last Ascension's waves below 11 (one seal left: 9.6) are the reward for breaking seals, not an attack's hit: R1's floor holds for the full wave. A seal deals no damage. The magma patch is the Elements realm's (6 s, 9 s from tier IV).

### Decisions taken where the spec was silent

The plan's (the coordinator's decisions file holds the rest; Task 29 completes this list with the reviews' decisions):

1. **The temporary end goes** (decision A): `ENDS_AT_BREAK`, the `finalDamage` override and the `pastTheBreak` branch of `customServerAiStep` (the override stays: `syncBlade()`). His real death pays by the usual rule; B3a decision 7's loot share for the blow at the break goes.
2. **The three framework hooks are public** (decision B1, B5, C): `CelestialBoss.transitionTicks(newPhase, cinematic)`, `poiseLocked()` and `shadowScale(partialTick)` are public, as `cutBlendTicks` is, so the tests in their own package pin the ten other bosses' answers (70/30, false, 1) without a subclass. Their defaults are the framework's constants.
3. **A stage-5 knight outside the break's scene is the ascended form** (decision D): his flight, his scale and the free sky are set up lazily by his AI step (as the realms are), so a knight loaded straight into stage 5 (the tests, the survey, the bench, a summon with `Phase: 4`) is the giant at once, and on a throne his seams break at once. The break's own scene builds the same state beat by beat.
4. **The break's beats run from his AI step, keyed to the scene's start** (decision D's table), each once and in order, instead of a `laterUnlessDead` per beat: a scene resumed after a reload finds its start in the synced `SCENE_START` and finishes what is left at once.
5. **The lift** (decision D, tick 0): 2 blocks above his spot only where his grown box (2.7 × 9) fits there and his spot is neither over a seam nor within 3 of one; otherwise to C + (0, 3, 0). The planner found the throne's back and crown (C + 1 to C + 4 at z −24) inside the grown box over the dais, which the seam rule alone did not exclude.
6. **His stage-5 attacks are registered without a clip** (`BossAttack.noAnimation()`) until Tasks 18 and 19 give each its own: his set is converted (`fullAnimationSet()`), and the strict animation check (`AnimationTests.animationSetsComplete`) refuses an attack that names a clip the file lacks or plays another's.
7. **Shadow Echo's charges** (decision G): a charge is taken as a stage-5 attack starts (the ultimate and Shadow Echo take none), and that run deals its shadowed numbers and leaves its shadow; `VoidRealm.leaveShadow`'s gate becomes "the Void realm's phase, or a run that took a charge". The charges are saved (`ShadowCharges`).
8. **The finale's services** come through `ascendant/finale/FinaleHost`, which extends `RealmHost` (52 methods) with what the finale adds, so `RealmHost` itself stays under 60.
9. **No ultimate of the ten waits for a weakened player**: decision G's fairness rule (no Last Ascension while a participant is below 25 %) is not one of theirs, so he has none either (the planner's note 12).
"""
data = balance.read_bytes()
assert data.endswith(b"\r\n"), "BALANCE.md should end with CRLF"
add = text.replace("\r\n", "\n").replace("\n", "\r\n").encode("utf-8")
balance.write_bytes(data + add)
print("appended", len(add), "bytes")
````

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t01/section.py && tail -n 5 docs/bosses2/BALANCE.md`
Expected: `appended <n> bytes`, then decision 9's last lines. Check: `grep -c $'\r$' docs/bosses2/BALANCE.md` equals `wc -l < docs/bosses2/BALANCE.md` (every line CRLF).

- [ ] **Step 12: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1832 required tests passed :)`.

- [ ] **Step 13: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly ` M docs/bosses2/BALANCE.md`, ` M docs/bosses2/LANE-GUIDE.md`, ` M src/main/java/com/celestialascent/test/AscendantKitTests.java`, ` M src/main/java/com/celestialascent/test/EchoTests.java`, ` M src/main/java/com/celestialascent/test/FirstAscendantTests.java`, ` M src/main/java/com/celestialascent/test/ZenithStartTests.java`.

- [ ] **Step 14: Encodings check** (header), with `t01`.

- [ ] **Step 15: Commit**

Message file `...\scratchpad\b3b\t01\msg.txt` (UTF-8, LF):

```
B3b Task 1: anchors, BALANCE's section B3b, the small carry-overs

The anchor table at 99a9f86d, the finale's damage table and the plan's
decisions in a new BALANCE section; the final B3a review's M1 (the
stale notes on customServerAiStep), M3 (the in-place edit guard and
fixed tags in the framework's cheat sheet, hard rule 23), M4 (the
pylon beam's reading recorded) and M5 (four tests tidied, the helpers
row completed).

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add docs/bosses2/BALANCE.md docs/bosses2/LANE-GUIDE.md src/main/java/com/celestialascent/test/AscendantKitTests.java src/main/java/com/celestialascent/test/EchoTests.java src/main/java/com/celestialascent/test/FirstAscendantTests.java src/main/java/com/celestialascent/test/ZenithStartTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t01/msg.txt`

---

## Phase B: the framework's hooks (small, additive; the ten other bosses unchanged)

### Task 2: The TRANSITION's length per stage, the poise lock, and the toolkit's per-stage transition

**Spec:** §2.1 (the break is 140 ticks, 60 plain), §2.4 (the ultimate's charge). **Decisions:** B1 (`transitionTicks`), B5 (`poiseLocked`), H (the toolkit reads `transitionByStage`), E4h-style proof (every other boss's assets byte-identical).

Two hooks on `CelestialBoss`, both answering exactly today's values by default, and the export and the art toolkit taught a per-stage TRANSITION length that only a boss whose lengths differ writes. The First Ascendant overrides `transitionTicks` in Task 5 and `poiseLocked` in Task 14; here nothing changes for any boss, and the timings files stay byte-identical (`TimingsTests.timingsFilesAreCurrent` keeps passing without `-PwriteTimings`).

`transitionTicks` and `poiseLocked` are public, as `cutBlendTicks` is: the tests live in another package and pin the ten's answers directly (BALANCE B3b decision 2).

**Files:**
- Modify: `src/main/java/com/celestialascent/boss/CelestialBoss.java` (CRLF: `transitionTicks`, its three readers, `poiseLocked`, `poiseBroken`)
- Modify: `src/main/java/com/celestialascent/boss/BossTimings.java` (CRLF: `transitionByStage`, written only where a stage differs)
- Modify: `tools/art/animkit/timings.py` (CRLF: `transition(stage, mode)`, a `stage` argument on the scene helpers)
- Modify: `tools/art/animkit/contract.py` (CRLF: each `phase<n>` its own length)
- Modify: `tools/art/animkit/test_attacks.py` (CRLF: one unit test)
- Test: `src/main/java/com/celestialascent/test/AscendedHookTests.java` (new, LF, batch `b3b_hooks`, 1 test)
- Create (scratch, used by every art task): `...\scratchpad\b3b\tools\e4h_hash.py`, `...\scratchpad\b3b\tools\regen_all.sh`

- [ ] **Step 1: The E4h proof's two scripts, and the "before" hashes**

Create `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3b\tools\e4h_hash.py`:

```python
"""E4h proof: sha256 of every file under the generated-asset folders (assets, both families' previews) and the timings,
bytes as on disk. python -I e4h_hash.py OUT"""
import hashlib
import os
import sys

REPO = r"C:\modwork\ca_feature\bosses2"
DIRS = [r"src\main\resources\assets\celestialascent", r"tools\art\bosses\preview", r"tools\art\titans\preview", r"tools\art\timings"]
out = []
for d in DIRS:
    for root, _, files in os.walk(os.path.join(REPO, d)):
        for f in files:
            p = os.path.join(root, f)
            with open(p, "rb") as fh:
                out.append(f"{hashlib.sha256(fh.read()).hexdigest()}  {os.path.relpath(p, REPO)}")
out.sort(key=lambda s: s.split("  ", 1)[1])
with open(sys.argv[1], "w", encoding="utf-8", newline="\n") as fh:
    fh.write("\n".join(out) + "\n")
print(len(out), "files")
```

Create `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3b\tools\regen_all.sh` (LF):

```bash
#!/bin/bash
# Regenerates every boss and minion (both families, the First Ascendant too) and the stage textures, then the titans.
set -u
cd /c/modwork/ca_feature/bosses2/tools/art/bosses
for f in sentinel_construct ender_colossus astral_seraph nebula_leviathan sun_herald void_sovereign first_ascendant crystal_warden ember_acolyte riftling shield_drone starling gen_stages; do
  echo "=== $f"
  python -B $f.py 2>&1 | tail -3
  echo "exit ${PIPESTATUS[0]}"
done
cd ../titans
echo "=== titans build_all --no-preview"
python -B build_all.py --no-preview 2>&1 | tail -4
echo "exit ${PIPESTATUS[0]}"
echo DONE
```

Run (before any edit of this task): `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/e4h_hash.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t02/e4h_before.sha`
Expected: `<n> files` (B3a's last count was 819 without the timings folder; with its 11 files about 830).

- [ ] **Step 2: The failing GameTest**

Create `src/main/java/com/celestialascent/test/AscendedHookTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.google.gson.JsonObject;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The framework's hooks for the First Ascendant's finale (decisions B1 and B5): a TRANSITION's length per stage and a
 * poise lock. Every other boss answers exactly as before.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendedHookTests {
    static final String HOOKS = "b3b_hooks";

    /**
     * The ten other bosses, into every stage: a TRANSITION of 70 ticks with cinematic scenes and 30 without, a saved one
     * read back at most 70 long (a crafted tag of 200 ticks is clamped to it), no poise lock, and no per-stage transitions
     * in their timings, so their timings files stay as they are.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HOOKS)
    public static void theTenKeepTheirTransitionsAndPoise(GameTestHelper h) {
        int checked = 0;
        for (String id : BossReference.BOSSES) {
            if (id.equals("first_ascendant")) continue;
            int stages = CelestialBoss.stagesOf(id).length;
            for (int p = 1; p <= stages; p++) {
                CelestialBoss b = (CelestialBoss) AscendantKitTests.type(id).create(h.getLevel());
                try {
                    CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS, b.transitionTicks(p, true), id + ": cinematic, into stage index " + p);
                    CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS_PLAIN, b.transitionTicks(p, false), id + ": plain, into stage index " + p);
                    CompoundTag tag = new CompoundTag();
                    tag.putInt("Phase", p);
                    tag.putBoolean("IntroDone", true);
                    tag.putByte("Scene", (byte) BossScene.TRANSITION.ordinal());
                    tag.putInt("SceneTicks", 200);
                    tag.putInt("SceneLength", 200);
                    b.load(tag);
                    CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS, b.sceneTicksLeft(), id + ": a saved TRANSITION resumes for at most 70 ticks");
                    CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS, b.sceneLength(), id + ": and is 70 long");
                    h.assertFalse(b.poiseLocked(), id + ": no poise lock");
                    checked++;
                } finally {
                    b.discard();
                }
            }
            CelestialBoss b = (CelestialBoss) AscendantKitTests.type(id).create(h.getLevel());
            JsonObject scenes = BossTimings.of(b).getAsJsonObject("scenes");
            b.discard();
            h.assertFalse(scenes.has("transitionByStage"), id + ": no per-stage transitions in its timings");
        }
        CoreTests.eq(h, 20, checked, "ten bosses, two stage changes each");
        h.succeed();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_hooks:'`
Expected: compile errors: `transitionTicks(int,boolean)` and `poiseLocked()` do not exist on `CelestialBoss`.

- [ ] **Step 3: `transitionTicks` and its three readers**

In `src/main/java/com/celestialascent/boss/CelestialBoss.java` (Edit tool):

1. After the method `sceneLengthFor` (ends at line ~1095, the `};` and `}` after `case DEATH -> ...`) add:

```java

    /**
     * How long the TRANSITION into stage index {@code newPhase} lasts: {@link #TRANSITION_TICKS} with cinematic scenes,
     * {@link #TRANSITION_TICKS_PLAIN} without. A boss whose change into one stage is a scene of its own overrides it for that
     * stage (the First Ascendant's break into his ascended form). {@link #beginPhase}, {@link #sceneLengthFor} and the
     * load's clamp read it, and the timings file writes the lengths of a boss whose stages differ
     * ({@code transitionByStage}). Public for the tests, as {@link #cutBlendTicks}.
     */
    public int transitionTicks(int newPhase, boolean cinematic) {
        return cinematic ? TRANSITION_TICKS : TRANSITION_TICKS_PLAIN;
    }
```

2. In `sceneLengthFor` replace `            case TRANSITION -> scenesOn() ? TRANSITION_TICKS : TRANSITION_TICKS_PLAIN;` by `            case TRANSITION -> transitionTicks(phase(), scenesOn());`.
3. In `beginPhase` (line 2161) replace `        startScene(BossScene.TRANSITION, scenesOn() ? TRANSITION_TICKS : TRANSITION_TICKS_PLAIN);` by `        startScene(BossScene.TRANSITION, transitionTicks(newPhase, scenesOn()));`.
4. In `readAdditionalSaveData` (lines 3962-3967) replace

```java
            // A crafted tag cannot make it invulnerable for longer than its scene lasts.
            ticks = Math.min(ticks, s == BossScene.INTRO ? INTRO_TICKS : TRANSITION_TICKS);
        }
        int full = s == BossScene.DEATH ? deathTicks : s == BossScene.NONE ? 0
                : Mth.clamp(tag.getInt("SceneLength"), ticks, s == BossScene.INTRO ? INTRO_TICKS : TRANSITION_TICKS);
```

by

```java
            // A crafted tag cannot make it invulnerable for longer than its scene lasts (the stage's own TRANSITION: the
            // phase is read below, so the tag's own phase picks it).
            ticks = Math.min(ticks, s == BossScene.INTRO ? INTRO_TICKS : transitionTicks(tag.getInt("Phase"), true));
        }
        int full = s == BossScene.DEATH ? deathTicks : s == BossScene.NONE ? 0
                : Mth.clamp(tag.getInt("SceneLength"), ticks, s == BossScene.INTRO ? INTRO_TICKS : transitionTicks(tag.getInt("Phase"), true));
```

5. Update the javadoc of `sceneLength()` (line ~1072): replace `{@link #TRANSITION_TICKS} or {@link #TRANSITION_TICKS_PLAIN}` by `{@link #transitionTicks} (70 or 30 for most stages)`.

- [ ] **Step 4: `poiseLocked`**

In `CelestialBoss.java`:

1. In `poiseBroken()` (line 1872) replace `        return !isDeadOrDying() && !inScene() && level().getGameTime() - lastStaggerTime >= STAGGER_LOCKOUT` by `        return !isDeadOrDying() && !inScene() && !poiseLocked() && level().getGameTime() - lastStaggerTime >= STAGGER_LOCKOUT`, and add to its javadoc's first sentence: `, and not while {@link #poiseLocked} holds`.
2. After `poiseBroken()` add:

```java

    /**
     * Whether its poise may not stagger it now: never, by default. A boss whose channelled move must not be staggered away
     * answers true while that move runs (the First Ascendant's Last Ascension, while it charges and strikes); its poise is
     * still recorded, and the stagger a completed ultimate brings ({@link #finishAttack}) still comes. Public for the
     * tests.
     */
    public boolean poiseLocked() {
        return false;
    }
```

- [ ] **Step 5: The timings export**

In `src/main/java/com/celestialascent/boss/BossTimings.java`, after the line `        scenes.add("transition", pair("cinematic", CelestialBoss.TRANSITION_TICKS, "plain", CelestialBoss.TRANSITION_TICKS_PLAIN));` (line 162) add:

```java
        // A boss whose change into a stage lasts otherwise (CelestialBoss.transitionTicks) writes those stages' lengths,
        // by stage number (2 up); every other boss writes nothing here, so its file stays as it was.
        JsonObject byStage = new JsonObject();
        for (int p = 1; p <= boss.phaseThresholds().length; p++) {
            int cinematic = boss.transitionTicks(p, true), plain = boss.transitionTicks(p, false);
            if (cinematic != CelestialBoss.TRANSITION_TICKS || plain != CelestialBoss.TRANSITION_TICKS_PLAIN) {
                byStage.add(String.valueOf(p + 1), pair("cinematic", cinematic, "plain", plain));
            }
        }
        if (byStage.size() > 0) scenes.add("transitionByStage", byStage);
```

and in the class javadoc's list, after "the scene lengths in both modes (cinematic scenes on and off)" add ", a boss's own stage changes too (`transitionByStage`)".

- [ ] **Step 6: Run the GameTest**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_hooks:|timingsfilesarecurrent'`
Expected: `All 2 required tests passed :)` (the hook test and `TimingsTests.timingsFilesAreCurrent`, which proves no timings file changed).

- [ ] **Step 7: The toolkit's per-stage transition**

In `tools/art/animkit/timings.py` (CRLF; Edit tool):

1. In the module docstring, after the line `    t.scene("death", "plain")     # 80` add the line `    t.transition(5, "cinematic")  # 140: the change into stage 5, where the boss's timings give it (transitionByStage)`.
2. Replace the methods `scene_speed`, `scene_tick` and `clip_tick` by:

```python
    def transition(self, stage, mode):
        """The TRANSITION into ``stage`` (2 up), in ticks: the boss's own length where its timings give one
        (``transitionByStage``: CelestialBoss.transitionTicks, the First Ascendant's break into stage 5), else the common
        pair (``transition``)."""
        by = self.data["scenes"].get("transitionByStage", {})
        return by.get(str(stage), self.data["scenes"]["transition"])[mode]

    def _length(self, name, mode, stage):
        return self.transition(stage, mode) if name == "transition" and stage is not None else self.scene(name, mode)

    def scene_speed(self, name, mode, clip_ticks, stage=None):
        """How fast a scene's clip of ``clip_ticks`` plays (CelestialBoss.sceneSpeed): the death and a stage change
        ("transition") fit their clip into the scene (clip / scene ticks, from 1 to maxSpeed), so the plain 80-tick death
        plays the 140-tick clip at 1.75; the intro (its veterans' cut too) and everything else play at 1. ``stage``: the
        stage a transition goes into, for a boss whose stage changes differ in length (``transition``)."""
        if name not in ("death", "transition"):
            return 1.0
        return min(max(clip_ticks / self._length(name, mode, stage), 1.0), self.max_speed)

    def scene_tick(self, name, mode, clip_tick, clip_ticks=0, stage=None):
        """The scene tick on which the scene's clip shows its tick ``clip_tick`` (CelestialBoss.sceneTickOf: the state
        arrives a tick late, then "main" blends ``blend_main`` ticks, both at the scene's speed). An effect Java fires on
        that tick shows with the beat; the veterans' intro shows a beat only if it comes before its cut."""
        x = 1 + (self.blend_main + clip_tick) / self.scene_speed(name, mode, clip_ticks, stage)
        return int(math.floor(x + 0.5))          # Java's Math.round

    def clip_tick(self, name, mode, scene_tick, clip_ticks=0, stage=None):
        """The clip tick the scene's clip shows on scene tick ``scene_tick`` (scene_tick's inverse, not rounded): where
        an effect fired on that tick finds the body."""
        return (scene_tick - 1) * self.scene_speed(name, mode, clip_ticks, stage) - self.blend_main
```

In `tools/art/animkit/contract.py` (CRLF):

1. In `expected_lengths` replace `        out[f"phase{p}"] = round(t.scene("transition", "cinematic") * TICK, 6)` by `        out[f"phase{p}"] = round(t.transition(p, "cinematic") * TICK, 6)`.
2. In the module docstring's first bullet replace `the cinematic transition,` by `the cinematic transition (its own length where the timings give one, ``transitionByStage``: the First Ascendant's "phase5"),`.

In `tools/art/animkit/test_attacks.py` (CRLF), in class `StageCount`, after `test_a_fourth_stage_attack_starts_on_idle_p4` add:

```python
    def test_a_stage_change_of_its_own_length(self):
        """``transitionByStage`` (a boss whose change into one stage is a scene of its own: the First Ascendant's break into
        stage 5) gives that stage change its own length; the others keep the common pair, and a scene's speed and ticks
        follow the stage asked for."""
        t = _four_stages()
        t = timings.Timings(dict(t.data, scenes=dict(t.data["scenes"], transitionByStage={"4": {"cinematic": 140, "plain": 60}})))
        lengths = contract.expected_lengths(t)
        self.assertEqual([lengths[f"phase{p}"] for p in (2, 3, 4)], [3.5, 3.5, 7.0])
        self.assertEqual((t.transition(4, "cinematic"), t.transition(4, "plain")), (140, 60))
        self.assertEqual((t.transition(3, "cinematic"), t.transition(3, "plain")), (70, 30))
        self.assertEqual(t.scene_speed("transition", "cinematic", 140, stage=4), 1.0)
        self.assertEqual(t.scene_speed("transition", "plain", 140, stage=4), 2.0)    # 140 / 60, held at maxSpeed
        self.assertEqual(t.scene_speed("transition", "cinematic", 140), 2.0)        # no stage: the common 70
        self.assertEqual(t.scene_tick("transition", "cinematic", 100, 140, stage=4), 106)   # 1 + (5 + 100) / 1
```

and add `` and a stage change of its own length (``transitionByStage``)`` before the final `.` of the module docstring's first paragraph.

Run, from `tools/art`: `python -m unittest animkit.test_attacks animkit.test_euler animkit.test_played animkit.test_rig`
Expected: `Ran 69 tests` and `OK` (68 at B3a's close, and the new one).

- [ ] **Step 8: The E4h proof**

Run: `bash /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t02/regen.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t02/regen.log`
Expected: `14` (13 scripts and the titans' build, each `exit 0`; about 4 minutes).

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/e4h_hash.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t02/e4h_after.sha && diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t02/e4h_before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t02/e4h_after.sha && echo IDENTICAL`
Expected: the same file count as Step 1 and `IDENTICAL`: every boss's, minion's and titan's geo, clips, textures, previews and timings, his included, regenerate byte-identical through the changed `timings.py` and `contract.py`. Then `git status --short src/main/resources tools/art/bosses tools/art/titans tools/art/timings` shows nothing. If anything differs, stop and report it.

Run, from `tools/art/bosses`: `python validate.py | tail -1` and from `tools/art/titans`: `python validate.py | tail -1`
Expected: `0 errors, 0 warnings` at the end of both (as before the change).

- [ ] **Step 9: Mutation checks**

1. In `readAdditionalSaveData`'s clamp write `transitionTicks(tag.getInt("Phase"), true) + 1` (both places). Run `^b3b_hooks:`. Expected: FAIL, `a saved TRANSITION resumes for at most 70 ticks: expected 70 but was 71`. Restore.
2. Make `poiseLocked()` return `true`. Run `^b3b_hooks:`. Expected: FAIL, `no poise lock`. Restore.
3. In `contract.expected_lengths` put back `t.scene("transition", "cinematic")`. Run the unit tests. Expected: `test_a_stage_change_of_its_own_length` FAILS (`[3.5, 3.5, 3.5] != [3.5, 3.5, 7.0]`). Restore; rerun: `Ran 69 tests`, `OK`.

- [ ] **Step 10: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1833 required tests passed :)`.

- [ ] **Step 11: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly ` M src/main/java/com/celestialascent/boss/BossTimings.java`, ` M src/main/java/com/celestialascent/boss/CelestialBoss.java`, `?? src/main/java/com/celestialascent/test/AscendedHookTests.java`, ` M tools/art/animkit/contract.py`, ` M tools/art/animkit/test_attacks.py`, ` M tools/art/animkit/timings.py`.

- [ ] **Step 12: Encodings check** (header), with `t02`. Also: `python -I -c "import sys;[print(f, open(f,'rb').read().count(b'\r\n'), open(f,'rb').read().count(b'\n')) for f in sys.argv[1:]]" tools/art/animkit/timings.py tools/art/animkit/contract.py tools/art/animkit/test_attacks.py src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/boss/BossTimings.java`: in each line the two numbers are equal (every line still CRLF).

- [ ] **Step 13: Commit**

Message file `...\scratchpad\b3b\t02\msg.txt`:

```
B3b Task 2: the TRANSITION's length per stage, the poise lock

CelestialBoss.transitionTicks(newPhase, cinematic) feeds beginPhase,
sceneLengthFor and the load's clamp; poiseLocked() keeps a channelled
move from being staggered away. Both answer today's values for every
boss (70/30, false), pinned for the ten; the timings export writes
transitionByStage only for a boss whose stages differ, and the art
toolkit reads it (each phase<n> its own length), proven byte-identical
on every boss, minion and titan.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/boss/BossTimings.java src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/test/AscendedHookTests.java tools/art/animkit/contract.py tools/art/animkit/test_attacks.py tools/art/animkit/timings.py && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t02/msg.txt`

---

## Phase C: the giant and his flight

### Task 3: His synced scale: hitbox, eye height, model and shadow

**Spec:** §2.3 ("he grows from about 3 to about 9 blocks: model, hitbox and reach"), §4.3 ("an own synced scale value with `refreshDimensions` ... not the vanilla scale attribute"). **Decisions:** C.

A synced float `SCALE` on `FirstAscendant` (1 for the knight, up to `GIANT_SCALE` 3.0), saved as `Scale`. His dimensions are the type's (0.9 × 3.0) scaled by it, so his hitbox, eye height and name tag follow; `refreshDimensions()` runs wherever the value changes (on the server as it is set, on the clients as it arrives: `onSyncedDataUpdated` runs on both sides). The renderer draws him at `stageScale(partialTick)`, eased between his last two ticks' values, and his shadow follows through a new client hook, `CelestialBoss.shadowScale` (1 for every other boss). His timings' `stage_size` gets a fifth value, 3.0; his walk clips read only the first four, so his assets do not change. Nothing grows him yet: Task 4's ascended form and Task 5's break do.

Vanilla nudges a grown entity out of blocks only up to 4 × 4 (`Entity.refreshDimensions`); 2.7 × 9 is past that, so Task 5 puts him in open air before he grows.

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: `GIANT_SCALE`, `SCALE`, `formScale`, `setFormScale`, `getDefaultDimensions`, `onSyncedDataUpdated`, `tick`, `stageSize`, `stageScale`, `shadowScale`, `exportStageSize`, the save)
- Modify: `src/main/java/com/celestialascent/boss/CelestialBoss.java` (CRLF: `shadowScale`)
- Modify: `src/main/java/com/celestialascent/client/BossRenderer.java` (CRLF: the shadow follows `shadowScale`)
- Modify: `src/main/java/com/celestialascent/test/FirstAscendantTests.java` (LF: the identity test's stage-size lines name the knight's scale)
- Modify: `tools/art/timings/first_ascendant.json` (regenerated: `stage_size` has five values)
- Test: `src/main/java/com/celestialascent/test/AscendedFormTests.java` (new, LF, batch `b3b_scale`, 2 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/AscendedFormTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.google.gson.JsonArray;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** His ascended form (spec §2.3, §4.3; decision C): the giant's scale and what follows it. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendedFormTests {
    static final String SCALE = "b3b_scale";

    /**
     * His scale is his own synced value (not the vanilla attribute): his hitbox and eye height follow it at once, kept
     * between 1 and the giant's 3 (0.9 x 3 to 2.7 x 9); it is saved as Scale and a load grows the box again; his model's
     * size (stageSize) is the scale, and his timings carry the giant's size as their fifth stage_size. Placed in the level,
     * he ticks, so his drawn scale and his shadow (shadowScale) follow the scale from his next tick.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SCALE)
    public static void hisHitboxAndEyesFollowHisScale(GameTestHelper h) {
        FirstAscendant k = MoreAddsTests.inStage(h, Ascendant.FIRST_ASCENDANT.get(), 0, new BlockPos(8, 2, 8));
        TrialTestKit.afterTest(h, k::discard);
        float eye = k.getType().getDimensions().eyeHeight();
        DifficultyWiringTests.near(h, 1, k.formScale(), 1e-6, "the knight's scale");
        DifficultyWiringTests.near(h, 0.9, k.getBbWidth(), 1e-6, "0.9 wide");
        DifficultyWiringTests.near(h, 3.0, k.getBbHeight(), 1e-6, "3 high");
        k.setFormScale(2f);
        DifficultyWiringTests.near(h, 1.8, k.getBbWidth(), 1e-5, "twice as wide at once");
        DifficultyWiringTests.near(h, 6.0, k.getBoundingBox().getYsize(), 1e-5, "his box twice as high");
        DifficultyWiringTests.near(h, 2 * eye, k.getEyeHeight(), 1e-5, "his eyes twice as high");
        DifficultyWiringTests.near(h, 2, k.stageSize(), 1e-6, "the model's size is the scale");
        k.setFormScale(FirstAscendant.GIANT_SCALE);
        DifficultyWiringTests.near(h, 2.7, k.getBbWidth(), 1e-5, "the giant: 2.7 wide");
        DifficultyWiringTests.near(h, 9.0, k.getBbHeight(), 1e-5, "and 9 high");
        k.setFormScale(10f);
        DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.formScale(), 1e-6, "never past the giant");
        k.setFormScale(0.2f);
        DifficultyWiringTests.near(h, 1, k.formScale(), 1e-6, "never under the knight");
        k.setFormScale(FirstAscendant.GIANT_SCALE);
        h.runAfterDelay(2, () -> {
            DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.stageScale(1f), 1e-6, "his drawn scale follows his scale");
            DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.shadowScale(1f), 1e-6, "his shadow follows his scale");
            h.succeed();
        });
        CompoundTag tag = k.saveWithoutId(new CompoundTag());
        DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, tag.getFloat("Scale"), 1e-6, "saved as Scale");
        FirstAscendant loaded = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        TrialTestKit.afterTest(h, loaded::discard);
        loaded.load(tag);
        DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, loaded.formScale(), 1e-6, "loaded back");
        DifficultyWiringTests.near(h, 9.0, loaded.getBbHeight(), 1e-5, "and his box grown with it");
        CompoundTag old = new CompoundTag();
        old.putInt("Phase", 2);
        FirstAscendant b3a = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        TrialTestKit.afterTest(h, b3a::discard);
        b3a.load(old);
        DifficultyWiringTests.near(h, 1, b3a.formScale(), 1e-6, "a save without Scale is the knight");
        JsonArray size = BossTimings.of(k).getAsJsonObject("points").getAsJsonArray("stage_size");
        CoreTests.eq(h, 5, size.size(), "five stage sizes");
        DifficultyWiringTests.near(h, 1, size.get(3).getAsDouble(), 1e-9, "the Void realm's: 1");
        DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, size.get(4).getAsDouble(), 1e-6, "the ascended form's: the giant");
    }

    /** The shadow hook: every other boss's shadow as it always was (1). His follows his scale (hisHitboxAndEyesFollowHisScale). */
    @GameTest(template = CoreTests.FLOOR, batch = SCALE)
    public static void theTenCastTheirShadowsAsBefore(GameTestHelper h) {
        for (String id : BossReference.BOSSES) {
            CelestialBoss b = (CelestialBoss) AscendantKitTests.type(id).create(h.getLevel());
            try {
                if (!(b instanceof FirstAscendant)) {
                    DifficultyWiringTests.near(h, 1, b.shadowScale(0.5f), 1e-9, id + ": its shadow unchanged");
                }
            } finally {
                b.discard();
            }
        }
        h.succeed();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_scale:'`
Expected: compile errors: `formScale`, `setFormScale`, `GIANT_SCALE` and `shadowScale` do not exist.

- [ ] **Step 2: The shadow hook**

In `src/main/java/com/celestialascent/boss/CelestialBoss.java`, after `stageScale(float)` (line 2647-2652) add:

```java

    /**
     * Client: how much larger than its renderer's own the boss's shadow is drawn now (client.BossRenderer). 1 for every
     * boss: their stage growth leaves the shadow as it is. A boss that grows to another size altogether (the First
     * Ascendant's giant) follows its scale.
     */
    public float shadowScale(float partialTick) {
        return 1f;
    }
```

In `src/main/java/com/celestialascent/client/BossRenderer.java`:

1. After `private final ResourceLocation[] stageTextures;` add:

```java
    /** The shadow's radius the boss was registered with; {@link #render} scales it by {@link CelestialBoss#shadowScale}. */
    private final float baseShadow;
```

2. In the four-argument constructor, after `this.shadowRadius = shadow;` add `this.baseShadow = shadow;`.
3. In `render(...)`, before `super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);` add:

```java
        shadowRadius = baseShadow * entity.shadowScale(partialTick); // read for this entity, after its render
```

- [ ] **Step 3: His scale**

In `src/main/java/com/celestialascent/ascendant/FirstAscendant.java`:

1. Add the imports `net.minecraft.world.entity.EntityDimensions` and `net.minecraft.world.entity.Pose`.
2. Replace the three lines

```java
    /** No stage growth (decision E4h): B3b's ascended form scales him its own way. */
    @Override public float stageSize() { return 1; }
    @Override public float stageScale(float partialTick) { return 1; }
    @Override protected void exportStageSize(BossTimings.Extras x) { x.point("stage_size", new double[]{1.0, 1.0, 1.0, 1.0}); }
```

by

```java
    /**
     * The giant's scale (spec §2.3: from about 3 to about 9 blocks): his form's scale in his ascended form. Model, hitbox
     * and eyes follow it ({@link #formScale}).
     */
    public static final float GIANT_SCALE = 3.0f;
    /**
     * His form's scale (decision C): his own synced value, not the vanilla scale attribute (spec §4.3: the 1.20.x targets
     * lack it). 1 for the knight. Saved as {@code Scale}.
     */
    private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(FirstAscendant.class, EntityDataSerializers.FLOAT);
    /** Client: his form's scale at the end of the last two ticks, to ease his growth between them ({@link #stageScale}). */
    private float formScaleO = 1, formScaleNow = 1;

    /** His form's scale now: 1 as the knight, up to {@link #GIANT_SCALE} as the giant. */
    public float formScale() {
        return entityData.get(SCALE);
    }

    /**
     * His form's scale set (server), kept from 1 to {@link #GIANT_SCALE}: his hitbox, eye height and name tag follow at once
     * ({@link #onSyncedDataUpdated} refreshes his dimensions here and on each client as the value arrives).
     */
    public void setFormScale(float scale) {
        float s = Mth.clamp(scale, 1f, GIANT_SCALE);
        if (entityData.get(SCALE) != s) entityData.set(SCALE, s);
    }

    /** The type's dimensions (0.9 x 3) times his form's scale (2.7 x 9 as the giant). */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        EntityDimensions d = super.getDefaultDimensions(pose);
        return entityData == null ? d : d.scale(formScale());
    }

    /** His scale changed: his dimensions with it, on the server and on each client. */
    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!SCALE.equals(key)) return;
        refreshDimensions();
        if (level().isClientSide && tickCount <= 1) formScaleO = formScaleNow = formScale(); // a giant coming into view: no growth
    }

    /** His form's scale from the last tick, for {@link #stageScale}; then the framework's tick. */
    @Override
    public void tick() {
        formScaleO = formScaleNow;
        formScaleNow = formScale();
        super.tick();
    }

    /** His model's size: his form's scale (no stage growth of the framework's: decision E4h). */
    @Override public float stageSize() { return formScale(); }

    /** His drawn scale, eased between his last two ticks (so the break's growth runs smooth at any frame rate). */
    @Override public float stageScale(float partialTick) { return Mth.lerp(partialTick, formScaleO, formScaleNow); }

    /** His shadow grows with him. */
    @Override public float shadowScale(float partialTick) { return stageScale(partialTick); }

    /** The model's size per stage for the art scripts: the knight's 1 through the realms, the giant's in his ascended form. */
    @Override protected void exportStageSize(BossTimings.Extras x) { x.point("stage_size", new double[]{1.0, 1.0, 1.0, 1.0, GIANT_SCALE}); }
```

3. In `defineSynchedData`, after `b.define(BLADE_ELEMENT, (byte) -1);` add `b.define(SCALE, 1f);`.
4. In `addAdditionalSaveData`, after `if (runId != null) tag.putUUID("RunId", runId);` add `tag.putFloat("Scale", formScale());`.
5. In `readAdditionalSaveData`, after `runId = ...;` add `setFormScale(tag.contains("Scale") ? tag.getFloat("Scale") : 1f);`.

`GIANT_SCALE` as a float: `exportStageSize` writes `(double) 3.0f`, which is exactly 3.0, so the timings file reads `3.0`.

- [ ] **Step 4: The identity test names the scale**

In `src/main/java/com/celestialascent/test/FirstAscendantTests.java`, the identity test's two lines

```java
            DifficultyWiringTests.near(h, 1, k.stageSize(), 1e-9, "no stage growth (decision E4h)");
            DifficultyWiringTests.near(h, 1, k.stageScale(0), 1e-9, "no stage growth (decision E4h)");
```

become

```java
            DifficultyWiringTests.near(h, 1, k.stageSize(), 1e-9, "no stage growth (decision E4h): the knight's scale, 1");
            DifficultyWiringTests.near(h, 1, k.stageScale(0), 1e-9, "no stage growth (decision E4h): the knight's scale, 1");
```

- [ ] **Step 5: His timings**

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`, then `git diff --stat tools/art/timings`
Expected: only `tools/art/timings/first_ascendant.json` changed: its `stage_size` gains `3.0` as a fifth value (check with `git diff tools/art/timings/first_ascendant.json`: the one array grows, nothing else).

Run: `./gradlew runGameTestServer -PtestOnly='timingsfilesarecurrent'`
Expected: passes.

- [ ] **Step 6: His art reads only the four realms' sizes**

Run (before any change to `tools/art`, none in this task): `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/e4h_hash.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t03/before.sha`, then from `tools/art/bosses`: `python -B first_ascendant.py | tail -3`, then the hash again into `after.sha` and `diff before.sha after.sha && echo IDENTICAL`.
Expected: `validate ok` in the script's tail and `IDENTICAL`: his geo, clips, textures and previews regenerate byte-identical with the fifth size (his walk clips read `stage_size[p]` for his four realm looks only, `first_ascendant_anims.py:1361`).

- [ ] **Step 7: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_(scale|hooks):|^b3a_(skeleton|art):'`
Expected: `All 15 required tests passed :)` (b3b_scale 2, b3b_hooks 1, b3a_skeleton 5, b3a_art 7).

- [ ] **Step 8: Mutation checks**

1. In `onSyncedDataUpdated` delete `refreshDimensions();`. Run `^b3b_scale:`. Expected: FAIL, `twice as wide at once: expected 1.8 but was 0.9`. Restore.
2. In `getDefaultDimensions` return `d` unscaled. Run `^b3b_scale:`. Expected: FAIL (`twice as wide at once`). Restore.
3. In `CelestialBoss.shadowScale` return `2f`. Run `^b3b_scale:`. Expected: FAIL, `<boss>: its shadow unchanged`. Restore.
4. In `FirstAscendant.shadowScale` return `1f`. Run `^b3b_scale:`. Expected: FAIL, `his shadow follows his scale: expected 3.0 but was 1.0`. Restore; rerun: 2 pass.

- [ ] **Step 9: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1835 required tests passed :)`.

- [ ] **Step 10: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly ` M src/main/java/com/celestialascent/ascendant/FirstAscendant.java`, ` M src/main/java/com/celestialascent/boss/CelestialBoss.java`, ` M src/main/java/com/celestialascent/client/BossRenderer.java`, ` M src/main/java/com/celestialascent/test/FirstAscendantTests.java`, `?? src/main/java/com/celestialascent/test/AscendedFormTests.java`, ` M tools/art/timings/first_ascendant.json`.

- [ ] **Step 11: Encodings check** (header), with `t03`.

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3b\t03\msg.txt`:

```
B3b Task 3: his synced scale: hitbox, eyes, model and shadow

FirstAscendant.SCALE, his own synced float from 1 to GIANT_SCALE (3),
saved as Scale: his dimensions are the type's scaled by it, refreshed
on the server as it is set and on each client as it arrives; the model
eases between his last two ticks' values, and his shadow follows it
through the new client hook CelestialBoss.shadowScale (1 for the
ten). His timings' stage_size gets the giant's size as a fifth value;
his assets regenerate byte-identical.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/client/BossRenderer.java src/main/java/com/celestialascent/test/FirstAscendantTests.java src/main/java/com/celestialascent/test/AscendedFormTests.java tools/art/timings/first_ascendant.json && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t03/msg.txt`

---

### Task 4: His flight: the finale package, the ascended form set up, hover and bounds

**Spec:** §2.4 ("the ascended form (phase 5, flying)"). **Decisions:** F (no `FlyingBoss`; gravity off, `canFlyToTarget`, a `travel` override, no `BossChaseGoal`, `FinaleMotion`; the bounds; the hover; off a throne home stands in), C (`finaleGround`: never `floor(position())` in flight), D (he never falls: a guard), G (the package `ascendant/finale/`).

The package `com.celestialascent.ascendant.finale` begins. `FinaleHost` is what the finale asks of him beyond `RealmHost` (it extends it, so `RealmHost` stays at 52 methods); `Finale` holds the ascended form's state and runs it each AI step; `FinaleMotion` flies him. A stage-5 knight outside the break's TRANSITION is the ascended form, set up on his first AI step there (BALANCE B3b decision 3): no gravity, the flight's centre fixed (the throne's C, else his home), then completed (the giant's scale, the sky free). Task 5 builds the same state beat by beat in the break's scene; until then the temporary end still ends him at 40 %, and a knight reaches stage 5 only by a load.

He flies by his velocity alone (the `FlyingBoss` pattern): outside scenes, with no attack running and not staggered, he drifts (at most 0.35 a tick) to about 5 blocks above his target's island floor (above the target itself if it flies), 8 blocks (flat) from it toward C, facing it; otherwise he holds. His bounds: within 28 (flat) of C, his feet from C.y + 2 to C.y + 24; a guard puts him back inside each AI step (once a second in a scene), onto the nearest clear spot. `canFlyToTarget()` is true there, so the AI's flying rule never pulses a flier, and his chase goal never walks him.

**Files:**
- Create: `src/main/java/com/celestialascent/ascendant/finale/FinaleHost.java` (LF)
- Create: `src/main/java/com/celestialascent/ascendant/finale/Finale.java` (LF)
- Create: `src/main/java/com/celestialascent/ascendant/finale/FinaleMotion.java` (LF)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: `FinaleHost`, `finale`, `travel`, `canFlyToTarget`, `flies`, `registerGoals`, the AI step, the save)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (LF: `K_FLIGHT_BOUNDS = 132`)
- Test: `src/main/java/com/celestialascent/test/AscendedFlightTests.java` (new, LF, batch `b3b_flight`, 3 tests)

- [ ] **Step 1: The failing tests**

In `src/main/java/com/celestialascent/test/TrialTestKit.java`, after the line `    static final int K_LAMPS_RUN = 129, K_LAMPS_RELOAD = 130, K_LAMPS_CRASH = 131;` add:

```java
    /** B3b (132 up): his flight's bounds on a throne of its own. */
    static final int K_FLIGHT_BOUNDS = 132;
```

Create `src/main/java/com/celestialascent/test/AscendedFlightTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.FinaleMotion;
import com.celestialascent.boss.BossAi;
import com.celestialascent.effects.GroundedEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** His flight in his ascended form (spec §2.4; decision F). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendedFlightTests {
    static final String FLIGHT = "b3b_flight";

    /**
     * A knight loaded straight into stage 5 is the ascended form at his first AI step (no break ran): no gravity, the
     * giant's scale, the sky free, flying (the AI's flying rule off), saved as such. He does not walk: he drifts to about 5
     * above his target's floor, 8 blocks from it toward his home, and holds there.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLIGHT, timeoutTicks = 200)
    public static void aKnightLoadedIntoStageFiveIsTheFlyingGiant(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 13.5));
        AscendantKitTests.target(h, k, p);
        h.runAfterDelay(3, () -> {
            h.assertTrue(k.isNoGravity(), "no gravity in his ascended form");
            h.assertTrue(k.flies(), "he flies: the AI's flying rule is off");
            h.assertTrue(k.finale().ascended() && k.finale().skyFree(), "his form complete: the sky free");
            DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.formScale(), 1e-6, "the giant");
            CompoundTag t = k.saveWithoutId(new CompoundTag());
            h.assertTrue(t.getBoolean("Ascended") && t.getBoolean("SkyFree"), "saved as Ascended and SkyFree");
        });
        h.runAfterDelay(90, () -> {
            // Home's centre (8.5, 8.5); the target at (8.5, 13.5) on the floor (its top y 2): 8 toward home, 5 up.
            Vec3 spot = h.absoluteVec(new Vec3(8.5, 2 + FinaleMotion.HOVER_HEIGHT, 13.5 - FinaleMotion.HOVER_OFFSET));
            h.assertTrue(k.position().distanceTo(spot) < 0.5, "hovering at " + h.relativeVec(k.position()) + ", not near " + h.relativeVec(spot));
            h.assertTrue(k.getNavigation().isDone(), "no path walked: his chase goal stays off");
            h.succeed();
        });
    }

    /**
     * On a throne: with nothing to chase he holds where he is (no gravity: he never sinks); put out of his bounds he is back
     * inside at his next AI step: within 28 (flat) of C, his feet from C.y + 2 to C.y + 24, his body clear.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLIGHT, timeoutTicks = 200)
    public static void heNeverFallsAndStaysInHisBounds(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_FLIGHT_BOUNDS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        double[] y = new double[1];
        h.runAfterDelay(3, () -> {
            k.teleportTo(c.getX() + 0.5, c.getY() + 10, c.getZ() + 0.5);
            y[0] = k.getY();
        });
        h.runAfterDelay(43, () -> {
            DifficultyWiringTests.near(h, y[0], k.getY(), 0.05, "held 10 up for 40 ticks: no fall");
            // 30.5 out: past his 28, still inside the arena's forced chunks (to C.x + 31), where he ticks.
            k.teleportTo(c.getX() + 30.5, c.getY() + 40, c.getZ() + 0.5);
        });
        h.runAfterDelay(46, () -> {
            double flat = Math.hypot(k.getX() - (c.getX() + 0.5), k.getZ() - (c.getZ() + 0.5));
            h.assertTrue(flat <= FinaleMotion.FLIGHT_RADIUS + 1e-6, "back within 28 of C: " + flat);
            h.assertTrue(k.getY() <= c.getY() + FinaleMotion.FLIGHT_CEILING + 1e-6, "under his ceiling: " + (k.getY() - c.getY()));
            AscendantKitTests.clearBody(h, k, "after the guard");
            k.teleportTo(c.getX() + 0.5, c.getY() - 20, c.getZ() + 0.5);
        });
        h.runAfterDelay(49, () -> {
            h.assertTrue(k.getY() >= c.getY() + FinaleMotion.FLIGHT_FLOOR - 1e-6, "above his floor again: " + (k.getY() - c.getY()));
            h.succeed();
        });
    }

    /**
     * In stage 5 a flying player near him is left to fly: no grounding pulse, no Grounded, however long it flies (the AI's
     * flying rule would answer it in the realms: he has no anti-air move).
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLIGHT, timeoutTicks = 200)
    public static void noGroundingPulseForAFlierInStageFive(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 6, 13.5));
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        AscendantKitTests.target(h, k, p);
        h.runAfterDelay(BossAi.HIGH_TICKS + 60, () -> {
            h.assertFalse(p.hasEffect(GroundedEffect.GROUNDED), "no Grounded for a flier in his stage 5");
            h.assertTrue(p.getAbilities().flying, "still flying");
            h.succeed();
        });
    }
}
```

`BossAi.HIGH_TICKS` is public (codemap: 60); if it is not public, use 60 and say so.

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_flight:'`
Expected: compile errors: the package `com.celestialascent.ascendant.finale`, `flies()` and `finale()` do not exist.

- [ ] **Step 2: `FinaleHost`**

Create `src/main/java/com/celestialascent/ascendant/finale/FinaleHost.java` (LF):

```java
package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.realm.RealmHost;
import net.minecraft.world.phys.Vec3;

/**
 * What his ascended form (its state {@link Finale}, its flight {@link FinaleMotion}, its moves) asks of the First
 * Ascendant beyond what his realms ask ({@link RealmHost}); he implements it. The framework's own public calls (his
 * scene, navigation, gravity, size, target) come through {@link RealmHost#boss()}.
 */
public interface FinaleHost extends RealmHost {
    /** His ascended form's state, one for his whole life. */
    Finale finale();

    /** His form's scale: 1 the knight, up to FirstAscendant.GIANT_SCALE. */
    float formScale();

    void setFormScale(float scale);

    /** Moves him by {@code by} with vanilla's collision (MoverType.SELF): a scripted move, never through a block. */
    void moveSelf(Vec3 by);
}
```

- [ ] **Step 3: `Finale`**

Create `src/main/java/com/celestialascent/ascendant/finale/Finale.java` (LF):

```java
package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.ZoneGround;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The First Ascendant's ascended form (spec §2.3, §2.4; decisions C, D, F): what his stage 5 keeps and what it does on
 * each of his AI steps ({@link #step}). One for his whole life, made in his registerAttacks, which the framework's
 * constructor calls before his own fields are initialised: the constructor only stores the host and makes the flight,
 * and nothing here reads the host before his first AI step.
 * <p>A stage-5 knight outside the break's TRANSITION is the ascended form: his first AI step there sets it up
 * ({@link #ascend}: no gravity, the flight's centre fixed) and completes it ({@link #settle}: the giant's scale, the sky
 * free), so a knight loaded straight into stage 5 (a summon, the tests, the survey, the bench) is the flying giant at once.
 */
public final class Finale {
    private final FinaleHost host;
    private final FinaleMotion motion;
    /** Saved ({@code Ascended}): his ascended form was set up (the break began, or he came past it). */
    private boolean ascended;
    /**
     * Not saved: the setup applied to this entity since it was made or loaded (no gravity, the flight's centre), so a
     * reload applies it again on his first AI step.
     */
    private boolean applied;
    /** Saved ({@code SkyFree}): the sky is free of his binding (SkyBinding lets fliers go). */
    private boolean skyFree;
    /** The flight's centre, fixed as he ascends: the throne's C, else his home. */
    private BlockPos centre = BlockPos.ZERO;
    private boolean onThrone;

    public Finale(FinaleHost host) {
        this.host = host;
        this.motion = new FinaleMotion(host, this);
    }

    public boolean ascended() {
        return ascended;
    }

    public boolean skyFree() {
        return skyFree;
    }

    public FinaleMotion motion() {
        return motion;
    }

    /** The flight's centre: the throne's C when he ascended on one (its floor's top at C.y - 1), else his home. */
    public BlockPos centre() {
        return applied ? centre : liveCentre();
    }

    /** Whether he fights over a Zenith throne (its islands, its seams). */
    public boolean onThrone() {
        return applied ? onThrone : host.throne() != null;
    }

    private BlockPos liveCentre() {
        BlockPos c = host.throne();
        return c != null ? c : host.home();
    }

    /**
     * One of his AI steps in stage 5, after the framework's (scenes included); nothing before. The setup once per life,
     * the form completed outside the break's scene, then his flight ({@link FinaleMotion#tick}).
     */
    public void step(@Nullable LivingEntity target) {
        if (host.phase() < FirstAscendant.ASCENDED) return;
        if (!applied) ascend();
        if (!host.boss().inTransition()) settle();
        motion.tick(target);
    }

    /** His ascended form set up: no gravity, still, the flight's centre fixed. */
    private void ascend() {
        centre = liveCentre();
        onThrone = host.throne() != null;
        applied = true;
        ascended = true;
        host.boss().setNoGravity(true);
        host.setDeltaMovement(Vec3.ZERO);
        host.resetFallDistance();
        host.boss().getNavigation().stop();
    }

    /** His form complete: the giant's scale, the sky free. Idempotent: every AI step outside the break's scene. */
    private void settle() {
        if (host.formScale() < FirstAscendant.GIANT_SCALE) host.setFormScale(FirstAscendant.GIANT_SCALE);
        skyFree = true;
    }

    /**
     * The ground a stage-5 zone lies on under {@code p} (decision C: never his own height, never floor(position()), which
     * looks from his height in flight): on a throne the floor's height, C.y (every island's top is the floor's, and a
     * zone over a gap is drawn at that height); off a throne the ground under the point, looked for from just over it, 32
     * deep, else C.y.
     */
    public Vec3 finaleGround(Vec3 p) {
        BlockPos c = centre();
        if (onThrone()) return new Vec3(p.x, c.getY(), p.z);
        double y = ZoneGround.groundUnder(host.level(), p.x, p.z, p.y + 0.5, 32);
        return new Vec3(p.x, Double.isNaN(y) ? c.getY() : y, p.z);
    }

    /** {@code Ascended}, {@code SkyFree}. */
    public void save(CompoundTag tag) {
        tag.putBoolean("Ascended", ascended);
        tag.putBoolean("SkyFree", skyFree);
    }

    /** A load: what was saved; the setup is applied again on his next AI step in stage 5. */
    public void load(CompoundTag tag) {
        ascended = tag.getBoolean("Ascended");
        skyFree = tag.getBoolean("SkyFree");
        applied = false;
    }
}
```

`ZoneGround.groundUnder(Level, double x, double z, double feetY, int depth)` is the signature `VoidRealm.holeMiddle` calls (`ZoneGround.groundUnder(host.level(), m.x, m.z, host.getY(), 16)`); if it differs, adapt and say so.

- [ ] **Step 4: `FinaleMotion`**

Create `src/main/java/com/celestialascent/ascendant/finale/FinaleMotion.java` (LF):

```java
package com.celestialascent.ascendant.finale;

import com.celestialascent.boss.CelestialBoss;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * His flight in his ascended form (decision F), by his velocity alone (FirstAscendant.travel moves him by it with
 * collision and keeps 0.91 of it, as FlyingBoss). Outside scenes, with no attack running and not staggered, he drifts to
 * his hover spot ({@link #hoverSpot}) facing his target; otherwise he holds. A guard keeps him in his bounds
 * ({@link #guard}): each AI step, once a second in a scene.
 */
public final class FinaleMotion {
    /** His bounds: within 28 (flat) of the centre; his feet from its y + 2 to its y + 24. */
    public static final double FLIGHT_RADIUS = 28;
    public static final int FLIGHT_FLOOR = 2, FLIGHT_CEILING = 24;
    /** The zenith: the centre + (0, 20, 0), where the Last Ascension charges. */
    public static final int ZENITH_HEIGHT = 20;
    /** His hover: 5 above his target's floor (or above the target itself if it flies), 8 (flat) from it toward C. */
    public static final double HOVER_HEIGHT = 5, HOVER_OFFSET = 8;
    /** At most this far a tick toward his hover spot; holding, he keeps this share of his speed a tick. */
    public static final double DRIFT = 0.35, HOLD = 0.6;
    /** In a scene the guard looks once a second. */
    public static final int SCENE_GUARD_EVERY = 20;

    private final FinaleHost host;
    private final Finale finale;

    FinaleMotion(FinaleHost host, Finale finale) {
        this.host = host;
        this.finale = finale;
    }

    /** One AI step of his flight: the guard, then the drift or the hold. */
    public void tick(@Nullable LivingEntity target) {
        CelestialBoss b = host.boss();
        if (b.inScene()) {
            if (b.tickCount % SCENE_GUARD_EVERY == 0) guard();
            return;
        }
        guard();
        if (b.isStaggered() || b.currentAttack() != null || target == null || !target.isAlive()) {
            hold();
            return;
        }
        Vec3 to = hoverSpot(target).subtract(host.position());
        double d = to.length();
        host.setDeltaMovement(d > DRIFT ? to.scale(DRIFT / d) : to);
        host.holdFacing(target.position());
    }

    /** Whether a target flies: it glides, or flies as a creative or set flier. */
    public static boolean aloft(LivingEntity t) {
        return t.isFallFlying() || (t instanceof Player p && p.getAbilities().flying);
    }

    /**
     * Where he hovers for {@code t}: {@link #HOVER_HEIGHT} over its floor ({@link Finale#finaleGround}; over the target
     * itself if it flies), {@link #HOVER_OFFSET} (flat) from it toward the centre (away from him for a target on the
     * centre's column), inside his bounds ({@link #clamp}).
     */
    public Vec3 hoverSpot(LivingEntity t) {
        Vec3 c = Vec3.atBottomCenterOf(finale.centre());
        Vec3 dir = new Vec3(c.x - t.getX(), 0, c.z - t.getZ());
        if (dir.lengthSqr() < 1) dir = new Vec3(host.getX() - t.getX(), 0, host.getZ() - t.getZ());
        dir = dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, -1) : dir.normalize();
        double base = aloft(t) ? t.getY() : finale.finaleGround(t.position()).y;
        return clamp(new Vec3(t.getX() + dir.x * HOVER_OFFSET, base + HOVER_HEIGHT, t.getZ() + dir.z * HOVER_OFFSET));
    }

    /** {@code p} brought inside his bounds: flat onto the 28 circle round the centre, its height between floor and ceiling. */
    public Vec3 clamp(Vec3 p) {
        BlockPos cb = finale.centre();
        double cx = cb.getX() + 0.5, cz = cb.getZ() + 0.5, dx = p.x - cx, dz = p.z - cz, d = Math.hypot(dx, dz);
        if (d > FLIGHT_RADIUS) {
            dx *= FLIGHT_RADIUS / d;
            dz *= FLIGHT_RADIUS / d;
        }
        double y = Math.max(cb.getY() + FLIGHT_FLOOR, Math.min(cb.getY() + FLIGHT_CEILING, p.y));
        return new Vec3(cx + dx, y, cz + dz);
    }

    public boolean inBounds(Vec3 p) {
        return clamp(p).distanceToSqr(p) < 1e-6;
    }

    /**
     * He is put back inside his bounds when he is out of them (decision D: he never falls in stage 5): onto the nearest
     * spot inside, then a block at a time toward the centre until his body is clear there (a gate's pillar at the rim),
     * at rest, his fall forgotten.
     */
    public void guard() {
        Vec3 at = host.position();
        if (inBounds(at)) return;
        Vec3 to = clamp(at);
        Vec3 c = clamp(Vec3.atBottomCenterOf(finale.centre()).add(0, FLIGHT_FLOOR + 1, 0));
        AABB box = host.getBoundingBox();
        for (int i = 0; i < (int) FLIGHT_RADIUS && !host.level().noCollision(host.boss(), box.move(to.subtract(at))); i++) {
            Vec3 in = c.subtract(to);
            to = in.length() <= 1 ? c : to.add(in.normalize());
        }
        host.teleportTo(to.x, to.y, to.z);
        host.setDeltaMovement(Vec3.ZERO);
        host.resetFallDistance();
    }

    private void hold() {
        host.setDeltaMovement(host.boss().getDeltaMovement().scale(HOLD));
    }
}
```

- [ ] **Step 5: `FirstAscendant` flies**

In `src/main/java/com/celestialascent/ascendant/FirstAscendant.java`:

1. Imports: `com.celestialascent.ascendant.finale.Finale`, `com.celestialascent.ascendant.finale.FinaleHost`, `com.celestialascent.boss.BossChaseGoal`.
2. The class declaration `public class FirstAscendant extends CelestialBoss implements RunLinked, RealmHost {` becomes `public class FirstAscendant extends CelestialBoss implements RunLinked, FinaleHost {` (`FinaleHost` extends `RealmHost`).
3. In `registerAttacks()`, after `voids = new VoidRealm(this);` add `finale = new Finale(this);`, and add to its javadoc: "His ascended form's state ({@link Finale}) is made here too."
4. After the field block `private ElementsRealm elements; ... private VoidRealm voids;` add:

```java
    /** His ascended form (stage 5), one for his whole life: made in {@link #registerAttacks}, so it has no initialiser. */
    private Finale finale;
```

5. After `public int realmUp() {...}` add:

```java
    @Override
    public Finale finale() {
        return finale;
    }

    @Override
    public void moveSelf(Vec3 by) {
        move(MoverType.SELF, by);
    }

    /** Whether he flies now: his ascended form (the AI's flying rule is off for him then). For the tests. */
    public boolean flies() {
        return canFlyToTarget();
    }

    /** In his ascended form he flies after fliers (decision F): the AI's flying rule never grounds them. */
    @Override
    protected boolean canFlyToTarget() {
        return phase() >= ASCENDED && finale.ascended();
    }

    /** In his ascended form he flies by his velocity alone (as FlyingBoss), moved with collision, keeping 0.91 of it. */
    @Override
    public void travel(Vec3 input) {
        if (!canFlyToTarget()) {
            super.travel(input);
            return;
        }
        move(MoverType.SELF, getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(0.91));
    }

    /**
     * The framework's goals, but his chase walks only the knight (decision F): in his ascended form he flies
     * ({@link Finale}). The framework's constructor calls this before his fields exist: the goal reads them when it runs.
     */
    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.removeAllGoals(g -> g instanceof BossChaseGoal);
        goalSelector.addGoal(2, new BossChaseGoal(this) {
            @Override
            public boolean canUse() {
                return !canFlyToTarget() && super.canUse();
            }
        });
    }
```

6. `customServerAiStep()` becomes (the `pastTheBreak` branch stays until Task 5):

```java
    @Override
    protected void customServerAiStep() {
        if (pastTheBreak() && !isDeadOrDying()) {
            hurt(damageSources().genericKill(), Float.MAX_VALUE);
            return;
        }
        super.customServerAiStep();
        finale.step(getTarget());
        syncBlade();
    }
```

and its javadoc gains: "In stage 5 his ascended form takes its step after the framework's ({@link Finale#step})."
7. In `addAdditionalSaveData`, after `tag.putFloat("Scale", formScale());` add `finale.save(tag);`; in `readAdditionalSaveData`, after the `setFormScale(...)` line add `finale.load(tag);`.

`MoverType` is imported already (`stepTo` uses it). `canFlyToTarget()` reads `finale`, which is null only inside the framework's constructor (before `registerAttacks`); the goal's `canUse` and `travel` run long after.

- [ ] **Step 6: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_(flight|scale|hooks):|^b3a_(kit|skeleton):'`
Expected: `All 30 required tests passed :)` (b3b_flight 3, b3b_scale 2, b3b_hooks 1, b3a_kit 19, b3a_skeleton 5).

If `aKnightLoadedIntoStageFiveIsTheFlyingGiant` misses its spot by a little: print `k.position()` and the spot each 10 ticks into the scratch log; the drift is 0.35 a tick over some 6 blocks, so 90 ticks leaves a wide margin. Fix the flight, not the test's numbers.

- [ ] **Step 7: Mutation checks**

1. `canFlyToTarget()` returns `false`. Run `^b3b_flight:`. Expected: FAIL in `noGroundingPulseForAFlierInStageFive` (`no Grounded for a flier in his stage 5`: the AI's rule pulses the flier) and in `aKnightLoadedIntoStageFiveIsTheFlyingGiant` (`he flies`). Restore.
2. In `Finale.ascend` delete `host.boss().setNoGravity(true);`. Run `^b3b_flight:`. Expected: FAIL in `aKnightLoadedIntoStageFiveIsTheFlyingGiant` (`no gravity in his ascended form`). His `travel` moves him by his velocity alone (gravity applies only in `LivingEntity.travel`), so `heNeverFallsAndStaysInHisBounds` still holds him 10 up. Restore.
3. In `FinaleMotion.tick` delete the second `guard();` (the one outside scenes). Run `^b3b_flight:`. Expected: FAIL, `back within 28 of C`. Restore; rerun: 3 pass.

- [ ] **Step 8: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1838 required tests passed :)`.

- [ ] **Step 9: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly ` M src/main/java/com/celestialascent/ascendant/FirstAscendant.java`, `?? src/main/java/com/celestialascent/ascendant/finale/`, ` M src/main/java/com/celestialascent/test/TrialTestKit.java`, `?? src/main/java/com/celestialascent/test/AscendedFlightTests.java`.

- [ ] **Step 10: Encodings check** (header), with `t04`.

- [ ] **Step 11: Commit**

Message file `...\scratchpad\b3b\t04\msg.txt`:

```
B3b Task 4: his flight: the finale package, hover and bounds

ascendant/finale: FinaleHost (what the finale asks of him beyond
RealmHost), Finale (his ascended form's state, set up lazily for a
stage-5 knight outside the break's scene: no gravity, the giant's
scale, the sky free; saved as Ascended and SkyFree) and FinaleMotion
(velocity flight: a drift of at most 0.35 a tick to 5 above his
target's floor, 8 toward C; a guard into his bounds, 28 flat, C.y + 2
to + 24). He flies: no flying rule, no chase goal, travel by velocity.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/ascendant/finale src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/AscendedFlightTests.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t04/msg.txt`

---

## Phase D: the break and the islands

### Task 5: The break begins his ascended form: the temporary end goes, the 140-tick scene, its beats, the sky freed

**Spec:** §2.1 (the break: a TRANSITION of 140 ticks, 60 plain), §2.3 (the scene: the armour shatters, he grows; "The sky is free"), §2.5 (the binding ends at the break). **Decisions:** A (the temporary end goes; every user rewritten), B1 (his 140/60), D (the timeline, a save mid-break), F (he never falls).

The temporary end goes: `ENDS_AT_BREAK`, `pastTheBreak`, the `finalDamage` override and `customServerAiStep`'s branch (the override stays, with `syncBlade()`: the final review's M1). At 40 % he now enters stage 5 through a TRANSITION of 140 ticks (60 with cinematic scenes off): his `transitionTicks` override, which the timings export writes as `transitionByStage` and the load's clamp honours.

The break's beats run from his AI step, keyed to the scene's start (`sceneStart()`, synced and resumed by a load), each once and in order (BALANCE B3b decision 4; coordinator's answer A4, which replaces decision D's `laterUnlessDead`). In ticks of the cinematic scene (plain: × 60 / 140, rounded, `Finale.beat`):

| Tick | Beat (this task) |
|---|---|
| 0 | `onPhaseChange` has torn his realm down (as built); his ascended form is set up (no gravity, still) and he begins to rise: 2 above his spot where his grown body fits there and his spot is neither over a seam nor within 3 of one, else to C + (0, 3, 0) (`Finale.liftTarget`, BALANCE B3b decision 5) |
| 0 to 36 | the lift, eased, by scripted moves with collision |
| 10 to 40 | his plates burst: gold shards round his shoulders and hips every 5 ticks, a crack at 10 (the plate bones hide on the client: Task 16) |
| 40 to 100 | he grows from 1 to `GIANT_SCALE`, eased; at 40 a body that would not fit where the lift left him goes to C + (0, 3, 0) first (open sky) |
| 100 | **the sky is free**: the action-bar line "The sky is free" / "Der Himmel ist frei" to every player in the arena's box (off a throne: near him), and `SkyBinding` lets fliers go from this beat on (`FirstAscendant.skyFree()`), no longer from the scene's start |
| 140 | the scene ends; his ascended form's AI starts |

Task 6 adds the seams (68: players on seams moved; 70 to 100: the seams break). A knight saved mid-break and loaded again finishes what is left at once on his first AI step: the giant's scale, the sky free (and, from Task 6, the seams), with no lift, while the rest of the scene plays out (decision D: only a knight outside a run meets this).

Every user of the temporary end is rewritten (decision A): `ZenithTestKit.defeat` now loads him as the break leaves him (`ascended`) and kills him at 4 % in stage 5 (a capped blow takes about 4.6 % of his max health through his armour, so 5 % would leave him standing); `EchoTests.echoesVanishAsHeDies` kills him outright; `FirstAscendantTests`' two break tests become the break's; `SkyTests.releasedOnEveryWayOut` frees the sky with `SkyFree`; `RageTests` restores his case at stage index 4; `AttackSurvey.lastStage` walks his stage 5; `Showcase.b3aDeath` kills him in his ascended form.

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: the temporary end removed; `BREAK_TICKS`, `transitionTicks`, `skyFree`; javadocs)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/Finale.java` (LF: the break's beats, the lift, the sky freed, the resume)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/FinaleMotion.java` (LF: the scene's guard waits for the lift)
- Modify: `src/main/java/com/celestialascent/ascendant/SkyBinding.java` (LF: bound until his sky is free)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `src/main/java/com/celestialascent/datagen/LangGenDe.java` (CRLF: `message.celestialascent.zenith.sky_free`)
- Modify: `src/main/java/com/celestialascent/client/Showcase.java` (CRLF: `b3aDeath`)
- Modify (tests, LF): `ZenithTestKit.java` (`defeat`, `ascended`), `FirstAscendantTests.java` (the break's two tests), `SkyTests.java` (`releasedOnEveryWayOut`), `ZenithFlowTests.java` and `ZenithRunTests.java` (texts), `AscendantTextTests.java` (the key, 58), `RageTests.java` (his case), `AttackSurvey.java` (`lastStage`), `AscendantKitTests.java` (the survey's last stage), `EchoTests.java` (`echoesVanishAsHeDies` kills him), `TrialTestKit.java` (`K_BREAK_LIFT` 133, `K_BREAK_RISE` 134, `K_BREAK_SKY` 135, `K_BREAK_RELOAD` 136, `K_BREAK_PLAIN` 137)
- Modify: `tools/art/timings/first_ascendant.json` (regenerated: `transitionByStage`)
- Modify: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json` (runData)
- Test: `src/main/java/com/celestialascent/test/BreakTests.java` (new, LF, batches `b3b_break` 4 tests and `b3b_break_plain` 1 test)

- [ ] **Step 1: The failing tests**

In `TrialTestKit.java`, after `K_FLIGHT_BOUNDS = 132;` add:

```java
    /** His break on a throne: the lift over C, the rise in place, the sky freed in a run, a reload mid-break, plain scenes. */
    static final int K_BREAK_LIFT = 133, K_BREAK_RISE = 134, K_BREAK_SKY = 135, K_BREAK_RELOAD = 136, K_BREAK_PLAIN = 137;
```

Create `src/main/java/com/celestialascent/test/BreakTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.ModConfig;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.ascendant.finale.Finale;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.zenith.ZenithArena;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The armour break (spec §2.1, §2.3, §2.5; decisions A, B1, D): the 140-tick scene and its beats. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BreakTests {
    static final String BREAK = "b3b_break";
    /** Cinematic scenes off (a batch of its own: the config is the server's). */
    static final String BREAK_PLAIN = "b3b_break_plain";

    /** Ticks since the running scene began (0 on the step that began it), or -1 outside his break. */
    static long breakTick(FirstAscendant k) {
        return k.phase() == FirstAscendant.ASCENDED && k.inTransition() ? k.level().getGameTime() - k.sceneStart() : -1;
    }

    /**
     * At 40 % his break begins: a TRANSITION of 140 ticks into stage 5 (his own; the realm changes stay 70), written to his
     * timings as transitionByStage. Standing at the central island's edge (9 out, the seam at 10 within 3) he rises to
     * C + 3 by tick 36, the giant's scale growing from tick 40 to 100; no gravity from its first tick, untouchable through
     * it; after it he flies, held over C (no target).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BREAK, timeoutTicks = 300)
    public static void theBreakLiftsAndGrowsHim(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_BREAK_LIFT);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        CoreTests.eq(h, 140, k.transitionTicks(FirstAscendant.ASCENDED, true), "his break: 140");
        CoreTests.eq(h, 60, k.transitionTicks(FirstAscendant.ASCENDED, false), "60 with scenes off");
        CoreTests.eq(h, 70, k.transitionTicks(FirstAscendant.VOID, true), "a realm change: 70");
        JsonObject byStage = BossTimings.of(k).getAsJsonObject("scenes").getAsJsonObject("transitionByStage");
        h.assertTrue(byStage != null && byStage.size() == 1 && byStage.getAsJsonObject("5").get("cinematic").getAsInt() == 140
                && byStage.getAsJsonObject("5").get("plain").getAsInt() == 60, "his timings: the break's own lengths, stage 5 only: " + byStage);
        Vec3 high = Vec3.atBottomCenterOf(c).add(0, Finale.LIFT_HIGH, 0);
        boolean[] seen = new boolean[4];
        double[] lastY = {Double.NaN};
        h.runAfterDelay(3, () -> {
            k.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 9.5);
            k.setHealth(k.getMaxHealth() * 0.39f);
        });
        h.onEachTick(() -> {
            long t = breakTick(k);
            if (t >= 1 && t <= Finale.LIFT_END) {
                h.assertTrue(Double.isNaN(lastY[0]) || k.getY() >= lastY[0] - 1e-6, "the lift only rises: " + lastY[0] + " to " + k.getY());
                lastY[0] = k.getY();
            }
            if (t == 1) {
                seen[0] = true;
                CoreTests.eq(h, 140, k.sceneLength(), "a 140-tick scene");
                h.assertTrue(k.isNoGravity(), "no gravity from the break's start");
                h.assertTrue(k.finale().liftGoal().distanceTo(high) < 1e-6, "near a seam: he rises over C, not " + k.finale().liftGoal());
                h.assertFalse(k.isDeadOrDying(), "the blow past 40 % is a hit, no death");
            } else if (t == Finale.LIFT_END + 1) {
                seen[1] = true;
                h.assertTrue(k.position().distanceTo(high) < 0.1, "risen to C + 3 by the lift's end: " + h.relativeVec(k.position()));
                DifficultyWiringTests.near(h, 1, k.formScale(), 1e-6, "not grown yet");
            } else if (t == (Finale.GROW_FROM + Finale.GROW_TO) / 2) {
                seen[2] = true;
                DifficultyWiringTests.near(h, 1 + (FirstAscendant.GIANT_SCALE - 1) / 2, k.formScale(), 1e-3, "half grown halfway");
            } else if (t == Finale.GROW_TO) {
                seen[3] = true;
                DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.formScale(), 1e-6, "the giant at 100");
                h.assertTrue(k.finale().skyFree(), "the sky free at 100");
            }
        });
        h.runAfterDelay(3 + 2 + 140 + 10, () -> {
            for (int i = 0; i < 4; i++) h.assertTrue(seen[i], "beat " + i + " seen");
            h.assertFalse(k.inScene(), "the scene over");
            CoreTests.eq(h, FirstAscendant.ASCENDED, k.phase(), "stage 5");
            h.assertTrue(k.flies(), "he flies");
            DifficultyWiringTests.near(h, k.getMaxHealth() * 0.39f, k.getHealth(), 1, "untouched through the scene");
            h.assertTrue(k.position().distanceTo(high) < 0.5, "held over C with no target: " + h.relativeVec(k.position()));
            AscendantKitTests.clearBody(h, k, "after the break");
            h.succeed();
        });
    }

    /**
     * The lift's rule (decision D): 2 above his spot where his grown body (2.7 x 9) fits and no seam lies within 3; else
     * over C: a block in the grown body's way, or a seam near. In the middle of the south island he rises in place.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BREAK, timeoutTicks = 300)
    public static void farFromTheSeamsHeRisesInPlace(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_BREAK_RISE);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        Vec3 spot = new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 19.5);
        Vec3 high = Vec3.atBottomCenterOf(c).add(0, Finale.LIFT_HIGH, 0);
        h.runAfterDelay(3, () -> {
            k.teleportTo(spot.x, spot.y, spot.z);
            h.assertTrue(k.finale().liftTarget().distanceTo(spot.add(0, Finale.LIFT, 0)) < 1e-6, "the island's middle: 2 above his spot");
            BlockPos block = BlockPos.containing(spot.x, spot.y + 7, spot.z);
            level.setBlock(block, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            h.assertTrue(k.finale().liftTarget().distanceTo(high) < 1e-6, "a block in his grown body's way: over C");
            level.setBlock(block, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            k.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 9.5);
            h.assertTrue(k.finale().liftTarget().distanceTo(high) < 1e-6, "a seam within 3: over C");
            k.teleportTo(spot.x, spot.y, spot.z);
            k.setHealth(k.getMaxHealth() * 0.39f);
        });
        h.onEachTick(() -> {
            if (breakTick(k) != Finale.LIFT_END + 1) return;
            h.assertTrue(k.position().distanceTo(spot.add(0, Finale.LIFT, 0)) < 0.1, "risen in place: " + h.relativeVec(k.position()));
            h.succeed();
        });
    }

    /**
     * In a run: the sky stays bound through the break's first 100 ticks and is free from tick 100, with the line "The sky
     * is free" on the action bar of the player in the arena.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BREAK, timeoutTicks = 400)
    public static void theSkyIsFreeAtItsBeat(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_BREAK_SKY, altar, List.of(), p);
        boolean[] struck = {false}, before = {false};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.isDeadOrDying()) return;
            if (!struck[0]) {
                struck[0] = true;
                k.setHealth(k.getMaxHealth() * 0.39f);
                return;
            }
            long t = breakTick(k);
            if (t == Finale.SKY_FREE - 2) {
                before[0] = true;
                h.assertTrue(SkyBinding.bound(p), "still bound before the beat");
                h.assertFalse(k.skyFree(), "not free yet");
            } else if (t == Finale.SKY_FREE + 1) {
                h.assertTrue(before[0], "checked before the beat");
                h.assertTrue(k.skyFree(), "free from the beat on");
                h.assertFalse(SkyBinding.bound(p), "the sky is free");
                h.assertTrue(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.zenith.sky_free"), "the line on the action bar");
                h.succeed();
            }
        });
    }

    /**
     * A knight saved in the middle of his break and loaded again (decision D: only a knight outside a run meets this):
     * the rest of his 140-tick scene (not the 70 a realm change is clamped to), and his first AI step finishes what was
     * left at once (the giant's scale, the sky free) where he stands.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BREAK, timeoutTicks = 300)
    public static void aBreakResumedAfterAReloadFinishesAtOnce(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_BREAK_RELOAD);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        FirstAscendant[] back = {null};
        Vec3[] at = {null};
        h.runAfterDelay(3, () -> k.setHealth(k.getMaxHealth() * 0.39f));
        h.onEachTick(() -> {
            if (back[0] != null) return;
            if (breakTick(k) != 50) return;
            h.assertTrue(k.formScale() > 1 && k.formScale() < 1.5, "10 ticks into his growth: barely grown, " + k.formScale());
            CompoundTag tag = k.saveWithoutId(new CompoundTag());
            at[0] = k.position();
            k.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // as a chunk unload does: remove() is not called
            for (WarningZone z : level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c))) z.discard();
            FirstAscendant b = Ascendant.FIRST_ASCENDANT.get().create(level);
            b.load(tag);
            h.assertTrue(level.addFreshEntity(b), "loaded again");
            TrialTestKit.afterTest(h, b::discard);
            AiRuleTests.idle(b);
            back[0] = b;
        });
        h.runAfterDelay(3 + 2 + 50 + 3, () -> {
            FirstAscendant b = back[0];
            h.assertTrue(b != null, "reloaded at tick 50");
            h.assertTrue(b.inTransition() && b.phase() == FirstAscendant.ASCENDED, "still in his break");
            h.assertTrue(b.sceneTicksLeft() > CelestialBoss.TRANSITION_TICKS, "the rest of his 140, not clamped to 70: " + b.sceneTicksLeft());
            DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, b.formScale(), 1e-6, "grown at once");
            h.assertTrue(b.finale().skyFree(), "the sky free at once");
            h.assertTrue(b.position().distanceTo(at[0]) < 0.5, "no lift after a reload: where he was");
        });
        h.runAfterDelay(3 + 2 + 140 + 10, () -> {
            h.assertFalse(back[0].inScene(), "the scene ran out");
            h.assertTrue(back[0].flies(), "his ascended form");
            h.succeed();
        });
    }

    /** With cinematic scenes off his break takes 60 ticks, every beat scaled by 60 / 140: the sky free at 43, not 42. */
    @GameTest(template = CoreTests.FLOOR, batch = BREAK_PLAIN, timeoutTicks = 200)
    public static void thePlainBreakTakesSixty(GameTestHelper h) {
        TrialTestKit.configForBatch(ModConfig.CINEMATIC_SCENES, false);
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_BREAK_PLAIN);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        int sky = Finale.beat(Finale.SKY_FREE, 60);
        CoreTests.eq(h, 43, sky, "100 x 60 / 140, rounded");
        h.runAfterDelay(3, () -> k.setHealth(k.getMaxHealth() * 0.39f));
        h.onEachTick(() -> {
            long t = breakTick(k);
            if (t == 1) CoreTests.eq(h, 60, k.sceneLength(), "a 60-tick scene");
            if (t == sky - 1) h.assertFalse(k.finale().skyFree(), "not free at 42");
            if (t == sky) {
                h.assertTrue(k.finale().skyFree(), "free at 43");
                DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.formScale(), 1e-6, "grown by then (100 scaled: 43)");
                h.succeed();
            }
        });
    }

    @AfterBatch(batch = BREAK_PLAIN)
    public static void restoreScenes(ServerLevel level) {
        TrialTestKit.restoreBatchConfig();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_break'`
Expected: compile errors: `Finale.LIFT_HIGH`, `LIFT_END`, `GROW_FROM`, `GROW_TO`, `SKY_FREE`, `LIFT`, `beat`, `liftGoal`, `liftTarget`, `FirstAscendant.skyFree()` do not exist.

- [ ] **Step 2: The temporary end goes; his break's length**

In `src/main/java/com/celestialascent/ascendant/FirstAscendant.java`:

1. Delete the constant `ENDS_AT_BREAK` with its javadoc (lines 93-98), the section `// ---- the temporary end (decision A) ----` with `pastTheBreak()` and the `finalDamage` override (lines 1342-1362).
2. After `public static final float BREAK = 0.40f;` add:

```java
    /**
     * His break's scene (spec §2.1): the change into his ascended form is a TRANSITION of 140 ticks, 60 with cinematic
     * scenes off ({@link #transitionTicks}); his realm changes keep the framework's 70 and 30.
     */
    public static final int BREAK_TICKS = 140, BREAK_TICKS_PLAIN = 60;
```

3. After `phaseThresholds()` add:

```java
    /** The break into stage 5 is a scene of its own ({@link #BREAK_TICKS}); the realm changes as every boss's. */
    @Override
    public int transitionTicks(int newPhase, boolean cinematic) {
        return newPhase == ASCENDED ? (cinematic ? BREAK_TICKS : BREAK_TICKS_PLAIN) : super.transitionTicks(newPhase, cinematic);
    }

    /**
     * Whether the sky is free of his binding (SkyBinding): from the break's beat on ({@link Finale}, tick 100 of its
     * scene), or at once for a knight that came into stage 5 past it.
     */
    public boolean skyFree() {
        return phase() >= ASCENDED && finale.skyFree();
    }
```

4. `customServerAiStep()` becomes:

```java
    /**
     * The framework's AI step, then in stage 5 his ascended form's ({@link Finale#step}: the break's beats in its scene,
     * his flight after it); each step ends with the blade's element synced to the clients ({@link #bladeElement}).
     */
    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        finale.step(getTarget());
        syncBlade();
    }
```

5. The class javadoc's sentence `In B3a the fight ends at the break, 40 % ({@link #ENDS_AT_BREAK}).` becomes `At the break, 40 %, his armour breaks: a scene of its own ({@link #BREAK_TICKS}) into his ascended form, the flying giant ({@link Finale}).`
6. The javadoc of `die` begins `His death, in B3a the break (spec §2.3: any echo left vanishes):` — replace by `His death:`; the echoes vanished at the break already (its teardown), and this takes any left of a death in a realm.

- [ ] **Step 3: The break's beats in `Finale`**

In `src/main/java/com/celestialascent/ascendant/finale/Finale.java`:

1. Add the imports `com.celestialascent.boss.CelestialBoss`, `com.celestialascent.zenith.ZenithArena`, `net.minecraft.core.particles.ParticleTypes`, `net.minecraft.network.chat.Component`, `net.minecraft.sounds.SoundEvents`, `net.minecraft.util.Mth`, `net.minecraft.world.entity.EntityDimensions`, `net.minecraft.world.entity.player.Player`, `java.util.List`.
2. After the field `private boolean onThrone;` add:

```java
    /**
     * The break's beats (spec §2.3; decision D), in ticks from its scene's start at the cinematic 140: the lift to 36, his
     * plates bursting from 10 to 40, his growth from 40 to 100, the sky free at 100. A plain scene scales each
     * ({@link #beat}).
     */
    public static final int LIFT_END = 36, PLATES_FROM = 10, PLATES_TO = 40, GROW_FROM = 40, GROW_TO = 100, SKY_FREE = 100;
    /** The lift: this far above his spot ({@link #liftTarget}), or this far above the centre; a seam within SEAM_NEAR counts. */
    public static final double LIFT = 2, LIFT_HIGH = 3;
    public static final int SEAM_NEAR = 3;
    /** The plates' shards: every this many ticks. */
    static final int SHARDS_EVERY = 5;

    /** The lift's start and goal, fixed as the break begins (not saved: a reloaded break does not lift). */
    private Vec3 liftFrom = Vec3.ZERO, liftGoal = Vec3.ZERO;
    /**
     * Not saved: this life has seen the break's start (or found it resumed), has finished what a resume left, and has
     * checked that his grown body fits where the lift left him.
     */
    private boolean breakSeen, breakDone, fitChecked;
```

3. Replace `step` by:

```java
    /**
     * One of his AI steps in stage 5, after the framework's (scenes included); nothing before. The setup once per life;
     * in the break's scene its beats ({@link #breakTick}), else the form completed ({@link #settle}); then his flight
     * ({@link FinaleMotion#tick}: the guard alone in a scene).
     */
    public void step(@Nullable LivingEntity target) {
        if (host.phase() < FirstAscendant.ASCENDED) return;
        boolean fresh = !applied;
        if (fresh) ascend();
        if (host.boss().inTransition()) breakTick();
        else settle();
        motion.tick(target);
    }
```

4. After `settle()` add:

```java
    /** Cinematic beat {@code tick} in a scene of {@code length} ticks: tick x length / 140, rounded (plain 60: x 3 / 7). */
    public static int beat(int tick, int length) {
        return Math.round(tick * length / (float) FirstAscendant.BREAK_TICKS);
    }

    /**
     * One step of the break's scene, at tick t from its start ({@link CelestialBoss#sceneStart}, which a load resumes).
     * Its first step this life fixes the lift (t 0), or, finding the scene resumed (a reload), finishes at once what was
     * left ({@link #finishBreak}) and does nothing more. Then each beat on its tick, each once: the lift, the plates, the
     * growth (a body that would not fit where the lift left him goes over C first), the sky free.
     */
    private void breakTick() {
        CelestialBoss b = host.boss();
        int length = b.sceneLength();
        long t = b.level().getGameTime() - b.sceneStart();
        if (!breakSeen) {
            breakSeen = true;
            if (t > 0) {
                finishBreak();
                return;
            }
            liftFrom = host.position();
            liftGoal = liftTarget();
        }
        if (breakDone) return;
        host.setDeltaMovement(Vec3.ZERO);
        int liftEnd = beat(LIFT_END, length), growFrom = beat(GROW_FROM, length), growTo = beat(GROW_TO, length);
        if (t <= liftEnd) {
            double f = smooth(liftEnd <= 0 ? 1 : (double) t / liftEnd);
            host.moveSelf(liftFrom.lerp(liftGoal, f).subtract(host.position()));
        }
        if (t == beat(PLATES_FROM, length)) host.playSound(SoundEvents.ANVIL_BREAK, 2f, 0.6f); // the plates crack
        if (t >= beat(PLATES_FROM, length) && t <= beat(PLATES_TO, length) && (t - beat(PLATES_FROM, length)) % SHARDS_EVERY == 0) shards();
        if (t >= growFrom && !fitChecked) { // once, also if his AI step skipped the growth's first tick
            fitChecked = true;
            if (!grownFits(host.position())) {
                Vec3 high = Vec3.atBottomCenterOf(centre()).add(0, LIFT_HIGH, 0);
                host.teleportTo(high.x, high.y, high.z);
            }
        }
        if (t >= growFrom) {
            double f = growTo <= growFrom ? 1 : Mth.clamp((double) (t - growFrom) / (growTo - growFrom), 0, 1);
            host.setFormScale((float) (1 + (FirstAscendant.GIANT_SCALE - 1) * smooth(f)));
        }
        if (t >= beat(SKY_FREE, length)) freeTheSky();
    }

    /**
     * A break found resumed (a reload: only a knight outside a run): what was left of it at once, where he is (no lift;
     * over C first if his grown body would not fit there): the giant's scale, the sky free. The rest of the scene plays
     * out.
     */
    private void finishBreak() {
        breakDone = true;
        fitChecked = true;
        if (!grownFits(host.position())) {
            Vec3 high = Vec3.atBottomCenterOf(centre()).add(0, LIFT_HIGH, 0);
            host.teleportTo(high.x, high.y, high.z);
        }
        host.setFormScale(FirstAscendant.GIANT_SCALE);
        freeTheSky();
    }

    /** smoothstep: eased in and out, 0 to 1. */
    static double smooth(double f) {
        double x = Mth.clamp(f, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /**
     * The sky free (once): {@link #skyFree}, and the line "The sky is free" on the action bar of every player in the
     * arena's box (off a throne: near him).
     */
    private void freeTheSky() {
        if (skyFree) return;
        skyFree = true;
        Component line = Component.translatable("message.celestialascent.zenith.sky_free").withColor(CelestialBoss.accentColor("first_ascendant"));
        for (Player p : playersInArena()) p.displayClientMessage(line, true);
        host.playSound(SoundEvents.ENDER_DRAGON_GROWL, 3f, 0.8f);
    }

    /** The players of his arena: in the throne's box, alive, not spectating; off a throne those near him (48). */
    List<Player> playersInArena() {
        if (!onThrone()) return host.playersNear(48);
        BlockPos c = centre();
        return host.level().getEntitiesOfClass(Player.class, ZenithArena.box(c),
                p -> p.isAlive() && !p.isSpectator() && ZenithArena.inside(c, p.position()));
    }

    /** His plates burst: gold shards flung from his shoulders and hips (never on his face or chest). */
    private void shards() {
        double r = host.boss().getBbWidth() / 2 + 0.6, hgt = host.boss().getBbHeight();
        for (int k = 0; k < 8; k++) {
            double a = Math.PI * 2 * k / 8;
            Vec3 at = host.position().add(Math.cos(a) * r, hgt * (k % 2 == 0 ? 0.42 : 0.72), Math.sin(a) * r);
            host.dust(at, FirstAscendant.GOLD, 3, 0.25);
            host.particles(ParticleTypes.CRIT, at, 2, 0.2);
        }
    }

    /**
     * Where the break lifts him before he grows (decision D; BALANCE B3b decision 5): {@link #LIFT} above his spot where
     * his grown body fits there and, on a throne, no seam lies under him or within {@link #SEAM_NEAR}; else
     * {@link #LIFT_HIGH} above the centre (open sky over the central island, or over his home).
     */
    public Vec3 liftTarget() {
        Vec3 at = host.position();
        Vec3 high = Vec3.atBottomCenterOf(centre()).add(0, LIFT_HIGH, 0);
        if (onThrone() && nearSeam(at)) return high;
        Vec3 up = at.add(0, LIFT, 0);
        return grownFits(up) ? up : high;
    }

    /** The lift's goal fixed as the break began (tests). */
    public Vec3 liftGoal() {
        return liftGoal;
    }

    /**
     * Whether the break's lift moves him now (a fresh break's first LIFT_END ticks): his flight's guard waits for it, or it
     * would put him up on his floor (C.y + 2) and the lift's next step would pull him back down onto its path.
     */
    boolean lifting() {
        CelestialBoss b = host.boss();
        return b.inTransition() && breakSeen && !breakDone
                && b.level().getGameTime() - b.sceneStart() <= beat(LIFT_END, b.sceneLength());
    }

    /** Whether a seam (or the disc's rim) lies under {@code at} or within {@link #SEAM_NEAR} (flat) of its column. */
    private boolean nearSeam(Vec3 at) {
        BlockPos c = centre();
        int x = Mth.floor(at.x) - c.getX(), z = Mth.floor(at.z) - c.getZ();
        for (int dx = -SEAM_NEAR; dx <= SEAM_NEAR; dx++) {
            for (int dz = -SEAM_NEAR; dz <= SEAM_NEAR; dz++) {
                if (dx * dx + dz * dz > SEAM_NEAR * SEAM_NEAR) continue;
                int i = ZenithArena.island(x + dx, z + dz);
                if (i == ZenithArena.SEAM || i == ZenithArena.OUTSIDE) return true;
            }
        }
        return false;
    }

    /** Whether his body at the giant's size fits with its feet at {@code feet} (vanilla nudges nothing that large out of blocks). */
    public boolean grownFits(Vec3 feet) {
        EntityDimensions d = host.boss().getType().getDimensions().scale(FirstAscendant.GIANT_SCALE);
        return host.level().noCollision(host.boss(), d.makeBoundingBox(feet));
    }
```

5. In `src/main/java/com/celestialascent/ascendant/finale/FinaleMotion.java` (`tick`, Task 4) replace `if (b.tickCount % SCENE_GUARD_EVERY == 0) guard();` by `if (b.tickCount % SCENE_GUARD_EVERY == 0 && !finale.lifting()) guard();`: in the scene the guard looks once a second, but not while the break's lift moves him (it starts on his floor, below the guard's C.y + 2).

`FirstAscendant.GOLD` is public (`public static final int GOLD = 0xF2D58A;`); `host.dust` and `host.particles` are on `RealmHost`; `host.playersNear` too.

- [ ] **Step 4: The sky bound until his beat**

In `src/main/java/com/celestialascent/ascendant/SkyBinding.java`, the last line of `bound`

```java
        return boss == null || (!boss.isDeadOrDying() && boss.phase() < FirstAscendant.ASCENDED);
```

becomes

```java
        return boss == null || (!boss.isDeadOrDying() && !(boss instanceof FirstAscendant k && k.skyFree()));
```

and the class javadoc's "his stage 5 not reached" becomes "his sky not free yet (the break's beat at tick 100, `FirstAscendant.skyFree`)".

- [ ] **Step 5: The line**

`LangGen.firstAscendant()`, after the `sky_bound` line: `        add("message.celestialascent.zenith.sky_free", "The sky is free");`
`LangGenDe.firstAscendant()`, after its `sky_bound` line: `        de("message.celestialascent.zenith.sky_free", "Der Himmel ist frei");`
`AscendantTextTests`: on `KEYS`, after `"message.celestialascent.zenith.sky_bound",` add `"message.celestialascent.zenith.sky_free",`; `CoreTests.eq(h, 57, KEYS.size(), ...)` becomes `58`.

- [ ] **Step 6: Every user of the temporary end**

1. **`ZenithTestKit.defeat`**: replace the method and its javadoc by:

```java
    /**
     * Each player strikes him until they hold a loot share ({@code bosses.lootShare}), each strike at his full health so
     * that no stage is crossed: a hit takes at most 8 % of his max health before his armor, about 4.6 % after it, so a
     * player needs two. Then he is as his break leaves him ({@link #ascended}), and at 4 % of his health the first
     * player's blow kills him in his ascended form (a second or a third if a blow falls short): every player is a loot
     * recipient, and his death pays by the usual rule. Raw damage and no safety net first (legacy tuning): the run's knight keeps the Standard preset's net, which
     * would hold back most of these same-tick hits.
     */
    static void defeat(FirstAscendant k, ServerPlayer... players) {
        k.retune(BossTuning.legacy().withPerPlayer(0));
        k.skipIntro();
        double need = ModConfig.BOSS_LOOT_SHARE.get();
        for (ServerPlayer p : players) {
            for (int i = 0; i < 10 && k.lootShare(p.getUUID()) < need; i++) {
                k.setHealth(k.getMaxHealth());
                strike(k, p);
            }
            if (k.lootShare(p.getUUID()) < need) {
                throw new GameTestAssertException("no loot share after 10 strikes: " + p.getGameProfile().getName() + " holds "
                        + k.lootShare(p.getUUID()) + " of the " + need + " needed");
            }
        }
        ascended(k);
        // A capped blow takes about 4.6 % of his max health through his armor: from 4 % it kills (a second if not).
        k.setHealth(k.getMaxHealth() * 0.04f);
        for (int i = 0; i < 3 && !k.isDeadOrDying(); i++) strike(k, players[0]);
    }

    /**
     * The knight as his break leaves him, without its 140 ticks: loaded again from his own save, in stage 5 (index 4), his
     * form complete (Ascended, SkyFree, the giant's Scale). Loaded, not stepped: a knight with his AI off (throneRun) stays
     * where he is; one whose AI runs flies from his next step. His loot shares stay (they are not saved, and a load keeps
     * them). A realm standing as he loads stays up (the load does not tear it down, and his passive step keeps running
     * it): call this on a knight about to die, or on one whose realm is not yet set up.
     */
    static void ascended(FirstAscendant k) {
        CompoundTag t = k.saveWithoutId(new CompoundTag());
        t.putInt("Phase", FirstAscendant.ASCENDED);
        t.putBoolean("Ascended", true);
        t.putBoolean("SkyFree", true);
        t.putFloat("Scale", FirstAscendant.GIANT_SCALE);
        k.load(t);
    }
```

(add the import `net.minecraft.nbt.CompoundTag` if missing).
2. **`ZenithFlowTests`**: in both tests replace the text `"he fell to the blow past the break"` by `"he fell in his ascended form"`.
3. **`ZenithRunTests.aWholeAscentToTheBreak`**: in its javadoc the text to replace spans two lines (139 and 140):
   ```
        * checked, 25 out, comes on the spread's fourth tick, and none comes after his death), past the break (the temporary
        * end), no riposte open. His echoes vanish at his death; his DEATH scene, then his loot: a's Spark in the inventory,
   ```
   replace `past the break (the temporary` (line 139's end) by `then in his ascended form`, and `end), no riposte open.` (line 140's start) by `(ZenithTestKit.defeat), no riposte open.`; the comment `// past the break: the temporary end` becomes `// his loot shares, then his death in stage 5`. In the file's class javadoc (line 65) replace `Only the whole ascent strikes him (ZenithTestKit.defeat)` by `Only the whole ascent's last blows strike him (ZenithTestKit.defeat, in his ascended form)`.
4. **`SkyTests.releasedOnEveryWayOut`**: replace

```java
            CompoundTag t = realms.copy();
            t.putInt("Phase", FirstAscendant.ASCENDED);
            k.load(t);
            SkyBinding.tick(q);
            h.assertTrue(mayFly(q), "his stage 5 frees the sky (B3b)");
```

by

```java
            CompoundTag t = realms.copy();
            t.putInt("Phase", FirstAscendant.ASCENDED);
            k.load(t);
            SkyBinding.tick(q);
            h.assertFalse(mayFly(q), "his stage 5 before the break's beat: still bound");
            t.putBoolean("SkyFree", true);
            k.load(t);
            SkyBinding.tick(q);
            h.assertTrue(mayFly(q), "his stage 5 from the break's beat on frees the sky");
```

and `h.assertTrue(k.isDeadOrDying(), "he fell at the break");` becomes `h.assertTrue(k.isDeadOrDying(), "he fell in his ascended form");`. The javadoc's "his stage 5" becomes "his sky freed at the break's beat".
5. **`FirstAscendantTests`**: replace `theBreakEndsTheFight` and `aHealthSetBelowTheBreakEndsHimToo` (with their javadocs) by:

```java
    /**
     * At 40 % his armour breaks (no longer B3a's end): a blow past it is a hit like any (the 8 % cap; his absorption is
     * his), and his next AI step begins his break, a TRANSITION of 140 ticks into stage 5, alive.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SKELETON, timeoutTicks = 60)
    public static void theBreakBeginsHisAscendedForm(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.afterTest(h, () -> CoreTests.removePlayers(h, p));
        FirstAscendant k = MoreAddsTests.inStage(h, Ascendant.FIRST_ASCENDANT.get(), 3, new BlockPos(8, 2, 8));
        TrialTestKit.afterTest(h, k::discard);
        k.retune(BossTuning.legacy().withPerPlayer(0)); // no safety net to hold the blow back
        k.setHealth(k.getMaxHealth() * 0.43f);
        k.invulnerableTime = 0;
        k.hurt(p.damageSources().playerAttack(p), 1e6f); // the 8 % cap: 43 % to below 40 %
        h.assertFalse(k.isDeadOrDying(), "a blow past 40 % is a hit: health share " + k.getHealth() / k.getMaxHealth());
        h.assertTrue(k.getHealth() / k.getMaxHealth() < FirstAscendant.BREAK, "below the break");
        CoreTests.eq(h, 3, k.phase(), "his stage changes at his next AI step");
        k.setNoAi(false);
        h.runAfterDelay(3, () -> {
            CoreTests.eq(h, FirstAscendant.ASCENDED, k.phase(), "stage 5");
            CoreTests.eq(h, BossScene.TRANSITION, k.scene(), "his break's scene");
            CoreTests.eq(h, FirstAscendant.BREAK_TICKS, k.sceneLength(), "140 ticks");
            h.assertFalse(k.isDeadOrDying(), "alive");
            h.succeed();
        });
    }

    /** Health set below 40 % some other way (a command): his next AI step begins his break the same way. */
    @GameTest(template = CoreTests.FLOOR, batch = SKELETON, timeoutTicks = 60)
    public static void aHealthSetBelowTheBreakBeginsItToo(GameTestHelper h) {
        FirstAscendant k = MoreAddsTests.inStage(h, Ascendant.FIRST_ASCENDANT.get(), 3, new BlockPos(8, 2, 8));
        TrialTestKit.afterTest(h, k::discard);
        k.setHealth(k.getMaxHealth() * 0.3f);
        k.setNoAi(false);
        h.runAfterDelay(3, () -> {
            CoreTests.eq(h, FirstAscendant.ASCENDED, k.phase(), "stage 5 (index 4)");
            CoreTests.eq(h, BossScene.TRANSITION, k.scene(), "the break, not a death");
            h.assertFalse(k.isDeadOrDying(), "alive");
            h.succeed();
        });
    }
```

6. **`RageTests.everyBossRagesBelowAQuarterAtTierFive`**: delete the line `if (boss.equals("first_ascendant")) continue; // B3a: ...`, and load each boss in the stage the rage falls in. The lines

```java
            EntityType<?> type = EarlierMovesTests.type(boss);
            @SuppressWarnings("unchecked")
            CelestialBoss b = MoreAddsTests.inStage(h, (EntityType<CelestialBoss>) type, 2, new BlockPos(8, 1, 11));
```

become

```java
            EntityType<?> type = EarlierMovesTests.type(boss);
            // Below a quarter lies in the boss's last stage: the ten's third (index 2), his ascended form (index 4).
            int stage = boss.equals("first_ascendant") ? FirstAscendant.ASCENDED : 2;
            @SuppressWarnings("unchecked")
            CelestialBoss b = MoreAddsTests.inStage(h, (EntityType<CelestialBoss>) type, stage, new BlockPos(8, 1, 11));
```

and the import `com.celestialascent.ascendant.FirstAscendant` is added. Loaded without AI, he stays the knight on the floor: his ascended form is set up by his AI step, which never runs here; the rage reads his health only.
7. **`AttackSurvey.lastStage`**: its body becomes `return CelestialBoss.stagesOf(boss.bossId().getPath()).length;`, and its javadoc's second and third sentences become: "The First Ascendant's stage 5, his ascended form, too (a knight loaded into it is the flying giant at his first AI step). The ten others: 2, as before."
8. **`AscendantKitTests.baseKitInEveryRealmAndTheCombo`**: `CoreTests.eq(h, 3, AttackSurvey.lastStage(k), "the survey walks his four realm phases (0 to 3), not his break");` becomes `CoreTests.eq(h, 4, AttackSurvey.lastStage(k), "the survey walks his four realm phases and his ascended form (0 to 4)");`.
9. **`Showcase.b3aDeath`** (`src/main/java/com/celestialascent/client/Showcase.java:8801`): its javadoc becomes `/** His death in his ascended form (loaded as his break leaves him, as ZenithTestKit.defeat), his DEATH scene and his loot; the return; the throne after. */`, and the lines

```java
            k.setHealth(k.getMaxHealth() * (FirstAscendant.BREAK + 0.02f));
            k.invulnerableTime = 0;
            k.hurt(p.damageSources().playerAttack(p), 1e6f);
```

become

```java
            // As the break leaves him (ZenithTestKit.ascended), then a blow at 4 %: his death in stage 5.
            net.minecraft.nbt.CompoundTag t = k.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            t.putInt("Phase", FirstAscendant.ASCENDED);
            t.putBoolean("Ascended", true);
            t.putBoolean("SkyFree", true);
            t.putFloat("Scale", FirstAscendant.GIANT_SCALE);
            k.load(t);
            k.setHealth(k.getMaxHealth() * 0.04f);
            for (int i = 0; i < 3 && !k.isDeadOrDying(); i++) {
                k.invulnerableTime = 0;
                k.hurt(p.damageSources().playerAttack(p), 1e6f);
            }
```

and the comment above the `retune` line, `// As ZenithTestKit.defeat: B1's safety net off for the blow, which the per-hit cap still takes past 40 %, and` / `// whose share (all he had left) is the camera's loot share.`, becomes `// As ZenithTestKit.defeat: B1's safety net off for the blow, whose share (all he had left) is the camera's loot share.`.

10. **`EchoTests.echoesVanishAsHeDies`**: replace `k.setHealth(k.getMaxHealth() * 0.30f); // past the break: his next AI step ends the fight` by `k.kill(); // his death: his echoes go with it`. Its javadoc's first words `His death (in B3a the break, spec §2.3: any echo left vanishes):` become `His death (spec §2.3: any echo left vanishes; the break's teardown sends them off too):`. `kill()` deals `genericKill`, which passes every cap and his scenes (`AscendantLookTests.aDyingKnightsBladeLetsItsColourGo` kills him the same way); a health set past the break now begins the 140-tick break instead of a death.

Check: `grep -rn "ENDS_AT_BREAK\|pastTheBreak\|FirstAscendant.BREAK + \|he ends the fight\|AI step ends the fight" src/main/java`. Expected: nothing.

- [ ] **Step 7: His timings, his art unchanged**

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`, then `git diff tools/art/timings/first_ascendant.json`
Expected: one new key in `scenes`, after `transition`: `"transitionByStage": {"5": {"cinematic": 140, "plain": 60}}`; nothing else.

Run: the E4h hash into `t05/before.sha` (before this step's regeneration you may take it from `t03/after.sha` if nothing in `src/main/resources` or `tools/art` changed since), then from `tools/art/bosses`: `python -B first_ascendant.py | tail -3`, the hash into `t05/after.sha`, and `diff`: only `tools/art/timings/first_ascendant.json` differs. His `contract.stages` stays 4 (no attack of his runs in stage 5 yet), so no `phase5` is asked for; Task 17 brings it.

- [ ] **Step 8: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_|^b3a_(skeleton|sky|flow|e2e|texts|kit|echoes):|^b2a_rage:'`
Expected: `All <n> required tests passed :)` with n = b3b (hooks 1, scale 2, flight 3, break 4, break_plain 1) 11 + b3a_skeleton 5 + b3a_sky 7 + b3a_flow 7 + b3a_e2e 5 + b3a_texts 3 + b3a_kit 19 + b3a_echoes 10 + b2a_rage (its count: `grep -c "@GameTest" src/main/java/com/celestialascent/test/RageTests.java`). Report n.

- [ ] **Step 9: Mutation checks**

1. In `FirstAscendant.transitionTicks` return `super.transitionTicks(newPhase, cinematic)` always. Run `^b3b_break:`. Expected: FAIL (`his break: 140`; the reload test's `not clamped to 70`). Restore.
2. In `Finale.breakTick` move the sky's line to `if (t >= beat(GROW_FROM, length)) freeTheSky();`. Run `^b3b_break:`. Expected: FAIL in `theSkyIsFreeAtItsBeat` (`still bound before the beat`). Restore.
3. In `SkyBinding.bound` put back `boss.phase() < FirstAscendant.ASCENDED`. Run `^b3b_break:|^b3a_sky:`. Expected: FAIL (`still bound before the beat`, and `SkyTests`' `still bound`). Restore.
4. In `Finale.breakTick` replace `if (t > 0) {` by `if (false) {`. Run `^b3b_break:`. Expected: FAIL in `aBreakResumedAfterAReloadFinishesAtOnce` (`grown at once` or `no lift after a reload`). Restore.
5. In `FinaleMotion.tick` drop `&& !finale.lifting()`. Run `^b3b_break:`. Expected: FAIL in `theBreakLiftsAndGrowsHim` (`the lift only rises`: the guard puts him up at C.y + 2 and the lift pulls him back). Restore; rerun: 4 pass.

- [ ] **Step 10: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1843 required tests passed :)`.

- [ ] **Step 11: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: the files of the commit below and nothing else; of the generated files only `en_us.json` and `de_de.json` (the new line).

- [ ] **Step 12: Encodings check** (header), with `t05`.

- [ ] **Step 13: Commit**

Message file `...\scratchpad\b3b\t05\msg.txt`:

```
B3b Task 5: the break begins his ascended form

B3a's temporary end goes (ENDS_AT_BREAK, the finalDamage override, the
pastTheBreak branch; the AI step keeps syncBlade). At 40 % his break
is a TRANSITION of 140 ticks (60 plain), its beats run from his AI
step keyed to the scene's start: the lift (2 over his spot, or over C
near a seam or where his grown body would not fit), the plates'
shards, his growth from 40 to 100, the sky free at 100 with its line.
A reloaded break finishes at once. Every user of the temporary end is
rewritten: ZenithTestKit.defeat kills him in stage 5 (from 4 %,
as a capped blow takes about 4.6 % through his armour), the break's
tests, SkyTests, EchoTests' death, RageTests (his case back), the
survey's last stage, the showcase's death. In the scene his flight's
guard waits for the lift.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A src/main/java tools/art/timings/first_ascendant.json src/generated/resources && git status --short` (expected: nothing unstaged or untracked left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t05/msg.txt`

---

### Task 6: The islands: the seams break away, players on seams moved to an edge, a refusing arena whole

**Spec:** §1.3 (seven islands joined by seams), §2.3 ("the seams between the seven islands break away as arena edits; a player standing on a seam is moved onto the nearest island's edge"), §4.4 ("the break's seam removal and the restore afterwards"). **Decisions:** D (ticks 68 and 70 to 100; a save mid-break; a refusing arena keeps the platform whole), E (the geometry helpers; `finale/seams`; 4218 edits; the players' move; no cost).

Pure geometry on `ZenithArena`: each island's centre and radius, the island nearest a point over air, the island edge columns (4-adjacent to a seam; 312 on the template: 48 central, 44 each outer), the nearest edge, and every seam column in the break's order (outward from C, then by angle; 1406). `SeamBreak` (finale package) breaks them as arena edits under the plain tag `finale/seams` (no expiry, not a realm tag: `restoreForGood` brings them back at his removal, the next placement re-stamps them), spread evenly over the break's ticks 70 to 100 (about 46 columns, 136 edits, a tick), each column's top first: a refused top (a claim) leaves its column whole, a bridge. At tick 68 every player in the arena's box standing on a seam column, on or near the floor (feet within 1.5 of its top), moves to the nearest free island edge (as the fall rescue teleports: no motion, no fall; no cost); spectators and creative fliers stay, items and mobs are not moved (B3a decision G). Where the arena refuses his changes (arena changes off, mob griefing off) the platform stays whole and nobody is moved (decision D, option a); off a throne there are no seams.

A knight that comes into stage 5 past the break (a load, a summon with `Phase: 4`) finds the islands at once, and a break resumed after a reload finishes them at once; `SeamsBroken` is saved.

**Files:**
- Modify: `src/main/java/com/celestialascent/zenith/ZenithArena.java` (LF: `ISLANDS`, `islandCentre`, `islandRadius`, `islandOf`, `islandEdges`, `edgesNearest`, `nearestIslandEdge`, `seamsOutward`)
- Create: `src/main/java/com/celestialascent/ascendant/finale/SeamBreak.java` (LF)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/Finale.java` (LF: the seams in the break, the resume, the settle, the save)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (LF: `K_SEAMS` 138, `K_SEAM_PLAYERS` 139, `K_SEAMS_REFUSED` 140, `K_SEAMS_LOADED` 141)
- Modify: `src/main/java/com/celestialascent/test/BreakTests.java` (LF: the reload test checks the seams too)
- Test: `src/main/java/com/celestialascent/test/IslandTests.java` (new, LF, batches `b3b_islands` 4 tests and `b3b_break_refused` 1 test)

- [ ] **Step 1: The failing tests**

In `TrialTestKit.java`, after the `K_BREAK_*` line add:

```java
    /** The islands: the seams broken and restored, players on seams moved, a refusing arena whole, a knight loaded past the break. */
    static final int K_SEAMS = 138, K_SEAM_PLAYERS = 139, K_SEAMS_REFUSED = 140, K_SEAMS_LOADED = 141;
```

Create `src/main/java/com/celestialascent/test/IslandTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.Finale;
import com.celestialascent.ascendant.finale.SeamBreak;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The islands (spec §1.3, §2.3, §4.4; decisions D, E): the seams break away at his break and come back after him. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class IslandTests {
    static final String ISLANDS = "b3b_islands";
    /** Arena changes off (a batch of its own: the config is the server's). */
    static final String REFUSED = "b3b_break_refused";

    /**
     * The geometry the finale reads (pure): each island's centre and radius agree with island() for every column; the
     * island nearest a point over air; 312 island edge columns (48 on the central island, 44 on each outer one), each an
     * island column next to a seam; the nearest edge of a seam column (ties in the list's order); 1406 seams, in the break's
     * order from C outward.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ISLANDS)
    public static void theIslandsGeometry(GameTestHelper h) {
        CoreTests.eq(h, Vec3.ZERO, ZenithArena.islandCentre(0), "the central island round C");
        h.assertTrue(ZenithArena.islandCentre(1).distanceTo(new Vec3(0, 0, 19)) < 1e-9, "island 1 to the south, 19 out");
        h.assertTrue(ZenithArena.islandCentre(4).distanceTo(new Vec3(0, 0, -19)) < 1e-9, "island 4 to the north (the throne's)");
        CoreTests.eq(h, 9, ZenithArena.islandRadius(0), "central: 9");
        CoreTests.eq(h, 8, ZenithArena.islandRadius(3), "outer: 8");
        for (int dx = -30; dx <= 30; dx++) {
            for (int dz = -30; dz <= 30; dz++) {
                int k = ZenithArena.island(dx, dz);
                if (k < 0) continue;
                double d = ZenithArena.islandCentre(k).distanceTo(new Vec3(dx, 0, dz));
                h.assertTrue(d <= ZenithArena.islandRadius(k) + 1e-6, "column " + dx + "," + dz + " within island " + k + "'s disc");
                CoreTests.eq(h, k, ZenithArena.islandOf(dx, dz), "an island's column is nearest its own disc: " + dx + "," + dz);
            }
        }
        CoreTests.eq(h, 0, ZenithArena.islandOf(0, 9.6), "0.6 past the central island: the central one");
        CoreTests.eq(h, 1, ZenithArena.islandOf(0, 10.2), "0.8 short of island 1: island 1");
        List<int[]> edges = ZenithArena.islandEdges();
        CoreTests.eq(h, 312, edges.size(), "312 edge columns");
        CoreTests.eq(h, 48, ZenithArena.islandEdges(0).size(), "48 on the central island");
        for (int k = 1; k < ZenithArena.ISLANDS; k++) CoreTests.eq(h, 44, ZenithArena.islandEdges(k).size(), "44 on island " + k);
        for (int[] e : edges) {
            h.assertTrue(ZenithArena.island(e[0], e[1]) >= 0, "an edge is an island column");
            boolean seam = false;
            for (int[] n : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) seam |= ZenithArena.island(e[0] + n[0], e[1] + n[1]) == ZenithArena.SEAM;
            h.assertTrue(seam, "an edge has a seam beside it");
        }
        int[] near = ZenithArena.nearestIslandEdge(0, 10);
        CoreTests.eq(h, List.of(0, 9), List.of(near[0], near[1]), "the seam at 10 on the axis: the central island's edge at 9 (a tie with 11, the list's order)");
        int[] self = ZenithArena.nearestIslandEdge(0, 9);
        CoreTests.eq(h, List.of(0, 9), List.of(self[0], self[1]), "an edge is its own nearest edge");
        List<int[]> seams = ZenithArena.seamsOutward();
        CoreTests.eq(h, SeamBreak.SEAM_COLUMNS, seams.size(), "1406 seam columns");
        for (int i = 1; i < seams.size(); i++) {
            int[] a = seams.get(i - 1), b = seams.get(i);
            h.assertTrue(a[0] * a[0] + a[1] * a[1] <= b[0] * b[0] + b[1] * b[1], "outward from C");
            CoreTests.eq(h, ZenithArena.SEAM, ZenithArena.island(b[0], b[1]), "a seam");
        }
        h.succeed();
    }

    /**
     * On a placed throne: none of his edits stand as the break begins (his realm's restored); by its tick 85 the nearer half
     * of the seams is gone and the rim's still stand; by 100 every seam column is air through its three layers (4218 edits),
     * every island and gate column as it was; at his removal every seam is back, and none of his edits stands.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ISLANDS, timeoutTicks = 300)
    public static void theSeamsBreakAwayAndComeBack(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_SEAMS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        boolean[] seen = new boolean[3];
        h.runAfterDelay(20, () -> k.setHealth(k.getMaxHealth() * 0.39f)); // the Void realm's cracks spread first (12 ticks)
        h.onEachTick(() -> {
            long t = BreakTests.breakTick(k);
            if (t == 1) {
                seen[0] = true;
                CoreTests.eq(h, 0, k.arena().count(), "his realm's edits restored as the break began");
            } else if (t == 85) {
                seen[1] = true;
                CoreTests.eq(h, SeamBreak.dueBy(85, 140) * 3, k.arena().count(), "the columns due by tick 85, three layers each");
                h.assertTrue(level.getBlockState(c.offset(0, -1, 10)).isAir(), "the inner seam at 10 gone");
                h.assertTrue(level.getBlockState(c.offset(0, -1, 29)).is(ZenithBlocks.ZENITH_SEAM_STONE.get()), "the rim's seam at 29 still there");
            } else if (t == Finale.GROW_TO + 1) {
                seen[2] = true;
                CoreTests.eq(h, SeamBreak.SEAM_EDITS, k.arena().count(), "4218 edits: every seam column, three layers");
                for (int dx = -30; dx <= 30; dx++) {
                    for (int dz = -30; dz <= 30; dz++) {
                        int i = ZenithArena.island(dx, dz);
                        if (i == ZenithArena.OUTSIDE) continue;
                        for (int y = 1; y <= 3; y++) {
                            BlockState s = level.getBlockState(c.offset(dx, -y, dz));
                            if (i == ZenithArena.SEAM) h.assertTrue(s.isAir(), "seam " + dx + "," + dz + " layer " + y + " gone");
                            else h.assertFalse(s.isAir(), "island or gate " + dx + "," + dz + " layer " + y + " stands");
                        }
                    }
                }
                k.discard(); // his removal: restoreForGood
                for (int[] s : ZenithArena.seamsOutward()) {
                    h.assertTrue(level.getBlockState(c.offset(s[0], -1, s[1])).is(ZenithBlocks.ZENITH_SEAM_STONE.get()), "seam " + s[0] + "," + s[1] + " back");
                    h.assertFalse(level.getBlockState(c.offset(s[0], -3, s[1])).isAir(), "its bottom layer back");
                }
                CoreTests.eq(h, 0, k.arena().count(), "nothing of his left standing");
                for (boolean b : seen) h.assertTrue(b, "every check ran");
                h.succeed();
            }
        });
    }

    /**
     * At the break's tick 68 a player standing on a seam moves to the nearest island edge's top, at rest and at no cost;
     * one on an island stays, and so does a creative flier over a seam.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ISLANDS, timeoutTicks = 300)
    public static void aPlayerOnASeamIsMovedToTheNearestEdge(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_SEAM_PLAYERS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        ServerPlayer onSeam = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer onIsland = AscendantKitTests.victim(h, new Vec3(8.5, 2, 9.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(8.5, 2, 10.5));
        float[] health = new float[1];
        h.runAfterDelay(3, () -> {
            onSeam.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 10.5, 0, 0);    // column (0, 10): a seam
            onIsland.teleportTo(level, c.getX() + 3.5, c.getY(), c.getZ() + 6.5, 0, 0);   // the central island
            flier.setGameMode(GameType.CREATIVE);
            flier.getAbilities().flying = true;
            flier.onUpdateAbilities();
            flier.teleportTo(level, c.getX() + 1.5, c.getY() + 1, c.getZ() + 10.5, 0, 0); // over (1, 10), a seam
            health[0] = onSeam.getHealth();
            k.setHealth(k.getMaxHealth() * 0.39f);
        });
        h.onEachTick(() -> {
            if (BreakTests.breakTick(k) != SeamBreak.MOVE_PLAYERS + 1) return;
            h.assertTrue(onSeam.position().distanceTo(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 9.5)) < 0.01,
                    "on the central island's edge at 9: " + onSeam.position().subtract(Vec3.atLowerCornerOf(c)));
            CoreTests.eq(h, Vec3.ZERO, onSeam.getDeltaMovement(), "at rest");
            DifficultyWiringTests.near(h, health[0], onSeam.getHealth(), 1e-6, "no cost");
            h.assertTrue(onIsland.position().distanceTo(new Vec3(c.getX() + 3.5, c.getY(), c.getZ() + 6.5)) < 0.01, "the island's player stays");
            h.assertTrue(flier.position().distanceTo(new Vec3(c.getX() + 1.5, c.getY() + 1, c.getZ() + 10.5)) < 0.01, "the creative flier stays");
            h.succeed();
        });
    }

    /**
     * A knight that comes into stage 5 past the break (loaded straight in) finds the islands at once: his first AI step
     * breaks every seam (4218 edits), saved as SeamsBroken.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ISLANDS, timeoutTicks = 100)
    public static void aKnightLoadedPastTheBreakFindsTheIslands(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_SEAMS_LOADED);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        h.runAfterDelay(4, () -> {
            CoreTests.eq(h, SeamBreak.SEAM_EDITS, k.arena().count(), "every seam at once");
            h.assertTrue(h.getLevel().getBlockState(c.offset(0, -1, 29)).isAir(), "the rim's seam too");
            CompoundTag t = k.saveWithoutId(new CompoundTag());
            h.assertTrue(t.getBoolean("SeamsBroken"), "saved as SeamsBroken");
            h.succeed();
        });
    }

    /**
     * Where the arena refuses his changes (arena changes off) the platform stays whole (decision D): no seam breaks, nobody
     * is moved; the sky frees and he ascends as anywhere.
     */
    @GameTest(template = CoreTests.FLOOR, batch = REFUSED, timeoutTicks = 300)
    public static void aRefusingArenaKeepsThePlatformWhole(GameTestHelper h) {
        TrialTestKit.refuseArenaChanges();
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_SEAMS_REFUSED);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.VOID);
        ServerPlayer onSeam = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        h.runAfterDelay(3, () -> {
            onSeam.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 10.5, 0, 0);
            k.setHealth(k.getMaxHealth() * 0.39f);
        });
        h.onEachTick(() -> {
            if (BreakTests.breakTick(k) != Finale.GROW_TO + 1) return;
            CoreTests.eq(h, 0, k.arena().count(), "no edit of his");
            for (int[] s : ZenithArena.seamsOutward()) {
                h.assertTrue(level.getBlockState(c.offset(s[0], -1, s[1])).is(ZenithBlocks.ZENITH_SEAM_STONE.get()), "seam " + s[0] + "," + s[1] + " whole");
            }
            h.assertTrue(onSeam.position().distanceTo(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 10.5)) < 0.01, "nobody moved off a seam that stays");
            h.assertTrue(k.finale().skyFree(), "the sky free all the same");
            h.succeed();
        });
    }

    @AfterBatch(batch = REFUSED)
    public static void restoreArenaChanges(ServerLevel level) {
        TrialTestKit.restoreBatchConfig();
    }
}
```

In `BreakTests.aBreakResumedAfterAReloadFinishesAtOnce`, in the check at `3 + 2 + 50 + 3` add after `h.assertTrue(b.finale().skyFree(), "the sky free at once");`:

```java
            CoreTests.eq(h, com.celestialascent.ascendant.finale.SeamBreak.SEAM_EDITS, b.arena().count(), "every seam at once (none had broken by 50)");
```

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_(islands|break_refused):'`
Expected: compile errors: `SeamBreak`, `islandCentre`, `islandRadius`, `islandOf`, `islandEdges`, `nearestIslandEdge`, `seamsOutward`, `ISLANDS` do not exist.

- [ ] **Step 2: The geometry on `ZenithArena`**

In `src/main/java/com/celestialascent/zenith/ZenithArena.java`, after `gateFootprint` add:

```java

    /** The islands: the central one (0) and the six round it (1 to 6, from the south towards the east). */
    public static final int ISLANDS = 7;

    /**
     * Island {@code k}'s centre relative to C's column centre (y 0): C itself, or {@link #OUTER_DISTANCE} out at
     * 60 (k - 1) degrees from south towards east, as {@link #island} places it.
     */
    public static Vec3 islandCentre(int k) {
        if (k == 0) return Vec3.ZERO;
        double a = Math.toRadians(60 * (k - 1));
        return new Vec3(OUTER_DISTANCE * Math.sin(a), 0, OUTER_DISTANCE * Math.cos(a));
    }

    /** Island {@code k}'s radius: the central one's 9, an outer one's 8. */
    public static int islandRadius(int k) {
        return k == 0 ? CENTRAL_RADIUS : OUTER_RADIUS;
    }

    /**
     * The island whose disc lies nearest a point (dx, dz from C's column centre): its own island for a point over one, the
     * nearest disc's edge for a point over a seam or the void (a flier's island). Ties go to the lower index.
     */
    public static int islandOf(double dx, double dz) {
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (int k = 0; k < ISLANDS; k++) {
            Vec3 c = islandCentre(k);
            double d = Math.hypot(dx - c.x, dz - c.z) - islandRadius(k);
            if (d < bestD - 1e-9) {
                bestD = d;
                best = k;
            }
        }
        return best;
    }

    private static List<int[]> edges, seams;

    /**
     * The island columns next (4-adjacent) to a seam (gates' pillars excluded): where the islands end once the seams are
     * gone. 312 on the template; listed with x, then z, from -30 up. Pure, from {@link #island}; built once.
     */
    public static synchronized List<int[]> islandEdges() {
        if (edges == null) {
            List<int[]> out = new ArrayList<>();
            for (int dx = -HALF; dx <= HALF; dx++) {
                for (int dz = -HALF; dz <= HALF; dz++) {
                    if (island(dx, dz) < 0) continue;
                    if (island(dx + 1, dz) == SEAM || island(dx - 1, dz) == SEAM || island(dx, dz + 1) == SEAM || island(dx, dz - 1) == SEAM) {
                        out.add(new int[]{dx, dz});
                    }
                }
            }
            edges = List.copyOf(out);
        }
        return edges;
    }

    /** Island {@code k}'s edge columns ({@link #islandEdges}). */
    public static List<int[]> islandEdges(int k) {
        return islandEdges().stream().filter(e -> island(e[0], e[1]) == k).toList();
    }

    /** The island edge columns by flat distance from column (dx, dz), nearest first (ties in {@link #islandEdges}' order). */
    public static List<int[]> edgesNearest(int dx, int dz) {
        List<int[]> out = new ArrayList<>(islandEdges());
        out.sort(java.util.Comparator.comparingInt(e -> (e[0] - dx) * (e[0] - dx) + (e[1] - dz) * (e[1] - dz)));
        return out;
    }

    /** The island edge column nearest column (dx, dz) ({@link #edgesNearest}). */
    public static int[] nearestIslandEdge(int dx, int dz) {
        return edgesNearest(dx, dz).get(0);
    }

    /**
     * Every {@link #SEAM} column (1406 on the template), from C outward: by distance, then by the angle from south towards
     * east. The order his break takes them in. Pure; built once.
     */
    public static synchronized List<int[]> seamsOutward() {
        if (seams == null) {
            List<int[]> out = new ArrayList<>();
            for (int dx = -HALF; dx <= HALF; dx++) {
                for (int dz = -HALF; dz <= HALF; dz++) if (island(dx, dz) == SEAM) out.add(new int[]{dx, dz});
            }
            out.sort(java.util.Comparator.<int[]>comparingInt(s -> s[0] * s[0] + s[1] * s[1]).thenComparingDouble(s -> Math.atan2(s[0], s[1])));
            seams = List.copyOf(out);
        }
        return seams;
    }
```

`List.sort` is stable, so equal distances keep `islandEdges`' order in `edgesNearest`.

- [ ] **Step 3: `SeamBreak`**

Create `src/main/java/com/celestialascent/ascendant/finale/SeamBreak.java` (LF):

```java
package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The seams' break (spec §2.3; decisions D, E): at his break every seam column of a Zenith throne goes to air through the
 * floor's three layers, as his arena edits under {@link #TAG}, spread evenly from C outward over the break's ticks 70 to
 * 100 ({@link #dueBy}). Its top first: a column whose top the arena refuses (a claim) stays whole, a bridge. Where the
 * arena refuses his changes altogether, the platform stays whole. At tick 68 the players standing on seams move to the
 * nearest island edge ({@link #movePlayers}). The tag is plain and never expires: no realm teardown touches it, his
 * removal restores it (restoreForGood), and the slot's next placement stamps the template anew.
 */
public final class SeamBreak {
    /** The seams' tag: plain (not fixed: nobody breaks air), not a realm tag, no expiry. */
    public static final String TAG = "finale/seams";
    /** Seam columns on the template, and the edits they take (three layers each). */
    public static final int SEAM_COLUMNS = 1406, SEAM_EDITS = 3 * SEAM_COLUMNS;
    /** The break's beats for the seams, in its cinematic ticks (plain: scaled, Finale.beat). */
    public static final int MOVE_PLAYERS = 68, SEAMS_FROM = 70, SEAMS_TO = 100;
    /** A player on a seam counts as standing on it with its feet within this of the floor's top. */
    public static final double ON_FLOOR = 1.5;

    private final FinaleHost host;
    private final Finale finale;
    /** Saved ({@code SeamsBroken}): the break of the seams is done (or the arena refused it for good). */
    private boolean done;
    /** Not saved: the seam columns taken this life, in {@link ZenithArena#seamsOutward}'s order; players moved. */
    private int taken;
    private boolean moved;

    SeamBreak(FinaleHost host, Finale finale) {
        this.host = host;
        this.finale = finale;
    }

    public boolean done() {
        return done;
    }

    void load(boolean wasDone) {
        done = wasDone;
        taken = 0;
        moved = false;
    }

    /**
     * How many seam columns are due by break tick {@code t} of a scene of {@code length}: none before its tick 70, all from
     * its 100, evenly between (some 46 a tick at the cinematic 140).
     */
    public static int dueBy(long t, int length) {
        int from = Finale.beat(SEAMS_FROM, length), to = Finale.beat(SEAMS_TO, length);
        if (t < from) return 0;
        if (t >= to) return SEAM_COLUMNS;
        return (int) Math.min(SEAM_COLUMNS, Math.ceil(SEAM_COLUMNS * (double) (t - from + 1) / (to - from + 1)));
    }

    /** One step of the break at its tick {@code t}: on a throne whose arena lets him, the players moved at 68, the seams due. */
    void breakTick(long t, int length) {
        if (done || !finale.onThrone()) return;
        if (!host.arena().allowed()) {
            if (t >= Finale.beat(SEAMS_TO, length)) done = true; // refused: the platform stays whole
            return;
        }
        if (!moved && t >= Finale.beat(MOVE_PLAYERS, length)) {
            moved = true;
            movePlayers();
        }
        takeUpTo(dueBy(t, length));
    }

    /**
     * The players on seams moved now, once this life, where his arena lets him (a break resumed after a reload, before
     * every seam goes at once): as at the break's tick 68.
     */
    void movePlayersOnce() {
        if (moved || done || !finale.onThrone() || !host.arena().allowed()) return;
        moved = true;
        movePlayers();
    }

    /** Every seam at once (a break resumed after a reload, a knight that came past it): idempotent per column. */
    void breakAll() {
        if (done || !finale.onThrone()) return;
        if (host.arena().allowed()) takeUpTo(SEAM_COLUMNS);
        done = true;
    }

    private void takeUpTo(int n) {
        List<int[]> seams = ZenithArena.seamsOutward();
        BlockPos c = finale.centre();
        while (taken < Math.min(n, seams.size())) {
            int[] s = seams.get(taken++);
            breakColumn(c.offset(s[0], 0, s[1]));
        }
        if (taken >= seams.size()) done = true;
    }

    /**
     * A seam column (floor level: the air block over its top) to air through the floor's three layers, its top first: a
     * column gone already, or whose top is no floor of the throne's, is left; one whose top the arena refuses stays whole.
     */
    private void breakColumn(BlockPos column) {
        Level level = host.level();
        BlockPos top = column.below();
        if (!floorBlock(level.getBlockState(top))) return;
        if (!host.arena().set(top, Blocks.AIR.defaultBlockState(), TAG, ArenaEditData.FOREVER)) return;
        for (int y = 2; y <= ZenithArena.FLOOR_THICK; y++) {
            BlockPos pos = column.below(y);
            if (floorBlock(level.getBlockState(pos))) host.arena().set(pos, Blocks.AIR.defaultBlockState(), TAG, ArenaEditData.FOREVER);
        }
    }

    /** The throne's floor: its stone and seam stone on top, its bricks under them. */
    static boolean floorBlock(BlockState s) {
        return FirstAscendant.zenithFloor(s) || s.is(ZenithBlocks.ZENITH_BRICKS.get());
    }

    /**
     * Every player in the arena's box who stands on a seam column (by the column under its feet), on or near the floor
     * (feet within {@link #ON_FLOOR} of its top), to the top of the nearest island edge column that is free (feet and head
     * in air, a floor under them), as the fall rescue moves a player: at rest, its fall forgotten. No cost. Spectators
     * and creative fliers stay; items, XP and other creatures are not moved (B3a decision G).
     */
    void movePlayers() {
        BlockPos c = finale.centre();
        Level level = host.level();
        for (Player p : finale.playersInArena()) {
            if (p.isCreative() && p.getAbilities().flying) continue;
            int dx = Mth.floor(p.getX()) - c.getX(), dz = Mth.floor(p.getZ()) - c.getZ();
            if (ZenithArena.island(dx, dz) != ZenithArena.SEAM) continue;
            double above = p.getY() - c.getY();
            if (above < -0.01 || above > ON_FLOOR) continue;
            Vec3 to = edgeSpot(level, c, dx, dz);
            if (to == null || !(p instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl)) continue;
            sp.teleportTo(sl, to.x, to.y, to.z, sp.getYRot(), sp.getXRot());
            sp.setDeltaMovement(Vec3.ZERO);
            sp.fallDistance = 0;
            sp.hurtMarked = true;
        }
    }

    /** The top of the nearest island edge column to (dx, dz) where a player fits (feet and head in air over a floor block). */
    static @Nullable Vec3 edgeSpot(Level level, BlockPos c, int dx, int dz) {
        for (int[] e : ZenithArena.edgesNearest(dx, dz)) {
            BlockPos feet = c.offset(e[0], 0, e[1]);
            if (level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir() && floorBlock(level.getBlockState(feet.below()))) {
                return Vec3.atBottomCenterOf(feet);
            }
        }
        return null;
    }
}
```

`ArenaEdits` is imported for the javadoc's reader; drop the import if unused.

- [ ] **Step 4: The seams in `Finale`**

In `src/main/java/com/celestialascent/ascendant/finale/Finale.java`:

1. After `private final FinaleMotion motion;` add `private final SeamBreak seams;`, and in the constructor after `this.motion = ...` add `this.seams = new SeamBreak(host, this);`.
2. Add the accessor:

```java
    /** The seams' break on a throne. */
    public SeamBreak seams() {
        return seams;
    }
```

3. In `breakTick()`, after the plates' line (`if (t >= beat(PLATES_FROM, length) ...) shards();`) add `seams.breakTick(t, length);`.
4. In `finishBreak()`, after `host.setFormScale(FirstAscendant.GIANT_SCALE);` add `seams.movePlayersOnce();` and `seams.breakAll();` (the players on seams first, as the scene's tick 68 would have: only a knight outside a run meets a resumed break).
5. In `settle()`, after the scale line add `if (!seams.done()) seams.breakAll();`, and its javadoc becomes `/** His form complete: the giant's scale, the islands (a throne's seams gone), the sky free. Idempotent: every AI step outside the break's scene. */`.
6. In `save` add `tag.putBoolean("SeamsBroken", seams.done());`; in `load` add `seams.load(tag.getBoolean("SeamsBroken"));`.

- [ ] **Step 5: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_'`
Expected: `All 16 required tests passed :)` (hooks 1, scale 2, flight 3, break 4, break_plain 1, islands 4, break_refused 1, and nothing else yet).

- [ ] **Step 6: Mutation checks**

1. In `SeamBreak.breakColumn` delete the loop over the lower layers. Run `^b3b_islands:`. Expected: FAIL (`4218 edits` or `seam ... layer 2 gone`). Restore.
2. In `SeamBreak.breakTick` delete the `if (!host.arena().allowed()) {...}` block. Run `^b3b_break_refused:`. Expected: FAIL (`nobody moved off a seam that stays`: the player is moved, though no seam breaks). Restore.
3. In `SeamBreak.movePlayers` remove `if (p.isCreative() && p.getAbilities().flying) continue;`. Run `^b3b_islands:`. Expected: FAIL (`the creative flier stays`). Restore.
4. In `Finale.settle` delete `if (!seams.done()) seams.breakAll();`. Run `^b3b_islands:`. Expected: FAIL in `aKnightLoadedPastTheBreakFindsTheIslands`. Restore; rerun: 4 pass.

- [ ] **Step 7: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1848 required tests passed :)`.

- [ ] **Step 8: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly ` M src/main/java/com/celestialascent/ascendant/finale/Finale.java`, `?? src/main/java/com/celestialascent/ascendant/finale/SeamBreak.java`, ` M src/main/java/com/celestialascent/test/BreakTests.java`, `?? src/main/java/com/celestialascent/test/IslandTests.java`, ` M src/main/java/com/celestialascent/test/TrialTestKit.java`, ` M src/main/java/com/celestialascent/zenith/ZenithArena.java`.

- [ ] **Step 9: Encodings check** (header), with `t06`.

- [ ] **Step 10: Commit**

Message file `...\scratchpad\b3b\t06\msg.txt`:

```
B3b Task 6: the islands: the seams break away at his break

ZenithArena learns the islands' geometry (centres, radii, the island
nearest a point, the 312 edge columns, the 1406 seams in the break's
order). SeamBreak takes every seam column through its three layers as
his finale/seams edits, spread evenly from C outward over the break's
ticks 70 to 100 (4218 edits, restored at his removal), moves the
players standing on seams to the nearest free island edge at 68, and
keeps the platform whole where the arena refuses. A knight past the
break, or a break resumed after a reload, finds the islands at once.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/finale src/main/java/com/celestialascent/test/BreakTests.java src/main/java/com/celestialascent/test/IslandTests.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/zenith/ZenithArena.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t06/msg.txt`

---

### Task 7: The aerial arena: the box widened, a soft edge for fliers, the rescue near the fall point

**Spec:** §1.3 (the fall rescue: "the nearest safe floor block of the arena"), §2.4 (an aerial finale). **Decisions:** E (the box 40 → 46, the soft edge at 40 in stage 5, the rescue near the fall point in every phase; its cost unchanged; creative participants rescued free; fliers below the line rescued and paying), the final review's M6.

The arena's box grows to radius 46 (its top stays C + 72), so a flier has room past the disc. Once his sky is free, a player flying or gliding more than 40 blocks (flat) from C is pushed back toward C on each of his AI steps while out there, and told "The Zenith ends here" / "Hier endet der Zenit" at most once every 40 ticks; past 46 the run's own rule drops them as before. The fall rescue lands a player on the nearest safe floor to where they fell (`ZenithArena.safeFloorNear`, square rings outward from the fall's column, within the disc), never inside the boss's body grown by 1.5, and falls back to `safeFloor` from C; its cost and its other rules stay.

Decision E's soft edge says "a push ... at most once every 40 ticks"; a glider covers 40 ticks' worth of the 6 blocks to the box's edge in about 4, so a push that rare would not hold anyone. The plan pushes on every step while out there and limits the line to once every 40 ticks (planner's note Q1; coordinator's answer A1 accepts it). The push reaches the client (`hurtMarked = true`: `ServerEntity` sends the motion to the player too). It leaves out spectators, players not in the fight's box, and players standing on ground (only a flier or a glider is pushed: a grounded player past 40 is on no island, and the fall rescue has them); `EdgeTests` pins each of these exclusions (A1).

**Files:**
- Modify: `src/main/java/com/celestialascent/zenith/ZenithArena.java` (LF: `BOX_RADIUS` 46, `SOFT_EDGE` 40, `safeFloorNear`)
- Modify: `src/main/java/com/celestialascent/zenith/FallRescue.java` (LF: the rescue near the fall point, away from the boss)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/Finale.java` (LF: `edgeTick`)
- Modify: `src/main/java/com/celestialascent/ascendant/Echoes.java` (LF: `RANGE`'s javadoc names the box's 46)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (CRLF: `message.celestialascent.zenith.edge`)
- Modify (tests, LF): `ZenithWorldTests.java` (the box's radius), `SkyTests.java` (`fallRescueLandsOnTheFloor`: where the player fell), `AscendantTextTests.java` (the key, 59), `TrialTestKit.java` (`K_SOFT_EDGE` 142, `K_RESCUE_NEAR` 143)
- Modify: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json` (runData)
- Test: `src/main/java/com/celestialascent/test/EdgeTests.java` (new, LF, batch `b3b_edge`, 2 tests)

- [ ] **Step 1: The failing tests**

In `TrialTestKit.java`, after the `K_SEAMS...` line add:

```java
    /** The aerial arena: the soft edge for fliers, a rescue beside his body. */
    static final int K_SOFT_EDGE = 142, K_RESCUE_NEAR = 143;
```

Create `src/main/java/com/celestialascent/test/EdgeTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.zenith.FallRescue;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The aerial arena (decision E): the box, the soft edge, the rescue near the fall point (the final review's M6). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EdgeTests {
    static final String EDGE = "b3b_edge";
    static final String EDGE_LINE = "message.celestialascent.zenith.edge";

    /**
     * Once his sky is free, a player flying more than 40 blocks (flat) from C is pushed back toward C, and told "The
     * Zenith ends here" once in 40 ticks however long they stay; one standing (not flying), a spectator and a flier outside
     * the box are not pushed nor told (only the fight's fliers and gliders), and the run's two stay in it inside the box
     * of 46.
     */
    @GameTest(template = CoreTests.FLOOR, batch = EDGE, timeoutTicks = 300)
    public static void theZenithEndsAtFortyForFliers(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer flier = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer walker = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        ServerPlayer spectator = TrialTestKit.playerOnFloor(h, new Vec3(10.5, 2, 6.5)); // not in the run
        ServerPlayer outside = TrialTestKit.playerOnFloor(h, new Vec3(12.5, 2, 6.5));   // not in the run
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_SOFT_EDGE, altar, List.of(), flier, walker);
        BlockPos c = run.centre();
        long[] since = {-1};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.isDeadOrDying()) return;
            if (since[0] < 0) {
                ZenithTestKit.ascended(k); // his sky free: the edge holds from now
                flier.getAbilities().mayfly = true;
                flier.getAbilities().flying = true;
                flier.onUpdateAbilities();
                flier.teleportTo(level, c.getX() + 42.5, c.getY() + 10, c.getZ() + 0.5, 0, 0);
                walker.teleportTo(level, c.getX() + 0.5, c.getY() + 10, c.getZ() + 42.5, 0, 0);
                walker.setOnGround(true); // standing, as the server sees it (test players never tick): not aloft
                spectator.setGameMode(GameType.SPECTATOR);
                spectator.teleportTo(level, c.getX() - 42.5, c.getY() + 10, c.getZ() + 0.5, 0, 0); // 43 out, flying as a spectator
                outside.getAbilities().mayfly = true;
                outside.getAbilities().flying = true;
                outside.onUpdateAbilities();
                // 50 out on the diagonal: past the box's 46, though inside the square it is searched in
                outside.teleportTo(level, c.getX() + 35.5, c.getY() + 10, c.getZ() - 35.5, 0, 0);
                flier.setDeltaMovement(Vec3.ZERO);
                walker.setDeltaMovement(Vec3.ZERO);
                spectator.setDeltaMovement(Vec3.ZERO);
                outside.setDeltaMovement(Vec3.ZERO);
                since[0] = level.getGameTime();
                return;
            }
            long t = level.getGameTime() - since[0];
            if (t == 3) {
                h.assertTrue(flier.getDeltaMovement().x < -0.5, "the flier pushed back toward C: " + flier.getDeltaMovement());
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(flier, EDGE_LINE, true), "told once");
                CoreTests.eq(h, Vec3.ZERO, walker.getDeltaMovement(), "one standing, not flying, is not pushed");
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(walker, EDGE_LINE, true), "nor told");
                CoreTests.eq(h, Vec3.ZERO, spectator.getDeltaMovement(), "a spectator is not pushed");
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(spectator, EDGE_LINE, true), "nor told, the spectator");
                CoreTests.eq(h, Vec3.ZERO, outside.getDeltaMovement(), "a flier outside the box is not pushed");
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(outside, EDGE_LINE, true), "nor told, the flier outside");
            } else if (t == 30) {
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(flier, EDGE_LINE, true), "still once within 40 ticks");
                h.assertTrue(run.isActive(flier.getUUID()) && run.isActive(walker.getUUID()), "both in the run: inside the box of 46");
                h.succeed();
            }
        });
    }

    /**
     * The rescue lands a player near where they fell, never in his body: under the dais, where he stands, the nearest safe
     * floor outside his box grown by 1.5, a few blocks from the fall. Never on a gate's pillar either: under the east
     * gate's inner pillar row, on the floor beside it, not on its top (C + 6), which the islands cannot reach once the
     * seams are gone.
     */
    @GameTest(template = CoreTests.FLOOR, batch = EDGE, timeoutTicks = 200)
    public static void aRescueNeverLandsInHisBody(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer p = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer q = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.throneRun(h, TrialTestKit.K_RESCUE_NEAR, altar, List.of(), p, q);
        BlockPos c = run.centre();
        h.succeedWhen(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            h.assertTrue(k != null && p.tickCount > 60 && q.tickCount > 60, "the knight on his dais, the players hurtable");
            p.teleportTo(level, k.getX(), c.getY() - 14, k.getZ(), 0, 0);
            h.assertTrue(FallRescue.tick(p), "rescued");
            AABB body = k.getBoundingBox().inflate(1.5);
            h.assertFalse(body.intersects(p.getBoundingBox()), "not in his body grown by 1.5: " + p.position() + " beside " + k.position());
            h.assertTrue(Math.hypot(p.getX() - k.getX(), p.getZ() - k.getZ()) < 4.5, "a few blocks from where they fell");
            h.assertTrue(ZenithArena.inside(c, p.position()), "on the arena's floor");
            CoreTests.eq(h, ZenithArena.GATE, ZenithArena.island(28, 3), "column (28, 3): the east gate's inner pillar row");
            q.teleportTo(level, c.getX() + 28.5, c.getY() - 14, c.getZ() + 3.5, 0, 0);
            h.assertTrue(FallRescue.tick(q), "rescued under the gate");
            CoreTests.eq(h, (double) c.getY(), q.getY(), "on the floor beside the gate, not on its pillar (C + 6)");
        });
    }
}
```

In `SkyTests.fallRescueLandsOnTheFloor`, the javadoc becomes `/** Below the floor - 12 a player lands on the floor right above where they fell (the final review's M6: island 2 there) and pays a fifth of their health. */`, and

```java
            h.assertTrue(Math.hypot(p.getX() - c.getX() - 0.5, p.getZ() - c.getZ() - 0.5) <= ZenithArena.CENTRAL_RADIUS, "on the central island");
```

becomes

```java
            CoreTests.eq(h, new Vec3(c.getX() + 12.5, c.getY(), c.getZ() + 3.5), p.position(), "right above where they fell");
            CoreTests.eq(h, 2, ZenithArena.island(12, 3), "on island 2");
```

In `ZenithWorldTests.arrivalSpawnAndBox` replace

```java
        h.assertTrue(ZenithArena.inside(c, new Vec3(1000.5 + 40, 120, 2000.5)), "radius 40");
        h.assertFalse(ZenithArena.inside(c, new Vec3(1000.5 + 41, 120, 2000.5)), "not wider");
```

by

```java
        h.assertTrue(ZenithArena.inside(c, new Vec3(1000.5 + 46, 120, 2000.5)), "radius 46 (the aerial finale's room)");
        h.assertFalse(ZenithArena.inside(c, new Vec3(1000.5 + 47, 120, 2000.5)), "not wider");
        CoreTests.eq(h, 40.0, ZenithArena.SOFT_EDGE, "the soft edge for fliers at 40, inside the box");
```

and its javadoc's `the box from the floor - 24 to C + 72` becomes `the box of radius 46 from the floor - 24 to C + 72`.

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_edge:|^b3a_(sky|zenith_world):'`
Expected: compile errors (`SOFT_EDGE`), then (once it compiles with a stub) failures.

- [ ] **Step 2: The box and `safeFloorNear`**

In `src/main/java/com/celestialascent/zenith/ZenithArena.java`:

1. Replace

```java
    /** The arena's box (inside, the sweep, leaving the area): radius 40 round C's column, from the floor - 24 to C + 72. */
    public static final double BOX_RADIUS = 40;
```

by

```java
    /**
     * The arena's box (inside, the sweep, leaving the area): radius 46 round C's column (decision E: room for his aerial
     * finale past the disc's 30.5), from the floor - 24 to C + 72.
     */
    public static final double BOX_RADIUS = 46;
    /** His ascended form's soft edge: a flier more than this (flat) from C is pushed back (FirstAscendant's Finale). */
    public static final double SOFT_EDGE = 40;
```

2. After `safeFloor` add (with the import `net.minecraft.util.Mth`):

```java

    /**
     * The nearest standing spot of the arena to a fall at (x, z) (the final review's M6): a solid top under two blocks of
     * air, from the floor's top up to six above, in square rings outward from the fall's column (lowest first in each
     * column), within the disc, never a gate's pillar top; never the top of a block a boss raised (as {@link #safeFloor}),
     * and never where a player standing there would touch {@code avoid} (the boss's body grown by 1.5). With none,
     * {@link #safeFloor} from C.
     */
    public static @Nullable Vec3 safeFloorNear(ServerLevel l, BlockPos centre, double x, double z, @Nullable AABB avoid) {
        ArenaEditData edits = ArenaEditData.get(l);
        int fx = Mth.floor(x), fz = Mth.floor(z);
        for (int r = 0; r <= 2 * HALF; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    int cx = fx + dx - centre.getX(), cz = fz + dz - centre.getZ();
                    if (cx * cx + cz * cz > FLOOR_RADIUS * FLOOR_RADIUS) continue;
                    if (island(cx, cz) == GATE) continue; // a gate's pillar: a ruin out of the islands' reach once the seams are gone
                    for (int dy = 0; dy <= 6; dy++) {
                        BlockPos feet = new BlockPos(fx + dx, centre.getY() + dy, fz + dz), under = feet.below();
                        if (!l.getBlockState(under).isFaceSturdy(l, under, Direction.UP) || !l.getBlockState(feet).isAir()
                                || !l.getBlockState(feet.above()).isAir() || edits.raisedByBoss(l, under)) continue;
                        Vec3 spot = Vec3.atBottomCenterOf(feet);
                        if (avoid != null && avoid.intersects(new AABB(spot.x - 0.3, spot.y, spot.z - 0.3, spot.x + 0.3, spot.y + 1.8, spot.z + 0.3))) continue;
                        return spot;
                    }
                }
            }
        }
        return safeFloor(l, centre);
    }
```

and `safeFloor`'s javadoc gains: "The rescue itself lands near the fall ({@link #safeFloorNear}); this is its fallback."

3. In `src/main/java/com/celestialascent/ascendant/Echoes.java`, `RANGE`'s javadoc (lines 51 and 52): `{@link ZenithArena#BOX_RADIUS} (40)` becomes `{@link ZenithArena#BOX_RADIUS} (46)`, and `40.5 from C's centre along each axis` becomes `46.5 from C's centre along each axis`. `RANGE` itself stays 48 (the javadoc already says it alone does not cover a throne).

- [ ] **Step 3: The rescue near the fall point**

In `src/main/java/com/celestialascent/zenith/FallRescue.java`, replace

```java
            Vec3 to = ZenithArena.safeFloor(level, run.centre());
```

by

```java
            // The nearest safe floor to where they fell (the final review's M6), never in the boss's body grown by 1.5.
            com.celestialascent.boss.CelestialBoss boss = run.currentBoss(level);
            AABB avoid = boss == null || !boss.isAlive() ? null : boss.getBoundingBox().inflate(1.5);
            Vec3 to = ZenithArena.safeFloorNear(level, run.centre(), p.getX(), p.getZ(), avoid);
```

(with the import `net.minecraft.world.phys.AABB`), and the class javadoc's "goes to the arena's nearest safe floor (ZenithArena.safeFloor)" becomes "goes to the arena's safe floor nearest the fall (ZenithArena.safeFloorNear, never in the boss's body)". A creative participant is still rescued and pays nothing (a creative player takes no damage); a flier or a glider below the line is rescued and pays: below the islands is the void (decision E; Task 29 writes both into "Known limits").

- [ ] **Step 4: The soft edge**

In `src/main/java/com/celestialascent/ascendant/finale/Finale.java`:

1. Add the imports `java.util.HashMap`, `java.util.Map`, `java.util.UUID`.
2. After `SEAM_NEAR` add:

```java
    /** The soft edge's push back toward C (blocks a tick) and the gap between its lines to one player. */
    public static final double EDGE_PUSH = 0.8;
    public static final int EDGE_GAP = 40;
    /** The last edge line each player was told (not saved: a line again after a reload at worst). */
    private final Map<UUID, Long> edgeTold = new HashMap<>();
```

3. In `step(...)`, before `motion.tick(target);` add `edgeTick();`.
4. Add:

```java
    /**
     * The soft edge of his aerial arena (decision E): once his sky is free, on a throne, each player of the arena flying or
     * gliding more than ZenithArena.SOFT_EDGE (flat) from C is pushed back toward C on each step while out there (its
     * upward speed kept), and told "The Zenith ends here" at most once every {@link #EDGE_GAP} ticks. Past the box's 46
     * the run's own rule drops them, as ever.
     */
    private void edgeTick() {
        if (!skyFree || !onThrone()) return;
        BlockPos c = centre();
        double cx = c.getX() + 0.5, cz = c.getZ() + 0.5;
        long now = host.level().getGameTime();
        Component line = null;
        for (Player p : playersInArena()) {
            if (!FinaleMotion.aloft(p)) continue;
            double dx = p.getX() - cx, dz = p.getZ() - cz, d = Math.hypot(dx, dz);
            if (d <= ZenithArena.SOFT_EDGE) continue;
            p.setDeltaMovement(-dx / d * EDGE_PUSH, Math.max(0, p.getDeltaMovement().y), -dz / d * EDGE_PUSH);
            p.hurtMarked = true;
            Long last = edgeTold.get(p.getUUID());
            if (last != null && now - last < EDGE_GAP && now >= last) continue;
            edgeTold.put(p.getUUID(), now);
            if (line == null) line = Component.translatable("message.celestialascent.zenith.edge").withColor(CelestialBoss.accentColor("first_ascendant"));
            p.displayClientMessage(line, true);
        }
    }
```

- [ ] **Step 5: The line**

`LangGen.firstAscendant()`, after the `sky_free` line: `        add("message.celestialascent.zenith.edge", "The Zenith ends here");`
`LangGenDe.firstAscendant()`, after its `sky_free` line: `        de("message.celestialascent.zenith.edge", "Hier endet der Zenit");`
`AscendantTextTests`: on `KEYS`, after `"message.celestialascent.zenith.sky_free",` add `"message.celestialascent.zenith.edge",`; the count `58` becomes `59`.

- [ ] **Step 6: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_|^b3a_(sky|zenith_world|flow|e2e|texts|void):'`
Expected: `All <n> required tests passed :)`, n = b3b 18 (16 and the 2 new) + b3a_sky 7 + b3a_zenith_world 5 + b3a_flow 7 + b3a_e2e 5 + b3a_texts 3 + b3a_void 11 = 56.

- [ ] **Step 7: Mutation checks**

1. In `FallRescue.tick` pass `null` for `avoid`. Run `^b3b_edge:`. Expected: FAIL in `aRescueNeverLandsInHisBody` (`not in his body grown by 1.5`). Restore.
2. In `FallRescue.tick` use `ZenithArena.safeFloor(level, run.centre())` again. Run `^b3a_sky:`. Expected: FAIL in `fallRescueLandsOnTheFloor` (`right above where they fell`). Restore.
3. In `Finale.edgeTick` delete `if (!FinaleMotion.aloft(p)) continue;`. Run `^b3b_edge:`. Expected: FAIL (`one standing, not flying, is not pushed`). Restore.
4. In `Finale.edgeTick` delete the `if (last != null && ...) continue;` line. Run `^b3b_edge:`. Expected: FAIL (`still once within 40 ticks`). Restore.
5. In `Finale.playersInArena` drop `!p.isSpectator() &&`. Run `^b3b_edge:`. Expected: FAIL (`a spectator is not pushed`: a spectator flies). Restore.
6. In `Finale.playersInArena` drop `&& ZenithArena.inside(c, p.position())`. Run `^b3b_edge:`. Expected: FAIL (`a flier outside the box is not pushed`: the square searched holds the diagonal's 50). Restore.
7. In `ZenithArena.safeFloorNear` delete the `GATE` line. Run `^b3b_edge:`. Expected: FAIL in `aRescueNeverLandsInHisBody` (`on the floor beside the gate, not on its pillar (C + 6): expected ... but was ...`). Restore; rerun: 2 pass.

- [ ] **Step 8: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1850 required tests passed :)`.

- [ ] **Step 9: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: the files of this task's commit and nothing else; of the generated files only `en_us.json` and `de_de.json`.

- [ ] **Step 10: Encodings check** (header), with `t07`.

- [ ] **Step 11: Commit**

Message file `...\scratchpad\b3b\t07\msg.txt`:

```
B3b Task 7: the aerial arena: the box, the soft edge, the rescue

The Zenith's box grows to radius 46 (its top stays C + 72). Once his
sky is free, a player flying or gliding more than 40 blocks from C is
pushed back toward C while out there, told "The Zenith ends here" at
most once in 40 ticks; spectators, players outside the box and players
on the ground are left alone. The fall rescue lands a player on the
safe floor nearest where they fell (the final review's M6), never in
the boss's body grown by 1.5 nor on a gate's pillar, its cost and
rules unchanged.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A src/main/java src/generated/resources && git status --short` (expected: nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t07/msg.txt`

---

## Phase E: the ascended form's moves

Five tasks, one group of moves each, then the ultimate (Phase F). Every stage-5 attack is `phases(ASCENDED, ASCENDED)`, registered from `FirstAscendant.registerAttacks` after the realms (decision G), and carries `.noAnimation()` until Tasks 18 and 19 give it its own clip (BALANCE B3b decision 6). Each new attack adds its row to `AscendantDamage.FINALE` in the same task (`AscendantDamageTests.everyAttackOfHisHasARow` requires one). Every zone of a stage-5 move lies on `Finale.finaleGround` (never `floor(position())`, which looks from his height in flight), every hit lands inside a warning that stands on its tick (`untilHit` for a warning drawn as an attack starts), and each hit has its class (BALANCE B3b's damage table).

### Task 8: The finale's damage table, Wing Gale, Crown Dive and their combo

**Spec:** §2.4 (`wing_gale`: a gale cone that pushes players back 10 blocks; `crown_dive`: picks a target's island, rises and dives onto it, a large warning circle, the island shakes; the combo `wing_gale` → `crown_dive`), §3.2. **Decisions:** G (ids, placement, the numbers within R1 to R3 at 22 in `AscendantDamage`, hazard or blow, the gale's push through `SafePush` for the grounded and full for fliers, the dive's circle of 6 on the target's island floor, a flier's island by `islandOf`, hits 6 above the floor, the shake), C (`finaleGround`).

The stage-5 table: a record `AscendantDamage.FinaleAttack(id, hits, shadowed, shadow, ultimate)` and its list `FINALE` (each row's hits, its hits when it leaves a shadow, the shadow's hit; Task 9 brings the shadows), checked by a new pure test. `ascendant/finale/FinaleMoves` is the base of a move group (as `KnightRealm` is of a realm); `AscendedMoves` holds Wing Gale and Crown Dive here (Tasks 9 and 10 add Shadow Echo and the beam).

- **Wing Gale** (a blow): a cone of 40° half angle and reach 14, on the ground under him toward his target, warned through its windup; at the impact every enemy in the cone's column up to his head takes 24 once, and each it lands on is pushed away from him: a flier or glider 0.9 a tick (some 10 blocks in the air), a grounded player 1.35 with a lift of 0.45 (some 10 blocks), shortened by `SafePush` so that it lands on ground (never off an island).
- **Crown Dive** (a blow): his target's island (on a throne `ZenithArena.islandOf` under it, a flier's too; off a throne the ground under it), the spot on that island's floor nearest the target (a block inside the edge), a circle of radius 6 there warned from its start; he rises 4 over 14 ticks, holds, and plunges in its last 6 ticks to 2 above the spot (the floor of his bounds); at the impact, if he got there (within 1.5), every enemy in the circle's column up to 6 above the floor takes 30 once and the island shakes (stone dust on its edge columns, a rumble); a plunge a block kept him from fizzles (gold dust and a hiss, no hit), as a Verdict does. He stays low through its 24-tick recovery: the grounded players' opening.
- **`ascended_onslaught`**: Wing Gale, then Crown Dive on the tick it ends, from stage 5.

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/AscendantDamage.java` (LF: the finale's constants, `FinaleAttack`, `FINALE`, `finale(id)`)
- Create: `src/main/java/com/celestialascent/ascendant/finale/FinaleMoves.java` (LF)
- Create: `src/main/java/com/celestialascent/ascendant/finale/AscendedMoves.java` (LF)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: the moves and the combo registered)
- Modify: `src/main/java/com/celestialascent/test/AscendantDamageTests.java` (LF: `everyAttackOfHisHasARow` reads both lists; `theFinaleKeepsR1R2R3`)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (LF: `K_DIVE_ISLAND` 144)
- Modify: `src/main/java/com/celestialascent/test/AscendantLookTests.java` (LF: `everyClipOfHisSetIsThere` counts his animated attacks; a stage-5 move may play no clip until Tasks 18 and 19 give it one)
- Modify: `tools/art/timings/first_ascendant.json` (regenerated: two attacks, a combo)
- Test: `src/main/java/com/celestialascent/test/AscendedMoveTests.java` (new, LF, batch `b3b_moves`, 5 tests; with `theFinaleKeepsR1R2R3`, 6 in the batch)

- [ ] **Step 1: The failing tests**

In `TrialTestKit.java`, after the `K_SOFT_EDGE...` line add:

```java
    /** His moves on a throne: Crown Dive on a flier's island. */
    static final int K_DIVE_ISLAND = 144;
```

In `AscendantDamageTests.java`:

1. Add `static final String MOVES = "b3b_moves";` after `KIT`, and the import `com.celestialascent.boss.difficulty.BossReference` (present) and `java.util.ArrayList`, `java.util.List`.
2. `everyAttackOfHisHasARow` becomes:

```java
    /** Every attack he has has its row (the knight's or the finale's), and every row is an attack of his. */
    @GameTest(template = CoreTests.FLOOR, batch = KIT)
    public static void everyAttackOfHisHasARow(GameTestHelper h) {
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (BossAttack a : k.moveset()) {
            h.assertTrue(AscendantDamage.row(a.id) != null || AscendantDamage.finale(a.id) != null, a.id + " has no row in AscendantDamage");
        }
        for (AscendantDamage.Attack row : AscendantDamage.ATTACKS) h.assertTrue(k.attack(row.id()) != null, row.id() + " is a row but no attack of his");
        for (AscendantDamage.FinaleAttack row : AscendantDamage.FINALE) h.assertTrue(k.attack(row.id()) != null, row.id() + " is a row but no attack of his");
        k.discard();
        h.succeed();
    }
```

3. Add:

```java
    /**
     * The ascended form's table (BALANCE B3b): one row per stage-5 attack of his, each allowed only in stage 5; every hit
     * in R1; an attack's total within R2 (an ultimate's within 3.5 m); an attack that leaves a shadow keeps its shadowed
     * hits in R1 and, with its shadow (one of them, never more), within R2; Shadow Echo deals nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES)
    public static void theFinaleKeepsR1R2R3(GameTestHelper h) {
        double m = BossReference.row("first_ascendant").typicalHit();
        float low = ceilTo(0.5 * m, 0.5), high = floorTo(2 * m, 0.5), r2 = (float) (2.5 * m), ultimate = (float) (3.5 * m);
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        Set<String> ids = new HashSet<>();
        for (AscendantDamage.FinaleAttack a : AscendantDamage.FINALE) {
            h.assertTrue(ids.add(a.id()), "one row per attack: " + a.id());
            BossAttack attack = k.attack(a.id());
            h.assertTrue(attack != null, a.id() + " is his");
            for (int p = 0; p <= FirstAscendant.ASCENDED; p++) CoreTests.eq(h, p == FirstAscendant.ASCENDED, attack.allowedIn(p), a.id() + " in stage index " + p);
            CoreTests.eq(h, a.ultimate(), attack.isUltimate(), a.id() + ": an ultimate as its row says");
            if (a.hits().length == 0) {
                CoreTests.eq(h, "shadow_echo", a.id(), "only Shadow Echo deals nothing");
                CoreTests.eq(h, 0, a.shadowed().length, a.id() + ": no shadowed hits");
                continue;
            }
            for (float x : a.hits()) h.assertTrue(x >= low && x <= high, a.id() + ": hit " + x + " outside R1");
            h.assertTrue(a.total() <= (a.ultimate() ? ultimate : r2), a.id() + ": " + a.total() + " over R2");
            if (a.shadowed().length == 0) {
                CoreTests.eq(h, 0f, a.shadow(), a.id() + ": no shadow without shadowed hits");
                continue;
            }
            CoreTests.eq(h, a.hits().length, a.shadowed().length, a.id() + ": one shadowed number per hit");
            float worst = 0;
            for (float x : a.shadowed()) {
                h.assertTrue(x >= low && x <= high, a.id() + ": shadowed hit " + x + " outside R1");
                worst = Math.max(worst, x);
            }
            h.assertTrue(a.shadow() >= low && a.shadow() <= worst, a.id() + ": the shadow repeats one hit, never more");
            h.assertTrue(a.shadowedTotal() + a.shadow() <= r2, a.id() + ": " + a.shadowedTotal() + " + shadow " + a.shadow() + " over R2");
        }
        List<String> stage5 = new ArrayList<>();
        for (BossAttack a : k.moveset()) if (a.minPhase() == FirstAscendant.ASCENDED) stage5.add(a.id);
        CoreTests.eq(h, stage5.size(), AscendantDamage.FINALE.size(), "a row for each stage-5 attack: " + stage5);
        k.discard();
        h.succeed();
    }
```

`BossAttack.minPhase()` is the accessor `AttackSurvey` uses (`a.minPhase() != stage`); if it is a field, use `a.minPhase`.

Create `src/main/java/com/celestialascent/test/AscendedMoveTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.AscendedMoves;
import com.celestialascent.ascendant.finale.FinaleMotion;
import com.celestialascent.boss.BossHazardDamage;
import com.celestialascent.boss.BossTimings;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The ascended form's moves (spec §2.4; decision G): Wing Gale, Crown Dive and their combo. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendedMoveTests {
    static final String MOVES = AscendantDamageTests.MOVES;
    static final int START = AscendantKitTests.START;
    static final int GOLD = FirstAscendant.GOLD;

    /**
     * A knight in his ascended form on the test floor, his home at (8, 2, 8), held over (8.5, 7, 4.5): 5 above the floor and
     * 8 from {@code target} at (8.5, 2, 12.5) toward his home, where his flight keeps him (his hover spot for it).
     */
    static FirstAscendant hovering(GameTestHelper h, ServerPlayer target) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        AscendantKitTests.target(h, k, target);
        h.runAfterDelay(3, () -> {
            Vec3 at = h.absoluteVec(new Vec3(8.5, 7, 4.5));
            k.teleportTo(at.x, at.y, at.z);
        });
        return k;
    }

    /**
     * {@code p}'s last hit was his hazard ({@code hazard}: BossHazardDamage) or his blow, as BALANCE B3b's table gives each
     * of his stage-5 hits its class. Read within 40 ticks of the hit (a player keeps its last damage source that long).
     */
    static void struckBy(GameTestHelper h, ServerPlayer p, boolean hazard, String what) {
        DamageSource src = p.getLastDamageSource();
        h.assertTrue(src != null && src.is(BossHazardDamage.TYPE) == hazard,
                what + (hazard ? ": a hazard, not a blow: " : ": a blow, not a hazard: ") + src);
    }

    /** His two sky moves and their combo, each only in stage 5; the combo's links in order. */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES)
    public static void theSkyMovesAndTheirCombo(GameTestHelper h) {
        FirstAscendant k = com.celestialascent.ascendant.Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (String id : AscendedMoves.SKY_MOVES) {
            h.assertTrue(k.attack(id) != null, id + " is his");
            h.assertTrue(k.attack(id).allowedIn(FirstAscendant.ASCENDED) && !k.attack(id).allowedIn(FirstAscendant.VOID), id + ": stage 5 only");
        }
        h.assertTrue(k.combo(AscendedMoves.COMBO) != null, "the ascended onslaught");
        // Its links and first stage as the timings file writes them (BossCombo keeps them package-private).
        JsonObject combo = null;
        for (var e : BossTimings.of(k).getAsJsonArray("combos")) {
            if (e.getAsJsonObject().get("id").getAsString().equals(AscendedMoves.COMBO)) combo = e.getAsJsonObject();
        }
        h.assertTrue(combo != null, "the combo in his timings");
        CoreTests.eq(h, "[\"wing_gale\",\"crown_dive\"]", combo.get("links").toString(), "the gale, then the dive");
        CoreTests.eq(h, 5, combo.get("fromStage").getAsInt(), "from stage 5");
        k.discard();
        h.succeed();
    }

    /**
     * Wing Gale: its cone on the floor under him, warned to the impact; it strikes the grounded target and a flier in its
     * column (24 each), never one beside it; the flier is pushed away 0.9 a tick, the grounded one away and up, never more
     * than the gale's push (kept on its island over a gap: the arena proof's).
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 200)
    public static void wingGaleStrikesAndPushes(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(8.5, 6, 10.5));
        ServerPlayer aside = AscendantKitTests.victim(h, new Vec3(14.5, 2, 4.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        FirstAscendant k = hovering(h, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        float[] onAside = TrialArenaMechanicsTests.tracker(h, k, aside);
        // Forced at START, his attack's tick 0 comes on START + 1: the impact on START + 1 + GALE_WINDUP.
        int hit = START + 1 + AscendedMoves.GALE_WINDUP;
        h.runAfterDelay(START, () -> k.forceAttack("wing_gale", target));
        h.runAfterDelay(hit - 1, () -> {
            AscendantKitTests.standsOnTheHit(h, target.position(), GOLD, "the cone over the target");
            AscendantKitTests.standsOnTheHit(h, new Vec3(flier.getX(), target.getY(), flier.getZ()), GOLD, "the cone under the flier");
        });
        h.runAfterDelay(hit + 1, () -> {
            AscendantKitTests.near(h, AscendantDamage.GALE, onTarget[0], "the target");
            AscendantKitTests.near(h, AscendantDamage.GALE, onFlier[0], "the flier in the cone's column");
            AscendantKitTests.near(h, 0, onAside[0], "nobody beside the cone");
            struckBy(h, target, false, "the gale");
            h.assertTrue(flier.getDeltaMovement().z > AscendedMoves.GALE_PUSH_AIR - 0.05, "the flier pushed away in full: " + flier.getDeltaMovement());
            h.assertTrue(target.getDeltaMovement().z > 0 && target.getDeltaMovement().y > 0, "the grounded one pushed away and up: " + target.getDeltaMovement());
            h.assertTrue(target.getDeltaMovement().z <= AscendedMoves.GALE_PUSH_GROUND + 1e-6, "never more than the gale's push (SafePush shortens it over a gap: the arena proof on the islands)");
            h.succeed();
        });
    }

    /**
     * Crown Dive off a throne: its circle of 6 on the floor at the target, warned from its start to the impact; he rises,
     * then plunges to 2 above the spot; the target and a player 3 from it take 30, one 7 away nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 200)
    public static void crownDiveLandsInItsCircle(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer near = AscendantKitTests.victim(h, new Vec3(8.5, 2, 15.5));
        ServerPlayer far = AscendantKitTests.victim(h, new Vec3(1.5, 2, 12.5));
        FirstAscendant k = hovering(h, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] onNear = TrialArenaMechanicsTests.tracker(h, k, near);
        float[] onFar = TrialArenaMechanicsTests.tracker(h, k, far);
        int hit = START + 1 + AscendedMoves.DIVE_WINDUP; // his attack's tick 0 comes on START + 1
        double[] top = {0};
        h.runAfterDelay(START, () -> k.forceAttack("crown_dive", target));
        h.runAfterDelay(START + AscendedMoves.DIVE_RISE + 1, () -> top[0] = k.getY());
        h.runAfterDelay(hit - 1, () -> AscendantKitTests.standsOnTheHit(h, near.position(), GOLD, "the dive's circle"));
        h.runAfterDelay(hit + 1, () -> {
            h.assertTrue(top[0] > h.absoluteVec(new Vec3(0, 7, 0)).y + 3, "he rose first: " + top[0]);
            Vec3 landing = h.absoluteVec(new Vec3(8.5, 2 + FinaleMotion.FLIGHT_FLOOR, 12.5));
            h.assertTrue(k.position().distanceTo(landing) < AscendedMoves.DIVE_LAND, "down on the spot: " + h.relativeVec(k.position()));
            AscendantKitTests.near(h, AscendantDamage.DIVE, onTarget[0], "the target");
            AscendantKitTests.near(h, AscendantDamage.DIVE, onNear[0], "3 from it, in the circle");
            AscendantKitTests.near(h, 0, onFar[0], "7 from it: outside");
            struckBy(h, target, false, "the dive");
            h.succeed();
        });
    }

    /** A dive kept from its spot (a block over it) fizzles: no hit, though the target stood in the circle. */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 200)
    public static void aDiveThatCannotLandFizzles(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        AscendantKitTests.build(h, new BlockPos(6, 9, 10), new BlockPos(11, 9, 15)); // a roof over the spot, under his plunge
        FirstAscendant k = hovering(h, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        h.runAfterDelay(START, () -> k.forceAttack("crown_dive", target));
        h.runAfterDelay(START + AscendedMoves.DIVE_WINDUP + 2, () -> {
            AscendantKitTests.near(h, 0, onTarget[0], "no landing, no hit");
            h.succeed();
        });
    }

    /**
     * On a throne, a flier over the seam between the central island and island 1 (closer to island 1's disc): the dive
     * takes island 1, its circle on the island's floor (C.y, never at his height) round the island's spot nearest the
     * flier, a block inside its edge (never round the flier's own column); he comes down over that spot and strikes the
     * flier 5 above the floor.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 300)
    public static void onAThroneTheDiveTakesTheFliersIsland(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_DIVE_ISLAND);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        AscendantKitTests.target(h, k, flier);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        Vec3 spot = new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 12.5); // island 1 (centre 19 out, radius 8): 7 from its centre
        Vec3 farSide = new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 18.0); // in the circle round the spot, 7.3 from the flier's column
        h.runAfterDelay(3, () -> flier.teleportTo(level, c.getX() + 0.5, c.getY() + 5, c.getZ() + 10.7, 0, 0));
        h.runAfterDelay(START, () -> k.forceAttack("crown_dive", flier));
        // Forced at START, his attack's tick 0 comes on START + 1: the impact on START + 1 + DIVE_WINDUP.
        h.runAfterDelay(START + AscendedMoves.DIVE_WINDUP, () -> {
            AscendantKitTests.standsOnTheHit(h, spot, GOLD, "the circle on island 1's floor");
            AscendantKitTests.standsOnTheHit(h, farSide, GOLD, "the circle on island 1's floor, round the island's spot");
        });
        h.runAfterDelay(START + AscendedMoves.DIVE_WINDUP + 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.DIVE, onFlier[0], "the flier 5 above the floor, in the circle's column");
            h.assertTrue(k.position().distanceTo(spot.add(0, FinaleMotion.FLIGHT_FLOOR, 0)) < AscendedMoves.DIVE_LAND,
                    "down over the island's spot: " + k.position().subtract(Vec3.atLowerCornerOf(c)));
            h.succeed();
        });
    }
}
```

In `AscendantLookTests.java`, `everyClipOfHisSetIsThere` would refuse his first attack without a clip (and his count of twelve). Replace its loop over `k.moveset()` and the two assertions after it:

```java
        for (BossAttack a : k.moveset()) {
            Float ticks = clips.get("attack." + a.id);
            if (ticks == null || Math.round(ticks) != a.duration()) missing.add("attack." + a.id + " (" + ticks + " for " + a.duration() + ")");
        }
        CoreTests.eq(h, List.of(), missing, "his clips");
        CoreTests.eq(h, 12, k.moveset().size(), "his twelve attacks");
```

by

```java
        int unanimated = 0;
        for (BossAttack a : k.moveset()) {
            if (!a.isAnimated()) {
                // a move of his ascended form whose clip is not made yet: stage 5 only, and it plays none
                h.assertTrue(a.allowedIn(FirstAscendant.ASCENDED) && !a.allowedIn(FirstAscendant.VOID), a.id + " plays no clip: a stage-5 move only");
                unanimated++;
                continue;
            }
            Float ticks = clips.get("attack." + a.id);
            if (ticks == null || Math.round(ticks) != a.duration()) missing.add("attack." + a.id + " (" + ticks + " for " + a.duration() + ")");
        }
        CoreTests.eq(h, List.of(), missing, "his clips");
        CoreTests.eq(h, 12, k.moveset().size() - unanimated, "his twelve animated attacks, each with its own clip");
```

(The javadoc stays; Task 18 raises the count to 17, Task 19 to all 21 and removes the branch.)

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_moves:|^b3a_kit:everyattack'`
Expected: compile errors: `AscendantDamage.FINALE`, `FinaleAttack`, `finale(...)`, `GALE`, `DIVE`, `AscendedMoves` do not exist.

- [ ] **Step 2: The finale's table**

In `src/main/java/com/celestialascent/ascendant/AscendantDamage.java`:

1. After the Void realm's line (`public static final float GRASP = 26f, RIFT = 20f, HOLE_EDGE = 6f;`) add:

```java
    // the ascended form (stage 5); an attack that leaves a shadow (a Shadow Echo charge) deals its shadowed numbers
    public static final float GALE = 24f;
    public static final float DIVE = 30f, DIVE_SHADOWED = 26f;
```

2. After the record `Attack` add:

```java
    /**
     * One stage-5 attack's numbers (BALANCE B3b): its hits on one player (each pattern once), its hits when it leaves a
     * shadow (a Shadow Echo charge: empty for an attack that never does), the shadow's hit (0: none), and whether it is an
     * ultimate (R2 then 3.5 m). Immutable as {@link Attack}.
     */
    public record FinaleAttack(String id, float[] hits, float[] shadowed, float shadow, boolean ultimate) {
        public FinaleAttack {
            hits = hits.clone();
            shadowed = shadowed.clone();
        }

        @Override
        public float[] hits() {
            return hits.clone();
        }

        @Override
        public float[] shadowed() {
            return shadowed.clone();
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof FinaleAttack a && id.equals(a.id) && Arrays.equals(hits, a.hits) && Arrays.equals(shadowed, a.shadowed)
                    && Float.compare(shadow, a.shadow) == 0 && ultimate == a.ultimate;
        }

        @Override
        public int hashCode() {
            return Objects.hash(id, Arrays.hashCode(hits), Arrays.hashCode(shadowed), shadow, ultimate);
        }

        @Override
        public String toString() {
            return "FinaleAttack[" + id + ", hits=" + Arrays.toString(hits) + ", shadowed=" + Arrays.toString(shadowed) + ", shadow=" + shadow
                    + (ultimate ? ", ultimate" : "") + "]";
        }

        public float total() {
            float t = 0;
            for (float x : hits) t += x;
            return t;
        }

        public float shadowedTotal() {
            float t = 0;
            for (float x : shadowed) t += x;
            return t;
        }
    }
```

3. After the list `ATTACKS` add:

```java
    /** The ascended form's attacks (stage 5), in his registration's order. */
    public static final List<FinaleAttack> FINALE = List.of(
            new FinaleAttack("wing_gale", new float[]{GALE}, new float[]{GALE}, GALE, false),
            new FinaleAttack("crown_dive", new float[]{DIVE}, new float[]{DIVE_SHADOWED}, DIVE_SHADOWED, false));

    public static @Nullable FinaleAttack finale(String id) {
        for (FinaleAttack a : FINALE) if (a.id().equals(id)) return a;
        return null;
    }
```

4. The class javadoc gains: "His ascended form's numbers are the list {@link #FINALE}: each attack's hits, and the lower ones it deals when it leaves a shadow (Shadow Echo's charge), so attack and shadow keep R2 as phase 4's do."

- [ ] **Step 3: `FinaleMoves`**

Create `src/main/java/com/celestialascent/ascendant/finale/FinaleMoves.java` (LF):

```java
package com.celestialascent.ascendant.finale;

import com.celestialascent.boss.BossAttack;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * One group of his ascended form's moves (decision G), registered with his attacks once ({@link #registerMoves}), each
 * allowed in stage 5 alone. As his realms, a group is made in his registerAttacks, before his own fields are
 * initialised: its constructor only stores the host, and it reads nothing of him until a move of it runs.
 */
public abstract class FinaleMoves {
    protected final FinaleHost host;

    protected FinaleMoves(FinaleHost host) {
        this.host = host;
    }

    /** Its moves, added to {@code attacks} in their order. */
    public abstract void registerMoves(List<BossAttack> attacks);

    /** The ground a stage-5 zone lies on under {@code p} ({@link Finale#finaleGround}): never from his height in flight. */
    protected Vec3 ground(Vec3 p) {
        return host.finale().finaleGround(p);
    }

    /** Moves him toward {@code p} with collision (a scripted move: never through a block). */
    protected void toward(Vec3 p) {
        host.moveSelf(p.subtract(host.position()));
    }
}
```

- [ ] **Step 4: `AscendedMoves`**

Create `src/main/java/com/celestialascent/ascendant/finale/AscendedMoves.java` (LF):

```java
package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.RealmHost;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.celestialascent.ascendant.KnightMotion.flat;

/**
 * His ascended form's own moves (spec §2.4): Wing Gale and Crown Dive, and their combo {@link #COMBO}.
 */
public final class AscendedMoves extends FinaleMoves {
    public AscendedMoves(FinaleHost host) {
        super(host);
    }

    public static final List<String> SKY_MOVES = List.of("wing_gale", "crown_dive");
    /** Wing Gale, then Crown Dive (spec §2.4). */
    public static final String COMBO = "ascended_onslaught";

    /** Wing Gale: a cone of {@link #GALE_HALF_ANGLE} and reach {@link #GALE_REACH} on the ground under him toward his target. */
    public static final int GALE_WINDUP = 16, GALE_ACTIVE = 4, GALE_RECOVERY = 16;
    public static final double GALE_REACH = 14, GALE_HALF_ANGLE = 40;
    /**
     * Its push on a player it lands on, away from him: a flier or glider GALE_PUSH_AIR a tick (it keeps 0.91 of it a tick in
     * the air: some 10 blocks); a grounded one GALE_PUSH_GROUND with a lift of GALE_LIFT (some 10 blocks over a flat floor),
     * shortened by SafePush to land on ground.
     */
    public static final double GALE_PUSH_AIR = 0.9, GALE_PUSH_GROUND = 1.35, GALE_LIFT = 0.45;
    /**
     * Crown Dive: he rises {@link #DIVE_RISE_HEIGHT} over its first DIVE_RISE ticks, holds, and plunges in the last
     * DIVE_PLUNGE ticks of its windup; a circle of DIVE_RADIUS, its hits DIVE_UP above the floor; a landing within
     * DIVE_LAND of its goal strikes, a farther one fizzles. He stays low through its long recovery.
     */
    public static final int DIVE_WINDUP = 28, DIVE_RISE = 14, DIVE_PLUNGE = 6, DIVE_ACTIVE = 4, DIVE_RECOVERY = 24;
    public static final double DIVE_RADIUS = 6, DIVE_RISE_HEIGHT = 4, DIVE_UP = 6, DIVE_LAND = 1.5;

    /** The running move's flat direction, held while it runs. */
    private Vec3 aim = new Vec3(0, 0, 1);
    /** The running gale's cone, as its warning was drawn. */
    private Telegraph gale = Telegraph.circle(Vec3.ZERO, 1);
    /** The running dive: its island (-1 off a throne), its spot and circle, his start, his height and his landing. */
    private int diveIsland = -1;
    private Vec3 diveSpot = Vec3.ZERO, diveFrom = Vec3.ZERO, diveHigh = Vec3.ZERO, diveLanding = Vec3.ZERO;

    @Override
    public void registerMoves(List<BossAttack> attacks) {
        // A gale from his wings: a cone toward his target, its column to his head; a blow, and a push away from him.
        attacks.add(BossAttack.of("wing_gale").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, GALE_REACH + 6).cooldown(100).weight(12).noAnimation()
                .windup(GALE_WINDUP).active(GALE_ACTIVE).recovery(GALE_RECOVERY)
                .onStart((b, t, i) -> {
                    host.freshStrikes();
                    aim = flat(host.position(), t.position());
                    gale = Telegraph.cone(ground(host.position()), aim, GALE_HALF_ANGLE, GALE_REACH);
                    host.telegraph(gale, FirstAscendant.GOLD);
                    host.playSound(SoundEvents.ENDER_DRAGON_FLAP, 2f, 0.6f);
                })
                .onTick((b, t, i) -> {
                    if (i < GALE_WINDUP) host.holdFacing(host.position().add(aim));
                })
                .onImpact((b, t, i) -> galeStrike()));

        // He picks his target's island, rises, and dives onto it: a large circle on its floor; the island shakes.
        attacks.add(BossAttack.of("crown_dive").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, 48).cooldown(160).weight(10).noAnimation()
                .windup(DIVE_WINDUP).active(DIVE_ACTIVE).recovery(DIVE_RECOVERY)
                .onStart((b, t, i) -> {
                    host.freshStrikes();
                    diveIsland = islandUnder(t);
                    diveSpot = diveSpot(t, diveIsland);
                    diveFrom = host.position();
                    FinaleMotion motion = host.finale().motion();
                    diveHigh = motion.clamp(diveFrom.add(0, DIVE_RISE_HEIGHT, 0));
                    diveLanding = motion.clamp(diveSpot.add(0, FinaleMotion.FLIGHT_FLOOR, 0));
                    host.telegraph(Telegraph.circle(diveSpot, DIVE_RADIUS), FirstAscendant.GOLD);
                    host.playSound(SoundEvents.PHANTOM_FLAP, 2f, 0.5f);
                })
                .onTick((b, t, i) -> {
                    int plunge = DIVE_WINDUP - DIVE_PLUNGE;
                    if (i < DIVE_RISE) toward(diveFrom.lerp(diveHigh, Finale.smooth((i + 1) / (double) DIVE_RISE)));
                    else if (i >= plunge && i < DIVE_WINDUP) toward(diveHigh.lerp(diveLanding, (i - plunge + 1) / (double) DIVE_PLUNGE));
                    if (i < DIVE_WINDUP) host.holdFacing(diveSpot);
                })
                .onImpact((b, t, i) -> diveImpact()));
    }

    /** The gale: each enemy in the cone's column up to his head once (a blow); each it lands on is pushed away. */
    private void galeStrike() {
        Telegraph cone = gale;
        double up = host.getY() + host.boss().getBbHeight() - cone.origin().y;
        Set<UUID> pattern = new HashSet<>();
        for (LivingEntity e : host.enemiesInColumn(cone, up)) {
            if (host.land(e, galeDamage(), pattern, false) == RealmHost.Landing.LANDED) galePush(e, cone.origin());
        }
        for (int s = 2; s <= (int) GALE_REACH; s += 3) {
            for (int a = -30; a <= 30; a += 15) {
                Vec3 at = cone.origin().add(aim.yRot((float) Math.toRadians(a)).scale(s)).add(0, 1, 0);
                host.particles(ParticleTypes.CLOUD, at, 2, 0.3);
            }
        }
        host.playSound(SoundEvents.ENDER_DRAGON_FLAP, 3f, 0.8f);
    }

    /** The gale's hit on one player: 24 (the table's). */
    private float galeDamage() {
        return AscendantDamage.GALE;
    }

    /**
     * The gale's push on {@code e}, away from {@code from} (flat): a flier its full push in the air; a grounded player its
     * push and lift, shortened by SafePush until it lands on ground (never off an island over the void).
     */
    private void galePush(LivingEntity e, Vec3 from) {
        Vec3 away = flat(from, e.position());
        if (FinaleMotion.aloft(e)) {
            e.setDeltaMovement(away.x * GALE_PUSH_AIR, Math.max(e.getDeltaMovement().y, 0.1), away.z * GALE_PUSH_AIR);
        } else {
            e.setDeltaMovement(SafePush.of(e, new Vec3(away.x * GALE_PUSH_GROUND, GALE_LIFT, away.z * GALE_PUSH_GROUND)));
        }
        e.hasImpulse = true;
        e.hurtMarked = true;
    }

    /** The island under a target (a flier's too: the island whose disc lies nearest), or -1 off a throne. */
    private int islandUnder(LivingEntity t) {
        if (!host.finale().onThrone()) return -1;
        BlockPos c = host.finale().centre();
        return ZenithArena.islandOf(t.getX() - (c.getX() + 0.5), t.getZ() - (c.getZ() + 0.5));
    }

    /**
     * The dive's spot: on island {@code k}'s floor, the point nearest the target a block inside its edge (the island's
     * radius less 1); off a throne the ground under the target ({@link #ground}).
     */
    private Vec3 diveSpot(LivingEntity t, int k) {
        if (k < 0) return ground(t.position());
        BlockPos c = host.finale().centre();
        double cx = c.getX() + 0.5, cz = c.getZ() + 0.5;
        Vec3 o = ZenithArena.islandCentre(k);
        double dx = t.getX() - cx - o.x, dz = t.getZ() - cz - o.z, d = Math.hypot(dx, dz), r = ZenithArena.islandRadius(k) - 1;
        if (d > r) {
            dx *= r / d;
            dz *= r / d;
        }
        return new Vec3(cx + o.x + dx, c.getY(), cz + o.z + dz);
    }

    /**
     * The dive's impact: where he reached his landing (within {@link #DIVE_LAND}), each enemy in the circle's column up to
     * {@link #DIVE_UP} above the floor once (a blow), and the island shakes; where a block kept him from it, it fizzles.
     */
    private void diveImpact() {
        if (host.position().distanceTo(diveLanding) > DIVE_LAND) {
            host.dust(host.position().add(0, 1, 0), FirstAscendant.GOLD, 16, 0.8);
            host.playSound(SoundEvents.FIRE_EXTINGUISH, 1f, 0.6f);
            return;
        }
        Telegraph circle = Telegraph.circle(diveSpot, DIVE_RADIUS);
        Set<UUID> pattern = new HashSet<>();
        for (LivingEntity e : host.enemiesInColumn(circle, DIVE_UP)) host.hit(e, diveDamage(), pattern, false);
        shake();
        host.playSound(SoundEvents.GENERIC_EXPLODE.value(), 3f, 0.5f);
        host.playSound(SoundEvents.ANVIL_LAND, 2f, 0.5f);
    }

    /** The dive's hit on one player: 30 (the table's). */
    private float diveDamage() {
        return AscendantDamage.DIVE;
    }

    /** The island shakes: stone dust along its edge (on a throne), else round the circle; no block changes. */
    private void shake() {
        BlockParticleOption stone = new BlockParticleOption(ParticleTypes.BLOCK, ZenithBlocks.ZENITH_STONE.get().defaultBlockState());
        if (diveIsland >= 0) {
            BlockPos c = host.finale().centre();
            List<int[]> edges = ZenithArena.islandEdges(diveIsland);
            for (int n = 0; n < edges.size(); n += 2) host.particles(stone, Vec3.atBottomCenterOf(c.offset(edges.get(n)[0], 0, edges.get(n)[1])), 3, 0.3);
            return;
        }
        for (int a = 0; a < 360; a += 20) {
            host.particles(stone, diveSpot.add(new Vec3(0, 0, DIVE_RADIUS).yRot((float) Math.toRadians(a))), 3, 0.3);
        }
    }
}
```

- [ ] **Step 5: Register them**

In `src/main/java/com/celestialascent/ascendant/FirstAscendant.java`:

1. Import `com.celestialascent.ascendant.finale.AscendedMoves`.
2. After `private Finale finale;` add `private AscendedMoves ascendedMoves;` (made in `registerAttacks`: no initialiser).
3. In `registerAttacks()` replace

```java
        for (KnightRealm r : List.of(elements, ender, stars, voids)) r.registerMoves(attacks);
        combos.add(BossCombo.of(COMBO, "ascendant_lunge", "crown_combo", "verdict").weight(8).cooldown(300).range(6, 24));
```

(the `finale = new Finale(this);` line Task 4 added right after `voids = new VoidRealm(this);` stays where it is, before every move is registered) by

```java
        for (KnightRealm r : List.of(elements, ender, stars, voids)) r.registerMoves(attacks);
        ascendedMoves = new AscendedMoves(this);
        ascendedMoves.registerMoves(attacks);
        combos.add(BossCombo.of(COMBO, "ascendant_lunge", "crown_combo", "verdict").weight(8).cooldown(300).range(6, 24));
        combos.add(BossCombo.of(AscendedMoves.COMBO, "wing_gale", "crown_dive").phase(ASCENDED).weight(8).cooldown(300).range(0, 20));
```

and the method's javadoc gains: "Then his ascended form's moves (stage 5, decision G) and its combo, after the knight's."

- [ ] **Step 6: His timings**

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'` and `git diff --stat tools/art/timings`
Expected: only `first_ascendant.json`: two attacks (`"clip": null`, `"stages": [5]`) and the combo `ascended_onslaught` (`"fromStage": 5`).

- [ ] **Step 7: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_moves:|^b3a_kit:|^b3a_art:|timingsfilesarecurrent|animationsetscomplete'`
Expected: `All 34 required tests passed :)` (b3b_moves 6, b3a_kit 19, b3a_art 7, the timings and the animation set; the animation checks pass because the new attacks play no clip).

- [ ] **Step 8: Mutation checks**

1. In `galeStrike` use `host.enemiesIn(cone)` instead of `host.enemiesInColumn(cone, up)`. Run `^b3b_moves:wingGale`. Expected: FAIL (`the flier in the cone's column`). Restore.
2. In `galeStrike` push only the grounded ones: `if (host.land(...) == RealmHost.Landing.LANDED && !FinaleMotion.aloft(e)) galePush(...)`. Run `^b3b_moves:wingGale`. Expected: FAIL (`the flier pushed away in full`). Restore.
3. In `diveImpact` delete the `if (host.position().distanceTo(diveLanding) > DIVE_LAND) {...}` block. Run `^b3b_moves:aDive`. Expected: FAIL (`no landing, no hit`). Restore.
4. In `diveSpot` return `ground(t.position())` always. Run `^b3b_moves:onAThrone`. Expected: FAIL (`the circle on island 1's floor, round the island's spot`: the circle stands round the flier's column at z 10.7, which still covers the spot at 12.5, 1.8 away, but not the far side at 18.0, 7.3 away). Restore.
5. In `galeStrike` pass `true` (a hazard) to `host.land(e, galeDamage(), pattern, ...)`. Run `^b3b_moves:wingGale`. Expected: FAIL (`the gale: a blow, not a hazard`). Restore; rerun: 6 pass.

- [ ] **Step 9: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1856 required tests passed :)`.

- [ ] **Step 10: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly the files of the commit below.

- [ ] **Step 11: Encodings check** (header), with `t08`.

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3b\t08\msg.txt`:

```
B3b Task 8: the finale's table, Wing Gale, Crown Dive, their combo

AscendantDamage.FINALE: each stage-5 attack's hits, its shadowed hits
and its shadow, checked against R1 to R3 by a pure test. FinaleMoves
is a move group's base; AscendedMoves holds Wing Gale (a cone toward
his target, its column to his head, 24, a push away: full for fliers,
SafePush-shortened on the ground) and Crown Dive (his target's island,
a circle of 6 on its floor, a rise and a plunge, 30 to 6 above the
floor, the island shakes; a blocked plunge fizzles), and the combo
ascended_onslaught. No clips yet: noAnimation until the art.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant src/main/java/com/celestialascent/test/AscendantDamageTests.java src/main/java/com/celestialascent/test/AscendedMoveTests.java src/main/java/com/celestialascent/test/AscendantLookTests.java src/main/java/com/celestialascent/test/TrialTestKit.java tools/art/timings/first_ascendant.json && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t08/msg.txt`

---

### Task 9: Shadow Echo: his next three attacks leave shadows

**Spec:** §2.4 (`shadow_echo`: "for his next three attacks every attack leaves a shadow (as in phase 4)"), §3.2 (a shadow counts as part of its attack). **Decisions:** G (a self-buff; a charge counter on the finale state; `leaveShadow`'s gate "the Void phase, or stage 5 with a charge"; each stage-5 attack calls it with its own pattern; the shadow zones reach fliers by column; the shadow line's hint as in B3a; `crownDamage`'s drift noted).

This comes before the beam and the giants so that each of them is written with its shadow from the start. Shadow Echo (no damage) gives him three charges (`Finale.shadowCharges`, saved as `ShadowCharges`); each stage-5 attack but Shadow Echo and the ultimate takes one as it starts (`Finale.startRun`), and that run deals its shadowed numbers and leaves its last hit pattern as a shadow through `VoidRealm.leaveShadow`, whose gate becomes "the Void realm's phase, or a run that took a charge" (`RealmHost.shadowedRun`, the interface's one new method). A new overload reaches up a column (`up`), so a stage-5 shadow strikes fliers over its zone. He does not cast it again while a charge is left. Wing Gale's shadow is its cone up to his head; Crown Dive's its circle up to 6, at 26 (its shadowed hit).

`crownDamage` lowers his Crown Strike from the Void realm up (`>= VOID`) while the realm's shadow gate is `== VOID`; in stage 5 his base kit is never drawn, so the two cannot meet (Task 29 notes it in BALANCE).

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/realm/RealmHost.java` (LF: `shadowedRun()`)
- Modify: `src/main/java/com/celestialascent/ascendant/realm/VoidRealm.java` (LF: the gate; the column overload)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/FinaleHost.java` (LF: `leaveShadow`)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/Finale.java` (LF: the charges, the run's flag, the save)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/FinaleMoves.java` (LF: `begin`, `shadowed`)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/AscendedMoves.java` (LF: Shadow Echo; the gale's and the dive's shadows and shadowed numbers)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: `shadowedRun`, `leaveShadow`)
- Modify: `src/main/java/com/celestialascent/ascendant/AscendantDamage.java` (LF: Shadow Echo's row)
- Modify: `tools/art/timings/first_ascendant.json` (regenerated)
- Test: `src/main/java/com/celestialascent/test/ShadowEchoTests.java` (new, LF, batch `b3b_shadow`, 3 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/ShadowEchoTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.AscendedMoves;
import com.celestialascent.ascendant.realm.VoidRealm;
import com.celestialascent.boss.BossAttack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Shadow Echo (spec §2.4; decision G): his next three attacks each leave a shadow, part of the attack (R2). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ShadowEchoTests {
    static final String SHADOW = "b3b_shadow";
    static final int START = AscendantKitTests.START;

    /**
     * Shadow Echo charges three: the next gale strikes the target 24 and its shadow 24 more 40 ticks later; the next dive
     * 26 (its shadowed number) and its shadow 26; the third gale 24 + 24; the fourth gale, no charge left, 24 alone. Each
     * attack plus its shadow within R2. He casts no Shadow Echo while a charge is left.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SHADOW, timeoutTicks = 420)
    public static void shadowEchoChargesHisNextThreeAttacks(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, target);
        int echo = START, gale = echo + 34, dive = gale + 60, gale2 = dive + 80, gale3 = gale2 + 60; // each after the last ends (the dive's recovery and his drift back up)
        // A shadow strikes 40 ticks after its hit, from the server tick's end (Scheduler): the tracker sees it a tick
        // later, so each shadow is read 5 ticks after (VoidRealmTests waits as long).
        int shadow = VoidRealm.SHADOW_DELAY;
        h.runAfterDelay(echo, () -> k.forceAttack("shadow_echo", target));
        h.runAfterDelay(gale - 1, () -> {
            CoreTests.eq(h, AscendedMoves.ECHO_CHARGES, k.finale().shadowCharges(), "three charges");
            BossAttack echoAttack = k.attack("shadow_echo");
            k.setCooldown(echoAttack, 0);
            h.assertFalse(k.canStart(echoAttack, target), "no Shadow Echo while a charge is left");
            k.setCooldown(echoAttack, 100_000); // held again (AiRuleTests.idle): only what the test forces runs
        });
        h.runAfterDelay(gale, () -> k.forceAttack("wing_gale", target));
        h.runAfterDelay(gale + AscendedMoves.GALE_WINDUP + 2, () -> {
            CoreTests.eq(h, 2, k.finale().shadowCharges(), "the gale took one as it started");
            AscendantKitTests.near(h, AscendantDamage.GALE, dealt[0], "the gale");
        });
        h.runAfterDelay(gale + AscendedMoves.GALE_WINDUP + shadow + 5, () -> AscendantKitTests.near(h, 2 * AscendantDamage.GALE, dealt[0], "and its shadow"));
        // Each forced move after the first holds his own picks again first (AiRuleTests.idle): a forced move's cooldown
        // starts at its end (the gale's 100 would run out at gale + 137, before gale2), and his own gale would take a charge.
        h.runAfterDelay(dive, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("crown_dive", target);
        });
        h.runAfterDelay(dive + AscendedMoves.DIVE_WINDUP + shadow + 5, () -> {
            float sum = 2 * AscendantDamage.GALE + 2 * AscendantDamage.DIVE_SHADOWED;
            AscendantKitTests.near(h, sum, dealt[0], "the dive's shadowed 26 and its shadow 26");
            h.assertTrue(2 * AscendantDamage.DIVE_SHADOWED <= 2.5f * AscendantDamage.TYPICAL, "the dive and its shadow within R2");
        });
        h.runAfterDelay(gale2, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("wing_gale", target);
        });
        h.runAfterDelay(gale2 + AscendedMoves.GALE_WINDUP + shadow + 5, () -> {
            CoreTests.eq(h, 0, k.finale().shadowCharges(), "the three charges spent");
            AscendantKitTests.near(h, 4 * AscendantDamage.GALE + 2 * AscendantDamage.DIVE_SHADOWED, dealt[0], "the third attack's shadow too");
        });
        h.runAfterDelay(gale3, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("wing_gale", target);
        });
        h.runAfterDelay(gale3 + AscendedMoves.GALE_WINDUP + shadow + 5, () -> {
            AscendantKitTests.near(h, 5 * AscendantDamage.GALE + 2 * AscendantDamage.DIVE_SHADOWED, dealt[0], "the fourth: no shadow");
            h.succeed();
        });
    }

    /** A shadowed dive's shadow strikes a flier 5 above its circle (by its column), as the dive did. */
    @GameTest(template = CoreTests.FLOOR, batch = SHADOW, timeoutTicks = 250)
    public static void aShadowReachesAFlierByItsColumn(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(9.5, 7, 13.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        h.runAfterDelay(START, () -> k.forceAttack("shadow_echo", target));
        h.runAfterDelay(START + 34, () -> k.forceAttack("crown_dive", target));
        h.runAfterDelay(START + 34 + AscendedMoves.DIVE_WINDUP + VoidRealm.SHADOW_DELAY + 5, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.DIVE_SHADOWED, onFlier[0], "the flier: the dive and its shadow");
            h.succeed();
        });
    }

    /** His charges are saved (ShadowCharges) and come back with a load. */
    @GameTest(template = CoreTests.FLOOR, batch = SHADOW, timeoutTicks = 150)
    public static void theChargesAreSaved(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        h.runAfterDelay(START, () -> k.forceAttack("shadow_echo", target));
        h.runAfterDelay(START + 34, () -> {
            CompoundTag tag = k.saveWithoutId(new CompoundTag());
            CoreTests.eq(h, AscendedMoves.ECHO_CHARGES, tag.getInt("ShadowCharges"), "saved");
            FirstAscendant back = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
            TrialTestKit.afterTest(h, back::discard);
            back.load(tag);
            CoreTests.eq(h, AscendedMoves.ECHO_CHARGES, back.finale().shadowCharges(), "loaded back");
            h.succeed();
        });
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_shadow:'`
Expected: compile errors: `shadowCharges`, `ECHO_CHARGES` and the attack `shadow_echo` do not exist.

- [ ] **Step 2: The gate and the column**

1. `src/main/java/com/celestialascent/ascendant/realm/RealmHost.java`, at the end of the realm machinery's group (after `hintFirstShadow()`):

```java

    /**
     * Whether the running attack took a Shadow Echo charge as it started (his ascended form): its hit patterns then leave
     * shadows as the Void realm's do ({@link VoidRealm#leaveShadow}). False in every realm.
     */
    boolean shadowedRun();
```

2. `src/main/java/com/celestialascent/ascendant/realm/VoidRealm.java`:
   - In `leaveShadow(Telegraph zone, float damage, boolean hazard)` replace the body by `leaveShadow(zone, damage, hazard, 0);`, and above it add the overload:

```java
    /**
     * {@link #leaveShadow(Telegraph, float, boolean)}, its strike reaching {@code up} blocks over the zone
     * ({@link RealmHost#enemiesInColumn}: fliers over a stage-5 pattern); {@code up} 0 is the zone's own reach. In the Void
     * realm's phase, or in a run of his ascended form that took a Shadow Echo charge ({@link RealmHost#shadowedRun}).
     */
    public void leaveShadow(Telegraph zone, float damage, boolean hazard, double up) {
        if (!inOwnPhase() && !host.shadowedRun()) return;
        host.hintFirstShadow();
        host.addRealmZone(host.arenaZone(zone, SHADOW_COLOUR, SHADOW_DELAY));
        int epoch = host.realmEpoch();
        host.laterUnlessDead(SHADOW_DELAY, () -> {
            if (epoch != host.realmEpoch()) return;
            Set<UUID> pattern = new HashSet<>();
            for (LivingEntity e : up > 0 ? host.enemiesInColumn(zone, up) : host.enemiesIn(zone)) host.hit(e, damage, pattern, hazard);
            host.particles(ParticleTypes.SQUID_INK, zone.origin().add(0, 0.6, 0), 20, 1.0);
        });
    }
```

   - The javadoc of the three-argument `leaveShadow` keeps its text and adds: "Its gate and its strike: {@link #leaveShadow(Telegraph, float, boolean, double)} with the zone's own reach."
   - `inOwnPhase()`'s javadoc gains: "In his ascended form a run with a Shadow Echo charge leaves shadows too ({@link #leaveShadow}); the rift's holes stay this phase's alone."

- [ ] **Step 3: The charges in `Finale` and `FinaleMoves`**

1. `Finale.java`: after `private boolean breakSeen, breakDone;` add:

```java
    /** Shadow Echo's charges left (saved: {@code ShadowCharges}): each of his next stage-5 attacks takes one as it starts. */
    private int shadowCharges;
    /** Whether the running attack took a charge (not saved: an attack in flight ends at a reload). */
    private boolean shadowedRun;
```

and the methods:

```java
    public int shadowCharges() {
        return shadowCharges;
    }

    /** Shadow Echo: {@code n} charges (spec §2.4: his next three attacks each leave a shadow). */
    public void chargeShadows(int n) {
        shadowCharges = n;
    }

    /**
     * A stage-5 attack starts (every one but Shadow Echo and the ultimate): it takes a charge when one is left, and then
     * deals its shadowed numbers and leaves its shadow ({@link #shadowedRun}).
     */
    public void startRun(boolean takesCharge) {
        shadowedRun = takesCharge && shadowCharges > 0;
        if (shadowedRun) shadowCharges--;
    }

    public boolean shadowedRun() {
        return shadowedRun;
    }
```

In `save` add `tag.putInt("ShadowCharges", shadowCharges);`; in `load` add `shadowCharges = tag.getInt("ShadowCharges"); shadowedRun = false;`.

2. `FinaleMoves.java`, add:

```java
    /** A move of the group starts: its strikes' record afresh, and a Shadow Echo charge taken if one is left. */
    protected void begin() {
        host.freshStrikes();
        host.finale().startRun(true);
    }

    /** Whether the running move leaves a shadow: it took a charge as it started ({@link Finale#startRun}). */
    protected boolean shadowed() {
        return host.finale().shadowedRun();
    }
```

3. `FinaleHost.java`, add:

```java
    /**
     * His shadow (the Void realm's Shadow Trail, VoidRealm.leaveShadow): {@code zone} strikes again 40 ticks later with that
     * hit's damage and class, reaching {@code up} over it; in stage 5 only for a run that took a Shadow Echo charge.
     */
    void leaveShadow(Telegraph zone, float damage, boolean hazard, double up);
```

with the import `com.celestialascent.boss.Telegraph`.

- [ ] **Step 4: `FirstAscendant` answers**

In `FirstAscendant.java`, after `hintFirstShadow()` add:

```java
    /** A run of his ascended form that took a Shadow Echo charge ({@link Finale#startRun}); never in a realm. */
    @Override
    public boolean shadowedRun() {
        return phase() >= ASCENDED && finale.shadowedRun();
    }

    @Override
    public void leaveShadow(Telegraph zone, float damage, boolean hazard, double up) {
        voids.leaveShadow(zone, damage, hazard, up);
    }
```

- [ ] **Step 5: Shadow Echo, and the gale's and the dive's shadows**

In `AscendedMoves.java`:

1. After the dive's constants add:

```java
    /** Shadow Echo: three charges, not cast while one is left. */
    public static final int ECHO_WINDUP = 16, ECHO_ACTIVE = 4, ECHO_RECOVERY = 12, ECHO_CHARGES = 3;
```

2. In `registerMoves`, the gale's and the dive's `onStart` begin with `begin();` instead of `host.freshStrikes();`.
3. After the dive's registration add:

```java
        // A self-buff: his next three attacks each leave a shadow that strikes again 40 ticks later (the Void realm's trail).
        attacks.add(BossAttack.of("shadow_echo").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, 48).cooldown(500).weight(6).noAnimation()
                .windup(ECHO_WINDUP).active(ECHO_ACTIVE).recovery(ECHO_RECOVERY)
                .when((b, t) -> host.finale().shadowCharges() == 0)
                .onStart((b, t, i) -> {
                    host.freshStrikes();
                    host.finale().startRun(false);
                    host.playSound(SoundEvents.WARDEN_SONIC_CHARGE, 2f, 0.7f);
                })
                .onImpact((b, t, i) -> {
                    host.finale().chargeShadows(ECHO_CHARGES);
                    double r = host.boss().getBbWidth() / 2 + 0.8;
                    for (int a = 0; a < 360; a += 30) {
                        Vec3 at = host.position().add(new Vec3(0, 0, r).yRot((float) Math.toRadians(a))).add(0, host.boss().getBbHeight() * 0.3, 0);
                        host.particles(ParticleTypes.SQUID_INK, at, 3, 0.2);
                    }
                    host.playSound(SoundEvents.WARDEN_SONIC_BOOM, 1.5f, 0.6f);
                }));
```

4. In `galeStrike()`, after the loop over the enemies add:

```java
        host.leaveShadow(cone, galeDamage(), false, up); // a shadowed run's: its cone again, to his head as it was
```

5. In `diveImpact()`, after `for (LivingEntity e : host.enemiesInColumn(circle, DIVE_UP)) host.hit(e, diveDamage(), pattern, false);` add:

```java
        host.leaveShadow(circle, diveDamage(), false, DIVE_UP);
```

6. `diveDamage()` becomes `return shadowed() ? AscendantDamage.DIVE_SHADOWED : AscendantDamage.DIVE;` with the javadoc `/** The dive's hit on one player: 30, or 26 in a run that leaves a shadow (its shadow 26 more: 52, within R2). */`; `galeDamage()`'s javadoc becomes `/** The gale's hit on one player: 24, shadowed or not (its shadow 24 more: 48). */`.

`host.leaveShadow` returns at once for a run with no charge: no `if` is needed at the call.

- [ ] **Step 6: Its row**

In `AscendantDamage.FINALE` add after the dive's row:

```java
            // no damage: his next three attacks leave shadows
            new FinaleAttack("shadow_echo", NONE, NONE, 0f, false));
```

(the dive's row ends with `,` now). `NONE` is the table's empty array.

- [ ] **Step 7: Timings and the tests**

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`, then `./gradlew runGameTestServer -PtestOnly='^b3b_(shadow|moves):|^b3a_(void|kit):|timingsfilesarecurrent'`
Expected: `All 40 required tests passed :)` (b3b_shadow 3, b3b_moves 6, b3a_void 11, b3a_kit 19, timings 1). The Void realm's shadows (b3a_void) behave as before.

- [ ] **Step 8: Mutation checks**

1. In `VoidRealm.leaveShadow(..., double up)` make the gate `if (!inOwnPhase()) return;`. Run `^b3b_shadow:`. Expected: FAIL (`and its shadow`). Restore.
2. In `Finale.startRun` drop `shadowCharges--`. Run `^b3b_shadow:`. Expected: FAIL (`the gale took one as it started`). Restore.
3. In the four-argument `leaveShadow` use `host.enemiesIn(zone)` always. Run `^b3b_shadow:aShadow`. Expected: FAIL (`the flier: the dive and its shadow`). Restore.
4. Drop Shadow Echo's `.when((b, t) -> host.finale().shadowCharges() == 0)`. Run `^b3b_shadow:shadowEcho`. Expected: FAIL (`no Shadow Echo while a charge is left`). Restore; rerun: 3 pass.

- [ ] **Step 9: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1859 required tests passed :)`.

- [ ] **Step 10: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly the files of the commit below.

- [ ] **Step 11: Encodings check** (header), with `t09`.

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3b\t09\msg.txt`:

```
B3b Task 9: Shadow Echo: his next three attacks leave shadows

Shadow Echo gives his ascended form three charges (saved); each
stage-5 attack but the echo and the ultimate takes one as it starts,
deals its shadowed numbers and leaves its last pattern as a shadow.
VoidRealm.leaveShadow's gate becomes "the Void realm's phase, or a
run with a charge" (RealmHost.shadowedRun), and an overload strikes
up a column, so a stage-5 shadow reaches fliers. The gale's and the
dive's shadows: 24 + 24, 26 + 26.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant src/main/java/com/celestialascent/test/ShadowEchoTests.java tools/art/timings/first_ascendant.json && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t09/msg.txt`

---

### Task 10: Four Realm Beam: a sweep across the islands, its warning running ahead

**Spec:** §2.4 (`four_realm_beam`: "a beam in four colours sweeps across the islands, with a warning line ahead of it"; "the beam ... reach[es] the air"). **Decisions:** G (a 3D beam from him in the realms' four colours, sweeping across the islands over about 40 ticks; a moving warning line ahead of it, each segment standing on its hit tick; hits through the air; not a copy of the pylon beam, the final review's M4), N (the warning is the contract).

The beam's foot runs along a straight path 32 blocks long through his target's spot (on its floor, `finaleGround`), across his aim, over 40 ticks; the beam itself runs from his chest (at 0.7 of his height) to that foot, so it slants down through the air above the line from the ground under him to the foot. Its warning: for each tick k of the sweep, the ground line from under him to the foot's spot at k (1.5 to each side), drawn 8 ticks ahead as a moving zone that stands until the tick after its own, whose hit reads its line too (`FinaleMoves.untilHitAt`, keyed to the attack's game time, right from any callback). A creature takes 22 once (a hazard: a sweep aimed at no player) when the beam's segment between the foot's last spot and this one comes within 1 block of its body, and only while it stands in the column of a warning line of that tick or the one before: what is shown is what hits. Its colour is a realm's, a quarter of the sweep each (Elements, Ender, Stars, Void); the drawn beam (Fx2) is re-aimed each tick. A shadowed run leaves its last line as a shadow up its column. It is a channelled area move, so it persists when its target is lost (LANE-GUIDE rule 20).

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/finale/FinaleMoves.java` (LF: `runStart`, `untilHitAt`)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/AscendedMoves.java` (LF: the beam)
- Modify: `src/main/java/com/celestialascent/ascendant/AscendantDamage.java` (LF: `REALM_BEAM`, its row)
- Modify: `tools/art/timings/first_ascendant.json` (regenerated)
- Test: `src/main/java/com/celestialascent/test/RealmBeamTests.java` (new, LF, batch `b3b_beam`, 2 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/RealmBeamTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.AscendedMoves;
import com.celestialascent.ascendant.realm.VoidRealm;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.zenith.Realm;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Four Realm Beam (spec §2.4; decision G): a sweep across the floor and the air, its warning running ahead. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RealmBeamTests {
    static final String BEAM = "b3b_beam";
    static final int START = AscendantKitTests.START;

    /**
     * As AscendantKitTests.standsOnTheHit, for a sweep's warning, which is a moving zone (steady by nature: no fill; the
     * client draws a band of its newest steps, a newer step taking over from an older one only in that one's last tick,
     * WarningZone.takesOverFrom): one of {@code colour} over {@code at}, with a tick of its life to go.
     */
    static void movingStandsOnTheHit(GameTestHelper h, Vec3 at, int colour, String what) {
        List<WarningZone> over = h.getLevel().getEntitiesOfClass(WarningZone.class, new AABB(at, at).inflate(24),
                z -> !z.isRemoved() && z.telegraph().contains(at));
        for (WarningZone z : over) if (z.isMoving() && z.color() == (colour & 0xFFFFFF) && z.life() - z.age() >= 1) return;
        h.fail(what + ": no moving #" + Integer.toHexString(colour & 0xFFFFFF) + " warning over " + h.relativeVec(at) + " (" + over.size() + " zones there)");
    }

    /**
     * Hovering at (8.5, 7, 4.5), aimed at the target at (8.5, 2, 12.5): the beam's foot runs from (24.5, 12.5) to
     * (-7.5, 12.5). It strikes the target and a player on its path (22 each, once), and a flier the slanting beam passes
     * through 3.6 above the floor; a player behind him never. The path's player stands under a standing warning line
     * before the beam reaches it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BEAM, timeoutTicks = 250)
    public static void theBeamSweepsTheFloorAndTheAir(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer onPath = AscendantKitTests.victim(h, new Vec3(4.5, 2, 12.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(13.3, 5.6, 9.3));
        ServerPlayer behind = AscendantKitTests.victim(h, new Vec3(8.5, 2, 1.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] onPath2 = TrialArenaMechanicsTests.tracker(h, k, onPath);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        float[] onBehind = TrialArenaMechanicsTests.tracker(h, k, behind);
        h.runAfterDelay(START, () -> k.forceAttack("four_realm_beam", target));
        // Sweep tick 21 has run (his attack's tick 0 came on START + 1): the foot at x 7.7, not yet at the path's player
        // (x 4.5, its box from 4.2); a line drawn ahead covers it.
        h.runAfterDelay(START + AscendedMoves.BEAM_WINDUP + 22, () -> {
            AscendantKitTests.near(h, 0, onPath2[0], "not reached yet");
            movingStandsOnTheHit(h, onPath.position(), Realm.STARS.colour(), "a warning line over the path's player, ahead of the beam");
        });
        h.runAfterDelay(START + AscendedMoves.BEAM_WINDUP + AscendedMoves.BEAM_SWEEP + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.REALM_BEAM, onTarget[0], "the target, once");
            AscendantKitTests.near(h, AscendantDamage.REALM_BEAM, onPath2[0], "the path's player, once");
            AscendantKitTests.near(h, AscendantDamage.REALM_BEAM, onFlier[0], "the flier the beam passed through");
            AscendantKitTests.near(h, 0, onBehind[0], "nobody behind him");
            AscendedMoveTests.struckBy(h, onPath, true, "the beam");
            h.succeed();
        });
    }

    /**
     * After Shadow Echo the beam leaves its last line: a flier over the line's middle, (0.5, 6.5, 8.5), takes the sweep's
     * 22 (the slanting beam passes through it as the foot nears the path's end) and the shadow's 22 up the line's column
     * (44, R2). A player standing there would take neither: the beam crosses that column nearly 4 above its head.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BEAM, timeoutTicks = 300)
    public static void aShadowedBeamStrikesItsLastLineAgain(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer onLast = AscendantKitTests.victim(h, new Vec3(0.5, 6.5, 8.5)); // over the middle of the line to the foot's end, (-7.5, 12.5)
        onLast.getAbilities().mayfly = true;
        onLast.getAbilities().flying = true;
        onLast.onUpdateAbilities();
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, onLast);
        int beam = START + 34;
        h.runAfterDelay(START, () -> k.forceAttack("shadow_echo", target));
        h.runAfterDelay(beam, () -> k.forceAttack("four_realm_beam", target));
        h.runAfterDelay(beam + AscendedMoves.BEAM_WINDUP + AscendedMoves.BEAM_SWEEP + 3, () -> AscendantKitTests.near(h, AscendantDamage.REALM_BEAM, dealt[0], "the sweep, through the air"));
        h.runAfterDelay(beam + AscendedMoves.BEAM_WINDUP + AscendedMoves.BEAM_SWEEP + VoidRealm.SHADOW_DELAY + 3, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.REALM_BEAM, dealt[0], "and its shadow up the last line's column");
            h.succeed();
        });
    }
}
```

The warning check after sweep tick 21 expects Stars' colour: ticks 20 to 29 are the third quarter (`beamColour(k)`: Elements 0 to 9, Ender 10 to 19, Stars 20 to 29, Void 30 to 40), and the lines over the path's player belong to ticks 25 to 29 (drawn by then: up to tick 29). A sweep's warnings are moving zones: each step stands on the server until the tick after its own (the next tick's hit reads its line too), and the client draws a band of the newest steps, about eight lines running ahead of the beam (`WarningZone.takesOverFrom`: a newer step takes over from an older one only in that one's last tick), so the check accepts a moving zone (`AscendantKitTests.standsOnTheHit` takes filling ones only). The shadowed test's player flies over the last line's middle: the beam runs from his chest (y 13.3, hovering at 7, 9 tall) to the foot on z 12.5, so every segment crosses z 8.5 at about y 7.65, through a flier there and nearly 4 above the head of a player standing on the floor.

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_beam:'`
Expected: compile errors: `four_realm_beam` is no attack (`forceAttack` throws), `BEAM_WINDUP`, `BEAM_SWEEP`, `REALM_BEAM` do not exist.

- [ ] **Step 2: A warning's life from any callback**

In `FinaleMoves.java`:

1. Add the field and change `begin()`:

```java
    /** The game time the running move of this group started (its onStart): its attack tick j runs on runStart + 1 + j. */
    protected long runStart;

    /** A move of the group starts: its strikes' record afresh, a Shadow Echo charge taken if one is left, its start time. */
    protected void begin() {
        host.freshStrikes();
        host.finale().startRun(true);
        runStart = host.level().getGameTime();
    }
```

2. Add:

```java
    /**
     * The life of a warning drawn now for a hit on attack tick {@code hit} of the running move: the ticks until that tick,
     * keyed to the move's own start ({@link #runStart}), so it stands, filled, on its hit's tick from any callback, as a
     * windup's warning does on its impact. From onStart it is FirstAscendant.untilHit(0, hit); from a later tick of the
     * move, that one counted from it. At least 1.
     */
    protected int untilHitAt(int hit) {
        return (int) Math.max(1, runStart + 1 + hit - host.level().getGameTime());
    }
```

- [ ] **Step 3: The beam**

In `AscendedMoves.java`:

1. Imports: `com.celestialascent.core.Fx2`, `com.celestialascent.core.Fx2Hits`, `com.celestialascent.zenith.Realm`.
2. Constants, after `ECHO_*`:

```java
    /**
     * Four Realm Beam: its foot runs BEAM_SWEEP ticks along a path 2 x BEAM_HALF_PATH long through his target's spot,
     * across his aim; each tick's warning line (BEAM_WARN_HALF to each side) is drawn BEAM_LEAD ticks ahead; a body within
     * BEAM_RADIUS of the beam is struck; the beam leaves his chest at BEAM_CHEST of his height; a quarter of the sweep in
     * each realm's colour.
     */
    public static final int BEAM_WINDUP = 20, BEAM_SWEEP = 40, BEAM_RECOVERY = 20, BEAM_LEAD = 8, BEAM_QUARTER = 10;
    public static final double BEAM_HALF_PATH = 16, BEAM_RADIUS = 1.0, BEAM_WARN_HALF = 1.5, BEAM_CHEST = 0.7;
```

3. Fields, after the dive's:

```java
    /** The running beam: the ground under him, its path's ends, his chest, each sweep tick's warning line, whom it struck. */
    private Vec3 beamApex = Vec3.ZERO, beamFrom = Vec3.ZERO, beamTo = Vec3.ZERO, beamChest = Vec3.ZERO;
    private final Telegraph[] beamLines = new Telegraph[BEAM_SWEEP + 1];
    private Set<UUID> beamHits = new HashSet<>();
    private Fx2.Handle beamFx = Fx2.Handle.NONE;
```

4. In `registerMoves`, after Shadow Echo:

```java
        // A beam in the four realms' colours sweeps across the islands, a warning line running ahead of it: a hazard (it
        // sweeps a path, aimed at no player), through the air as on the floor.
        attacks.add(BossAttack.of("four_realm_beam").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, 48).cooldown(200).weight(9).persists().noAnimation()
                .windup(BEAM_WINDUP).active(BEAM_SWEEP + 1).recovery(BEAM_RECOVERY)
                .onStart((b, t, i) -> {
                    begin();
                    aim = flat(host.position(), t.position());
                    beamApex = ground(host.position());
                    Vec3 spot = ground(t.position()), across = new Vec3(-aim.z, 0, aim.x);
                    beamFrom = ground(spot.subtract(across.scale(BEAM_HALF_PATH)));
                    beamTo = ground(spot.add(across.scale(BEAM_HALF_PATH)));
                    java.util.Arrays.fill(beamLines, null);
                    beamHits = new HashSet<>();
                    host.playSound(SoundEvents.BEACON_ACTIVATE, 3f, 0.6f);
                })
                .onTick((b, t, i) -> {
                    int ahead = i - (BEAM_WINDUP - BEAM_LEAD); // the sweep tick whose line is drawn now, BEAM_LEAD ahead
                    if (ahead >= 0 && ahead <= BEAM_SWEEP) warnBeam(ahead);
                    int k = i - BEAM_WINDUP;
                    if (k >= 0 && k <= BEAM_SWEEP) sweep(k);
                    if (i < BEAM_WINDUP) host.holdFacing(host.position().add(aim));
                })
                .onEnd((b, t, i) -> {
                    beamFx.stop();
                    beamFx = Fx2.Handle.NONE;
                }));
```

5. Methods:

```java
    /** Where the beam's foot is at sweep tick k: along its path from one end to the other. */
    private Vec3 beamAt(int k) {
        return beamFrom.lerp(beamTo, Math.max(0, Math.min(BEAM_SWEEP, k)) / (double) BEAM_SWEEP);
    }

    /** Sweep tick k's realm: a quarter of the sweep each, Elements, Ender, Stars, then Void. */
    static int beamColour(int k) {
        return Realm.values()[Math.min(3, k / BEAM_QUARTER)].colour();
    }

    /**
     * Sweep tick k's warning: the ground line from under him to the foot's spot at k, standing until the tick after its
     * own (the last line until its own), since the next tick's hit reads this line's column too ({@link #sweep}).
     */
    private void warnBeam(int k) {
        Telegraph line = Telegraph.line(beamApex, beamAt(k), BEAM_WARN_HALF);
        beamLines[k] = line;
        host.telegraph(line.moving(), beamColour(k), untilHitAt(BEAM_WINDUP + Math.min(BEAM_SWEEP, k + 1)));
    }

    /**
     * Sweep tick k: the drawn beam re-aimed (a new one, in its realm's colour, at each quarter), then each creature in the
     * column of this tick's warning line or the last one's whom the beam's segment touched on its way from the foot's last
     * spot to this one (Fx2Hits.segmentBoxDistanceSq, in steps of a quarter block) takes the beam once, a hazard; at its
     * last tick a shadowed run leaves that line as a shadow, up to his chest.
     */
    private void sweep(int k) {
        if (k == 0) beamChest = host.position().add(0, host.boss().getBbHeight() * BEAM_CHEST, 0);
        Vec3 now = beamAt(k), before = beamAt(k - 1);
        if (k % BEAM_QUARTER == 0) {
            beamFx.stop();
            beamFx = host.fx(Fx2.beam(beamChest, now, BEAM_RADIUS, BEAM_QUARTER + 2).color(beamColour(k)));
        } else {
            beamFx.aim(beamChest, now);
        }
        double up = beamChest.y - beamApex.y + 1;
        Set<LivingEntity> near = new java.util.LinkedHashSet<>();
        for (int j = Math.max(0, k - 1); j <= k; j++) if (beamLines[j] != null) near.addAll(host.enemiesInColumn(beamLines[j], up));
        int steps = Math.max(1, (int) Math.ceil(before.distanceTo(now) / Fx2Hits.BEAM_SWEEP_STEP));
        for (LivingEntity e : near) {
            if (beamHits.contains(e.getUUID())) continue;
            for (int s = 0; s <= steps; s++) {
                Vec3 foot = before.lerp(now, s / (double) steps);
                if (Fx2Hits.segmentBoxDistanceSq(beamChest, foot, e.getBoundingBox()) <= BEAM_RADIUS * BEAM_RADIUS) {
                    host.hit(e, AscendantDamage.REALM_BEAM, beamHits, true);
                    break;
                }
            }
        }
        if (k % 4 == 0) host.particles(ParticleTypes.END_ROD, now.add(0, 0.3, 0), 4, 0.3);
        if (k == BEAM_SWEEP && beamLines[k] != null) host.leaveShadow(beamLines[k], AscendantDamage.REALM_BEAM, true, up);
    }
```

`Telegraph.moving()` returns the moving variant (LANE-GUIDE §3.2); `host.fx(Fx2.Spec)` is on `RealmHost`; `Fx2Hits.BEAM_SWEEP_STEP` (0.25) and `segmentBoxDistanceSq` are public. `host.hit` marks a player only when the strike lands, so one whose immunity swallowed it is tried again on the next tick while the beam still touches it.

- [ ] **Step 4: Its row**

In `AscendantDamage.java`: after `public static final float DIVE = 30f, DIVE_SHADOWED = 26f;` add `public static final float REALM_BEAM = 22f;`, and in `FINALE` after Shadow Echo's row:

```java
            new FinaleAttack("four_realm_beam", new float[]{REALM_BEAM}, new float[]{REALM_BEAM}, REALM_BEAM, false));
```

- [ ] **Step 5: Timings and the tests**

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`, then `./gradlew runGameTestServer -PtestOnly='^b3b_(beam|shadow|moves):|timingsfilesarecurrent|animationsetscomplete'`
Expected: `All 13 required tests passed :)` (b3b_beam 2, b3b_shadow 3, b3b_moves 6, and the two checks).

- [ ] **Step 6: Mutation checks**

1. Make the warning lead 2 instead of 8 (`BEAM_LEAD = 2`). Run `^b3b_beam:theBeam`. Expected: FAIL (`a warning line over the path's player, ahead of the beam`: after sweep tick 21 the lines are drawn only to tick 23, whose line ends short of the player). Restore.
2. In `sweep` test the segment from `beamApex` (the ground under him) instead of `beamChest`. Run `^b3b_beam:theBeam`. Expected: FAIL (`the flier the beam passed through`). Restore.
3. In `sweep` remove `if (k == BEAM_SWEEP ...) host.leaveShadow(...)`. Run `^b3b_beam:aShadowed`. Expected: FAIL (`and its shadow up the last line's column`). Restore.
4. In `sweep` pass `false` (a blow) to `host.hit(e, AscendantDamage.REALM_BEAM, beamHits, ...)`. Run `^b3b_beam:theBeam`. Expected: FAIL (`the beam: a hazard, not a blow`). Restore; rerun: 2 pass.

- [ ] **Step 7: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1861 required tests passed :)`.

- [ ] **Step 8: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly the files of the commit below.

- [ ] **Step 9: Encodings check** (header), with `t10`.

- [ ] **Step 10: Commit**

Message file `...\scratchpad\b3b\t10\msg.txt`:

```
B3b Task 10: Four Realm Beam sweeps the islands and the air

His beam runs from his chest to a foot sweeping 32 blocks across his
aim through his target's spot over 40 ticks, a quarter in each realm's
colour. Each tick's ground line is warned 8 ticks ahead (a moving
zone that stands to the tick after its own, FinaleMoves.untilHitAt),
and a creature in the column of a standing line whom the slanting beam
touches takes 22 once, a hazard. A shadowed run leaves its last line
as a shadow, which strikes a flier over it too.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant src/main/java/com/celestialascent/test/RealmBeamTests.java tools/art/timings/first_ascendant.json && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t10/msg.txt`

---

### Task 11: The giant variants (1): the island-sized Fourfold Cascade and the giant Starfall

**Spec:** §2.4 (giant variants, each its own attack: `elemental_cascade_giant`: island-sized circles; `starfall_giant`). **Decisions:** G (four circles of each island's radius on the target's island and the three islands nearest it, each in its element, staggered; star circles of radius about 3 over the target's island and its neighbours, three waves; both hazards: ground-only area damage and what falls from the sky), D (off a throne: by position).

`ascendant/finale/GiantMoves` holds the four giant variants (Task 12 adds the other two).

- **`elemental_cascade_giant`** (a hazard): the target's island (`islandOf`) and the three nearest it by their centres (ties to the lower index: an outer island's neighbours are the central one and its two outer ones, all 19 away), a circle of each island's radius on its floor, frost, tide, storm and magma in that order, warned from its start, one every 10 ticks from the impact (24). A player on the floor of a circle (its reach: 2.5 above) takes 24 once over all four, and the circle's element rides on it as the knight's cascade's does (`ElementsRealm.elementOn`, now public: frost slows, the tide throws out of the circle, the storm jumps to the nearest other player within 6 at half, never under 11, magma leaves its burning patch). A flier above an island is not struck: the answer is to leave the island's floor. Off a throne: a circle of 8 at the target and three 19 away round it.
- **`starfall_giant`** (a hazard): three waves 14 ticks apart from the impact (18); each a circle of 3 under every enemy player over the target's island or the two islands nearest it (off a throne: every enemy player near him), and two more at random on each of those islands; each wave's warning drawn after the wave before, standing to its fall; the stars fall through 24 blocks of air (`enemiesInColumn`), 17 a wave, each player once a wave.

A shadowed run deals 20 (the cascade) and 13 a wave (the starfall) and leaves the last circle (the cascade's magma) and the last wave's circles as one pattern (the shadow strikes a player once however many of its circles cover them: `VoidRealm.leaveShadow` gets a list form). With the storm's jump, a player can take 11 or 12 from it, then a later circle and its shadow: 12 + 24, or 11 + 20 + 20 = 51, within R2 (the pure test checks it).

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/realm/ElementsRealm.java` (LF: `elementOn` public)
- Modify: `src/main/java/com/celestialascent/ascendant/realm/VoidRealm.java` (LF: `leaveShadow` over a list of zones)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/FinaleHost.java` (LF: `elementOn`, the list `leaveShadow`)
- Create: `src/main/java/com/celestialascent/ascendant/finale/GiantMoves.java` (LF)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: the delegates; the giants registered)
- Modify: `src/main/java/com/celestialascent/ascendant/AscendantDamage.java` (LF: their constants and rows)
- Modify: `src/main/java/com/celestialascent/test/AscendantDamageTests.java` (LF: the cascade's storm jump in R2)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (LF: `K_CASCADE_GIANT` 145)
- Modify: `tools/art/timings/first_ascendant.json` (regenerated)
- Test: `src/main/java/com/celestialascent/test/GiantMoveTests.java` (new, LF, batch `b3b_giants`, 2 tests)

- [ ] **Step 1: The failing tests**

`TrialTestKit.java`, after `K_DIVE_ISLAND = 144;` add:

```java
    /** The giants on a throne: the island-sized cascade. */
    static final int K_CASCADE_GIANT = 145;
```

In `AscendantDamageTests.theFinaleKeepsR1R2R3`, before `List<String> stage5 = new ArrayList<>();` add:

```java
        // The giant cascade's circles carry their element: the storm's jump (half the hit, never under 11) to a player its
        // circle missed, then a later circle and its shadow on that player, all within R2.
        AscendantDamage.FinaleAttack cascade = AscendantDamage.finale("elemental_cascade_giant");
        if (cascade != null) {
            float jump = AscendantDamage.stormJump(cascade.hits()[0]), jumpShadowed = AscendantDamage.stormJump(cascade.shadowed()[0]);
            h.assertTrue(jump >= low && jump + cascade.hits()[0] <= r2, "the cascade's jump and a later circle: " + (jump + cascade.hits()[0]));
            float worst = jumpShadowed + cascade.shadowed()[0] + cascade.shadow();
            h.assertTrue(jumpShadowed >= low && worst <= r2, "the shadowed cascade's jump, a later circle and its shadow: " + worst);
        }
```

Create `src/main/java/com/celestialascent/test/GiantMoveTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.GiantMoves;
import com.celestialascent.ascendant.realm.ElementsRealm.Element;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The giant variants (spec §2.4; decision G). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GiantMoveTests {
    static final String GIANTS = "b3b_giants";
    static final int START = AscendantKitTests.START;

    /**
     * On a throne, the target on island 1: the four circles cover island 1 (frost, at the impact), then the central island,
     * island 2 and island 6 (each 19 from island 1's centre, ties to the lower index), each its island's radius. The target
     * takes 24 and frost's slowness, a player on island 2 24 at the third circle (storm) under its standing warning; a
     * player on island 4, beyond the four, nothing; a flier 4 over island 1, above the circle's reach, nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS, timeoutTicks = 250)
    public static void theCascadeCoversFourIslands(GameTestHelper h) {
        CoreTests.eq(h, List.of(0, 2, 6), GiantMoves.nearestIslands(1, 3), "island 1's three nearest: all 19 away");
        CoreTests.eq(h, List.of(1, 2, 3), GiantMoves.nearestIslands(0, 3), "the central island's: six at 19, the lowest three");
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_CASCADE_GIANT);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer onTwo = AscendantKitTests.victim(h, new Vec3(9.5, 2, 8.5));
        ServerPlayer onFour = AscendantKitTests.victim(h, new Vec3(10.5, 2, 8.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(11.5, 2, 8.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        AscendantKitTests.target(h, k, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] onIslandTwo = TrialArenaMechanicsTests.tracker(h, k, onTwo);
        float[] onIslandFour = TrialArenaMechanicsTests.tracker(h, k, onFour);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        Vec3 two = new Vec3(c.getX() + 0.5 + 16.45, c.getY(), c.getZ() + 0.5 + 9.5);
        h.runAfterDelay(3, () -> {
            target.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 19.5, 0, 0);
            onTwo.teleportTo(level, two.x, two.y, two.z, 0, 0);
            onFour.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() - 17.5, 0, 0);
            flier.teleportTo(level, c.getX() + 3.5, c.getY() + 4, c.getZ() + 19.5, 0, 0);
        });
        h.runAfterDelay(START, () -> k.forceAttack("elemental_cascade_giant", target));
        h.runAfterDelay(START + GiantMoves.CASCADE_WINDUP + 2 * GiantMoves.CASCADE_EVERY - 1,
                () -> AscendantKitTests.standsOnTheHit(h, onTwo.position(), Element.STORM.colour, "island 2's circle, in storm's colour"));
        h.runAfterDelay(START + GiantMoves.CASCADE_WINDUP + 3 * GiantMoves.CASCADE_EVERY + 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.CASCADE_GIANT, onTarget[0], "the target on island 1");
            h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "frost rode on it");
            AscendantKitTests.near(h, AscendantDamage.CASCADE_GIANT, onIslandTwo[0], "the player on island 2");
            AscendantKitTests.near(h, 0, onIslandFour[0], "island 4 is not among the four");
            AscendantKitTests.near(h, 0, onFlier[0], "a flier above the floor's reach");
            AscendedMoveTests.struckBy(h, onTwo, true, "the cascade");
            h.succeed();
        });
    }

    /**
     * Off a throne the giant Starfall follows each player near: three waves, 17 each, the flier 4 above struck through the
     * air too. Off a throne it marks every enemy player within 40 of him, so it marks the players of the other tests of
     * its batch beside it too: harmless while each tracker counts only its own knight's hits and no test there reads a
     * hit or a push on a player near it while its waves fall (START + 19 to START + 47, their immunity 10 ticks more); a
     * test added to the batch that does must take a batch of its own.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS, timeoutTicks = 250)
    public static void theGiantStarfallFollowsAndFallsThrough(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(3.5, 6, 12.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        int first = START + GiantMoves.STARFALL_WINDUP;
        h.runAfterDelay(START, () -> k.forceAttack("starfall_giant", target));
        h.runAfterDelay(first - 1, () -> AscendantKitTests.standsOnTheHit(h, target.position(), com.celestialascent.zenith.Realm.STARS.colour(), "the first wave's circle"));
        h.runAfterDelay(first + 2 * GiantMoves.STARFALL_EVERY + 2, () -> {
            AscendantKitTests.near(h, 3 * AscendantDamage.STARFALL_GIANT, onTarget[0], "three waves on the target");
            AscendantKitTests.near(h, 3 * AscendantDamage.STARFALL_GIANT, onFlier[0], "and on the flier, through the air");
            AscendedMoveTests.struckBy(h, target, true, "the starfall");
            h.succeed();
        });
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_(giants|moves):'`
Expected: compile errors: `GiantMoves`, `CASCADE_GIANT`, `STARFALL_GIANT` do not exist.

- [ ] **Step 2: The realms' pieces the giants reuse**

1. `ElementsRealm.java`: `private void elementOn(Element el, LivingEntity e, float damage, Vec3 from)` becomes `public void elementOn(...)`, and its javadoc gains: "His giant cascade's circles carry their element through it too (GiantMoves)."
2. `VoidRealm.java`: replace the four-argument `leaveShadow(Telegraph zone, float damage, boolean hazard, double up)` by a list form and keep the single-zone one delegating:

```java
    /** {@link #leaveShadow(List, float, boolean, double)} of one zone. */
    public void leaveShadow(Telegraph zone, float damage, boolean hazard, double up) {
        leaveShadow(List.of(zone), damage, hazard, up);
    }

    /**
     * {@link #leaveShadow(Telegraph, float, boolean)} of a pattern of several zones (a giant starfall's wave): each shown
     * dark, all striking again 40 ticks later as one pattern, each player once however many cover them, reaching
     * {@code up} blocks over them ({@link RealmHost#enemiesInColumn}; 0: each zone's own reach). In the Void realm's
     * phase, or in a run of his ascended form that took a Shadow Echo charge ({@link RealmHost#shadowedRun}).
     */
    public void leaveShadow(List<Telegraph> zones, float damage, boolean hazard, double up) {
        if (zones.isEmpty() || (!inOwnPhase() && !host.shadowedRun())) return;
        host.hintFirstShadow();
        for (Telegraph zone : zones) host.addRealmZone(host.arenaZone(zone, SHADOW_COLOUR, SHADOW_DELAY));
        int epoch = host.realmEpoch();
        List<Telegraph> pattern = List.copyOf(zones);
        host.laterUnlessDead(SHADOW_DELAY, () -> {
            if (epoch != host.realmEpoch()) return;
            Set<UUID> struck = new HashSet<>();
            for (Telegraph zone : pattern) {
                for (LivingEntity e : up > 0 ? host.enemiesInColumn(zone, up) : host.enemiesIn(zone)) host.hit(e, damage, struck, hazard);
                host.particles(ParticleTypes.SQUID_INK, zone.origin().add(0, 0.6, 0), 20, 1.0);
            }
        });
    }
```

3. `FinaleHost.java`: add the imports `com.celestialascent.ascendant.realm.ElementsRealm`, `net.minecraft.world.entity.LivingEntity`, `java.util.List`, and:

```java
    /** {@link #leaveShadow(Telegraph, float, boolean, double)} of a pattern of several zones, each player once. */
    void leaveShadow(List<Telegraph> zones, float damage, boolean hazard, double up);

    /**
     * What element {@code el} does to {@code e}, struck by {@code damage} (the Elements realm's rider, ElementsRealm.elementOn):
     * frost slows, the tide throws away from {@code from}, the storm jumps to the nearest other player, magma burns.
     */
    void elementOn(ElementsRealm.Element el, LivingEntity e, float damage, Vec3 from);
```

4. `FirstAscendant.java`, after `leaveShadow(Telegraph, ...)` add:

```java
    @Override
    public void leaveShadow(List<Telegraph> zones, float damage, boolean hazard, double up) {
        voids.leaveShadow(zones, damage, hazard, up);
    }

    @Override
    public void elementOn(Element el, LivingEntity e, float damage, Vec3 from) {
        elements.elementOn(el, e, damage, from);
    }
```

(`Element` is imported in `FirstAscendant` already.)

- [ ] **Step 3: `GiantMoves`**

Create `src/main/java/com/celestialascent/ascendant/finale/GiantMoves.java` (LF):

```java
package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.ElementsRealm.Element;
import com.celestialascent.ascendant.realm.RealmHost;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.celestialascent.ascendant.KnightMotion.flat;

/**
 * His giant variants of his realms' moves (spec §2.4): each its own attack, made for the islands and the giant (decision
 * G). On a throne they read the islands' geometry (ZenithArena); off one, positions round his target (decision F).
 */
public final class GiantMoves extends FinaleMoves {
    public GiantMoves(FinaleHost host) {
        super(host);
    }

    /**
     * Fourfold Cascade, giant: four circles of an island's size (the target's island and the three nearest it; off a
     * throne the target and three spots OUTER_DISTANCE round it, OUTER_RADIUS each), frost, tide, storm, magma, one every
     * CASCADE_EVERY ticks from the impact.
     */
    public static final int CASCADE_WINDUP = 24, CASCADE_EVERY = 10, CASCADE_ACTIVE = 32, CASCADE_RECOVERY = 14;
    /**
     * Starfall, giant: STARFALL_WAVES waves, one every STARFALL_EVERY ticks from the impact; a circle of STARFALL_RADIUS
     * under each enemy player within STARFALL_REACH over the target's island or the two nearest it (off a throne: every
     * one), STARFALL_SCATTER more at random on each of those islands; its stars fall through STARFALL_HEIGHT of air.
     */
    public static final int STARFALL_WINDUP = 18, STARFALL_EVERY = 14, STARFALL_ACTIVE = 30, STARFALL_RECOVERY = 14, STARFALL_WAVES = 3, STARFALL_SCATTER = 2;
    public static final double STARFALL_RADIUS = 3, STARFALL_HEIGHT = 24, STARFALL_REACH = 40;

    /** The running cascade's four circles (centre, radius) and whom it struck (each player once over all four). */
    private final Vec3[] cascade = new Vec3[4];
    private final double[] cascadeRadius = new double[4];
    private Set<UUID> cascadeHits = new HashSet<>();
    /** The running starfall: its islands (none off a throne), its next wave's spots and the waves it has struck. */
    private List<Integer> starIslands = List.of();
    private final List<Vec3> starfallSpots = new ArrayList<>();
    private int starfallWaves;

    /** The {@code n} islands nearest island {@code k} by their centres (k left out), nearest first, ties to the lower index. */
    public static List<Integer> nearestIslands(int k, int n) {
        Vec3 o = ZenithArena.islandCentre(k);
        List<Integer> others = new ArrayList<>();
        for (int j = 0; j < ZenithArena.ISLANDS; j++) if (j != k) others.add(j);
        others.sort(Comparator.<Integer>comparingLong(j -> Math.round(ZenithArena.islandCentre(j).distanceTo(o) * 1000)).thenComparingInt(j -> j));
        return List.copyOf(others.subList(0, Math.min(n, others.size())));
    }

    @Override
    public void registerMoves(List<BossAttack> attacks) {
        // Four island-sized circles strike one after another, one per element, each with its rider: what erupts from the
        // floor, a hazard (a flier above the island is out of its reach).
        attacks.add(BossAttack.of("elemental_cascade_giant").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, 48).cooldown(220).weight(8).persists().noAnimation()
                .windup(CASCADE_WINDUP).active(CASCADE_ACTIVE).recovery(CASCADE_RECOVERY)
                .onStart((b, t, i) -> {
                    begin();
                    cascadeHits = new HashSet<>();
                    placeCascade(t);
                    for (int j = 0; j < 4; j++) {
                        host.telegraph(Telegraph.circle(cascade[j], cascadeRadius[j]), Element.values()[j].colour, untilHitAt(CASCADE_WINDUP + j * CASCADE_EVERY));
                    }
                    host.playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 2f, 0.7f);
                })
                .onImpact((b, t, i) -> cascadeCircle(0))
                .onTick((b, t, i) -> {
                    int k = i - CASCADE_WINDUP;
                    if (k > 0 && k % CASCADE_EVERY == 0 && k / CASCADE_EVERY < 4) cascadeCircle(k / CASCADE_EVERY);
                }));

        // Stars fall into circles over his target's island and its neighbours, one following each player there, three
        // waves: what falls from the sky, a hazard, through the air as onto the floor.
        attacks.add(BossAttack.of("starfall_giant").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, 48).cooldown(200).weight(8).persists().noAnimation()
                .windup(STARFALL_WINDUP).active(STARFALL_ACTIVE).recovery(STARFALL_RECOVERY)
                .onStart((b, t, i) -> {
                    begin();
                    starfallWaves = 0;
                    starIslands = starIslands(t);
                    markStarfall(STARFALL_WINDUP);
                })
                .onImpact((b, t, i) -> starfallWave())
                .onTick((b, t, i) -> {
                    int k = i - STARFALL_WINDUP;
                    if (k > 0 && k % STARFALL_EVERY == 0 && k / STARFALL_EVERY < STARFALL_WAVES) starfallWave();
                }));
    }

    /** The island under a creature on a throne (its disc's nearest for one over air), -1 off one. */
    private int islandOf(LivingEntity e) {
        if (!host.finale().onThrone()) return -1;
        BlockPos c = host.finale().centre();
        return ZenithArena.islandOf(e.getX() - (c.getX() + 0.5), e.getZ() - (c.getZ() + 0.5));
    }

    /** Island k's centre on the throne's floor (C.y). */
    private Vec3 islandFloor(int k) {
        BlockPos c = host.finale().centre();
        Vec3 o = ZenithArena.islandCentre(k);
        return new Vec3(c.getX() + 0.5 + o.x, c.getY(), c.getZ() + 0.5 + o.z);
    }

    /** The cascade's four circles: the target's island and the three nearest it; off a throne round the target. */
    private void placeCascade(LivingEntity t) {
        int k0 = islandOf(t);
        if (k0 >= 0) {
            List<Integer> islands = new ArrayList<>(List.of(k0));
            islands.addAll(nearestIslands(k0, 3));
            for (int j = 0; j < 4; j++) {
                cascade[j] = islandFloor(islands.get(j));
                cascadeRadius[j] = ZenithArena.islandRadius(islands.get(j));
            }
            return;
        }
        Vec3 at = ground(t.position()), aim = flat(host.position(), t.position());
        cascade[0] = at;
        cascadeRadius[0] = ZenithArena.OUTER_RADIUS;
        for (int j = 1; j < 4; j++) {
            cascade[j] = ground(at.add(aim.yRot((float) Math.toRadians(90 * j)).scale(ZenithArena.OUTER_DISTANCE)));
            cascadeRadius[j] = ZenithArena.OUTER_RADIUS;
        }
    }

    /**
     * Cascade circle j: its element erupts from the floor (a hazard), each player once over the four, the element riding
     * on each hit that lands (out of the circle for the tide); the last circle is the shadow a charged run leaves.
     */
    private void cascadeCircle(int j) {
        Element el = Element.values()[j];
        Telegraph circle = Telegraph.circle(cascade[j], cascadeRadius[j]);
        float damage = shadowed() ? AscendantDamage.CASCADE_GIANT_SHADOWED : AscendantDamage.CASCADE_GIANT;
        for (LivingEntity e : host.enemiesIn(circle)) {
            if (host.land(e, damage, cascadeHits, true) == RealmHost.Landing.LANDED) host.elementOn(el, e, damage, cascade[j]);
        }
        host.dust(cascade[j].add(0, 0.3, 0), el.colour, 40, cascadeRadius[j] * 0.5);
        host.playSound(SoundEvents.GENERIC_EXPLODE.value(), 2f, 1.2f);
        if (j == 3) host.leaveShadow(circle, damage, true, 0);
    }

    /** The starfall's islands: the target's and the two nearest it; none off a throne (then every player near is followed). */
    private List<Integer> starIslands(LivingEntity t) {
        int k0 = islandOf(t);
        if (k0 < 0) return List.of();
        List<Integer> out = new ArrayList<>(List.of(k0));
        out.addAll(nearestIslands(k0, 2));
        return List.copyOf(out);
    }

    /**
     * The next wave's circles, their warning standing to its fall on attack tick {@code hit}: one under each enemy player
     * near (over the starfall's islands, on a throne), and on a throne a few at random on each of those islands.
     */
    private void markStarfall(int hit) {
        starfallSpots.clear();
        for (Player p : host.playersNear(STARFALL_REACH)) {
            if (!host.isEnemy(p)) continue;
            if (!starIslands.isEmpty() && !starIslands.contains(islandOf(p))) continue;
            starfallSpots.add(ground(p.position()));
        }
        for (int k : starIslands) {
            Vec3 o = islandFloor(k);
            double room = ZenithArena.islandRadius(k) - STARFALL_RADIUS;
            for (int n = 0; n < STARFALL_SCATTER; n++) {
                double a = host.getRandom().nextDouble() * Math.PI * 2, r = Math.sqrt(host.getRandom().nextDouble()) * room;
                starfallSpots.add(new Vec3(o.x + Math.sin(a) * r, o.y, o.z + Math.cos(a) * r));
            }
        }
        for (Vec3 s : starfallSpots) host.telegraph(Telegraph.circle(s, STARFALL_RADIUS), Realm.STARS.colour(), untilHitAt(hit));
    }

    /**
     * One wave: the stars fall through the column over each marked circle, each player once a wave (a hazard); then the
     * next wave is marked where the players stand now. The last wave's circles are one pattern, the shadow a charged run
     * leaves.
     */
    private void starfallWave() {
        float damage = shadowed() ? AscendantDamage.STARFALL_GIANT_SHADOWED : AscendantDamage.STARFALL_GIANT;
        Set<UUID> pattern = new HashSet<>();
        List<Telegraph> wave = new ArrayList<>();
        for (Vec3 s : starfallSpots) {
            Telegraph circle = Telegraph.circle(s, STARFALL_RADIUS);
            wave.add(circle);
            for (LivingEntity e : host.enemiesInColumn(circle, STARFALL_HEIGHT)) host.hit(e, damage, pattern, true);
            host.particles(ParticleTypes.END_ROD, s.add(0, 3, 0), 10, 0.6);
        }
        host.playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 3f, 0.7f);
        if (++starfallWaves < STARFALL_WAVES) markStarfall(STARFALL_WINDUP + starfallWaves * STARFALL_EVERY);
        else host.leaveShadow(wave, damage, true, STARFALL_HEIGHT);
    }
}
```

`Element.colour` is a public field (ElementsRealm: `public final int colour;`).

- [ ] **Step 4: Register them; their rows**

1. `FirstAscendant.java`: import `com.celestialascent.ascendant.finale.GiantMoves`; after `private AscendedMoves ascendedMoves;` add `private GiantMoves giantMoves;`; in `registerAttacks` after `ascendedMoves.registerMoves(attacks);` add:

```java
        giantMoves = new GiantMoves(this);
        giantMoves.registerMoves(attacks);
```

2. `AscendantDamage.java`: after `REALM_BEAM` add

```java
    public static final float CASCADE_GIANT = 24f, CASCADE_GIANT_SHADOWED = 20f;
    public static final float STARFALL_GIANT = 17f, STARFALL_GIANT_SHADOWED = 13f;
```

and in `FINALE` after the beam's row:

```java
            // each player once over the four circles; a storm circle's jump 12 (11 shadowed), within R2 with a later circle and the shadow
            new FinaleAttack("elemental_cascade_giant", new float[]{CASCADE_GIANT}, new float[]{CASCADE_GIANT_SHADOWED}, CASCADE_GIANT_SHADOWED, false),
            new FinaleAttack("starfall_giant", new float[]{STARFALL_GIANT, STARFALL_GIANT, STARFALL_GIANT},
                    new float[]{STARFALL_GIANT_SHADOWED, STARFALL_GIANT_SHADOWED, STARFALL_GIANT_SHADOWED}, STARFALL_GIANT_SHADOWED, false));
```

- [ ] **Step 5: Timings and the tests**

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`, then `./gradlew runGameTestServer -PtestOnly='^b3b_(giants|moves|shadow|beam):|^b3a_(elements|void):|timingsfilesarecurrent|animationsetscomplete'`
Expected: `All 42 required tests passed :)` (b3b_giants 2, b3b_moves 6, b3b_shadow 3, b3b_beam 2, b3a_elements 16, b3a_void 11, and the two checks): the realms' riders and shadows unchanged.

- [ ] **Step 6: Mutation checks**

1. In `cascadeCircle` use `host.enemiesInColumn(circle, 8)` instead of `host.enemiesIn(circle)`. Run `^b3b_giants:theCascade`. Expected: FAIL (`a flier above the floor's reach`). Restore.
2. In `cascadeCircle` drop the `host.elementOn(...)` call. Run `^b3b_giants:theCascade`. Expected: FAIL (`frost rode on it`). Restore.
3. In `starfallWave` use `host.enemiesIn(circle)`. Run `^b3b_giants:theGiantStarfall`. Expected: FAIL (`and on the flier, through the air`). Restore.
4. In `cascadeCircle` pass `false` (a blow) to `host.land(e, damage, cascadeHits, ...)`. Run `^b3b_giants:theCascade`. Expected: FAIL (`the cascade: a hazard, not a blow`). Restore; rerun: 2 pass.

- [ ] **Step 7: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1863 required tests passed :)`.

- [ ] **Step 8: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly the files of the commit below.

- [ ] **Step 9: Encodings check** (header), with `t11`.

- [ ] **Step 10: Commit**

Message file `...\scratchpad\b3b\t11\msg.txt`:

```
B3b Task 11: the giant cascade and the giant starfall

GiantMoves: elemental_cascade_giant, four island-sized circles (the
target's island and the three nearest it, each its element's rider,
24 once over the four, ground only), and starfall_giant, three waves of
circles of 3 over the target's island and its two nearest (following
each player there, a few at random), 17 a wave, falling through the
air. Their shadowed numbers and shadows (one pattern over a wave:
VoidRealm.leaveShadow takes a list); the cascade's storm jump kept
within R2.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant src/main/java/com/celestialascent/test/AscendantDamageTests.java src/main/java/com/celestialascent/test/GiantMoveTests.java src/main/java/com/celestialascent/test/TrialTestKit.java tools/art/timings/first_ascendant.json && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t11/msg.txt`

---

### Task 12: The giant variants (2): Blink Chain from island to island, the giant Void Grasp

**Spec:** §2.4 (`blink_chain_giant`: island to island; `void_grasp_giant`: also pulls fliers). **Decisions:** G (three blinks from island to island, each cutting a warned line along the way; a pull toward him that also pulls fliers, 3D, with a vertical part, then a ring slash; a fair escape margin: a sprinter escapes, a walker does not; the knight's thin Grasp margin not repeated), N.

- **`blink_chain_giant`** (a blow): three points over the islands at his hover height (the target's island, at its spot nearest the target a block inside the edge, then the two islands nearest it, over their centres; off a throne over the target and 10 to either side of it across his aim); three ground lines from where he is to each point in turn, warned from its start (1.5 to each side), and one blink every 10 ticks from the impact (20): he appears at the next point (when his body fits there; else no blink and no cut) and each enemy in that line's column up his body takes 18 once a line. Shadowed: 13 a line, the last line's shadow 13.
- **`void_grasp_giant`** (a blow for its slash): from the impact (14) 60 ticks of pull on every enemy within 20 of his body, then a slash: a circle of 9 on the floor under him, up his body, 28 once. The pull a tick is `SafePush.sprintablePull(victim, 0.0937)` (LANE-GUIDE trap 10: the server sets a pulled player's velocity from the pull and the drag alone, so a pull `p` a tick settles at `p f / (1 − f)`, and the player's own push counts for one tick only). On the ground it pulls toward the floor under him, made safe by `SafePush.of`, and settles at about 0.1127, above a walk's push (0.098 on most blocks) and below a sprint's (0.127), so over the 60 ticks a walker heading out is drawn nearly a block in and a sprinter gets nearly a block out (the knight's grasp gives a sprinter some 0.2 and a walker none). A flier is pulled toward his body, up or down, and its pull settles at 0.9 of its own sprinting flight (a creative flier's sprint escapes, its plain flight does not); a glider is not pulled, nor a passenger (its vehicle is). Shadowed: 26, its shadow 26. The hint is the knight's grasp's ("sprint against the pull").

`Finale.islandSpot` (the point of an island's floor nearest a point, a block inside its edge) is shared now: Crown Dive's spot reads it too.

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/finale/Finale.java` (LF: `islandSpot`)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/AscendedMoves.java` (LF: `diveSpot` through `islandSpot`)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/GiantMoves.java` (LF: the two moves)
- Modify: `src/main/java/com/celestialascent/ascendant/AscendantDamage.java` (LF: their constants and rows)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (LF: `K_BLINK_GIANT` 146)
- Modify: `tools/art/timings/first_ascendant.json` (regenerated)
- Modify: `src/main/java/com/celestialascent/test/GiantMoveTests.java` (LF: 3 tests)

- [ ] **Step 1: The failing tests**

`TrialTestKit.java`, after `K_CASCADE_GIANT = 145;` add `static final int K_BLINK_GIANT = 146;` with the javadoc `/** The giants on a throne: Blink Chain from island to island. */`.

In `GiantMoveTests.java` add the imports `com.celestialascent.boss.SafePush`, `com.celestialascent.zenith.Realm` and add:

```java
    /**
     * On a throne, the target on island 1: he blinks over its spot, over the central island, then over island 2, each
     * cutting the line from where he was. A player under a line takes 18 once a line (the target, where the first two
     * meet, twice: 36, within R2); one on island 4, under none, nothing; he ends over island 2's centre, 5 above its floor.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS, timeoutTicks = 250)
    public static void theGiantBlinksFromIslandToIsland(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_BLINK_GIANT);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer onSecond = AscendantKitTests.victim(h, new Vec3(9.5, 2, 8.5));
        ServerPlayer onThird = AscendantKitTests.victim(h, new Vec3(10.5, 2, 8.5));
        ServerPlayer aside = AscendantKitTests.victim(h, new Vec3(11.5, 2, 8.5));
        AscendantKitTests.target(h, k, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] on2 = TrialArenaMechanicsTests.tracker(h, k, onSecond);
        float[] on3 = TrialArenaMechanicsTests.tracker(h, k, onThird);
        float[] onAside = TrialArenaMechanicsTests.tracker(h, k, aside);
        Vec3 islandTwo = new Vec3(c.getX() + 0.5 + 16.4545, c.getY(), c.getZ() + 0.5 + 9.5);
        h.runAfterDelay(3, () -> {
            target.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 19.5, 0, 0);     // island 1's centre
            onSecond.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 6.5, 0, 0);    // the central island, under the line from island 1 to C
            Vec3 mid = Vec3.atBottomCenterOf(c).lerp(islandTwo, 0.5);                       // under the line from C to island 2
            onThird.teleportTo(level, mid.x, mid.y, mid.z, 0, 0);
            aside.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() - 17.5, 0, 0);      // island 4
        });
        int first = START + GiantMoves.BLINK_WINDUP;
        h.runAfterDelay(START, () -> k.forceAttack("blink_chain_giant", target));
        h.runAfterDelay(first + GiantMoves.BLINK_EVERY - 1, () -> AscendantKitTests.standsOnTheHit(h, onSecond.position(), Realm.ENDER.colour(), "the second line, over the central island"));
        h.runAfterDelay(first + 2 * GiantMoves.BLINK_EVERY + 2, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.BLINK_GIANT, onTarget[0], "the first line ends at the target's spot, where the second begins: two lines, each once");
            AscendantKitTests.near(h, AscendantDamage.BLINK_GIANT, on2[0], "the second line");
            AscendantKitTests.near(h, AscendantDamage.BLINK_GIANT, on3[0], "the third line");
            AscendantKitTests.near(h, 0, onAside[0], "nobody under no line");
            AscendedMoveTests.struckBy(h, onThird, false, "the blink's cut");
            h.assertTrue(k.position().distanceTo(islandTwo.add(0, 5, 0)) < 0.01, "over island 2's centre at the end: " + k.position().subtract(Vec3.atLowerCornerOf(c)));
            h.succeed();
        });
    }

    /**
     * The giant grasp's pull on a player on stone (decision G: a fair margin; LANE-GUIDE trap 10): a pull a tick settles at
     * {@code p f / (1 - f)}, and on land that lies between a walk's push and a sprint's, so over its 60 ticks a walker
     * heading out loses some 0.9 of a block to it and a sprinter gains as much; a flier is drawn toward his body, with a
     * vertical part, and its pull settles below its own sprinting flight.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS)
    public static void theGiantGraspIsFair(GameTestHelper h) {
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        p.setOnGround(true);
        Vec3 body = h.absoluteVec(new Vec3(8.5, 11.5, 4.5)), ground = h.absoluteVec(new Vec3(8.5, 2, 4.5));
        double pull = GiantMoves.graspPull(p, body, ground).length();
        double settled = pull * SafePush.LAND_FRICTION / (1 - SafePush.LAND_FRICTION), ticks = GiantMoves.GRASP_PULL;
        double walk = SafePush.ownPush(p, false), sprint = SafePush.ownPush(p, true);
        h.assertTrue(walk < settled && settled < sprint, "the pull settles at " + settled + ", between a walk's " + walk + " and a sprint's " + sprint);
        h.assertTrue((settled - walk) * ticks >= 0.8, "a walker heading out is drawn some " + (settled - walk) * ticks + " in");
        h.assertTrue((sprint - settled) * ticks >= 0.8, "a sprinter gets some " + (sprint - settled) * ticks + " out");
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(14.5, 6, 4.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        Vec3 v = GiantMoves.graspPull(flier, body, ground);
        h.assertTrue(v.x < 0 && Math.abs(v.y) > 1e-3, "the flier drawn toward his body, with a vertical part: " + v);
        double air = SafePush.pullFriction(flier), flown = v.length() * air / (1 - air), flight = SafePush.ownPush(flier, true);
        h.assertTrue(flown < flight, "the flier's pull settles at " + flown + ", below its own sprinting flight " + flight);
        h.succeed();
    }

    /** The giant grasp's slash: a player 5 from him and a flier beside his body take 28; one 11 away nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS, timeoutTicks = 250)
    public static void theGiantGraspSlashesUpHisBody(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer inside = AscendantKitTests.victim(h, new Vec3(8.5, 2, 9.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(10.5, 9, 4.5));
        ServerPlayer far = AscendantKitTests.victim(h, new Vec3(8.5, 2, 15.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        float[] onInside = TrialArenaMechanicsTests.tracker(h, k, inside);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        float[] onFar = TrialArenaMechanicsTests.tracker(h, k, far);
        int slash = START + GiantMoves.GRASP_WINDUP + GiantMoves.GRASP_PULL;
        h.runAfterDelay(START, () -> k.forceAttack("void_grasp_giant", target));
        h.runAfterDelay(START + GiantMoves.GRASP_WINDUP + 2, () -> h.assertTrue(flier.getDeltaMovement().x < 0, "the flier pulled toward him: " + flier.getDeltaMovement()));
        h.runAfterDelay(slash - 1, () -> AscendantKitTests.standsOnTheHit(h, inside.position(), Realm.VOID.colour(), "the slash's circle"));
        h.runAfterDelay(slash + 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.GRASP_GIANT, onInside[0], "5 from him");
            AscendantKitTests.near(h, AscendantDamage.GRASP_GIANT, onFlier[0], "the flier beside his body");
            AscendantKitTests.near(h, 0, onFar[0], "11 away: outside the circle");
            AscendedMoveTests.struckBy(h, inside, false, "the grasp's slash");
            h.succeed();
        });
    }
```

The players do not move in a GameTest (mock players take no ticks): their velocities are set, their places stay, so the slash's ranges are tested where they stand.

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_giants:'`
Expected: compile errors: `BLINK_*`, `GRASP_*`, `graspPull`, `BLINK_GIANT`, `GRASP_GIANT` do not exist.

- [ ] **Step 2: `Finale.islandSpot`, Crown Dive reads it**

In `Finale.java` add (with the import `net.minecraft.world.phys.Vec3`, present):

```java
    /**
     * The point of island {@code k}'s floor (C.y) nearest {@code p}, a block inside its edge (its radius less 1): where a
     * move lands or blinks for a creature on (or over) that island.
     */
    public Vec3 islandSpot(int k, Vec3 p) {
        BlockPos c = centre();
        double cx = c.getX() + 0.5, cz = c.getZ() + 0.5;
        Vec3 o = ZenithArena.islandCentre(k);
        double dx = p.x - cx - o.x, dz = p.z - cz - o.z, d = Math.hypot(dx, dz), r = ZenithArena.islandRadius(k) - 1;
        if (d > r) {
            dx *= r / d;
            dz *= r / d;
        }
        return new Vec3(cx + o.x + dx, c.getY(), cz + o.z + dz);
    }
```

In `AscendedMoves.diveSpot(LivingEntity t, int k)` the body becomes `return k < 0 ? ground(t.position()) : host.finale().islandSpot(k, t.position());`.

- [ ] **Step 3: The two moves**

In `GiantMoves.java`:

1. Imports: `com.celestialascent.boss.SafePush`, `net.minecraft.world.entity.Mob`.
2. Constants, after the starfall's:

```java
    /**
     * Blink Chain, giant: BLINKS blinks, one every BLINK_EVERY ticks from the impact, to points at his hover height over
     * the target's island (its spot nearest the target) and the two islands nearest it (off a throne: over the target and
     * BLINK_SPREAD to either side of it, across his aim), each cutting the warned ground line from where he was (BLINK_HALF
     * to each side), up his body.
     */
    public static final int BLINK_WINDUP = 20, BLINK_EVERY = 10, BLINK_ACTIVE = 24, BLINK_RECOVERY = 18, BLINKS = 3;
    public static final double BLINK_HALF = 1.5, BLINK_SPREAD = 10;
    /**
     * Void Grasp, giant: GRASP_PULL ticks of pull from the impact on every enemy within GRASP_REACH of his body, then the
     * slash, a circle of GRASP_RADIUS on the floor under him, up his body. The pull a tick ({@link #graspPull}) is the
     * sprintable pull of GRASP_LAND_PULL ({@link SafePush#sprintablePull}): on most ground it settles at 0.1127, between a
     * walk's push (0.098) and a sprint's (0.127); a flier's settles at 0.9 of its own sprinting flight; a glider is not
     * pulled.
     */
    public static final int GRASP_WINDUP = 14, GRASP_PULL = 60, GRASP_ACTIVE = 62, GRASP_RECOVERY = 16;
    public static final double GRASP_REACH = 20, GRASP_RADIUS = 9, GRASP_LAND_PULL = 0.0937;
```

3. Fields:

```java
    /** The running blink chain: his start and its three points, its three cuts, how far up its cuts reach. */
    private final Vec3[] blinkTo = new Vec3[BLINKS + 1];
    private final Telegraph[] blinkCuts = new Telegraph[BLINKS];
    private double blinkUp;
    /** The running grasp's centre: the floor under him as it began. */
    private Vec3 grasp = Vec3.ZERO;
```

4. In `registerMoves`, after the starfall:

```java
        // Three blinks from island to island, each cutting a warned line along his way: his body passing, a blow.
        attacks.add(BossAttack.of("blink_chain_giant").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, 48).cooldown(200).weight(8).noAnimation()
                .windup(BLINK_WINDUP).active(BLINK_ACTIVE).recovery(BLINK_RECOVERY)
                .onStart((b, t, i) -> {
                    begin();
                    placeBlinks(t);
                    for (int k = 0; k < BLINKS; k++) {
                        blinkCuts[k] = Telegraph.line(ground(blinkTo[k]), ground(blinkTo[k + 1]), BLINK_HALF);
                        host.telegraph(blinkCuts[k], Realm.ENDER.colour(), untilHitAt(BLINK_WINDUP + k * BLINK_EVERY));
                    }
                    blinkUp = FinaleMotion.HOVER_HEIGHT + host.boss().getBbHeight() + 1;
                })
                .onImpact((b, t, i) -> blink(0))
                .onTick((b, t, i) -> {
                    int k = i - BLINK_WINDUP;
                    if (k > 0 && k % BLINK_EVERY == 0 && k / BLINK_EVERY < BLINKS) blink(k / BLINK_EVERY);
                }));

        // He pulls every player near toward him, fliers too, for 3 seconds, then slashes round him, up his body.
        attacks.add(BossAttack.of("void_grasp_giant").phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .range(0, GRASP_REACH).cooldown(240).weight(8).noAnimation()
                .windup(GRASP_WINDUP).active(GRASP_ACTIVE).recovery(GRASP_RECOVERY)
                .onStart((b, t, i) -> {
                    begin();
                    grasp = ground(host.position());
                    host.telegraph(Telegraph.ring(grasp, GRASP_REACH - 0.4, GRASP_REACH), Realm.VOID.colour());
                    host.hint("void_grasp");
                })
                // The slash's circle stands, filling, over the 3 s of the pull until the slash.
                .onImpact((b, t, i) -> host.telegraph(graspCircle(), Realm.VOID.colour(), untilHitAt(GRASP_WINDUP + GRASP_PULL)))
                .onTick((b, t, i) -> {
                    int k = i - GRASP_WINDUP;
                    if (k >= 0 && k < GRASP_PULL) graspPullTick();
                    else if (k == GRASP_PULL) graspSlash();
                }));
```

5. Methods:

```java
    /** The chain's points: over the target's island (its spot) and the two islands nearest it; off a throne over the target and to either side. */
    private void placeBlinks(LivingEntity t) {
        FinaleMotion m = host.finale().motion();
        blinkTo[0] = host.position();
        int k0 = islandOf(t);
        if (k0 >= 0) {
            List<Integer> next = nearestIslands(k0, 2);
            blinkTo[1] = m.clamp(host.finale().islandSpot(k0, t.position()).add(0, FinaleMotion.HOVER_HEIGHT, 0));
            blinkTo[2] = m.clamp(islandFloor(next.get(0)).add(0, FinaleMotion.HOVER_HEIGHT, 0));
            blinkTo[3] = m.clamp(islandFloor(next.get(1)).add(0, FinaleMotion.HOVER_HEIGHT, 0));
            return;
        }
        Vec3 at = ground(t.position()), aim = flat(host.position(), t.position()), across = new Vec3(-aim.z, 0, aim.x);
        blinkTo[1] = m.clamp(at.add(0, FinaleMotion.HOVER_HEIGHT, 0));
        blinkTo[2] = m.clamp(at.add(across.scale(BLINK_SPREAD)).add(0, FinaleMotion.HOVER_HEIGHT, 0));
        blinkTo[3] = m.clamp(at.subtract(across.scale(BLINK_SPREAD)).add(0, FinaleMotion.HOVER_HEIGHT, 0));
    }

    /**
     * Blink k: where his body fits at the next point he appears there and cuts the line from where he was, each enemy in
     * its column once (a blow); where it does not fit, no blink and no cut. The last line is the shadow a charged run leaves.
     */
    private void blink(int k) {
        Vec3 to = blinkTo[k + 1];
        if (!host.level().noCollision(host.boss(), host.getBoundingBox().move(to.subtract(host.position())))) {
            host.playSound(SoundEvents.FIRE_EXTINGUISH, 1f, 0.6f);
            return;
        }
        host.particles(ParticleTypes.REVERSE_PORTAL, host.position().add(0, host.boss().getBbHeight() / 2, 0), 30, 1.0);
        host.teleportTo(to.x, to.y, to.z);
        host.setDeltaMovement(Vec3.ZERO);
        float damage = shadowed() ? AscendantDamage.BLINK_GIANT_SHADOWED : AscendantDamage.BLINK_GIANT;
        Set<UUID> pattern = new HashSet<>();
        for (LivingEntity e : host.enemiesInColumn(blinkCuts[k], blinkUp)) host.hit(e, damage, pattern, false);
        host.playSound(SoundEvents.ENDERMAN_TELEPORT, 2f, 0.6f);
        if (k == BLINKS - 1) host.leaveShadow(blinkCuts[k], damage, false, blinkUp);
    }

    private Telegraph graspCircle() {
        return Telegraph.circle(grasp, GRASP_RADIUS);
    }

    /** One tick of the giant grasp's pull on every player and mob within its reach of his body ({@link #graspPull}). */
    private void graspPullTick() {
        Vec3 body = host.position().add(0, host.boss().getBbHeight() / 2, 0);
        for (LivingEntity e : host.enemiesIn(body, GRASP_REACH)) {
            if (!(e instanceof Player) && !(e instanceof Mob)) continue;
            Vec3 v = graspPull(e, body, grasp);
            if (v.lengthSqr() < 1e-10) continue;
            e.push(v.x, v.y, v.z);
            e.hurtMarked = true;
        }
    }

    /**
     * The giant grasp's pull on {@code e} this tick (decision G: a sprinter escapes, a walker does not): the sprintable
     * pull of {@link #GRASP_LAND_PULL} ({@link SafePush#sprintablePull}, LANE-GUIDE trap 10: a pull a tick settles at
     * {@code p f / (1 - f)} with the victim's friction; on most ground at 0.1127, between a walk's push and a sprint's;
     * never past 0.9 of the victim's own sprinting push where it is, so on ice, in water, in a jump a sprinter still gets
     * away). A flier: toward his {@code body}, up or down too (its sprinting flight gets away, its plain flight does not).
     * On the ground: toward {@code ground} (the floor under him), made safe ({@link SafePush#of}: never off solid ground).
     * None for a glider or a passenger (its vehicle is pulled), nor within 1.5 of the centre. Public for the tests.
     */
    public static Vec3 graspPull(LivingEntity e, Vec3 body, Vec3 ground) {
        double s = SafePush.sprintablePull(e, GRASP_LAND_PULL);
        if (s <= 0) return Vec3.ZERO;
        if (FinaleMotion.aloft(e)) {
            Vec3 to = body.subtract(e.position().add(0, e.getBbHeight() / 2, 0));
            return to.lengthSqr() < 1.5 * 1.5 ? Vec3.ZERO : to.normalize().scale(s);
        }
        Vec3 to = new Vec3(ground.x - e.getX(), 0, ground.z - e.getZ());
        if (to.lengthSqr() < 1.5 * 1.5) return Vec3.ZERO;
        Vec3 v = SafePush.of(e, to.normalize().scale(s));
        return new Vec3(v.x, 0, v.z);
    }

    /** The slash round the grasp's centre, up his body (28 once, a blow), and the shadow a charged run leaves. */
    private void graspSlash() {
        Telegraph circle = graspCircle();
        double up = host.getY() - grasp.y + host.boss().getBbHeight();
        float damage = shadowed() ? AscendantDamage.GRASP_GIANT_SHADOWED : AscendantDamage.GRASP_GIANT;
        Set<UUID> pattern = new HashSet<>();
        for (LivingEntity e : host.enemiesInColumn(circle, up)) host.hit(e, damage, pattern, false);
        host.leaveShadow(circle, damage, false, up);
        for (int a = 0; a < 360; a += 12) {
            host.dust(grasp.add(new Vec3(0, 0, GRASP_RADIUS).yRot((float) Math.toRadians(a))).add(0, 1, 0), Realm.VOID.colour(), 2, 0.1);
        }
        host.playSound(SoundEvents.WARDEN_ATTACK_IMPACT, 3f, 0.5f);
    }
```

6. The class javadoc's list: "Blink Chain and Void Grasp" join (it names its four moves).

- [ ] **Step 4: Their rows**

`AscendantDamage.java`, after the starfall's constants:

```java
    public static final float BLINK_GIANT = 18f, BLINK_GIANT_SHADOWED = 13f;
    public static final float GRASP_GIANT = 28f, GRASP_GIANT_SHADOWED = 26f;
```

and in `FINALE`, after the starfall's row:

```java
            new FinaleAttack("blink_chain_giant", new float[]{BLINK_GIANT, BLINK_GIANT, BLINK_GIANT},
                    new float[]{BLINK_GIANT_SHADOWED, BLINK_GIANT_SHADOWED, BLINK_GIANT_SHADOWED}, BLINK_GIANT_SHADOWED, false),
            // the pull deals nothing: the slash
            new FinaleAttack("void_grasp_giant", new float[]{GRASP_GIANT}, new float[]{GRASP_GIANT_SHADOWED}, GRASP_GIANT_SHADOWED, false));
```

- [ ] **Step 5: Timings and the tests**

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`, then `./gradlew runGameTestServer -PtestOnly='^b3b_(giants|moves|shadow|beam):|timingsfilesarecurrent|animationsetscomplete'`
Expected: `All 18 required tests passed :)` (b3b_giants 5, b3b_moves 6, b3b_shadow 3, b3b_beam 2, and the two checks).

- [ ] **Step 6: Mutation checks**

1. In `graspPull` use `SafePush.walkablePull(e, GRASP_LAND_PULL)` instead of `sprintablePull`. Run `^b3b_giants:theGiantGraspIsFair`. Expected: FAIL (`the pull settles at ..., between a walk's ... and a sprint's ...`: it settles at 0.088, 0.9 of a walk's push, under the walk). Restore. Then use the raw `0.1125` for `s` instead. Expected: FAIL (the same message: it settles at 0.135, over a sprint's 0.127). Restore.
2. In `graspPull` give a flier the ground's flat pull. Run `^b3b_giants:theGiantGraspIsFair`. Expected: FAIL (`with a vertical part`). Restore.
3. In `graspSlash` use `host.enemiesIn(circle)`. Run `^b3b_giants:theGiantGraspSlashes`. Expected: FAIL (`the flier beside his body`). Restore.
4. In `blink` drop the `host.teleportTo(...)` (he stays). Run `^b3b_giants:theGiantBlinks`. Expected: FAIL (`over island 2's centre at the end`). Restore.
5. In `graspSlash` pass `true` (a hazard) to `host.hit(e, damage, pattern, ...)`. Run `^b3b_giants:theGiantGraspSlashes`. Expected: FAIL (`the grasp's slash: a blow, not a hazard`). Restore; rerun: 5 pass.

- [ ] **Step 7: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1866 required tests passed :)`.

- [ ] **Step 8: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly the files of the commit below.

- [ ] **Step 9: Encodings check** (header), with `t12`.

- [ ] **Step 10: Commit**

Message file `...\scratchpad\b3b\t12\msg.txt`:

```
B3b Task 12: the giant blink chain and the giant grasp

blink_chain_giant: three blinks to his hover height over the target's
island and the two nearest it, each cutting a warned line up his body,
18 a line. void_grasp_giant: 60 ticks of pull, SafePush's sprintable
pull of 0.0937 (on the ground it settles at 0.1127, between a walk's
push and a sprint's, so a walker is drawn nearly a block in and a
sprinter gets nearly a block out; fliers toward his body, up or down;
gliders are not pulled), then a slash of 9 up his body, 28. Shadowed
numbers and shadows; Finale.islandSpot is shared with Crown Dive.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant src/main/java/com/celestialascent/test/GiantMoveTests.java src/main/java/com/celestialascent/test/TrialTestKit.java tools/art/timings/first_ascendant.json && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t12/msg.txt`

---

## Phase F: the Last Ascension

### Task 13: The realm seals: an entity with health that orbits him

**Spec:** §2.4 ("Four realm seals orbit him at 6 blocks. They are entities with health, which melee (flying) and projectiles can hit"). **Decisions:** G (a `LivingEntity` that is not a Mob and not a `BossMinion`; pickable; no gravity; health 30 at tier I, solo, Standard, scaled by his group-health factor and the tier's health multiplier; they refuse boss, minion, ally and seal damage; on his `isAlly`; not saved; discarded by their own owner check; their name), L (a seal deals no damage: no `OneShotCap` path).

`ascendant/finale/RealmSeal`: a `LivingEntity` (no AI, not a `Mob`, not a `BossMinion`: no minion list, no minion death, no loot), one per realm (a synced byte), 1 × 1 blocks, pickable, no gravity, no knockback, no effects, fire-immune, never saved, shoving no one it passes through, ringing as amethyst when struck and breaking as glass. It orbits its knight at 6 blocks (flat) round his chest (0.6 of his height), each a quarter turn apart, 3° a tick, placed on each of its server ticks (its type tracks it every tick, so clients follow smoothly). It takes a player's blows and projectiles; it refuses damage from any boss, boss minion, another seal or an ally of its knight, and his own zones never pick it (his `isAlly`). Its knight keeps the seals he raised (`Finale.seals`): a seal whose knight is gone, dead, or no longer keeps it is discarded on its next tick (no death, no drops). It is drawn as its realm's lit gate lamp, spinning slowly and shrinking as it breaks (`client/RealmSealRenderer`); its name is "Realm Seal" / "Reichssiegel". Task 14's ultimate raises them.

**Files:**
- Create: `src/main/java/com/celestialascent/ascendant/finale/RealmSeal.java` (LF)
- Create: `src/main/java/com/celestialascent/client/RealmSealRenderer.java` (LF)
- Modify: `src/main/java/com/celestialascent/ascendant/Ascendant.java` (LF: `REALM_SEAL`, its attributes)
- Modify: `src/main/java/com/celestialascent/client/ContentClient.java` (CRLF: its renderer)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/Finale.java` (LF: the seals he keeps: `keepSeal`, `keepsSeal`, `letSealsGo`, `seals`)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: `isAlly`, `sealHealth`, his seals let go in `remove` and `die`)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (CRLF: the seal's name)
- Modify: `src/main/java/com/celestialascent/test/AscendantTextTests.java` (LF: the key, 60)
- Modify: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json` (runData)
- Test: `src/main/java/com/celestialascent/test/SealTests.java` (new, LF, batch `b3b_seals`, 3 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/SealTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.zenith.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Last Ascension's realm seals (spec §2.4; decision G). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SealTests {
    static final String SEALS = "b3b_seals";

    /** A seal of the knight's realm {@code index}, kept by him, at {@code rel} until its first tick places it on its orbit. */
    static RealmSeal seal(GameTestHelper h, FirstAscendant k, int index, Vec3 rel) {
        RealmSeal s = Ascendant.REALM_SEAL.get().create(h.getLevel());
        s.setUp(k, index, k.sealHealth());
        Vec3 at = h.absoluteVec(rel);
        s.moveTo(at.x, at.y, at.z, 0, 0);
        k.finale().keepSeal(s.getUUID());
        h.getLevel().addFreshEntity(s);
        TrialTestKit.afterTest(h, s::discard);
        return s;
    }

    /**
     * A seal takes a player's blow and a player's arrow; it refuses his blow (its own knight's), another boss's and another
     * seal's, and his zones never pick it (his ally). It is no minion, never saved, and its health at tier I, solo, is 30.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS, timeoutTicks = 120)
    public static void aSealTakesAPlayersBlowsAndArrowsButNotHis(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 3), FirstAscendant.ASCENDED);
        k.setNoAi(true); // he holds still, so the arrow meets the seal where its orbit takes it (the seals orbit from their own tick)
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(2.5, 2, 12.5));
        RealmSeal s = seal(h, k, 0, new Vec3(8.5, 5, 9.5));
        RealmSeal other = seal(h, k, 1, new Vec3(12.5, 5, 9.5));
        h.runAfterDelay(2, () -> {
            DifficultyWiringTests.near(h, RealmSeal.BASE_HEALTH, s.getMaxHealth(), 1e-4, "30 at tier I, solo");
            CoreTests.eq(h, Realm.ELEMENTS, s.realm(), "seal 0: the Elements");
            h.assertTrue(k.isAlly(s), "his ally: his zones pass it by");
            h.assertFalse(k.isEnemy(s), "no enemy of his");
            h.assertFalse(s.shouldBeSaved(), "never saved");
            h.assertFalse(((Entity) s) instanceof net.minecraft.world.entity.Mob, "no mob, no minion");
            s.invulnerableTime = 0;
            h.assertFalse(s.hurt(k.damageSources().mobAttack(k), 10f), "his blow refused");
            s.invulnerableTime = 0;
            h.assertFalse(s.hurt(other.damageSources().mobAttack(other), 10f), "another seal's refused");
            com.celestialascent.boss.CelestialBoss titan = com.celestialascent.titans.Titans.FROST_TITAN.get().create(h.getLevel());
            s.invulnerableTime = 0;
            h.assertFalse(s.hurt(titan.damageSources().mobAttack(titan), 10f), "another boss's blow refused");
            titan.discard();
            DifficultyWiringTests.near(h, 30, s.getHealth(), 1e-4, "untouched");
            s.invulnerableTime = 0;
            h.assertTrue(s.hurt(p.damageSources().playerAttack(p), 10f), "a player's blow lands");
            DifficultyWiringTests.near(h, 20, s.getHealth(), 1e-4, "10 off");
            // An arrow of the player's, shot at it from 3 blocks.
            ServerLevel level = h.getLevel();
            Arrow arrow = new Arrow(level, p, new ItemStack(Items.ARROW), null);
            Vec3 from = s.position().add(0, 0.5, -3);
            arrow.setPos(from.x, from.y, from.z);
            arrow.setDeltaMovement(0, 0, 2.5);
            arrow.setBaseDamage(4);
            s.invulnerableTime = 0;
            level.addFreshEntity(arrow);
        });
        h.runAfterDelay(12, () -> {
            h.assertTrue(s.getHealth() < 20 - 1e-3, "the arrow struck it: " + s.getHealth());
            h.succeed();
        });
    }

    /**
     * Kept by his knight, a seal orbits him 6 blocks out at his chest's height; given up (he keeps it no more) it is
     * discarded at its next tick, with no death and nothing dropped.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS, timeoutTicks = 120)
    public static void aSealOrbitsHimAndGoesWhenHeLetsGo(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        RealmSeal s = seal(h, k, 2, new Vec3(8.5, 5, 14.5));
        h.runAfterDelay(10, () -> {
            double flat = Math.hypot(s.getX() - k.getX(), s.getZ() - k.getZ());
            DifficultyWiringTests.near(h, RealmSeal.ORBIT_RADIUS, flat, 0.05, "6 out");
            double chest = k.getY() + k.getBbHeight() * RealmSeal.ORBIT_CHEST - s.getBbHeight() / 2;
            DifficultyWiringTests.near(h, chest, s.getY(), 0.05, "at his chest's height");
            k.finale().letSealsGo();
        });
        h.runAfterDelay(12, () -> {
            h.assertTrue(s.isRemoved(), "discarded once he lets it go");
            CoreTests.eq(h, Entity.RemovalReason.DISCARDED, s.getRemovalReason(), "discarded, not killed");
            h.succeed();
        });
    }

    /**
     * The seals' health scales with his group health and his tier's health, from 30 solo at tier I (decision G). His group's
     * factor is pinned with health per player on (0.5): every player his rescale counts adds half, a player of a test
     * beside this one among them if near enough.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SEALS)
    public static void theSealsHealthScalesWithHim(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        DifficultyWiringTests.near(h, 30, k.sealHealth(), 1e-3, "30 at tier I, solo");
        k.setAscensionTier(AscensionTier.III);
        DifficultyWiringTests.near(h, 30 * AscensionTier.III.health(), k.sealHealth(), 1e-3, "tier III's health multiplier");
        DifficultyWiringTests.near(h, 30 * (k.getMaxHealth() / k.healBase()) * k.activeTier().health(), k.sealHealth(), 1e-3, "his group's factor too");
        AscendantKitTests.victim(h, new Vec3(4.5, 2, 8.5));
        AscendantKitTests.victim(h, new Vec3(12.5, 2, 8.5));
        k.retune(BossTuning.legacy().withPerPlayer(0.5)); // rescales at once: the players near him counted
        int n = k.participants().size();
        h.assertTrue(n >= 2, "both players counted: " + n);
        DifficultyWiringTests.near(h, 30 * (1 + 0.5 * (n - 1)) * AscensionTier.III.health(), k.sealHealth(), 1e-3,
                "his group's factor: half again for each player past the first");
        h.succeed();
    }
}
```

`CelestialBoss.isEnemy` and `activeTier()` are public (the codemap; `setAscensionTier` is the B2a hook the rage test uses), as are `participants()` and the test hook `retune`, which rescales at once (`AscendantKitTests.knight` retunes with no health per player, so the first group check alone reads a factor of 1). The Frost Titan stands in for any other boss: made, never added, discarded (`AnimationTests` makes one the same way).

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_seals:'`
Expected: compile errors: `RealmSeal`, `REALM_SEAL`, `sealHealth`, `keepSeal`, `letSealsGo` do not exist.

- [ ] **Step 2: `RealmSeal`**

Create `src/main/java/com/celestialascent/ascendant/finale/RealmSeal.java` (LF):

```java
package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.zenith.Realm;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * A realm seal of the Last Ascension (spec §2.4; decision G): one of four, each a realm's, orbiting its knight while he
 * charges. A living thing with health that players strike in melee (flying) and with projectiles; no AI, no minion
 * (nothing of a minion's list, death or loot), no gravity, no knockback, no effects, never saved, and it shoves no one
 * it passes through. It refuses damage from
 * any boss, boss minion, another seal or an ally of its knight, and his own zones pass it by (his isAlly). He keeps the
 * seals he raised ({@link Finale#keepsSeal}); one he keeps no more, or whose knight is gone or dead, is discarded on its
 * next tick. It deals no damage, so no one-shot cap path is needed (decision L).
 */
public class RealmSeal extends LivingEntity {
    /** Its health at tier I, solo, Standard (decision G); his raise scales it ({@code FirstAscendant.sealHealth}). */
    public static final float BASE_HEALTH = 30f;
    /** Its orbit: ORBIT_RADIUS (flat) round its knight, its middle at ORBIT_CHEST of his height, ORBIT_SPEED degrees a tick. */
    public static final double ORBIT_RADIUS = 6, ORBIT_CHEST = 0.6;
    public static final float ORBIT_SPEED = 3f;

    private static final EntityDataAccessor<Byte> REALM = SynchedEntityData.defineId(RealmSeal.class, EntityDataSerializers.BYTE);
    private @Nullable UUID owner;
    private int index;

    public RealmSeal(EntityType<? extends RealmSeal> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return LivingEntity.createLivingAttributes().add(Attributes.MAX_HEALTH, BASE_HEALTH).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(REALM, (byte) 0);
    }

    /** The seal of realm {@code index} (0 Elements to 3 Void) for {@code knight}, with {@code health} as its maximum and its health. */
    public void setUp(FirstAscendant knight, int index, float health) {
        this.owner = knight.getUUID();
        this.index = index;
        entityData.set(REALM, (byte) index);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        setHealth(health);
    }

    public Realm realm() {
        int i = entityData.get(REALM);
        return Realm.values()[Math.max(0, Math.min(3, i))];
    }

    public @Nullable UUID ownerId() {
        return owner;
    }

    /** Its knight, alive and keeping it, or null. */
    private @Nullable FirstAscendant knight() {
        if (owner == null || !(level() instanceof ServerLevel sl) || !(sl.getEntity(owner) instanceof FirstAscendant k)) return null;
        return k.isAlive() && k.finale().keepsSeal(getUUID()) ? k : null;
    }

    /** Its place on its knight's orbit at its age: a quarter turn from the seal before it. */
    public static Vec3 orbitSpot(Entity knight, int index, int age, double ownHeight) {
        double a = Math.toRadians(age * ORBIT_SPEED + index * 90);
        return knight.position().add(Math.cos(a) * ORBIT_RADIUS, knight.getBbHeight() * ORBIT_CHEST - ownHeight / 2, Math.sin(a) * ORBIT_RADIUS);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || !isAlive()) return;
        FirstAscendant k = knight();
        if (k == null) {
            discard(); // its knight gone, dead, or done with it: no death, nothing dropped
            return;
        }
        Vec3 at = orbitSpot(k, index, tickCount, getBbHeight());
        setPos(at.x, at.y, at.z);
        setDeltaMovement(Vec3.ZERO);
    }

    /**
     * A player's blow or projectile counts; damage from a boss (its knight among them), a boss minion, another seal or an
     * ally of its knight is refused, and so are the ones a seal never meets (a fall, a wall).
     */
    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (level().isClientSide) return false;
        Entity by = src.getEntity();
        if (by instanceof Projectile p && p.getOwner() != null) by = p.getOwner();
        if (by instanceof CelestialBoss || by instanceof BossMinion || by instanceof RealmSeal) return false;
        FirstAscendant k = knight();
        if (k != null && by != null && k.isAlly(by)) return false;
        if (src.is(DamageTypeTags.IS_FALL) || src.is(DamageTypes.IN_WALL)) return false;
        boolean hit = super.hurt(src, amount);
        if (hit && level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.CRIT, getX(), getY() + 0.5, getZ(), 8, 0.3, 0.3, 0.3, 0.1);
        return hit;
    }

    /** It is not knocked away: it keeps its orbit. */
    @Override
    public void knockback(double strength, double x, double z) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    /** It shoves no one it passes through: its orbit runs through players, who keep their footing. */
    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    /** Never saved: a Last Ascension never outlives a reload (an attack in flight ends), so its seals do not either. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    /** A broken seal drops nothing: it has no loot table. */
    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    /** Struck, it rings as amethyst; broken, it shatters as glass. */
    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.GLASS_BREAK;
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

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
    }
}
```

The two NBT overrides only call super (rule 19): a seal is never saved, but a `/data` read stays harmless.

- [ ] **Step 3: Its registration and renderer**

1. `Ascendant.java` (imports `com.celestialascent.ascendant.finale.RealmSeal`):

```java
    /** A realm seal of his Last Ascension (spec §2.4): orbits him as he charges; players break it. Never saved. */
    public static final DeferredHolder<EntityType<?>, EntityType<RealmSeal>> REALM_SEAL = CAReg.ENTITIES.register("realm_seal",
            () -> EntityType.Builder.<RealmSeal>of(RealmSeal::new, MobCategory.MISC).sized(1.0f, 1.0f).fireImmune()
                    .clientTrackingRange(12).updateInterval(1).build("realm_seal"));
```

and in `attributes(...)`: `e.put(REALM_SEAL.get(), RealmSeal.attributes().build());`.

2. Create `src/main/java/com/celestialascent/client/RealmSealRenderer.java` (LF):

```java
package com.celestialascent.client;

import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.zenith.ZenithBlocks;
import com.celestialascent.zenith.ZenithLampBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A realm seal, drawn as its realm's lit gate lamp (the Zenith's own block, ZenithLampBlock), full bright, turning slowly
 * about its middle and tilted, so it reads as a seal of that realm against the night sky; a broken one shrinks away over
 * its death's 20 ticks.
 */
public class RealmSealRenderer extends EntityRenderer<RealmSeal> {
    public RealmSealRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0;
    }

    @Override
    public void render(RealmSeal seal, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int light) {
        BlockState lamp = ZenithBlocks.ZENITH_LAMP.get().defaultBlockState().setValue(ZenithLampBlock.REALM, seal.realm()).setValue(ZenithLampBlock.LIT, true);
        float t = seal.tickCount + partialTick;
        float size = 0.8f * (seal.deathTime > 0 ? Math.max(0f, 1f - (seal.deathTime + partialTick) / 20f) : 1f);
        pose.pushPose();
        pose.translate(0, 0.5, 0);
        pose.mulPose(Axis.YP.rotationDegrees(t * 4f));
        pose.mulPose(Axis.XP.rotationDegrees(25f));
        pose.mulPose(Axis.ZP.rotationDegrees(25f));
        pose.scale(size, size, size);
        pose.translate(-0.5, -0.5, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(lamp, pose, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(seal, entityYaw, partialTick, pose, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(RealmSeal seal) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
```

3. `ContentClient.java`, after the First Ascendant's renderer line: `        e.registerEntityRenderer(com.celestialascent.ascendant.Ascendant.REALM_SEAL.get(), RealmSealRenderer::new);`

- [ ] **Step 4: He keeps his seals**

1. `Finale.java` (imports `java.util.ArrayList`, `java.util.List`, `java.util.UUID` as needed):

```java
    /** The seals he raised and keeps (not saved: the Last Ascension's, which ends at a reload). */
    private final List<UUID> seals = new ArrayList<>();

    public void keepSeal(UUID seal) {
        if (!seals.contains(seal)) seals.add(seal);
    }

    public boolean keepsSeal(UUID seal) {
        return seals.contains(seal);
    }

    /** He keeps no seal any more: each is discarded on its next tick (RealmSeal.tick). */
    public void letSealsGo() {
        seals.clear();
    }

    /** The seals he keeps (a copy). */
    public List<UUID> seals() {
        return List.copyOf(seals);
    }
```

2. `FirstAscendant.java` (import `com.celestialascent.ascendant.finale.RealmSeal`):
   - `isAlly` becomes:

```java
    @Override
    public boolean isAlly(Entity e) {
        return super.isAlly(e) || (e instanceof VoidWraith w && getUUID().equals(w.sovereignId()))
                || (e instanceof RealmSeal s && getUUID().equals(s.ownerId()));
    }
```

     and its javadoc gains: "So are his realm seals: his zones and blasts never strike them."
   - Add:

```java
    /**
     * A realm seal's health now (decision G): {@link RealmSeal#BASE_HEALTH} at tier I, solo, Standard, times his group's
     * health factor (his max health over the max health without the per-player bonus, {@link #healBase()}) and his tier's
     * health multiplier.
     */
    public float sealHealth() {
        double group = healBase() > 0 ? getMaxHealth() / healBase() : 1;
        return (float) (RealmSeal.BASE_HEALTH * group * activeTier().health());
    }
```

   - In `remove(RemovalReason)`, inside its `if` (removed for good), after `Echoes.vanish(this);` add `finale.letSealsGo();`; in `die(...)`, inside `if (!level().isClientSide && !wasDead && dead)`, add `finale.letSealsGo();`.

- [ ] **Step 5: The name**

`LangGen.firstAscendant()`, after the `edge` line: `        add("entity.celestialascent.realm_seal", "Realm Seal");`
`LangGenDe.firstAscendant()`, after its `edge` line: `        de("entity.celestialascent.realm_seal", "Reichssiegel");`
`AscendantTextTests`: on `KEYS`, after `"message.celestialascent.zenith.edge",` add `"entity.celestialascent.realm_seal",`; the count `59` becomes `60`.

- [ ] **Step 6: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_seals:|^b3a_texts:|^b3a_art:|animationsetscomplete|spinningbonesareneverkeyed'`
Expected: `All 15 required tests passed :)` (b3b_seals 3, b3a_texts 3, b3a_art 7, and the two animation checks): the registry-wide loops create the new type (a living thing with its attributes registered) without trouble.

- [ ] **Step 7: Mutation checks**

1. In `RealmSeal.hurt` drop `by instanceof CelestialBoss ||`. Run `^b3b_seals:aSealTakes`. Expected: FAIL (`another boss's blow refused`: his own blow is still refused, as his `isAlly` counts himself). Restore.
2. In `RealmSeal.tick` delete only the `discard();` of the branch for a knight gone (keep its `return;`, so nothing reads the missing knight). Run `^b3b_seals:aSealOrbits`. Expected: FAIL (`discarded once he lets it go`). Restore.
3. In `FirstAscendant.isAlly` drop the seal's clause. Run `^b3b_seals:aSealTakes`. Expected: FAIL (`his ally`). Restore.
4. In `FirstAscendant.sealHealth` drop `* group`. Run `^b3b_seals:theSeals`. Expected: FAIL (`his group's factor: half again for each player past the first`). Restore; rerun: 3 pass.

- [ ] **Step 8: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1869 required tests passed :)`.

- [ ] **Step 9: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: the files of the commit below and nothing else; of the generated files only the two lang files.

- [ ] **Step 10: Encodings check** (header), with `t13`.

- [ ] **Step 11: Commit**

Message file `...\scratchpad\b3b\t13\msg.txt`:

```
B3b Task 13: the realm seals

RealmSeal: a living thing with health (30 at tier I, solo, scaled by
his group's factor and his tier), no AI, no minion, no gravity, no
knockback, no shove, never saved, one per realm, orbiting its knight
6 out at his chest. It takes players' blows and projectiles, refuses
any boss's, minion's, seal's or ally's, and his zones pass it by; a
seal he no longer keeps (or whose knight is gone) is discarded. Drawn
as its realm's lit gate lamp, shrinking as it breaks, named "Realm
Seal" / "Reichssiegel".

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A src/main/java src/generated/resources && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t13/msg.txt`

---

### Task 14: The Last Ascension: the rise, the charge with its seals, the two-wave blast

**Spec:** §2.4 (the Last Ascension: he rises to the zenith, 20 above the central island, and charges for 160 ticks; four realm seals orbit him; at the end a blast hits every player in the arena: the ultimate's limit (3.5 × the typical hit) times the share of seals intact, a push alone with none; afterwards staggered; the one-shot cap), §3.2. **Decisions:** G (rise over 20 ticks, charge 160, `.persists()`, poise locked, an arena-wide warning from `onStart`; seals per Task 13; two waves 12 apart of 38.5 × intact / 4 to a tenth; a blow dealt as ultimate damage; cooldown 900, not before 400 ticks into stage 5), B5 (`poiseLocked`), L (the one-shot cap applies: the damage is his).

`ascendant/finale/LastAscension`. Its windup is the rise and the charge (180 ticks), its impact the first wave, the second 12 ticks later (past vanilla's 10-tick damage immunity), its recovery 30; the framework staggers him when it completes (`CelestialBoss.finishAttack`). It takes no Shadow Echo charge. As it starts he raises four seals (Task 13) and draws a circle of the box's radius (46) round C in gold, standing to the first wave; at the first wave a second, standing to the second. He rises to C + (0, 20, 0) over its first 20 ticks (scripted moves) and holds there; "Break the seals!" / "Brecht die Siegel!" comes as the charge begins. Each wave strikes every enemy inside the arena's box (a throne's; off one, within 46 of his home, 25 below to 72 above it), fliers included, each once a wave: 38.5 × the seals still alive / 4, rounded to a tenth, as ultimate damage (`asUltimate`: Steadfast and the one-shot cap see it); with none alive, no damage, only a push away from him (full for fliers, made safe on the ground). His poise cannot stagger him away while it runs (its windup and active ticks: `poiseLocked`), so a group cannot cut the charge short by damage; the seals are its answer. Its seals go at its end, however it ends, and with him (Task 13).

No ultimate of the ten waits for a weakened player (the planner's note 12): the Last Ascension is paced by its cooldown (900) and the 400 ticks after his ascension (`Finale.ascendedTicks`, from his ascended form's setup: the break's start or his load into stage 5).

The ultimate's tests stand on thrones of their own: a blast over the whole box would reach the players of the tests beside it on the test floor.

**Files:**
- Create: `src/main/java/com/celestialascent/ascendant/finale/LastAscension.java` (LF)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/Finale.java` (LF: `ascendedTicks`)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/FinaleHost.java` (LF: `ultimateHit`)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: registered last of his moves; `poiseLocked`; `ultimateHit`)
- Modify: `src/main/java/com/celestialascent/ascendant/AscendantDamage.java` (LF: `BLAST`, `blast(intact)`, its row)
- Modify: `src/main/java/com/celestialascent/test/AscendantDamageTests.java` (LF: the blast's scaling)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (CRLF: `hint.seals`)
- Modify: `src/main/java/com/celestialascent/test/AscendantTextTests.java` (LF: the key, 61)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (LF: `K_ULT_SEALS` 147, `K_ULT_STAGGER` 148, `K_ULT_CLEANUP` 149, `K_ULT_PUSH` 150)
- Modify: `tools/art/timings/first_ascendant.json` (regenerated), `src/generated/resources/.../en_us.json`, `de_de.json` (runData)
- Test: `src/main/java/com/celestialascent/test/LastAscensionTests.java` (new, LF, batch `b3b_ultimate`, 4 tests)

- [ ] **Step 1: The failing tests**

`TrialTestKit.java`, after `K_BLINK_GIANT = 146;` add:

```java
    /** The Last Ascension on thrones of their own (its blast fills the box): seals and waves, the stagger, its cleanup, the push. */
    static final int K_ULT_SEALS = 147, K_ULT_STAGGER = 148, K_ULT_CLEANUP = 149, K_ULT_PUSH = 150;
```

In `AscendantDamageTests.theFinaleKeepsR1R2R3`, before `List<String> stage5 = new ArrayList<>();` add:

```java
        // The Last Ascension: each of its two waves 38.5 x the seals intact / 4, rounded to a tenth (decision G); the full
        // wave in R1, both within R2 for an ultimate (3.5 m); none at all with no seal left.
        CoreTests.eq(h, List.of(0f, 9.6f, 19.3f, 28.9f, 38.5f),
                List.of(AscendantDamage.blast(0), AscendantDamage.blast(1), AscendantDamage.blast(2), AscendantDamage.blast(3), AscendantDamage.blast(4)),
                "the waves by the seals left");
        h.assertTrue(AscendantDamage.blast(4) <= high && 2 * AscendantDamage.blast(4) <= ultimate, "the full blast: R1 a wave, R2 both");
```

Create `src/main/java/com/celestialascent/test/LastAscensionTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.FinaleMotion;
import com.celestialascent.ascendant.finale.LastAscension;
import com.celestialascent.ascendant.finale.RealmSeal;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The Last Ascension (spec §2.4; decisions G, B5): the rise, the charge, the seals, the blast, the stagger. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class LastAscensionTests {
    static final String ULTIMATE = "b3b_ultimate";
    static final int START = AscendantKitTests.START;
    /**
     * The tick before each wave: forced at START, his attack's tick 0 comes on START + 1, so the waves land on FIRST + 1
     * and SECOND + 1. A warning checked here stands as his next tick deals its wave (AscendantKitTests.standsOnTheHit).
     */
    static final int FIRST = START + LastAscension.WINDUP, SECOND = FIRST + LastAscension.WAVE_GAP;

    /** The seals he keeps now, alive or not. */
    static List<RealmSeal> seals(GameTestHelper h, FirstAscendant k) {
        List<RealmSeal> out = new ArrayList<>();
        for (UUID id : k.finale().seals()) if (h.getLevel().getEntity(id) instanceof RealmSeal s) out.add(s);
        return out;
    }

    /** A sturdy survival player standing at C + (dx, dy, dz) of throne {@code c}, removed when the test ends. */
    static ServerPlayer at(GameTestHelper h, BlockPos c, double dx, double dy, double dz) {
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        p.teleportTo(h.getLevel(), c.getX() + 0.5 + dx, c.getY() + dy, c.getZ() + 0.5 + dz, 0, 0);
        return p;
    }

    /**
     * He rises to the zenith (C + 20) and raises four seals; two broken in the charge, each wave strikes a player on an
     * island and a flier 19.3 (38.5 x 2 / 4, to a tenth): 38.6 in all; a player beyond the box's 46 (in its square's
     * corner, so only the round test leaves it out) nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ULTIMATE, timeoutTicks = 400)
    public static void theBlastScalesWithTheSealsLeft(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_ULT_SEALS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer ground = at(h, c, 3, 0, 19);
        ServerPlayer flier = at(h, c, -10, 12, 0);
        ServerPlayer outside = at(h, c, 40, 10, 40); // 56 flat from C: outside the round box, inside its square
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        AscendantKitTests.target(h, k, ground);
        float[] onGround = TrialArenaMechanicsTests.tracker(h, k, ground);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        float[] onOutside = TrialArenaMechanicsTests.tracker(h, k, outside);
        h.runAfterDelay(START, () -> k.forceAttack(LastAscension.ID, ground));
        h.runAfterDelay(START + LastAscension.RISE + 2, () -> {
            Vec3 zenith = Vec3.atBottomCenterOf(c).add(0, FinaleMotion.ZENITH_HEIGHT, 0);
            h.assertTrue(k.position().distanceTo(zenith) < 0.2, "at the zenith: " + k.position().subtract(Vec3.atLowerCornerOf(c)));
            List<RealmSeal> seals = seals(h, k);
            CoreTests.eq(h, LastAscension.SEALS, seals.size(), "four seals");
            for (RealmSeal s : seals) DifficultyWiringTests.near(h, RealmSeal.ORBIT_RADIUS, Math.hypot(s.getX() - k.getX(), s.getZ() - k.getZ()), 0.1, "orbiting 6 out");
            for (int i = 0; i < 2; i++) {
                seals.get(i).invulnerableTime = 0;
                seals.get(i).hurt(ground.damageSources().playerAttack(ground), 1000f);
            }
        });
        h.runAfterDelay(FIRST, () -> AscendantKitTests.standsOnTheHit(h, ground.position(), FirstAscendant.GOLD, "the arena-wide warning, to the first wave"));
        h.runAfterDelay(FIRST + 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.blast(2), onGround[0], "the first wave, two seals left");
            AscendantKitTests.near(h, AscendantDamage.blast(2), onFlier[0], "the flier too");
        });
        h.runAfterDelay(SECOND, () -> AscendantKitTests.standsOnTheHit(h, ground.position(), FirstAscendant.GOLD, "the warning, to the second wave"));
        h.runAfterDelay(SECOND + 2, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.blast(2), onGround[0], "both waves");
            AscendantKitTests.near(h, 2 * AscendantDamage.blast(2), onFlier[0], "both on the flier");
            AscendantKitTests.near(h, 0, onOutside[0], "nothing beyond the box");
            h.succeed();
        });
    }

    /**
     * His poise cannot stagger the charge away (it stays locked while the ultimate runs); once it completes the framework
     * staggers him (an ultimate's rule), the lock is off, and its four seals are gone with him alive (its end lets them go).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ULTIMATE, timeoutTicks = 400)
    public static void theChargeIsNotStaggeredAndHeIsAfter(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_ULT_STAGGER);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer p = at(h, c, 3, 0, 6);
        AscendantKitTests.target(h, k, p);
        List<RealmSeal> raised = new ArrayList<>();
        h.runAfterDelay(START, () -> k.forceAttack(LastAscension.ID, p));
        h.runAfterDelay(START + 60, () -> {
            h.assertTrue(k.poiseLocked(), "locked while it charges");
            raised.addAll(seals(h, k));
            CoreTests.eq(h, LastAscension.SEALS, raised.size(), "four seals in the charge");
            k.addPoise(0.5f);
        });
        h.runAfterDelay(START + 63, () -> {
            h.assertFalse(k.isStaggered(), "no stagger in the charge");
            CoreTests.eq(h, LastAscension.ID, k.currentAttack() == null ? null : k.currentAttack().id, "the charge goes on");
        });
        int end = START + LastAscension.WINDUP + LastAscension.ACTIVE + LastAscension.RECOVERY;
        h.runAfterDelay(end + 2, () -> {
            h.assertTrue(k.isStaggered(), "staggered once it completed");
            h.assertFalse(k.poiseLocked(), "the lock is off");
            for (RealmSeal s : raised) h.assertTrue(s.isRemoved(), "its seals went at its end (he lives)");
            h.succeed();
        });
    }

    /** Its seals go when it ends, and with him: killed in the charge, every seal is discarded at once, with no death of its own. */
    @GameTest(template = CoreTests.FLOOR, batch = ULTIMATE, timeoutTicks = 300)
    public static void theSealsGoWithHim(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_ULT_CLEANUP);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer p = at(h, c, 3, 0, 6);
        AscendantKitTests.target(h, k, p);
        List<RealmSeal> raised = new ArrayList<>();
        h.runAfterDelay(START, () -> k.forceAttack(LastAscension.ID, p));
        h.runAfterDelay(START + 40, () -> {
            raised.addAll(seals(h, k));
            CoreTests.eq(h, 4, raised.size(), "four seals in the charge");
            k.setHealth(1f);
            k.invulnerableTime = 0;
            k.hurt(p.damageSources().playerAttack(p), 1e6f);
            h.assertTrue(k.isDeadOrDying(), "he fell in the charge");
        });
        h.runAfterDelay(START + 42, () -> {
            for (RealmSeal s : raised) {
                h.assertTrue(s.isRemoved(), "a seal went with him");
                CoreTests.eq(h, Entity.RemovalReason.DISCARDED, s.getRemovalReason(), "discarded, not killed");
            }
            h.succeed();
        });
    }

    /** With every seal broken, each wave deals nothing: it only pushes away from him, a flier in full. */
    @GameTest(template = CoreTests.FLOOR, batch = ULTIMATE, timeoutTicks = 400)
    public static void noSealLeftOnlyPushes(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_ULT_PUSH);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer flier = at(h, c, 0, 14, 8);
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        AscendantKitTests.target(h, k, flier);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        h.runAfterDelay(START, () -> k.forceAttack(LastAscension.ID, flier));
        h.runAfterDelay(START + LastAscension.RISE + 2, () -> {
            for (RealmSeal s : seals(h, k)) {
                s.invulnerableTime = 0;
                s.hurt(flier.damageSources().playerAttack(flier), 1000f);
            }
        });
        h.runAfterDelay(FIRST + 1, () -> {
            AscendantKitTests.near(h, 0, onFlier[0], "no seal left: no damage");
            h.assertTrue(flier.getDeltaMovement().z > LastAscension.PUSH_AIR - 0.05, "pushed away from him (south): " + flier.getDeltaMovement());
            h.succeed();
        });
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_ultimate:|^b3b_moves:'`
Expected: compile errors: `LastAscension`, `AscendantDamage.blast` do not exist.

- [ ] **Step 2: Its services**

1. `Finale.java`: after `private boolean onThrone;` add `private long ascendedSince;`; in `ascend()` add `ascendedSince = host.level().getGameTime();`; add:

```java
    /** Ticks since his ascended form was set up in this life (the break's start, or his load into stage 5); 0 before it. */
    public long ascendedTicks() {
        return applied ? host.level().getGameTime() - ascendedSince : 0;
    }
```

2. `FinaleHost.java`: add `/** Runs {@code r} as his ultimate's damage (CelestialBoss.asUltimate): Steadfast and the one-shot cap see it. */ void ultimateHit(Runnable r);`
3. `FirstAscendant.java` (import `com.celestialascent.ascendant.finale.LastAscension`):

```java
    @Override
    public void ultimateHit(Runnable r) {
        asUltimate(r);
    }

    /** His poise cannot stagger the Last Ascension away while it runs (decision B5): its stagger comes when it completes. */
    @Override
    public boolean poiseLocked() {
        BossAttack a = currentAttack();
        return a != null && a.id.equals(LastAscension.ID) && !inRecovery();
    }
```

   - After `private GiantMoves giantMoves;` add `private LastAscension lastAscension;`; in `registerAttacks` after `giantMoves.registerMoves(attacks);` add:

```java
        lastAscension = new LastAscension(this);
        lastAscension.registerMoves(attacks);
```

- [ ] **Step 3: `LastAscension`**

Create `src/main/java/com/celestialascent/ascendant/finale/LastAscension.java` (LF):

```java
package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.celestialascent.ascendant.KnightMotion.flat;

/**
 * The Last Ascension, his ultimate (spec §2.4; decisions G, B5): he rises to the zenith and charges, four realm seals
 * orbiting him ({@link RealmSeal}), then a blast in two waves over the whole arena, scaled by the seals left intact.
 */
public final class LastAscension extends FinaleMoves {
    public LastAscension(FinaleHost host) {
        super(host);
    }

    public static final String ID = "final_ascension";
    /** He rises over RISE ticks, then charges CHARGE; the waves WAVE_GAP apart from the impact (past the 10-tick immunity). */
    public static final int RISE = 20, CHARGE = 160, WINDUP = RISE + CHARGE, WAVE_GAP = 12, ACTIVE = WAVE_GAP + 2, RECOVERY = 30;
    /** Not before this many ticks of his ascended form; its cooldown. */
    public static final int NOT_BEFORE = 400, COOLDOWN = 900;
    public static final int SEALS = 4;
    /** The push of a wave with no seal left, away from him: a flier PUSH_AIR, a grounded player PUSH_GROUND with LIFT (made safe). */
    public static final double PUSH_AIR = 0.9, PUSH_GROUND = 1.2, LIFT = 0.4;

    /** The running ultimate: his start, the zenith, the arena's middle on its floor and its two waves' circle. */
    private Vec3 riseFrom = Vec3.ZERO, zenith = Vec3.ZERO;
    private Telegraph arena = Telegraph.circle(Vec3.ZERO, 1);

    @Override
    public void registerMoves(List<BossAttack> attacks) {
        // He rises to the zenith and charges, his four seals orbiting him; then a blast over the whole arena, a blow, his
        // ultimate's damage: 3.5 m in two waves with every seal intact, a quarter less for each one broken.
        attacks.add(BossAttack.of(ID).phases(FirstAscendant.ASCENDED, FirstAscendant.ASCENDED)
                .ultimate().persists().range(0, 64).cooldown(COOLDOWN).weight(10).noAnimation()
                .windup(WINDUP).active(ACTIVE).recovery(RECOVERY)
                .when((b, t) -> host.finale().ascendedTicks() >= NOT_BEFORE)
                .onStart((b, t, i) -> {
                    host.freshStrikes();
                    host.finale().startRun(false); // the ultimate takes no Shadow Echo charge
                    runStart = host.level().getGameTime();
                    BlockPos c = host.finale().centre();
                    riseFrom = host.position();
                    zenith = host.finale().motion().clamp(Vec3.atBottomCenterOf(c).add(0, FinaleMotion.ZENITH_HEIGHT, 0));
                    arena = Telegraph.circle(ground(Vec3.atBottomCenterOf(c)), ZenithArena.BOX_RADIUS);
                    host.telegraph(arena, FirstAscendant.GOLD); // standing, filling, to the first wave
                    raiseSeals();
                    host.playSound(SoundEvents.BEACON_POWER_SELECT, 3f, 0.5f);
                })
                .onTick((b, t, i) -> {
                    if (i < RISE) toward(riseFrom.lerp(zenith, Finale.smooth((i + 1) / (double) RISE)));
                    if (i == RISE) host.hint("seals");
                    if (i < WINDUP && i % 10 == 0) chargeFx(i);
                    if (i == WINDUP + WAVE_GAP) wave();
                })
                .onImpact((b, t, i) -> {
                    host.telegraph(arena, FirstAscendant.GOLD, untilHitAt(WINDUP + WAVE_GAP)); // the second wave's
                    wave();
                })
                .onEnd((b, t, i) -> host.finale().letSealsGo()));
    }

    /** Four seals round him, one per realm, each with his seal health ({@code FirstAscendant.sealHealth}), kept by him. */
    private void raiseSeals() {
        if (!(host.level() instanceof ServerLevel sl) || !(host.boss() instanceof FirstAscendant k)) return;
        host.finale().letSealsGo();
        float health = k.sealHealth();
        for (int j = 0; j < SEALS; j++) {
            RealmSeal s = Ascendant.REALM_SEAL.get().create(sl);
            if (s == null) continue;
            s.setUp(k, j, health);
            Vec3 at = RealmSeal.orbitSpot(k, j, 0, s.getBbHeight());
            s.moveTo(at.x, at.y, at.z, 0, 0);
            host.finale().keepSeal(s.getUUID());
            sl.addFreshEntity(s);
        }
    }

    /** His seals still alive (each worth a quarter of the blast). */
    public int sealsIntact() {
        if (!(host.level() instanceof ServerLevel sl)) return 0;
        int n = 0;
        for (UUID id : host.finale().seals()) if (sl.getEntity(id) instanceof RealmSeal s && s.isAlive()) n++;
        return n;
    }

    /**
     * One wave: every enemy in the arena's box (a throne's; off one, within its radius of his home, its depth and height),
     * fliers included, once: {@link AscendantDamage#blast} of the seals alive, his ultimate's damage (a blow); with none
     * alive, no damage, a push away from him (in full for a flier, made safe on the ground).
     */
    private void wave() {
        int intact = sealsIntact();
        float damage = AscendantDamage.blast(intact);
        Set<UUID> pattern = new HashSet<>();
        for (LivingEntity e : inArena()) {
            if (damage > 0) host.ultimateHit(() -> host.hit(e, damage, pattern, false));
            else push(e);
        }
        host.particles(ParticleTypes.FLASH, host.position().add(0, host.boss().getBbHeight() / 2, 0), 1, 0);
        host.particles(ParticleTypes.END_ROD, host.position().add(0, host.boss().getBbHeight() / 2, 0), 60, 6);
        host.playSound(SoundEvents.GENERIC_EXPLODE.value(), 4f, 0.4f);
    }

    /** The enemies of the arena's box. */
    private List<LivingEntity> inArena() {
        BlockPos c = host.finale().centre();
        List<LivingEntity> out = host.boss().enemiesIn(ZenithArena.box(c));
        out.removeIf(e -> !ZenithArena.inside(c, e.position()));
        return out;
    }

    private void push(LivingEntity e) {
        Vec3 away = flat(host.position(), e.position());
        if (FinaleMotion.aloft(e)) e.setDeltaMovement(away.x * PUSH_AIR, Math.max(e.getDeltaMovement().y, 0.1), away.z * PUSH_AIR);
        else e.setDeltaMovement(SafePush.of(e, new Vec3(away.x * PUSH_GROUND, LIFT, away.z * PUSH_GROUND)));
        e.hasImpulse = true;
        e.hurtMarked = true;
    }

    /** The charge's tell: light drawn in to him, louder over its last 20 ticks. */
    private void chargeFx(int i) {
        Vec3 chest = host.position().add(0, host.boss().getBbHeight() * 0.6, 0);
        host.particles(ParticleTypes.END_ROD, chest, 12, 3);
        host.playSound(i >= WINDUP - 20 ? SoundEvents.BEACON_AMBIENT : SoundEvents.AMETHYST_BLOCK_RESONATE, 2f, 0.5f + i / (float) WINDUP);
    }
}
```

`ZenithArena.box(c)` and `inside(c, pos)` serve off a throne too: `centre()` is his home there, so the box is the same size round it. `host.boss().enemiesIn(AABB)` is the framework's public list (alive, no ally: his seals are his allies).

- [ ] **Step 4: Its numbers and its hint**

1. `AscendantDamage.java`: after the grasp's constants add

```java
    /** The Last Ascension's wave with every seal intact (spec §3.2: the ultimate's 3.5 m in two waves). */
    public static final float BLAST = 38.5f;

    /** A wave with {@code intact} seals of four left: 38.5 x intact / 4, rounded to a tenth (decision G); none with none. */
    public static float blast(int intact) {
        int n = Math.max(0, Math.min(4, intact));
        return Math.round(BLAST * n / 4f * 10f) / 10f;
    }
```

   and in `FINALE` after the grasp's row:

```java
            // two waves; each broken seal takes a quarter off (blast); its scaled waves below R1's floor are the reward
            new FinaleAttack("final_ascension", new float[]{BLAST, BLAST}, NONE, 0f, true));
```

   (the grasp's row ends with `,` now: its closing `));` becomes `),`, as in Task 9).

2. `LangGen.firstAscendant()`, after the seal's name: `        add("message.celestialascent.hint.seals", "Break the seals!");`; `LangGenDe`: `        de("message.celestialascent.hint.seals", "Brecht die Siegel!");`; `AscendantTextTests`: `"message.celestialascent.hint.seals",` after `"entity.celestialascent.realm_seal",`, the count `60` → `61`.

- [ ] **Step 5: Timings and the tests**

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`, then `./gradlew runGameTestServer -PtestOnly='^b3b_(ultimate|seals|moves|giants|shadow|beam):|^b3b_hooks:|^b3a_texts:|timingsfilesarecurrent|animationsetscomplete'`
Expected: `All 29 required tests passed :)` (ultimate 4, seals 3, moves 6, giants 5, shadow 3, beam 2, hooks 1, texts 3, and the two checks).

- [ ] **Step 6: Mutation checks**

1. In `FirstAscendant.poiseLocked` return `false`. Run `^b3b_ultimate:theCharge`. Expected: FAIL (`locked while it charges`, then `no stagger in the charge`). Restore.
2. In `LastAscension.wave` use `AscendantDamage.blast(SEALS)`. Run `^b3b_ultimate:theBlast`. Expected: FAIL (`the first wave, two seals left`: 38.5). Restore.
3. In `LastAscension.inArena` drop the `removeIf(... inside ...)`. Run `^b3b_ultimate:theBlast`. Expected: FAIL (`nothing beyond the box`: the player in the square's corner, 56 flat from C, is struck). Restore.
4. In `LastAscension`'s `onEnd` remove `letSealsGo()`. Run `^b3b_ultimate:theCharge`. Expected: FAIL (`its seals went at its end (he lives)`). Restore.
5. Three paths let the seals go at his death (the ultimate's `onEnd`, `FirstAscendant.die`, and the owner check in `RealmSeal.knight()`): remove `letSealsGo()` from `onEnd` and `finale.letSealsGo()` from `FirstAscendant.die`, and in `RealmSeal.knight()` drop `k.isAlive() &&`. Run `^b3b_ultimate:theSeals`. Expected: FAIL (`a seal went with him`). Restore; rerun: 4 pass.

- [ ] **Step 7: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1873 required tests passed :)`.

- [ ] **Step 8: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: the files of the commit below; of the generated files only the lang files.

- [ ] **Step 9: Encodings check** (header), with `t14`.

- [ ] **Step 10: Commit**

Message file `...\scratchpad\b3b\t14\msg.txt`:

```
B3b Task 14: the Last Ascension

His ultimate: he rises to the zenith over 20 ticks and charges 160,
four realm seals orbiting him, an arena-wide warning to each wave; two
waves 12 ticks apart strike everyone in the box, fliers too, 38.5 x
the seals alive / 4 (to a tenth) as ultimate damage, a push alone with
none left. His poise cannot stagger it away (poiseLocked); the
framework staggers him once it completes. Its seals go at its end and
with him. Cooldown 900, not before 400 ticks of his ascended form.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A src/main/java src/generated/resources tools/art/timings/first_ascendant.json && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t14/msg.txt`

---

## Phase G: tiers, rewards, fairness

### Task 15: An unpaid trophy claim released; the finale at tiers III, IV and V

**Spec:** §3.4 (tier III: the finale unchanged; IV: more adds, longer hazards; V: rage below 25 %, which falls in the finale), §3.5. **Decisions:** L (unpaid trophy claims released, `giveLoot` reports whether it handed over; tier III unchanged; tier IV no adds in the finale, a lingering stage-5 hazard through `hazardTicks`; tier V rage; the one-shot cap: a seal deals no damage, the ultimate's damage is his), A (B3a decision 7's loot share at the break gone: the real death pays by the usual rule), BALANCE B3a "Notes for B3b" (an unpaid participant's trophy claim).

`CelestialBoss.giveLoot` returns whether it handed the stack over (always, by default: the ten unchanged). The payout marks a trophy as paid only when it was handed over, so a participant the knight's payout refuses (gone from the arena, dead in his DEATH scene) keeps their trophy claim unspent: `releaseUnpaidTrophies` gives it back at the payout, as it does for a trophy `doMobLoot` withheld.

The tiers in the finale, pinned: at tier III every attack he can draw in stage 5 is a stage-5 one (`drawPhase` answers 4 at 4); at tier IV no echo comes in stage 5 (echoes come only with a realm) and the one lingering stage-5 hazard, the cascade giant's magma patch, lasts 9 s (`hazardTicks`; the beam has no afterglow); tier V's rage is `RageTests`' (Task 5 restored his case at stage index 4). The Last Ascension's damage comes from him, so `OneShotCap` sees it through his own row (Task 14's blast test reads its source as him); a seal deals none.

**Files:**
- Modify: `src/main/java/com/celestialascent/boss/CelestialBoss.java` (CRLF: `giveLoot` returns a boolean; the trophy marked paid only when handed over)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: `giveLoot` answers)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (LF: `K_TROPHY_RELEASE` 151, `K_TIERS_FINALE` 152)
- Test: `src/main/java/com/celestialascent/test/FinaleTierTests.java` (new, LF, batch `b3b_tiers`, 2 tests)

- [ ] **Step 1: The failing tests**

`TrialTestKit.java`, after the `K_ULT_*` line add:

```java
    /** Tiers and rewards: a refused participant's trophy claim; the finale at tiers III and IV. */
    static final int K_TROPHY_RELEASE = 151, K_TIERS_FINALE = 152;
```

Create `src/main/java/com/celestialascent/test/FinaleTierTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Echoes;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** His finale at the Ascension tiers and his payout's trophy claims (spec §3.4, §3.5; decision L). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FinaleTierTests {
    static final String TIERS = "b3b_tiers";

    /**
     * An ascent at tier II, both players' first win there: his death claims a trophy for each. One leaves the arena during
     * his DEATH scene: the payout refuses them (decision H) and gives their claim back, so their next win at tier II
     * pays it; the one who stayed is paid and keeps theirs.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS, timeoutTicks = 500)
    public static void aRefusedParticipantsTrophyClaimIsReleased(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer stays = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer gone = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        for (ServerPlayer p : List.of(stays, gone)) AscensionProgress.set(p, ZenithTestKit.KNIGHT, 1); // tier I won: tier II open
        TrialTestKit.zenithArena(h, TrialTestKit.K_TROPHY_RELEASE);
        TrialRun run = TrialTestKit.zenithRun(h, TrialTestKit.K_TROPHY_RELEASE, altar, AscensionTier.II, TrialTimings.ZENITH_FAST, List.of(), stays, gone);
        boolean[] struck = {false}, claimed = {false};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k != null && !k.isNoAi()) k.setNoAi(true);
            if (struck[0] || k == null || k.tickCount < 1) return;
            struck[0] = true;
            ZenithTestKit.defeat(k, stays, gone);
            claimed[0] = AscensionProgress.hasTrophy(stays, ZenithTestKit.KNIGHT, AscensionTier.II)
                    && AscensionProgress.hasTrophy(gone, ZenithTestKit.KNIGHT, AscensionTier.II);
            gone.teleportTo(level, altar.pos().getX() + 0.5, altar.pos().getY() + 1, altar.pos().getZ() + 0.5, 0, 0);
        });
        h.succeedWhen(() -> {
            h.assertTrue(struck[0] && claimed[0], "his death claimed a tier II trophy for both");
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run is over");
            h.assertTrue(AscensionProgress.hasTrophy(stays, ZenithTestKit.KNIGHT, AscensionTier.II), "the one paid keeps the claim");
            h.assertFalse(AscensionProgress.hasTrophy(gone, ZenithTestKit.KNIGHT, AscensionTier.II), "the one refused has it back, unspent");
        });
    }

    /**
     * Tier III leaves the finale as it is: in stage 5 he draws only his stage-5 moves. At tier IV no echo comes in his
     * ascended form, and the cascade giant's magma patch lasts 9 s (x1.5).
     */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS, timeoutTicks = 150)
    public static void theFinaleAtTiersThreeAndFour(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_TIERS_FINALE);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        k.setAscensionTier(AscensionTier.III);
        for (BossAttack a : k.moveset()) {
            boolean drawn = a.allowedIn(k.phaseFor(a));
            CoreTests.eq(h, a.minPhase() == FirstAscendant.ASCENDED, drawn, a.id + " drawn in stage 5 at tier III");
        }
        k.setAscensionTier(AscensionTier.IV);
        CoreTests.eq(h, 180, k.magmaTicks(), "the magma patch: 9 s at tier IV");
        h.runAfterDelay(100, () -> {
            CoreTests.eq(h, List.of(), Echoes.of(k), "no echo in his ascended form");
            h.succeed();
        });
    }
}
```

`AscendantKitTests.knightOnThrone` holds his realm quiet (no echoes come with a held realm), but in stage 5 no realm is set up at all: the empty list pins that nothing in his ascended form calls one.

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_tiers:'`
Expected: `aRefusedParticipantsTrophyClaimIsReleased` FAILS (`the one refused has it back, unspent`: the claim stays spent); the other test passes (it pins rules already in place: write it down, it is a pin, not new behaviour).

- [ ] **Step 2: `giveLoot` answers**

In `src/main/java/com/celestialascent/boss/CelestialBoss.java`:

1. `giveLoot` (line 3632) becomes:

```java
    protected boolean giveLoot(ServerLevel sl, UUID id, @org.jetbrains.annotations.Nullable ServerPlayer sp, boolean here, ItemStack stack) {
        if (here) giveOwned(sl, sp, stack);
        else hold(dropOwned(sl, id, dropSpot.pos(), stack), dropSpot).lifespan = OWNED_AT_BOSS_LIFESPAN;
        return true;
    }
```

   and its javadoc gains: "Returns whether it handed the stack over (always, here): an override that refuses a recipient answers false, so that recipient's trophy claim is given back ({@link #releaseUnpaidTrophies})."
2. In `dropFromLootTable`, the trophy loop

```java
            for (ItemStack stack : AscensionRewards.forWin(bossId(), paid, ascensionTrophies.contains(id))) {
                if (stack.is(AscensionItems.TROPHY_ITEM.get())) trophiesPaid.add(id); // its claim is kept (releaseUnpaidTrophies)
                giveLoot(sl, id, sp, here, stack);
            }
```

   becomes

```java
            for (ItemStack stack : AscensionRewards.forWin(bossId(), paid, ascensionTrophies.contains(id))) {
                boolean trophy = stack.is(AscensionItems.TROPHY_ITEM.get());
                // Its claim is kept only when the trophy was handed over; a refused one is given back (releaseUnpaidTrophies).
                if (giveLoot(sl, id, sp, here, stack) && trophy) trophiesPaid.add(id);
            }
```

3. In `releaseUnpaidTrophies`' javadoc, the second item's "for every claim it dropped no trophy for ({@link #trophiesPaid})" gains ", or handed none over (a recipient {@link #giveLoot} refused: the First Ascendant's payout to one gone from his arena)".

In `src/main/java/com/celestialascent/ascendant/FirstAscendant.java`, `giveLoot` becomes:

```java
    @Override
    protected boolean giveLoot(ServerLevel sl, UUID id, @Nullable ServerPlayer sp, boolean here, ItemStack stack) {
        if (runId == null) return super.giveLoot(sl, id, sp, here, stack);
        TrialRun run = TrialRuns.get(sl.getServer()).byId(runId);
        if (run == null || sp == null || !sp.isAlive() || !run.isActive(id) || !sp.level().dimension().equals(run.arena().level())
                || !run.arena().inside(sp.position())) {
            return false; // refused (decision H): their trophy claim is given back by the payout
        }
        TrialRewards.giveOrOwe(sp, stack);
        return true;
    }
```

and its javadoc gains: "It answers whether it handed the stack over: a refused participant's trophy claim is given back (CelestialBoss.releaseUnpaidTrophies), not spent for nothing."

Check: `grep -rn "void giveLoot(" src/main/java` finds nothing (no other override).

- [ ] **Step 3: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_tiers:|^b3a_flow:|^b3a_e2e:'`
Expected: `All 14 required tests passed :)` (b3b_tiers 2, b3a_flow 7, b3a_e2e 5). The ten bosses' payouts (B2a's batches) run in the full suite of Step 5.

- [ ] **Step 4: Mutation check**

In `dropFromLootTable` mark the trophy before handing it over again (`if (trophy) trophiesPaid.add(id); giveLoot(...)`). Run `^b3b_tiers:aRefused`. Expected: FAIL (`the one refused has it back, unspent`). Restore; rerun: passes.

- [ ] **Step 5: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1875 required tests passed :)`.

- [ ] **Step 6: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly ` M src/main/java/com/celestialascent/ascendant/FirstAscendant.java`, ` M src/main/java/com/celestialascent/boss/CelestialBoss.java`, `?? src/main/java/com/celestialascent/test/FinaleTierTests.java`, ` M src/main/java/com/celestialascent/test/TrialTestKit.java`.

- [ ] **Step 7: Encodings check** (header), with `t15`.

- [ ] **Step 8: Commit**

Message file `...\scratchpad\b3b\t15\msg.txt`:

```
B3b Task 15: an unpaid trophy claim released; the finale's tiers

CelestialBoss.giveLoot answers whether it handed the stack over
(always, for the ten); the payout marks a trophy paid only then, so a
participant the knight's payout refuses (gone from the arena) has the
claim given back, unspent. Pinned: tier III leaves the finale as it
is, tier IV brings no echo into it and stretches the magma patch.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/test/FinaleTierTests.java src/main/java/com/celestialascent/test/TrialTestKit.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t15/msg.txt`


## Phase H: his ascended look and clips

Four art tasks, split as B3a's were. Task 16 teaches Java and the toolkit his ascended look (the plates go, the wings and the halo grow, the halo spins, the riposte's glow) and changes the model for it; Task 17 adds his fifth look (`idle_p5`, `walk_p5`), the break's clip `phase5` and the death in the air; Tasks 18 and 19 give the nine stage-5 attacks their clips and drop their `noAnimation()`. Every task ends with the E4h proof: every other boss's, minion's and titan's assets byte-identical (`tools/e4h_hash.py`, `tools/regen_all.sh` in the scratch folder, made in Task 2).

The keyframes and the cube geometry below are a working baseline: the implementer may refine them (better poses, more detail) as long as every bone name, every clip name and length, and every check stays as written. Run every Python command with the repo's Python (numpy, Pillow, scipy), from the folder named.

**The art was dry-run (coordinator's answer A7).** The plan reviewer applied Task 2's toolkit and Tasks 16 to 19 in order to a sandbox copy of `99a9f86d` (the plan's code copied out by line, his timings written by hand as `BossTimings` would export them) and ran, after each task, his build (`--preview`), `bosses/validate.py`, the animkit unit tests, every boss's, minion's and titan's regeneration with the E4h hash diff, and `titans/validate.py`. The keys, IK targets, `CUT_POPS` entries, pop lists and build summaries in Tasks 17 to 19 are the values that passed there: `0 errors, 0 warnings`, `Ran 70 tests ... OK`, 14 of 14 regenerations, and after every task only his files differ. Tasks 16 to 19 go to the strongest implementer with a generous budget. A refinement is still welcome, but the checks stay the contract: a pose the checks refuse is fixed in its keys, and a cut seam they refuse after a refinement goes into `CUT_POPS` from what the export reports (B3a's rule), its pop list and the summary's numbers then following the build.

### Task 16: His ascended look in Java and the model, the toolkit's fifth stage, the riposte's glow

**Spec:** §2.3 (wings and a halo in the four realms' colours grow in; his armour shatters), §4.3 (growing parts of the same model). **Decisions:** H (plates toggled, wings and halo grown in stage 5 keyed to the break, the halo spins, the texture for them; the toolkit learns stage 5; E4h proof), I (final review M2: the riposte's tell on the blade, the chest dust goes). **Coordinator's answers:** A2 (the riposte's glow, below), A3 (his 21 attacks: the knight's 12 and his ascended form's 9, in the validator's list of Step 6), A7 (this task and Tasks 17 to 19 go to the strongest implementer with a generous budget; the art was dry-run in a sandbox, see above: this task's model, toolkit and E4h steps passed there as written).

**Adapted (planner's note Q2; coordinator's answer A2, accepted):** `boneTint` multiplies a colour into the texture, so a white tint draws the blade exactly as without one: it cannot make it glow. The riposte's tell is a toggled bone instead, `blade_glow` (a sheath of white light a little over the blade, every texel lit, the blade's child), shown while a reserved `BLADE_ELEMENT` value says the window is open. The reserved value is the decision's and stays the sync; `bladeElement()` reads it as no element, so `boneTint` reports no element for the blade (and none for `blade_glow`): no colour over the glow.

**The full-bright path (A2's condition), one the code already has:** `BossRenderer`'s constructor adds GeckoLib's `AutoGlowingGeoLayer` for every boss (`J/client/BossRenderer.java:40`). GeckoLib 4.9.3's layer re-renders the model with the texture's `_glowmask` (`AutoGlowingTexture.getEmissiveResource`) through its emissive render type (`AutoGlowingTexture.getRenderType`: vanilla's `rendertype_entity_translucent_emissive` shader, which samples no light map; the layer passes packed light `15728640`, `AutoGlowingGeoLayer.render`), so every glow-masked texel draws full bright in the dark as in the day, as his visor, fuller and filigree already do. `first_ascendant_mats.blade_glow` returns its sheath as glow (`inside`: every texel it draws), so the whole sheath goes into `first_ascendant_glowmask.png`; Step 7 checks that every visible texel of the two `blade_glow` cubes is glow-masked. `BossRenderer.preRender` sets each toggled bone's visibility on every pass, the glow layer's re-render included, so the sheath is hidden in both passes outside its window. No new framework hook is needed (A2's fallback, a per-bone full-bright hook, is not taken).

**Hidden everywhere but the riposte's tell (A2):** `boneShown(BLADE_GLOW)` is 1 only while `riposteGlows()`, that is while `riposteOpen` is synced (`syncBlade`, every AI step). The riposte runs only in his realms (`riposte_stance`: `phases(0, 3)`), and its `onEnd` closes the window when a stagger or a scene cuts it short (the break included): no glow in stages 1 to 4 outside the window, none in the break, none in stage 5. The tests pin it: `gemsShowOnlyTheirRealm` (every stage, no riposte: hidden), `hisLookFollowsHisBreak` (every tick of the break and stage 5 after it: hidden), `theRiposteLightsHisBlade` (the windup: hidden; the window: shown, no colour; after it: hidden).

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: `PLATES`, `BLADE_GLOW`, `TOGGLED`, `boneShown`, `formShown`, `breakProgress`, `spinningBones`, `HALO_SPIN`, `RIPOSTE_GLOW`, `riposteGlows`, `syncBlade`, the riposte's dust removed)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/Finale.java` (LF: `eased`)
- Modify: `src/main/java/com/celestialascent/boss/BossTimings.java` (CRLF: `lookStages`, written only where it is not 3)
- Modify: `tools/art/animkit/timings.py`, `tools/art/animkit/contract.py`, `tools/art/animkit/clip.py`, `tools/art/animkit/test_attacks.py`, `tools/art/bosses/validate.py` (all CRLF)
- Modify: `tools/art/bosses/first_ascendant.py`, `tools/art/bosses/first_ascendant_mats.py`, `tools/art/bosses/first_ascendant_anims.py` (LF; the anims only in `seams`: a combo link that plays no clip has no seam)
- Regenerated: `src/main/resources/assets/celestialascent/geo/entity/first_ascendant.geo.json`, `.../textures/entity/first_ascendant.png`, `.../textures/entity/first_ascendant_glowmask.png`, `tools/art/bosses/preview/first_ascendant_rest.png`, `tools/art/bosses/preview/first_ascendant_pose_idle.png`, new `tools/art/bosses/preview/first_ascendant_ascended.png`, `tools/art/timings/first_ascendant.json` (`lookStages`)
- Modify (test, LF): `src/main/java/com/celestialascent/test/AscendantLookTests.java` (`modelCarriesHisBonesAndTexture`, `gemsShowOnlyTheirRealm`)
- Test: `src/main/java/com/celestialascent/test/AscendedLookTests.java` (new, LF, batch `b3b_art`, 4 tests)

- [ ] **Step 1: The "before" hashes and the toolkit's state**

Run (before any edit): `mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t16 && python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/e4h_hash.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t16/before.sha`
Expected: `<n> files` (Task 2's count; the timings folder changed only inside his file since).

Run, from `tools/art/bosses`: `python -B validate.py 2>&1 | tail -5`
Expected: it fails for him, in one of two ways (both are what Step 6 fixes): errors naming `idle_p5`, `walk_p5` and `phase5` (since Task 8 his stage-5 attacks, which play no clip yet, make `contract.stages` count a fifth stage from the attacks, while his looks still have four), or a traceback ending in `KeyError: None` from `first_ascendant_anims.seams` (his combo `ascended_onslaught`, whose links play no clip yet, read as a seam).

- [ ] **Step 2: The failing GameTests**

In `AscendantLookTests.java`, in `modelCarriesHisBonesAndTexture`, after `want.addAll(FirstAscendant.B3B_BONES);` add:

```java
        want.addAll(FirstAscendant.PLATES);
        want.add(FirstAscendant.BLADE_GLOW);
```

and replace the whole test `gemsShowOnlyTheirRealm` (its javadoc too) by:

```java
    /**
     * The gem of a realm shows only in that realm's phase (none in stage 5); his plates show in the four realms and are
     * gone in stage 5, B3b's wings and halo show only there (the break between them: AscendedLookTests); the riposte's
     * glow only in its window.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void gemsShowOnlyTheirRealm(GameTestHelper h) {
        for (int p = 0; p <= FirstAscendant.ASCENDED; p++) {
            FirstAscendant k = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), p, AscensionTier.I);
            h.assertTrue(k.toggledBones().containsAll(FirstAscendant.GEMS) && k.toggledBones().containsAll(FirstAscendant.B3B_BONES)
                    && k.toggledBones().containsAll(FirstAscendant.PLATES) && k.toggledBones().contains(FirstAscendant.BLADE_GLOW),
                    "the gems, his plates, B3b's bones and the riposte's glow are toggled");
            boolean ascended = p == FirstAscendant.ASCENDED;
            for (int g = 0; g < FirstAscendant.GEMS.size(); g++) {
                CoreTests.eq(h, g == p ? 1f : 0f, k.boneShown(FirstAscendant.GEMS.get(g), 0f), FirstAscendant.GEMS.get(g) + " in phase " + p);
            }
            for (String b : FirstAscendant.PLATES) CoreTests.eq(h, ascended ? 0f : 1f, k.boneShown(b, 0f), b + " in phase " + p);
            for (String b : FirstAscendant.B3B_BONES) CoreTests.eq(h, ascended ? 1f : 0f, k.boneShown(b, 0f), b + " in phase " + p);
            CoreTests.eq(h, 0f, k.boneShown(FirstAscendant.BLADE_GLOW, 0f), "no riposte, no glow, in phase " + p);
            k.discard();
        }
        h.succeed();
    }
```

Create `src/main/java/com/celestialascent/test/AscendedLookTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.Finale;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.google.gson.JsonObject;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** His ascended look (spec §2.3, §4.3; decisions H, I): the plates go, the wings and the halo grow, the riposte's glow. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendedLookTests {
    static final String ART = "b3b_art";

    /**
     * The look by the break's progress (cinematic ticks; -1 before it, 140 after): the plates whole to 10, half gone at 25,
     * gone at 40; the wings and the halo nothing to 40, half grown at 70 (as his scale), whole at 100. The halo spins about
     * its own z (its plane faces front), slowly; nothing else of his spins.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void formShownFollowsTheBreak(GameTestHelper h) {
        String plate = FirstAscendant.PLATES.get(0), wing = FirstAscendant.B3B_BONES.get(0);
        double[] at = {-1, 0, Finale.PLATES_FROM, 25, Finale.PLATES_TO, 70, Finale.GROW_TO, FirstAscendant.BREAK_TICKS};
        float[] plates = {1, 1, 1, 0.5f, 0, 0, 0, 0};
        float[] wings = {0, 0, 0, 0, 0, 0.5f, 1, 1};
        for (int i = 0; i < at.length; i++) {
            DifficultyWiringTests.near(h, plates[i], FirstAscendant.formShown(plate, at[i]), 1e-6, "the plates at " + at[i]);
            DifficultyWiringTests.near(h, wings[i], FirstAscendant.formShown(wing, at[i]), 1e-6, "the wings at " + at[i]);
            for (String b : FirstAscendant.PLATES) CoreTests.eq(h, FirstAscendant.formShown(plate, at[i]), FirstAscendant.formShown(b, at[i]), b);
            for (String b : FirstAscendant.B3B_BONES) CoreTests.eq(h, FirstAscendant.formShown(wing, at[i]), FirstAscendant.formShown(b, at[i]), b);
        }
        FirstAscendant k = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), 0, AscensionTier.I);
        List<CelestialBoss.SpinningBone> spins = k.spinningBones();
        k.discard();
        CoreTests.eq(h, 1, spins.size(), "one spinning bone");
        CoreTests.eq(h, "b3b_halo", spins.get(0).bone(), "the halo");
        CoreTests.eq(h, Direction.Axis.Z, spins.get(0).axis(), "about its own z: it turns in its plane");
        h.assertTrue(spins.get(0).degreesPerTick() > 0 && spins.get(0).degreesPerTick() <= 2, "slowly: " + spins.get(0).degreesPerTick());
        h.succeed();
    }

    /**
     * His real break off a throne: on every tick of its scene the look follows its progress (the scene's own tick at the
     * cinematic 140), the wings as far grown as he is halfway through his growth; after it his plates are gone, the wings
     * and the halo whole, no gem lit. The riposte's glow stays hidden throughout: it shows only in the riposte's window.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART, timeoutTicks = 260)
    public static void hisLookFollowsHisBreak(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, FirstAscendant.VOID);
        boolean[] seen = new boolean[3];
        h.runAfterDelay(3, () -> k.setHealth(k.getMaxHealth() * 0.39f));
        h.onEachTick(() -> {
            long t = BreakTests.breakTick(k);
            if (t < 0) return;
            double p = k.breakProgress(0f);
            DifficultyWiringTests.near(h, t, p, 1e-6, "cinematic: the progress is the scene's tick");
            for (String b : FirstAscendant.PLATES) CoreTests.eq(h, FirstAscendant.formShown(b, p), k.boneShown(b, 0f), b + " at " + t);
            for (String b : FirstAscendant.B3B_BONES) CoreTests.eq(h, FirstAscendant.formShown(b, p), k.boneShown(b, 0f), b + " at " + t);
            CoreTests.eq(h, 0f, k.boneShown(FirstAscendant.BLADE_GLOW, 0f), "no riposte glow in the break, at " + t);
            if (t == 0) {
                seen[0] = true;
                CoreTests.eq(h, 1f, k.boneShown("plate_chest", 0f), "his plates whole as it begins");
            } else if (t == (Finale.GROW_FROM + Finale.GROW_TO) / 2) {
                seen[1] = true;
                DifficultyWiringTests.near(h, 1 + (FirstAscendant.GIANT_SCALE - 1) * k.boneShown("b3b_halo", 0f), k.formScale(), 1e-3,
                        "the wings and the halo grow with him");
            } else if (t == Finale.GROW_TO) {
                seen[2] = true;
                CoreTests.eq(h, 1f, k.boneShown("b3b_wing_left", 0f), "whole at 100");
            }
        });
        h.runAfterDelay(3 + 2 + 140 + 10, () -> {
            for (int i = 0; i < seen.length; i++) h.assertTrue(seen[i], "beat " + i + " seen");
            h.assertFalse(k.inScene(), "the break over");
            CoreTests.eq(h, (double) FirstAscendant.BREAK_TICKS, k.breakProgress(0f), "after it: the whole break");
            for (String b : FirstAscendant.PLATES) CoreTests.eq(h, 0f, k.boneShown(b, 0f), b + " gone in stage 5");
            for (String b : FirstAscendant.B3B_BONES) CoreTests.eq(h, 1f, k.boneShown(b, 0f), b + " whole in stage 5");
            for (String g : FirstAscendant.GEMS) CoreTests.eq(h, 0f, k.boneShown(g, 0f), g + " dark in stage 5");
            CoreTests.eq(h, 0f, k.boneShown(FirstAscendant.BLADE_GLOW, 0f), "no riposte glow in stage 5");
            h.succeed();
        });
    }

    /**
     * The riposte's tell (final review M2): from its window's first tick to its close his blade glows white (the glow
     * bone shown, the synced blade reading no element, so no colour over it), never in the windup, gone after; in the
     * Elements realm the element's colour comes back.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ART, timeoutTicks = 200)
    public static void theRiposteLightsHisBlade(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        ServerPlayer a = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        AscendantKitTests.target(h, k, a);
        int start = AscendantKitTests.START;
        h.runAfterDelay(start, () -> {
            h.assertFalse(k.riposteGlows(), "no glow before the stance");
            h.assertTrue(k.bladeElement() != null, "the Elements realm colours his blade");
            k.forceAttack("riposte_stance", a);
        });
        h.runAfterDelay(start + FirstAscendant.RIPOSTE_WINDUP - 2, () -> {
            h.assertFalse(k.riposteGlows(), "not in the windup");
            CoreTests.eq(h, 0f, k.boneShown(FirstAscendant.BLADE_GLOW, 0f), "the glow hidden in the windup");
        });
        h.runAfterDelay(start + FirstAscendant.RIPOSTE_WINDUP + 2, () -> {
            h.assertTrue(k.riposteOpen() && k.riposteGlows(), "the window open: his blade glows");
            CoreTests.eq(h, 1f, k.boneShown(FirstAscendant.BLADE_GLOW, 0f), "the glow shown");
            h.assertTrue(k.bladeElement() == null, "no element while it glows");
            CoreTests.eq(h, -1, k.boneTint(FirstAscendant.BLADE), "no colour over the glow");
            CoreTests.eq(h, -1, k.boneTint(FirstAscendant.BLADE_GLOW), "none on the glow itself");
        });
        h.runAfterDelay(start + FirstAscendant.RIPOSTE_WINDUP + FirstAscendant.RIPOSTE_WINDOW + 3, () -> {
            h.assertFalse(k.riposteOpen() || k.riposteGlows(), "the window closed: the glow gone");
            CoreTests.eq(h, 0f, k.boneShown(FirstAscendant.BLADE_GLOW, 0f), "the glow hidden");
            h.assertTrue(k.bladeElement() != null, "the element's colour back");
            h.succeed();
        });
    }

    /** His timings say how many looks he has (lookStages); the ten have three and write nothing, so their files stay. */
    @GameTest(template = CoreTests.FLOOR, batch = ART)
    public static void onlyHisTimingsCarryLookStages(GameTestHelper h) {
        int ten = 0;
        for (String id : BossReference.BOSSES) {
            CelestialBoss b = (CelestialBoss) AscendantKitTests.type(id).create(h.getLevel());
            JsonObject t = BossTimings.of(b);
            int looks = b.lookStages();
            b.discard();
            if (id.equals("first_ascendant")) {
                h.assertTrue(t.has("lookStages") && t.get("lookStages").getAsInt() == looks, "his timings: his " + looks + " looks, " + t.get("lookStages"));
            } else {
                h.assertFalse(t.has("lookStages"), id + ": three looks, nothing written");
                CoreTests.eq(h, 3, looks, id + ": three looks");
                ten++;
            }
        }
        CoreTests.eq(h, 10, ten, "the ten");
        h.succeed();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_art:|^b3a_art:'`
Expected: compile errors: `FirstAscendant.PLATES`, `BLADE_GLOW`, `formShown`, `breakProgress`, `riposteGlows` do not exist.

- [ ] **Step 3: `Finale.eased`**

In `src/main/java/com/celestialascent/ascendant/finale/Finale.java`, after the method `smooth` add:

```java

    /**
     * {@link #smooth} over a beat of the break, in cinematic ticks: 0 up to {@code from}, 1 from {@code to} on, eased
     * between. His look reads it (FirstAscendant.formShown) on the beats his growth uses.
     */
    public static double eased(double tick, int from, int to) {
        return smooth((tick - from) / (to - from));
    }
```

- [ ] **Step 4: His look in Java**

In `src/main/java/com/celestialascent/ascendant/FirstAscendant.java`:

1. Replace the block from `    /** The bones B3b grows, its wings and its halo: in the model now, never shown in B3a (decision E11). */` to the end of `boneShown` (the `TOGGLED` field, `toggledBones()` and `boneShown` included) by:

```java
    /** The bones B3b grows, its wings and its halo: shown in stage 5, grown in over his break ({@link #formShown}). */
    public static final List<String> B3B_BONES = List.of("b3b_wing_right", "b3b_wing_left", "b3b_halo");
    /** His plates, which his break shatters: shown in his four realms, shrinking away over the break, gone in stage 5. */
    public static final List<String> PLATES = List.of("plate_chest", "plate_back", "right_pauldron", "left_pauldron",
            "right_tasset", "left_tasset");
    /**
     * The riposte's tell (final review M2): a sheath of white light over his blade, a child of {@link #BLADE}, shown only
     * while his riposte window is open ({@link #riposteGlows}).
     */
    public static final String BLADE_GLOW = "blade_glow";
    private static final List<String> TOGGLED = Stream.of(GEMS, PLATES, B3B_BONES, List.of(BLADE_GLOW)).flatMap(List::stream).toList();
    /** How fast his halo turns in its plane, degrees per tick: a turn in 12 seconds. */
    public static final float HALO_SPIN = 1.5f;

    /** His look is bone visibility (BossRenderer's toggled bones): the gems, his plates, B3b's parts, the riposte's glow. */
    @Override
    public List<String> toggledBones() {
        return TOGGLED;
    }

    /**
     * A gem in its realm's phase: shown, else hidden (stage 5 lights none). His plates, wings and halo by his break's
     * progress ({@link #formShown}, {@link #breakProgress}); the riposte's glow while its window is open. From synced
     * state only, so every client draws what the server's beats do.
     */
    @Override
    public float boneShown(String bone, float partialTick) {
        int gem = GEMS.indexOf(bone);
        if (gem >= 0) return gem == phase() ? 1f : 0f;
        if (BLADE_GLOW.equals(bone)) return riposteGlows() ? 1f : 0f;
        return formShown(bone, breakProgress(partialTick));
    }

    /**
     * How far one of his plates (else his wings and halo) shows at {@code progress} cinematic ticks into his break
     * ({@link #breakProgress}: -1 before it, {@link #BREAK_TICKS} after): the plates whole until the plates' beat
     * (Finale.PLATES_FROM, when their shards fly), gone by its end (PLATES_TO); the wings and the halo from nothing at the
     * growth's start (GROW_FROM) to whole at its end (GROW_TO), eased as his scale grows.
     */
    public static float formShown(String bone, double progress) {
        if (PLATES.contains(bone)) return (float) (1 - Finale.eased(progress, Finale.PLATES_FROM, Finale.PLATES_TO));
        return (float) Finale.eased(progress, Finale.GROW_FROM, Finale.GROW_TO);
    }

    /**
     * Where his break stands, in cinematic ticks: -1 before stage 5; in the break's scene its time, scaled to the
     * cinematic {@link #BREAK_TICKS} (a plain 60-tick scene runs it 7/3 as fast); after it (or dying in stage 5)
     * {@link #BREAK_TICKS}. From the synced stage, scene, start and length (the client's game time follows the server's).
     */
    public double breakProgress(float partialTick) {
        if (phase() < ASCENDED) return -1;
        int length = sceneLength();
        if (!inTransition() || length <= 0) return BREAK_TICKS;
        double t = level().getGameTime() - sceneStart() + partialTick;
        return Mth.clamp(t * BREAK_TICKS / length, 0, BREAK_TICKS);
    }

    /** His halo turns slowly in its own plane (about its z: the plane faces front); no clip keys it. */
    @Override
    public List<SpinningBone> spinningBones() {
        return List.of(new SpinningBone("b3b_halo", HALO_SPIN, net.minecraft.core.Direction.Axis.Z));
    }
```

(`Stream` is imported; `finale.Finale` is imported since Task 4; `SpinningBone` is `CelestialBoss.SpinningBone`, visible in the subclass by its simple name.)

2. After the field `private static final EntityDataAccessor<Byte> BLADE_ELEMENT = ...;` add:

```java
    /**
     * The value of {@link #BLADE_ELEMENT} kept for the riposte's window (one past the elements): his blade glows
     * ({@link #BLADE_GLOW}) and carries no element's colour over it.
     */
    private static final byte RIPOSTE_GLOW = (byte) Element.values().length;
```

3. After the method `bladeElement()` add:

```java
    /** His riposte window is open, as his clients see it: his blade glows white ({@link #BLADE_GLOW}). */
    public boolean riposteGlows() {
        return entityData.get(BLADE_ELEMENT) == RIPOSTE_GLOW;
    }
```

4. Replace the body of `syncBlade()`:

```java
    private void syncBlade() {
        Element e = element();
        setBladeElement(e == null ? -1 : (byte) e.ordinal());
    }
```

by

```java
    private void syncBlade() {
        Element e = element();
        setBladeElement(riposteOpen ? RIPOSTE_GLOW : e == null ? -1 : (byte) e.ordinal());
    }
```

and in the javadoc of `BLADE_ELEMENT` replace `its ordinal, -1 for none.` by `its ordinal, -1 for none, {@link #RIPOSTE_GLOW} while his riposte window is open.`

5. In `riposte_stance`'s `onTick` delete the line `                    if (riposteOpen) dust(position().add(0, 2.2, 0), 0xFFFFFF, 3, 0.2);` (the blade's glow is the tell now).

6. In the javadoc of `lookStages()` nothing changes yet (it stays 4 until Task 17).

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_art:|^b3a_art:'`
Expected: `formShownFollowsTheBreak`, `hisLookFollowsHisBreak`, `theRiposteLightsHisBlade` and `gemsShowOnlyTheirRealm` pass; `onlyHisTimingsCarryLookStages` FAILS (`his timings: his 4 looks, null`); `modelCarriesHisBonesAndTexture` FAILS (`bones his model lacks: expected [] but was [blade_glow]`).

- [ ] **Step 5: The timings write `lookStages`**

In `src/main/java/com/celestialascent/boss/BossTimings.java`, after `        o.addProperty("fullAnimationSet", boss.fullAnimationSet());` add:

```java
        // A boss whose looks have other than three stages (CelestialBoss.lookStages: the First Ascendant's realms and his
        // ascended form) writes how many; every other boss writes nothing here, so its file stays as it was.
        if (boss.lookStages() != 3) o.addProperty("lookStages", boss.lookStages());
```

and in the class javadoc's list, after `the stages it runs in (1 to the boss's last stage: 3, the First Ascendant's 5), its clip;` add ` how many looks the boss has where they are not three ({@code lookStages});`.

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'` then `git diff --stat tools/art/timings`
Expected: only `tools/art/timings/first_ascendant.json` changes (one line, `"lookStages": 4`).

- [ ] **Step 6: The toolkit's fifth stage**

In `tools/art/animkit/test_attacks.py` (CRLF), in class `StageCount`, after `test_a_stage_change_of_its_own_length` add:

```python
    def test_look_stages_from_the_timings(self):
        """``lookStages`` (CelestialBoss.lookStages, written only where it is not 3: the First Ascendant's) sets the stage
        count, so a stage-5 attack of a boss whose looks still have four asks for no "phase5"; raised to 5, phase5 has the
        break's own length (``transitionByStage``), idle_p5 is stage 5's base pose and phase5 a scene (the head free).
        Without ``lookStages`` the last stage an attack runs in counts, as before."""
        t = _four_stages()
        gale = {"id": "gale", "clip": None, "windup": 8, "active": 4, "recovery": 8, "duration": 20, "impact": 8,
                "stages": [5], "ultimate": False, "chainSkipsWindup": False}
        five = dict(t.data, attacks=t.data["attacks"] + [gale],
                    scenes=dict(t.data["scenes"], transitionByStage={"5": {"cinematic": 140, "plain": 60}}))
        t4 = timings.Timings(dict(five, lookStages=4))
        self.assertEqual(contract.stages(t4), 4)
        self.assertNotIn("phase5", contract.expected_lengths(t4))
        t5 = timings.Timings(dict(five, lookStages=5))
        self.assertEqual(contract.stages(t5), 5)
        self.assertEqual(contract.expected_lengths(t5)["phase5"], 7.0)
        self.assertEqual(contract.stages(timings.Timings(five)), 5)
        self.assertEqual(contract.STAGE_IDLE[5], "idle_p5")
        self.assertIn("phase5", Clip.HEAD_FREE)
```

and in the module docstring's first paragraph replace its end. At `99a9f86d` the paragraph ends on these two lines (a line break after `only`), and Task 2 added ` and a stage change of its own length (``transitionByStage``)` before its final `.`:

```
``export_anims`` run the check before writing and write the marker; and ``contract.stages`` counts a fourth stage only
where an attack runs in it, its stage change and its idle's base pose with it and a stage change of its own length (``transitionByStage``).
```

Replace the words from `counts a fourth stage only` to the paragraph's final `.` (match across the line break, Task 2's words included, however Task 2 wrapped them) by these, wrapped at the file's width (120):

```
counts the stages a boss's timings give (``lookStages``), else a fourth only where an attack runs in it, its stage
changes and its idles' base poses with them, and a stage change of its own length (``transitionByStage``).
```

Task 2's words stay: only the count's rule changes.

Run, from `tools/art`: `python -B -m unittest animkit.test_attacks animkit.test_euler animkit.test_played animkit.test_rig`
Expected: `Ran 70 tests`, FAILED (errors=1 or failures=1: `test_look_stages_from_the_timings`, `Timings` has no `look_stages` / `4 != 5` / `KeyError: 5`).

In `tools/art/animkit/timings.py` (CRLF), in `Timings.__init__`, after `        self.converted = data["fullAnimationSet"]` add:

```python
        # How many looks the boss has (CelestialBoss.lookStages), where its timings say (only where it is not 3), else None.
        self.look_stages = data.get("lookStages")
```

In `tools/art/animkit/contract.py` (CRLF):

1. `STAGE_IDLE = {1: "idle", 2: "idle_p2", 3: "idle_p3", 4: "idle_p4"}` becomes `STAGE_IDLE = {1: "idle", 2: "idle_p2", 3: "idle_p3", 4: "idle_p4", 5: "idle_p5"}`, and the comment above it `# Each stage's idle, whose first frame is the stage's base pose ("idle_p4": a boss whose attacks run in a fourth stage,` / `# CelestialBoss.lookStages 4).` becomes `# Each stage's idle, whose first frame is the stage's base pose ("idle_p4", "idle_p5": the First Ascendant's fourth realm` / `# and his ascended form, CelestialBoss.lookStages).`
2. Replace `stages`:

```python
def stages(t):
    """How many stages a boss's looks have: what its timings say (``lookStages``, CelestialBoss.lookStages, written only
    where it is not 3: the First Ascendant's realms and his ascended form), else 3, or the last stage any of its attacks
    runs in when that is later (a timings file from before ``lookStages``). Every other boss: 3, so its checks are as
    they were."""
    if t.look_stages is not None:
        return t.look_stages
    return max([3] + [s for a in t.attacks for s in a.stages])
```

3. In the module docstring's "Stage poses" item replace `"idle", "idle_p2", "idle_p3", "idle_p4")` by `"idle", "idle_p2", ... "idle_p5")`.

In `tools/art/animkit/clip.py` (CRLF): `HEAD_FREE = ("intro", "phase2", "phase3", "phase4", "death", "stagger", "spawn")` becomes `HEAD_FREE = ("intro", "phase2", "phase3", "phase4", "phase5", "death", "stagger", "spawn")`.

In `tools/art/bosses/validate.py` (CRLF):

1. In `check_walks`, before the line `    for st, an in enumerate(("walk", "walk_p2", "walk_p3", "walk_p4")[:contract.stages(tm)]):` add the comment line `    # Four walks at most: the First Ascendant's fifth move loop (walk_p5) is his flight, with no feet to plant.`
2. The SPEC entry of `"first_ascendant"`: replace its comment `# B3a: the First Ascendant, converted: checked against his timings, with four realm stages (animkit.contract.stages);` by `# B3a/B3b: the First Ascendant, converted: checked against his timings, with his looks' stages (animkit.contract.stages);`, and its `"attacks"` dict by his 21 attacks (coordinator's answer A3: the knight's 12, his ascended form's 9):

```python
                        "attacks": {"crown_combo": 2.4, "ascendant_lunge": 1.8, "verdict": 2.2, "riposte_stance": 2.5,
                                    "elemental_cascade": 2.9, "elemental_wave": 1.9, "blink_chain": 3.1,
                                    "imperial_lance": 2.8, "starfall": 2.9, "star_crescent": 2.3, "void_grasp": 3.4,
                                    "void_rift": 2.0, "wing_gale": 1.8, "crown_dive": 2.8, "shadow_echo": 1.6,
                                    "four_realm_beam": 4.05, "elemental_cascade_giant": 3.5, "starfall_giant": 3.1,
                                    "blink_chain_giant": 3.1, "void_grasp_giant": 4.6, "final_ascension": 11.2}},
```

(For a converted boss these seconds are documentation: `check_anims` takes his lengths from his timings.)

In `tools/art/bosses/first_ascendant_anims.py` (LF), in `seams`, the combos' loop:

```python
    for combo in TIMINGS.data["combos"]:
        clips = [TIMINGS.attack(i).clip for i in combo["links"]]
        for a, b in zip(clips, clips[1:]):
            out.append(("end", a, end(a), b, True))
```

becomes

```python
    for combo in TIMINGS.data["combos"]:
        clips = [TIMINGS.attack(i).clip for i in combo["links"]]
        for a, b in zip(clips, clips[1:]):
            if a in anims and b in anims:   # a link that plays no clip (noAnimation) has no seam
                out.append(("end", a, end(a), b, True))
```

Run the unit tests again (same command). Expected: `Ran 70 tests`, `OK`.

Run, from `tools/art/bosses`: `python -B validate.py 2>&1 | grep -c "first_ascendant: missing"`
Expected: `0` (his looks count four again: no `idle_p5`, `walk_p5` or `phase5` is asked for until Task 17).

- [ ] **Step 7: The model: the plates cast no shadow, the riposte's glow, the ascended look**

In `tools/art/bosses/first_ascendant_mats.py` (LF), after the function `pommel` add:

```python


def blade_glow(ctx, tip=False):
    """The riposte's tell (FirstAscendant.BLADE_GLOW: shown only while his riposte window is open): a sheath of white
    light a little over the blade, brightest down its middle, every texel lit. ``tip``: over the point, cut to its taper
    as blade_tip (its narrow sides and ends open); the blade's sheath has its ends open."""
    flats = ctx.face in ("north", "south")
    if ctx.face in ("up", "down") or (tip and not flats):
        return np.zeros((ctx.N, 3)), 0, no_glow(ctx)
    x = (ctx.s - 0.5) * 2
    inside = np.abs(x) <= np.clip(1 - ctx.t, 0, 1) + 1.1 / ctx.tw if tip else np.ones(ctx.N, dtype=bool)
    core = 1 - np.abs(x) if flats else np.full(ctx.N, 0.5)
    rgb = STAR_WHITE[None, :] * (0.86 + 0.14 * core)[:, None]
    return np.clip(rgb, 0, 255), np.where(inside, 255, 0), inside
```

and in `SHADERS`, after `"pommel": pommel,` add:

```python
    "blade_glow": lambda c: blade_glow(c),
    "blade_glow_tip": lambda c: blade_glow(c, tip=True),
```

In `tools/art/bosses/first_ascendant.py` (LF):

1. In the module docstring replace the paragraph's sentences from `The plates B3b breaks off` to `whichever of them shows.`. In the file they span three lines (line breaks after `are` and after `right`; match across them):

```
dark. The plates B3b breaks off (``PLATES``) are part of him now, and the wings and the halo B3b grows (``HIDDEN``) are
built and always hidden in B3a (decision E11); they and the gems cast no ambient occlusion, so the texture is right
whichever of them shows. One texture for every stage (decision E4c: gen_stages.py has no entry for him).
```

Replace them by these, wrapped at the file's width (120), keeping `dark.` before and ` One texture for every stage ...` after:

```
His plates (``PLATES``) show in his four realms and shrink away in his break; the wings and the halo (``HIDDEN``) grow
in over it and show in stage 5 (B3b decision H); the riposte's glow (``RIPOSTE``, a sheath of white light over the
blade) shows only in its window (final review M2). All of them and the gems cast no ambient occlusion, so the texture
is right whichever of them shows.
```
2. Replace `TOGGLED = GEMS + HIDDEN` by:

```python
# The riposte's tell (FirstAscendant.BLADE_GLOW): the blade's child, shown only while his riposte window is open.
RIPOSTE = ("blade_glow",)
TOGGLED = GEMS + PLATES + HIDDEN + RIPOSTE
```

and in `REQUIRED` replace `+ GEMS + PLATES + HIDDEN` by `+ GEMS + PLATES + HIDDEN + RIPOSTE`.
3. In `build_model`, give each of the five boxes of the pauldron bone `pd` the argument `no_ao=True` (the three `"pauldron"` boxes, the `"gold"` comb and the `"haute"` neck guard), so they cast no shadow on the arm and the gorget that show when they go (the chest, the back and the tassets cast none already).
4. In `build_model`, after the two lines of the wings' loop (before `    return m`) add:

```python
    glow = m.bone(RIPOSTE[0], BLADE_BONE, GRIP)                               # the riposte's sheath of light
    glow.box((gx, guard - 2.0 - 11.0, gz), (3, 22, 1), "blade_glow", inflate=0.3, no_ao=True)
    glow.box((gx, guard - 24.0 - 4.0, gz), (3, 8, 1), "blade_glow_tip", inflate=0.3, no_ao=True)
```

and change the section comment `# ------------------------------------------------------------------ toggled parts: the gems, B3b's halo and wings` to `# ------------------------------------------------------------------ toggled parts: the gems, B3b's halo and wings, the riposte's glow`.
5. Replace `look`:

```python
def look(geo, realm=None, ascended=False):
    """The model as the game shows it (FirstAscendant.boneShown): in a realm phase only ``realm``'s gem lit (None: every
    socket dark) and his plates on; ``ascended``: stage 5 after the break, the plates gone, the wings and the halo grown,
    no gem. The riposte's glow hidden in both."""
    g = copy.deepcopy(geo)
    shown = set(HIDDEN) if ascended else ({f"gem_{realm}_lit"} if realm else set()) | set(PLATES)
    for b in g["minecraft:geometry"][0]["bones"]:
        if b["name"] in TOGGLED and b["name"] not in shown:
            b.pop("cubes", None)
    return g
```

6. In `main`, inside `if "--preview" in sys.argv:`, after the `pose_idle` sheet add:

```python
        asc = look(geo, ascended=True)    # stage 5: the plates gone, the wings and the halo grown
        print(preview_sheet(asc, rgba, glow, None, fx.REST_VIEWS, f"{NAME} ascended (stage 5, unscaled)",
                            os.path.join(tl.PREVIEW, f"{NAME}_ascended.png")))
```

Run, from `tools/art/bosses`: `python -B first_ascendant.py --preview 2>&1 | tail -6`
Expected: the played-check summary lines, `validate ok: <n> bones; [...]` with one bone more than before (`blade_glow`; two cubes more, 109 of the 140 the validator allows), and the three preview paths. Open `tools/art/bosses/preview/first_ascendant_ascended.png` and `first_ascendant_rest.png` with the Read tool: the ascended sheet shows him without breastplate, backplate, pauldrons and tassets, with both wings and the four-coloured halo; the rest sheet as before (plates on, wings, halo and glow hidden), the shoulders under the pauldrons without dark AO patches where the plates used to shade them.

Then the full-bright condition (coordinator's answer A2): every texel the riposte's sheath shows is in the glow mask, so `AutoGlowingGeoLayer` draws the whole sheath full bright. Run, from the worktree root:

```bash
python -B - <<'EOF'
import json
import numpy as np
from PIL import Image
A = "src/main/resources/assets/celestialascent/"
geo = json.load(open(A + "geo/entity/first_ascendant.geo.json", encoding="utf-8"))["minecraft:geometry"][0]
base = np.array(Image.open(A + "textures/entity/first_ascendant.png").convert("RGBA"))
mask = np.array(Image.open(A + "textures/entity/first_ascendant_glowmask.png").convert("RGBA"))
k = base.shape[0] // geo["description"]["texture_height"]
for bone in geo["bones"]:
    if bone["name"] != "blade_glow":
        continue
    for c in bone["cubes"]:
        w, h, d = (int(round(x)) for x in c["size"])
        u, v = c["uv"]
        rows, cols = slice(k * v, k * (v + d + h)), slice(k * u, k * (u + 2 * d + 2 * w))
        seen = base[rows, cols, 3] > 0
        lit = mask[rows, cols, 3] > 0
        print(f"blade_glow {c['size']}: {int(seen.sum())} visible texels, {int((seen & ~lit).sum())} not glowing")
EOF
```

Expected: two lines, both ending `0 not glowing` (the dry run: `[3, 22, 1]: 704 visible texels` and `[3, 8, 1]: 132 visible texels`).

- [ ] **Step 8: The E4h proof**

Run: `bash /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t16/regen.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t16/regen.log`
Expected: `14`.

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/e4h_hash.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t16/after.sha; diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t16/before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t16/after.sha | grep "^[<>]" | sed 's/^. [0-9a-f]*  //' | sort -u`
Expected: exactly these paths (one more file than before: the new preview):

```
src\main\resources\assets\celestialascent\geo\entity\first_ascendant.geo.json
src\main\resources\assets\celestialascent\textures\entity\first_ascendant.png
src\main\resources\assets\celestialascent\textures\entity\first_ascendant_glowmask.png
tools\art\bosses\preview\first_ascendant_ascended.png
tools\art\bosses\preview\first_ascendant_pose_idle.png
tools\art\bosses\preview\first_ascendant_rest.png
tools\art\timings\first_ascendant.json
```

His animation file is byte-identical (this task changes no clip), and so is every other boss's, minion's and titan's file. If anything else differs, stop and report it.

Run, from `tools/art/bosses`: `python -B validate.py | tail -1` and from `tools/art/titans`: `python -B validate.py | tail -1`
Expected: `0 errors, 0 warnings` at the end of both.

- [ ] **Step 9: The GameTests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_art:|^b3a_art:|animationsetscomplete|spinningbonesareneverkeyed|timingsfilesarecurrent'`
Expected: `All 14 required tests passed :)` (b3b_art 4, b3a_art 7, the three named).

- [ ] **Step 10: Mutation checks**

1. In `formShown` use `Finale.GROW_FROM` in place of `Finale.PLATES_FROM`. Run `^b3b_art:`. Expected: FAIL in `formShownFollowsTheBreak` (`the plates at 25.0`). Restore.
2. In `breakProgress` return `BREAK_TICKS` inside the scene too (replace `if (!inTransition() || length <= 0)` by `if (true)`). Run `^b3b_art:`. Expected: FAIL in `hisLookFollowsHisBreak` (`cinematic: the progress is the scene's tick`). Restore.
3. In `syncBlade` drop `riposteOpen ? RIPOSTE_GLOW : `. Run `^b3b_art:`. Expected: FAIL in `theRiposteLightsHisBlade` (`the window open: his blade glows`). Restore.
4. In `BossTimings` write `lookStages` for every boss (drop the `if`). Run `^b3b_art:`. Expected: FAIL in `onlyHisTimingsCarryLookStages` (`frost_titan: three looks, nothing written`: the first of the ten in `BossReference.BOSSES`). Restore.
5. In `contract.stages` delete the two `look_stages` lines. Run the unit tests. Expected: `test_look_stages_from_the_timings` FAILS (`5 != 4`). Restore; rerun: `Ran 70 tests`, `OK`.
6. In `boneShown` make the glow's line `if (BLADE_GLOW.equals(bone)) return 1f;`. Run `^b3b_art:`. Expected: FAIL in `hisLookFollowsHisBreak` (`no riposte glow in the break, at 0`) and in `theRiposteLightsHisBlade` (`the glow hidden in the windup`). Restore.
7. In `first_ascendant_mats.blade_glow` return `no_glow(ctx)` in place of `inside` as the third value (the sheath drawn, but not as glow), and rebuild (`python -B first_ascendant.py`). Run Step 7's glow check. Expected: both lines report every visible texel `not glowing` (704 and 132). Restore and rebuild: the three assets' hashes are again those of `t16/after.sha`.

- [ ] **Step 11: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1879 required tests passed :)`.

- [ ] **Step 12: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: exactly the files of this task's list: ` M` for `FirstAscendant.java`, `Finale.java`, `BossTimings.java`, `AscendantLookTests.java`, the five toolkit files, `first_ascendant.py`, `first_ascendant_mats.py`, `first_ascendant_anims.py`, the three assets, the two previews and his timings; `??` for `AscendedLookTests.java` and `first_ascendant_ascended.png`.

- [ ] **Step 13: Encodings check** (header), with `t16`. Also: `python -I -c "import sys;[print(f, open(f,'rb').read().count(b'\r\n'), open(f,'rb').read().count(b'\n')) for f in sys.argv[1:]]" tools/art/animkit/timings.py tools/art/animkit/contract.py tools/art/animkit/clip.py tools/art/animkit/test_attacks.py tools/art/bosses/validate.py src/main/java/com/celestialascent/boss/BossTimings.java tools/art/bosses/first_ascendant.py tools/art/bosses/first_ascendant_mats.py tools/art/bosses/first_ascendant_anims.py`: the CRLF files (the first six) print two equal numbers, the three LF files `0` and their line count.

- [ ] **Step 14: Commit**

Message file `...\scratchpad\b3b\t16\msg.txt`:

```
B3b Task 16: his ascended look, the toolkit's fifth stage, the riposte's glow

His plates are toggled bones now: whole in the four realms, shrinking
away over the break's plates beat, gone in stage 5; the wings and the
halo grow in over the growth beat and show in stage 5, read from the
synced scene time so every client follows the server's beats. The halo
spins slowly in its plane. The riposte's window lights a sheath of
white light over his blade (a reserved BLADE_ELEMENT value; a tint
cannot brighten), and the white chest dust goes. The timings write
lookStages where a boss has other than three looks, and the toolkit
counts his stages from it; it knows idle_p5 and phase5. Every other
boss, minion and titan regenerates byte-identical.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/ascendant/finale/Finale.java src/main/java/com/celestialascent/boss/BossTimings.java src/main/java/com/celestialascent/test/AscendantLookTests.java src/main/java/com/celestialascent/test/AscendedLookTests.java tools/art/animkit tools/art/bosses/validate.py tools/art/bosses/first_ascendant.py tools/art/bosses/first_ascendant_mats.py tools/art/bosses/first_ascendant_anims.py tools/art/bosses/preview src/main/resources/assets/celestialascent tools/art/timings/first_ascendant.json && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t16/msg.txt`


### Task 17: His fifth look: the hover, the flight, the break's clip, the death in the air

**Spec:** §2.3 (the break, 140 ticks), §4.3 (idle and fly for the ascended form; the break; the 140-tick death). **Decisions:** H (`idle_p5`, `walk_p5`, `phase5` of 140; the death re-authored in the air; the B3a checks adapted to a flier: no floor clearance in the air, the blade and body checks as before; `played.py` seams), E4h proof. **Coordinator's answer A7:** the strongest implementer, a generous budget; the keys below, the ten pops of Step 6 and its build summary are what the sandbox dry run passed with (Phase H's note above Task 16).

His looks become five (`lookStages` 5): the framework then plays `idle_p5` and `walk_p5` in stage 5 (the move loop keeps the framework's name, `walk_p5`, for his flight), `phase5` for the break, and requires all three in his file (`AnimationTests.animationSetsComplete`, strict for him). The art script learns a fifth posture and checks a flier's clips as decision H says:

- **`POSE[4]`, his ascended guard:** the Void realm's guard (fist out to his right, the blade level and pointing out) without its crouch. Its upper body is exactly `POSE[3]`'s, so every blend that cleared from `idle_p4` (into the stagger, the grounding pulse's `phase`, the death) clears from his ascended loops the same way.
- **His feet in the air:** `HOVER_FEET` (drawn up and back, the toes pointed), carried with the pelvis (`hover_feet`): every clip of stage 5 hangs them so, and its first frame is `idle_p5`'s.
- **Airborne clips** (`airborne`, `floor_until`): his stage-5 loops, the death and every attack clip that runs only in stage 5 have no floor under them, so the floor checks (the blade's lowest corner, the cloth's) skip them; `phase5` is floor-checked up to clip tick 10 (`GROUND_UNTIL`, before the lift takes him clear). A seam is floor-checked where its source frame has the floor under it. The blade's depth in his body and a blend's sweep are checked everywhere, as before.
- **The death** keeps the first frame the realms' deaths had (`DEATH_FIST`, `DEATH_SWORD`, the legs at rest), so every cut into it blends exactly as before; after that he dies in the air (no kneel). A command's kill in a realm plays it on the ground, its blade then through the floor: a known limit (Task 29).
- **The scenes:** `scene_out(3)` is `phase5` now and `scene_out(4)` the death; every attack, the stagger and the grounding pulse's `phase` may be cut into `phase5` (a realm skipped too). Cut seams into `phase5` that the check refuses pop instead, as B3a's cuts into `phase4` do: on these keys the check refuses ten (the dry run's report), and Step 6 adds `"phase5"` to those ten clips' `CUT_POPS`.

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: `lookStages` 5, `CUT_POPS` gains `"phase5"` in ten entries (Step 6), its javadoc)
- Modify: `tools/art/bosses/first_ascendant_anims.py` (LF: `POSE[4]`, `HOVER_FEET`, `hover_feet`, `AIRBORNE_LOOPS`, `GROUND_UNTIL`, `airborne`, `floor_until`, the checks, the names and scenes, `anim_idle_hover`, `anim_fly`, `anim_phase_break`, `anim_death`, `clips`, its docstring)
- Modify: `tools/art/bosses/first_ascendant.py` (LF: the ascended preview on `idle_p5`'s first frame, a flight preview)
- Regenerated: `.../animations/entity/first_ascendant.animation.json`, `tools/art/timings/first_ascendant.json` (`lookStages` 5, a fifth `walk_speed`, `cutPops`), `tools/art/bosses/preview/first_ascendant_ascended.png`, new `tools/art/bosses/preview/first_ascendant_pose_fly.png`
- Modify (test, LF): `src/main/java/com/celestialascent/test/AscendantLookTests.java` (`realmLoopsAndTransitions`, `cutClipsBlendAsBeforeButHis`)

- [ ] **Step 1: The "before" hashes**

Run: `mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t17 && python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/e4h_hash.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t17/before.sha`
Expected: `<n> files` (Task 16's count).

- [ ] **Step 2: The failing GameTests**

In `AscendantLookTests.java`, in `realmLoopsAndTransitions`:

1. Replace

```java
        CoreTests.eq(h, 4, k.lookStages(), "four realm looks");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "idle_p4", "idle_p4"), List.of(k.stageLoop("idle", 0), k.stageLoop("idle", 1),
                k.stageLoop("idle", 2), k.stageLoop("idle", 3), k.stageLoop("idle", 4)), "his idle per realm; stage 5 capped (B3b raises it)");
        CoreTests.eq(h, List.of("phase2", "phase3", "phase4"), List.of(k.transitionClip(1), k.transitionClip(2), k.transitionClip(3)),
                "his realm changes");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "idle_p4", "walk", "walk_p2", "walk_p3", "walk_p4", "intro", "phase2",
                "phase3", "phase4", "death", "stagger"), k.fullAnimationNames(), "his 2.0 set");
```

by

```java
        CoreTests.eq(h, 5, k.lookStages(), "four realm looks and his ascended form's");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "idle_p4", "idle_p5", "idle_p5"), List.of(k.stageLoop("idle", 0),
                k.stageLoop("idle", 1), k.stageLoop("idle", 2), k.stageLoop("idle", 3), k.stageLoop("idle", 4), k.stageLoop("idle", 5)),
                "his idle per look, capped at the fifth");
        CoreTests.eq(h, List.of("phase2", "phase3", "phase4", "phase5"), List.of(k.transitionClip(1), k.transitionClip(2),
                k.transitionClip(3), k.transitionClip(4)), "his realm changes and his break");
        CoreTests.eq(h, List.of("idle", "idle_p2", "idle_p3", "idle_p4", "idle_p5", "walk", "walk_p2", "walk_p3", "walk_p4", "walk_p5",
                "intro", "phase2", "phase3", "phase4", "phase5", "death", "stagger"), k.fullAnimationNames(), "his 2.0 set");
        CoreTests.eq(h, List.of("idle_p5", "idle"), k.animationChain("idle_p5"), "his ascended idle falls back to idle");
        CoreTests.eq(h, List.of("walk_p5", "walk"), k.animationChain("walk_p5"), "his flight to walk");
        CoreTests.eq(h, List.of("phase5", "phase"), k.animationChain("phase5"), "his break to phase");
```

2. After the assertion that ends `"its length, the scene's clip ticks");` add:

```java
        // His break plays phase5, 140 ticks long (the scene's own length, transitionByStage), at speed 1 in its cinematic scene.
        FirstAscendant k5 = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), FirstAscendant.ASCENDED, AscensionTier.I);
        CoreTests.eq(h, "phase5", k5.transitionClip(k5.phase()), "his break resolves through phase5");
        CoreTests.eq(h, (double) clips.get("phase5"), k5.sceneClipTicks(BossScene.TRANSITION), "its length, the break's clip ticks");
        CoreTests.eq(h, 140.0, (double) clips.get("phase5"), "140 ticks");
        k5.discard();
```

3. Replace `            for (String n : List.of("idle_p4", move + "_p4", "phase4")) CoreTests.eq(h, List.of(n), b.animationChain(n), id + ": no " + n);` by `            for (String n : List.of("idle_p4", move + "_p4", "phase4", "idle_p5", move + "_p5", "phase5")) CoreTests.eq(h, List.of(n), b.animationChain(n), id + ": no " + n);`
4. In its javadoc replace `His four realm looks (decision E4c): a loop per realm, "phase4" for the change into the Void realm, his 2.0 set with them, the fallbacks;` by `His four realm looks and his ascended form's (decision E4c; B3b decision H): a loop per look, "phase4" for the change into the Void realm and "phase5" for his break, his 2.0 set with them, the fallbacks;`.

In `cutClipsBlendAsBeforeButHis`, replace `            for (String scene : List.of("stagger", "death", "phase2", "phase3", "phase4")) {` by `            for (String scene : List.of("stagger", "death", "phase2", "phase3", "phase4", "phase5")) {`.

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_art:'`
Expected: 1 failure, `realmLoopsAndTransitions`: `four realm looks and his ascended form's: expected 5 but was 4`.

- [ ] **Step 3: Five looks in Java**

In `FirstAscendant.java` replace

```java
    /** His four realm looks (decision E4c): idle, walk and the realm change per realm phase. B3b raises it to 5. */
    @Override
    public int lookStages() {
        return 4;
    }
```

by

```java
    /**
     * His four realm looks and his ascended form's (decision E4c; B3b decision H): idle, move and the stage change per
     * look, "idle_p5", "walk_p5" (his flight) and his break "phase5" in stage 5.
     */
    @Override
    public int lookStages() {
        return 5;
    }
```

and in the javadoc of `CUT_POPS` replace `a realm change into a later realm than the next, or the death in a realm before the last,` by `a realm change into a later realm than the next, his break ("phase5") or the death from a realm before the last,`.

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'` then `git diff tools/art/timings/first_ascendant.json | grep "^[-+] " | head`
Expected: `"lookStages": 5` and a fifth `walk_speed` value.

- [ ] **Step 4: The art script's fifth posture and the flier's checks**

In `tools/art/bosses/first_ascendant_anims.py` (LF):

1. In the module docstring, before the paragraph that begins `**A posture per realm.**`, add the paragraph:

```
**His ascended form** (B3b; stage index 4). He flies: ``POSE[4]`` is the Void realm's guard without its crouch (its upper
body exactly ``POSE[3]``'s, so his loops blend into the stagger, the pulse and the death as idle_p4's do), his feet hang
(``HOVER_FEET``, carried with his pelvis, ``hover_feet``) in every clip of stage 5, and those clips are checked as a
flier's (``airborne``, ``floor_until``): no floor under him, so neither the blade nor his cloth is held above the model's
floor there, while the blade's depth in his body and a blend's sweep are checked as everywhere. The break (``phase5``,
140 ticks) leaves the floor with the lift and is floor-checked to ``GROUND_UNTIL``; a seam is floor-checked where its
source frame stands on the floor. The death is a flier's too, from the first frame the realms' deaths had.
```

2. Replace the comment above `POSE` (its first line `# The realm postures (stage index 0 to 3). hip, body: ...`) so its first line reads `# The realm postures (stage index 0 to 3) and his ascended guard (4). hip, body: the pelvis's offset and lean (through the legs); torso, neck, arm,`, and add to the dict, after the entry `3: dict(...)`:

```python
    # his ascended guard: the Void realm's upper body, held in the air without its crouch
    4: dict(hip=(0, 0, 0), body=(4, 0, 0), torso=(6, 0, 0), neck=(-6, 0, 0), arm=(28, 0, 29), fore=(-62, 0, 0),
            sword=(-11.1, -56.9, -61.8), knee=0.0),
```

3. After the function `legs` add:

```python


# His feet in the air (stage 5): drawn up and back, the knees bent a little, the toes pointed (ankle offsets from where
# the feet stand, model units: +y up, +z behind him; the foot's turn), the right a little higher. A clip of stage 5 hangs
# them from its first frame (``hover_feet``), so every one of them starts and ends on idle_p5's.
HOVER_FEET = {"right": ((0.0, 2.4, 2.2), (-30.0, 0.0, 0.0)), "left": ((0.0, 1.2, 1.0), (-22.0, 0.0, 0.0))}


def hover_feet(w=None, follow=None):
    """``legs``' feet for a flier: HOVER_FEET weighted by w(t) (authored seconds; None: in full), carried with the pelvis
    by follow(t) (its offset, the same weight: nothing holds his feet in the air, they hang from him)."""
    w = w or (lambda t: 1.0)
    follow = follow or (lambda t: (0.0, 0.0, 0.0))

    def f(t):
        k, d = w(t), np.asarray(follow(t), float)
        return {nm: (tuple((np.asarray(off, float) + d) * k), tuple(float(e) * k for e in eul))
                for nm, (off, eul) in HOVER_FEET.items()}
    return f
```

4. After `SWEEP_MAX = 30.0` (and its comment) add:

```python
# Stage 5: he flies (B3b decision H). The clips that play only in the air have no floor under him (``airborne``): his
# stage-5 loops, the death (he dies in his ascended form) and every attack clip that runs only in stage 5. The break
# leaves the floor with its lift: floor-checked to clip tick GROUND_UNTIL.
AIRBORNE_LOOPS = ("idle_p5", "walk_p5")
GROUND_UNTIL = {"phase5": 10}


def airborne(name):
    """Whether clip ``name`` plays only in the air: his stage-5 loops, the death, an attack clip of stage 5 only."""
    if name in AIRBORNE_LOOPS or name == "death":
        return True
    a = TIMINGS.attack_for_clip(name)
    return a is not None and a.min_stage == 5


def floor_until(name):
    """The clip ticks of ``name`` that have the floor under him (from 0): all of a clip played on the ground, none of an
    airborne one, the break's to GROUND_UNTIL."""
    if name in GROUND_UNTIL:
        return GROUND_UNTIL[name]
    return 0.0 if airborne(name) else math.inf
```

5. In `blade_check` replace `    ticks, low, _ = _authored(c, step)` by

```python
    ticks, low, _ = _authored(c, step)
    low = np.where(np.asarray(ticks) < floor_until(c.name), low, np.inf)   # a flier's ticks: no floor under him
```

6. In `file_check`, after `        cloth = _cloth_low(B, len(ticks))` add:

```python
        ground = np.asarray(ticks) < floor_until(name)   # a flier's frames: no floor under him
        low, cloth = np.where(ground, low, np.inf), np.where(ground, cloth, np.inf)
```

7. In `blend_check`'s seam loop, after `        low, deep, sweep = _seam(PA, len(ticks), first[into], steps)` add:

```python
        low = np.where(np.asarray(ticks) < floor_until(src), low, np.inf)   # from a flier's frame: no floor under him
```

8. `POSTURE_BLENDS = ((0, 1), (0, 2), (0, 3), (1, 2), (2, 3))` becomes `POSTURE_BLENDS = ((0, 1), (0, 2), (0, 3), (1, 2), (2, 3), (0, 4), (3, 4))` (rest and his ascended guard: his stagger and death in stage 5; the Void guard and his: his break), `IDLE_NAMES = ("idle", "idle_p2", "idle_p3", "idle_p4", "idle_p5")`, `WALK_NAMES = ("walk", "walk_p2", "walk_p3", "walk_p4", "walk_p5")`, `IDLE_SECONDS = (4.0, 3.6, 3.2, 2.8, 3.0)`, `WALK_SECONDS = (0.6, 0.6, 0.65, 0.6, 1.6)` (his flight: one wing beat), and the comment above `WALK_SECONDS` becomes `# Each realm's walk cycle (whole ticks): two steps, short enough for his legs at his ground speed; his flight's one beat.`

9. Replace `realms_of`, `scene_out`, `scenes_after` and `_cut_tick` by:

```python
def realms_of(attack):
    """The stage indexes (0 to 4: the realm phases and his ascended form) an attack can run in: those it is allowed in
    and, at tier III, those whose earlier moves borrow it, as Java decides (FirstAscendant.drawPhase, exported next to
    the cut pops as the timings' "tierThreeStages": TimingsTests.timingsFilesAreCurrent fails while the file is stale)."""
    return sorted(s - 1 for s in TIMINGS.data["tierThreeStages"][attack.clip] if s <= 5)


def scene_out(r):
    """The scene that ends stage index ``r``: the realm change into the next (``phase2`` to ``phase4``), from the Void
    realm his break (``phase5``), in his ascended form the death."""
    return f"phase{r + 2}" if r < 4 else "death"


def scenes_after(r):
    """Every scene that can end stage index ``r``: ``scene_out(r)`` and, a stage skipped, every later stage change and
    the death (a command can end the fight anywhere, and FirstAscendant.beginPhase jumps stages when enough of his health
    goes between two of his steps)."""
    return [scene_out(q) for q in range(r, 5)]


def _cut_tick(scene, mode, clip_ticks, stage=None):
    """The clip tick a scene's clip shows on its state's last tick (animkit.timings.clip_tick: the state reaches the
    client a tick late, "main" blends into the clip's first frame, and the clip plays at the scene's speed). ``stage``:
    the stage a transition goes into (his break is a scene of its own length, ``transitionByStage``)."""
    length = TIMINGS.transition(stage, mode) if scene == "transition" and stage is not None else TIMINGS.scene(scene, mode)
    return TIMINGS.clip_tick(scene, mode, length, clip_ticks, stage=stage)
```

10. In `seams`: replace the first `    for r in range(4):` (the loops' seams) by `    for r in range(5):`; replace

```python
    for q in (1, 2, 3):
        L = anims[f"phase{q + 1}"]["animation_length"] * 20
        for loop in (IDLE_NAMES[q], WALK_NAMES[q]):
            out.append(("end", f"phase{q + 1}", (_cut_tick("transition", "plain", L) - JITTER, L), loop, False))
```

by

```python
    for q in (1, 2, 3, 4):
        L = anims[f"phase{q + 1}"]["animation_length"] * 20
        for loop in (IDLE_NAMES[q], WALK_NAMES[q]):
            out.append(("end", f"phase{q + 1}", (_cut_tick("transition", "plain", L, q + 1) - JITTER, L), loop, False))
```

and in the stagger's ends replace `    for r in range(4):` by `    for r in range(5):`.

- [ ] **Step 5: The clips of his fifth look**

Still in `first_ascendant_anims.py`:

1. After `anim_walk_p` add:

```python


def anim_idle_hover():
    """His ascended idle (stage 5): he hovers in his guard (``POSE[4]``), rising a unit and sinking again on a slow breath,
    his wings beating slowly with it, the cape stirring, his feet hanging (``hover_feet``, carried with him). Every channel
    is 0 at both ends on top of the posture and the hanging feet."""
    L = IDLE_SECONDS[4]
    c = Clip(IDLE_NAMES[4], L, loop=True)
    posed(c, 4)
    w = lambda t, h=1, ph=0.0: math.sin(TAU * h * t / L + ph) - math.sin(ph)
    breath = lambda t: (1 - math.cos(TAU * t / L)) / 2
    rise = lambda t: (0.0, 1.0 * breath(t), 0.0)
    legs(c, hip=rise, body_rot=lambda t: (0.8 * breath(t), 0.6 * w(t, 1, 0.5), 0), feet=hover_feet(follow=rise))
    c.f("torso", "rotation", lambda t: (-1.2 * w(t), 0.8 * w(t, 1, 1.3), 0))
    c.f("neck", "rotation", lambda t: (-1.0 * w(t, 1, 0.5), 1.5 * w(t, 1, 2.0), 0))
    for s, nm in SIDES:
        c.f(f"{nm}_arm", "rotation", lambda t, s=s: M((1.5 * w(t, 1, 0.6 + 0.4 * s), 0, 1.0 * breath(t)), s))
        c.f(f"b3b_wing_{nm}", "rotation", lambda t, s=s: M((0, 0, 14 * breath(t)), s))
    c.f("cape", "rotation", lambda t: (2.0 * w(t, 1, 0.3), 0, 0.8 * w(t, 1, 1.1)))
    c.f("cape_low", "rotation", lambda t: (2.0 * w(t, 1, 1.2), 0, 0))
    return finish(c)


def anim_fly():
    """His flight (stage 5's move loop, which the framework names walk_p5): one full wing beat a loop (the wings swept
    down and a little forward as he rises a unit, back up as he settles), the trunk lifting with each stroke, the cape
    streaming and snapping, his feet hanging, the guard held. Every channel is 0 at both ends on top of the posture and
    the hanging feet."""
    L = WALK_SECONDS[4]
    c = Clip(WALK_NAMES[4], L, loop=True)
    posed(c, 4)
    beat = lambda t: math.sin(TAU * t / L)
    lift = lambda t: (1 - math.cos(TAU * t / L)) / 2
    rise = lambda t: (0.0, 0.8 * lift(t), 0.0)
    legs(c, hip=rise, body_rot=lambda t: (1.0 * lift(t), 0, 0), feet=hover_feet(follow=rise))
    c.f("torso", "rotation", lambda t: (2.0 * lift(t), 1.5 * beat(t), 0))
    c.f("neck", "rotation", lambda t: (-1.5 * lift(t), 0, 0))
    for s, nm in SIDES:
        c.f(f"b3b_wing_{nm}", "rotation", lambda t, s=s: M((0, 6 * beat(t), 28 * lift(t)), s))
    c.f("cape", "rotation", lambda t: (6.0 * lift(t), 0, 1.5 * beat(t)))
    c.f("cape_low", "rotation", lambda t: (4.0 * lift(t), 0, 0))
    return finish(c)
```

2. After `_phase_mid` add:

```python


def anim_phase_break():
    """His break (140 ticks: the timings' own transition into stage 5, ``transitionByStage``; Java's beats in
    ascendant/finale/Finale: the lift to 36, his plates gone 10 to 40, his growth 40 to 100, the sky free at 100). From
    the Void realm's crouch he gathers (8) and surges up, chest and head thrown back, the fist and the blade raised to the
    sky (16) as his plates shatter; his feet leave the floor with the lift (10 to 30) and hang; he holds the blade to the
    sky while he grows and his wings swing out from behind him (40 to 100), his head lifting; as the sky is freed (100)
    he sweeps the blade down and out into his ascended guard by 108 and hovers there to the end. The plain 60-tick break
    plays the clip at speed 2 and shows it to about tick 113, past the sweep, before "main" blends into idle_p5."""
    c = Clip("phase5", tk(TIMINGS.transition(5, "cinematic")))
    w = ramp(8, 30)
    posed(c, 3, lambda t: 1 - w(t))
    posed(c, 4, w)
    rots(c, {
        "torso": [(0, Z), (8, (6, 0, 0)), (16, (-14, 0, 0), "snap"), (40, (-10, 0, 0)), (70, (-12, 0, 0)), (100, (-10, 0, 0)),
                  (108, Z), (140, Z)],
        "neck": [(0, Z), (8, (4, 0, 0)), (16, (-6, 0, 0), "snap"), (100, (-5, 0, 0)), (108, Z), (140, Z)],
        "head": [(0, Z), (8, (6, 0, 0)), (16, (-16, 0, 0), "snap"), (70, (-22, 0, 0)), (100, (-12, 0, 0)), (110, Z), (140, Z)],
    })
    hip = T((0, Z), (8, (0, -1.4, 0.3)), (16, (0, 0.4, 0), "snap"), (40, Z), (140, Z))
    legs(c, hip=hip, body_rot=T((0, Z), (8, (3, 0, 0)), (16, (-3, 0, 0), "snap"), (40, Z), (140, Z)),
         feet=hover_feet(ramp(10, 30), follow=hip))
    sky = Aim((0, 1, -0.04), (0, 0, -1))
    arm(c, "right", [(0, R0), (8, At((-9, 34, -10.5), (-90, 0, 0, -90))), (12, At((-8, 43, -4), (-160, 0, 10, -40))),
                     (16, At((-7.5, 47, -2), (-175, 0, 10, -10)), "snap"), (56, At((-7.5, 46.6, -2), (-173, 0, 10, -12))),
                     (96, At((-7.5, 46.4, -2), (-172, 0, 10, -14))), (102, At((-8, 40, -6), (-140, 0, 10, -60))), (108, R0),
                     (140, R0)])
    blade(c, [(0, BASE), (8, Aim((-0.5, 0.6, -0.62))), (12, Aim((-0.08, 0.96, -0.25), (0, 0, -1))), (16, sky, "snap"),
              (96, sky), (102, Aim(_phase_mid(3))), (108, BASE), (140, BASE)])
    arm(c, "left", [(0, R0), (8, ((-30, 0, -10), (-40, 0, 0))), (16, ((-20, 0, -50), (-10, 0, 0)), "snap"),
                    (96, ((-20, 0, -46), (-10, 0, 0))), (108, R0), (140, R0)])
    unfurl = ramp(40, 100)
    for s, nm in SIDES:   # folded back behind him while they grow in (the renderer scales them), spread by the sky's freeing
        c.f(f"b3b_wing_{nm}", "rotation", lambda t, s=s: M((0, -50 * (1 - unfurl(t)), -20 * (1 - unfurl(t))), s))
    rots(c, {"cape": [(0, Z), (16, (10, 0, 0), "snap"), (40, (6, 0, 0)), (108, Z), (140, Z)]})
    return finish(c)
```

The wings' keys are 0 from tick 100 on (spread as the model has them), so the clip ends on idle_p5's wings. (`other_branch(3) == other_branch(4)`: the two guards share a sword triple, so no lock is needed on the way back down.)

3. Replace `anim_death` (its comment block above, `DEATH_FIST` and `DEATH_SWORD`, stays as it is) by:

```python
def anim_death():
    """The death (140 ticks, held), in the air: he dies in his ascended form. From the blade lifted (``DEATH_SWORD``, the
    legs at rest: the first frame the realms' deaths had, so every cut into it blends as before) he is rocked back by the
    blow (4), the blade flung wide, his feet leaving the floor (hanging by 14); he doubles forward over the blade (14) and
    lets it fall point down before him (24), the fist slack on its grip; his body sags and curls forward (to 60), his left
    arm hangs, his wings droop and fold behind him (40 to 90), and he bows his head (to 96). The gems gutter out (110 to
    126: only a death in a realm, by a command, shows one) and he hangs still. A flier's clip (``airborne``): a command's
    kill in a realm plays it on the ground, the blade then through the floor (a known limit)."""
    c = Clip("death", tk(TIMINGS.scene("death", "cinematic")), loop="hold")
    rots(c, {
        "torso": [(0, Z), (4, (-12, 10, 0), "snap"), (14, (16, -4, 0)), (24, (10, 0, 0)), (60, (18, 0, 0)), (96, (20, 0, 0)),
                  (140, (21, 0, 0))],
        "neck": [(0, Z), (4, (-6, 0, 0), "snap"), (14, (6, 0, 0)), (24, (2, 0, 0)), (66, (2, 0, 0)), (96, (8, -4, 0)),
                 (140, (9, -4, 0))],
        "head": [(0, Z), (4, (-10, 0, 0), "snap"), (14, (8, 0, 0)), (24, Z), (66, (-4, 0, 0)), (96, (12, 0, 0)),
                 (140, (13, 0, 0))],
    })
    hip = T((0, Z), (4, (0, -1.0, 1.6), "snap"), (14, (0, -1.6, 0.2)), (24, (0, -1.8, 0)), (60, (0, -2.4, 0.4)),
            (140, (0, -2.4, 0.4)))
    legs(c, hip=hip, body_rot=T((0, Z), (4, (-4, 6, 0), "snap"), (14, (6, -2, 0)), (24, (4, 0, 0)), (60, (8, 0, 0)),
                                (140, (8, 0, 0))),
         feet=hover_feet(ramp(0, 14), follow=hip))
    slack = At((-6.0, 27.0, -12.0), (-60, 0, 10, -40))
    arm(c, "right", [(0, DEATH_FIST), (4, At((-14.5, 30, 0), (-30, 0, 60, -20)), "snap"), (14, HOME_FIST),
                     (19, At((-10.5, 28.5, -10.5), (-60, 0, 25, -40))), (24, At((-6.0, 30.0, -12.0), (-80, 0, 0, -50))),
                     (60, slack), (140, slack)])
    hang = Aim((0.0, -0.85, -0.53), (0, 0, -1))
    blade(c, [(0, DEATH_SWORD), (4, Aim((-0.92, 0.3, 0.25)), "snap"), (14, HOME_BLADE), (19, Aim((-0.7, -0.35, -0.62))),
              (24, Aim((0.02, -0.93, -0.36), (0, 0, -1))), (60, hang), (140, hang)])
    arm(c, "left", [(0, R0), (4, ((30, 0, -40), (-10, 0, 0)), "snap"), (14, ((-50, 0, 20), (-60, 0, 0))),
                    (40, ((-50, 0, 20), (-60, 0, 0))), (60, ((-10, 0, -8), (-20, 0, 0))), (140, ((-6, 0, -6), (-16, 0, 0)))])
    rots(c, {"cape": [(0, Z), (14, (4, 0, 0)), (60, (8, 0, 0)), (140, (8, 0, 0))],
             "tabard": [(0, Z), (36, Z), (60, (-10, 0, 0)), (140, (-10, 0, 0))]})
    for s, nm in SIDES:   # drooping and folding behind him
        rots(c, {f"b3b_wing_{nm}": [(0, Z), (40, Z), (90, M((0, -40, -30), s)), (140, M((0, -40, -30), s))]})
    for realm in REALMS:
        c.scl(f"gem_{realm}_lit", K((0, (1.0, 1.0, 1.0)), (110, (1.0, 1.0, 1.0)), (114, (1.2, 1.2, 1.2)),
                                    (126, (0.0, 0.0, 0.0), "in"), (140, (0.0, 0.0, 0.0))))
    return finish(c, "start")
```

4. Replace `clips()` by:

```python
def clips():
    """The 2.0 set: the four realms' loops and his ascended form's (the hover and the flight), the scenes (the break and
    the death in the air with them), the 1.x "phase", and the attacks made to his timings (the postures' blends from rest
    checked first)."""
    blend_check()
    intro = anim_intro()
    scene_blend_check(intro)
    return ([anim_idle_p(p) for p in range(4)] + [anim_idle_hover()] + [anim_walk_p(p) for p in range(4)] + [anim_fly()]
            + [intro] + [anim_phase_p(p) for p in (1, 2, 3)] + [anim_phase_break()]
            + [anim_death(), anim_stagger(), anim_phase_legacy()]
            + [f() for f in ATTACK_CLIPS])
```

In `tools/art/bosses/first_ascendant.py` (LF), in `main`, replace the ascended sheet Task 16 added by:

```python
        asc = look(geo, ascended=True)    # stage 5: the plates gone, the wings and the halo grown
        hover = gp.sample_anim(anims["animations"]["idle_p5"], 0.0)
        print(preview_sheet(asc, rgba, glow, hover, fx.REST_VIEWS, f"{NAME} ascended, idle_p5 @ 0.00s (unscaled)",
                            os.path.join(tl.PREVIEW, f"{NAME}_ascended.png")))
        fly = gp.sample_anim(anims["animations"]["walk_p5"], 0.4)
        print(preview_sheet(asc, rgba, glow, fly, [("front", 0, -6), ("3/4", 35, -12), ("side", 90, -4)],
                            f"{NAME} walk_p5 (flight) @ 0.40s", os.path.join(tl.PREVIEW, f"{NAME}_pose_fly.png")))
```

- [ ] **Step 6: Build, and the cut pops into the break**

The export checks the file before it writes it (`played_check`, STRICT): each clip's own checks first (`blade_check`: the blade's depth in his body and, where he stands, the floor; the IK's reach; the base-pose contract), then every seam. The plan reviewer's dry run of these clips (Phase H's note) is why Step 5 has the keys it has: with the first draft's, `phase5` failed `blade_check` (`phase5: the blade goes 0.90 into his body at tick 6.5`: the hilt through his right pauldron as the fist rose from the Void guard, fixed by the tick-8 fist `At((-9, 34, -10.5), ...)`) and the death too (1.72 at tick 140, the blade hanging straight down through his legs, fixed by `slack` and `hang`). With Step 5's keys every clip passes its own checks, and the export then refuses exactly ten cut seams, all of kind `cut` into `phase5`: `attack.crown_combo`, `attack.verdict`, `attack.riposte_stance`, `attack.elemental_wave`, `attack.blink_chain`, `attack.imperial_lance`, `attack.starfall`, `attack.star_crescent`, `attack.void_grasp` and the grounding pulse's `phase`. A cut into `phase5` is a cut mid-swing into the Void realm's crouch, as B3a's cuts into `phase4` are into the Stars realm's guard: the same trade-off, a pop.

So, before the build, in `FirstAscendant.CUT_POPS` replace these ten entries (each gains `"phase5"` between `"phase4"` and `"death"`; `attack.starfall` had `"death"` only), leaving `attack.ascendant_lunge`, `attack.elemental_cascade`, `attack.void_rift` and `stagger` as they are:

```java
            Map.entry("attack.crown_combo", List.of("stagger", "phase2", "phase4", "phase5", "death")),
            Map.entry("attack.verdict", List.of("stagger", "phase2", "phase3", "phase4", "phase5", "death")),
            Map.entry("attack.riposte_stance", List.of("stagger", "phase4", "phase5")),
            Map.entry("attack.elemental_wave", List.of("stagger", "phase4", "phase5")),
            Map.entry("attack.blink_chain", List.of("stagger", "phase2", "phase3", "phase4", "phase5", "death")),
            Map.entry("attack.imperial_lance", List.of("stagger", "phase3", "phase4", "phase5", "death")),
            Map.entry("attack.starfall", List.of("phase5", "death")),
            Map.entry("attack.star_crescent", List.of("stagger", "phase3", "phase4", "phase5", "death")),
            Map.entry("attack.void_grasp", List.of("stagger", "phase4", "phase5")),
            Map.entry("phase", List.of("phase2", "phase4", "phase5", "death")),
```

Then `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'` (his timings carry the pops to the script).

Run, from `tools/art/bosses`: `python -B first_ascendant.py --preview 2>&1 | tail -12`
Expected: it writes the file; the summary lines read `blends, pose (7)`, `blends, cut (26)`, `cut seams popped (FirstAscendant.CUT_POPS): 51` (B3a's 41 and the ten) and `seam windows (11)` (unchanged), with no loop, end or window failure; then `validate ok: 37 bones; [...]` (`idle_p5`, `walk_p5`, `phase5` in the list) and the four preview paths.

If it stops anyway (a refinement of yours, or a difference the dry run did not see), read what it names. An `AssertionError: GeckoLib's blends take the blade into the floor or his body, or whip it round: ...` lists each failing seam as `<kind> <clip> (clip tick <t>) to <scene>: lowest ..., ... deep ..., sweep ...`. For one of kind `cut` into `phase5`, add `"phase5"` to that clip's list in `CUT_POPS` (between `"phase4"` and `"death"`; the grounding pulse's clip is `"phase"`, the stagger `"stagger"`), regenerate the timings as above and build again, until it writes the file. **Any other failure is a pose to fix in the clip, not a pop:** a loop's, an end's, a cut into the death or the stagger, `blade_check`'s `<clip>: the blade goes <d> into his body at tick <t>` (or `into the floor`), or a key the IK misses (`the right fist misses its place by ...`: move its `At` target a unit toward his shoulder). Change the keys of the clip named (an `At` target, an `Aim`, the hover feet), keeping its first frame where the contract wants it.

Write the final list into `t17/pops.txt` (the clips that gained `"phase5"`, one a line: on these keys the ten above, in that order): Task 29's BALANCE notes count them.

Open `tools/art/bosses/preview/first_ascendant_ascended.png` and `first_ascendant_pose_fly.png` with the Read tool: he hovers in his guard, the blade level out to his right, the feet hanging with the toes pointing down, the wings spread and the halo behind his head; in the flight sheet the wings mid-stroke. The dry run's sheets show the toes pointing down with `HOVER_FEET` as written; if yours point up, negate the foot angles in `HOVER_FEET` (both) and rebuild.

Run, from `tools/art/bosses`: `python -B validate.py | tail -3`
Expected: the played summary lines for him and `0 errors, 0 warnings`.

- [ ] **Step 7: The E4h proof**

Run: `bash /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t17/regen.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t17/regen.log`
Expected: `14`.

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/e4h_hash.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t17/after.sha; diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t17/before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t17/after.sha | grep "^[<>]" | sed 's/^. [0-9a-f]*  //' | sort -u`
Expected: exactly

```
src\main\resources\assets\celestialascent\animations\entity\first_ascendant.animation.json
tools\art\bosses\preview\first_ascendant_ascended.png
tools\art\bosses\preview\first_ascendant_pose_fly.png
tools\art\timings\first_ascendant.json
```

His geo and textures are byte-identical (no model change); every other boss's, minion's and titan's file too. If anything else differs, stop and report it.

Run, from `tools/art/titans`: `python -B validate.py | tail -1`
Expected: `0 errors, 0 warnings`.

- [ ] **Step 8: The GameTests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_art:|^b3a_art:|^b3b_break:|animationsetscomplete|spinningbonesareneverkeyed|timingsfilesarecurrent'`
Expected: `All 18 required tests passed :)` (b3b_art 4, b3a_art 7, b3b_break 4, the three named).

- [ ] **Step 9: Mutation checks**

1. Make `lookStages()` return 4 again. Run `^b3a_art:`. Expected: FAIL in `realmLoopsAndTransitions` (`expected 5 but was 4`). Restore.
2. In `floor_until` return `math.inf` for every clip (`return math.inf` as its first line). Run, from `tools/art/bosses`: `python -B first_ascendant.py 2>&1 | tail -3`. Expected: an `AssertionError` from `blade_check` (the death: `the blade goes ... into the floor at tick ...`, in the dry run `death: the blade goes 3.14 into the floor at tick 89`; his hanging blade is below the model's floor), so the flier's rule carries the death. Restore, and rebuild (`python -B first_ascendant.py`): the animation file's hash is again the one in `t17/after.sha`.
3. Remove `"phase5"` from `attack.crown_combo` (the first clip in `t17/pops.txt`), regenerate the timings (`-PwriteTimings`), run the export. Expected: the `AssertionError` names that cut seam, `cut attack.crown_combo (clip tick ...) to phase5: ...`. Restore, regenerate the timings, run the export (the file as in Step 7).

- [ ] **Step 10: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1879 required tests passed :)`.

- [ ] **Step 11: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: ` M` for `FirstAscendant.java`, `AscendantLookTests.java`, `first_ascendant_anims.py`, `first_ascendant.py`, the animation file, `first_ascendant_ascended.png` and his timings; `??` for `first_ascendant_pose_fly.png`.

- [ ] **Step 12: Encodings check** (header), with `t17`. All the changed files are LF (the Java pair, the two scripts): `python -I -c "import sys;[print(f, open(f,'rb').read().count(b'\r\n')) for f in sys.argv[1:]]" src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/test/AscendantLookTests.java tools/art/bosses/first_ascendant_anims.py tools/art/bosses/first_ascendant.py` prints `0` for each.

- [ ] **Step 13: Commit**

Message file `...\scratchpad\b3b\t17\msg.txt`:

```
B3b Task 17: his fifth look: the hover, the flight, the break, the death

lookStages 5: idle_p5 (he hovers in his guard, rising on a slow breath,
the wings beating with it), walk_p5 (his flight, one wing beat a loop),
phase5 (his 140-tick break: the surge to the sky as the plates shatter,
the feet leaving the floor with the lift, the wings unfurling as he
grows, the sweep into his guard as the sky is freed) and the death in
the air from the realms' first frame. The art checks treat his stage-5
clips as a flier's (no floor under him; blade depth and sweep as
everywhere); cut seams the check refuses into phase5 pop, as B3a's into
phase4. Every other boss, minion and titan byte-identical.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant/FirstAscendant.java src/main/java/com/celestialascent/test/AscendantLookTests.java tools/art/bosses/first_ascendant_anims.py tools/art/bosses/first_ascendant.py tools/art/bosses/preview src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json tools/art/timings/first_ascendant.json && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t17/msg.txt`


### Task 18: The clips of his five ascended moves

**Spec:** §2.4 (the moves), §4.3 (every attack its own clip). **Decisions:** H (the stage-5 attack clips, authored with the B3a toolkit's checks adapted to a flier), E4h proof. **Coordinator's answers:** A3 (his stage-5 clips are nine: these five and Task 19's four, one per attack; his attacks 21), A7 (the strongest implementer, a generous budget; the keys below, the two pops of Step 5 and its build summary are what the sandbox dry run passed with: Phase H's note above Task 16).

Wing Gale, Crown Dive, Shadow Echo, Four Realm Beam and the Last Ascension get their clips, each exactly as long as its attack, and lose `noAnimation()`. Every stage-5 attack clip holds his ascended guard under its own keys (`hold_guard`: the stage pose's fade filled back in), hangs his feet (`hover_feet`), and starts and ends on `idle_p5`'s first frame (the contract's stage pose for stage 5). The moves' inner beats come from Java (`exportTimings`): the dive's plunge, the beam's quarters, the Last Ascension's two waves; a changed constant then fails the art build instead of drifting off the clip.

The clips (server ticks; impact = windup):

| Clip | Windows | What he does |
|---|---|---|
| `attack.wing_gale` | 16+4+16 | wings drawn up and back, leaning into them (to 14); one hard beat forward on the impact (16), chest driven forward; wings back by 32 |
| `attack.crown_dive` | 28+4+24 | the blade raised overhead as he rises (to 14), held; the plunge (22, Java's beat) swings it over and down, point first, on the impact (28), knees tucked; low through the recovery, the guard back by 52 |
| `attack.shadow_echo` | 16+4+12 | the left hand raised, open (10 to 14), clenched and drawn to his chest on the impact (16); the guard held |
| `attack.four_realm_beam` | 20+41+20 | the blade drawn back and levelled forward and down from his chest (20); it follows the beam's foot from his right to his left through the sweep (20 to 61; Java's quarters at 20, 30, 40, 50), the wings spread wide; the guard back by 76 |
| `attack.final_ascension` | 180+14+30 | rising (to 20), arms spread and the blade raised to the sky, wings full, head back; held through the charge with a slow tremor; gathered in (176), flung wide on each wave (180, 192, Java's beats); the guard back by 218 (the stagger follows, Java's rule) |

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/finale/AscendedMoves.java` (LF: four `noAnimation()` removed), `src/main/java/com/celestialascent/ascendant/finale/LastAscension.java` (LF: one removed)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: three beats exported; `CUT_POPS`: two entries, Step 5)
- Modify: `tools/art/bosses/first_ascendant_anims.py` (LF: `hold_guard`, five clips, `FINALE_CLIPS`, `clips`)
- Regenerated: `.../animations/entity/first_ascendant.animation.json`, `tools/art/timings/first_ascendant.json`
- Modify (test, LF): `src/main/java/com/celestialascent/test/AscendantLookTests.java` (`everyClipOfHisSetIsThere`: 17)

- [ ] **Step 1: The "before" hashes**

Run: `mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t18 && python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/e4h_hash.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t18/before.sha`

- [ ] **Step 2: The failing test**

In `AscendantLookTests.everyClipOfHisSetIsThere` replace `        CoreTests.eq(h, 12, k.moveset().size() - unanimated, "his twelve animated attacks, each with its own clip");` by `        CoreTests.eq(h, 17, k.moveset().size() - unanimated, "his seventeen animated attacks, each with its own clip");`.

In `AscendedMoves.java` delete `.noAnimation()` from the registrations of `wing_gale`, `crown_dive`, `shadow_echo` and `four_realm_beam`; in `LastAscension.java` from `final_ascension`'s.

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_art:|animationsetscomplete'`
Expected: 2 failures: `animationSetsComplete` (`first_ascendant (converted) lacks [attack.wing_gale, attack.crown_dive, attack.shadow_echo, attack.four_realm_beam, attack.final_ascension]`) and `everyClipOfHisSetIsThere` (the five clips missing).

- [ ] **Step 3: The beats from Java**

In `FirstAscendant.exportTimings`, after `        x.beat("attack.void_grasp", "slash", VoidRealm.GRASP_WINDUP + VoidRealm.GRASP_PULL);` add:

```java
        x.beat("attack.crown_dive", "plunge", AscendedMoves.DIVE_WINDUP - AscendedMoves.DIVE_PLUNGE);
        x.beat("attack.four_realm_beam", "quarters", every(AscendedMoves.BEAM_WINDUP, AscendedMoves.BEAM_QUARTER, 4));
        x.beat("attack.final_ascension", "waves", LastAscension.WINDUP, LastAscension.WINDUP + LastAscension.WAVE_GAP);
```

and in its javadoc replace `the crescent's catch, the grasp's slash and the riposte's counter` by `the crescent's catch, the grasp's slash, the riposte's counter, the dive's plunge, the beam's quarters and the Last Ascension's waves`. (`AscendedMoves` and `LastAscension` are imported since Tasks 8 and 14.)

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`
Expected: his timings now name the five clips (`"clip": "attack.wing_gale"`, ...), their `tierThreeStages` (`[5]` each) and the three beats.

- [ ] **Step 4: The clips**

In `tools/art/bosses/first_ascendant_anims.py`:

1. After `stage_base` add:

```python


def hold_guard(c):
    """A stage-5 attack keeps his ascended guard under its own keys: the stage pose's fade (``stage_base``, by the clip's
    ``ends``) filled back in, so ``POSE[4]`` stays whole through the clip and the keys (``R0``, ``BASE``: the guard) ride
    on it. Its first and last frames are then idle_p5's (with ``hover_feet``)."""
    posed(c, 4, lambda t: 1 - c.stage_w(t))
```

2. After `ATTACK_CLIPS = (...)` add:

```python


# ------------------------------------------------------------------------------------------------ his ascended moves

# The sky over him: the blade held straight up from a fist raised high on his right (the realm changes' surge).
SKY = Aim((0, 1, -0.04), (0, 0, -1))
SKY_FIST = At((-9, 46.4, -2), (-172, 0, 10, -14))


def anim_wing_gale():
    """Wing Gale: he draws his wings up and back and leans back into them (to 14), then beats them forward together on
    the impact (16), the gale leaving them, his chest driven forward and his left arm thrown out; the wings sweep back to
    rest by 32. The guard held through it."""
    c = attack_clip("wing_gale", 16, 4, 16, ends=(4, 32))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (12, (-8, 0, 0)), (14, (-9, 0, 0), "in"), (16, (8, 0, 0), "lin"), (20, (8, 0, 0)), (32, Z), (36, Z)],
        "neck": [(0, Z), (12, (4, 0, 0)), (16, (-6, 0, 0), "lin"), (20, (-6, 0, 0)), (32, Z), (36, Z)],
    })
    hip = T((0, Z), (14, (0, 0.6, 0.6)), (16, (0, -0.4, -0.8), "lin"), (20, (0, -0.4, -0.8)), (32, Z), (36, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    for s, nm in SIDES:
        rots(c, {f"b3b_wing_{nm}": [(0, Z), (12, M((0, -40, 30), s)), (14, M((0, -44, 34), s), "in"),
                                    (16, M((0, 25, -20), s), "lin"), (20, M((0, 25, -20), s)), (32, Z), (36, Z)]})
    arm(c, "left", [(0, R0), (14, ((-20, 0, -30), (-20, 0, 0))), (16, ((-60, 0, -10), (-30, 0, 0)), "lin"),
                    (24, ((-60, 0, -10), (-30, 0, 0))), (34, R0), (36, R0)])
    return finish(c)


def anim_crown_dive():
    """Crown Dive: as he rises (to 14) the blade goes up overhead, held there (to 22); the plunge (22, Java's beat) swings
    it over and down before him, point first, on the impact (28) as he drives down onto the island, the knees tucked;
    he stays low through the recovery and has his guard back by 52."""
    c = attack_clip("crown_dive", 28, 4, 24, ends=(4, 52))
    ATTACKS.beat(c.name, "plunge", (22,))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (14, (-10, 0, 0)), (22, (-12, 0, 0)), (26, (6, 0, 0), "in"), (28, (12, 0, 0), "lin"),
                  (34, (12, 0, 0)), (52, Z), (56, Z)],
        "neck": [(0, Z), (14, (-4, 0, 0)), (22, (-4, 0, 0)), (28, (-14, 0, 0), "lin"), (34, (-14, 0, 0)), (52, Z), (56, Z)],
    })
    hip = T((0, Z), (28, (0, -1.5, -0.6), "lin"), (34, (0, -1.5, -0.6)), (52, Z), (56, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    down = Aim((0.0, -0.75, -0.66), (1, 0, 0))
    arm(c, "right", [(0, R0), (8, At((-10.5, 38.5, -3), (-150, 0, 20, -60))), (14, SKY_FIST), (22, SKY_FIST),
                     (26, At((-5, 35, -13), (-110, 0, 0, -20)), "in"), (28, At((-5, 29, -14), (-80, 0, 0, 0)), "lin"),
                     (34, At((-5, 29, -14), (-80, 0, 0, 0))), (44, At((-11, 28, -10), (-60, 0, 20, -20))), (52, R0),
                     (56, R0)])
    blade(c, [(0, BASE), (8, Aim((-0.55, 0.83, 0.1))), (14, SKY), (22, SKY), (26, Aim((0, -0.3, -0.95)), "in"),
              (28, down, "lin"), (34, down), (44, Aim((-0.75, -0.25, -0.6))), (52, BASE), (56, BASE)])
    arm(c, "left", [(0, R0), (14, ((-20, 0, -50), (-10, 0, 0))), (22, ((-20, 0, -50), (-10, 0, 0))),
                    (28, ((30, 0, -30), (-20, 0, 0)), "lin"), (34, ((30, 0, -30), (-20, 0, 0))), (52, R0), (56, R0)])
    return finish(c)


def anim_shadow_echo():
    """Shadow Echo: his left hand rises before him, open (10 to 14), as the Void's power gathers on it, and is clenched and
    drawn to his chest on the impact (16): his next moves leave shadows. The guard held through it."""
    c = attack_clip("shadow_echo", 16, 4, 12, ends=(4, 28))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (10, (-4, 8, 0)), (14, (-5, 10, 0), "in"), (16, (6, -4, 0), "lin"), (20, (6, -4, 0)), (30, Z), (32, Z)],
        "neck": [(0, Z), (10, (6, 10, 0)), (16, (-4, 0, 0), "lin"), (22, Z), (32, Z)],
    })
    hip = T((0, Z), (16, (0, -0.4, 0), "lin"), (30, Z), (32, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    arm(c, "left", [(0, R0), (10, ((-110, 0, -20), (-30, 0, 0))), (14, ((-118, 0, -24), (-36, 0, 0)), "in"),
                    (16, ((-50, 0, 20), (-110, 0, 0)), "lin"), (22, ((-50, 0, 20), (-110, 0, 0))), (30, R0), (32, R0)])
    return finish(c)


def anim_four_realm_beam():
    """Four Realm Beam: he draws the blade back by his right shoulder (10) and levels it forward and down from his chest by
    the windup's end (20); through the sweep (20 to 61) the blade follows the beam's foot from his right across to his
    left at an even pace (Java's quarters at 20, 30, 40, 50: a realm's colour each), his wings spread wide and his trunk
    turning with it; then the guard back by 76."""
    c = attack_clip("four_realm_beam", 20, 41, 20, ends=(4, 76))
    ATTACKS.beat(c.name, "quarters", (20, 30, 40, 50))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (10, (-4, 14, 0)), (20, (4, 16, 0)), (61, (4, -16, 0), "lin"), (68, (2, -8, 0)), (76, Z), (81, Z)],
        "neck": [(0, Z), (20, (2, -8, 0)), (61, (2, 8, 0), "lin"), (76, Z), (81, Z)],
    })
    hip = T((0, Z), (20, (0, -0.3, 0)), (61, (0, -0.3, 0)), (76, Z), (81, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    right, mid, left = Aim((-0.55, -0.4, -0.73)), Aim((0.0, -0.45, -0.89)), Aim((0.55, -0.4, -0.73))
    arm(c, "right", [(0, R0), (10, At((-12, 33, -4), (-120, 0, 30, -90))), (20, At((-3, 30, -14), (-80, 0, 10, -30))),
                     (40, At((-1.5, 29.5, -14.5), (-80, 0, -5, -25)), "lin"), (61, At((0, 29, -14), (-80, 0, -20, -20)), "lin"),
                     (68, At((-8, 28, -10), (-60, 0, 15, -20))), (76, R0), (81, R0)])
    blade(c, [(0, BASE), (10, Aim((-0.9, 0.3, 0.3))), (20, right), (40, mid, "lin"), (61, left, "lin"),
              (68, Aim((-0.6, -0.3, -0.74))), (76, BASE), (81, BASE)])
    arm(c, "left", [(0, R0), (10, ((20, 0, -30), (-20, 0, 0))), (61, ((20, 0, -30), (-20, 0, 0))), (76, R0), (81, R0)])
    for s, nm in SIDES:
        rots(c, {f"b3b_wing_{nm}": [(0, Z), (16, M((0, 10, 22), s)), (61, M((0, 10, 22), s)), (72, Z), (81, Z)]})
    return finish(c)


def anim_final_ascension():
    """The Last Ascension: rising to the zenith (to 20) he spreads his arms, the blade raised to the sky, his wings
    spread full and his head thrown back; he holds it through the charge (20 to 176), a slow tremor running through him;
    he gathers in (176) and flings his arms wide on each wave (180, 192: Java's beats), the second the wider; then he
    lowers the blade into his guard by 218 (Java staggers him as the move ends)."""
    c = attack_clip("final_ascension", 180, 14, 30, ends=(4, 218))
    ATTACKS.beat(c.name, "waves", (180, 192))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (20, (-12, 0, 0)), (60, (-13, 2, 0)), (100, (-12, -2, 0)), (140, (-13, 2, 0)), (172, (-12, 0, 0)), (176, (6, 0, 0), "in"),
                  (180, (-14, 0, 0), "snap"), (188, (2, 0, 0)), (192, (-16, 0, 0), "snap"), (200, (-6, 0, 0)), (218, Z),
                  (224, Z)],
        "neck": [(0, Z), (20, (-16, 0, 0)), (172, (-16, 0, 0)), (176, (6, 0, 0), "in"), (180, (-16, 0, 0), "snap"), (192, (-18, 0, 0), "snap"),
                 (210, (-6, 0, 0)), (218, Z), (224, Z)],
    })
    hip = T((0, Z), (20, (0, 0.6, 0)), (176, (0, -0.6, 0), "in"), (180, (0, 0.8, 0), "snap"), (192, (0, 1.0, 0), "snap"),
            (218, Z), (224, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    gather = At((-9, 35, -7), (-100, 0, 0, -80))
    arm(c, "right", [(0, R0), (8, At((-11, 38.5, -4), (-150, 0, 20, -60))), (20, SKY_FIST), (176, SKY_FIST), (178, gather, "in"),
                     (180, SKY_FIST, "snap"), (188, At((-9, 44, -3), (-165, 0, 10, -20))), (192, SKY_FIST, "snap"),
                     (204, At((-8, 40, -6), (-140, 0, 10, -60))), (212, At((-11, 30, -9), (-60, 0, 20, -20))), (218, R0),
                     (224, R0)])
    blade(c, [(0, BASE), (8, Aim((-0.62, 0.78, 0.0))), (20, SKY), (176, SKY), (178, Aim((-0.35, 0.85, -0.4))), (180, SKY, "snap"),
              (188, Aim((-0.2, 0.96, -0.2))), (192, SKY, "snap"), (204, Aim(_phase_mid(3))), (212, Aim((-0.7, -0.2, -0.68))),
              (218, BASE), (224, BASE)])
    wide, wider = ((-20, 0, -50), (-10, 0, 0)), ((-24, 0, -64), (-6, 0, 0))
    arm(c, "left", [(0, R0), (20, wide), (176, wide), (178, ((-60, 0, -10), (-60, 0, 0)), "in"), (180, wide, "snap"),
                    (188, wide), (192, wider, "snap"), (204, wide), (218, R0), (224, R0)])
    for s, nm in SIDES:
        rots(c, {f"b3b_wing_{nm}": [(0, Z), (20, M((0, 12, 26), s)), (176, M((0, 12, 26), s)), (178, M((0, -10, -6), s), "in"),
                                    (180, M((0, 16, 32), s), "snap"), (192, M((0, 18, 36), s), "snap"), (210, Z), (224, Z)]})
    return finish(c)


FINALE_CLIPS = (anim_wing_gale, anim_crown_dive, anim_shadow_echo, anim_four_realm_beam, anim_final_ascension)
```

3. In `clips()` replace `            + [f() for f in ATTACK_CLIPS])` by `            + [f() for f in ATTACK_CLIPS] + [f() for f in FINALE_CLIPS])` and in its docstring `and the attacks made to his timings` by `and the attacks made to his timings, his ascended moves with them`.

The guard's own blade (`BASE` at both ends) and fist (`R0`) are the posture's: these clips start and end exactly on `idle_p5`'s first frame. Each settles by a few ticks before its end, as the base kit's do, so the frames an end blends from (its last `lead` + `CUT_MARGIN` ticks) are already in the guard.

What the dry run fixed in these keys (keep it if you refine them): `SKY_FIST` sits at x -9, not -7.5 (nearer, the hilt goes through his crown; Task 19's clips use it too); `shadow_echo` and `final_ascension` key the neck, never the head (the bake refuses a head's x/y rotation outside `Clip.HEAD_FREE`, the scenes and the stagger, since GeckoLib's look overwrites it); `crown_dive` keeps his hips level on the rise (lifting them put his crown into the raised pommel), leans 12, not 22, in the plunge, and holds the fist further out before him (z -13 to -14); `four_realm_beam` draws the blade back wide (the tick-10 fist at x -12) and sweeps with the fist 14 before him, clear of the breastplate; `final_ascension` gathers further out (`gather` at (-9, 35, -7)). The worst depths there: 0.44, 0.63 and 0.45, under the body check's tolerance.

- [ ] **Step 5: Build, and the cut pops**

With Step 4's keys every new clip passes its own checks, and the dry run's export then refuses exactly three cut seams: `cut attack.four_realm_beam (clip tick 0) to stagger` (3.82 deep at tick 5.25), `cut attack.final_ascension (clip tick 0) to stagger` (2.98 deep at tick 174) and `... to death` (1.09 deep at tick 169.25). A cut from a mid-swing frame into the stagger's rest grip, or into the death's lifted blade, can sweep the two-block blade through his legs: the trade-off B3a took, a pop. So, before the build, add to `FirstAscendant.CUT_POPS` (the map is sorted: place them anywhere in the `Map.ofEntries`):

```java
            Map.entry("attack.four_realm_beam", List.of("stagger")),
            Map.entry("attack.final_ascension", List.of("stagger", "death")),
```

Then regenerate the timings (`./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`).

Run, from `tools/art/bosses`: `python -B first_ascendant.py --preview 2>&1 | tail -12`
Expected: it writes the file; the summary lines read `blends, cut (33)`, `cut seams popped (FirstAscendant.CUT_POPS): 54` (Task 17's 51 and these three) and `seam windows (11)` (unchanged), with no loop, end or window failure, then `validate ok: 37 bones; [...]` with the five new clips in the list.

If it stops anyway (a refinement of yours, or a difference the dry run did not see), as in Task 17: for every failing seam of kind `cut` from one of the five new clips into `stagger` or `death`, add that scene to the clip's entry in `CUT_POPS` (a new `Map.entry("attack.<id>", List.of(...))` for a clip without one), regenerate the timings and build again, until the file is written. **Any other failure is a pose to fix:**
- the bake's refusal of a head key (`attack.<id>: head rotation x/y (up to ... deg) would be overwritten by GeckoLib's look; key it on the neck`): move the keys to the `neck`;
- a blade in his body inside a clip (`blade_check`: `attack.<id>: the blade goes ... into his body at tick ...`), or as GeckoLib plays the file (`as GeckoLib plays the file, the blade goes into the floor or his body: attack.<id>: ... into his body (clip tick ...)`): move the fist (`At`) or the blade (`Aim`) of the keys around that tick clear of him (the bones it meets: his pauldrons, crown and head, or `plate_chest`, which the check counts as his body even though stage 5 hides it);
- a key the IK misses (`the right fist misses its place by ...`): move its `At` target a unit toward his shoulder;
- a `loop` seam (a loop into a new clip's first frame: that clip does not start on idle_p5's), an `end` seam (a clip not back in its guard in its end window), the base-pose contract (`does not start/end on idle_p5's base pose`).

Fix the keys of the clip named; keep every window and beat.

Write the clips that gained pops into `t18/pops.txt` (on these keys: `attack.four_realm_beam`, `attack.final_ascension`).

Open `tools/art/bosses/preview/first_ascendant_ascended.png` with the Read tool: unchanged from Task 17 (it shows `idle_p5`).

Run, from `tools/art/bosses`: `python -B validate.py | tail -3`
Expected: `0 errors, 0 warnings`.

- [ ] **Step 6: The E4h proof**

Run: `bash /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t18/regen.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t18/regen.log`
Expected: `14`.

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/e4h_hash.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t18/after.sha; diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t18/before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t18/after.sha | grep "^[<>]" | sed 's/^. [0-9a-f]*  //' | sort -u`
Expected: exactly

```
src\main\resources\assets\celestialascent\animations\entity\first_ascendant.animation.json
tools\art\timings\first_ascendant.json
```

If anything else differs, stop and report it.

- [ ] **Step 7: The GameTests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_art:|^b3a_art:|^b3b_(moves|shadow|beam|ultimate):|animationsetscomplete|spinningbonesareneverkeyed|timingsfilesarecurrent'`
Expected: `All 29 required tests passed :)` (b3b_art 4, b3a_art 7, b3b_moves 6, b3b_shadow 3, b3b_beam 2, b3b_ultimate 4, the three named): the five moves play their clips and do as before.

- [ ] **Step 8: Mutation checks**

1. In `AscendedMoves` make `DIVE_PLUNGE = 5`, regenerate the timings (`-PwriteTimings`), and run, from `tools/art/bosses`: `python -B first_ascendant.py 2>&1 | tail -2`. Expected: `AssertionError: attack.crown_dive plunge: the clip is authored for [22], Java has [23]: retime it`. Restore, regenerate the timings, rebuild (the file as in Step 6).
2. Put `.noAnimation()` back on `wing_gale`. Run `^b3a_art:`. Expected: FAIL in `everyClipOfHisSetIsThere` (`his seventeen animated attacks, each with its own clip: expected 17 but was 16`). Restore.

- [ ] **Step 9: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1879 required tests passed :)`.

- [ ] **Step 10: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: ` M` for `AscendedMoves.java`, `LastAscension.java`, `FirstAscendant.java`, `AscendantLookTests.java`, `first_ascendant_anims.py`, the animation file and his timings.

- [ ] **Step 11: Encodings check** (header), with `t18` (every changed file LF).

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3b\t18\msg.txt`:

```
B3b Task 18: the clips of his five ascended moves

Wing Gale (the wings drawn back and beaten forward), Crown Dive (the
blade overhead as he rises, swung down point first on the plunge),
Shadow Echo (the left hand raised and clenched), Four Realm Beam (the
blade levelled from his chest and following the beam's foot across)
and the Last Ascension (arms spread and the blade to the sky through
the charge, flung wide on each wave): each as long as its attack, on
his ascended guard with his feet hanging, their inner beats read from
Java. Every other boss, minion and titan byte-identical.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant src/main/java/com/celestialascent/test/AscendantLookTests.java tools/art/bosses/first_ascendant_anims.py src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json tools/art/timings/first_ascendant.json && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t18/msg.txt`


### Task 19: The four giants' clips; every attack of his has its own

**Spec:** §2.4 ("each its own attack with its own clip"), §4.3. **Decisions:** H, E4h proof. **Coordinator's answers:** A3 (nine stage-5 clips, Task 18's five and these four; his 21 attacks, the knight's 12 and his ascended form's 9: decisions H's "10" and M's "22" miscounted, these numbers stand), A7 (the strongest implementer, a generous budget; the keys below, the three pops of Step 5, its build summary and the docstring's counts are what the sandbox dry run passed with: Phase H's note above Task 16).

The four giant variants get their clips and lose `noAnimation()`: every attack of his (21) then plays its own clip, and `everyClipOfHisSetIsThere` is strict again. Each follows its realm move's clip (B3a's), on his ascended guard with his feet hanging, to its own windows, its inner beats read from Java:

| Clip | Windows | Beats (Java) | What he does |
|---|---|---|---|
| `attack.elemental_cascade_giant` | 24+32+14 | circles 24, 34, 44, 54 | the blade raised overhead in both hands (16), driven down before him on the first circle (24), held point down while the circles cascade, his body pulsing with each; the guard back by 66 |
| `attack.starfall_giant` | 18+30+14 | waves 18, 32, 46 | the blade to the sky from 10, pumped on each wave as the left hand sweeps down toward the marked islands (to his left, before him, to his right); the guard back by 58 |
| `attack.blink_chain_giant` | 20+24+18 | blinks 20, 30, 40 | B3a's Blink Chain four ticks earlier: three dash-cuts, alternating sides; the guard back by 58 |
| `attack.void_grasp_giant` | 14+62+16 | slash 74 | the left hand reaching out open on the impact (14), closed (16) and hauling back to his hip through the pull while the blade is drawn back level past his right side, the ring slash round him on the slash (74); the guard back by 88 |

The optional polish of decision H (removing his 11 sub-frame seam windows through an export hook) is not planned: the hook would sit in the shared export, which every boss's byte-identical proof rests on, and the windows stay within what B3a measured and accepted (planner's note 15).

**Files:**
- Modify: `src/main/java/com/celestialascent/ascendant/finale/GiantMoves.java` (LF: four `noAnimation()` removed)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: four beats exported; `CUT_POPS`: three entries, Step 5)
- Modify: `tools/art/bosses/first_ascendant_anims.py` (LF: four clips, `GIANT_CLIPS`, `clips`, the docstring's counts)
- Regenerated: `.../animations/entity/first_ascendant.animation.json`, `tools/art/timings/first_ascendant.json`
- Modify (test, LF): `src/main/java/com/celestialascent/test/AscendantLookTests.java` (`everyClipOfHisSetIsThere`: strict, 21)

- [ ] **Step 1: The "before" hashes**

Run: `mkdir -p /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t19 && python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/e4h_hash.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t19/before.sha`

- [ ] **Step 2: The failing test**

In `AscendantLookTests.everyClipOfHisSetIsThere` replace the loop and the two assertions after it (Task 8's form):

```java
        int unanimated = 0;
        for (BossAttack a : k.moveset()) {
            if (!a.isAnimated()) {
                // a move of his ascended form whose clip is not made yet: stage 5 only, and it plays none
                h.assertTrue(a.allowedIn(FirstAscendant.ASCENDED) && !a.allowedIn(FirstAscendant.VOID), a.id + " plays no clip: a stage-5 move only");
                unanimated++;
                continue;
            }
            Float ticks = clips.get("attack." + a.id);
            if (ticks == null || Math.round(ticks) != a.duration()) missing.add("attack." + a.id + " (" + ticks + " for " + a.duration() + ")");
        }
        CoreTests.eq(h, List.of(), missing, "his clips");
        CoreTests.eq(h, 17, k.moveset().size() - unanimated, "his seventeen animated attacks, each with its own clip");
```

by

```java
        for (BossAttack a : k.moveset()) {
            h.assertTrue(a.isAnimated(), a.id + " plays a clip");
            Float ticks = clips.get("attack." + a.id);
            if (ticks == null || Math.round(ticks) != a.duration()) missing.add("attack." + a.id + " (" + ticks + " for " + a.duration() + ")");
        }
        CoreTests.eq(h, List.of(), missing, "his clips");
        CoreTests.eq(h, 21, k.moveset().size(), "his twenty-one attacks: the knight's twelve, his ascended form's nine");
```

In `GiantMoves.java` delete `.noAnimation()` from the four registrations.

Run: `./gradlew runGameTestServer -PtestOnly='^b3a_art:|animationsetscomplete'`
Expected: 2 failures: `animationSetsComplete` (lacks the four giant clips) and `everyClipOfHisSetIsThere` (the four missing).

- [ ] **Step 3: The beats from Java**

In `FirstAscendant.exportTimings`, after the Last Ascension's beat (Task 18) add:

```java
        x.beat("attack.elemental_cascade_giant", "circles", every(GiantMoves.CASCADE_WINDUP, GiantMoves.CASCADE_EVERY, 4));
        x.beat("attack.starfall_giant", "waves", every(GiantMoves.STARFALL_WINDUP, GiantMoves.STARFALL_EVERY, GiantMoves.STARFALL_WAVES));
        x.beat("attack.blink_chain_giant", "blinks", every(GiantMoves.BLINK_WINDUP, GiantMoves.BLINK_EVERY, GiantMoves.BLINKS));
        x.beat("attack.void_grasp_giant", "slash", GiantMoves.GRASP_WINDUP + GiantMoves.GRASP_PULL);
```

and in its javadoc replace `the beam's quarters and the Last Ascension's waves` by `the beam's quarters, the Last Ascension's waves and the giants' circles, waves, blinks and slash`.

Run: `./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`
Expected: his timings name the four giant clips, their `tierThreeStages` (`[5]`) and the four beats.

- [ ] **Step 4: The clips**

In `tools/art/bosses/first_ascendant_anims.py`, after `FINALE_CLIPS = (...)` add:

```python


def anim_elemental_cascade_giant():
    """Fourfold Cascade, giant: the blade raised overhead in both hands (16), then driven down before him, point first,
    on the first circle (24, Java's beats: one every 10); held there while the four circles cascade over the islands, his
    trunk pulsing down with each (34, 44, 54); pulled up and back into his guard by 66."""
    c = attack_clip("elemental_cascade_giant", 24, 32, 14, ends=(4, 66))
    circles = ATTACKS.beat(c.name, "circles", (24, 34, 44, 54))
    hold_guard(c)
    torso = [(0, Z), (16, (-10, 0, 0)), (20, (0, 0, 0), "in"), (24, (10, 0, 0), "lin")]
    hip = [(0, Z), (16, (0, 0.6, 0)), (20, (0, 0, -0.2), "in"), (24, (0, -1.6, -0.6), "lin")]
    for at in circles[1:]:
        torso += [(at - 3, (8, 0, 0)), (at, (12, 0, 0), "out")]
        hip += [(at - 3, (0, -1.2, -0.6)), (at, (0, -1.7, -0.6), "out")]
    rots(c, {"torso": torso + [(58, (8, 0, 0)), (66, Z), (70, Z)],
             "neck": [(0, Z), (16, (8, 0, 0)), (24, (-14, 0, 0), "lin"), (56, (-12, 0, 0)), (66, Z), (70, Z)]})
    hip_t = T(*(hip + [(58, (0, -1.2, -0.6)), (66, Z), (70, Z)]))
    legs(c, hip=hip_t, feet=hover_feet(follow=hip_t))
    over, oc = Plane((0, 0, -1), (0, -1, 0)), SLAM_C
    down = Aim((0.0, -0.75, -0.66), (1, 0, 0))
    arm(c, "right", [(0, R0), (8, At((-11, 37, -7), (-150, 0, 20, -60))), (16, over.fist(oc, 11.5, -105, (-170, 0, 0, -50))),
                     (20, At((-6.5, 36, -13.5), (-120, 0, 0, -20)), "in"),
                     (24, At((-5, 29, -14), (-85, 0, 0, 0)), "lin"), (56, At((-5, 29, -14), (-85, 0, 0, 0))),
                     (60, At((-11, 29, -10), (-60, 0, 20, -20))), (66, R0), (70, R0)])
    blade(c, [(0, BASE), (8, Aim((-0.5, 0.8, -0.3))), (16, over.aim(-110)), (20, Aim((0, -0.3, -0.95)), "in"), (24, down, "lin"),
              (56, down), (60, Aim((-0.75, -0.25, -0.6))), (66, BASE), (70, BASE)])
    hilt(c, [(0, R0), (10, ((-150, 0, -10), (-50, 0, 0))), (56, ((-90, 0, 20), (-30, 0, 0))), (66, R0), (70, R0)], (12, 56),
         (-110, 0, 30, -40))
    return finish(c)


def anim_starfall_giant():
    """Starfall, giant: the blade raised to the sky from 10 through the whole fall; on each wave (18, 32, 46, Java's beats)
    it is pumped skyward as he arches, and his open left hand sweeps down toward the marked islands (to his left, before
    him, to his right); the guard back by 58."""
    c = attack_clip("starfall_giant", 18, 30, 14, ends=(4, 58))
    waves = ATTACKS.beat(c.name, "waves", (18, 32, 46))
    hold_guard(c)
    pump = At((-10, 48, -2), (-178, 0, 12, -4))
    high = At((-10.5, 45, -1.5), (-170, 0, 15, -20))
    right, blades = [(0, R0), (10, high)], [(0, BASE), (10, SKY)]
    torso, hip = [(0, Z), (10, (-6, 0, 0))], [(0, Z), (10, (0, 0.4, 0))]
    raised = ((-150, 0, -30), (-20, 0, 0))
    left = [(0, R0), (10, raised)]
    for at, (reach, yaw) in zip(waves, ((((-40, 0, -50), (-10, 0, 0)), 14), (((-70, 0, -10), (-10, 0, 0)), 0),
                                        (((-60, 0, 20), (-20, 0, 0)), -14))):
        right += [(at - 3, high), (at, pump, "out"), (at + 6, high)]
        blades += [(at - 3, SKY), (at, SKY, "out"), (at + 6, SKY)]
        torso += [(at - 3, (2, 0, 0)), (at, (-14, 0, 0), "out"), (at + 6, (6, yaw, 0), "out"), (at + 10, (0, yaw * 0.4, 0))]
        hip += [(at - 3, (0, -0.6, 0)), (at, (0, 0.6, 0), "out"), (at + 6, (0, -0.4, 0)), (at + 10, (0, 0, 0))]
        left += [(at - 3, raised), (at + 6, reach, "out"), (at + 10, raised)]
    rots(c, {"torso": torso + [(58, Z), (62, Z)], "neck": [(0, Z), (10, (6, 0, 0)), (50, (6, 0, 0)), (58, Z), (62, Z)]})
    hip_t = T(*(hip + [(58, Z), (62, Z)]))
    legs(c, hip=hip_t, feet=hover_feet(follow=hip_t))
    arm(c, "right", right + [(54, At((-11, 39, -6), (-140, 0, 10, -60))), (58, R0), (62, R0)])
    blade(c, blades + [(54, Aim(_phase_mid(3))), (58, BASE), (62, BASE)])
    arm(c, "left", left + [(58, R0), (62, R0)])
    return finish(c)


def anim_blink_chain_giant():
    """Blink Chain, giant: B3a's Blink Chain four ticks earlier (its blinks at 20, 30, 40, Java's beats): from a low draw
    past his right hip a level dash-cut across to his left, a rising cut from there up to his right, then down from high
    on his right across to his left; from his ascended guard, his feet hanging, and back to it by 58."""
    c = attack_clip("blink_chain_giant", 20, 24, 18, ends=(6, 58))
    ATTACKS.beat(c.name, "blinks", (20, 30, 40))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (6, (6, 24, 0)), (16, (10, 30, 0)), (18, (10, 12, 0), "in"), (20, (12, -22, 0), "lin"),
                  (22, (12, -26, 0), "out"), (27, (10, -26, 0)), (28, (6, -10, 0), "in"), (30, (-2, 12, 0), "lin"),
                  (32, (-4, 18, 0), "out"), (37, (-4, 22, 0)), (38, (0, 8, 0), "in"), (40, (8, -14, 0), "lin"),
                  (43, (9, -20, 0), "out"), (46, (9, -20, 0)), (58, Z), (62, Z)],
        "neck": [(0, Z), (6, (-6, -8, 0)), (16, (-8, -14, 0)), (20, (-10, 12, 0), "lin"), (27, (-6, 14, 0)),
                 (30, (0, -6, 0), "lin"), (37, (2, -10, 0)), (40, (-6, 6, 0), "lin"), (46, (-6, 10, 0)), (58, Z), (62, Z)],
    })
    hip = T((0, Z), (6, (0, -0.6, 0.2)), (16, (0, -1.0, 0.6)), (20, (0, -1.2, -0.8), "lin"), (27, (0, -0.8, -0.4)),
            (30, (0, -0.6, -0.8), "lin"), (37, (0, -0.4, -0.2)), (40, (0, -1.0, -1.0), "lin"), (46, (0, -1.0, -1.0)), (58, Z),
            (62, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    hz, hc = Plane((0, -0.15, -1), (1, 0, 0)), (0, 28, -1.5)
    hc_draw = (0, 26.5, -1.5)
    rise, rc = Plane((0, 0, -1), (-0.7, 0.7, 0)), (-3, 30, -4.5)   # the cuts' arcs a little before B3a's (no crouch)
    fore, fc = Plane((0, 0, -1), (0.7, -0.7, 0)), (-3, 31, -5)
    arm(c, "right", [(0, R0), (3, At((-12, 26, -6), (-40, 0, 30, -40))), (6, At((-10.5, 24.5, 3.5), (20, 0, 25, -40))),
                     (16, At((-10, 23.5, 4.5), (25, 0, 25, -40))), (18, hz.fist(hc_draw, 13, -80, (-80, 0, 30, -10)), "in"),
                     (19, hz.fist(hc, 13.5, -32, (-85, 0, 10, 0)), "lin"), (20, hz.fist(hc, 13, 15, (-85, 0, -20, 0)), "lin"),
                     (22, At((5, 25, -10.5), (-70, 0, -50, -10)), "out"),
                     (27, rise.fist(rc, 12.5, -58, (-50, 0, -45, 0))), (28, rise.fist(rc, 10, -5, (-80, 0, -10, 0)), "in"),
                     (30, rise.fist(rc, 10, 45, (-120, 0, 15, -10)), "lin"), (32, rise.fist(rc, 10, 68, (-135, 0, 20, -20)), "out"),
                     (37, fore.fist((-3.5, 31, -7), 10, -120, (-150, 0, 10, -110))), (38, fore.fist(fc, 10, -40, (-120, 0, 10, -40)), "in"),
                     (40, fore.fist(fc, 13.5, 30, (-70, 0, -40, 0)), "lin"), (43, fore.fist(fc, 13.5, 46, (-55, 0, -45, 0)), "out"),
                     (46, fore.fist(fc, 13.5, 46, (-55, 0, -45, 0))), (52, At((-11.5, 28, -11), (-60, 0, 20, -20))), (58, R0),
                     (62, R0)])
    blade(c, [(0, BASE), (3, Aim((-0.95, 0.2, -0.2))), (6, hz.aim(-150)), (16, hz.aim(-155)), (18, hz.aim(-95), "in"),
              (19, hz.aim(-40), "lin"), (20, hz.aim(15), "lin"), (22, hz.aim(62), "out"), (27, rise.aim(-58)), (28, rise.aim(-5), "in"),
              (30, rise.aim(45), "lin"), (32, rise.aim(72), "out"), (37, fore.aim(-125)), (38, fore.aim(-40), "in"),
              (40, fore.aim(30), "lin"), (43, fore.aim(48), "out"), (46, fore.aim(48)), (52, Aim((-0.6, -0.3, -0.74))),
              (58, BASE), (62, BASE)])
    arm(c, "left", [(0, R0), (6, ((-20, 0, -10), (-30, 0, 0))), (20, ((30, 0, -20), (-20, 0, 0)), "lin"),
                    (27, ((24, 0, -16), (-30, 0, 0))), (30, ((-15, 0, -10), (-25, 0, 0)), "lin"), (37, ((-25, 0, -8), (-25, 0, 0))),
                    (40, ((20, 0, -14), (-30, 0, 0)), "lin"), (46, ((20, 0, -14), (-30, 0, 0))), (58, R0), (62, R0)])
    return finish(c)


def anim_void_grasp_giant():
    """Void Grasp, giant: the left arm swings up and across before him, the hand open, its palm to his foes, and reaches
    on the impact (14); the hand closes (16) and hauls through the whole pull, drawn down and back to his left hip as the
    body coils and the blade is drawn back level past his right side (to 72); then the ring slash round him (74, Java's
    beat); the guard back by 88."""
    c = attack_clip("void_grasp_giant", 14, 62, 16, ends=(6, 88))
    ATTACKS.beat(c.name, "slash", (74,))
    hold_guard(c)
    rots(c, {
        "torso": [(0, Z), (12, (4, 26, 0)), (14, (6, 28, 0), "out"), (70, (6, 32, 0)), (72, (6, 14, 0), "in"),
                  (74, (8, -20, 0), "lin"), (77, (8, -30, 0), "out"), (80, (8, -30, 0)), (88, Z), (92, Z)],
        "neck": [(0, Z), (14, (-6, -16, 0)), (70, (-6, -22, 0)), (74, (-8, 10, 0), "lin"), (80, (-8, 14, 0)), (88, Z), (92, Z)],
    })
    hip = T((0, Z), (14, (0, -0.4, 0.2)), (70, (0, -0.8, 0.6)), (74, (0, -1.0, -0.4), "lin"), (80, (0, -1.0, -0.4)), (88, Z),
            (92, Z))
    legs(c, hip=hip, feet=hover_feet(follow=hip))
    hz, hc = Plane((0, -0.05, -1), (1, 0, 0)), (0, 28, -1.5)   # the ring slash's arc (no crouch: clear of his chest)
    arm(c, "right", [(0, R0), (12, At((-10.5, 24.5, 4), (20, 0, 25, -40))), (70, At((-10, 23.5, 5.5), (25, 0, 25, -40))),
                     (72, hz.fist(hc, 13.5, -85, (-80, 0, 30, -10)), "in"), (74, hz.fist(hc, 13.5, 5, (-85, 0, -20, 0)), "lin"),
                     (77, At((5, 25, -10.5), (-70, 0, -50, -10)), "out"), (80, At((5, 25, -10.5), (-70, 0, -50, -10))),
                     (84, At((-11, 28, -11), (-60, 0, 20, -20))), (88, R0), (92, R0)])
    blade(c, [(0, BASE), (12, hz.aim(-158)), (70, hz.aim(-168)), (72, hz.aim(-100), "in"), (74, hz.aim(10), "lin"),
              (77, hz.aim(62), "out"), (80, hz.aim(62)), (84, Aim((-0.6, -0.3, -0.74))), (88, BASE), (92, BASE)])
    arm(c, "left", [(0, R0), (8, At((16, 35.5, -4), (-80, 0, -70, -10))), (12, At((7, 38.5, -13), (-120, 0, 0, -10))),
                    (14, At((2, 39, -15.5), (-130, 0, 25, -5)), "out"), (18, At((3, 37.5, -14.5), (-125, 0, 20, -20))),
                    (44, At((8, 32.5, -10), (-80, 0, 0, -60))), (70, At((9.5, 28.5, -6.5), (-40, 0, 0, -80))),
                    (74, ((30, 0, -20), (-20, 0, 0)), "lin"), (80, ((30, 0, -20), (-20, 0, 0))), (88, R0), (92, R0)])
    c.rot("left_hand", K((0, Z), (8, (-30, 0, 0)), (12, (-60, 0, 0)), (14, (-65, 0, 0), "out"), (15, (-60, 0, 0)),
                        (17, (10, 0, 0), "snap"), (22, Z), (92, Z)))
    return finish(c)


GIANT_CLIPS = (anim_elemental_cascade_giant, anim_starfall_giant, anim_blink_chain_giant, anim_void_grasp_giant)
```

In `clips()` replace `+ [f() for f in FINALE_CLIPS])` by `+ [f() for f in FINALE_CLIPS] + [f() for f in GIANT_CLIPS])`.

(`hilt` puts the left fist on the hilt for a two-handed blow, as in Elemental Cascade: its window (12, 56) and its guess as B3a's.)

What the dry run fixed in these keys (keep it if you refine them):
- **The cascade giant** cannot grip the hilt with both hands at the sky: with the right fist at `SKY_FIST` the hilt sits about 22 from his left shoulder, beyond the left arm's reach (the IK refused it: `attack.elemental_cascade_giant t12: the left fist misses the hilt by 0.61`). So the blade goes up in the slam's plane, as B3a's Elemental Cascade raises it (`over`, `SLAM_C`), the hilt is taken from 12, and he leans 10 rather than 16 into the circles so the pommel stays clear of his chest. Worst depth 0.70.
- **The starfall giant** raises the blade from B3a's Starfall fist (`high`), not from `SKY_FIST`, and pumps from x -10: nearer, the hilt meets his crown and head. Worst 0.27.
- **The blink giant** cuts its three arcs a little before B3a's (`hc`, `hc_draw` at z -1.5; `rc`, `fc` and the tick-37 fist forward of `RISE_C`, `FORE_C`, `FORE_C_UP`): the crouched knight's arcs pass through `plate_chest` on a giant that does not crouch. Worst 0.28.
- **The grasp giant**'s left-arm targets sit 1.5 higher than B3a's (B3a's were authored on the Void crouch, hip -1.8; without it the IK missed: `attack.void_grasp_giant t70: the left fist misses its place by 0.82`), and its ring slash's arc is forward too (`hc` at z -1.5). Worst 0.29.

- [ ] **Step 5: Build, and the cut pops**

With Step 4's keys every giant clip passes its own checks (its IK, `blade_check`, the file as played), and the dry run's export then refuses exactly four cut seams: `attack.elemental_cascade_giant` into the stagger (1.88 deep) and into the death (0.98), `attack.blink_chain_giant` into the stagger (0.93) and `attack.void_grasp_giant` into the stagger (4.09). So, before the build, add to `FirstAscendant.CUT_POPS` (anywhere in the sorted map's `Map.ofEntries`):

```java
            Map.entry("attack.elemental_cascade_giant", List.of("stagger", "death")),
            Map.entry("attack.blink_chain_giant", List.of("stagger")),
            Map.entry("attack.void_grasp_giant", List.of("stagger")),
```

Then regenerate the timings (`./gradlew runGameTestServer -PwriteTimings -PtestOnly='timingsfilesarecurrent'`).

Run, from `tools/art/bosses`: `python -B first_ascendant.py --preview 2>&1 | tail -12`
Expected: it writes the file; the summary lines read `blends, loop (118)`, `cut (37)`, `end (103)`, `cut seams popped (FirstAscendant.CUT_POPS): 58` (Task 18's 54 and these four) and `seam windows (11)` (unchanged, no new window), then `validate ok: 37 bones; [...]` with all 21 attack clips in the list.

If it stops anyway (a refinement of yours, or a difference the dry run did not see), as in Task 18: a `cut` from one of the four new clips into `stagger` or `death` that the check refuses goes into `CUT_POPS` (regenerate the timings, rebuild); any other failure is a pose to fix in the clip it names, among them the IK's `attack.<id> t<tick>: the left fist misses the hilt by ...` or `... misses its place by ...` (move that `At` target toward his shoulder, or the right fist toward the left, so the grip is within reach), and `blade_check`'s or the played file's `into his body` (move the fist or the blade clear of his crown, head, pauldrons or `plate_chest`). Write the clips that gained pops into `t19/pops.txt` (on these keys: `attack.elemental_cascade_giant`, `attack.blink_chain_giant`, `attack.void_grasp_giant`).

Then the module docstring's counts in its "Blends between clips" paragraph: the build's summary prints `blends, cut (<n>)` (the cut seams it checked) and `cut seams popped (FirstAscendant.CUT_POPS): <p>`; on these keys n = 37 and p = 58. Replace `which clears 22 of the 63 cut seams with the realm changes' and the stagger's own first frames. The other 41 the Java side pops instead of blending` by `which clears 37 of the 95 cut seams with the realm changes', the break's and the stagger's own first frames. The other 58 the Java side pops instead of blending` (if a refinement of yours changed the summary, its numbers: `<n>` of the `<n + p>`, the other `<p>`; the old words span a line break after `with the`: match across it and rewrap the paragraph at 120), and after the sentence that ends `(the crescent into the stagger).` add ` His break's cuts and his ascended moves' cuts into the stagger and the death pop where the check refuses them.`

Run the build again (the docstring is not in the file: the hashes do not change), then from `tools/art/bosses`: `python -B validate.py | tail -3`
Expected: `0 errors, 0 warnings` (the walks' planted feet at 0.6 to 0.9 % in its lines), and from `tools/art`: `python -B -m unittest animkit.test_attacks animkit.test_euler animkit.test_played animkit.test_rig`: `Ran 70 tests`, `OK`.

- [ ] **Step 6: The E4h proof**

Run: `bash /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/regen_all.sh > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t19/regen.log 2>&1; grep -c "exit 0" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t19/regen.log`
Expected: `14`.

Run: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/e4h_hash.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t19/after.sha; diff /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t19/before.sha /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t19/after.sha | grep "^[<>]" | sed 's/^. [0-9a-f]*  //' | sort -u`
Expected: exactly his animation file and his timings, as in Task 18. If anything else differs, stop and report it.

- [ ] **Step 7: The GameTests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_art:|^b3a_art:|^b3b_giants:|animationsetscomplete|spinningbonesareneverkeyed|timingsfilesarecurrent'`
Expected: `All 19 required tests passed :)` (b3b_art 4, b3a_art 7, b3b_giants 5, the three named).

- [ ] **Step 8: Mutation checks**

1. In `GiantMoves` make `BLINK_EVERY = 11`, regenerate the timings, build. Expected: `AssertionError: attack.blink_chain_giant blinks: the clip is authored for [20, 30, 40], Java has [20, 31, 42]: retime it`. Restore, regenerate, rebuild (the file as in Step 6).
2. Put `.noAnimation()` back on `void_grasp_giant`. Run `^b3a_art:`. Expected: FAIL in `everyClipOfHisSetIsThere` (`void_grasp_giant plays a clip`). Restore.

- [ ] **Step 9: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1879 required tests passed :)`.

- [ ] **Step 10: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: ` M` for `GiantMoves.java`, `FirstAscendant.java`, `AscendantLookTests.java`, `first_ascendant_anims.py`, the animation file and his timings.

- [ ] **Step 11: Encodings check** (header), with `t19` (every changed file LF).

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3b\t19\msg.txt`:

```
B3b Task 19: the four giants' clips; all 21 attacks have their own

Fourfold Cascade (the blade driven down on the first circle, his body
pulsing with each), Starfall (the blade to the sky, pumped on each wave
as the left hand calls the stars down), Blink Chain (B3a's three dash-
cuts, four ticks earlier) and Void Grasp (the reach, the haul through
the pull, the ring slash), each to its giant's windows and Java's
beats, on his ascended guard. His clip set is strict again: every one
of his 21 attacks plays its own clip. Every other boss, minion and
titan byte-identical.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/ascendant src/main/java/com/celestialascent/test/AscendantLookTests.java tools/art/bosses/first_ascendant_anims.py src/main/resources/assets/celestialascent/animations/entity/first_ascendant.animation.json tools/art/timings/first_ascendant.json && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t19/msg.txt`


---

## Phase I: his voice, the Codex, the Great Rush's last act

### Task 20: His lines under the card, the realm cards dropped, the ascended hint

**Spec:** §2.6 (six lines, a subtitle under the title card, EN and DE, never longer scenes; veterans and rushes see them). **Decisions:** I (no payload change: the client picks a line by boss, scene and stage; the table in one place, read by `SceneOverlay`; a fourth row that wraps at the band's width, the band grown, a test against the width in both languages; the realm cards dropped; `hint.ascended`; the number rules).

- **`boss/SceneLines`** (common code, so the GameTests read it): the table by boss path. For him: the INTRO line 1, the TRANSITION into stage index 1 to 4 lines 2 to 5 (Ender, Stars, Void, his break), the DEATH line 6; every other boss none. Keys `boss.celestialascent.first_ascendant.line.<n>`. It also holds the card's wrap width (`wrapWidth`, the band's width less its padding), the narrowest card's (`MIN_WRAP`, a GUI 320 wide) and the rows a line may take there (`MAX_ROWS`), which the test measures every line against with the default font's own widths (`test/FontWidths`, as the altar's layout tests do; italics draw at the same advance).
- **`SceneOverlay`** draws the line in italics as a fourth row under the card (under the main line where the card has no third, the death's), wrapped at `wrapWidth`, and grows the band by its rows. With cinematic scenes off there is no card, so no line (as built). The veterans' and a rush's short intros are INTRO scenes: they show line 1.
- **The lines** are the spec's drafts, without the quotation marks of the spec's table (the italics mark them as spoken).
- **The realm cards** `boss.celestialascent.first_ascendant.realm.<key>` go (B3a decision 12: the TRANSITION card and the bar read the stage names, which carry the same names).
- **`hint.ascended`** ("Take to the sky, or leap between the islands" / "Steig in die Lüfte oder spring von Insel zu Insel") comes once, on the action bar of the players near him, on his first step after the break's scene in which he went through it (`Finale.step`): after the sky's line.

`AscendantTextTests.KEYS`: 61 − 4 realm cards + 6 lines + 1 hint = 64.

**Files:**
- Create: `src/main/java/com/celestialascent/boss/SceneLines.java` (LF)
- Modify: `src/main/java/com/celestialascent/client/SceneOverlay.java` (CRLF: the line's row)
- Modify: `src/main/java/com/celestialascent/ascendant/finale/Finale.java` (LF: the hint)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (CRLF: six lines and the hint added, four realm cards gone)
- Modify: `src/main/java/com/celestialascent/test/AscendantTextTests.java` (LF: `KEYS` 64, `REALM_CARDS` gone)
- Modify: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json` (runData)
- Test: `src/main/java/com/celestialascent/test/SceneLineTests.java` (new, LF, batch `b3b_texts`, 3 tests)

- [ ] **Step 1: The failing tests**

Create `src/main/java/com/celestialascent/test/SceneLineTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.SceneLines;
import com.celestialascent.boss.difficulty.BossReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** His lines under the scene card and the ascended hint (spec §2.6; decision I). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SceneLineTests {
    static final String TEXTS = "b3b_texts";
    static final ResourceLocation HIM = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");
    static final String ASCENDED_HINT = "message.celestialascent.hint.ascended";

    private static String line(int n) {
        return "boss.celestialascent.first_ascendant.line." + n;
    }

    /**
     * The table: his intro line 1 (whatever the stage: the veterans' and a rush's short intros too), the change into
     * Ender, Stars, Void and his break lines 2 to 5, his death line 6, nothing else (no line for a TRANSITION into stage
     * index 0 or past his fifth, none outside a scene); no other boss speaks. Each of his six in both languages.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS)
    public static void hisLinesByScene(GameTestHelper h) {
        CoreTests.eq(h, line(1), SceneLines.key(HIM, BossScene.INTRO, 0), "the intro");
        for (int stage = 1; stage <= FirstAscendant.ASCENDED; stage++) {
            CoreTests.eq(h, line(stage + 1), SceneLines.key(HIM, BossScene.TRANSITION, stage), "the change into stage index " + stage);
        }
        CoreTests.eq(h, line(6), SceneLines.key(HIM, BossScene.DEATH, FirstAscendant.ASCENDED), "the death in stage 5");
        CoreTests.eq(h, line(6), SceneLines.key(HIM, BossScene.DEATH, 0), "a death anywhere");
        h.assertTrue(SceneLines.key(HIM, BossScene.TRANSITION, 0) == null, "no change into stage index 0");
        h.assertTrue(SceneLines.key(HIM, BossScene.TRANSITION, 5) == null, "no stage past his fifth");
        h.assertTrue(SceneLines.key(HIM, BossScene.NONE, 0) == null, "no line outside a scene");
        for (String id : BossReference.BOSSES) {
            if (id.equals("first_ascendant")) continue;
            ResourceLocation other = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id);
            for (BossScene s : BossScene.values()) {
                for (int stage = 0; stage <= 4; stage++) h.assertTrue(SceneLines.key(other, s, stage) == null, id + " speaks no line");
            }
        }
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (int n = 1; n <= 6; n++) {
            h.assertFalse(en.getOrDefault(line(n), "").isBlank() || de.getOrDefault(line(n), "").isBlank(), "line " + n + " in both languages");
        }
        h.succeed();
    }

    /**
     * Every line, in both languages, takes at most MAX_ROWS rows at the narrowest card (a GUI 320 wide), measured with the
     * default font's own widths as Font.split wraps (FontWidths): the band grows by those rows and never more.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS)
    public static void hisLinesFitTheCard(GameTestHelper h) {
        CoreTests.eq(h, 2 * 160 - 24, SceneLines.MIN_WRAP, "the narrowest card: half 160 a side, less the padding");
        CoreTests.eq(h, SceneLines.MIN_WRAP, SceneLines.wrapWidth(160), "the overlay's wrap there");
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        for (int n = 1; n <= 6; n++) {
            for (Map<String, String> lang : java.util.List.of(en, de)) {
                String text = lang.get(line(n));
                int rows = FontWidths.lines(text, SceneLines.MIN_WRAP);
                h.assertTrue(rows >= 1 && rows <= SceneLines.MAX_ROWS, "line " + n + " takes " + rows + " rows: " + text);
            }
        }
        h.succeed();
    }

    /**
     * After his break the players near him are told how to reach him, once: not during the break's scene, on its end;
     * not again later.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TEXTS, timeoutTicks = 300)
    public static void theAscendedHintFollowsTheBreak(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, FirstAscendant.VOID);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        AscendantKitTests.target(h, k, p);
        long[] ended = {-1};
        boolean[] began = {false};
        h.runAfterDelay(3, () -> k.setHealth(k.getMaxHealth() * 0.39f));
        h.onEachTick(() -> {
            if (BreakTests.breakTick(k) >= 0) {
                began[0] = true;
                CoreTests.eq(h, 0, TrialTestKit.receivedCount(p, ASCENDED_HINT, true), "no hint during the break");
            } else if (began[0] && ended[0] < 0) {
                ended[0] = h.getTick();
            }
            if (ended[0] >= 0 && h.getTick() == ended[0] + 5) {
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, ASCENDED_HINT, true), "the hint after the break");
            }
            if (ended[0] >= 0 && h.getTick() == ended[0] + 60) {
                CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, ASCENDED_HINT, true), "once");
                h.succeed();
            }
        });
    }
}
```

In `AscendantTextTests.java`:

1. In `KEYS`, delete the four lines `"boss.celestialascent.first_ascendant.realm.elements",` to `"boss.celestialascent.first_ascendant.realm.void",`, change the comment above the knight's lines from `// the knight: his name, his stages, his realm cards (reserved: see REALM_CARDS), his items, his constellation,` to `// the knight: his name, his stages, his lines (SceneLines), his items, his constellation,`, and after `"boss.celestialascent.first_ascendant.stage5",` add:

```java
            "boss.celestialascent.first_ascendant.line.1",
            "boss.celestialascent.first_ascendant.line.2",
            "boss.celestialascent.first_ascendant.line.3",
            "boss.celestialascent.first_ascendant.line.4",
            "boss.celestialascent.first_ascendant.line.5",
            "boss.celestialascent.first_ascendant.line.6",
```

and after `"message.celestialascent.hint.seals",` (Task 14) add `"message.celestialascent.hint.ascended",`.
2. Delete the field `REALM_CARDS` with its javadoc, and in `everyLineOfHisIsInBothLanguages` delete the block

```java
        // Reserved, not read in B3a (REALM_CARDS): the stage names stand on the card and the bar.
        for (Realm r : Realm.values()) {
            h.assertTrue(KEYS.contains(REALM_CARDS + r.key()), "the reserved realm card of " + r);
        }
```

and in its place add:

```java
        // His lines (SceneLines): each scene's on the list; the realm cards are gone (the stage names stand on the card).
        for (int n = 1; n <= 6; n++) h.assertTrue(KEYS.contains("boss.celestialascent.first_ascendant.line." + n), "his line " + n);
        for (Realm r : Realm.values()) {
            h.assertFalse(en.containsKey("boss.celestialascent.first_ascendant.realm." + r.key()), "no realm card for " + r);
        }
```

3. `CoreTests.eq(h, 61, KEYS.size(), "the list's length");` becomes `CoreTests.eq(h, 64, KEYS.size(), "the list's length");`, and in the test's javadoc replace `the stage names 2 to 5, and the realm cards ({@link #REALM_CARDS}: reserved).` by `the stage names 2 to 5, and his six lines (SceneLines); the realm cards are gone.`

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_texts:|^b3a_texts:'`
Expected: compile errors: `com.celestialascent.boss.SceneLines` does not exist.

- [ ] **Step 2: `SceneLines`**

Create `src/main/java/com/celestialascent/boss/SceneLines.java` (LF):

```java
package com.celestialascent.boss;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * The lines a boss speaks under its scene card (spec §2.6; B3b decision I), in one place: by boss path, each scene (and
 * for a TRANSITION the stage index it goes into) with its line's number. The client picks the line from what the scene's
 * payload carries (the boss, the scene, the stage), so neither the payload nor the protocol changes. Only the First
 * Ascendant speaks: his intro (the veterans' and a rush's short one too), his three realm changes, his break, his death.
 * client.SceneOverlay draws it as a fourth row under the card, wrapped at {@link #wrapWidth}; a scene never lasts longer
 * for it. Common code: the texts' tests read the table and measure every line at {@link #MIN_WRAP}.
 */
public final class SceneLines {
    private SceneLines() {}

    /** One line: in {@code scene} (a TRANSITION's into stage index {@code stage}; -1: any stage), line {@code line}. */
    public record Cue(BossScene scene, int stage, int line) {}

    /** The table: each speaking boss's cues, by its entity path. */
    public static final Map<String, List<Cue>> LINES = Map.of("first_ascendant", List.of(
            new Cue(BossScene.INTRO, -1, 1),
            new Cue(BossScene.TRANSITION, 1, 2),
            new Cue(BossScene.TRANSITION, 2, 3),
            new Cue(BossScene.TRANSITION, 3, 4),
            new Cue(BossScene.TRANSITION, 4, 5),
            new Cue(BossScene.DEATH, -1, 6)));

    /** The key of the line {@code boss} speaks in {@code scene} at {@code stage}, or null: "boss.&lt;ns&gt;.&lt;path&gt;.line.&lt;n&gt;". */
    public static @Nullable String key(ResourceLocation boss, BossScene scene, int stage) {
        for (Cue c : LINES.getOrDefault(boss.getPath(), List.of())) {
            if (c.scene() == scene && (c.stage() < 0 || c.stage() == stage)) {
                return "boss." + boss.getNamespace() + "." + boss.getPath() + ".line." + c.line();
            }
        }
        return null;
    }

    /** The space a row of the card leaves for the next (the font's 9 and a gap). */
    public static final int ROW = 11;
    /** A line takes at most this many rows on the narrowest card (its texts' test holds every line to it). */
    public static final int MAX_ROWS = 2;

    /** The width a line wraps at under a card whose band reaches {@code half} to each side: the band less its padding. */
    public static int wrapWidth(int half) {
        return 2 * half - 24;
    }

    /** The narrowest card's wrap: a GUI 320 wide, its band 160 to each side. */
    public static final int MIN_WRAP = wrapWidth(160);
}
```

- [ ] **Step 3: The overlay draws it**

In `src/main/java/com/celestialascent/client/SceneOverlay.java` (CRLF; Edit tool):

1. Imports: add `com.celestialascent.boss.SceneLines`, `net.minecraft.util.FormattedCharSequence`, `java.util.List`.
2. In `card`, replace

```java
        main = main.copy().withStyle(ChatFormatting.BOLD);
        Component above0 = above, main0 = main, below0 = below;

        RenderSystem.enableBlend();
        g.drawManaged(() -> drawCard(g, above0, main0, below0, a, ease));
```

by

```java
        main = main.copy().withStyle(ChatFormatting.BOLD);
        // The boss's spoken line for this scene, if it has one (SceneLines): a fourth row under the card.
        String lineKey = SceneLines.key(boss, scene, stage);
        Component line = lineKey == null ? null : Component.translatable(lineKey).withStyle(ChatFormatting.ITALIC);
        Component above0 = above, main0 = main, below0 = below;

        RenderSystem.enableBlend();
        g.drawManaged(() -> drawCard(g, above0, main0, below0, line, a, ease));
```

3. Replace `drawCard` (from its javadoc `/** The card's lines at alpha {@code a}, risen into place by {@code ease} (0 to 1). */` to its closing brace) by:

```java
    /**
     * The card's lines at alpha {@code a}, risen into place by {@code ease} (0 to 1); {@code line}, the boss's spoken line
     * (or null), in rows under them, wrapped at the band's width ({@link SceneLines#wrapWidth}), the band grown for them.
     */
    private static void drawCard(GuiGraphics g, Component above, Component main, Component below, Component line, float a, float ease) {
        Font font = Minecraft.getInstance().font;
        int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2;
        int color = CelestialBoss.accentColor(boss.getPath()) & 0xFFFFFF;
        int half = Math.min(cx, 190);
        List<FormattedCharSequence> rows = line == null ? List.of() : font.split(line, SceneLines.wrapWidth(half));
        int bandBottom = (below == null ? 20 : 38) + (rows.isEmpty() ? 0 : 2 + rows.size() * SceneLines.ROW); // below the centre line
        // In the lower third, risen into place, and always clear of the HUD at the bottom.
        int cy = Math.min(Math.round(h * CARD_Y + (1 - ease) * 10), h - HUD_CLEARANCE - bandBottom);

        BossBarOverlay.band(g, cx, cy - 28, cy + bandBottom, half, a);
        int ta = Math.max(4, (int) (a * 255)) << 24;

        // The main line, large and spaced, between gold lines that grow out of it.
        int tracking = 1;
        int mainW = trackedWidth(font, main, tracking);
        float scale = Math.min(3, w * 0.86f / (mainW + 4));
        drawTracked(g, font, main, cx, cy - 4 * scale, scale, tracking, ta | color);
        int gap = Math.round(mainW * scale / 2) + 10;
        int len = Math.min(70, cx - gap - 8);
        if (len > 4) {
            int grown = Math.round(len * ease), lineY = cy;
            g.fill(cx - gap - grown, lineY, cx - gap, lineY + 1, ta | BossBarOverlay.GOLD);
            g.fill(cx + gap, lineY, cx + gap + grown, lineY + 1, ta | BossBarOverlay.GOLD);
            // A small gold diamond at each line's outer end.
            diamond(g, cx - gap - grown, lineY, ta | BossBarOverlay.GOLD);
            diamond(g, cx + gap + grown, lineY, ta | BossBarOverlay.GOLD);
        }
        if (above != null) {
            g.drawString(font, above, cx - font.width(above) / 2, Math.round(cy - 4 * scale) - 13, ta | 0xB8B8B8, true);
        }
        float rowY = cy + 4 * scale + 6; // under the main line; under the third row where there is one
        if (below != null) {
            float s = Math.min(2, w * 0.9f / Math.max(1, font.width(below)));
            g.pose().pushPose();
            g.pose().translate(cx, cy + 4 * scale + 4, 0);
            g.pose().scale(s, s, 1);
            g.drawString(font, below, -font.width(below) / 2, 0, ta | 0xF4F4F4, true);
            g.pose().popPose();
            rowY = cy + 4 * scale + 4 + 9 * s + 6;
        }
        for (FormattedCharSequence row : rows) {
            g.drawString(font, row, cx - font.width(row) / 2, Math.round(rowY), ta | 0xD8D2C0, true);
            rowY += SceneLines.ROW;
        }
    }
```

4. In the class javadoc, after `"Defeated" (DEATH), in the boss's accent colour between gold lines.` add ` A boss that speaks (SceneLines) has its line in italics under the card, wrapped at the band's width.`

- [ ] **Step 4: The ascended hint**

In `src/main/java/com/celestialascent/ascendant/finale/Finale.java`:

1. After the field `private boolean breakSeen, breakDone;` add:

```java
    /** Not saved: the hint after his break has been given in this life ({@link #step}). */
    private boolean hinted;
```

2. In `step`, replace

```java
        if (host.boss().inTransition()) breakTick();
        else settle();
```

by

```java
        if (host.boss().inTransition()) breakTick();
        else settle();
        // After the break this life went through, once its scene is over: how to reach him (not after a load into stage 5).
        if (breakSeen && !hinted && !host.boss().inScene()) {
            hinted = true;
            host.hint("ascended");
        }
```

- [ ] **Step 5: The texts**

In `src/main/java/com/celestialascent/datagen/LangGen.java` (CRLF), in `firstAscendant()`: delete the four lines `add("boss.celestialascent.first_ascendant.realm.elements", ...)` to `add("boss.celestialascent.first_ascendant.realm.void", ...)`; after `add("boss.celestialascent.first_ascendant.stage5", "Ascended");` add

```java
        // his lines under the scene card (SceneLines): the intro, the changes into Ender, Stars and Void, his break, his death
        add("boss.celestialascent.first_ascendant.line.1", "Another who would ascend. I was the first. I will be the last.");
        add("boss.celestialascent.first_ascendant.line.2", "An empire knelt before me. So will you.");
        add("boss.celestialascent.first_ascendant.line.3", "I tore the stars from the sky. Watch them fall for me.");
        add("boss.celestialascent.first_ascendant.line.4", "The void did not swallow me. I swallowed it.");
        add("boss.celestialascent.first_ascendant.line.5", "Enough! Behold what ascension truly means!");
        add("boss.celestialascent.first_ascendant.line.6", "The crown... is heavy. Bear it better than I did.");
```

and at the end of `firstAscendant()` add `        add("message.celestialascent.hint.ascended", "Take to the sky, or leap between the islands!");`. Its javadoc: `his name, stages and realm cards,` becomes `his name, stages and lines,`.

In `src/main/java/com/celestialascent/datagen/LangGenDe.java` (CRLF), in its `firstAscendant()`: delete the four `de("boss.celestialascent.first_ascendant.realm....")` lines; after `de("boss.celestialascent.first_ascendant.stage5", "Aufgestiegen");` add

```java
        de("boss.celestialascent.first_ascendant.line.1", "Noch einer, der aufsteigen will. Ich war der Erste. Ich werde der Letzte sein.");
        de("boss.celestialascent.first_ascendant.line.2", "Ein Imperium kniete vor mir. Knie auch du.");
        de("boss.celestialascent.first_ascendant.line.3", "Ich habe die Sterne vom Himmel gerissen. Sieh, wie sie für mich fallen.");
        de("boss.celestialascent.first_ascendant.line.4", "Die Leere hat mich nicht verschlungen. Ich habe sie verschlungen.");
        de("boss.celestialascent.first_ascendant.line.5", "Genug! Sieh, was Aufstieg wirklich bedeutet!");
        de("boss.celestialascent.first_ascendant.line.6", "Die Krone … ist schwer. Trag sie besser als ich.");
```

and at the end of its `firstAscendant()` add `        de("message.celestialascent.hint.ascended", "Steig in die Lüfte oder spring von Insel zu Insel!");`.

(The German death line keeps the spec's ellipsis character with a space on each side; both files stay UTF-8.)

Run: `./gradlew runData`
Expected: `BUILD SUCCESSFUL`; `git diff --stat src/generated` shows both lang files.

- [ ] **Step 6: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_texts:|^b3a_texts:|^b3b_break:'`
Expected: `All 10 required tests passed :)` (b3b_texts 3, b3a_texts 3, b3b_break 4).

- [ ] **Step 7: Mutation checks**

1. In `SceneLines.LINES` change the break's cue to `new Cue(BossScene.TRANSITION, 4, 6)`. Run `^b3b_texts:hisLines`. Expected: FAIL (`the change into stage index 4`). Restore.
2. Make `MAX_ROWS = 1`. Run `^b3b_texts:hisLinesFit`. Expected: FAIL (`line 1 takes 2 rows: ...`: the intro's line is longer than one row of the narrowest card). Restore.
3. In `Finale.step` write the hint's condition as `breakSeen && !hinted` (without the scene's end). Run `^b3b_texts:theAscended`. Expected: FAIL (`no hint during the break`: the break's first step sets `breakSeen`, and the hint follows at once). Restore.
4. In `LangGenDe` make line 2's German the English text, runData. Run `^b3a_texts:everyLine`. Expected: FAIL (`German of its own for boss.celestialascent.first_ascendant.line.2`). Restore, runData.

- [ ] **Step 8: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1882 required tests passed :)`.

- [ ] **Step 9: runData and the tree** (Task 28's shots show the card with its line in the real Zenith)

Run: `./gradlew runData && git status --short`
Expected: ` M` for `SceneOverlay.java`, `Finale.java`, `LangGen.java`, `LangGenDe.java`, `AscendantTextTests.java`, both lang files; `??` for `SceneLines.java` and `SceneLineTests.java`.

- [ ] **Step 10: Encodings check** (header), with `t20`. Also: `python -I -c "import sys;[print(f, open(f,'rb').read().count(b'\r\n'), open(f,'rb').read().count(b'\n')) for f in sys.argv[1:]]" src/main/java/com/celestialascent/client/SceneOverlay.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java`: the two numbers equal on each line; and `python -I -c "import sys;[open(f,encoding='utf-8',errors='strict').read() for f in sys.argv[1:]];print('utf-8 ok')" src/main/java/com/celestialascent/datagen/LangGenDe.java src/generated/resources/assets/celestialascent/lang/de_de.json`: `utf-8 ok`.

- [ ] **Step 11: Commit**

Message file `...\scratchpad\b3b\t20\msg.txt`:

```
B3b Task 20: his lines under the card, the ascended hint

SceneLines holds the table by boss path (his intro, the three realm
changes, his break, his death: six lines, EN and DE, the spec's
drafts); SceneOverlay draws the scene's line in italics as a fourth
row, wrapped at the band's width, the band grown for it. No payload
or protocol change: the boss, scene and stage pick it. Every line fits
two rows at the narrowest card in both languages (the default font's
widths, tested). The reserved realm cards go. After his break the
players near him hear how to reach him: fly, or leap between the
islands.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/boss/SceneLines.java src/main/java/com/celestialascent/client/SceneOverlay.java src/main/java/com/celestialascent/ascendant/finale/Finale.java src/main/java/com/celestialascent/datagen src/main/java/com/celestialascent/test/AscendantTextTests.java src/main/java/com/celestialascent/test/SceneLineTests.java src/generated/resources && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t20/msg.txt`


### Task 21: The Codex chapter "The First Ascendant" and the next step

**Spec:** §3.7 (his story, the way into the Zenith, the bound sky, each realm's signature and its answer, the break, the Last Ascension, the fall rescue, the Spark of the First). **Decisions:** J (id `ascendant_finale`, after `abyss` and before `ascendant`; a `NextStep` between the Sovereign and `DONE`, `DONE` only after his kill; numbers mirror code; the health only after the bench; no "four phases"; a chapter test like `trialChapter`; the `GuideUi` rung only if clean).

- **The chapter** `ascendant_finale`, "The First Ascendant" / "Der Erste Aufgestiegene", with an anchor `zenith` at its top: his story (short), the ascent (the sigil's recipe, the altar, who goes, the cost, death and giving up), the bound sky, the four realms (their thresholds, each signature and its answer, the riposte), the break and the islands (40 %, the seams, the free sky, the soft edge), the Last Ascension and its seals, the fall rescue (fliers too), the loot (the Spark of the First). No health line: Task 25 adds it after the bench.
- **`NextStep.FINALE`**, "Face the First Ascendant" / "Stell dich dem Ersten Aufgestiegenen", pointing at the chapter's `zenith` anchor. The ladder: the Sovereign, then the armour (`ASCEND`: its creative flight is what his break frees), then him, then `DONE` ("Every constellation shines for you": The Crown is his). A player with his kill but without the armour is sent to forge it. (Coordinator's answer A5: `FINALE` after `ASCEND`, then `DONE`, as here.)
- **`GuideUi`'s rungs stay as they are** (planner's note 17): the ascendant rung is complete by wearing the set (its tooltip says so), so giving it him would change what it means, and a seventh medallion does not fit the front page (`PAGE_W` 124: six at a pitch of 21 take 123). His kill shows on the front page in the next step and in the tiers' tooltip (`GuideUi.tierLines`, which lists every boss of `BossReference.BOSSES`); the "Bosses defeated: n of 10" line counts the ladder's ten.
- **The `trial` chapter's Great Rush text** changes with the rush itself: its eleven bosses and the new unlock in Task 22, his act in the Zenith in Task 23 (decision J lists it here; the text must change in the commit that changes the rush, or `GuideTests.trialChapter` fails in between).

**Files:**
- Modify: `src/main/java/com/celestialascent/guide/GuideChapters.java` (LF: the chapter)
- Modify: `src/main/java/com/celestialascent/guide/NextStep.java` (CRLF: `FINALE`, `FIRST_ASCENDANT_ID`, `of`)
- Modify: `src/main/java/com/celestialascent/test/GuideTests.java` (LF: `nextStepFollowsTheLadder`)
- Modify: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json` (runData)
- Test: `src/main/java/com/celestialascent/test/FinaleCodexTests.java` (new, LF, batch `b3b_codex`, 1 test)

- [ ] **Step 1: The failing tests**

In `GuideTests.nextStepFollowsTheLadder` replace

```java
        kills.add(NextStep.SOVEREIGN_ID);
        CoreTests.eq(h, NextStep.ASCEND, NextStep.of(kills, false), "every boss");
        CoreTests.eq(h, NextStep.DONE, NextStep.of(kills, true), "wearing Ascendant armor");
```

by

```java
        kills.add(NextStep.SOVEREIGN_ID);
        CoreTests.eq(h, NextStep.ASCEND, NextStep.of(kills, false), "every boss up to the Sovereign");
        CoreTests.eq(h, NextStep.FINALE, NextStep.of(kills, true), "wearing Ascendant armor: the First Ascendant");
        kills.add(NextStep.FIRST_ASCENDANT_ID);
        CoreTests.eq(h, NextStep.ASCEND, NextStep.of(kills, false), "his kill without the armor: forge it");
        CoreTests.eq(h, NextStep.DONE, NextStep.of(kills, true), "his kill and the armor: every constellation shines");
```

Create `src/main/java/com/celestialascent/test/FinaleCodexTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.finale.FinaleMotion;
import com.celestialascent.ascendant.finale.LastAscension;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.guide.GuideBook;
import com.celestialascent.guide.GuideChapters;
import com.celestialascent.guide.NextStep;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The Codex chapter "The First Ascendant" (spec §3.7; decision J). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FinaleCodexTests {
    static final String CODEX = "b3b_codex";
    static final String ID = "ascendant_finale";

    /**
     * Between the Abyss and the Ascendant armour; its titles; every string in both generated language files, up to date,
     * the German its own, German numbers; the numbers the code's: who goes (the roster's radius), the realms' thresholds and
     * the break's, the seven islands, the Last Ascension's height, charge and seals' orbit, the rescue's line; "four realms,
     * then his ascended form" and never "four phases"; the next step after the armour points at it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = CODEX)
    public static void finaleChapter(GameTestHelper h) {
        GuideBook.Chapter c = GuideChapters.byId(ID);
        h.assertTrue(c != null, "the codex has his chapter");
        List<String> order = GuideChapters.ALL.stream().map(GuideBook.Chapter::id).toList();
        h.assertTrue(order.indexOf(ID) == order.indexOf("abyss") + 1 && order.indexOf("ascendant") == order.indexOf(ID) + 1,
                "after the Abyss, before the Ascendant armour: " + order);
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        CoreTests.eq(h, "The First Ascendant", en.get(c.titleKey()), "the English title");
        CoreTests.eq(h, "Der Erste Aufgestiegene", de.get(c.titleKey()), "the German title");
        List<String> keys = new ArrayList<>();
        keys.add(c.titleKey());
        for (GuideBook.Element e : c.elements()) {
            if (e instanceof GuideBook.Heading hd) keys.add(hd.key());
            else if (e instanceof GuideBook.Text t) keys.add(t.key());
        }
        var strings = GuideBook.strings();
        StringBuilder allEn = new StringBuilder(), allDe = new StringBuilder();
        for (String key : keys) {
            String e = en.get(key), d = de.get(key);
            h.assertTrue(e != null && !e.isBlank() && !e.equals(key), "English text for " + key + " (run runData?)");
            h.assertTrue(d != null && !d.isBlank() && !d.equals(key), "German text for " + key + " (run runData?)");
            h.assertTrue(!e.equals(d), "German differs from English: " + key);
            CoreTests.eq(h, strings.get(key)[0], e, "en_us is up to date for " + key);
            CoreTests.eq(h, strings.get(key)[1], d, "de_de is up to date for " + key);
            h.assertFalse(d.matches("(?s).*\\d\\.\\d.*"), "no decimal point in German: " + d);
            h.assertFalse(d.matches("(?s).*\\d%.*"), "a space before the percent sign in German: " + d);
            h.assertFalse(e.matches("(?s).*\\d %.*"), "no space before the percent sign in English: " + e);
            allEn.append(e).append('\n');
            allDe.append(d).append('\n');
        }
        String te = allEn.toString(), td = allDe.toString();
        int radius = (int) TrialStart.ROSTER_RADIUS;
        h.assertTrue(te.contains("within " + radius + " blocks") && td.contains("im Umkreis von " + radius + " Blöcken"), "who goes: the roster's radius");
        float[] t = CelestialBoss.stagesOf("first_ascendant");
        CoreTests.eq(h, 4, t.length, "four thresholds: three realm changes and the break");
        String realms = Math.round(t[0] * 100) + ", " + Math.round(t[1] * 100) + " and " + Math.round(t[2] * 100) + "%";
        String realmsDe = Math.round(t[0] * 100) + ", " + Math.round(t[1] * 100) + " und " + Math.round(t[2] * 100) + " %";
        h.assertTrue(te.contains("at " + realms) && td.contains("bei " + realmsDe), "the realm changes at the thresholds: " + realms);
        h.assertTrue(te.contains("At " + Math.round(t[3] * 100) + "%") && td.contains("Bei " + Math.round(t[3] * 100) + " %"), "the break at its threshold");
        CoreTests.eq(h, 7, ZenithArena.ISLANDS, "seven islands");
        h.assertTrue(te.contains("seven islands") && td.contains("sieben Inseln"), "the islands");
        h.assertTrue(te.contains(FinaleMotion.ZENITH_HEIGHT + " blocks above the central island") && td.contains(FinaleMotion.ZENITH_HEIGHT + " Blöcke über die mittlere Insel"), "the zenith's height");
        h.assertTrue(te.contains("for " + LastAscension.CHARGE / 20 + " seconds") && td.contains(LastAscension.CHARGE / 20 + " Sekunden lang"), "the charge");
        CoreTests.eq(h, 4, LastAscension.SEALS, "four seals");
        h.assertTrue(te.contains("four realm seals circle him " + (int) RealmSeal.ORBIT_RADIUS + " blocks out")
                && td.contains("vier Reichssiegel ihn in " + (int) RealmSeal.ORBIT_RADIUS + " Blöcken Abstand umkreisen"), "the seals' orbit");
        int below = ZenithArena.RESCUE_BELOW - 1;
        h.assertTrue(te.contains("more than " + below + " blocks below the floor") && td.contains("mehr als " + below + " Blöcke unter den Boden"), "the rescue's line");
        h.assertTrue(te.contains("four realms, then his ascended form") && td.contains("vier Reiche, dann seine aufgestiegene Gestalt"), "his fight's shape");
        h.assertFalse(te.contains("four phases") || td.contains("vier Phasen"), "never four phases");
        CoreTests.eq(h, ID, NextStep.FINALE.chapter, "the next step after the armour: his chapter");
        CoreTests.eq(h, "zenith", NextStep.FINALE.anchor, "at its top");
        h.succeed();
    }
}
```

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_codex:|nextstepfollowstheladder'`
Expected: compile errors: `NextStep.FINALE`, `NextStep.FIRST_ASCENDANT_ID` do not exist. (`FINALE`, not `ZENITH`: its text keys, `guide.celestialascent.next.<name>`, would otherwise fall under `AscendantTextTests`' sweep of every key that names the Zenith, which the chapter's id avoids too.)

- [ ] **Step 2: The next step**

In `src/main/java/com/celestialascent/guide/NextStep.java` (CRLF; Edit tool):

1. Replace

```java
    DONE("constellations", null,
```

by

```java
    FINALE("ascendant_finale", "zenith",
            "Face the First Ascendant", "Stell dich dem Ersten Aufgestiegenen",
            "Use a Zenith Sigil on the Ascension Altar and ascend to the Zenith's throne, where he waits.",
            "Benutze ein Zenitsiegel am Aufstiegsaltar und steig zum Thron des Zenits auf, wo er wartet."),
    DONE("constellations", null,
```

2. After `public static final ResourceLocation SOVEREIGN_ID = mod("void_sovereign");` add `    public static final ResourceLocation FIRST_ASCENDANT_ID = mod("first_ascendant");`
3. Replace `        return wearingAscendant ? DONE : ASCEND;` by

```java
        if (!wearingAscendant) return ASCEND;
        return kills.contains(FIRST_ASCENDANT_ID) ? DONE : FINALE;
```

and the method's javadoc `/** The first unfinished step in ladder order. */` by `/** The first unfinished step in ladder order: the bosses, the Ascendant armour (its flight frees the sky in his finale), then him. */`.

- [ ] **Step 3: The chapter**

In `src/main/java/com/celestialascent/guide/GuideChapters.java`, add the import `com.celestialascent.ascendant.Ascendant`, and after the `abyss` chapter's `.build(),` (before the comment `// ------------------------------------------------------------------ ascendant`) add:

```java

            // ------------------------------------------------------------------ the First Ascendant (B3b)
            // Numbers from the code: the roster's radius (TrialStart), the thresholds (BossReference), the islands
            // (ZenithArena), the Last Ascension (FinaleMotion.ZENITH_HEIGHT, LastAscension, RealmSeal), the rescue line
            // (ZenithArena.RESCUE_BELOW). FinaleCodexTests.finaleChapter checks them. His health comes with the bench.
            chapter("ascendant_finale", Ascendant.ZENITH_SIGIL, "The First Ascendant", "Der Erste Aufgestiegene")
                    .anchor("zenith")
                    .p("intro",
                            "Before the Empire, before the stars fell, one knight climbed past the sky and took the four realms as his crown: the First Ascendant. He waits on the Zenith's throne for whoever would follow him, the last boss of the ladder: four realms, then his ascended form.",
                            "Vor dem Imperium, bevor die Sterne fielen, stieg ein Ritter über den Himmel hinaus und nahm die vier Reiche als seine Krone: der Erste Aufgestiegene. Er wartet auf dem Thron des Zenits auf jeden, der ihm folgen will, der letzte Boss der Leiter: vier Reiche, dann seine aufgestiegene Gestalt.")
                    .h("ascent", "The ascent", "Der Aufstieg")
                    .p("ascent.text",
                            "Craft a %s and use it on the %s once you have defeated the Void Sovereign. You and every player within 8 blocks of the altar who has beaten the Sovereign too ascend to a throne of your own; anyone else nearby stays behind and is told why. Each ascent takes one sigil, and from tier II on also the tier's cost, as for any summon (sneak and right-click the altar to choose the tier). A right-click without the sigil opens the altar as before.",
                            "Stell ein %s her und benutze es am %s, sobald du den Leerenherrscher besiegt hast. Du und jeder Spieler im Umkreis von 8 Blöcken um den Altar, der den Herrscher ebenfalls besiegt hat, steigt zu einem eigenen Thron auf; wer sonst in der Nähe ist, bleibt zurück und erfährt, warum. Jeder Aufstieg kostet ein Siegel und ab Stufe II zusätzlich die Kosten der Stufe, wie jede Beschwörung (Schleichen und Rechtsklick am Altar wählt die Stufe). Ein Rechtsklick ohne Siegel öffnet den Altar wie bisher.",
                            i(Ascendant.ZENITH_SIGIL), i(Abyss.ASCENSION_ALTAR))
                    .craft("zenith_sigil")
                    .tip("ascent.death",
                            "As in the Trial, nothing is lost if you fall: you keep everything and are back beside the altar, out of this fight. If everyone falls, the fight is lost and the sigil spent. To give up, use the Return Beacon at the arena's south edge twice.",
                            "Wie in der Prüfung geht nichts verloren, wenn du fällst: Du behältst alles und bist wieder neben dem Altar, aus diesem Kampf ausgeschieden. Fallen alle, ist der Kampf verloren und das Siegel verbraucht. Um aufzugeben, benutze das Rückkehrfeuer am Südrand der Arena zweimal.")
                    .h("sky", "The bound sky", "Der gebundene Himmel")
                    .p("sky.text",
                            "The Zenith is a broken throne platform of seven islands over the void, where nobody can build. Until his armour breaks he binds the sky: creative flight and elytra do not work there, but ender pearls, the Ender Blink and riptide do.",
                            "Der Zenit ist eine zerbrochene Thronplattform aus sieben Inseln über der Leere, auf der niemand bauen kann. Bis seine Rüstung bricht, bindet er den Himmel: Kreativflug und Elytren wirken dort nicht, Enderperlen, der Enderblink und Sog schon.")
                    .h("realms", "Four realms", "Vier Reiche")
                    .p("realms.text",
                            "He calls a realm at a time and changes it at 85, 70 and 55%% of his health.\n\nRealm of the Elements: his blade turns frost, tide, storm or magma; watch its colour (frost slows, tide throws you back, storm jumps between players, so spread out; magma leaves burning ground).\n\nRealm of the Ender: pylons rise and fire across the platform; hide behind the pillars, and break both end rods of a pylon to silence it.\n\nRealm of the Stars: he draws constellations on the floor; stand in the gaps between their lines.\n\nRealm of the Void: the outer ring cracks into void holes where the floor is marked, he pulls you in (sprint against it), and every blow leaves a shadow that strikes again: dodge twice.",
                            "Er ruft ein Reich nach dem anderen und wechselt es bei 85, 70 und 55 %% seiner Lebenspunkte.\n\nReich der Elemente: Seine Klinge wird zu Frost, Flut, Sturm oder Magma; achte auf ihre Farbe (Frost verlangsamt, Flut wirft dich zurück, Sturm springt zwischen Spielern über, also halt Abstand; Magma hinterlässt brennenden Boden).\n\nReich der Ender: Pylonen erheben sich und feuern über die Plattform; geh hinter den Säulen in Deckung und zerbrich beide Endstäbe eines Pylons, um ihn zum Schweigen zu bringen.\n\nReich der Sterne: Er zeichnet Sternbilder auf den Boden; stell dich in die Lücken zwischen ihren Linien.\n\nReich der Leere: Der äußere Ring bricht zu Löchern der Leere auf, wo der Boden markiert ist, er zieht dich heran (sprinte dagegen an), und jeder Schlag hinterlässt einen Schatten, der erneut zuschlägt: weich zweimal aus.")
                    .tip("realms.riposte",
                            "In every realm: when his blade glows white, hold back. Every blow struck at him then is answered.",
                            "In jedem Reich: Wenn seine Klinge weiß leuchtet, halt dich zurück. Jeder Schlag gegen ihn wird dann beantwortet.")
                    .h("break", "The break", "Der Bruch")
                    .p("break.text",
                            "At 40%% of his health his armour shatters: he rises, grows to three times his size and takes to the air in his ascended form. The seams between the seven islands break away (a player standing on one is moved to the nearest island's edge), and the sky is free: fly if you can, or leap between the islands, none farther than a jump from the next. Flying out past the Zenith's edge pushes you back.",
                            "Bei 40 %% seiner Lebenspunkte zerbricht seine Rüstung: Er steigt auf, wächst auf das Dreifache seiner Größe und erhebt sich in seiner aufgestiegenen Gestalt in die Luft. Die Nähte zwischen den sieben Inseln brechen weg (wer auf einer steht, wird an den Rand der nächsten Insel versetzt), und der Himmel ist frei: Flieg, wenn du kannst, oder spring zwischen den Inseln, keine weiter als einen Sprung von der nächsten entfernt. Wer über den Rand des Zenits hinausfliegt, wird zurückgedrängt.")
                    .p("break.moves",
                            "Aloft he beats a gale from his wings that throws you far back, dives onto your island in a wide circle (leap to another), sweeps a beam in the four realms' colours across the islands behind a warning line, and casts each realm's move on the islands' scale. After his Shadow Echo his next three moves leave shadows.",
                            "In der Luft schlägt er mit seinen Flügeln einen Sturm, der dich weit zurückwirft, stürzt sich in einem weiten Kreis auf deine Insel (spring auf eine andere), fegt einen Strahl in den Farben der vier Reiche hinter einer Warnlinie über die Inseln und wirkt die Kraft jedes Reichs in der Größe der Inseln. Nach seinem Schattenecho hinterlassen seine nächsten drei Angriffe Schatten.")
                    .h("ultimate", "The Last Ascension", "Der Letzte Aufstieg")
                    .p("ultimate.text",
                            "His ultimate: he rises 20 blocks above the central island and charges for 8 seconds while four realm seals circle him 6 blocks out. Break them: they take blows (fly up to them) and arrows or other projectiles. Then a blast strikes everyone in the arena, a quarter weaker for each broken seal; with all four broken it only throws you back. Afterwards he is exhausted, as after any ultimate.",
                            "Sein Ultimate-Angriff: Er steigt 20 Blöcke über die mittlere Insel und lädt sich 8 Sekunden lang auf, während vier Reichssiegel ihn in 6 Blöcken Abstand umkreisen. Zerbrich sie: Sie nehmen Schläge (flieg zu ihnen hinauf) und Pfeile oder andere Geschosse. Dann trifft eine Druckwelle jeden in der Arena, um ein Viertel schwächer für jedes zerbrochene Siegel; sind alle vier zerbrochen, wirft sie dich nur zurück. Danach ist er erschöpft, wie nach jedem Ultimate-Angriff.")
                    .h("rescue", "Falling", "Fallen")
                    .p("rescue.text",
                            "Fall more than 12 blocks below the floor and the Zenith brings you back onto the nearest safe floor near where you fell. It costs a fifth of your maximum health, but never your last point. Fliers who drop below the islands are rescued the same way.",
                            "Fällst du mehr als 12 Blöcke unter den Boden, bringt dich der Zenit auf den nächsten sicheren Boden nahe der Stelle zurück, an der du gefallen bist. Das kostet ein Fünftel deiner maximalen Lebenspunkte, aber nie deinen letzten. Wer fliegend unter die Inseln sinkt, wird genauso gerettet.")
                    .h("loot", "Loot", "Beute")
                    .p("loot.text",
                            "Each player who fought him gets the %s, which your gear's stage V will need once Evolution 2.0 arrives, and coins. His Ascension tiers open with his first kill.",
                            "Jeder, der gegen ihn gekämpft hat, erhält den %s, den die Entwicklungsstufe V deiner Ausrüstung brauchen wird, sobald Evolution 2.0 kommt, und Münzen. Seine Aufstiegsstufen öffnen sich mit seinem ersten Sieg über ihn.",
                            i(Ascendant.SPARK_OF_THE_FIRST))
                    .build(),
```

(The Codex's own words: "Exhausted" / "erschöpft" for the stagger and "Ultimate-Angriff" as the boss fights chapter has them; the realm names as `LangGenDe` writes his stages; "Reichssiegel" as the seal entity's German name.)

Run: `./gradlew runData`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 4: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_codex:|nextstepfollowstheladder|codexrecipesexist|codextextiscomplete|sovereignhasthreestagesinthecodex|trialchapter|codexheadingskeeptheirtext'`
Expected: `All 7 required tests passed :)`.

- [ ] **Step 5: Mutation checks**

1. In the chapter's English `realms.text` write `85, 70 and 50%%`, runData. Run `^b3b_codex:`. Expected: FAIL (`the realm changes at the thresholds: 85, 70 and 55%`). Restore, runData.
2. In `NextStep.of` return `DONE` when wearing the armour (the old rule). Run `nextstepfollowstheladder`. Expected: FAIL (`wearing Ascendant armor: the First Ascendant`). Restore.
3. Move the chapter after `ascendant`. Run `^b3b_codex:`. Expected: FAIL (`after the Abyss, before the Ascendant armour`). Restore.

- [ ] **Step 6: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1883 required tests passed :)`.

- [ ] **Step 7: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: ` M` for `GuideChapters.java`, `NextStep.java`, `GuideTests.java`, both lang files; `??` for `FinaleCodexTests.java`.

- [ ] **Step 8: Encodings check** (header), with `t21`. `NextStep.java` keeps CRLF: `python -I -c "import sys;d=open(sys.argv[1],'rb').read();print(d.count(b'\r\n'),d.count(b'\n'))" src/main/java/com/celestialascent/guide/NextStep.java` prints two equal numbers; `GuideChapters.java` strict UTF-8 (the header's check).

- [ ] **Step 9: Commit**

Message file `...\scratchpad\b3b\t21\msg.txt`:

```
B3b Task 21: the Codex chapter "The First Ascendant", the next step

His chapter between the Abyss and the Ascendant armour: his story, the
ascent (the sigil, the altar, who goes, the cost, death and giving up),
the bound sky, the four realms with their answers and the riposte, the
break and the islands, his moves aloft, the Last Ascension and its
seals, the fall rescue, the Spark of the First; every number from the
code, both languages, tested. The next step after the armour is him;
"every constellation shines" only after his kill.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/guide src/main/java/com/celestialascent/test/GuideTests.java src/main/java/com/celestialascent/test/FinaleCodexTests.java src/generated/resources && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t21/msg.txt`


### Task 22: The Great Rush takes him: its eleventh boss, its unlock, its old times dropped

**Spec:** §3.6 (he becomes the Great Rush's eleventh boss; the unlock: the three regional rushes won and him defeated once; the cost and rewards follow from the bosses; old Great Rush times dropped once). **Decisions:** K (`Rush.NotYet.IN_GREAT` goes; the condition line and the Codex follow; `TrialRecords` `Version` 2 drops every `great/*` key once, previews 10 to 12; a test pins it).

After this task the Great Rush's eleventh boss is him, still fought in the colosseum: Task 23 moves his act into a Zenith arena. Between the two the rush is whole and green (he is a rush boss there: no loot or records of his own, the rush's short intro), only in the wrong arena; no preview is built between them.

- **`Rush`:** the holder `NotYet` goes, so `GREAT` is the whole ladder in its order, him last. `unlocked` for `GREAT`: the three regional rushes won (any tier) **and** his kill (`Progress`). The cost (a seal per boss: 11; splitters from tier III) and the rewards (his coin row: 2 to 3 Void Aster) follow by themselves.
- **The condition line** (the altar's locked rush, the refusal's line): "Win the other three rushes and defeat the First Ascendant." / "Gewinne die anderen drei Anstürme und besiege den Ersten Aufgestiegenen." The German keeps to the altar's three small lines only without "auf beliebiger Stufe" (the planner measured the candidates with the default font's widths: with it, four lines); the English drops it too, so both say the same. The Codex keeps the whole rule ("at any tier" / "auf beliebiger Stufe"). Coordinator's answer A6 accepts this; `TrialMenuTests.trialScreenTextsFit` (in Step 6's run) holds the German line to the altar's three lines (`TrialAltarLayout.CONDITION_LINES`).
- **The `trial` chapter's Great Rush text:** "all eleven in turn, from the Frost Titan to the First Ascendant, open once you have won the other three rushes at any tier and defeated the First Ascendant once" (German: "bis zum Ersten Aufgestiegenen", the dative; the test spells that one out instead of composing it from his nominative name).
- **`TrialRecords`:** `Version` 2 in the save; a load below 2 drops every `great/*` list once (the next save writes 2).

**Files:**
- Modify: `src/main/java/com/celestialascent/trial/Rush.java`, `src/main/java/com/celestialascent/trial/TrialRecords.java` (LF)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (CRLF: the condition)
- Modify: `src/main/java/com/celestialascent/guide/GuideChapters.java` (LF: the trial chapter's rushes)
- Modify (tests, LF): `TrialPureTests.java` (`rushesAndTheirBosses`), `FirstAscendantTests.java` (his place in the Great Rush), `GuideTests.java` (`trialChapter`), `TrialPlayerTests.java` (`rushesOpenWithTheirKillsAndWins`)
- Modify: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json` (runData)
- Test: `src/main/java/com/celestialascent/test/GreatRushTests.java` (new, LF, batch `b3b_rush`, 2 tests)

- [ ] **Step 1: The line endings**

Run: `git ls-files --eol src/main/java/com/celestialascent/trial/Rush.java src/main/java/com/celestialascent/trial/TrialRecords.java src/main/java/com/celestialascent/test/TrialPureTests.java src/main/java/com/celestialascent/test/TrialPlayerTests.java src/main/java/com/celestialascent/test/GuideTests.java src/main/java/com/celestialascent/test/FirstAscendantTests.java`
Expected: `w/lf` for each (the planner's reading at 99a9f86d). Step 9 checks them again.

- [ ] **Step 2: The failing tests**

In `TrialPureTests.rushesAndTheirBosses` replace

```java
        CoreTests.eq(h, BossReference.BOSSES.stream().filter(id -> !id.equals("first_ascendant")).map(TrialPureTests::id).toList(), Rush.GREAT.bosses(),
                "the Great Rush: the whole ladder but the First Ascendant (B3a; B3b adds his act)");
        CoreTests.eq(h, id("void_sovereign"), Rush.GREAT.bosses().get(Rush.GREAT.bosses().size() - 1), "the Great Rush ends with the Void Sovereign");
```

by

```java
        CoreTests.eq(h, BossReference.BOSSES.stream().map(TrialPureTests::id).toList(), Rush.GREAT.bosses(), "the Great Rush: the whole ladder");
        CoreTests.eq(h, 11, Rush.GREAT.bosses().size(), "eleven bosses");
        CoreTests.eq(h, id("first_ascendant"), Rush.GREAT.bosses().get(Rush.GREAT.bosses().size() - 1), "the Great Rush ends with the First Ascendant");
```

In `FirstAscendantTests.java` replace `        h.assertFalse(Rush.GREAT.bosses().contains(ID), "the Great Rush leaves him out in B3a (B3b builds his act)");` by

```java
        CoreTests.eq(h, ID, Rush.GREAT.bosses().get(Rush.GREAT.bosses().size() - 1), "the Great Rush's last boss: him");
        h.assertFalse(Rush.TITANS.bosses().contains(ID) || Rush.EMPIRE_ABYSS.bosses().contains(ID) || Rush.STARS.bosses().contains(ID),
                "in no regional rush");
```

In `TrialPlayerTests.rushesOpenWithTheirKillsAndWins` replace

```java
        TrialProgress.recordWin(p, Rush.STARS, AscensionTier.II);
        h.assertTrue(Rush.GREAT.unlocked(p), "the three rushes won, at any tier");
```

by

```java
        TrialProgress.recordWin(p, Rush.STARS, AscensionTier.II);
        h.assertFalse(Rush.GREAT.unlocked(p), "the three rushes won, but not him");
        Progress.recordKill(p, id("first_ascendant"));
        h.assertTrue(Rush.GREAT.unlocked(p), "the three rushes won, at any tier, and his kill");
```

and in its javadoc, if it names the Great Rush's rule, add `and his kill` after `the other three won` (leave it as it is otherwise).

In `GuideTests.trialChapter`:

1. Replace

```java
        List<ResourceLocation> all = Rush.GREAT.bosses();
        CoreTests.eq(h, 10, all.size(), "the Great Rush: all ten bosses");
        java.util.function.BiFunction<Map<String, String>, ResourceLocation, String> name = (lang, b) -> lang.get("entity." + b.getNamespace() + "." + b.getPath());
        h.assertTrue(rushes.contains(en.get("trial.celestialascent.rush.great") + ": all ten in turn, from the " + name.apply(en, all.get(0)) + " to the "
                + name.apply(en, all.get(all.size() - 1))), "the Great Rush's bosses: " + rushes);
        h.assertTrue(rushesDe.contains(de.get("trial.celestialascent.rush.great") + ": alle zehn nacheinander, vom " + name.apply(de, all.get(0)) + " bis zum "
                + name.apply(de, all.get(all.size() - 1))), "the German Great Rush's bosses: " + rushesDe);
        h.assertTrue(rushes.contains("once you have defeated each of its bosses once") && rushes.contains("once you have won the other three rushes at any tier"),
                "the unlocks (Rush.unlocked): " + rushes);
        h.assertTrue(rushesDe.contains("sobald du jeden seiner Bosse einmal besiegt hast") && rushesDe.contains("sobald du die anderen drei Anstürme auf beliebiger Stufe gewonnen hast"),
                "the German unlocks: " + rushesDe);
```

by

```java
        List<ResourceLocation> all = Rush.GREAT.bosses();
        CoreTests.eq(h, 11, all.size(), "the Great Rush: all eleven bosses");
        ResourceLocation last = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");
        CoreTests.eq(h, last, all.get(all.size() - 1), "the Great Rush ends with the First Ascendant");
        java.util.function.BiFunction<Map<String, String>, ResourceLocation, String> name = (lang, b) -> lang.get("entity." + b.getNamespace() + "." + b.getPath());
        h.assertTrue(rushes.contains(en.get("trial.celestialascent.rush.great") + ": all eleven in turn, from the " + name.apply(en, all.get(0)) + " to the "
                + name.apply(en, last)), "the Great Rush's bosses: " + rushes);
        // German: the last boss in the dative ("bis zum Ersten Aufgestiegenen"), not his name's nominative ("Erster Aufgestiegener").
        h.assertTrue(rushesDe.contains(de.get("trial.celestialascent.rush.great") + ": alle elf nacheinander, vom " + name.apply(de, all.get(0))
                + " bis zum Ersten Aufgestiegenen"), "the German Great Rush's bosses: " + rushesDe);
        h.assertTrue(rushes.contains("once you have defeated each of its bosses once")
                && rushes.contains("once you have won the other three rushes at any tier and defeated the First Ascendant once"),
                "the unlocks (Rush.unlocked): " + rushes);
        h.assertTrue(rushesDe.contains("sobald du jeden seiner Bosse einmal besiegt hast")
                && rushesDe.contains("sobald du die anderen drei Anstürme auf beliebiger Stufe gewonnen und den Ersten Aufgestiegenen einmal besiegt hast"),
                "the German unlocks: " + rushesDe);
```

2. Replace

```java
        com.celestialascent.trial.TrialProgress.recordWin(reader, Rush.STARS, AscensionTier.V);
        h.assertTrue(Rush.GREAT.unlocked(reader), "the three region rushes won, at any tiers, open the Great Rush");
```

by

```java
        com.celestialascent.trial.TrialProgress.recordWin(reader, Rush.STARS, AscensionTier.V);
        h.assertFalse(Rush.GREAT.unlocked(reader), "the three region rushes won, but not him");
        com.celestialascent.progress.Progress.recordKill(reader, last);
        h.assertTrue(Rush.GREAT.unlocked(reader), "the three region rushes won, at any tiers, and his kill open the Great Rush");
```

and in the test's javadoc replace `the Great Rush all ten from first to last` (if worded so) by `the Great Rush all eleven from first to last and his kill in its unlock`.

Create `src/main/java/com/celestialascent/test/GreatRushTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialRecords;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

/** The Great Rush with him (spec §3.6; decision K): its condition, its best times dropped once. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GreatRushTests {
    static final String RUSH = "b3b_rush";

    /** A saved list of times for {@code key} ("great/1"): one entry of {@code ticks}, its winner "Ann". */
    private static CompoundTag list(String key, long ticks) {
        CompoundTag t = new CompoundTag();
        t.putString("Key", key);
        ListTag entries = new ListTag();
        CompoundTag e = new CompoundTag();
        e.putLong("Ticks", ticks);
        ListTag names = new ListTag();
        names.add(StringTag.valueOf("Ann"));
        e.put("Names", names);
        entries.add(e);
        t.put("Entries", entries);
        return t;
    }

    /**
     * A save from before him (no Version, previews 10 to 12): its Great Rush times go, at every tier, the other rushes'
     * stay; the save then writes Version 2, and a Great Rush time saved after it stays through the next load.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RUSH)
    public static void oldGreatRushTimesGoOnce(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        CompoundTag old = new CompoundTag();
        ListTag best = new ListTag();
        best.add(list("great/1", 9000));
        best.add(list("great/5", 12000));
        best.add(list("titans/1", 3000));
        old.put("Best", best);
        TrialRecords r = TrialRecords.load(old, registries);
        CoreTests.eq(h, List.of(), r.best(Rush.GREAT, AscensionTier.I), "the ten-boss Great Rush time is gone");
        CoreTests.eq(h, List.of(), r.best(Rush.GREAT, AscensionTier.V), "at every tier");
        CoreTests.eq(h, List.of(new TrialRecords.Entry(3000, List.of("Ann"))), r.best(Rush.TITANS, AscensionTier.I), "the Titans' time stays");
        r.add(Rush.GREAT, AscensionTier.I, 15000, List.of("Bo"));
        CompoundTag saved = r.save(new CompoundTag(), registries);
        CoreTests.eq(h, TrialRecords.VERSION, saved.getInt("Version"), "the save writes its version");
        CoreTests.eq(h, 2, TrialRecords.VERSION, "version 2: the Great Rush with him");
        TrialRecords again = TrialRecords.load(saved, registries);
        CoreTests.eq(h, List.of(new TrialRecords.Entry(15000, List.of("Bo"))), again.best(Rush.GREAT, AscensionTier.I), "an eleven-boss time stays");
        CoreTests.eq(h, List.of(new TrialRecords.Entry(3000, List.of("Ann"))), again.best(Rush.TITANS, AscensionTier.I), "and so do the others");
        h.succeed();
    }

    /**
     * The Great Rush's condition names him in both languages (the altar shows it in a locked rush's cost; its three small
     * lines: TrialMenuTests measures them), and its cost is a seal per boss: eleven.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RUSH)
    public static void theGreatRushAsksForHim(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        String key = "trial.celestialascent.rush.great.condition";
        CoreTests.eq(h, "Win the other three rushes and defeat the First Ascendant.", en.get(key), "the English condition");
        CoreTests.eq(h, "Gewinne die anderen drei Anstürme und besiege den Ersten Aufgestiegenen.", de.get(key), "the German condition");
        CoreTests.eq(h, 11, Rush.GREAT.seals(), "a seal per boss: eleven");
        h.succeed();
    }
}
```

(`Rush.seals()` is the rush's seal cost, `TrialRecords.Entry` a record, so `equals` compares ticks and names.)

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_rush:|^b2b_pure:|^b2b_unlock:|^b3a_skeleton:|trialchapter'`
Expected: compile errors: `TrialRecords.VERSION` does not exist.

- [ ] **Step 3: `Rush`**

In `src/main/java/com/celestialascent/trial/Rush.java`:

1. Delete the holder class `NotYet` with its javadoc.
2. In the constructor replace `.filter(id -> members == null ? !NotYet.IN_GREAT.contains(id) : members.contains(id))` by `.filter(id -> members == null || members.contains(id))`.
3. In the class javadoc replace `the Great Rush takes
 * every boss but those B3a leaves out until B3b builds the Zenith act ({@code NotYet}).` by `the Great Rush takes
 * every boss, the First Ascendant last (his act in the Zenith, TrialFlow).` (keep the line breaks of the file as they are).
4. After `public static final double REWARD = 1.5;` add:

```java

    /** The ladder's last boss, whose kill the Great Rush asks for besides the three regional wins (spec §3.6). */
    private static final ResourceLocation FIRST_ASCENDANT = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "first_ascendant");
```

5. Replace `unlocked`'s javadoc and its first line:

```java
    /** Whether {@code p} may start this rush (decision D2): every one of its bosses killed once; the Great Rush: the other three won, any tier. */
    public boolean unlocked(Player p) {
        if (this == GREAT) return TrialProgress.won(p, TITANS) && TrialProgress.won(p, EMPIRE_ABYSS) && TrialProgress.won(p, STARS);
```

by

```java
    /**
     * Whether {@code p} may start this rush (decision D2): every one of its bosses killed once; the Great Rush: the other
     * three won, any tier, and the First Ascendant killed once, so nobody meets him first in a rush (B3b spec §3.6).
     */
    public boolean unlocked(Player p) {
        if (this == GREAT) {
            return TrialProgress.won(p, TITANS) && TrialProgress.won(p, EMPIRE_ABYSS) && TrialProgress.won(p, STARS)
                    && Progress.has(p, FIRST_ASCENDANT);
        }
```

- [ ] **Step 4: `TrialRecords`**

In `src/main/java/com/celestialascent/trial/TrialRecords.java`:

1. After `public static final int KEEP = 5;` add:

```java
    /**
     * The save's version: 2 since the Great Rush holds the First Ascendant (B3b). A save below it holds Great Rush times of
     * ten bosses (previews 10 to 12), which {@link #load} drops once; the next save writes 2.
     */
    public static final int VERSION = 2;
```

2. In `save`, before `        tag.put("Best", lists);` add `        tag.putInt("Version", VERSION);`.
3. In `load`, after `        TrialRecords r = new TrialRecords();` add `        boolean before = tag.getInt("Version") < VERSION; // a Great Rush of ten: its times go`, and after `            if (!c.contains("Key", Tag.TAG_STRING)) continue; // a list for no rush and tier` add:

```java
            if (before && c.getString("Key").startsWith(Rush.GREAT.key() + "/")) {
                r.setDirty(); // dropped once: the next save writes the version
                continue;
            }
```

- [ ] **Step 5: The texts**

In `LangGen.java` (CRLF) replace `add("trial.celestialascent.rush.great.condition", "Win the other three rushes, at any tier.");` by `add("trial.celestialascent.rush.great.condition", "Win the other three rushes and defeat the First Ascendant.");`; in `LangGenDe.java` (CRLF) replace `de("trial.celestialascent.rush.great.condition", "Gewinne die anderen drei Anstürme, auf beliebiger Stufe.");` by `de("trial.celestialascent.rush.great.condition", "Gewinne die anderen drei Anstürme und besiege den Ersten Aufgestiegenen.");`.

In `GuideChapters.java`, in the `trial` chapter's `rushes.text`, replace the English sentence `Great Rush: all ten in turn, from the Frost Titan to the Void Sovereign, open once you have won the other three rushes at any tier.` by `Great Rush: all eleven in turn, from the Frost Titan to the First Ascendant, open once you have won the other three rushes at any tier and defeated the First Ascendant once.` and the German `Großer Ansturm: alle zehn nacheinander, vom Frosttitan bis zum Leerenherrscher, offen, sobald du die anderen drei Anstürme auf beliebiger Stufe gewonnen hast.` by `Großer Ansturm: alle elf nacheinander, vom Frosttitan bis zum Ersten Aufgestiegenen, offen, sobald du die anderen drei Anstürme auf beliebiger Stufe gewonnen und den Ersten Aufgestiegenen einmal besiegt hast.`

Run: `./gradlew runData`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 6: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_rush:|^b2b_pure:|^b2b_unlock:|^b3a_skeleton:|trialchapter'`
Expected: `All 18 required tests passed :)` (b3b_rush 2, b2b_pure 8 (`TrialPureTests` 5 with `rushesAndTheirBosses` and the coin and cost checks, `TrialMenuTests` 2 with the altar's `trialScreenTextsFit`, `TrialWorldTests` 1), b2b_unlock 2, b3a_skeleton 5, `trialChapter`). If `trialScreenTextsFit` fails on a wrapped line (`a locked rush's condition in the cost's place`, `the Great Rush's tier V cost`, `each win's rewards`), that line is too long for the altar: shorten it in both languages alike and say so in the task's report.

- [ ] **Step 7: Mutation checks**

1. In `Rush.unlocked` drop `&& Progress.has(p, FIRST_ASCENDANT)`. Run `rushesopenwiththeirkillsandwins`. Expected: FAIL (`the three rushes won, but not him`). Restore.
2. In `TrialRecords.load` drop the `before && ...` block. Run `^b3b_rush:oldGreat`. Expected: FAIL (`the ten-boss Great Rush time is gone`). Restore.
3. Write `VERSION` but drop the `tag.putInt("Version", VERSION)` line. Run `^b3b_rush:oldGreat`. Expected: FAIL (`the save writes its version`). Restore.

- [ ] **Step 8: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1885 required tests passed :)`.

- [ ] **Step 9: runData, the tree, the encodings**

Run: `./gradlew runData && git status --short`
Expected: ` M` for `Rush.java`, `TrialRecords.java`, `LangGen.java`, `LangGenDe.java`, `GuideChapters.java`, the four test files, both lang files; `??` for `GreatRushTests.java`.

Encodings check (header), with `t22`; and `git ls-files --eol` on the six files of Step 1 again: each still `w/lf`.

- [ ] **Step 10: Commit**

Message file `...\scratchpad\b3b\t22\msg.txt`:

```
B3b Task 22: the Great Rush takes him

Rush.GREAT is the whole ladder now, the First Ascendant last; it opens
with the three regional rushes won and his kill, so nobody meets him
first in a rush. Its cost (eleven seals, splitters from tier III) and
its rewards (his coin row) follow. The altar's condition line and the
Codex say so in both languages. The best times' save gets Version 2:
a save from before drops its ten-boss Great Rush times once.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/trial src/main/java/com/celestialascent/datagen src/main/java/com/celestialascent/guide src/main/java/com/celestialascent/test src/generated/resources && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t22/msg.txt`


### Task 23: The Great Rush's last act in the Zenith

**Spec:** §3.6, §4.2 (a run holds an arena per stage; the last stage uses a Zenith arena; after boss 10's pause the roster moves, ARRIVING again; beacon, timer and death rules carry on), §4.4 (a Great Rush run with `TrialTimings.FAST` whose eleventh stage moves into a Zenith arena and is won). **Decisions:** K (one current `arena`, an optional `next`; the save's flat keys for the current one and a `Next` compound; `freeSlot`, `arenaAt`, `end`, `abort` over both; the Zenith arena reserved and placed at the start, B2b decision 7's refusal rule; production `Travel.ZENITH` and `Grid.DEFAULT`, tests a second grid; the move at the PAUSE deadline before boss 11: `bossIndex` and the swap first, `arriving(deadline)`, the teleports, the colosseum swept and let go; kind gates by the stage's arena; the bar key "The Zenith: <boss>"; the e2e and the move's unit tests).

- **`TrialRun`:** `arena` is no longer final; a `@Nullable RunArena next` (a constructor argument, saved as `Next` only when held, so every older save and every other run's tag stays as it was); `arenas()` (the current, then the next); `nextArena()` (the next boss up and the next arena the current one; the old one handed back; null without a next); `arriving(deadline)` (ARRIVING again until the deadline, no boss, the last boss's death tick cleared: a new act; else the sky would read the Void Sovereign's death as the fight's end).
- **`TrialStart`:** a run whose rush holds him (the Great Rush) reserves the lowest free Zenith slot and places its arena at the start, refused before any payment when there is no Zenith (the Zenith's own line, `zenith.celestialascent.refuse.dimension`: "This server has no Zenith dimension.", not the Trial's, which would name the Trial dimension the run stands in), and with the Zenith's own lines when there is no free Zenith slot (`zenith.celestialascent.refuse.full`: "Every throne of the Zenith is in use.") or its throne will not place (`zenith.celestialascent.refuse.arena`: "The Zenith's throne could not be built."); a colosseum that will not place keeps the Trial's `refuse.arena`. The callers without one (the altar's menu, the showcase, B2b's tests) get the server's Zenith (`Travel.ZENITH`, `Grid.DEFAULT`); the tests pass their own level and a second grid. The Zenith arena is forced only from the move on (until then it waits, placed).
- **`TrialRuns`:** `freeSlot(kind)` counts every arena a run holds; `arenaAt` checks each (nobody builds in a reserved arena either).
- **`TrialFlow`:** at the PAUSE deadline before the last boss, a run with a next arena moves (`moveOn`): who is active and in the colosseum is noted; the swap (`nextArena`) and `arriving` come before any teleport (`TrialEvents.onChangedDimension` then sees the players go into the run's own level); the Zenith arena is forced; each player goes to its arrival spot (guarded, as at the start); the colosseum is swept, its drops discarded, its chunks let go. Nobody reaching it: the next step's "nobody active" rule fails the run. `end` releases every arena the run holds. The ARRIVING bar in the Zenith says "The Zenith: <boss> · <n> s" / "Der Zenit: <Boss> · <n> s".
- **Kind gates** read the stage's arena: `SkyBinding.bound` and `FallRescue.tick` ask `run.arena().kind() == ArenaKind.ZENITH`, so the sky is bound and falls are rescued in the rush's last act as in his own fight. In the rush he stays a rush boss (`TrialFlow.spawnBoss` keys that on the run's kind): no loot or records of his own, the rush's short intro; his lines show (Task 20). His realms and his break work there: his home is the Zenith arena's C.
- **The `trial` chapter** says where the last act is.

**Files:**
- Modify: `src/main/java/com/celestialascent/trial/TrialRun.java` (LF: `arena`, `next`, `arenas`, `nextArena`, `arriving`, the save and load)
- Modify: `src/main/java/com/celestialascent/trial/TrialRuns.java` (`freeSlot`, `arenaAt`)
- Modify: `src/main/java/com/celestialascent/trial/TrialStart.java` (the last act's arena)
- Modify: `src/main/java/com/celestialascent/trial/TrialFlow.java` (`PAUSE`, `moveOn`, `end`, `syncBar`)
- Modify: `src/main/java/com/celestialascent/ascendant/SkyBinding.java`, `src/main/java/com/celestialascent/zenith/FallRescue.java` (the gates)
- Modify: `src/main/java/com/celestialascent/datagen/LangGen.java`, `LangGenDe.java` (CRLF: `trial.celestialascent.bar.zenith`)
- Modify: `src/main/java/com/celestialascent/guide/GuideChapters.java` (LF: the trial chapter's last act)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (LF: `K_GREAT_*` 153 to 156, `startGreat`, `held` and `endRun` over every arena), `GuideTests.java` (LF: `trialChapter`), `GreatRushTests.java` (LF: the move's unit test), `AscendantTextTests.java` (LF: the bar's key, 65)
- Modify: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json` (runData)
- Test: `src/main/java/com/celestialascent/test/GreatRushRunTests.java` (new, LF, batch `b3b_rush_run`, 2 tests)

- [ ] **Step 1: The line endings**

Run: `git ls-files --eol src/main/java/com/celestialascent/trial/TrialRuns.java src/main/java/com/celestialascent/trial/TrialStart.java src/main/java/com/celestialascent/trial/TrialFlow.java src/main/java/com/celestialascent/ascendant/SkyBinding.java src/main/java/com/celestialascent/zenith/FallRescue.java src/main/java/com/celestialascent/trial/TrialRun.java`
Write the result to `t23/eol.txt`; every file keeps its own (the Edit tool does), checked again in Step 10.

- [ ] **Step 2: The failing tests**

In `TrialTestKit.java`:

1. After the `K_TIERS_FINALE` line (Task 15) add:

```java
    /** The Great Rush's last act: its colosseum and its Zenith on grids of their own; a run that holds its Zenith slot. */
    static final int K_GREAT_COLOSSEUM = 153, K_GREAT_ZENITH = 154, K_GREAT_HELD = 155, K_GREAT_HELD_ZENITH = 156;
```

2. After `start(GameTestHelper, ServerPlayer, GlobalPos, ServerLevel, Rush, AscensionTier, int, TrialTimings)` add:

```java
    /**
     * A Great Rush's start in the test level (B3b decision K): its colosseum on test {@code k}'s grid, its last act's Zenith
     * arena on test {@code kz}'s (one level holds both kinds here, so each needs a grid of its own), FAST timings; held as
     * {@link #start}'s.
     */
    static @Nullable TrialRun startGreat(GameTestHelper h, ServerPlayer starter, GlobalPos altar, AscensionTier tier, int k, int kz) {
        TrialRun run = TrialStart.tryStart(starter, altar, h.getLevel(), Rush.GREAT, tier, grid(k), TrialTimings.FAST, h.getLevel(), grid(kz));
        if (run != null) held(h, run);
        return run;
    }
```

3. In `held`, replace `        FailedTestCleanup.holdGround(h, run.arena().box());` and `        afterTest(h, () -> endRun(h, run));` by:

```java
        List<RunArena> all = run.arenas(); // the Great Rush's reserved Zenith too: its own grid, cleared at the end
        for (RunArena a : all) FailedTestCleanup.holdGround(h, a.box());
        afterTest(h, () -> endRun(h, run, all));
```

4. Replace `endRun(GameTestHelper h, TrialRun run)`'s line `        clearArena(h.getLevel(), run.arena());` by `        for (RunArena a : arenas) clearArena(h.getLevel(), a);`, rename its signature to `static void endRun(GameTestHelper h, TrialRun run, List<RunArena> arenas)`, add to its javadoc ` Every arena in {@code arenas} is cleared (a Great Rush's colosseum stays placed after its move).`, and add above it:

```java
    /** {@link #endRun(GameTestHelper, TrialRun, List)} with the arenas the run holds now. */
    static void endRun(GameTestHelper h, TrialRun run) {
        endRun(h, run, run.arenas());
    }
```

(imports `com.celestialascent.trial.RunArena` and `java.util.List` if missing.)

In `GreatRushTests.java` add the imports `com.celestialascent.trial.ArenaKind`, `com.celestialascent.trial.RunArena`, `com.celestialascent.trial.TrialRun`, `com.celestialascent.trial.TrialTimings`, `net.minecraft.core.BlockPos`, `net.minecraft.core.GlobalPos`, `net.minecraft.world.level.Level`, `java.util.UUID`, and the test:

```java
    /**
     * The move's own steps (decision K): a Great Rush holds its colosseum and its Zenith (both saved: the flat keys the
     * current one's, Next the other, loaded back; a save without Next loads without one); at the Void Sovereign's pause the
     * next boss up and the Zenith current in one step, the colosseum handed back; then ARRIVING again, the last death
     * cleared; no second move; saved after it, the flat keys are the Zenith's and Next is gone.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RUSH)
    public static void theMoveSwapsTheArenaFirst(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        RunArena colosseum = new RunArena(ArenaKind.COLOSSEUM, Level.OVERWORLD, 3, new BlockPos(100, 101, 0));
        RunArena zenith = new RunArena(ArenaKind.ZENITH, Level.OVERWORLD, 5, new BlockPos(0, 101, 2048));
        TrialRun run = new TrialRun(UUID.randomUUID(), GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO), colosseum, TrialRun.Kind.RUSH, Rush.GREAT,
                AscensionTier.I, TrialTimings.FAST, UUID.randomUUID(), List.of(), List.of(), 0, zenith);
        CoreTests.eq(h, List.of(colosseum, zenith), run.arenas(), "both arenas held, the current first");
        CompoundTag before = run.save(registries);
        CoreTests.eq(h, colosseum.slot(), before.getInt("Slot"), "the flat keys: the current arena's");
        h.assertTrue(before.contains("Next", Tag.TAG_COMPOUND), "the next arena under Next");
        TrialRun loaded = TrialRun.load(before, registries);
        h.assertTrue(loaded != null && colosseum.equals(loaded.arena()) && zenith.equals(loaded.next()), "both loaded back");
        CompoundTag older = before.copy();
        older.remove("Next");
        TrialRun old = TrialRun.load(older, registries);
        h.assertTrue(old != null && old.next() == null && colosseum.equals(old.arena()), "a save without Next: no next arena");
        for (int i = 0; i < 9; i++) run.nextBoss();
        CoreTests.eq(h, 9, run.bossIndex(), "the Void Sovereign's index");
        run.died(500);
        RunArena left = run.nextArena();
        CoreTests.eq(h, colosseum, left, "the colosseum handed back");
        CoreTests.eq(h, zenith, run.arena(), "the Zenith current");
        h.assertTrue(run.next() == null, "nothing next");
        CoreTests.eq(h, TrialRun.ZENITH_BOSS, run.bossType(), "his index");
        run.arriving(1234);
        CoreTests.eq(h, TrialRun.Phase.ARRIVING, run.phase(), "arriving again");
        CoreTests.eq(h, 1234L, run.deadline(), "until the arrival's end");
        CoreTests.eq(h, -1L, run.deathTick(), "the last death behind it");
        h.assertTrue(run.nextArena() == null, "no second move");
        CompoundTag after = run.save(registries);
        h.assertFalse(after.contains("Next"), "no Next after the move");
        CoreTests.eq(h, zenith.slot(), after.getInt("Slot"), "the flat keys: the Zenith's");
        CoreTests.eq(h, ArenaKind.ZENITH.key(), after.getString("Arena"), "its kind");
        h.succeed();
    }
```

(imports `net.minecraft.nbt.Tag` too.)

Create `src/main/java/com/celestialascent/test/GreatRushRunTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.ArenaKind;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RunArena;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** The Great Rush's last act in the Zenith (spec §3.6, §4.2, §4.4; decision K). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GreatRushRunTests {
    static final String RUN = "b3b_rush_run";

    /** A player who may start the Great Rush: every boss killed, him too, the three regional rushes won, its seals. */
    private static ServerPlayer ready(GameTestHelper h, String name) {
        ServerPlayer p = TrialTestKit.namedPlayerOnFloor(h, name, new Vec3(8.5, 2, 5.5));
        for (Rush r : List.of(Rush.TITANS, Rush.EMPIRE_ABYSS, Rush.STARS)) {
            TrialTestKit.unlock(p, r, 0);
            TrialProgress.recordWin(p, r, AscensionTier.I);
        }
        Progress.recordKill(p, TrialRun.ZENITH_BOSS);
        TrialTestKit.seals(p, Rush.GREAT.seals());
        return p;
    }

    /**
     * Spec §4.4: a Great Rush with FAST timings, each boss killed as it comes. The ten fight in the colosseum; at the pause
     * after the Void Sovereign the run moves into the Zenith arena it reserved at the start, on its own grid: the player
     * is there, ARRIVING again, the bar names the Zenith, the sky is bound; he fights there as a rush boss; his death wins
     * the rush: one win's line, one best time, the eleven once each in ladder order.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RUN, timeoutTicks = 900)
    public static void theGreatRushEndsInTheZenith(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TrialTestKit.clearBestTimes(h, Rush.GREAT, AscensionTier.I);
        TrialTestKit.afterTest(h, () -> CoreTests.clearWeather(level)); // should a Storm Titan's stage change start a storm
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = ready(h, "great-rush");
        TrialRun run = TrialTestKit.startGreat(h, p, altar, AscensionTier.I, TrialTestKit.K_GREAT_COLOSSEUM, TrialTestKit.K_GREAT_ZENITH);
        h.assertTrue(run != null && run.roster().size() == 1, "started alone");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "eleven seals paid");
        RunArena colosseum = run.arena(), zenith = run.next();
        h.assertTrue(zenith != null && zenith.kind() == ArenaKind.ZENITH
                && zenith.centre().equals(TrialTestKit.grid(TrialTestKit.K_GREAT_ZENITH).centre(zenith.slot())),
                "the Zenith arena reserved at the start, on its own grid: " + zenith);
        List<ResourceLocation> order = new ArrayList<>();
        boolean[] arrived = {false};
        h.onEachTick(() -> {
            if (!arrived[0] && run.arena().kind() == ArenaKind.ZENITH && run.phase() == TrialRun.Phase.ARRIVING) {
                arrived[0] = true;
                // Forced from the move on: wait until its chunks tick entities, so he never spawns into one that does not.
                TrialTestKit.untilTheyTick(level, com.celestialascent.zenith.ZenithArena.chunks(zenith.centre()));
                CoreTests.eq(h, TrialRun.ZENITH_BOSS, run.bossType(), "the last act's boss: him");
                h.assertTrue(run.next() == null, "the Zenith arena is the run's own now");
                h.assertTrue(zenith.inside(p.position()) && !colosseum.inside(p.position()), "the player moved into the Zenith: " + p.position());
                CoreTests.eq(h, "trial.celestialascent.bar.zenith", ((TranslatableContents) run.bar().getName().getContents()).getKey(),
                        "the bar names the Zenith");
                h.assertTrue(SkyBinding.bound(p), "the sky bound in the last act");
            }
            if (run.phase() != TrialRun.Phase.FIGHT) return;
            CelestialBoss b = run.currentBoss(level);
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(b.getType());
            order.add(id);
            if (id.equals(TrialRun.ZENITH_BOSS)) {
                h.assertTrue(zenith.inside(b.position()) && b.inRush(), "he fights in the Zenith, as a rush boss");
            } else {
                h.assertTrue(colosseum.inside(b.position()) && !SkyBinding.bound(p), id + " in the colosseum, the sky free there");
            }
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
            b.discard();
        });
        h.succeedWhen(() -> {
            CoreTests.eq(h, Rush.GREAT.bosses(), order, "the eleven once each, in ladder order");
            h.assertTrue(arrived[0], "the last act arrived in the Zenith");
            CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, "trial.celestialascent.won"), "one win's line");
            CoreTests.eq(h, 1, TrialRecords.get(level.getServer()).best(Rush.GREAT, AscensionTier.I).size(), "one best time");
        });
    }

    /**
     * Decision K: without a Zenith to go to the Great Rush is refused with nothing paid (the Zenith's own line); started, it
     * holds the lowest free Zenith slot (a Zenith run takes another; nobody builds in it) until it ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RUN)
    public static void aGreatRushHoldsItsZenithSlot(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TrialRuns runs = TrialRuns.get(level.getServer());
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = ready(h, "great-held");
        TrialRun none = TrialStart.tryStart(p, altar, level, Rush.GREAT, AscensionTier.I, TrialTestKit.grid(TrialTestKit.K_GREAT_HELD),
                TrialTimings.FAST, null, TrialTestKit.grid(TrialTestKit.K_GREAT_HELD_ZENITH));
        h.assertTrue(none == null, "refused without a Zenith");
        CoreTests.eq(h, Rush.GREAT.seals(), AscensionAltar.seals(p), "nothing paid");
        CoreTests.eq(h, 1, TrialTestKit.receivedCount(p, "zenith.celestialascent.refuse.dimension", true), "told why: no Zenith");
        int free = runs.freeSlot(ArenaKind.ZENITH);
        TrialRun run = TrialTestKit.startGreat(h, p, altar, AscensionTier.I, TrialTestKit.K_GREAT_HELD, TrialTestKit.K_GREAT_HELD_ZENITH);
        h.assertTrue(run != null && run.next() != null, "started, its Zenith held");
        CoreTests.eq(h, free, run.next().slot(), "at the lowest free Zenith slot");
        h.assertTrue(runs.freeSlot(ArenaKind.ZENITH) != free, "its slot held: a Zenith run takes another");
        h.assertTrue(runs.arenaAt(level, run.next().centre()), "nobody builds in the reserved arena");
        TrialFlow.abortNow(level.getServer(), run);
        CoreTests.eq(h, free, runs.freeSlot(ArenaKind.ZENITH), "freed with the run");
        CoreTests.eq(h, Rush.GREAT.seals(), AscensionAltar.seals(p), "the abort's refund");
        h.succeed();
    }
}
```

In `GuideTests.trialChapter`, after the German unlock's assertion (Task 22's) add:

```java
        h.assertTrue(rushes.contains("Its last act is in the Zenith") && rushesDe.contains("Sein letzter Akt spielt im Zenit"),
                "the last act's place: " + rushes);
```

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_rush:|^b3b_rush_run:|trialchapter'`
Expected: compile errors: `TrialRun(..., RunArena)`, `arenas()`, `next()`, `nextArena()`, `arriving(long)`, the 9-argument `TrialStart.tryStart` do not exist.

- [ ] **Step 3: `TrialRun`**

In `src/main/java/com/celestialascent/trial/TrialRun.java`:

1. Replace `    private final RunArena arena;` by:

```java
    /** The arena the run fights in now (B3b: the Great Rush's last act moves it into the Zenith, {@link #nextArena}). */
    private RunArena arena;
    /** The arena of the run's last act, reserved and placed at the start (the Great Rush's Zenith), or null. */
    private @Nullable RunArena next;
```

2. Replace the first constructor's signature line and its body's `this.arena = arena;`: the constructor becomes

```java
    public TrialRun(UUID id, GlobalPos altar, RunArena arena, Kind kind, @Nullable Rush rush, AscensionTier tier, TrialTimings timings,
                    UUID starter, List<ItemStack> paid, Collection<UUID> roster, long arrivalEnds, @Nullable RunArena next) {
```

with `        this.next = next;` after `        this.arena = arena;`, and add before it the overload the other callers keep:

```java
    /** A run of one arena (B3a's constructor). */
    public TrialRun(UUID id, GlobalPos altar, RunArena arena, Kind kind, @Nullable Rush rush, AscensionTier tier, TrialTimings timings,
                    UUID starter, List<ItemStack> paid, Collection<UUID> roster, long arrivalEnds) {
        this(id, altar, arena, kind, rush, tier, timings, starter, paid, roster, arrivalEnds, null);
    }

```

3. After `    public RunArena arena() { return arena; }` add:

```java
    /** The last act's arena while it waits (the Great Rush's Zenith before the move), or null. */
    public @Nullable RunArena next() { return next; }

    /** Every arena the run holds: the current, then the next (TrialRuns' slots and no-building rule, TrialFlow.end). */
    public List<RunArena> arenas() {
        return next == null ? List.of(arena) : List.of(arena, next);
    }
```

4. After `nextBoss()` add:

```java
    /**
     * The move into the last act's arena (B3b decision K): the next boss up and the next arena the current one, in one
     * step and before any player moves (a change of level into the run's own is no leaving, TrialEvents). Returns the
     * arena left (for the caller to clear), or null when the run holds no next one.
     */
    public @Nullable RunArena nextArena() {
        if (next == null) return null;
        RunArena left = arena;
        bossIndex = Math.min(bossIndex + 1, bosses().size() - 1);
        arena = next;
        next = null;
        changed();
        return left;
    }

    /** ARRIVING again until {@code until} (the last act): no boss yet, and the last boss's death behind it (a new act). */
    public void arriving(long until) {
        phase = Phase.ARRIVING;
        bossId = null;
        deathTick = -1;
        deadline = until;
        changed();
    }
```

5. In `save`, after `        arena.save(t);` add:

```java
        if (next != null) { // only a run that holds one: every other run's tag as before
            CompoundTag n = new CompoundTag();
            next.save(n);
            t.put("Next", n);
        }
```

6. In `load`, replace the constructor call's last argument line `                t.getLong("Deadline"));` by `                t.getLong("Deadline"), t.contains("Next", Tag.TAG_COMPOUND) ? RunArena.load(t.getCompound("Next")) : null);`, and add to `load`'s javadoc: ` A {@code Next} that cannot be read loads as none: the run's last boss is then fought where it stands.`

- [ ] **Step 4: `TrialRuns`**

In `freeSlot(ArenaKind kind)` replace `        for (TrialRun r : runs.values()) if (r.arena().kind() == kind) used.add(r.slot());` by

```java
        for (TrialRun r : runs.values()) {
            for (RunArena a : r.arenas()) if (a.kind() == kind) used.add(a.slot()); // a Great Rush's waiting Zenith too
        }
```

and in `arenaAt` replace `        for (TrialRun r : runs.values()) if (r.level().equals(level.dimension()) && r.arena().inside(at)) return true;` by

```java
        for (TrialRun r : runs.values()) {
            for (RunArena a : r.arenas()) if (a.level().equals(level.dimension()) && a.inside(at)) return true;
        }
```

(and in `freeSlot`'s javadoc, after `a slot is taken only by {@link #add}ing the run that holds it` add `(every arena it holds: a Great Rush's Zenith from its start)`).

- [ ] **Step 5: `TrialStart`**

In `src/main/java/com/celestialascent/trial/TrialStart.java`:

1. Replace the Rush overload

```java
    public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier,
                                              TrialArena.Grid grid, TrialTimings timings) {
        return tryStart(starter, altar, arena, new RushTerms(rush), tier, grid, timings);
    }
```

by

```java
    public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier,
                                              TrialArena.Grid grid, TrialTimings timings) {
        return tryStart(starter, altar, arena, new RushTerms(rush), tier, grid, timings);
    }

    /** A rush's start with its last act's Zenith given (the tests: their own level and grid). */
    public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier,
                                              TrialArena.Grid grid, TrialTimings timings, @Nullable ServerLevel zenith, TrialArena.Grid zenithGrid) {
        return tryStart(starter, altar, arena, new RushTerms(rush), tier, grid, timings, zenith, zenithGrid);
    }
```

2. Rename the existing terms method's signature to take the Zenith too, and put a 7-argument one before it:

```java
    /** {@link #tryStart(ServerPlayer, GlobalPos, ServerLevel, RunTerms, AscensionTier, TrialArena.Grid, TrialTimings, ServerLevel, TrialArena.Grid)} with the server's Zenith for a last act. */
    public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, RunTerms terms, AscensionTier tier,
                                              TrialArena.Grid grid, TrialTimings timings) {
        return tryStart(starter, altar, arena, terms, tier, grid, timings, starter.server.getLevel(Travel.ZENITH), TrialArena.Grid.DEFAULT);
    }
```

and the existing one becomes `public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, RunTerms terms, AscensionTier tier, TrialArena.Grid grid, TrialTimings timings, @Nullable ServerLevel zenith, TrialArena.Grid zenithGrid)`. Add to its javadoc: ` A rush that holds the First Ascendant (the Great Rush, B3b decision K) also reserves the lowest free Zenith slot on {@code zenithGrid} in {@code zenith} and places that arena now, for its last act: no Zenith, no free slot or a template that will not place refuses it, before anything is paid.`

3. In its body replace

```java
        Component no = refusal(starter, altar, arena, terms, tier);
        int slot = no == null ? runs.freeSlot(terms.arenaKind()) : -1;
        if (no == null && !terms.arenaKind().place(arena, grid.centre(slot))) no = Component.translatable(terms.textPrefix() + "refuse.arena");
```

by

```java
        Component no = refusal(starter, altar, arena, terms, tier);
        boolean lastAct = terms.rush() != null && terms.rush().bosses().contains(TrialRun.ZENITH_BOSS);
        if (no == null && lastAct && zenith == null) no = Component.translatable("zenith.celestialascent.refuse.dimension"); // the Zenith's own line
        if (no == null && lastAct && runs.freeSlot(ArenaKind.ZENITH) < 0) no = Component.translatable("zenith.celestialascent.refuse.full"); // every throne in use
        int slot = no == null ? runs.freeSlot(terms.arenaKind()) : -1;
        if (no == null && !terms.arenaKind().place(arena, grid.centre(slot))) no = Component.translatable(terms.textPrefix() + "refuse.arena");
        int zslot = no == null && lastAct ? runs.freeSlot(ArenaKind.ZENITH) : -1;
        if (no == null && lastAct && !ArenaKind.ZENITH.place(zenith, zenithGrid.centre(zslot))) {
            no = Component.translatable("zenith.celestialascent.refuse.arena"); // the throne would not build
        }
```

and replace

```java
        TrialRun run = new TrialRun(UUID.randomUUID(), altar, where, terms.kind(), terms.rush(), tier, timings, starter.getUUID(), paid, roster,
                arena.getGameTime() + timings.arrival());
```

by

```java
        RunArena next = lastAct ? new RunArena(ArenaKind.ZENITH, zenith.dimension(), zslot, zenithGrid.centre(zslot)) : null;
        TrialRun run = new TrialRun(UUID.randomUUID(), altar, where, terms.kind(), terms.rush(), tier, timings, starter.getUUID(), paid, roster,
                arena.getGameTime() + timings.arrival(), next);
```

(The Zenith arena is not forced here: `TrialFlow.moveOn` forces it as the act begins; until then it waits, placed.)

- [ ] **Step 6: `TrialFlow`**

In `src/main/java/com/celestialascent/trial/TrialFlow.java`:

1. In `step`, replace the `PAUSE` case

```java
            case PAUSE -> {
                if (now >= run.deadline()) {
                    run.nextBoss();
                    spawnBoss(level, run, now);
                }
            }
```

by

```java
            case PAUSE -> {
                if (now >= run.deadline()) {
                    if (run.next() != null && run.bossIndex() + 1 == run.bosses().size() - 1) {
                        moveOn(server, level, run, now); // the Great Rush's last act: into the Zenith
                    } else {
                        run.nextBoss();
                        spawnBoss(level, run, now);
                    }
                }
            }
```

2. After `step` add:

```java
    /**
     * The Great Rush's last act (B3b spec §4.2, decision K): at the pause's end before its last boss the run moves into the
     * Zenith arena it reserved and placed at the start. Who is active and in the colosseum is noted first; then the next
     * boss up and the arena swapped ({@link TrialRun#nextArena}) and the run ARRIVING again ({@link TrialRun#arriving}), all
     * before a player moves, so their change of level goes into the run's own (TrialEvents.onChangedDimension); the Zenith
     * arena's chunks kept loaded; each of them to its arrival spot (guarded, as at the start: one that fails is dropped by
     * the next step); the colosseum swept, its drops discarded and its chunks let go. The beacon, the clock (pauses
     * included), death and the respawn at the altar carry on. Nobody reaching the Zenith: the next step's rule (nobody
     * active) fails the run.
     */
    static void moveOn(MinecraftServer server, ServerLevel from, TrialRun run, long now) {
        List<ServerPlayer> moving = new ArrayList<>();
        for (ServerPlayer p : online(server, run.active())) if (inArena(server, from, run, p.getUUID())) moving.add(p);
        // No Zenith to go to (its level gone): the run cannot go on. Checked before the swap, so the abort's end still holds
        // both arenas: both are swept and let go.
        RunArena next = run.next();
        ServerLevel to = next == null ? null : server.getLevel(next.level());
        if (to == null) {
            abortNow(server, run);
            return;
        }
        RunArena left = run.nextArena();
        run.arriving(now + run.timings().arrival());
        run.arena().force(to, true);
        for (int i = 0; i < moving.size(); i++) {
            ServerPlayer p = moving.get(i);
            try {
                Travel.teleport(p, to, run.arena().arrival(i), run.arena().arrivalYaw(i), 0f);
            } catch (RuntimeException e) {
                LOGGER.error("Trial run {}: the move of {} into the Zenith failed; the others go on", run.id(), p.getGameProfile().getName(), e);
            }
        }
        left.sweep(from);
        left.discardDrops(from);
        left.force(from, false);
    }
```

(`ArrayList` and `List` are imported; `RunArena` is in this package.)

3. In `end`, replace

```java
        ServerLevel level = server.getLevel(run.level());
        if (level != null) {
            CelestialBoss boss = run.currentBoss(level);
            if (boss != null && !boss.isRemoved()) boss.discard();
            run.arena().sweep(level);
            run.arena().discardDrops(level);
            run.arena().force(level, false);
        }
```

by

```java
        ServerLevel level = server.getLevel(run.level());
        if (level != null) {
            CelestialBoss boss = run.currentBoss(level);
            if (boss != null && !boss.isRemoved()) boss.discard();
        }
        for (RunArena a : run.arenas()) { // a Great Rush's waiting Zenith too
            ServerLevel l = server.getLevel(a.level());
            if (l == null) continue;
            a.sweep(l);
            a.discardDrops(l);
            a.force(l, false);
        }
```

and in its javadoc replace `its chunks let go` by `its chunks let go (every arena it holds)`.

4. In `syncBar` replace

```java
            case ARRIVING -> show(bar, Component.translatable("trial.celestialascent.bar.first", bossName(run.bossType()), seconds), left, run.timings().arrival());
```

by

```java
            case ARRIVING -> show(bar, Component.translatable(run.arena().kind() == ArenaKind.ZENITH ? "trial.celestialascent.bar.zenith"
                    : "trial.celestialascent.bar.first", bossName(run.bossType()), seconds), left, run.timings().arrival());
```

- [ ] **Step 7: The kind gates, the texts**

In `src/main/java/com/celestialascent/ascendant/SkyBinding.java` replace `        if (run == null || run.kind() != TrialRun.Kind.ZENITH) return false;` by `        if (run == null || run.arena().kind() != ArenaKind.ZENITH) return false; // his fight, or a rush's last act in the Zenith` (import `com.celestialascent.trial.ArenaKind`).

In `src/main/java/com/celestialascent/zenith/FallRescue.java` replace `        if (run != null && run.kind() == TrialRun.Kind.ZENITH && level.dimension().equals(run.arena().level())` by `        if (run != null && run.arena().kind() == ArenaKind.ZENITH && level.dimension().equals(run.arena().level())` (import `com.celestialascent.trial.ArenaKind`; drop the `TrialRun` import if nothing else uses it).

In `LangGen.java` after `add("trial.celestialascent.bar.first", "First: %s · %s s");` add `        add("trial.celestialascent.bar.zenith", "The Zenith: %s · %s s");`; in `LangGenDe.java` after `de("trial.celestialascent.bar.first", "Zuerst: %s · %s s");` add `        de("trial.celestialascent.bar.zenith", "Der Zenit: %s · %s s");`. The key names the Zenith, so `AscendantTextTests`' sweep wants it on `KEYS`: add `"trial.celestialascent.bar.zenith",` after `"zenith.celestialascent.bar.arrival",` and make the list's length 65 (`CoreTests.eq(h, 65, KEYS.size(), "the list's length");`).

In `GuideChapters.java`, in the `trial` chapter's `rushes.text`, after the English `and defeated the First Ascendant once.` (Task 22) add ` Its last act is in the Zenith: after the Void Sovereign the group is taken up to a throne of its own, where the First Ascendant waits; there the sky stays bound until his armour breaks, and a fall is rescued as in his own fight.` and after the German `und den Ersten Aufgestiegenen einmal besiegt hast.` add ` Sein letzter Akt spielt im Zenit: Nach dem Leerenherrscher wird die Gruppe zu einem eigenen Thron hinaufgebracht, wo der Erste Aufgestiegene wartet; dort bleibt der Himmel gebunden, bis seine Rüstung bricht, und ein Sturz wird aufgefangen wie in seinem eigenen Kampf.`

Run: `./gradlew runData`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 8: Run the tests**

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_rush:|^b3b_rush_run:|trialchapter|^b3a_flow:|^b3a_e2e:|^b3a_run_save:|^b3a_sky:|^b3a_texts:'`
Expected: `All 34 required tests passed :)` (b3b_rush 3, b3b_rush_run 2, `trialChapter`, b3a_flow 7, b3a_e2e 5, b3a_run_save 6 (the B2b keys pinned), b3a_sky 7, b3a_texts 3): a Zenith run holds one arena, and its kind gates read it as before.

- [ ] **Step 9: Mutation checks**

1. In `TrialFlow.moveOn` note who moves after `run.nextArena()` (move the `moving` loop below it): `inArena` then looks in the Zenith, where nobody is yet. Run `^b3b_rush_run:theGreat`. Expected: FAIL (`the player moved into the Zenith`: nobody was moved). Restore.
2. In `TrialRuns.freeSlot` count only `r.arena()` again. Run `^b3b_rush_run:aGreat`. Expected: FAIL (`its slot held: a Zenith run takes another`). Restore.
3. In `TrialRun.arriving` drop `deathTick = -1;`. Run `^b3b_rush:theMove`. Expected: FAIL (`the last death behind it`). Restore.
4. In `SkyBinding.bound` put back `run.kind() != TrialRun.Kind.ZENITH`. Run `^b3b_rush_run:theGreat`. Expected: FAIL (`the sky bound in the last act`). Restore.

- [ ] **Step 10: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1888 required tests passed :)`.

- [ ] **Step 11: runData, the tree, the encodings**

Run: `./gradlew runData && git status --short`
Expected: ` M` for `TrialRun.java`, `TrialRuns.java`, `TrialStart.java`, `TrialFlow.java`, `SkyBinding.java`, `FallRescue.java`, `LangGen.java`, `LangGenDe.java`, `GuideChapters.java`, `TrialTestKit.java`, `GuideTests.java`, `GreatRushTests.java`, `AscendantTextTests.java`, both lang files; `??` for `GreatRushRunTests.java`.

Encodings check (header), with `t23`; `git ls-files --eol` on Step 1's files: each as in `t23/eol.txt`.

- [ ] **Step 12: Commit**

Message file `...\scratchpad\b3b\t23\msg.txt`:

```
B3b Task 23: the Great Rush's last act in the Zenith

A run holds its current arena and, for the Great Rush, the Zenith
arena of its last act, reserved and placed at the start (no Zenith, no
free slot or no template refuses it before anything is paid), saved
under Next. At the pause after the Void Sovereign the run swaps into it
first and arrives again, then the players move up and the colosseum is
swept and let go. Slots, the no-building rule and the end cover every
arena a run holds; the bound sky and the fall rescue read the stage's
arena, so the last act is his fight's own. The bar names the Zenith;
the Codex says where the last act is.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent src/generated/resources && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t23/msg.txt`


---

## Phase J: bench, proofs, end-to-end runs, showcase

### Task 24: The bench and the survey take his finale

**Spec:** §3.1 to §3.3 (the bench fixes his health; R1 to R3 hold). **Decisions:** M (the finale works off a throne, so the bench floor and the survey run it; `BenchCompat`: a chore breaks the seals after `REACTION`, as players would; he is hurtable while he charges, those ticks count, with a written bias note; the ring follows his grown width; the survey reaches stage 5).

What is already true and pinned here: the survey walks his stage 5 since Task 5 (`AttackSurvey.lastStage`), each stage-5 attack in its lowest stage, so his 21 attacks are surveyed (coordinator's answer A3 confirms 21; decision M says 22: the knight's 12 and the finale's 9 are 21; planner's note Q3); the bench's ring is computed from his width every tick (`BossBench.place`), so it follows the giant; `BenchCompat.canBeHurt` is "not in a scene and not dying", so the Last Ascension's charge is hurtable. This task adds the seals' chore, makes the ring a named helper the test reads, writes the bias note, and pins all three.

**The bias note** (on `BenchCompat.canBeHurt`, and in BALANCE B3b by Task 25): the bench hits without a reach check, so through the Last Ascension's charge (he hangs 20 blocks above the central island) the bench lands every hit its ring can swing, as a group of fliers would; a group on the islands reaches him there only with bows, so its real fight runs somewhat longer than the bench's. His break's 140 ticks are a scene and count as no fight tick (as every boss's scenes).

**Files:**
- Modify: `src/main/java/com/celestialascent/test/BenchCompat.java` (LF? check with `git ls-files --eol`; keep it: the seals' chore, the bias note)
- Modify: `src/main/java/com/celestialascent/test/BossBench.java` (the same check: `ring(boss)`)
- Test: `src/main/java/com/celestialascent/test/FinaleBenchTests.java` (new, LF, batch `b3b_bench`, 2 tests; not `bench_*`, so it runs in every suite)

- [ ] **Step 1: The failing tests**

Run: `git ls-files --eol src/main/java/com/celestialascent/test/BenchCompat.java src/main/java/com/celestialascent/test/BossBench.java` and note both in `t24/eol.txt`.

Create `src/main/java/com/celestialascent/test/FinaleBenchTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.LastAscension;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** His finale on the fight bench and the survey (decision M). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FinaleBenchTests {
    static final String BENCH = "b3b_bench";

    /** His seals alive now. */
    private static List<RealmSeal> seals(GameTestHelper h, FirstAscendant k) {
        List<RealmSeal> out = new ArrayList<>();
        for (UUID id : k.finale().seals()) if (h.getLevel().getEntity(id) instanceof RealmSeal s && s.isAlive()) out.add(s);
        return out;
    }

    /**
     * The bench's chores break his seals as players would: not before REACTION ticks of theirs, then all four; he is
     * hurtable through the charge (the bench hits him then: the bias note).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BENCH, timeoutTicks = 400)
    public static void theBenchBreaksTheSeals(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, FirstAscendant.ASCENDED);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        AscendantKitTests.target(h, k, p);
        int start = AscendantKitTests.START, up = start + LastAscension.RISE + 5;
        h.runAfterDelay(start, () -> k.forceAttack(LastAscension.ID, p));
        h.runAfterDelay(up, () -> {
            CoreTests.eq(h, LastAscension.SEALS, seals(h, k).size(), "four seals up");
            h.assertTrue(BenchCompat.canBeHurt(k), "hurtable while he charges");
            BenchCompat.chores(k, 0);
            CoreTests.eq(h, LastAscension.SEALS, seals(h, k).size(), "not before the reaction time");
        });
        h.runAfterDelay(up + BossBench.REACTION + 2, () -> {
            h.assertTrue(k.isAttacking(), "still charging (the blast comes at " + LastAscension.WINDUP + ")");
            BenchCompat.chores(k, 0);
            CoreTests.eq(h, 0, seals(h, k).size(), "broken after the reaction time, as players would");
            h.succeed();
        });
    }

    /** The bench's ring stands its RING beyond his half width, the knight's and the giant's (three times as wide). */
    @GameTest(template = CoreTests.FLOOR, batch = BENCH)
    public static void theRingFollowsTheGiant(GameTestHelper h) {
        FirstAscendant k = (FirstAscendant) EarlierMovesTests.loaded(h, Ascendant.FIRST_ASCENDANT.get(), 0, AscensionTier.I);
        DifficultyWiringTests.near(h, 0.9 / 2 + BossBench.RING, BossBench.ring(k), 1e-4, "the knight's ring");
        k.setFormScale(FirstAscendant.GIANT_SCALE);
        DifficultyWiringTests.near(h, 0.9 * FirstAscendant.GIANT_SCALE / 2 + BossBench.RING, BossBench.ring(k), 1e-4, "the giant's ring");
        k.discard();
        h.succeed();
    }
}
```

(`isAttacking()` is CelestialBoss's; `setFormScale` refreshes his dimensions, Task 3.)

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_bench:'`
Expected: a compile error: `BossBench.ring` does not exist.

- [ ] **Step 2: The ring as a helper**

In `BossBench.java`, after the constant `RING` add:

```java

    /** Where the attackers stand from the boss's feet: {@link #RING} beyond its half width now (a growing boss: its ring grows). */
    static double ring(CelestialBoss boss) {
        return boss.getBbWidth() / 2 + RING;
    }
```

and in `place()` replace `            double r = boss.getBbWidth() / 2 + RING;` by `            double r = ring(boss);`.

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_bench:'`
Expected: `theRingFollowsTheGiant` passes; `theBenchBreaksTheSeals` FAILS (`broken after the reaction time, as players would: expected 0 but was 4`).

- [ ] **Step 3: The seals' chore and the bias note**

In `BenchCompat.java`:

1. Imports: `com.celestialascent.ascendant.FirstAscendant`, `com.celestialascent.ascendant.finale.RealmSeal`, `java.util.UUID` (if missing).
2. In `chores`, after the `AstralSeraph` block add:

```java
        if (boss instanceof FirstAscendant k) { // the Last Ascension's seals: broken as a group would, flying up or shooting
            for (UUID id : k.finale().seals()) {
                if (level.getEntity(id) instanceof RealmSeal s && s.isAlive() && s.tickCount >= BossBench.REACTION) s.kill();
            }
        }
```

and in its javadoc, after `and choir crystals (they heal it) break.` add ` The First Ascendant's realm seals break too (his Last Ascension's blast then only throws back).` (In the file that sentence spans a line break, `(they` ending line 124 and `     * heal it) break.` starting line 125: match across it, and rewrap the javadoc's lines after it to the file's width.)
3. Replace `canBeHurt`'s line `    static boolean canBeHurt(CelestialBoss boss) {` by:

```java
    /**
     * Whether the bench may hit the boss now: not in a scene, not dying. Bias (B3b decision M): the bench hits without a
     * reach check, so through the First Ascendant's Last Ascension (he charges 20 blocks above the central island) it
     * lands what its ring can swing, as a group of fliers would; a group on the islands reaches him there only with bows,
     * so its real fight runs somewhat longer. His break is a scene: no fight tick.
     */
    static boolean canBeHurt(CelestialBoss boss) {
```

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_bench:'`
Expected: `All 2 required tests passed :)`.

- [ ] **Step 4: The bench and the survey still compile and start for him**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_first_ascendant_standard_1:'`
Expected: `All 1 required tests passed :)` and a `[BenchMedian] ... boss=first_ascendant preset=standard players=1 ...` line in the log (its number is Task 25's; a failure on the 10 % pin, `measure again and update BossReference`, is expected here and recorded, not fixed: Task 25 sets his health and target). If the test fails otherwise (a fight that never finishes, an exception), stop and report it: Task 25 needs a running bench.

- [ ] **Step 5: Mutation checks**

1. Drop the `s.tickCount >= BossBench.REACTION &&` from the seals' chore. Run `^b3b_bench:`. Expected: FAIL (`not before the reaction time`). Restore.
2. In `ring` return `RING`. Run `^b3b_bench:`. Expected: FAIL (`the knight's ring`). Restore.

- [ ] **Step 6: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1890 required tests passed :)`.

- [ ] **Step 7: runData, the tree, the encodings**

Run: `./gradlew runData && git status --short`
Expected: ` M` for `BenchCompat.java` and `BossBench.java`; `??` for `FinaleBenchTests.java`. Encodings check (header), with `t24`; `git ls-files --eol` on the two files as in `t24/eol.txt`.

- [ ] **Step 8: Commit**

Message file `...\scratchpad\b3b\t24\msg.txt`:

```
B3b Task 24: the bench and the survey take his finale

The bench's chores break the First Ascendant's realm seals after the
reaction time, as a group would; its ring is a named helper of his
width (the giant's is three times as wide); he stays hurtable through
the Last Ascension's charge, with its bias written on canBeHurt: the
bench reaches him 20 blocks up as fliers would. The survey has walked
his stage 5 since the break.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/test/BenchCompat.java src/main/java/com/celestialascent/test/BossBench.java src/main/java/com/celestialascent/test/FinaleBenchTests.java && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t24/msg.txt`


### Task 25: The bench run: his typical hit, his health, his target, his tiers

**Spec:** §3.1 (the bench fixes his health: a solo Standard fight at reference gear lasts about 12,000 hurtable ticks; 15 % per realm, 40 % for the finale), §3.2 (typical hit about 22, R1 to R3 at tier I), §3.3 (solo Standard within ±20 % of the target; 4 players ×1.10 to ×1.50 of solo, both from the same run), §3.4 (tiers II to V recorded). **Decisions:** M (the typical hit re-measured, the row's `typicalHit` following the median within the existing pin; the health set from the seeded Standard solo median for about 12,000 hurtable ticks; solo within ±10 % of the row's target, the existing pin; tiers II to V recorded; the phase shares as the spec has them; the Grasp's escape margin and the borrowed crescent tuned only if the bench shows a need), J (the Codex's health line after the bench).

This task measures and writes numbers; its code changes are the numbers. The bench's tests and their pins are B1's and B2a's (`BenchTests`, `AttackSurvey`, `AscensionBenchTests`); nothing in them changes. Every run below logs to `run/logs/latest.log` (the GameTest server's); copy each run's log to the task's scratch folder before the next run overwrites it.

**Files:**
- Modify: `src/main/java/com/celestialascent/boss/difficulty/BossReference.java` (his row: `typicalHit`, `targetTicks`, its comment)
- Modify: `src/main/java/com/celestialascent/ascendant/AscendantDamage.java` (LF: `TYPICAL`, and rows only if Step 2 says)
- Modify: `src/main/java/com/celestialascent/ascendant/FirstAscendant.java` (LF: `BASE_HEALTH`)
- Modify: `src/main/java/com/celestialascent/guide/GuideChapters.java` (LF: his health line)
- Modify (tests, LF): `FirstAscendantTests.java` (his base health), `FinaleCodexTests.java` (the health line)
- Modify: `docs/bosses2/BALANCE.md` (CRLF: the B3b bench tables)
- Modify: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json` (runData)

- [ ] **Step 1: The survey**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_survey_first_ascendant:'` and copy `run/logs/latest.log` to `t25/survey.log`.
Expected: the test passes or fails only on the typical-hit pin (`first_ascendant: typical hit <m>, BossReference says 22.0`); its `[Survey] boss=first_ascendant typicalHit=<m> ...` line, and one `[Survey]` row per attack and stage (the knight's twelve in stages 1 to 4, his nine in stage 5). Check in the rows: every stage-5 attack records a hit (`maxHit` above 0) except `shadow_echo` (it deals none) and `final_ascension` only if the survey's victim stood in no wave (then note it); no row over R1 to R3 (`AscendantDamageTests` pins the table; the survey measures it as dealt). Write `m` down.

- [ ] **Step 2: The typical hit**

If `|m - 22| <= 0.5`: nothing changes; go to Step 3.

Otherwise set his row's typical hit to `m` and `AscendantDamage.TYPICAL` to `m` (as a float: `public static final float TYPICAL = <m>f;`, the two stay equal: `AscendantDamageTests` checks it), and run `./gradlew runGameTestServer -PtestOnly='^b3a_kit:|^b3b_moves:'`. A row the lower `m` puts over its limit fails there by name: scale that row's numbers by `m / 22`, rounded to a tenth, until the batch passes, and list every changed row for BALANCE (Step 8). A higher `m` changes no row (every limit grows with it). Run the survey again (Step 1's command): it passes.

- [ ] **Step 3: His health from the Standard solo median**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_first_ascendant_standard_1:'` and copy the log to `t25/standard_1_a.log`.
Read its `[BenchMedian]` line for him: the median fight ticks `M` (hurtable ticks, the 5 fights' median) with `BASE_HEALTH` 4000.

Set `H = round(4000 × 12000 / M / 100) × 100` (a fight's hurtable ticks grow with his health at the bench's fixed damage; rounded to a hundred), and in `FirstAscendant.java` `BASE_HEALTH = 4000` becomes `BASE_HEALTH = H` (a double, as now: `public static final double BASE_HEALTH = <H>;`; its javadoc gets `Set by the B3b bench: a solo Standard fight at reference gear about 12,000 hurtable ticks.`). In `FirstAscendantTests.hisStagesAndBar` (lines 131-132) replace both `4000` and the two messages' `"base health 4000"` by `H` and `"base health " + H` (the attribute and `baseMaxHealth()`).

Run the same bench test again, copy the log to `t25/standard_1_b.log`, read its median `M2`. If `|M2 - 12000| > 600` (5 %), set `H = round(H × 12000 / M2 / 100) × 100` and run once more (`t25/standard_1_c.log`). Write the final `H` and its median down.

- [ ] **Step 4: His target and the whole fight bench**

In `BossReference`'s row for `first_ascendant` replace the target `12000` by the final Standard solo median rounded to 20 (`round(median / 20) × 20`), and the row's comment

```java
            // B3a: provisional (decision E12): the Ascendant set and Stellar weapons, typical hit 22, target 12 000 ticks.
            // B3b measures it. Offense: (11 + 6 set + 3) x 1.6 x 1.25 set; the set's +20 health; armor 6 + 9 + 12 + 6, capped at 30.
```

by

```java
            // B3b: measured (decision M): the Ascendant set and Stellar weapons, typical hit <m> (the survey), target the Standard
            // solo median with his health set for about 12 000 hurtable ticks (BALANCE B3b). Offense: (11 + 6 set + 3) x 1.6 x 1.25
            // set; the set's +20 health; armor 6 + 9 + 12 + 6, capped at 30.
```

with `<m>` written as the number (22.0, or Step 2's).

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_first_ascendant_'` and copy the log to `t25/fights.log`.
Expected: `All 6 required tests passed :)` (relaxed, standard, finale; 1 and 4 players): B1's pins hold for him: solo Standard within 10 % of the target just written, 4 players ×1.10 to ×1.50 of solo (`[BenchGroup]`). If the group ratio falls outside, do not change his health: report it with the numbers (group health is B1's preset rule, the same for every boss; a ratio outside is a finding for the coordinator, planner's note 19).

- [ ] **Step 5: The tiers**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_(tier_first_ascendant_|fight_first_ascendant_standard_1:)'` (`t25/tiers.log`), then `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_survey_tier5_first_ascendant:'` (`t25/survey_tier5.log`).
Expected: all pass (the tier bench records II to V against tier I, B2a's `STRETCH`; the tier V survey checks the one-shot cap: `[SurveyCap] boss=first_ascendant cap=... maxHit=... over=none`).

- [ ] **Step 6: The numbers that count: one full bench run**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'` and copy the log to `t25/full.log` (the bench's numbers depend on the run's order: the numbers that go into BALANCE come from one full run, as B1's and B2a's did).
Expected: every bench test passes. If his Standard solo median here is more than 10 % off the target written in Step 4, set the target to this run's median (rounded to 20) and run `'^bench_fight_first_ascendant_'` once more (`t25/fights_b.log`).

- [ ] **Step 7: The Codex's health line**

In `GuideChapters.java`, in his chapter, after the `intro` paragraph add (with `H` written in each language's form: English with a comma for thousands, `6,400`; German with a dot, `6.400`):

```java
                    .tip("health",
                            "He has 6,400 health: 15%% of it for each of his four realms, the last 40%% for his ascended form.",
                            "Er hat 6.400 Lebenspunkte: 15 %% davon für jedes seiner vier Reiche, die letzten 40 %% für seine aufgestiegene Gestalt.")
```

(6,400 / 6.400 stand for `H`: write the measured value.)

In `FinaleCodexTests.finaleChapter`, before `h.succeed();` add:

```java
        long health = Math.round(com.celestialascent.ascendant.FirstAscendant.BASE_HEALTH);
        String hEn = java.text.NumberFormat.getIntegerInstance(java.util.Locale.ENGLISH).format(health);
        String hDe = java.text.NumberFormat.getIntegerInstance(java.util.Locale.GERMAN).format(health);
        h.assertTrue(te.contains("He has " + hEn + " health") && td.contains("Er hat " + hDe + " Lebenspunkte"), "his health: " + hEn + " / " + hDe);
        float[] th = CelestialBoss.stagesOf("first_ascendant");
        CoreTests.eq(h, 15, Math.round((th[0] - th[1]) * 100), "15 % a realm (its first change at 85 %, the next at 70 %)");
        // The Codex strings are kept as written, "%%" for a percent sign (en_us.json holds them so).
        h.assertTrue(te.contains("15%% of it for each of his four realms, the last " + Math.round(th[3] * 100) + "%%"), "the shares");
```

and in its German number check replace `h.assertFalse(d.matches("(?s).*\\d\\.\\d.*"), "no decimal point in German: " + d);` by `h.assertFalse(d.matches("(?s).*\\d\\.\\d{1,2}(?!\\d).*"), "no decimal point in German (a thousands dot is German): " + d);`.

Run: `./gradlew runData`, then `./gradlew runGameTestServer -PtestOnly='^b3b_codex:|^b3a_skeleton:|codextextiscomplete'`
Expected: `All 7 required tests passed :)` (b3b_codex 1, b3a_skeleton 5, `codexTextIsComplete`).

- [ ] **Step 8: BALANCE: the bench tables**

In `docs/bosses2/BALANCE.md` (CRLF), at the end of the section "B3b: the break and the ascended form" (Task 1's), add the subsection below, filled from the logs (the columns as B3a's and B1's tables have them; every number from `t25/full.log` unless the row says otherwise):

```markdown
### Bench (B3b Task 25)

Run on `<commit before this task's>` with this task's numbers, one full `^bench_` run (`./gradlew runGameTestServer
-Pbench -PtestOnly='^bench_'`); the survey and the tier V survey as their own runs.

**Survey.** Typical hit <m> (B3a's provisional 22); <changed rows, or "no row of AscendantDamage changed">. Per
attack and stage (max hit, hits, max DPS, DoT):

| Attack | Stage | Max hit | Hits | Max DPS | DoT |
|---|---|---|---|---|---|
(one row per `[Survey]` row of `t25/survey.log`)

**Health.** <H> (4000 before): the Standard solo median <median> hurtable ticks, the target set to <target>.
The finale's 40 % (after the break) took <share> of the fight's hurtable ticks in that run (from the median fight's
`[Bench]` line: the ticks after his phase reached 4; if the line does not split them, write "not split by the bench").

**Fights.**

| Preset | Players | Fight ticks (median) | Min–max | Total ticks | Most adds | netHeld | Staggers | Healed | 4p / solo |
|---|---|---|---|---|---|---|---|---|---|
(six rows from `[BenchMedian]` and `[BenchGroup]`)

**Tiers.** (as the B2a tier table: tier, preset, gear stage, median, ratio to tier I, STRETCH check)

| Tier | Gear stage | Median | x tier I |
|---|---|---|---|
(four rows, II to V, from `[BenchTier]`)

**Tier V survey.** cap <cap>, max hit <maxHit>, over: none.

**Bias.** The bench hits without a reach check: through the Last Ascension's charge (20 above the central island) it
lands what its ring swings, as fliers would (BenchCompat.canBeHurt). The seals break after the bench's reaction time
(`BenchCompat.chores`), so its blast only throws back on the bench. Off a throne (the bench floor) the finale has no
islands and no seams (decision F), so the crown dive and the giants pick spots by position.
```

Fill each `<...>` with the measured value and each "(rows ...)" line with the rows; nothing of the template's angle brackets stays.

- [ ] **Step 9: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1890 required tests passed :)`.

- [ ] **Step 10: runData, the tree, the encodings**

Run: `./gradlew runData && git status --short`
Expected: ` M` for `BossReference.java`, `FirstAscendant.java`, `GuideChapters.java`, `FirstAscendantTests.java`, `FinaleCodexTests.java`, `BALANCE.md`, both lang files, and `AscendantDamage.java` only if Step 2 changed it. Encodings check (header), with `t25`: `BALANCE.md` stays CRLF, `BossReference.java` keeps its own (check with `git ls-files --eol` before and after).

- [ ] **Step 11: Commit**

Message file `...\scratchpad\b3b\t25\msg.txt`:

```
B3b Task 25: the bench measures the First Ascendant

The survey's typical hit for his 21 attacks, his health set so a solo
Standard fight at reference gear lasts about 12,000 hurtable ticks, his
row's target from the median, his tiers II to V and the tier V cap
recorded; the Codex states his health. BALANCE B3b has the tables and
the bench's bias for his finale.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add -A src/main/java src/generated/resources docs/bosses2/BALANCE.md && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t25/msg.txt`


### Task 26: Arena proofs in the placed Zenith, a player answering each mechanic

**Spec:** §4.4 ("arena proofs, one per phase, in the arena template, with a player answering the mechanic": breaking the four seals). **Decisions:** N (the seals broken by a flying player's blows and by an arrow; a flier pushed by the gale and not killed; a grounded player kept on the island; the crown dive dodged by moving islands).

Each proof stands on a throne of its own (`TrialTestKit.zenithArena`), the knight loaded in stage 5 on it (`AscendantKitTests.knightOnThrone`): his first AI step completes his form there (the giant, the sky free, the seams broken: `Finale.settle`), so the islands stand apart as after the break. The players are B3a's sturdy test players (100 health, standing still: `AscendantKitTests.victim`), a flier one of them flying.

| Proof | The mechanic | The answer | What the test checks |
|---|---|---|---|
| `theSealsBreakToBlowsAndArrows` | the Last Ascension, four seals | a flier flies up and strikes one seal to pieces; an archer shoots another down | both seals die, each to its player; the two waves strike everyone in the arena at the share of two seals left: 2 × `blast(2)` |
| `theGaleThrowsAFlierBackAlive` | Wing Gale | (none: a flier is pushed in full) | the flier struck once (24), thrown at least 6 blocks away from him, still flying, alive, still over the arena |
| `theGaleKeepsAGroundedPlayerOnTheIsland` | Wing Gale toward a broken seam | (none: the push is made safe) | the grounded player struck once, pushed toward the gap, and standing on the central island's floor at its edge afterwards, not fallen |
| `aDiveIsDodgedByLeapingToAnotherIsland` | Crown Dive on the player's island | the player leaps to the central island during the windup | the circle stood on the player's first island; no hit |

**Files:**
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (LF: `K_PROOF_SEALS` 157, `K_PROOF_GALE_AIR` 158, `K_PROOF_GALE_GROUND` 159, `K_PROOF_DIVE` 160)
- Test: `src/main/java/com/celestialascent/test/FinaleProofTests.java` (new, LF, batch `b3b_proofs`, 4 tests)

- [ ] **Step 1: The grid ids**

In `TrialTestKit.java`, after the `K_GREAT_*` line (Task 23) add:

```java
    /** His finale's arena proofs (decision N): the seals, the gale on a flier and on the ground, the dive. */
    static final int K_PROOF_SEALS = 157, K_PROOF_GALE_AIR = 158, K_PROOF_GALE_GROUND = 159, K_PROOF_DIVE = 160;
```

- [ ] **Step 2: The proofs**

Create `src/main/java/com/celestialascent/test/FinaleProofTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.AscendedMoves;
import com.celestialascent.ascendant.finale.LastAscension;
import com.celestialascent.ascendant.finale.RealmSeal;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** His finale's arena proofs in the placed Zenith, each with a player answering its mechanic (spec §4.4; decision N). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FinaleProofTests {
    static final String PROOFS = "b3b_proofs";
    static final int START = AscendantKitTests.START;

    /** A point {@code (dx, dy, dz)} from the throne's C, its floor at dy 0. */
    private static Vec3 at(BlockPos c, double dx, double dy, double dz) {
        return Vec3.atBottomCenterOf(c).add(dx, dy, dz);
    }

    /** A sturdy player standing at an absolute point (AscendantKitTests.victim takes the test's coordinates). */
    private static ServerPlayer player(GameTestHelper h, Vec3 abs) {
        return AscendantKitTests.victim(h, h.relativeVec(abs));
    }

    /** {@link #player}, flying (survival, its abilities' flight on). */
    private static ServerPlayer flier(GameTestHelper h, Vec3 abs) {
        ServerPlayer p = player(h, abs);
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        return p;
    }

    /** Holds him at {@code at}, still, through test tick {@code until} (his flight would take him to his hover spot). */
    private static void holdAt(GameTestHelper h, FirstAscendant k, Vec3 at, int until) {
        h.onEachTick(() -> {
            if (h.getTick() > until) return;
            k.teleportTo(at.x, at.y, at.z);
            k.setDeltaMovement(Vec3.ZERO);
        });
    }

    /** His seals alive now, in their realms' order. */
    private static List<RealmSeal> seals(GameTestHelper h, FirstAscendant k) {
        List<RealmSeal> out = new ArrayList<>();
        for (UUID id : k.finale().seals()) if (h.getLevel().getEntity(id) instanceof RealmSeal s && s.isAlive()) out.add(s);
        out.sort(java.util.Comparator.comparing(RealmSeal::realm)); // Realm's order: Elements, Ender, Stars, Void
        return out;
    }

    /**
     * The seals answered (decision N): through the Last Ascension's charge a flier flies up to the first seal and strikes
     * it to pieces with sword blows (12 each, their immunity let go); an archer on the central island shoots the second
     * down (arrows loosed from 2.5 blocks off, each its owner's). Both die, each to its player. The two waves then strike
     * every player in the arena at the share of the two seals left (AscendantDamage.blast(2) each).
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 320)
    public static void theSealsBreakToBlowsAndArrows(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_SEALS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer archer = player(h, at(c, 3, 0, 3));
        ServerPlayer flier = flier(h, at(c, -3, 6, -3));
        AscendantKitTests.target(h, k, archer);
        float[] onArcher = TrialArenaMechanicsTests.tracker(h, k, archer);
        RealmSeal[] pair = new RealmSeal[2];
        h.runAfterDelay(START, () -> k.forceAttack(LastAscension.ID, archer));
        h.runAfterDelay(START + LastAscension.RISE + 5, () -> {
            List<RealmSeal> up = seals(h, k);
            CoreTests.eq(h, LastAscension.SEALS, up.size(), "four seals circle him");
            pair[0] = up.get(0);
            pair[1] = up.get(1);
        });
        // The flier: up to the first seal, a blow every 4 ticks until it breaks.
        for (int t = START + LastAscension.RISE + 10; t < START + LastAscension.RISE + 60; t += 4) {
            h.runAfterDelay(t, () -> {
                RealmSeal s = pair[0];
                if (s == null || !s.isAlive()) return;
                Vec3 next = s.position().add(1.5, 0, 0);
                flier.teleportTo(level, next.x, next.y, next.z, flier.getYRot(), flier.getXRot());
                s.invulnerableTime = 0;
                s.hurt(flier.damageSources().playerAttack(flier), 12);
            });
        }
        // The archer: an arrow at the second seal every 11 ticks (past a hit's 10 ticks of immunity: each lands) until it breaks.
        for (int t = START + LastAscension.RISE + 10; t < START + LastAscension.RISE + 90; t += 11) {
            h.runAfterDelay(t, () -> {
                RealmSeal s = pair[1];
                if (s == null || !s.isAlive()) return;
                Vec3 aim = s.position().add(0, s.getBbHeight() / 2, 0);
                Arrow a = new Arrow(level, archer, new ItemStack(Items.ARROW), null);
                a.setPos(aim.add(-2.5, 0, 0));
                a.shoot(1, 0, 0, 3.0f, 0);
                a.setBaseDamage(4.0);
                level.addFreshEntity(a);
                TrialTestKit.afterTest(h, a::discard);
            });
        }
        DamageSource[] killedBy = new DamageSource[2];
        h.onEachTick(() -> {
            for (int i = 0; i < 2; i++) {
                if (pair[i] != null && killedBy[i] == null && pair[i].isDeadOrDying()) killedBy[i] = pair[i].getLastDamageSource();
            }
        });
        h.runAfterDelay(START + LastAscension.WINDUP - 2, () -> {
            h.assertTrue(killedBy[0] != null && killedBy[0].getEntity() == flier, "the first seal broken by the flier's blows: " + killedBy[0]);
            h.assertTrue(killedBy[1] != null && killedBy[1].getEntity() == archer && killedBy[1].getDirectEntity() instanceof Arrow,
                    "the second shot down by the archer's arrows: " + killedBy[1]);
            CoreTests.eq(h, 2, seals(h, k).size(), "two seals left");
            AscendantKitTests.near(h, 0, onArcher[0], "nothing before the waves");
        });
        h.runAfterDelay(START + LastAscension.WINDUP + LastAscension.WAVE_GAP + 4, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.blast(2), onArcher[0], "two waves at the share of two seals left");
            h.assertTrue(flier.isAlive() && archer.isAlive(), "both standing");
            h.succeed();
        });
    }

    /**
     * Wing Gale on a flier (decision N): struck once, thrown at least 6 blocks farther from him (a flier's push, in full), still
     * flying, alive and over the arena (inside its box, above the rescue line). He is held west of C, the flier east of him
     * in the cone's column, 4 above the floor.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 200)
    public static void theGaleThrowsAFlierBackAlive(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_GALE_AIR);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        Vec3 him = at(c, -4, 5, 0.5);
        ServerPlayer p = flier(h, at(c, 2, 4, 0.5));
        AscendantKitTests.target(h, k, p);
        float[] on = TrialArenaMechanicsTests.tracker(h, k, p);
        holdAt(h, k, him, START + AscendedMoves.GALE_WINDUP + AscendedMoves.GALE_ACTIVE);
        // Test players never tick (their connection is not ticked: Bosses2Tests.raiseShield): from the gale's hit on, one
        // doTick a tick moves this one by vanilla's own physics, as its client would.
        int hit = START + 1 + AscendedMoves.GALE_WINDUP;
        h.onEachTick(() -> {
            if (h.getTick() >= hit && h.getTick() < hit + 20) p.doTick();
        });
        double[] before = {0};
        h.runAfterDelay(START, () -> {
            before[0] = horizontal(p.position(), him);
            k.forceAttack("wing_gale", p);
        });
        h.runAfterDelay(START + AscendedMoves.GALE_WINDUP + 20, () -> {
            AscendantKitTests.near(h, AscendantDamage.GALE, on[0], "struck once");
            double after = horizontal(p.position(), him);
            h.assertTrue(after >= before[0] + 6, "thrown back: " + before[0] + " to " + after);
            h.assertTrue(p.isAlive() && p.getAbilities().flying, "alive and still flying");
            h.assertTrue(ZenithArena.box(c).contains(p.position()) && p.getY() > c.getY() - ZenithArena.RESCUE_BELOW, "over the arena: " + p.position());
            h.succeed();
        });
    }

    /**
     * Wing Gale on the ground toward a broken seam (decision N): the grounded player stands 6.5 east of C on the central
     * island (its edge at 9, the seam beyond it gone); struck once, pushed east, and afterwards standing on the central
     * island's floor, short of the gap: SafePush shortened the push so it lands on ground.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 200)
    public static void theGaleKeepsAGroundedPlayerOnTheIsland(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_GALE_GROUND);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        Vec3 him = at(c, -2, 5, 0.5);
        ServerPlayer p = player(h, at(c, 6.5, 0, 0.5));
        AscendantKitTests.target(h, k, p);
        float[] on = TrialArenaMechanicsTests.tracker(h, k, p);
        holdAt(h, k, him, START + AscendedMoves.GALE_WINDUP + AscendedMoves.GALE_ACTIVE);
        // Test players never tick (their connection is not ticked: Bosses2Tests.raiseShield): from the gale's hit on, one
        // doTick a tick moves this one by vanilla's own physics, as its client would.
        int hit = START + 1 + AscendedMoves.GALE_WINDUP;
        h.onEachTick(() -> {
            if (h.getTick() >= hit && h.getTick() < hit + 20) p.doTick();
        });
        h.runAfterDelay(START, () -> {
            h.assertTrue(h.getLevel().getBlockState(BlockPos.containing(at(c, 10.5, -0.5, 0.5))).isAir(), "the seam east of the central island is gone");
            k.forceAttack("wing_gale", p);
        });
        h.runAfterDelay(START + AscendedMoves.GALE_WINDUP + 20, () -> {
            AscendantKitTests.near(h, AscendantDamage.GALE, on[0], "struck once");
            double dx = p.getX() - (c.getX() + 0.5), dz = p.getZ() - (c.getZ() + 0.5);
            h.assertTrue(dx > 6.6, "pushed east: " + dx);
            CoreTests.eq(h, 0, ZenithArena.islandOf(dx, dz), "still on the central island");
            h.assertTrue(p.onGround() && Math.abs(p.getY() - c.getY()) < 0.01, "standing on its floor: " + p.position());
            h.succeed();
        });
    }

    /**
     * Crown Dive dodged (decision N): the player stands on the south island (island 1); the dive's circle stands on that
     * island's floor, nearest the player; during the windup the player leaps to the central island; the impact finds no one.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 220)
    public static void aDiveIsDodgedByLeapingToAnotherIsland(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_DIVE);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        Vec3 south = at(c, 0, 0, 19);
        ServerPlayer p = player(h, south);
        AscendantKitTests.target(h, k, p);
        float[] on = TrialArenaMechanicsTests.tracker(h, k, p);
        CoreTests.eq(h, 1, ZenithArena.islandOf(0, 19), "island 1 south of C");
        Vec3[] spot = {null};
        h.runAfterDelay(START, () -> {
            spot[0] = k.finale().islandSpot(1, p.position()); // the dive's spot: island 1's floor nearest the player
            k.forceAttack("crown_dive", p);
        });
        h.runAfterDelay(START + 6, () -> {
            Vec3 leap = at(c, 0, 0, 4);
            p.teleportTo(h.getLevel(), leap.x, leap.y, leap.z, p.getYRot(), p.getXRot()); // the leap, onto the central island
        });
        h.runAfterDelay(START + AscendedMoves.DIVE_WINDUP - 1,
                () -> AscendantKitTests.standsOnTheHit(h, spot[0], FirstAscendant.GOLD, "the circle on island 1, where the player stood"));
        h.runAfterDelay(START + AscendedMoves.DIVE_WINDUP + AscendedMoves.DIVE_ACTIVE + 2, () -> {
            AscendantKitTests.near(h, 0, on[0], "no hit: the circle struck an empty island");
            CoreTests.eq(h, 0, ZenithArena.islandOf(p.getX() - (c.getX() + 0.5), p.getZ() - (c.getZ() + 0.5)), "on the central island");
            h.succeed();
        });
    }

    private static double horizontal(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }
}
```

Notes for the implementer:
- `AscendantKitTests.standsOnTheHit(h, at, colour, what)` is called on the tick before the hit: a filling zone of that colour over `at` that holds to the hit. The dive's circle is gold (`FirstAscendant.GOLD`, Task 8), centred on `Finale.islandSpot` of the target's island and the target's position as the dive starts (Task 12 made the dive use it), so the spot computed the same way stands under it.
- `RealmSeal.realm()` (Task 13) orders the seals; `getLastDamageSource()` is vanilla's (the last hit's source, kept on the entity).
- Each proof's throne is a test of its own: the Last Ascension's waves strike everything inside its throne's box, and only that.

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_proofs:'`
Expected: `All 4 required tests passed :)`. A proof that fails is a finding about the finale, not about the proof: never weaken a proof (decision O). Report it with the numbers; fix the move (Tasks 8 to 14's code) only where the move breaks its own rule (the push not made safe, a seal refusing a player's arrow), and add the fix's own failing assertion to the move's test batch first.

- [ ] **Step 3: Mutation checks**

1. In `RealmSeal.hurt` refuse projectiles (`if (src.getDirectEntity() instanceof Projectile) return false;` as its first line). Run `^b3b_proofs:theSeals`. Expected: FAIL (`the second shot down by the archer's arrows`). Restore.
2. In `AscendedMoves.galePush` push grounded players by `PUSH_GROUND` without `SafePush` (the plain velocity). Run `^b3b_proofs:theGaleKeeps`. Expected: FAIL (`still on the central island` or `standing on its floor`). Restore.
3. In `AscendedMoves`' dive, pick its spot again from the target at the plunge (at `i == DIVE_WINDUP - DIVE_PLUNGE`, `diveSpot(t)` once more: the circle follows the leap). Run `^b3b_proofs:aDive`. Expected: FAIL (`no hit: the circle struck an empty island`). Restore.

- [ ] **Step 4: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1894 required tests passed :)`.

- [ ] **Step 5: runData, the tree, the encodings**

Run: `./gradlew runData && git status --short`
Expected: ` M` for `TrialTestKit.java`; `??` for `FinaleProofTests.java`. Encodings check (header), with `t26`.

- [ ] **Step 6: Commit**

Message file `...\scratchpad\b3b\t26\msg.txt`:

```
B3b Task 26: his finale's arena proofs in the placed Zenith

Four proofs on thrones of their own, each with a player answering the
mechanic: a flier strikes one seal of the Last Ascension to pieces and
an archer shoots another down, and the waves strike at the share of
the two left; Wing Gale throws a flier back alive and over the arena,
and keeps a grounded player on the central island beside a broken
seam; Crown Dive's circle strikes an empty island after the player
leapt away.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t26/msg.txt`


### Task 27: End to end: a Zenith run through the real break to his real death

**Spec:** §1.5 (victory: loot per participant, the return, owed items), §2.3 (the break in a run: seams, a player on a seam moved, the sky free with its line), §2.5 (the binding ends at the break and with the fight), §4.4 (flow tests). **Decisions:** N (a Zenith run through the break to his real death and the payout; the Great Rush run is Task 23's).

B3a's whole ascent (`ZenithRunTests.aWholeAscentToTheBreak`) now passes the break by a load (`ZenithTestKit.defeat` since Task 5). This task runs the real break inside a live run, twice: with cinematic scenes (140 ticks) and without (60), each to his death in stage 5 from where the break left him, and the payout.

**Files:**
- Modify: `src/main/java/com/celestialascent/test/ZenithTestKit.java` (LF: `shares` out of `defeat`, `finish`)
- Modify: `src/main/java/com/celestialascent/test/TrialTestKit.java` (LF: `K_E2E_BREAK` 161, `K_E2E_PLAIN` 162)
- Test: `src/main/java/com/celestialascent/test/FinaleRunTests.java` (new, LF, batches `b3b_e2e` 1 test and `b3b_e2e_plain` 1 test)

- [ ] **Step 1: The kit**

In `TrialTestKit.java`, after the `K_PROOF_*` line (Task 26) add:

```java
    /** Whole Zenith runs through his real break: cinematic, and with the scenes off. */
    static final int K_E2E_BREAK = 161, K_E2E_PLAIN = 162;
```

In `ZenithTestKit.java` replace `defeat` (Task 5's) by:

```java
    /**
     * His death as a fight past the break brings it, without its 140 ticks: each player's loot share by blows at full
     * health ({@link #shares}), then loaded as the break leaves him ({@link #ascended}), then a blow at 4 % of his health
     * (a capped blow takes about 4.6 % through his armor: a second or a third if one falls short).
     */
    static void defeat(FirstAscendant k, ServerPlayer... players) {
        shares(k, players);
        ascended(k);
        k.setHealth(k.getMaxHealth() * 0.04f);
        for (int i = 0; i < 3 && !k.isDeadOrDying(); i++) strike(k, players[0]);
    }

    /**
     * His death from where he is, for a knight already in his ascended form (his real break behind him): each player's loot
     * share, then a blow at 4 % (a second or a third if one falls short). No load: his form, his flight and the islands
     * stay as the break made them.
     */
    static void finish(FirstAscendant k, ServerPlayer... players) {
        shares(k, players);
        k.setHealth(k.getMaxHealth() * 0.04f);
        for (int i = 0; i < 3 && !k.isDeadOrDying(); i++) strike(k, players[0]);
    }

    /** Each player's loot share (ModConfig.BOSS_LOOT_SHARE) by blows at his full health, at most 10 each. */
    private static void shares(FirstAscendant k, ServerPlayer... players) {
        k.retune(BossTuning.legacy().withPerPlayer(0));
        k.skipIntro();
        double need = ModConfig.BOSS_LOOT_SHARE.get();
        for (ServerPlayer p : players) {
            for (int i = 0; i < 10 && k.lootShare(p.getUUID()) < need; i++) {
                k.setHealth(k.getMaxHealth());
                strike(k, p);
            }
            if (k.lootShare(p.getUUID()) < need) {
                throw new GameTestAssertException("no loot share after 10 strikes: " + p.getGameProfile().getName() + " holds "
                        + k.lootShare(p.getUUID()) + " of the " + need + " needed");
            }
        }
    }
```

(The body of the old `defeat` is these three, in this order; `setHealth(max)` in a stage keeps the stage: a knight in stage 5 stays there.)

- [ ] **Step 2: The runs**

Create `src/main/java/com/celestialascent/test/FinaleRunTests.java` (LF):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.SkyBinding;
import com.celestialascent.ascendant.finale.Finale;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.core.ModConfig;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Whole Zenith runs through his real break to his real death (spec §1.5, §2.3, §2.5; decision N). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FinaleRunTests {
    static final String E2E = "b3b_e2e";
    /** Cinematic scenes off: a batch of its own (the config is the server's). */
    static final String E2E_PLAIN = "b3b_e2e_plain";

    private static boolean skyBound(ServerPlayer p) {
        return p.getAttribute(NeoForgeMod.CREATIVE_FLIGHT).getModifier(SkyBinding.MODIFIER) != null;
    }

    private static int sparks(ServerPlayer p) {
        return AscensionAltar.count(p, s -> s.is(Ascendant.SPARK_OF_THE_FIRST.get()));
    }

    /** The throne's floor (its disc, the 3 layers under C): every block the break's seams and the realms change. */
    private static Map<BlockPos, BlockState> floor(ServerLevel level, BlockPos c) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        int r = (int) Math.ceil(ZenithArena.FLOOR_RADIUS);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > ZenithArena.FLOOR_RADIUS * ZenithArena.FLOOR_RADIUS) continue;
                for (int dy = -ZenithArena.FLOOR_THICK; dy <= -1; dy++) out.put(c.offset(dx, dy, dz), level.getBlockState(c.offset(dx, dy, dz)));
            }
        }
        return out;
    }

    /**
     * The realms in turn (a blow to the next threshold as each comes up), then in the Void realm the blow past 40 %: his
     * break. Returns, each tick, the stage the drive has reached: 0 to 3 the realms, 4 the break begun.
     */
    private static int[] driveToTheBreak(GameTestHelper h, TrialRun run) {
        float[] push = {0.80f, 0.65f, 0.50f, 0.39f};
        int[] next = {0};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.isDeadOrDying() || next[0] > 3 || k.realmUp() != next[0] || k.inScene()) return;
            k.setHealth(k.getMaxHealth() * push[next[0]++]);
        });
        return next;
    }

    /**
     * The whole ascent through his break: the four realms, then the break's 140 ticks in the live run: his echoes gone
     * as it begins; b, put on the seam
     * south of the central island on its first tick, stands on the central island's edge from its tick 68; the seams are gone by
     * its tick 100, when the sky frees (both players' flight back, the line on their action bar); after it he flies, the
     * giant. Then his death from there and the payout: a's Spark in the inventory, b's (a full inventory) owed and handed
     * over beside the Ascension Altar; both back there, the sky released, the throne's floor as placed (the seams restored
     * with him).
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E, timeoutTicks = 1400)
    public static void aWholeAscentThroughTheBreak(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer a = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer b = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        for (int i = 0; i < 36; i++) b.getInventory().setItem(i, new ItemStack(Items.DIRT, 64)); // no room: b's loot is owed
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_BREAK, altar, List.of(), a, b);
        BlockPos c = run.centre();
        Map<BlockPos, BlockState> placed = floor(level, c);
        int[] drive = driveToTheBreak(h, run);
        boolean[] seen = new boolean[5];
        boolean[] owed = {false}, finished = {false};
        h.onEachTick(() -> {
            if (run.phase() == TrialRun.Phase.RETURNING && !owed[0]) {
                owed[0] = PendingItems.get(server).of(b.getUUID()).stream().anyMatch(s -> s.is(Ascendant.SPARK_OF_THE_FIRST.get()));
            }
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.isDeadOrDying()) return;
            long t = BreakTests.breakTick(k);
            if (t == 1) {
                seen[0] = true;
                b.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 10.5, 180f, 0f); // on the seam south of the central island
                CoreTests.eq(h, ZenithArena.SEAM, ZenithArena.island(0, 10), "b stands on a seam");
                CoreTests.eq(h, List.of(), com.celestialascent.ascendant.Echoes.of(k), "his echoes vanished as the break began (the realm's teardown)");
            } else if (t == 70) {
                seen[1] = true;
                CoreTests.eq(h, 0, ZenithArena.islandOf(b.getX() - (c.getX() + 0.5), b.getZ() - (c.getZ() + 0.5)), "b moved onto the central island's edge");
            } else if (t == Finale.SKY_FREE - 1) {
                seen[2] = true;
                for (ServerPlayer p : List.of(a, b)) {
                    SkyBinding.tick(p);
                    h.assertTrue(skyBound(p), "the sky still bound before its beat");
                }
            } else if (t == Finale.SKY_FREE + 1) {
                seen[3] = true;
                h.assertTrue(level.getBlockState(c.offset(0, -1, 10)).isAir(), "the seams gone by the sky's beat");
                for (ServerPlayer p : List.of(a, b)) {
                    SkyBinding.tick(p);
                    h.assertFalse(skyBound(p), "the sky free");
                    h.assertTrue(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.zenith.sky_free"), "the line on the action bar");
                }
            } else if (t < 0 && drive[0] == 4 && seen[3] && !finished[0] && !k.inScene()) {
                seen[4] = true;
                finished[0] = true;
                h.assertTrue(k.flies() && Math.abs(k.formScale() - FirstAscendant.GIANT_SCALE) < 1e-6, "after it he flies, the giant");
                ZenithTestKit.finish(k, a, b);
            }
        });
        h.succeedWhen(() -> {
            for (int i = 0; i < seen.length; i++) h.assertTrue(seen[i], "beat " + i + " seen");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run ended after the return");
            h.assertTrue(owed[0], "b's Spark was owed while b stood in the arena");
            CoreTests.eq(h, 1, sparks(a), "a holds one Spark of the First");
            h.assertTrue(Bosses2Tests.received(b, "trial.celestialascent.delivered"), "b's owed Spark handed over beside the altar");
            for (ServerPlayer p : List.of(a, b)) {
                h.assertTrue(p.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back beside the Ascension Altar");
                SkyBinding.tick(p);
                h.assertFalse(skyBound(p), "the sky released");
            }
            for (Map.Entry<BlockPos, BlockState> e : placed.entrySet()) {
                if (!level.getBlockState(e.getKey()).equals(e.getValue())) h.fail("the floor restored: " + e.getKey() + " is " + level.getBlockState(e.getKey()));
            }
        });
    }

    /**
     * Cinematic scenes off, in a live run: his break takes 60 ticks, the sky free at its scaled beat (43); then his death
     * from there and a's payout, once.
     */
    @GameTest(template = CoreTests.FLOOR, batch = E2E_PLAIN, timeoutTicks = 1000)
    public static void aPlainBreakInARun(GameTestHelper h) {
        TrialTestKit.configForBatch(ModConfig.CINEMATIC_SCENES, false);
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer a = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        TrialRun run = ZenithTestKit.liveThroneRun(h, TrialTestKit.K_E2E_PLAIN, altar, List.of(), a);
        int[] drive = driveToTheBreak(h, run);
        int sky = Finale.beat(Finale.SKY_FREE, FirstAscendant.BREAK_TICKS_PLAIN);
        boolean[] seen = new boolean[3];
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k == null || k.isDeadOrDying()) return;
            long t = BreakTests.breakTick(k);
            if (t == 1) {
                seen[0] = true;
                CoreTests.eq(h, FirstAscendant.BREAK_TICKS_PLAIN, k.sceneLength(), "a 60-tick break");
            } else if (t == sky) {
                seen[1] = true;
                h.assertTrue(k.finale().skyFree(), "the sky free at " + sky);
            } else if (t < 0 && drive[0] == 4 && seen[1] && !seen[2] && !k.inScene()) {
                seen[2] = true;
                ZenithTestKit.finish(k, a);
            }
        });
        h.succeedWhen(() -> {
            for (int i = 0; i < seen.length; i++) h.assertTrue(seen[i], "beat " + i + " seen");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run ended after the return");
            CoreTests.eq(h, 1, sparks(a), "a holds one Spark of the First, once");
        });
    }

    @AfterBatch(batch = E2E_PLAIN)
    public static void restoreScenes(ServerLevel level) {
        TrialTestKit.restoreBatchConfig();
    }
}
```

Notes for the implementer:
- `ZenithArena.island(dx, dz)` returns `SEAM` (-1) for a seam column (B3a); (0, 10) lies on the ring of seams between the central island (radius 9) and island 1 (centre 19, radius 8): Task 6's `nearestIslandEdge(0, 10)` is (0, 9).
- `liveThroneRun` heals its players every tick and holds them where it put them only at the start; b's move to the seam is the test's.
- `ZenithTestKit.knight(h, run)` finds the run's knight (B3a); `realmUp()` is the realm standing now.

Run: `./gradlew runGameTestServer -PtestOnly='^b3b_e2e:|^b3b_e2e_plain:|^b3a_e2e:'`
Expected: `All 7 required tests passed :)` (b3b_e2e 1, b3b_e2e_plain 1, b3a_e2e 5: B3a's runs through `defeat`, unchanged in effect).

- [ ] **Step 3: Mutation checks**

1. In `SeamBreak.movePlayers` move nobody (return at once). Run `^b3b_e2e:`. Expected: FAIL (`b moved onto the central island's edge`). Restore.
2. In `SkyBinding.bound` drop the `skyFree` condition (Task 5's: bound until his death). Run `^b3b_e2e:`. Expected: FAIL (`the sky free`). Restore.
3. In `ZenithTestKit.finish` skip `shares`. Run `^b3b_e2e:`. Expected: FAIL (`a holds one Spark of the First`: no share, no loot). Restore.

- [ ] **Step 4: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1896 required tests passed :)`.

- [ ] **Step 5: runData, the tree, the encodings**

Run: `./gradlew runData && git status --short`
Expected: ` M` for `ZenithTestKit.java`, `TrialTestKit.java`; `??` for `FinaleRunTests.java`. Encodings check (header), with `t27`.

- [ ] **Step 6: Commit**

Message file `...\scratchpad\b3b\t27\msg.txt`:

```
B3b Task 27: whole Zenith runs through his real break

A live run through the four realms and the break's 140 ticks: a player
on a seam moved to the central island's edge at 68, the seams gone and
the sky free at 100 with its line, the giant flying after it; then his
death from there and the payout, owed loot handed over at the altar,
the floor restored with him. The same with cinematic scenes off: a
60-tick break, the sky free at 43.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/test && git status --short` (nothing left), then `git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t27/msg.txt`


### Task 28: The showcase in the real Zenith

**Spec:** §4.4 (shots in the real Zenith: the break, the islands, the ultimate; the real dimension is checked in the dev world's showcase). **Decisions:** O (the showcase in the real Zenith; the coordinator builds the gallery section from its shots), I (the lines on the card in both languages), K (the Great Rush's last act).

These shots come from the real dimension through the real start, as B3a's (B3a Task 23): the Ascension Altar on the stage, a Zenith Sigil in hand, `ZenithStart.start`. B3a's arrival and end steps take a name prefix, so the B3b section runs them under its own names and `-PshowcaseOnly` picks it alone. The section covers:
- in English and German (HUD): his intro card with line 1 under it (the arrival's own shot), the change into the Ender realm with line 2, his break's card with line 5, the sky's line on the action bar as the break frees it, his death's card with line 6;
- the break at its beats (the plates shattering, the wings and the halo half grown, the giant after it), the islands from above with the seams gone, the giant up close with his wings and halo, each of his nine ascended moves frozen on its impact tick, the Last Ascension's four seals round him, his death in the air (both languages run them; the gallery takes the English);
- his Codex chapter's first spread;
- the Great Rush's last act arriving in the Zenith, its bar "The Zenith: First Ascendant" (HUD, English).

The plan does not touch the gallery (the coordinator builds its "B3b" section from these shots).

**Files:**
- Modify: `src/main/java/com/celestialascent/client/Showcase.java` (CRLF: `b3aArrival` and `b3aEndRun` take a prefix; `b3bShots()` and its helpers; its call in `build()`)

- [ ] **Step 1: B3a's arrival and end under a prefix**

In `Showcase.java` (CRLF; Edit tool):

1. `private static void b3aArrival(String suffix) {` becomes `private static void b3aArrival(String prefix, String suffix) {`; inside it, every shot name `"hud_b3a_setup" + suffix`, `"hud_b3a_arrival" + suffix`, `"hud_b3a_intro" + suffix` becomes `"hud_" + prefix + "_setup" + suffix`, `"hud_" + prefix + "_arrival" + suffix`, `"hud_" + prefix + "_intro" + suffix`, and every log text `"[Showcase] b3a: ` becomes `"[Showcase] " + prefix + ": ` (string concatenation in front of the rest of the literal).
2. `private static void b3aEndRun(String suffix) {` becomes `private static void b3aEndRun(String prefix, String suffix) {`, its shot name `"b3a_end" + suffix` becomes `prefix + "_end" + suffix`, its log text the same way.
3. In `b3aShots()` the calls become `b3aArrival("b3a", suffix);` and `b3aEndRun("b3a", suffix);`. Their javadocs: add `{@code prefix}: the shots' and the log's name (b3a, b3b).`
4. In `build()`, after `b3aShots();` add `b3bShots();` on its own line.

- [ ] **Step 2: The section**

Insert after the end of `b3aTrophies()` (before the javadoc `/** The stage, the start, the arrival and the intro card ...`):

```java
    // ------------------------------------------------------------------ B3b: the break and the ascended form

    /** From the push past 40 % to the break's shots (cinematic: 140 ticks): the plates, its card, the wings, the sky's line, the giant. */
    private static final int B3B_PLATES = 20, B3B_CARD = 35, B3B_WINGS = 70, B3B_SKY = 103, B3B_AFTER = 150;
    /** A realm change's scene (70 ticks) and a little: the next push waits for it. */
    private static final int B3B_CHANGE = 80;
    /** How long a frozen ascended move waits: past his moves' latest impact tick but the Last Ascension's (the dive's 28). */
    private static final int B3B_FROZEN_WAIT = 45;
    /** His nine ascended moves, the Last Ascension last (its own shots). */
    private static final String[] B3B_MOVES = {"wing_gale", "crown_dive", "four_realm_beam", "shadow_echo", "elemental_cascade_giant",
            "starfall_giant", "blink_chain_giant", "void_grasp_giant"};

    /**
     * B3b, in the real Zenith through the real start (B3a's arrival and end, under b3b names). In English and German, with
     * the HUD: his intro card with line 1 under it, the change into the Ender realm with line 2, his break's card with
     * line 5, the sky's line on the action bar as the break frees it, his death's card with line 6. In both, without the
     * HUD: the break at its beats; in English then the islands from above, the giant up close, each ascended move frozen on
     * its impact tick, the Last Ascension's seals; his death in the air. Then his Codex chapter, and the Great Rush's last
     * act arriving in the Zenith. Every step is named b3b_* or hud_b3b_*, so -PshowcaseOnly="(hud_)?b3b_.*" runs exactly
     * these.
     */
    private static void b3bShots() {
        for (String suffix : new String[]{"", "_de"}) {
            b3aArrival("b3b", suffix);
            b3bToTheBreak(suffix);
            b3bBreak(suffix);
            if (suffix.isEmpty()) b3bTour();
            b3bDeath(suffix);
            b3aEndRun("b3b", suffix);
        }
        codex("b3b_codex_finale", null, "ascendant_finale", null);
        b3bGreatRush();
        STEPS.add(new Step(10, p -> {
            b3aGiveBack(p);
            b2aGiveBack(p);
            client(() -> {
                Minecraft.getInstance().setScreen(null);
                Minecraft.getInstance().gameRenderer.setRenderHand(true);
                if (languageBefore != null) language(languageBefore);
                languageBefore = null;
            });
        }, "b3b_give_back", 0, 0, CameraType.FIRST_PERSON));
    }

    /**
     * Through the realms to the Void: the change into the Ender realm shot with its card and line 2 (HUD, 35 ticks in, as
     * B3a's realm cards), 7 before him after its shockwave; then, once that scene is over (80 after the push), the pushes
     * into the Stars and the Void realm, each after the scene before it. A step's action runs as it begins; its shot is
     * taken when its wait is over.
     */
    private static void b3bToTheBreak(String suffix) {
        step(B3A_PUSH_TICKS, "b3b_change_push" + suffix, 180, -2, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            if (k.inScene()) k.skipIntro();
            b3aHome(k);
            k.setHealth(k.getMaxHealth() * B3A_PUSH[0]);
        });
        step(B3A_CARD_SHOT - B3A_PUSH_TICKS, "hud_b3b_change" + suffix, 0, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
            if (k != null) b3aFront(p, k, 7, 2.5);
        });
        step(B3B_CHANGE - B3A_CARD_SHOT, null, 0, 0, CameraType.FIRST_PERSON, p -> {}); // the Ender scene runs out
        for (int r = 1; r <= 2; r++) {
            int push = r;
            step(B3B_CHANGE, "b3b_push_" + B3A_REALMS[r + 1] + suffix, 0, 0, CameraType.FIRST_PERSON, p -> {
                FirstAscendant k = b3aKnight(p);
                if (k == null) return;
                b3aHome(k);
                k.setHealth(k.getMaxHealth() * B3A_PUSH[push]);
            });
        }
    }

    /**
     * His break, cinematic (140 ticks), seen from the south island: a blow past 40 % once the Void realm's scene is over
     * (the push before it waited 80);
     * the plates bursting (20), the card with line 5 (35, HUD), the wings and the halo half grown as he is (70), the sky's
     * line on the action bar (103, HUD: the camera is a survival player in the run), the giant flying after it (150).
     */
    private static void b3bBreak(String suffix) {
        step(1, "b3b_break_push" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            b3aHome(k);
            b3aAim(p, 0.5, 3, 16.5, 0.5, 6, 0.5);
            k.setHealth(k.getMaxHealth() * (FirstAscendant.BREAK - 0.01f));
        });
        step(B3B_PLATES - 1, "b3b_break_plates" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> b3aAim(p, 0.5, 4, 14.5, 0.5, 5, 0.5));
        step(B3B_CARD - B3B_PLATES, "hud_b3b_break" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> b3aAim(p, 0.5, 4, 16.5, 0.5, 6, 0.5));
        step(B3B_WINGS - B3B_CARD, "b3b_break_wings" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> b3aAim(p, 0.5, 6, 20.5, 0.5, 10, 0.5));
        step(B3B_SKY - B3B_WINGS, "hud_b3b_sky" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> b3aAim(p, 0.5, 6, 22.5, 0.5, 12, 0.5));
        step(B3B_AFTER - B3B_SKY, "b3b_break_after" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3b: after the break: stage {}, flies {}, scale {}, the sky free {}, the sky bound on the camera {}",
                    k == null ? -1 : k.phase(), k != null && k.flies(), k == null ? 0 : k.formScale(), k != null && k.skyFree(),
                    com.celestialascent.ascendant.SkyBinding.bound(p));
            if (k != null) b3aFront(p, k, 18, 8);
        });
    }

    /** In English, the camera creative and flying: the islands, the giant up close, his moves, the Last Ascension. */
    private static void b3bTour() {
        step(20, "b3b_islands", 0, 90, CameraType.FIRST_PERSON, p -> {
            b2aMode(p);
            b3aAim(p, 0.5, 64, 0.6, 0.5, 0, 0.5); // straight down over C: the seven islands, the seams gone
        });
        step(20, "b3b_giant", 0, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            k.setTarget(null);
            b3aFront(p, k, 16, 6);
        });
        for (String id : B3B_MOVES) b3bAttack(id);
        b3bUltimate();
    }

    /**
     * One ascended move frozen on its impact tick: a stand on the central island 8 south of C as its target, the camera
     * south-west of it and high enough to frame the giant above it and the warning zone on the floor; then the hit.
     */
    private static void b3bAttack(String id) {
        step(15, "b3b_attack_" + id + "_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b3aClearStands(p);
            b3aStand(p, 0, 8);
            b3aAim(p, -18.5, 12, 26.5, 0.5, 4, 6.5);
        });
        step(B3B_FROZEN_WAIT, "b3b_attack_" + id, 0, 0, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            net.minecraft.world.entity.LivingEntity target = b3aTarget(p);
            if (k == null || target == null) return;
            k.setTarget(target);
            k.forceAttack(id, target);
            cmd(p, "tick freeze");
            cmd(p, "tick step " + k.attack(id).impactTick());
        });
        step(10, "b3b_attack_" + id + "_hit", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick step " + B3A_HIT_STEPS));
    }

    /**
     * The Last Ascension: he rises over C and charges; 60 ticks into the charge his four seals circle him (the camera on the
     * central island looking up); its first wave frozen on its impact tick.
     */
    private static void b3bUltimate() {
        step(15, "b3b_ultimate_setup", 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b3aClearStands(p);
            b3aStand(p, 0, 8);
        });
        step(com.celestialascent.ascendant.finale.LastAscension.RISE + 60, "b3b_ultimate_seals", 0, -60, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            net.minecraft.world.entity.LivingEntity target = b3aTarget(p);
            if (k == null || target == null) return;
            k.setTarget(target);
            k.forceAttack(com.celestialascent.ascendant.finale.LastAscension.ID, target);
            b3aAim(p, 0.5, 2, 12.5, 0.5, 24, 0.5);
        });
        step(com.celestialascent.ascendant.finale.LastAscension.CHARGE - 50, "b3b_ultimate_wave", 0, -30, CameraType.FIRST_PERSON, p -> {
            FirstAscendant k = b3aKnight(p);
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3b: the Last Ascension: running {}, seals {}",
                    k != null && k.isAttacking(), k == null ? 0 : k.finale().seals().size());
            b3aAim(p, -16.5, 6, 24.5, 0.5, 14, 0.5);
        });
        step(30, "b3b_ultimate_after", 0, 0, CameraType.FIRST_PERSON, p -> cmd(p, "tick unfreeze"));
    }

    /**
     * His death in the air: the camera's share (B1's net off for the blow, as B3a's death), a blow at 4 %; its card with
     * line 6 (HUD), then, the card gone, him hanging still in the air; the throne after it.
     */
    private static void b3bDeath(String suffix) {
        step(40, "b3b_death_push" + suffix, 0, 0, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            b3aClearStands(p);
            FirstAscendant k = b3aKnight(p);
            if (k == null) return;
            b3aFront(p, k, 16, 6);
            k.retune(com.celestialascent.boss.difficulty.BossTuning.legacy().withPerPlayer(0));
            var mobLoot = p.server.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT);
            if (b3aMobLootBefore == null) b3aMobLootBefore = mobLoot.get();
            mobLoot.set(true, p.server);
            k.setHealth(k.getMaxHealth() * 0.04f); // a capped blow takes about 4.6 % through his armor
            for (int i = 0; i < 3 && !k.isDeadOrDying(); i++) {
                k.invulnerableTime = 0;
                k.hurt(p.damageSources().playerAttack(p), 1e6f);
            }
        });
        step(B3A_CARD_SHOT, "hud_b3b_death" + suffix, 0, 0, CameraType.FIRST_PERSON, p -> {});
        step(45, "b3b_death_air" + suffix, 0, 0, CameraType.FIRST_PERSON, p -> {}); // 120 after the blow: his DEATH scene's 140 not yet over
        step(60, "b3b_zenith_after" + suffix, 180, 50, CameraType.FIRST_PERSON, p -> {
            b3aFeetAt(p, 0.5, 34, 30.5, 180, 50); // the islands joined again: the seams restored with him
            b3aMobLootBack(p);
        });
    }

    /**
     * The Great Rush's last act (decision K): a Great Rush started for the camera at a Trial Altar on the stage (every
     * unlock granted, its seals given), its arrivals of 100 ticks and pauses of 10; each of its ten colosseum bosses killed
     * as it comes (each step kills the boss that came during the step before: eleven steps for ten bosses); after the Void
     * Sovereign the run moves into a Zenith arena: the arrival there, about 50 ticks in (HUD: the bar "The Zenith: First
     * Ascendant · 3 s"); the run ended after it.
     */
    private static void b3bGreatRush() {
        step(40, "hud_b3b_rush_setup", 0, 20, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tick unfreeze");
            discardBosses(p);
            cmd(p, "execute in minecraft:overworld run tp @s 0.5 200 -0.5 0 20");
            b3aGrant(p);
            for (com.celestialascent.trial.Rush r : List.of(com.celestialascent.trial.Rush.TITANS, com.celestialascent.trial.Rush.EMPIRE_ABYSS,
                    com.celestialascent.trial.Rush.STARS)) {
                for (ResourceLocation b : r.bosses()) com.celestialascent.progress.Progress.recordKill(p, b);
                com.celestialascent.trial.TrialProgress.recordWin(p, r, AscensionTier.I);
            }
            com.celestialascent.progress.Progress.recordKill(p, TrialRun.ZENITH_BOSS);
            p.getInventory().add(new net.minecraft.world.item.ItemStack(com.celestialascent.boss.ascension.AscensionItems.SEAL.get(),
                    com.celestialascent.trial.Rush.GREAT.seals()));
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            p.getAbilities().invulnerable = true;
            p.onUpdateAbilities();
            p.server.overworld().setBlock(B3A_ALTAR, com.celestialascent.trial.TrialItems.TRIAL_ALTAR.get().defaultBlockState(), 3);
            TrialRun run = TrialStart.tryStart(p, net.minecraft.core.GlobalPos.of(net.minecraft.world.level.Level.OVERWORLD, B3A_ALTAR),
                    p.server.getLevel(Travel.TRIAL), com.celestialascent.trial.Rush.GREAT, AscensionTier.I, TrialArena.Grid.DEFAULT,
                    new com.celestialascent.trial.TrialTimings(100, 10, 200, 100));
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3b: the Great Rush started: {}, its Zenith {}", run != null,
                    run == null ? null : run.next());
        });
        for (int i = 0; i <= 10; i++) {
            step(i == 0 ? 110 : 25, "b3b_rush_boss_" + i, 0, 0, CameraType.FIRST_PERSON, p -> {
                TrialRun run = b2bRun(p);
                ServerLevel level = run == null ? null : p.server.getLevel(run.level());
                CelestialBoss b = level == null ? null : run.currentBoss(level);
                if (b != null && b.isAlive()) {
                    b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
                    b.discard();
                }
            });
        }
        step(35, "hud_b3b_rush_zenith", 180, 0, CameraType.FIRST_PERSON, p -> {
            TrialRun run = b2bRun(p);
            com.mojang.logging.LogUtils.getLogger().info("[Showcase] b3b: the last act: arena {}, phase {}, next boss {}, the camera in {}",
                    run == null ? null : run.arena().kind(), run == null ? null : run.phase(), run == null ? null : run.bossType(),
                    p.level().dimension().location());
        });
        step(20, "b3b_rush_end", 0, 0, CameraType.FIRST_PERSON, p -> {
            TrialRun run = b2bRun(p);
            if (run == null) return;
            TrialFlow.end(p.server, run);
            TrialFlow.returnToAltar(p, run.altar());
            p.server.overworld().setBlock(B3A_ALTAR, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        });
    }
```

Imports this needs that `Showcase.java` may lack: `com.celestialascent.trial.TrialStart`, `com.celestialascent.trial.TrialArena`, `com.celestialascent.boss.CelestialBoss` (check with `grep -n "^import com.celestialascent.trial\|^import com.celestialascent.boss.CelestialBoss" src/main/java/com/celestialascent/client/Showcase.java`; `TrialRun`, `TrialFlow`, `Travel`, `AscensionTier` are imported for B2b's and B3a's sections). The B3a constants used here (`B3A_PUSH`, `B3A_PUSH_TICKS`, `B3A_REALMS`, `B3A_CARD_SHOT`, `B3A_HIT_STEPS`, `B3A_ALTAR`) and helpers (`b3aKnight`, `b3aHome`, `b3aFront`, `b3aAim`, `b3aStand`, `b3aTarget`, `b3aClearStands`, `b3aFeetAt`, `b3aGrant`, `b3aGiveBack`, `b3aMobLootBack`, `b3aMobLootBefore`, `b2aMode`, `b2aGiveBack`, `b2bRun`, `discardBosses`, `cmd`, `client`, `language`, `languageBefore`, `codex`) are B3a's and B2's, in the same class.

`codex(shot, kills, chapter, anchor)` with `kills` null opens the chapter for the camera's own kills (B2's spreads pass null).

- [ ] **Step 3: It compiles, and the suite**

Run: `./gradlew compileJava`
Expected: `BUILD SUCCESSFUL`.

Run: `./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t28/suite.log 2>&1; grep -n "required tests passed\|tests failed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t28/suite.log`
Expected: `All 1896 required tests passed :)`.

- [ ] **Step 4: The showcase, under the lock**

Write `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3b\t28\run_showcase.sh` (LF):

```bash
#!/usr/bin/env bash
# One showcase run of B3b's shots under the shared lock. The lock's heartbeat lives as long as this script.
set -u
T=/c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t28
cd /c/modwork/ca_feature/bosses2 || exit 2
bash C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh wait b3b "$T/lock.log" || exit 1
rm -rf run/saves/devworld && mkdir -p run/saves && cp -r run/devworld run/saves/devworld
mkdir -p "$T/old_shots" && find run/screenshots -maxdepth 1 -name 'ca_*b3b*' -exec mv {} "$T/old_shots/" \; 2>/dev/null
./gradlew runClient -Pshowcase -PshowcaseOnly='(hud_)?b3b_.*' > "$T/showcase.log" 2>&1
rc=$?
bash C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh release b3b
exit $rc
```

Run it in the background: `bash /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t28/run_showcase.sh` (Bash with `run_in_background`; wait for its notification, do not poll). While it waits for the lock, `fairlock.sh status` shows the queue.

- [ ] **Step 5: The log's checks**

Run: `grep -n "\[Showcase\] b3b" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t28/showcase.log`
Expected, twice (once per language): `the Zenith is loaded: true`; `the ascent started: kind ZENITH, arena ZENITH at ...; the sigil paid: true`; `the sky bound on the camera: true ...`; `after the break: stage 4, flies true, scale 3.0, the sky free true, the sky bound on the camera false`; `the ascent ended; ... the sky bound: false`. Once: `the Last Ascension: running true, seals 4`; `the Great Rush started: true, its Zenith RunArena[kind=ZENITH, ...]`; `the last act: arena ZENITH, phase ARRIVING, next boss celestialascent:first_ascendant, the camera in celestialascent:zenith`. No `did not start` warning, no exception from `Showcase`.

- [ ] **Step 6: Look at every shot**

List them: `ls -la --time-style=+%H:%M run/screenshots/ | grep b3b` (only shots newer than this run count). Read each with the Read tool and check:

| Shot | What it must show |
|---|---|
| `ca_hud_b3b_intro`, `_de` | the card "FIRST ASCENDANT" over his epithet, and under it in italics line 1: "Another who would ascend. I was the first. I will be the last." / "Noch einer, der aufsteigen will. Ich war der Erste. Ich werde der Letzte sein." (wrapped inside the band) |
| `ca_hud_b3b_change`, `_de` | the card "Stage II" over "Realm of the Ender", line 2 under it |
| `ca_b3b_break_plates`, `_de` | his plates shrinking away, gold shards round his shoulders and hips, his feet leaving the floor |
| `ca_hud_b3b_break`, `_de` | the break's card (stage V, "Ascended" / "Aufgestiegen") and line 5: "Enough! Behold what ascension truly means!" / "Genug! Sieh, was Aufstieg wirklich bedeutet!" |
| `ca_b3b_break_wings`, `_de` | him half grown, the wings and the four-coloured halo half grown, the blade raised to the sky |
| `ca_hud_b3b_sky`, `_de` | "The sky is free" / "Der Himmel ist frei" on the action bar; the seams gone between the islands |
| `ca_b3b_break_after`, `_de` | the giant hovering, three times his size, wings spread, the halo turning |
| `ca_b3b_islands` | seven islands from straight above, the void between them, the throne on its dais |
| `ca_b3b_giant` | the giant up close: no plates, the wings and the halo in the four realms' colours |
| `ca_b3b_attack_<id>` (8) | each move at its impact: the gale's cone, the dive's circle on the stand's island, the beam in a realm's colour along its warning line, Shadow Echo's clenched hand, the four giants' island-sized zones; nothing of the giant through the floor while he is over it |
| `ca_b3b_ultimate_seals` | four lit realm lamps circling him high above the central island |
| `ca_b3b_ultimate_wave` | the first wave's gold circle round the arena |
| `ca_hud_b3b_death`, `_de` | the "Defeated" card, line 6: "The crown... is heavy. Bear it better than I did." / "Die Krone … ist schwer. Trag sie besser als ich." |
| `ca_b3b_death_air`, `_de` | him hanging still in the air, head bowed, the blade hanging from his fist |
| `ca_b3b_zenith_after`, `_de` | the throne as at the arrival: the seams back, no lamp lit |
| `ca_b3b_codex_finale` | his chapter's first spread: the title, the story, the ascent, the sigil's recipe |
| `ca_hud_b3b_rush_zenith` | the Zenith from its arrival pad, the bar "The Zenith: First Ascendant · 3 s" |

The *_setup, *_push, *_after (of the tour), *_hit, b3b_end, b3b_rush_boss_*, b3b_rush_end and b3b_give_back shots need no check.

What to do with a wrong shot (as B3a's Task 23):
- the showcase wrong (framing, timing, a step that did nothing): fix the section;
- the game wrong (a missing line, a seam not restored, a zone where its hit is not): fix it in this task, with a failing GameTest first where one can catch it;
- a clip or the model wrong: fix the art script of Tasks 16 to 19, regenerate (with the E4h proof), and keep that task's checks passing.

After any fix, rerun Step 4 once. If a shot is still wrong after that rerun, report it rather than rerunning again.

When done, kill every waiter and runner you started: `fairlock.sh status` must not show `b3b`, and no `java` process of this worktree's `runClient` may be left. Copy the run's `ca_*b3b*.png` to `...\scratchpad\b3b\t28\shots\` (the report names them).

- [ ] **Step 7: runData and the tree**

Run: `./gradlew runData` (it must change nothing), then `git status --short`.
Expected: ` M src/main/java/com/celestialascent/client/Showcase.java`, plus the files of any fix from Step 6, nothing else (`run/` is ignored).

- [ ] **Step 8: Encodings check** (header), with `t28`. `Showcase.java` keeps CRLF: `python -I -c "import sys;d=open(sys.argv[1],'rb').read();print(d.count(b'\r\n'),d.count(b'\n'))" src/main/java/com/celestialascent/client/Showcase.java` prints two equal numbers.

- [ ] **Step 9: Commit**

Message file `...\scratchpad\b3b\t28\msg.txt`:

```
B3b Task 28: the showcase in the real Zenith

B3a's arrival and end take a name prefix; the B3b section runs them
and shoots, in both languages, his lines under the cards (the intro,
the change into Ender, the break, the death) and the sky's line, the
break at its beats; in English the islands, the giant, his nine
ascended moves on their impact ticks, the Last Ascension's seals and
wave, his death in the air; his Codex chapter; and the Great Rush's
last act arriving in the Zenith.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add src/main/java/com/celestialascent/client/Showcase.java && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t28/msg.txt` (add the files of any fix to the `git add`).


---

## Phase K: docs and the closing

### Task 29: The docs: BALANCE "B3b" complete, LANE-GUIDE §3.16

**Decisions:** O (BALANCE's B3b section with the decisions, "Notes for C/D/E" and "Known limits"; LANE-GUIDE §3.16), and every decision the plan adapted (its notes 1 to 19).

BALANCE's section "B3b: the break and the ascended form" has its anchors, the finale's damage table and decisions 1 to 9 (Task 1), and the bench (Task 25). This task adds the rest of the plan's decisions, the reviews' decisions, what B3b built, the tests, the notes for the sub-projects after it, the known limits; and LANE-GUIDE's §3.16, the finale's cheat sheet. Both files are CRLF: the script writes CRLF.

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (CRLF)
- Modify: `docs/bosses2/LANE-GUIDE.md` (CRLF)
- Create (scratch): `...\scratchpad\b3b\t29\docs.py`

- [ ] **Step 1: The reviews' decisions**

The coordinator's brief for this task lists the decisions the task reviews took that changed what the plan wrote (fixes, amendments). Write them into `...\scratchpad\b3b\t29\reviews.md`, one numbered line each, in the BALANCE style (a bold head, then the rule and its reason). None given: the file says `None: every task as the plan wrote it.`

- [ ] **Step 2: The script**

Create `C:\Users\thesk\AppData\Local\Temp\claude\60eb67a2ef544695\5ce1c9a8-253e-414c-a81f-e4fc326e3965\scratchpad\b3b\t29\docs.py`:

````python
"""B3b Task 29: BALANCE's B3b section completed, LANE-GUIDE §3.16 inserted. CRLF in, CRLF out; strict UTF-8.
python -I docs.py (from the worktree's root)."""
import pathlib
import sys

ROOT = pathlib.Path.cwd()
T = pathlib.Path(sys.argv[0]).resolve().parent
balance = ROOT / "docs/bosses2/BALANCE.md"
guide = ROOT / "docs/bosses2/LANE-GUIDE.md"
reviews = (T / "reviews.md").read_text(encoding="utf-8").strip()

BALANCE_ADD = """
### Decisions taken where the spec was silent (continued)

10. **The break's lift and growth keep him clear** (decision D): his box grows about its feet from tick 40 to 100; a body that would not fit where the lift left him goes over C first (`Finale.grownFits`, checked once as the growth begins, and at once in a break resumed after a reload); his flight's guard waits while the lift moves him (`Finale.lifting`), so the lift only rises.
11. **The seams break in rings from the centre out, ticks 70 to 100** (decision E), 1406 columns, 4218 edits on a whole template, as arena edits his removal restores; players on a seam at tick 68 go to the nearest island edge; a refusing arena keeps the platform whole.
12. **The box is 46, the soft edge 40** (decision E): past 40 from C a flier or a glider is pushed back every step (0.8), its line at most once every 40 ticks; spectators, players outside the box and players on the ground are left alone (the fall rescue has a grounded player past 40). The fall rescue lands on the nearest safe floor to the fall point, outside his box and never on a gate's pillar (a ruin out of the islands' reach once the seams are gone).
13. **The giant grasp's pull is its own** (decision G): `SafePush.sprintablePull(victim, 0.0937)` a tick (LANE-GUIDE trap 10), which settles at about 0.1127 on land, between a walk's push (0.098) and a sprint's (0.127), so a sprinter outruns it and a walker is drawn in (each by nearly a block over its 60 ticks); a flier is pulled toward his body, up or down, settling at 0.9 of its own sprinting flight; a glider is not pulled.
14. **The cascade giant's riders are the Elements realm's own** (`ElementsRealm.elementOn`), so frost, tide, storm and magma act as in the realm.
15. **A realm seal is a lit realm lamp** (`client/RealmSealRenderer`, shrinking as it breaks), no model of its own: 30 health at tier I solo, scaled as his health is (`FirstAscendant.sealHealth`).
16. **The renderer's shadow follows his scale** through one framework hook (`CelestialBoss.shadowScale`, 1 for every other boss).
17. **His timings carry his looks** (`lookStages`, written only where a boss has other than three), so the toolkit counts his five stages from his timings, not from his attacks.
18. **The riposte's tell is a glow bone** (final review M2): a tint multiplies the texture and cannot make the blade brighter, so a sheath of white light (`blade_glow`, every texel glow-masked, full-bright through `BossRenderer`'s existing `AutoGlowingGeoLayer`: no new render path) shows only in the riposte's tell, while a reserved `BLADE_ELEMENT` value says the window is open; `boneTint` gives it no element. Hidden everywhere else (stages 1 to 4 outside the tell, the break, stage 5). The chest dust goes.
19. **His stage-5 clips are a flier's** (decision H): no floor clearance in the air, blade depth and blend sweep as everywhere; the break's clip is floor-checked to its tick 10, the death is a flier's from the realms' first frame; cut seams the check refuses pop (`FirstAscendant.CUT_POPS`, B3a's rule): ten cuts into `phase5` and seven of his ascended moves' cuts into the stagger or the death, 58 popped seams in all (37 of the 95 cut seams blend). The body check still counts his plates (`plate_chest`, the pauldrons, the tassets) as his body in stage-5 clips, where they are hidden: conservative, so some poses keep clear of a breastplate nobody sees.
20. **His lines are italics under the card, without quotation marks** (decision I); the German condition line of the Great Rush drops "auf beliebiger Stufe" to fit the altar's three lines, and the English drops "at any tier" with it (the Codex keeps the whole rule).
21. **The next step after the Ascendant armour is him** (`NextStep.FINALE`: its keys do not name the Zenith, so `AscendantTextTests`' sweep leaves them alone); "every constellation shines" needs his kill. The Codex's front page keeps its six rungs (the seventh does not fit, and the ascendant rung is complete by wearing the set).
22. **The Great Rush's Zenith waits placed, not forced, until the move** (decision K): only the current arena's chunks stay loaded.
23. **The optional seam-window polish is not done** (decision H): its hook would sit in the shared export every boss's byte-identical proof rests on.

### Decisions the reviews took

{reviews}

### What B3b built

- **The framework:** `CelestialBoss.transitionTicks(newPhase, cinematic)`, `poiseLocked()`, `shadowScale(pt)`, `giveLoot` answering whether it paid (an unpaid trophy claim released); the timings' `transitionByStage` and `lookStages`; every other boss as before (pinned).
- **His form:** a synced scale (1 to 3, saved as `Scale`), his box, eyes and shadow following it; flight without `FlyingBoss` (`ascendant/finale/FinaleMotion`: bounds, hover, guard); the break's 140 ticks (60 plain) beat by beat (`Finale`); the islands and the seams (`ZenithArena` helpers, `SeamBreak`); the soft edge; the sky freed at the break (`SkyBinding`).
- **His moves:** Wing Gale, Crown Dive, Four Realm Beam, Shadow Echo, the four giant variants and the Last Ascension with its four realm seals (`AscendedMoves`, `GiantMoves`, `LastAscension`, `RealmSeal`), each its own clip; the combo `ascended_onslaught`.
- **His look and clips:** plates that shatter, wings and a halo that grow and turn, the riposte's glow; `idle_p5`, `walk_p5`, `phase5`, the death in the air, nine attack clips; the toolkit's fifth stage, every other boss's assets byte-identical.
- **His voice and the Codex:** six lines under the scene card (`SceneLines`), his chapter "The First Ascendant", the next step, the ascended hint.
- **The Great Rush:** eleven bosses, his kill in its unlock, its old times dropped once (`TrialRecords` Version 2), its last act in a Zenith arena reserved at the start (`TrialRun.next`, `TrialFlow.moveOn`).
- **The bench:** the seals' chore, the ring's helper, his health, typical hit and target (above).

### Tests

The new batches: `b3b_hooks`, `b3b_scale`, `b3b_flight`, `b3b_break`, `b3b_break_plain`, `b3b_islands`, `b3b_break_refused`, `b3b_edge`, `b3b_moves`, `b3b_shadow`, `b3b_beam`, `b3b_giants`, `b3b_seals`, `b3b_ultimate`, `b3b_tiers`, `b3b_art`, `b3b_texts`, `b3b_codex`, `b3b_rush`, `b3b_rush_run`, `b3b_bench`, `b3b_proofs`, `b3b_e2e`, `b3b_e2e_plain`: 64 tests, the suite 1832 to 1896. Far-origin grids 132 to 162. The art toolkit's unit tests: 70.

### Notes for C, D and E

- **Armour stage V** (Evolution 2.0) takes the Spark of the First; the tier bench's V/I goal (x1.5) is checked once a stage V exists (B2a).
- **The port pass:** `SkyBinding` holds the bound sky's mechanism (the creative-flight attribute) in one place, to swap on targets without it; his scale is a synced float with `refreshDimensions`, not the vanilla scale attribute the 1.20.x targets lack; the Zenith's dimension JSON and its throne template are the files a target needs; `BossScenePayload` did not change.
- **The realms' own state** still survives their teardown (B3a's note); nothing in B3b asks whether a realm stands.
- **`RealmHost`** is at 53 methods (`shadowedRun` added); `FinaleHost` holds the finale's own.
- **Balance:** the knight's Void Grasp margin and the borrowed crescent were left as B3a measured them unless the bench showed a need (Task 25 says which).

### Known limits

- **The death is a flier's.** A command's kill in his four realms plays it on the ground: the blade then goes through the floor for its 140 ticks.
- **The stagger keeps its ground clip** in stage 5: he staggers in the air with his feet as if standing.
- **A scene cut by a scene** (the break by a command's kill, `phase4` into `phase5`) is neither checked nor popped (B3a's limit, now with `phase5`).
- **A refusing arena keeps the platform whole** (mob griefing off, arena changes off, a claim): no islands, the seams stay; his moves pick their spots by position.
- **Fliers below the rescue line are rescued and pay** (decision E); a creative participant is rescued for free (kept from B3a).
- **The Last Ascension's waves under R1's floor** (9.6 with one seal left) are a reward, not an attack's hit.
- **A reload restarts the Last Ascension's clock.** His ascended form's time (`Finale.ascendedTicks`, from its setup) is not saved, so a knight loaded into stage 5 waits its 400 ticks (`LastAscension.NOT_BEFORE`) again. Only a knight summoned outside a run meets it: a Zenith fight never goes on across a reload.
- **The bench reaches him through the charge** without a reach check (its bias, above).
- **The plain break plays its clip faster than its beats**: the 140-tick clip at speed 2 against beats scaled by 60/140.
- **His lines need cinematic scenes**: with them off there is no card, so no line.
- **The Codex's front page counts ten bosses**: his kill shows in the next step and the tiers' tooltip.
- **The bake's seam windows** stay (B3a's 11; his new clips add none), each held by `window_check`.
- **No ultimate waits for a weakened player** (none of the ten does).
"""

SECTION_316 = """
### 3.16 The finale (B3b: `ascendant/finale/`)

| Piece | What it gives |
|---|---|
| `CelestialBoss.transitionTicks(newPhase, cinematic)` | a stage change's own length (his break 140/60); the timings write `transitionByStage` |
| `CelestialBoss.poiseLocked()` | true while a channel must not be staggered away (his Last Ascension's windup and active ticks) |
| `CelestialBoss.shadowScale(pt)` | the renderer's shadow factor (his scale) |
| `FirstAscendant.formScale()`, `setFormScale(f)`, `GIANT_SCALE` | the synced scale, 1 to 3, his box and eyes with it |
| `FinaleHost` (extends `RealmHost`) | `finale()`, `formScale()`, `setFormScale()`, `moveSelf()`, `leaveShadow(...)`, `elementOn(...)`, `ultimateHit(r)` |
| `Finale` | the break's beats (`beat(tick, length)`, `LIFT_END`, `PLATES_*`, `GROW_*`, `SKY_FREE`), `finaleGround(p)`, `centre()`, `onThrone()`, `islandSpot(k, p)`, `seams()`, shadow charges, `ascendedTicks()`, the seals |
| `FinaleMotion` | flight bounds (radius 28, floor 2, ceiling 24 over C), the hover (5 up, 8 off), the guard, `aloft(e)` |
| `SeamBreak` | the seams in rings (70 to 100), players moved at 68, `TAG` `finale/seams` |
| `FinaleMoves` | a move group's base: `begin()`, `shadowed()`, `ground(p)`, `toward(p)`, `untilHitAt(hit)` |
| `ZenithArena` | `ISLANDS`, `islandCentre(k)`, `islandRadius(k)`, `islandOf(dx, dz)`, `nearestIslandEdge`, `safeFloorNear`, `BOX_RADIUS` 46, `SOFT_EDGE` 40 |
| `SceneLines` | the lines by boss path, scene and stage; `wrapWidth`, `MIN_WRAP`, `MAX_ROWS` |
| `TrialRun.next()`, `arenas()`, `nextArena()`, `arriving(until)` | a run's last act in another arena (the Great Rush's Zenith) |

Hard rules of the finale:
- a zone in stage 5 lies on `Finale.finaleGround` (never `floor(position())`, which looks from his height in flight);
- a warning drawn as an attack starts stands to its hit with `untilHitAt(hit)` (any callback) or `untilHit` (from `onStart`);
- a moving warning is steady (`isSteady`): tests check it with a moving zone's own check, not `standsOnTheHit`;
- every hit has its class (hazard or blow) and its row in `AscendantDamage.FINALE`;
- a new stage-5 clip starts and ends on `idle_p5` (`hold_guard`, `hover_feet`), its inner beats read from Java (`ATTACKS.beat`).
"""

def crlf(s):
    return s.replace("\r\n", "\n").replace("\n", "\r\n").encode("utf-8")

b = balance.read_bytes()
assert b.endswith(b"\r\n") and b"## B3b: the break and the ascended form" in b
balance.write_bytes(b + crlf(BALANCE_ADD.replace("{reviews}", reviews)))

g = guide.read_bytes().decode("utf-8")
start = g.index("### 3.15 ")
nxt = min(i for i in (g.find("\r\n### ", start + 10), g.find("\r\n## ", start + 10)) if i > 0)
g = g[:nxt + 2] + SECTION_316.lstrip("\n").replace("\n", "\r\n") + "\r\n" + g[nxt + 2:]
guide.write_bytes(g.encode("utf-8"))
print("balance and lane guide written")
````

Run, from the worktree: `python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t29/docs.py`
Expected: `balance and lane guide written`.

- [ ] **Step 3: Check them**

Run: `grep -n "^### " docs/bosses2/BALANCE.md | tail -12` and `grep -n "^### 3.1[56]" docs/bosses2/LANE-GUIDE.md`
Expected: BALANCE's B3b section ends with its subsections in this order: Anchors, The finale's damage table, Decisions ..., Bench (B3b Task 25), Decisions ... (continued), Decisions the reviews took, What B3b built, Tests, Notes for C, D and E, Known limits; LANE-GUIDE has 3.15, then 3.16, then the heading that followed 3.15 before.

Run: `python -I -c "import sys;[print(f, open(f,'rb').read().count(b'\r\n'), open(f,'rb').read().count(b'\n'), open(f,encoding='utf-8',errors='strict').read().count('\ufffd')) for f in sys.argv[1:]]" docs/bosses2/BALANCE.md docs/bosses2/LANE-GUIDE.md`
Expected: for each, the first two numbers equal (every line CRLF) and the third 0.

Read the new text once (the Read tool, the B3b section's end and §3.16): the counts in "Tests" against `parts/_state.md`'s totals (64 new, 1896), the bench numbers named in "Decisions" against Task 25's subsection, no "four phases" anywhere, German not touched.

- [ ] **Step 4: The full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1896 required tests passed :)`.

- [ ] **Step 5: runData and the tree**

Run: `./gradlew runData && git status --short`
Expected: ` M docs/bosses2/BALANCE.md`, ` M docs/bosses2/LANE-GUIDE.md`.

- [ ] **Step 6: Commit**

Message file `...\scratchpad\b3b\t29\msg.txt`:

```
B3b Task 29: BALANCE's B3b section complete, LANE-GUIDE 3.16

The plan's adapted decisions and the reviews', what B3b built, its
tests, the notes for the sub-projects after it, its known limits; and
the finale's cheat sheet in the lane guide with its hard rules.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

Run: `git add docs/bosses2/BALANCE.md docs/bosses2/LANE-GUIDE.md && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t29/msg.txt`


### Task 30: The closing: three suite runs, runData, encodings, preview13

**Decisions:** O (closing: three suite runs, runData, encodings, preview13 built with `./gradlew jar -Pmod_version=2.0.0-preview13` and copied to `C:\modwork\ca_feature\preview\`).

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (CRLF: the B3b section's "Runs")
- Built (not committed): `build/libs/celestialascent-2.0.0-preview13.jar`, copied to `C:\modwork\ca_feature\preview\`

- [ ] **Step 1: Three full suite runs in a row**

Run, three times one after another (each its own log):

```bash
cd /c/modwork/ca_feature/bosses2
for n in 1 2 3; do
  ./gradlew runGameTestServer > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t30/suite_$n.log 2>&1
  grep -n "required tests passed\|tests failed" /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t30/suite_$n.log
done
```

Expected: `All 1896 required tests passed :)` three times. Write each run's wall time (the Gradle line `BUILD SUCCESSFUL in ...`) down for "Runs". A failure in any run is a finding: read its log, find the cause (a flaky wait, a test that leaks into its neighbour, a real defect), fix it with its own failing test where it can have one, commit the fix (its own message), and start the three runs again from the first.

- [ ] **Step 2: runData**

Run: `./gradlew runData && git status --short`
Expected: nothing (the generated files are as committed).

- [ ] **Step 3: Encodings over everything B3b changed**

Run (from the worktree):

```bash
git diff --name-only 99a9f86d..HEAD > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t30/files.txt
python -I /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/tools/encodings.py /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t30/files.txt
```

Expected: `<n> text files: strict UTF-8, no BOM, no U+FFFD, no mixed line endings; committed blobs without CR: <n>` and no line starting `BAD`. (`tools/encodings.py` is the header's encodings check; it skips PNGs and other binaries by extension.)

Also: `git diff 99a9f86d..HEAD -- gradle.properties` prints nothing (the version is not committed: the jar takes it from the command line).

- [ ] **Step 4: The commit list**

Run: `git log --oneline 99a9f86d..HEAD > /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t30/commits.txt; wc -l < /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t30/commits.txt`
Expected: one commit per task (29 before this one) and one per fix the reviews asked for; each message's last line `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` (`git log 99a9f86d..HEAD --format=%B | grep -c "^Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>$"` equals the count), each author `Bleron <bleronregja1@gmail.com>` (`git log 99a9f86d..HEAD --format=%an%x20%ae | sort -u` prints that one line).

- [ ] **Step 5: preview13**

Run: `./gradlew jar -Pmod_version=2.0.0-preview13`
Expected: `BUILD SUCCESSFUL`; `build/libs/celestialascent-2.0.0-preview13.jar` exists.

Run: `unzip -p build/libs/celestialascent-2.0.0-preview13.jar META-INF/neoforge.mods.toml | grep -n "^version"`
Expected: `version="2.0.0-preview13"`.

Run: `cp build/libs/celestialascent-2.0.0-preview13.jar /c/modwork/ca_feature/preview/ && ls -la /c/modwork/ca_feature/preview/ | grep preview13`
Expected: the jar there. Nothing else is copied anywhere (no CurseForge profile, no server).

Run: `git status --short`
Expected: nothing (the jar lives in `build/`, which is ignored). The jar holds no doc: Step 6's commit of BALANCE's "Runs" comes after it and changes nothing in it.

- [ ] **Step 6: "Runs" in BALANCE**

Append to BALANCE's B3b section (CRLF, through a scratch script as Task 29's; or the Edit tool at the file's end, which keeps CRLF):

```markdown
### Runs

- **The full suite:** three times in a row, "All 1896 required tests passed" each time (1832 and the 64 new tests), in <a>, <b> and <c> minutes.
- **runData** left the tree clean.
- **Encodings:** every text file B3b changed (<n> files) decodes as strict UTF-8, with no byte order mark and no U+FFFD. No working copy mixes line endings, and no committed blob has a CR.
- **The preview jar:** `./gradlew jar -Pmod_version=2.0.0-preview13` built `build/libs/celestialascent-2.0.0-preview13.jar` (its `neoforge.mods.toml` says version 2.0.0-preview13), copied to `C:\modwork\ca_feature\preview\` (`gradle.properties` unchanged).
```

with `<a>`, `<b>`, `<c>` and `<n>` from Steps 1 and 3 (written as numbers; a failed round before the three, if any, gets its own line as B3a's "Two rounds before them" has).

Run: `git add docs/bosses2/BALANCE.md && git commit -F /c/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/b3b/t30/msg.txt` with the message file:

```
B3b Task 30: the closing runs

Three full suite runs in a row (1896 each), runData clean, every text
file B3b changed checked for its encoding and line endings; the
preview13 jar built from the closed tree and copied to the preview
folder.

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
```

- [ ] **Step 7: The report**

The task's report gives: the three runs' times, the encodings line, the commit count and the list (`t30/commits.txt`), the jar's path and size, and every finding of Step 1 with its fix commit.


---

## Self-review (the planner's, against the spec and the decisions)

### The spec's B3b parts, task by task

| Spec | What | Task |
|---|---|---|
| §2.3 | a TRANSITION of 140 ticks (60 plain) | 2 (the hook), 5 |
| §2.3 | his armour shatters | 5 (the shards), 16 (the plates go) |
| §2.3 | he grows from about 3 to about 9 blocks: model, hitbox, reach | 3 (the scale, box, eyes, shadow), 5 (the growth beat); reach: each stage-5 move carries its own constants (decision C) |
| §2.3 | wings and a halo in the four realms' colours grow in | 16 (shown and grown by the break's progress, the halo turning), 17 (the break's clip unfurls them) |
| §2.3 | the seams break away as arena edits; a player on a seam moved to an island's edge | 6, 27 (in a live run) |
| §2.3 | "The sky is free" in the action bar; creative flight and elytra again | 5, 27 |
| §2.3 | echoes: any left vanish | as built (the realm's teardown at the TRANSITION); 27 checks it |
| §2.4 | `wing_gale`, `crown_dive`, the combo | 8; proofs 26 |
| §2.4 | `four_realm_beam` | 10 |
| §2.4 | `shadow_echo` | 9 |
| §2.4 | the four giant variants, each its own attack and clip | 11, 12; clips 19 |
| §2.4 | the Last Ascension: the zenith, 160 ticks, four seals at 6 hittable by melee and projectiles, the blast by the share of seals intact, the stagger after, the one-shot cap | 13, 14; proofs 26 |
| §2.4 | without flight: islands within jumping distance, fliers hit too | the template (B3a); 8, 10, 12 hit fliers; 26 the dive dodged by a leap |
| §2.5 | the binding ends at the break | 5, 27; in the Great Rush's last act 23 |
| §2.6 | six lines under the title card, EN and DE, never longer scenes; veterans and rushes see them | 20 |
| §3.1 | his health from the bench (about 12,000 hurtable ticks), 15 % per realm, 40 % for the finale | 25 |
| §3.2 | typical hit about 22, R1 to R3, the ultimate at R2's limit scaled by seals | 8 to 14 (the table), 25 (the survey) |
| §3.3 | the bench: solo, 4 players | 24, 25 |
| §3.4 | tiers II to V (III unchanged in the finale, IV longer hazards, V rage in the finale) | 15, 25 |
| §3.5 | loot per participant; the trophy claim | B3a; 15 (an unpaid claim released), 27 (the payout through the real break) |
| §3.6 | the Great Rush: eleventh boss, unlock with his kill, cost, rewards, old times dropped, his last act in the Zenith | 22, 23 |
| §3.7 | the Codex chapter; JEI | 21, 25 (health); JEI: B3a's pages (the sigil, his summon) need nothing new |
| §4.2 | a run holds an arena per stage | 23 (the current and the last act's) |
| §4.3 | growing parts; the giant by a synced scale; every clip | 3, 16 to 19 |
| §4.4 | arena proofs with a player answering; flow tests; a Great Rush with FAST into a Zenith arena; showcase | 26, 27, 23, 28 |
| §4.5 | preview 13 | 30 |

No gap found. JEI has nothing new to show: B3a's pages (the Zenith Sigil's recipe and info, his summon at the Ascension Altar) already cover him.

### The decisions, A to O

| Decision | Task |
|---|---|
| A (the temporary end goes; carry-overs M1 to M6) | 5; 1 (M1, M3, M4, M5), 16 (M2), 7 (M6) |
| B (framework hooks) | 2 (`transitionTicks`, `poiseLocked`), 3 (`shadowScale`), 15 (`giveLoot`) |
| C (scale) | 3 |
| D (the break) | 5 (its beats from his AI step: planner's note Q4, coordinator's answer A4) |
| E (islands, seams, the rescue near the fall, the box, the soft edge) | 6, 7 (the push cadence and its exclusions: Q1/A1) |
| F (flight) | 4 |
| G (the moves, their numbers and classes, the ultimate and its seals) | 8 to 14 |
| H (look and art; the toolkit's fifth stage; E4h) | 16 to 19 (the riposte's glow: Q2/A2, full-bright through the existing `AutoGlowingGeoLayer`; clip count: Q3/A3; the art dry-run in a sandbox: Q7/A7) |
| I (lines and texts) | 20 |
| J (the Codex) | 21, 25 (the next step's place: Q5/A5) |
| K (the Great Rush's last act) | 22 (the condition line: Q6/A6), 23 |
| L (rewards, tiers, fairness) | 15, 14 (no fairness rule: note 12) |
| M (bench and balance) | 24, 25 |
| N (tests and proofs) | every task's own tests; 26, 27 |
| O (order, closing) | the header's "The order"; 29, 30 |

### Placeholder scan

No "TBD", "TODO", "implement later", "fill in details" or "similar to Task N" in the plan. Values in angle brackets appear only where a number is measured during execution, and each says where it comes from: the counts the encodings tool and the E4h hash print, Task 25's bench numbers (its BALANCE subsection, the Codex health line, the row's target) and Task 30's run times. The art tasks' `CUT_POPS` additions are the plan reviewer's dry-run values (Task 17: the ten cut seams into `phase5`; Task 18: three, in two new entries; Task 19: four, in three: 58 popped seams in all with B3a's 41); they stay data-driven for any refinement: the export's check names each failing cut seam, and the task says what to do with each kind.

### Names across tasks

Checked for one spelling each, as the tasks define and use them: `CelestialBoss.transitionTicks(int, boolean)`, `poiseLocked()`, `shadowScale(float)`; `FirstAscendant.GIANT_SCALE`, `formScale()`, `setFormScale(float)`, `skyFree()`, `flies()`, `finale()`, `BREAK_TICKS`, `BREAK_TICKS_PLAIN`, `PLATES`, `BLADE_GLOW`, `formShown(String, double)`, `breakProgress(float)`, `riposteGlows()`, `sealHealth()`; `Finale.beat`, `eased`, `LIFT_END`, `PLATES_FROM`, `PLATES_TO`, `GROW_FROM`, `GROW_TO`, `SKY_FREE`, `islandSpot(int, Vec3)`, `seals()` (UUIDs), `ascendedTicks()`; `FinaleMotion.ZENITH_HEIGHT`; `SeamBreak.TAG`; `AscendedMoves.GALE_*`, `DIVE_*`, `BEAM_*`, `ECHO_*`; `GiantMoves.CASCADE_*`, `STARFALL_*`, `BLINK_*`, `GRASP_*`; `LastAscension.ID`, `RISE`, `CHARGE`, `WINDUP`, `WAVE_GAP`, `SEALS`; `RealmSeal.realm()` (a `Realm`: Task 26 sorts by it with `Comparator.comparing`, fixed in review), `ORBIT_RADIUS`; `AscendantDamage.FINALE`, `blast(int)`, `BLAST`, `GALE`, `DIVE`; `SceneLines.key`, `wrapWidth`, `MIN_WRAP`, `MAX_ROWS`, `ROW`; `NextStep.FINALE`, `FIRST_ASCENDANT_ID`; `TrialRecords.VERSION`; `TrialRun.next()`, `arenas()`, `nextArena()`, `arriving(long)`; `TrialStart.tryStart(..., zenith, zenithGrid)`; `TrialFlow.moveOn`; `BossBench.ring`; `ZenithTestKit.finish`; `BreakTests.breakTick`; the art script's `POSE[4]`, `HOVER_FEET`, `hover_feet`, `hold_guard`, `airborne`, `floor_until`, `GROUND_UNTIL`, `SKY`, `SKY_FIST`, `FINALE_CLIPS`, `GIANT_CLIPS`.

Fixed in this review: earlier tasks' tests that the later ones would break (Task 8's `theSkyMovesAndTheirCombo` no longer asserts that the gale and the dive play no clip; Task 8 relaxes `AscendantLookTests.everyClipOfHisSetIsThere` until Task 19 makes it strict again; Task 16 lets the art script's seams skip a combo link with no clip); the next step named `FINALE` (a `ZENITH` key would fall under `AscendantTextTests`' sweep); the Great Rush's bar key added to `AscendantTextTests.KEYS` (65); the width test of the lines measured with the default font's own widths (`FontWidths`).

### Counts

64 new GameTests in 24 `b3b_*` batches: 1832 to 1896 (the header's table; every task's full-suite expectation matches it). Far-origin grids 132 to 162. The art toolkit's unit tests 68 to 70. The plan reviews' fixes added assertions and mutations to existing tests and added no test, so these counts stand; the subsets they changed are Task 5 Step 8 (with `b3a_echoes`), Task 6 Step 5 (16), Task 7 Step 6 (56) and Task 22 Step 6 (18).
