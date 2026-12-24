# B2b Boss Rush (the Trial) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A group that has beaten a region's bosses can run them back to back in the Trial: a Trial Altar (4 Ascension Seals, 4 obsidian, a lodestone) sends everyone within 8 blocks into a colosseum of its own in the dimension `celestialascent:trial`, where the rush's bosses come one after another at the chosen tier, each with its short intro, with a 15-second pause between them (heal to half health, the arena swept and restored); nothing is lost in a death, leaving and a server stop are safe (refunds, returns at the next login), and a win pays its own rewards (a rush trophy and a Trial Star on the first win per rush and tier; splitters ×1.5 and coins ×1.5 every time), counts as a win at that tier for each boss, and enters the server's best five times.

**Architecture:** A new package `trial` holds small units: `Rush` (the four rushes, their bosses in ladder order, unlock, cap, cost and reward math), `TrialTimings`, `TrialConfig`, the player attachments `TrialProgress` and `TrialStash`, the overworld saved data `TrialRuns` (runs by altar, slots, pending returns), `TrialRecords` and `PendingItems` (refunds and the summoning rituals' stakes), `TrialRun` (one run's state and its NBT), `TrialStart` (validation, payment, roster, placement, teleport), `TrialFlow` (the per-tick step of every run: bosses, pause, win, return, failure, abort, the beacon), `TrialArena` (the colosseum's geometry, grid, placement, force-loading, sweep), `TrialEvents` (every listener), `TrialRewards`, the blocks and items (`TrialItems`, `TrialAltarBlock`, `ReturnBeaconBlock`, `RushTrophyBlock`, `RushTrophyItem`), the menu (`TrialAltarMenu`, `TrialAltarLayout`) and the client screen. `CelestialBoss` gets one saved field (`rushRun`) read at five places; the Nebula Leviathan gets a ring of rifts where no rim breaks. The GameTest server has no mod dimensions, so every trial method takes a `ServerLevel` and the tests run the arena in the test overworld at far origins.

**Tech Stack:** Minecraft 1.21.1, NeoForge 21.1.219 (never raise `neo_version`), GeckoLib 4.9.3, JEI 19.39.0.372 (compile-only API), Java 21, NeoForge `ModConfigSpec`, `SavedData`, data attachments, vanilla GameTest framework (`./gradlew runGameTestServer`), Python 3 with Pillow and numpy for the art scripts (`tools/art/common.py`), the structure tooling (`tools/ruins/tpl.py`, `tools/ruins/checks.py`).

**Spec:** `docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md`, Part B2b (§3 and the B2b parts of §4). Read it fully first; it is the source of truth for every number. **Coordinator decisions:** `docs/superpowers/plans/2026-12-06-endgame-b2b-trial-decisions.md` (A to M), **as amended by the coordinator's answers** `docs/superpowers/plans/2026-12-06-endgame-b2b-trial-decisions.md (section "Coordinator decisions on the planner's open questions")` (2026-12-06, quoted in this plan's last section, "Coordinator decisions on the open questions"): together they are binding. They fix what the spec leaves open and correct the spec's arena premise (decision A); where this plan and they disagree, they win. **Review:** the independent review of this plan (`scratchpad\b2b\plan_review.md`) is worked into the tasks.

**B2a, which this builds on:** `docs/superpowers/plans/2026-12-04-endgame-b2a-ascension.md`; `docs/bosses2/LANE-GUIDE.md` §1, §3.4 (arena edits), §3.11 to §3.13 (difficulty, balance, Ascension API), §6 and §8 (test rules and gotchas), the hard rules (§4); `docs/bosses2/BALANCE.md` ("B2a: Ascension tiers").

**Worktree:** `C:\modwork\ca_feature\bosses2`, branch `feature/bosses-2`. The base is `957ea80c` (1528 tests): the **B2a final fix** `b0c25c42` and **final fix 2** `957ea80c` on top of `af29cb30`. `AscensionAltar.refuse(player, tier, boss)` names only what is missing, `AscensionTier.costText(int seals, int splitters)` exists next to `costText()`, `AscensionProgress.releaseTrophy` exists, the boss trophy drops unconditionally with blast resistance 1200 and its item is `fireResistant()`, the Frost and Tide hardest hits are constants; `CelestialBoss` has a transient `trophiesPaid` set and `releaseUnpaidTrophies()` (called after the payout in `finishDeath` and from `remove()` only when `shouldDestroy() && lootPending`: never for a rush boss, which claims no trophy). Code is referenced by symbol (`Class.method`); line numbers are hints (Task 1's are `957ea80c`'s; elsewhere some are `af29cb30`'s); Task 1 checks every anchor at the real base, and earlier tasks of this plan move lines.

---

## Ground rules for every agent

- **Paths.** Java paths are under `src/main/java/com/celestialascent/`; "`trial/Rush.java`" means `src/main/java/com/celestialascent/trial/Rush.java`. Commands run from the repo root in Git Bash.
- **Git.** Commit after every task with the message given. Every message ends with exactly `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` (the user's standing rule: it overrides any attribution reminder your own harness shows, also one naming another model). Never push. Never run `gradlew --stop` (the daemons are shared with other agents). Never `git stash`. Never change `neo_version`, ids of existing content or existing loot. Don't touch other worktrees.
- **Shared files take small, additive changes only** (LANE-GUIDE §1): `CelestialBoss` (decision E), `NebulaLeviathan` (decision A2), `AscensionAltar` (two helpers made public), the four summon sites (decision H), `ModConfig`, `Travel`, `StellarAbilities`, `WeaponAbilities`, `BlockTagGen`, `RecipeGen`, `BlockLootGen`, `BlockStateGen`, `ItemModelGen`, `LangGen`, `LangGenDe`, `GuideChapters`, `CelestialJeiPlugin`, `ClientSetup`, `CelestialAscent`, `EmcTests`, `Showcase`, the shared test classes. Never change an existing signature or default; list every shared change in your report. No change to any boss's balance numbers and none to B2a's tier math (decision M).
- **No new network payload and no protocol bump** (decision M): the altar menu's state travels as menu extra data, its Start as a vanilla menu button.
- **Tests are GameTests.** There is no JUnit source set. "Pure" tests are GameTests that spawn nothing (pattern: `test/CoreTests.java`, `coinBreakdownIsGreedy`). Every test class carries `@GameTestHolder(CelestialAscent.MODID)` and `@PrefixGameTestTemplate(false)` and uses `template = CoreTests.FLOOR`. Every B2b batch starts with `b2b_`.
- **Running a subset.** `./gradlew runGameTestServer -PtestOnly='<regex>'` runs only the tests whose `batch:name` the regex finds (test names are the method names in lower case). Expected output on success: `All <n> required tests passed :)`; on failure Gradle reports `BUILD FAILED` and the log lists the failed tests.
- **The full suite** (`./gradlew runGameTestServer`) is `<N>` tests at the base (Task 1 writes the number into BALANCE.md) and takes about 3 to 6 minutes. Run it once at the end of every task. If an unrelated test fails, look at the FIRST failure in the log (LANE-GUIDE §6, last bullet) and rerun once: the grid's random start makes some runs flaky. Report the passing count. Each task names how many tests it adds ("`<N>` + 7").
- **Batches run in the order of a HashMap of their names**, not in source order, and the tests of one batch run side by side. So:
  - every test removes the players it created, also when it fails (`TrialTestKit.afterTest`, Task 3), or a player left on the grid counts as a participant of a later batch's boss;
  - a test that depends on who stands near a boss, that starts a run, or that changes the config gets a batch of its own;
  - a test that changes the config puts it back as soon as it is done and in `@AfterBatch`.
- **The GameTest server has no mod dimension** (codemap_infra §10): `server.getLevel(Travel.TRIAL)` is null there. Every trial method takes a `ServerLevel` (the run stores its level's key); tests run the arena in the test overworld at a far, high origin, one origin per test (`TrialTestKit.grid(k)`, centre y 151), and the real dimension is checked in the dev world (Task 24). A test that puts anything in another place cleans it up when it ends, passed or failed (`TrialTestKit.afterTest`): `FailedTestCleanup` sweeps only the failed test's own area.
- **GameTest gotchas (LANE-GUIDE §6, §8):** mock players have no physics and never tick their effects; a new player cannot be hurt for its first 60 of its own ticks; call `skipIntro()` on every boss a test spawns outside a run and `AiRuleTests.idle(boss)` before forcing attacks; mock players get fresh random UUIDs (`Bosses2Tests.survivalPlayer`); time a boss by its own clock (`BossClock`); force far chunks and call `CoreTests.untilTheyTick` before a mob there must move; never register tick callbacks inside a callback. `Bosses2Tests.received(p, key)` reads both chat lines and action-bar lines (both are `ClientboundSystemChatPacket`s).
- **Editing files.** Use the Edit tool or byte-safe UTF-8 tools (Python reading and writing bytes, new text encoded as UTF-8). Never `sed -i` (Git Bash's strips the CR of a CRLF file). Keep each file's line endings (most Java sources and docs here are CRLF; the plan's code blocks are written with LF: write them with the file's own ending; new files are LF like the other new files of B2a). Before committing, strict-decode every touched text file as UTF-8 (`python -c "import sys;[open(f,'rb').read().decode('utf-8') for f in sys.argv[1:]]" <files>`).
- **Lang and the Codex go through datagen.** New English strings go into `datagen/LangGen.java` (a new method `trial()`), German into `datagen/LangGenDe.java` (a new method `trial()`), Codex text into `guide/GuideChapters.java`. Then `./gradlew runData` and commit `src/generated/resources/assets/celestialascent/lang/en_us.json` and `de_de.json` (and every other generated file the task names). After `runData`, `git status --short` must show only the files the task meant to change.
- **German numbers:** a decimal comma and a space before the percent sign ("1,5", "50 %"; in a lang or Codex string the percent sign is doubled: "50 %%"). Config comments write every value with a dot. German terms: the boss rush is "Ansturm", the Trial "die Prüfung", the items "Aufstiegssiegel", "Aufstiegssplitter", "Prüfungsstern"; a tier is "Stufe".
- **The plan's code is a strong draft, not gospel.** If the real code differs (a renamed symbol, a moved line, an API that does not exist in NeoForge 21.1.219), adapt minimally to the plan's intent and say so in your report. If the plan's intent looks wrong or conflicts with the spec or the decisions, stop and report NEEDS_CONTEXT. Where the plan gives a whole method of a file an earlier task already changed, merge instead of overwriting; never undo an earlier review fix (`git log --oneline <base>..HEAD` lists them).
- **Art scripts** run from `tools/art` (`cd tools/art && python gen_trial.py`) and write into `src/main/resources/assets/celestialascent/textures/`; they are deterministic (seeded noise only). Block models are hand-made JSON in `src/main/resources/assets/celestialascent/models/block/`.
- **Showcase (client) runs** only where a task says so: copy `run/devworld` to `run/saves/devworld` first, take the shared lock `bash C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh wait b2b <log>` before `runClient` and release it after; kill every waiter and runner you started before you report.

---

## File structure

New package `trial/` (one responsibility per file; decision J, split further where noted):

| File | Responsibility |
|---|---|
| `trial/Rush.java` | enum TITANS, EMPIRE_ABYSS, STARS, GREAT (`StringRepresentable`): its bosses (`BossReference.BOSSES` filtered, ladder order), names and condition texts, the unlock rule and tier cap per player, the cost (seals, splitters per boss) with `canPay`, `pay` (the taken stacks) and `missing`, the rewards (`splitterReward` ×1.5 rounded down, `coins` from `BossDrops`) |
| `trial/TrialTimings.java` | record (arrival 100, pause 300, returning 600, give-up window 100): `DEFAULT` and the tests' `FAST` |
| `trial/TrialConfig.java` | `enabled()`: the config's `ascension.trialEnabled` |
| `trial/TrialProgress.java` | player attachment `celestialascent:trial` (copied on death): per rush the highest tier won and the first wins per tier |
| `trial/TrialStash.java` | player attachment `celestialascent:trial_stash` (copied on death): a death in a run's inventory, XP and altar, given back at the respawn (decision D11) |
| `trial/TrialRecords.java` | overworld saved data `celestialascent_trial_records`: the best five times per rush and tier with the winners' names; the time format |
| `trial/PendingItems.java` | overworld saved data `celestialascent_pending_items`: stacks owed to players (refunds), delivered at the next login; the summoning rituals' stakes (decision H) |
| `trial/TrialRun.java` | one run: roster, active set, rush, tier, timings, boss index, phase, deadline, start, death and time ticks, current boss, paid stacks and payer, altar, slot, centre, level; the run's own boss bar; NBT |
| `trial/TrialRuns.java` | overworld saved data `celestialascent_trial_runs`: the runs by altar, slot allocation, the pending returns, `arenaAt`; public static `load` |
| `trial/TrialStart.java` | (split from TrialRuns) the start: `refusal`, `whoGoes`, `tryStart` |
| `trial/TrialFlow.java` | (split from TrialRuns) the server tick that steps every run: bosses, pause (heal, sweep), win, return, failure, `leave`, `abort`, the beacon's give-up, the boss bar's text |
| `trial/TrialArena.java` | the colosseum: geometry constants, the grid (`Grid`, slot to centre), placement of the template, force-loading, the arrival spots, `inside`, the sweep |
| `trial/TrialEvents.java` | every listener: the tick, deaths, respawn position and respawn, login and logout, level change, server stopping and started, entity join, the no-building rule |
| `trial/TrialRewards.java` | what a win pays one player and the progress it records |
| `trial/TrialItems.java` | registrations: `trial_stone`, `trial_bricks`, `trial_lamp`, `return_beacon`, `trial_altar`, `trial_star`, `rush_trophy` (block and item), the menu type; `rushTrophy(rush, tier)` |
| `trial/TrialAltarBlock.java` | the altar: facing, shape, opens the menu, `standBeside` (where a player comes back to it) |
| `trial/ReturnBeaconBlock.java` | the arena's beacon: two uses to give up, one after a win |
| `trial/RushTrophyBlock.java`, `trial/RushTrophyItem.java` | the rush trophy: facing, `TIER` 1 to 5, `RUSH`; its item named after rush and tier, carrying both in the block-state component |
| `trial/TrialAltarMenu.java` | the menu (no slots): `Data` (the state sent as extra data), `open`, `clickMenuButton` (re-validates and starts) |
| `trial/TrialAltarLayout.java` | the screen's layout without the client (GameTests check the texts fit) |
| `client/TrialAltarScreen.java` | the screen: rushes, tier, cost, rewards, best times, Start |
| `client/TrialClient.java` | the rush trophy's frame colours and its item model's `rush` property |
| `tools/make_trial_arena.py` | writes `structure/trial/colosseum.nbt` |
| `tools/art/gen_trial.py` | the textures: trial stone, bricks, lamp, return beacon, trial altar, Trial Star, the four rush emblems, the GUI |
| `src/main/resources/assets/celestialascent/models/block/{trial_stone,trial_bricks,trial_lamp,return_beacon,trial_altar,rush_trophy_base,rush_trophy_titans,rush_trophy_empire_abyss,rush_trophy_stars,rush_trophy_great}.json` | hand-made block models |
| `src/main/resources/data/celestialascent/{dimension,dimension_type,worldgen/biome}/trial.json` | the dimension (from `tools/make_dimensions.py`) |

Changed files:

| File | Change |
|---|---|
| `boss/CelestialBoss.java` | field `rushRun` (NBT `RushRun`), `setRushRun`, `rushRun`, `inRush`; read in `beginIntro`, `die`, `recordAscension`, `dropAllDeathLoot`, `finishDeath` |
| `stars/NebulaLeviathan.java` | `riftRing()` and its constants (each spot reached over level ground from home); `breakRim` opens the ring's rifts where no rim breaks, with its own hint `nebula_rifts` |
| `boss/ascension/AscensionAltar.java` | `count` public; `take` public, returning the taken stacks |
| `titans/AltarBlock.java`, `boss/SummonAltarBlock.java`, `empire/ThroneBlock.java`, `abyss/AbyssItems.java` | a pending ritual recorded at the payment, cleared at the spawn (decision H) |
| `core/ModConfig.java` | `ASCENSION_TRIAL_ENABLED` (`ascension.trialEnabled`) |
| `core/Travel.java` | `TRIAL`, `starryNight(dimension)` |
| `stars/StellarAbilities.java`, `weapons/WeaponAbilities.java` | the trial counts as a starry night sky (decision A6) |
| `CelestialAscent.java` | `TrialProgress`, `TrialStash`, `TrialItems.init()` |
| `datagen/BlockTagGen.java`, `RecipeGen.java`, `BlockLootGen.java`, `BlockStateGen.java`, `ItemModelGen.java`, `LangGen.java`, `LangGenDe.java` | tags, the altar's recipe, the rush trophy's loot, blockstate and item model, texts |
| `guide/GuideChapters.java` | chapter `trial` after `ascension_tiers` |
| `compat/jei/CelestialJeiPlugin.java` | info pages (Trial Star, rush trophy, Trial Altar), the rush trophy's subtypes |
| `client/ClientSetup.java` | the screen |
| `client/Showcase.java` | `b2bShots()` (steps `hud_b2b_*`) |
| `tools/make_dimensions.py` | `trial()` |
| `test/EmcTests.java` | the arena blocks and the rush trophy in `NO_EMC`; `minecraft:lodestone` in `VANILLA` (the altar's recipe) |
| `test/NebulaLeviathanTests.java` | two tests of the ring (the Stars lane's style) |
| `test/GuideTests.java` | `trialChapter`, `trialJeiTexts` |
| `docs/bosses2/BALANCE.md`, `docs/bosses2/LANE-GUIDE.md`, `docs/bosses2/PHASE3.md`, the spec | the B2b section; §3.14 and rule 22; the arena premise note |

Tests (all in `test/`):

| File | Covers | Batch |
|---|---|---|
| `TrialTestKit.java` | helpers: the far grid, the arena in a test, players at a place, a boss at the centre, a re-login, cleanup at the test's end (pass or fail) | (none) |
| `TrialPureTests.java` | rushes and their bosses, costs, rewards, coins from `BossDrops`, timings, the time format, the config switch | `b2b_pure`, `b2b_config` |
| `TrialPlayerTests.java` | unlock rules, caps, the switch, costs and refusals, `TrialProgress` and `TrialStash` round trips | `b2b_unlock`, `b2b_cost`, `b2b_saves` |
| `TrialSaveTests.java` | `TrialRecords`, `PendingItems`, `TrialRun`, `TrialRuns`, a B2a-era save | `b2b_saves` |
| `TrialBossTests.java` | the rush boss: short intro, no drops or records, saved | `b2b_boss_*` |
| `TrialWorldTests.java` | the dimension's JSON, the starry sky, the blocks (tags, drops, light, recipe, the Trial Star), the arena's geometry, grid and sweep | `b2b_dimension`, `b2b_items`, `b2b_arena` |
| `TrialArenaMechanicsTests.java` | every boss's arena edits in the colosseum, restored after removal | `b2b_arena_<boss>` (ten) |
| `TrialRunTests.java` | start, the boss sequence, pause, bar, time, win, return, failure, a missing boss | `b2b_start_*`, `b2b_flow_*` |
| `TrialRuleTests.java` | death and respawn, logout and login, items owed to a player who logs in dead, leaving the level, no building, stop and crash refunds, the stale boss, the beacon, the switch | `b2b_death_*`, `b2b_leave_*`, `b2b_build`, `b2b_stop_*`, `b2b_crash`, `b2b_stale`, `b2b_beacon_*`, `b2b_config_run` |
| `TrialRewardTests.java` | the rush trophy, what a win pays once and every time (a full inventory too), the records | `b2b_trophy`, `b2b_win_*` |
| `TrialMenuTests.java` | the menu's data, its round trip, `clickMenuButton`, the screen's texts fit | `b2b_menu_*`, `b2b_pure` |
| `TrialRitualTests.java` | a ritual's stake recorded and cleared at all four sites (titan altar, celestial altar, throne, Abyssal Beacon), refunded at a stop and after a crash | `b2b_ritual_*` |
| `NebulaLeviathanTests.java` (two added) | the ring of rifts on flat ground; none over nothing | `leviathan_rift_ring`, `leviathan_rift_ring_void` |
| `GuideTests.java` (two added) | the chapter and the JEI texts | `defaultBatch` |

---

## Phase 0: the base

### Task 1: Verify the anchors at the real base and open the B2b section of BALANCE.md

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (a new section at the end)

- [ ] **Step 1: Confirm the base**

```bash
git status --short
git log --oneline af29cb30..HEAD | cat
```
Expected: a clean tree; HEAD `957ea80c` or later: after `af29cb30` the B2a final fix `b0c25c42` (the refusal naming what is missing, `releaseTrophy`, the trophy's drop and blast resistance, the hardest-hit constants) and final fix 2 `957ea80c` (claims released when `doMobLoot` is off, the fire-resistant trophy), possibly a coordinator commit adding this plan. If there is anything after `957ea80c`, read its diff (`git show --stat <sha>`, then the Java files): line hints below may have moved.

- [ ] **Step 2: Read every anchor B2b relies on**

```bash
cd src/main/java/com/celestialascent
grep -n "private boolean diesWithParent;\|public boolean diesWithParent()\|private void beginIntro()\|int ticks = introTicks(scenesOn(), Progress.allDefeated\|lootRecipients = diesWithParent\|private void recordAscension()\|if (minorBoss || diesWithParent) return;\|protected void dropAllDeathLoot\|if (diesWithParent) return; // dying with its parent\|if (diesWithParent) tag.putBoolean\|diesWithParent = tag.getBoolean\|public int sceneLength()\|public static void giveOwned\|public void setHome(BlockPos pos)" boss/CelestialBoss.java
grep -n "private void breakRim()\|List<BlockPos> cols = rimColumns();\|public List<BlockPos> rimColumns()\|private void setRifts\|private BlockPos topAt\|private boolean solid(BlockPos p)\|RIFT_RADIUS = 2.5\|RIFTS_MAX = 12" stars/NebulaLeviathan.java
grep -n "private static int count(Player p\|private static void take(Player p\|public static void refuse(\|public static int seals(\|public static int splitters(" boss/ascension/AscensionAltar.java
grep -n "public static MutableComponent costText(int seals, int splitters)\|public MutableComponent costText()" boss/ascension/AscensionTier.java
grep -n "public static boolean releaseTrophy\|public static boolean recordWin\|public static AscensionTier unlocked\|public static void set(ServerPlayer" boss/ascension/AscensionProgress.java
grep -n "public static void recordWin\|public static List<ItemStack> forWin" boss/ascension/AscensionRewards.java
grep -n "ASCENSION_DAMAGE;\|defineList(\"damagePerTier\"\|b.push(\"fights\");" core/ModConfig.java
grep -n "public static final ResourceKey<Level> ABYSS" core/Travel.java
grep -n "level.dimension() == com.celestialascent.core.Travel.FALLEN_STARS" stars/StellarAbilities.java
grep -n "return level.dimension() == Travel.FALLEN_STARS || Stars.nightSky(level);" weapons/WeaponAbilities.java
grep -n "AscensionItems.init();" ../celestialascent/CelestialAscent.java
grep -n "tag(com.celestialascent.boss.ArenaEdits.NATURAL_GROUND)\|SummonAltarBlock.ALL.forEach(a -> arena.add\|AscensionItems.TROPHY.get());" datagen/BlockTagGen.java
grep -n "B2a: the Ascension Seal" datagen/RecipeGen.java
grep -n "else dropSelf(b);" datagen/BlockLootGen.java
grep -n "} else if (block instanceof FacingBlock) {" datagen/BlockStateGen.java
grep -n "for (var block : Content.BLOCKS) {" datagen/ItemModelGen.java
grep -n "        ascension();\|    private void ascension()\|    private static void ascension()" datagen/LangGen.java datagen/LangGenDe.java
grep -n "chapter(\"titans\", Titans.CORES.get(Element.FROST)" guide/GuideChapters.java
grep -n "info(registration, trophies, \"ascension_trophy\");\|registration.registerSubtypeInterpreter(AscensionItems.TROPHY_ITEM.get(), byBoss);" compat/jei/CelestialJeiPlugin.java
grep -n "e.register(Economy.QUEST_MENU.get(), QuestScreen::new);" client/ClientSetup.java
grep -n "\"lore_tablet\", \"ascension_trophy\"" test/EmcTests.java
grep -n "AscensionTier tier = AscensionAltar.payFor(player, be.tierSelections(), ascensionBoss(state));\|private void startRitual(\|be.ritualActive = false;" titans/AltarBlock.java
grep -n "AscensionTier tier = AscensionAltar.payFor(player, be.tierSelections(), ascensionBoss(state));\|be.ritual = false;" boss/SummonAltarBlock.java
grep -n "if (!player.getAbilities().instabuild) stack.shrink(1);\|EnderColossus boss = Empire.COLOSSUS.get().create(sl);" empire/ThroneBlock.java
grep -n "if (!player.getAbilities().instabuild) stack.shrink(1);\|VoidSovereign boss = Abyss.VOID_SOVEREIGN.get().create(sl);" abyss/AbyssItems.java
grep -n "        b2aShots();" client/Showcase.java
cd -
```
Expected, as of `957ea80c`: `diesWithParent` field 264, `diesWithParent()` 3288, `beginIntro` 2165 with `introTicks(...)` 2169, `lootRecipients = diesWithParent` 3374, `recordAscension` 3397 with its `if (minorBoss || diesWithParent) return;` 3401 (a second one in `finishDeath` 3474), `dropAllDeathLoot` 3430 with its `if (diesWithParent) return;` 3431, the NBT lines 3810 and 3840, `sceneLength()` 1018, `giveOwned` 3634, `setHome` 1229; `breakRim` 1207, `cols = rimColumns()` 1208, `rimColumns` 1387, `setRifts` 1430, `topAt` 1368, `solid` 1362; `count` 146 and `take` 156 private in `AscensionAltar`, `refuse(Player, AscensionTier, ResourceLocation)` 106; `AscensionTier.costText(int, int)` 227; `releaseTrophy` 110; `ASCENSION_DAMAGE` 43 and `b.push("fights");` 146 in `ModConfig`; `ascension();` at `LangGen` 301 and `LangGenDe` 345; `chapter("titans", ...)` 334; `b2aShots();` 215; `else dropSelf(b);` 50. Every symbol must be found; if a commit after `957ea80c` moved or renamed one, use the real line or name wherever this plan uses it, and say so in your report.

- [ ] **Step 3: Open the B2b section**

Append to `docs/bosses2/BALANCE.md` (keep its line endings):

```markdown

## B2b: the boss rush (the Trial)

Plan: `docs/superpowers/plans/2026-12-06-endgame-b2b-trial.md`. Spec: `docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md`, Part B2b.

### Anchors at the start of B2b

Base commit: `<git rev-parse --short HEAD>`. Full suite: `<n>` tests.

| Symbol | File:line |
|---|---|
| (one row per symbol found in Task 1 step 2) | |

### The arena and the bosses

(Filled by Tasks 7, 10 to 13.)

### Decisions taken where the spec was silent

(Filled by Task 25.)
```

Fill the base commit and one table row per symbol with the line numbers from step 2. The test count comes in step 4.

- [ ] **Step 4: Run the full suite on the base**

Run: `./gradlew runGameTestServer`
Expected: `All <N> required tests passed :)`. Write `<N>` into the section; every later task's expected count is `<N>` plus the tests the plan adds before it. If tests fail on the untouched base, rerun once; if they still fail, stop and report: B2b must start green.

- [ ] **Step 5: Commit**

```bash
git add docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2b: anchors on the base and the B2b section of BALANCE.md

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

(If the coordinator has not committed this plan to `docs/superpowers/plans/2026-12-06-endgame-b2b-trial.md`, the BALANCE line names that path anyway: it is where the coordinator files it.)

---

## Phase 1: the pure units and the player's side

### Task 2: `Rush`, `TrialTimings`, `TrialConfig` and the config key `trialEnabled`

**Files:**
- Create: `trial/Rush.java`, `trial/TrialTimings.java`, `trial/TrialConfig.java`
- Modify: `core/ModConfig.java` (field and key `trialEnabled`), `datagen/LangGen.java`, `datagen/LangGenDe.java` (method `trial()`: the rushes' names and conditions)
- Generated: the two lang files
- Test: `test/TrialPureTests.java`

The four rushes (spec §3, decision D1): their bosses are `BossReference.BOSSES` filtered by membership, so each rush keeps ladder order (Empire & Abyss is Sentinel, Colossus, Void Sovereign; the Great Rush ends with the Void Sovereign and takes B3's boss when B3 adds its row). Cost per run (decision D4): 1 seal per boss at every tier, plus `tier.splitters()` splitters of each boss. Rewards per win (decision F): `floor(1.5 x tier.splitterReward())` splitters of each boss (II 1, III 3, IV 4, V 6) and `floor(1.5 x` the sum of the bosses' mean coin loot`)`, the mean of a coin pool being (min + max) / 2 times the coin's value, read from `BossDrops` (the tests compute it again, never copy a number).

- [ ] **Step 1: Write the failing tests**

Create `test/TrialPureTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossDrops;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.ModConfig;
import com.celestialascent.economy.Coins;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialConfig;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The Trial's pure units (B2b spec §3, decisions D1, D4, F): the rushes, their costs and rewards, the timings, the switch. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialPureTests {
    private TrialPureTests() {}

    static final String PURE = "b2b_pure";
    static final String CONFIG = "b2b_config";

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, path);
    }

    private static List<ResourceLocation> ids(String... paths) {
        return Arrays.stream(paths).map(TrialPureTests::id).toList();
    }

    /** The four rushes, their bosses in ladder order (decision D1), and their names. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void rushesAndTheirBosses(GameTestHelper h) {
        CoreTests.eq(h, List.of("titans", "empire_abyss", "stars", "great"), Arrays.stream(Rush.values()).map(Rush::key).toList(), "the rushes in order");
        CoreTests.eq(h, ids("frost_titan", "tide_titan", "storm_titan", "magma_titan"), Rush.TITANS.bosses(), "the Titans in ladder order");
        CoreTests.eq(h, ids("sentinel_construct", "ender_colossus", "void_sovereign"), Rush.EMPIRE_ABYSS.bosses(), "Empire & Abyss in ladder order");
        CoreTests.eq(h, ids("astral_seraph", "nebula_leviathan", "sun_herald"), Rush.STARS.bosses(), "the Stars in ladder order");
        CoreTests.eq(h, BossReference.BOSSES.stream().map(TrialPureTests::id).toList(), Rush.GREAT.bosses(), "the Great Rush: the whole ladder");
        CoreTests.eq(h, id("void_sovereign"), Rush.GREAT.bosses().get(Rush.GREAT.bosses().size() - 1), "the Great Rush ends with the Void Sovereign");
        Set<ResourceLocation> regional = new HashSet<>();
        int sum = 0;
        for (Rush r : List.of(Rush.TITANS, Rush.EMPIRE_ABYSS, Rush.STARS)) {
            regional.addAll(r.bosses());
            sum += r.bosses().size();
        }
        CoreTests.eq(h, 10, sum, "the three regional rushes hold ten bosses");
        CoreTests.eq(h, 10, regional.size(), "no boss in two regional rushes");
        for (Rush r : Rush.values()) {
            CoreTests.eq(h, r, Rush.byKey(r.key()), "byKey " + r.key());
            CoreTests.eq(h, r, Rush.byIndex(r.ordinal()), "byIndex " + r.ordinal());
            CoreTests.eq(h, r.key(), r.getSerializedName(), "serialized name of " + r);
            CoreTests.eq(h, "trial.celestialascent.rush." + r.key(), ((TranslatableContents) r.title().getContents()).getKey(), "title of " + r);
            CoreTests.eq(h, "trial.celestialascent.rush." + r.key() + ".condition", ((TranslatableContents) r.condition().getContents()).getKey(),
                    "condition of " + r);
        }
        h.assertTrue(Rush.byKey("nope") == null && Rush.byIndex(4) == null && Rush.byIndex(-1) == null, "no rush for an unknown key or index");
        h.succeed();
    }

    /** The cost (decision D4: a seal per boss at every tier, from III the summon's splitters per boss) and the splitters a win pays (x1.5, rounded down). */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void rushCostsAndRewards(GameTestHelper h) {
        int[] splitters = {0, 0, 1, 2, 3}, rewards = {0, 1, 3, 4, 6};
        for (Rush r : Rush.values()) {
            CoreTests.eq(h, r.bosses().size(), r.seals(), r + ": a seal per boss");
            for (AscensionTier t : AscensionTier.values()) {
                CoreTests.eq(h, splitters[t.number - 1], r.splittersPerBoss(t), r + " splitters per boss at " + t);
                CoreTests.eq(h, t.splitters(), r.splittersPerBoss(t), r + " as a single summon at " + t);
                CoreTests.eq(h, rewards[t.number - 1], r.splitterReward(t), r + " splitters per boss a win pays at " + t);
                CoreTests.eq(h, (int) Math.floor(Rush.REWARD * t.splitterReward()), r.splitterReward(t), r + ": x1.5 a single win's at " + t);
            }
        }
        h.succeed();
    }

    /** Each rush's coins: 1.5 x the mean coin loot of its bosses, computed here from BossDrops (decision F). */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void rushCoinsFromTheBossDrops(GameTestHelper h) {
        for (Rush r : Rush.values()) {
            double mean = 0;
            for (ResourceLocation boss : r.bosses()) {
                BossDrops.Entry entry = BossDrops.of(BuiltInRegistries.ENTITY_TYPE.get(boss)).orElseThrow();
                for (BossDrops.Drop d : entry.drops()) {
                    long unit = Coins.unitValue(new ItemStack(d.item().get()));
                    if (unit > 0) mean += (d.min() + d.max()) / 2.0 * unit;
                }
            }
            h.assertTrue(mean > 0, r + "'s bosses drop coins");
            CoreTests.eq(h, (long) Math.floor(Rush.REWARD * mean), r.coins(), r + ": 1.5 x the mean coin loot of its bosses");
        }
        h.succeed();
    }

    /** The run's timings (decision D7): arrival 5 s, pause 15 s, return 30 s, the beacon's give-up window 5 s; the tests' shorter ones. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void trialTimings(GameTestHelper h) {
        CoreTests.eq(h, new TrialTimings(100, 300, 600, 100), TrialTimings.DEFAULT, "the default timings");
        h.assertTrue(TrialTimings.FAST.arrival() < TrialTimings.DEFAULT.arrival() && TrialTimings.FAST.pause() < TrialTimings.DEFAULT.pause()
                && TrialTimings.FAST.returning() < TrialTimings.DEFAULT.returning(), "the tests' timings are shorter");
        CoreTests.eq(h, TrialTimings.FAST, TrialTimings.of(TrialTimings.FAST.toArray()), "a round trip");
        CoreTests.eq(h, TrialTimings.DEFAULT, TrialTimings.of(new int[]{1, 2}), "a malformed save reads as the default");
        CoreTests.eq(h, TrialTimings.DEFAULT, TrialTimings.of(new int[]{0, 300, 600, 100}), "a timing below 1 reads as the default");
        h.succeed();
    }

    /** The switch (decision D17): on by default; off turns the Trial off. */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG)
    public static void trialSwitch(GameTestHelper h) {
        try {
            h.assertTrue(TrialConfig.enabled(), "on by default");
            CoreTests.eq(h, true, ModConfig.ASCENSION_TRIAL_ENABLED.getDefault(), "the config's default");
            ModConfig.ASCENSION_TRIAL_ENABLED.set(false);
            h.assertFalse(TrialConfig.enabled(), "off");
        } finally {
            restoreConfig(h.getLevel());
        }
        h.assertTrue(TrialConfig.enabled(), "on again");
        h.succeed();
    }

    @AfterBatch(batch = CONFIG)
    public static void restoreConfig(ServerLevel level) {
        ModConfig.ASCENSION_TRIAL_ENABLED.set(true);
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `package com.celestialascent.trial does not exist`.

- [ ] **Step 3: Implement `TrialTimings` and `TrialConfig`**

Create `trial/TrialTimings.java`:

```java
package com.celestialascent.trial;

/**
 * A run's timings in ticks (B2b decision D7): the arrival before the first boss, the pause between two bosses (spec §3:
 * 15 s), the time after a win before everyone is sent back, and the Return Beacon's window for its second use (D14).
 * Saved with each run, so a run keeps its timings over a reload; GameTests start runs with {@link #FAST}.
 */
public record TrialTimings(int arrival, int pause, int returning, int giveUpWindow) {
    public static final TrialTimings DEFAULT = new TrialTimings(100, 300, 600, 100);
    /** The tests' timings: the same flow, a few ticks each (the give-up window as the game's). */
    public static final TrialTimings FAST = new TrialTimings(5, 10, 10, 100);

    public int[] toArray() {
        return new int[]{arrival, pause, returning, giveUpWindow};
    }

    /** The timings of a save: four values, each at least 1; anything else is {@link #DEFAULT}. */
    public static TrialTimings of(int[] a) {
        if (a == null || a.length != 4) return DEFAULT;
        for (int v : a) if (v < 1) return DEFAULT;
        return new TrialTimings(a[0], a[1], a[2], a[3]);
    }
}
```

Create `trial/TrialConfig.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.core.ModConfig;

/** The Trial's switch (B2b decision D17), read like AscensionTier.enabled(). */
public final class TrialConfig {
    private TrialConfig() {}

    /** Whether the Trial is on ({@code ascension.trialEnabled}); on before the config has loaded. Off: no new runs, runs going on finish. */
    public static boolean enabled() {
        return !ModConfig.SPEC.isLoaded() || ModConfig.ASCENSION_TRIAL_ENABLED.get();
    }
}
```

- [ ] **Step 4: Implement `Rush`**

Create `trial/Rush.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossDrops;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.economy.Coins;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * The Trial's rushes (B2b spec §3, decision D1): three by region and the Great Rush of every boss. A rush's bosses are
 * the ladder ({@link BossReference#BOSSES}) filtered by membership, so they come in ladder order and the Great Rush takes
 * B3's boss as soon as B3 adds its row. The cost and reward math here is pure (decisions D4 and F): what a run costs
 * and pays, the same on the server and in the altar's screen.
 */
public enum Rush implements StringRepresentable {
    TITANS("titans", Set.of("frost_titan", "tide_titan", "storm_titan", "magma_titan")),
    EMPIRE_ABYSS("empire_abyss", Set.of("sentinel_construct", "ender_colossus", "void_sovereign")),
    STARS("stars", Set.of("astral_seraph", "nebula_leviathan", "sun_herald")),
    GREAT("great", null);

    /** A win's splitters and coins: this many times a single win's splitters and the bosses' mean coin loot (spec §3). */
    public static final double REWARD = 1.5;

    private final String key;
    private final List<ResourceLocation> bosses;

    Rush(String key, @Nullable Set<String> members) {
        this.key = key;
        this.bosses = BossReference.BOSSES.stream().filter(id -> members == null || members.contains(id))
                .map(id -> ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)).toList();
    }

    /** Its key: lang keys, saves, the rush trophy's block state. */
    public String key() {
        return key;
    }

    @Override
    public String getSerializedName() {
        return key;
    }

    /** Its bosses (their ids), in ladder order. */
    public List<ResourceLocation> bosses() {
        return bosses;
    }

    public static @Nullable Rush byKey(String key) {
        for (Rush r : values()) if (r.key.equals(key)) return r;
        return null;
    }

    public static @Nullable Rush byIndex(int i) {
        return i >= 0 && i < values().length ? values()[i] : null;
    }

    /** "Titans", "Empire & Abyss", "Stars", "Great Rush". */
    public MutableComponent title() {
        return Component.translatable("trial.celestialascent.rush." + key);
    }

    /** What opens it: "Defeat all four Elemental Titans once." */
    public MutableComponent condition() {
        return Component.translatable("trial.celestialascent.rush." + key + ".condition");
    }

    /** Ascension Seals a run costs: one per boss, at every tier (decision D4). */
    public int seals() {
        return bosses.size();
    }

    /** Splitters of each boss a run at {@code tier} costs: as a single summon (III 1, IV 2, V 3). */
    public int splittersPerBoss(AscensionTier tier) {
        return tier.splitters();
    }

    /** Splitters of each boss a win at {@code tier} pays: a single win's x{@link #REWARD}, rounded down (II 1, III 3, IV 4, V 6; I none). */
    public int splitterReward(AscensionTier tier) {
        return (int) Math.floor(REWARD * tier.splitterReward());
    }

    /** Coins a win pays (fixed, not rolled): x{@link #REWARD} the sum of the bosses' mean coin loot, rounded down. */
    public long coins() {
        long twice = 0;
        for (ResourceLocation boss : bosses) twice += coinsTwice(boss);
        return (long) Math.floor(twice * REWARD / 2);
    }

    /** Twice the mean coin loot of one boss: per coin pool of its BossDrops entry (min + max) x the coin's value; 0 without an entry. */
    public static long coinsTwice(ResourceLocation boss) {
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(boss);
        if (type.isEmpty()) return 0;
        var entry = BossDrops.of(type.get());
        if (entry.isEmpty()) return 0;
        long sum = 0;
        for (BossDrops.Drop d : entry.get().drops()) sum += (long) (d.min() + d.max()) * Coins.unitValue(new ItemStack(d.item().get()));
        return sum;
    }
}
```

- [ ] **Step 5: The config key**

In `core/ModConfig.java`, after the field `public static final ModConfigSpec.ConfigValue<List<? extends Number>> ASCENSION_DAMAGE;` add:

```java
    /** The Trial (B2b): on or off (trial.TrialConfig reads it). */
    public static final ModConfigSpec.BooleanValue ASCENSION_TRIAL_ENABLED;
```

and replace (the end of the section `ascension`)

```java
                .<Number>defineList("damagePerTier", AscensionTier.DEFAULT_DAMAGE, () -> 1.0, o -> o instanceof Number);
        b.pop();
        b.push("fights");
```

with

```java
                .<Number>defineList("damagePerTier", AscensionTier.DEFAULT_DAMAGE, () -> 1.0, o -> o instanceof Number);
        ASCENSION_TRIAL_ENABLED = b.comment(
                        "The Trial (boss rush): a Trial Altar sends a group through a rush of bosses in a dimension of its own.",
                        "false turns it off: the altar starts no new runs; runs already going finish.",
                        "DE: Die Prüfung (Boss-Ansturm): Ein Prüfungsaltar schickt eine Gruppe durch einen Ansturm von Bossen in einer eigenen Dimension.",
                        "DE: false schaltet sie ab: Der Altar startet keine neuen Durchgänge; laufende Durchgänge werden zu Ende gespielt.")
                .define("trialEnabled", true);
        b.pop();
        b.push("fights");
```

- [ ] **Step 6: The rushes' texts**

In `datagen/LangGen.java`, after the call `ascension();` in `addTranslations` add `trial();`, and after the method `ascension()` add:

```java
    /** B2b: the Trial (boss rush). */
    private void trial() {
        add("trial.celestialascent.rush.titans", "Titans");
        add("trial.celestialascent.rush.empire_abyss", "Empire & Abyss");
        add("trial.celestialascent.rush.stars", "Stars");
        add("trial.celestialascent.rush.great", "Great Rush");
        add("trial.celestialascent.rush.titans.condition", "Defeat all four Elemental Titans once.");
        add("trial.celestialascent.rush.empire_abyss.condition", "Defeat the Sentinel Construct, the Ender Colossus and the Void Sovereign once.");
        add("trial.celestialascent.rush.stars.condition", "Defeat the Astral Seraph, the Nebula Leviathan and the Sun Herald once.");
        add("trial.celestialascent.rush.great.condition", "Win the other three rushes, at any tier.");
    }
```

In `datagen/LangGenDe.java`, after the call `ascension();` in the static block add `trial();`, and after the method `ascension()` add:

```java
    /** B2b: die Prüfung (Boss-Ansturm). */
    private static void trial() {
        de("trial.celestialascent.rush.titans", "Titanen");
        de("trial.celestialascent.rush.empire_abyss", "Imperium & Abgrund");
        de("trial.celestialascent.rush.stars", "Sterne");
        de("trial.celestialascent.rush.great", "Großer Ansturm");
        de("trial.celestialascent.rush.titans.condition", "Besiege alle vier Elementar-Titanen einmal.");
        de("trial.celestialascent.rush.empire_abyss.condition", "Besiege das Wächterkonstrukt, den Ender-Koloss und den Leerenherrscher einmal.");
        de("trial.celestialascent.rush.stars.condition", "Besiege den Astralseraph, den Nebelleviathan und den Sonnenherold einmal.");
        de("trial.celestialascent.rush.great.condition", "Gewinne die anderen drei Anstürme, auf beliebiger Stufe.");
    }
```

Run: `./gradlew runData`, then `git status --short`. Expected besides the sources: the two lang files.

- [ ] **Step 7: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_(pure|config):'`
Expected: `All 5 required tests passed :)`.

- [ ] **Step 8: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 5> required tests passed :)`. The test server's `run/config/celestialascent-common.toml` gains `trialEnabled = true` in `[ascension]`.

- [ ] **Step 9: Commit**

```bash
git add src/main/java/com/celestialascent/trial src/main/java/com/celestialascent/core/ModConfig.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/TrialPureTests.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2b: Rush (bosses in ladder order, costs, rewards, coins from BossDrops), TrialTimings, the switch trialEnabled

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 3: The player's side: `TrialProgress`, `TrialStash`, the unlock rules, the tier cap and the cost

**Files:**
- Create: `trial/TrialProgress.java`, `trial/TrialStash.java`, `test/TrialTestKit.java`
- Modify: `trial/Rush.java` (`unlocked`, `cap`, `canPay`, `pay`, `missing`), `boss/ascension/AscensionAltar.java` (`count` public, `take` public returning the taken stacks), `CelestialAscent.java` (the two attachments), `datagen/LangGen.java`, `datagen/LangGenDe.java` (the cost's texts)
- Generated: the two lang files
- Test: `test/TrialPlayerTests.java`

Decisions D2 to D4, D11 and F: a regional rush opens for a player when they have every one of its bosses in their `Progress`; the Great Rush when they have won the other three at any tier (`TrialProgress`, a new attachment like `AscensionProgress`: per rush the highest tier won and a bitmask of first wins per tier). The tier cap is the lowest `AscensionProgress.unlocked` among the rush's bosses (I with tiers off). The starter pays 1 seal per boss and, from tier III, the summon's splitters of each boss; creative players pay nothing; a refusal names what is missing. `AscensionAltar`'s private `count` and `take` become public (an additive change; `take` now returns what it took, which the rush keeps for a refund) instead of being copied (decision D4). `TrialStash` holds a death's inventory, XP and altar until the respawn (decision D11; its listeners come in Task 16).

- [ ] **Step 1: The test kit**

Create `test/TrialTestKit.java` (later tasks add to it):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.Rush;
import com.mojang.logging.LogUtils;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.UUID;

/**
 * Helpers of the B2b tests. The Trial reaches past a test's floor (an arena thousands of blocks away, players moved,
 * runs saved in the overworld's data), and FailedTestCleanup sweeps only a failed test's own area: so every test hands
 * what it puts elsewhere to {@link #afterTest}, which runs when the test ends, passed or failed.
 */
final class TrialTestKit {
    private TrialTestKit() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Runs {@code cleanup} when the test ends, passed, failed or timed out (vanilla's per-test listener). */
    static void afterTest(GameTestHelper h, Runnable cleanup) {
        h.testInfo.addListener(new GameTestListener() {
            @Override
            public void testStructureLoaded(GameTestInfo test) {}

            @Override
            public void testPassed(GameTestInfo test, GameTestRunner runner) {
                run(test);
            }

            @Override
            public void testFailed(GameTestInfo test, GameTestRunner runner) {
                run(test); // called from inside the test's tick: an exception here would crash the test server
            }

            @Override
            public void testAddedForRerun(GameTestInfo oldTest, GameTestInfo newTest, GameTestRunner runner) {}

            private void run(GameTestInfo test) {
                try {
                    cleanup.run();
                } catch (RuntimeException e) {
                    LOGGER.warn("B2b cleanup after {} failed", test.getTestName(), e);
                }
            }
        });
    }

    /** Takes the player with this UUID out of the player list, whichever instance it is now (a respawn makes a new one). */
    static void removePlayer(GameTestHelper h, UUID id) {
        var list = h.getLevel().getServer().getPlayerList();
        ServerPlayer now = list.getPlayer(id);
        if (now != null) list.remove(now);
    }

    /** A survival player (Bosses2Tests.survivalPlayer) at an absolute position, removed when the test ends. */
    static ServerPlayer player(GameTestHelper h, Vec3 at) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        p.moveTo(at.x, at.y, at.z);
        UUID id = p.getUUID();
        afterTest(h, () -> removePlayer(h, id));
        return p;
    }

    /** A survival player on the test's floor (helper coordinates), removed when the test ends. */
    static ServerPlayer playerOnFloor(GameTestHelper h, Vec3 rel) {
        return player(h, h.absoluteVec(rel));
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, path);
    }

    /** The player has defeated every boss of the rush once, and won tier {@code highest} at each (0: the kills only). */
    static void unlock(ServerPlayer p, Rush rush, int highest) {
        for (ResourceLocation boss : rush.bosses()) {
            Progress.recordKill(p, boss);
            if (highest > 0) AscensionProgress.set(p, boss, highest);
        }
    }
}
```

- [ ] **Step 2: Write the failing tests**

Create `test/TrialPlayerTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.ModConfig;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialStash;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** The Trial's player side (B2b decisions D2 to D4, D11, F): unlocks, the tier cap, the cost, the two attachments. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialPlayerTests {
    private TrialPlayerTests() {}

    static final String UNLOCK = "b2b_unlock", UNLOCK_OFF = "b2b_unlock_off", COST = "b2b_cost", SAVES = "b2b_saves";

    private static ResourceLocation id(String path) {
        return TrialTestKit.id(path);
    }

    private static int count(List<ItemStack> stacks, Predicate<ItemStack> what) {
        int n = 0;
        for (ItemStack s : stacks) if (what.test(s)) n += s.getCount();
        return n;
    }

    /** The keys of a list's parts (Rush.missing: its parts are siblings, separated by plain ", "). */
    private static List<String> keys(Component c) {
        List<String> out = new ArrayList<>();
        for (Component s : c.getSiblings()) if (s.getContents() instanceof TranslatableContents t) out.add(t.getKey());
        return out;
    }

    /** Decision D2: a regional rush opens with every one of its bosses killed once; the Great Rush with the other three won. */
    @GameTest(template = CoreTests.FLOOR, batch = UNLOCK)
    public static void rushesOpenWithTheirKillsAndWins(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        for (Rush r : Rush.values()) h.assertFalse(r.unlocked(p), r + " is locked for a newcomer");
        for (String b : List.of("frost_titan", "tide_titan", "storm_titan")) Progress.recordKill(p, id(b));
        h.assertFalse(Rush.TITANS.unlocked(p), "three titans of four");
        Progress.recordKill(p, id("magma_titan"));
        h.assertTrue(Rush.TITANS.unlocked(p), "all four titans");
        h.assertFalse(Rush.EMPIRE_ABYSS.unlocked(p) || Rush.STARS.unlocked(p), "the other rushes stay locked");
        TrialTestKit.unlock(p, Rush.EMPIRE_ABYSS, 0);
        TrialTestKit.unlock(p, Rush.STARS, 0);
        h.assertTrue(Rush.EMPIRE_ABYSS.unlocked(p) && Rush.STARS.unlocked(p), "each by its own kills");
        h.assertFalse(Rush.GREAT.unlocked(p), "every boss killed but no rush won");
        TrialProgress.recordWin(p, Rush.TITANS, AscensionTier.I);
        TrialProgress.recordWin(p, Rush.EMPIRE_ABYSS, AscensionTier.V);
        h.assertFalse(Rush.GREAT.unlocked(p), "two rushes won");
        TrialProgress.recordWin(p, Rush.STARS, AscensionTier.II);
        h.assertTrue(Rush.GREAT.unlocked(p), "the three rushes won, at any tier");
        h.succeed();
    }

    /** Decision D3: the tier cap is the lowest tier unlocked among the rush's bosses. */
    @GameTest(template = CoreTests.FLOOR, batch = UNLOCK)
    public static void tierCapIsTheLowestUnlocked(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        CoreTests.eq(h, AscensionTier.I, Rush.STARS.cap(p), "no boss killed: tier I");
        TrialTestKit.unlock(p, Rush.TITANS, 0);
        CoreTests.eq(h, AscensionTier.II, Rush.TITANS.cap(p), "the kills open tier II at each titan");
        AscensionProgress.set(p, id("frost_titan"), 4);
        CoreTests.eq(h, AscensionTier.II, Rush.TITANS.cap(p), "the lowest titan sets the cap");
        for (ResourceLocation b : Rush.TITANS.bosses()) AscensionProgress.set(p, b, 3);
        CoreTests.eq(h, AscensionTier.IV, Rush.TITANS.cap(p), "tier III won at each: IV");
        for (ResourceLocation b : Rush.TITANS.bosses()) AscensionProgress.set(p, b, 5);
        CoreTests.eq(h, AscensionTier.V, Rush.TITANS.cap(p), "tier V won at each: V, the highest");
        h.succeed();
    }

    /** Decision D3: with tiers off every rush runs at tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = UNLOCK_OFF)
    public static void tierCapWithTiersOff(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        TrialTestKit.unlock(p, Rush.TITANS, 4);
        try {
            CoreTests.eq(h, AscensionTier.V, Rush.TITANS.cap(p), "with tiers on");
            ModConfig.ASCENSION_ENABLED.set(false);
            CoreTests.eq(h, AscensionTier.I, Rush.TITANS.cap(p), "with tiers off");
        } finally {
            restoreTiers(h.getLevel());
        }
        h.succeed();
    }

    @AfterBatch(batch = UNLOCK_OFF)
    public static void restoreTiers(ServerLevel level) {
        ModConfig.ASCENSION_ENABLED.set(true);
    }

    /** Decision D4: a seal per boss, from III the summon's splitters of each boss; a refusal names what is missing; creative pays nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = COST)
    public static void rushCostAndPayment(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        ResourceLocation seraph = id("astral_seraph"), leviathan = id("nebula_leviathan"), herald = id("sun_herald");
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), 2));
        h.assertFalse(Rush.STARS.canPay(p, AscensionTier.I), "two seals for three bosses");
        CoreTests.eq(h, List.of("trial.celestialascent.cost.seal"), keys(Rush.STARS.missing(p, AscensionTier.I)), "one seal missing");
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), 2));
        h.assertTrue(Rush.STARS.canPay(p, AscensionTier.I), "tier I: a seal per boss");
        h.assertFalse(Rush.STARS.canPay(p, AscensionTier.III), "tier III wants a splitter of each boss too");
        CoreTests.eq(h, List.of("trial.celestialascent.cost.boss_splitter", "trial.celestialascent.cost.boss_splitter",
                "trial.celestialascent.cost.boss_splitter"), keys(Rush.STARS.missing(p, AscensionTier.III)), "a splitter of each boss missing");
        p.getInventory().add(AscensionItems.splitter(seraph, 1));
        p.getInventory().add(AscensionItems.splitter(leviathan, 2));
        CoreTests.eq(h, List.of("trial.celestialascent.cost.boss_splitter"), keys(Rush.STARS.missing(p, AscensionTier.III)),
                "only the Sun Herald's splitter missing");
        CoreTests.eq(h, List.of("trial.celestialascent.cost.boss_splitters", "trial.celestialascent.cost.boss_splitter",
                "trial.celestialascent.cost.boss_splitters"), keys(Rush.STARS.missing(p, AscensionTier.V)),
                "tier V: two more of the Seraph's, one more of the Leviathan's, three of the Herald's");
        p.getInventory().add(AscensionItems.splitter(herald, 1));
        h.assertTrue(Rush.STARS.canPay(p, AscensionTier.III), "tier III can be paid");
        List<ItemStack> paid = Rush.STARS.pay(p, AscensionTier.III);
        CoreTests.eq(h, 3, count(paid, s -> s.is(AscensionItems.SEAL.get())), "three seals taken");
        for (ResourceLocation b : Rush.STARS.bosses()) {
            CoreTests.eq(h, 1, count(paid, s -> s.is(AscensionItems.SPLITTER.get()) && b.equals(AscensionItems.bossOf(s))), "one splitter of " + b + " taken");
        }
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "a seal left");
        CoreTests.eq(h, 1, AscensionAltar.splitters(p, leviathan), "a Leviathan splitter left");
        CoreTests.eq(h, 0, AscensionAltar.splitters(p, herald), "no Herald splitter left");
        // The two helpers B2b made public.
        CoreTests.eq(h, 1, AscensionAltar.count(p, s -> s.is(AscensionItems.SEAL.get())), "count");
        List<ItemStack> took = AscensionAltar.take(p, s -> s.is(AscensionItems.SEAL.get()), 5);
        CoreTests.eq(h, 1, count(took, s -> s.is(AscensionItems.SEAL.get())), "take takes what there is and returns it");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "no seal left");
        p.setGameMode(GameType.CREATIVE);
        h.assertTrue(Rush.STARS.canPay(p, AscensionTier.V), "a creative player can pay any tier");
        CoreTests.eq(h, List.of(), Rush.STARS.pay(p, AscensionTier.V), "and pays nothing");
        CoreTests.eq(h, 1, AscensionAltar.splitters(p, leviathan), "nothing taken in creative");
        h.succeed();
    }

    /** TrialProgress (decision F): the highest tier won per rush, the first wins per tier, its codec. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void trialProgressCountsWinsAndFirstWins(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        CoreTests.eq(h, 0, TrialProgress.highest(p, Rush.STARS), "nothing won");
        h.assertTrue(TrialProgress.claimFirst(p, Rush.STARS, AscensionTier.II), "the first win at II");
        h.assertFalse(TrialProgress.claimFirst(p, Rush.STARS, AscensionTier.II), "only once");
        h.assertTrue(TrialProgress.claimFirst(p, Rush.STARS, AscensionTier.I), "tier I has a first win of its own");
        h.assertTrue(TrialProgress.firstWon(p, Rush.STARS, AscensionTier.II) && !TrialProgress.firstWon(p, Rush.STARS, AscensionTier.III), "per tier");
        TrialProgress.recordWin(p, Rush.STARS, AscensionTier.III);
        TrialProgress.recordWin(p, Rush.STARS, AscensionTier.II);
        CoreTests.eq(h, 3, TrialProgress.highest(p, Rush.STARS), "the highest tier won stays");
        h.assertTrue(TrialProgress.won(p, Rush.STARS) && !TrialProgress.won(p, Rush.TITANS), "won per rush");
        CoreTests.eq(h, (1 << 1) | (1 << 2), TrialProgress.firstWins(p, Rush.STARS), "bit n for tier n");
        var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        Tag tag = TrialProgress.CODEC.encodeStart(ops, TrialProgress.get(p)).getOrThrow();
        TrialProgress back = TrialProgress.CODEC.parse(ops, tag).getOrThrow();
        CoreTests.eq(h, TrialProgress.get(p).entry(Rush.STARS), back.entry(Rush.STARS), "a round trip");
        CompoundTag old = new CompoundTag(), titans = new CompoundTag();
        titans.putInt("highest", 2);
        old.put("titans", titans);
        CoreTests.eq(h, new TrialProgress.Entry(2, 0), TrialProgress.CODEC.parse(ops, old).getOrThrow().entry(Rush.TITANS), "a save without first wins");
        h.succeed();
    }

    /** TrialStash (decision D11): every slot and the XP taken, kept with the altar, given back in the same slots; its codec. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void trialStashTakesAndGivesBack(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        Inventory inv = p.getInventory();
        inv.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        inv.setItem(5, new ItemStack(Items.BREAD, 12));
        inv.setItem(39, new ItemStack(Items.DIAMOND_HELMET)); // armor: slots 36 (feet) to 39 (head)
        inv.setItem(40, new ItemStack(Items.SHIELD));         // the off-hand
        p.containerMenu.setCarried(new ItemStack(Items.ARROW, 5));                   // on the cursor
        p.inventoryMenu.getCraftSlots().setItem(0, new ItemStack(Items.APPLE, 2));    // in the 2 x 2 crafting grid
        p.experienceLevel = 7;
        p.totalExperience = 160;
        p.experienceProgress = 0.25f;
        GlobalPos altar = GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(8, 2, 8)));
        TrialStash.stash(p, altar);
        h.assertTrue(inv.isEmpty(), "nothing left to drop");
        h.assertTrue(p.containerMenu.getCarried().isEmpty() && p.inventoryMenu.getCraftSlots().isEmpty(), "nor on the cursor or in the crafting grid");
        CoreTests.eq(h, 0, p.experienceLevel, "no XP left to drop");
        CoreTests.eq(h, 0, p.totalExperience, "no XP points left");
        TrialStash s = TrialStash.get(p);
        CoreTests.eq(h, Optional.of(altar), s.altar(), "the run's altar");
        var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        TrialStash back = TrialStash.CODEC.parse(ops, TrialStash.CODEC.encodeStart(ops, s).getOrThrow()).getOrThrow();
        CoreTests.eq(h, s.altar(), back.altar(), "the altar's round trip");
        CoreTests.eq(h, s.items().size(), back.items().size(), "every slot's round trip");
        for (int i = 0; i < s.items().size(); i++) h.assertTrue(ItemStack.matches(s.items().get(i), back.items().get(i)), "slot " + i + "'s round trip");
        CoreTests.eq(h, List.of(7, 160), List.of(back.level(), back.total()), "the XP's round trip");
        h.assertTrue(TrialStash.restore(p), "given back");
        h.assertTrue(inv.getItem(0).is(Items.DIAMOND_SWORD) && inv.getItem(5).getCount() == 12 && inv.getItem(39).is(Items.DIAMOND_HELMET)
                && inv.getItem(40).is(Items.SHIELD), "every stack in its own slot");
        CoreTests.eq(h, List.of(5, 2), List.of(inv.countItem(Items.ARROW), inv.countItem(Items.APPLE)), "the cursor's and the grid's stacks back");
        CoreTests.eq(h, List.of(7, 160), List.of(p.experienceLevel, p.totalExperience), "the XP back");
        h.assertTrue(Math.abs(p.experienceProgress - 0.25f) < 1e-6, "the XP bar back");
        h.assertTrue(TrialStash.get(p).isEmpty(), "the stash is empty");
        h.assertFalse(TrialStash.restore(p), "nothing to give back twice");
        h.succeed();
    }
}
```

(`rushCostAndPayment`'s tier V line: the Seraph has 1 of 3 (2 missing: plural key), the Leviathan 2 of 3 (1 missing: singular key), the Herald 0 of 3 (3 missing: plural key), in ladder order.)

- [ ] **Step 3: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class TrialProgress`.

- [ ] **Step 4: `AscensionAltar`'s helpers**

In `boss/ascension/AscensionAltar.java`, add the imports `java.util.ArrayList` and `java.util.List`; replace

```java
    private static int count(Player p, Predicate<ItemStack> what) {
```

with

```java
    /** Items that match in the player's whole inventory (main, hotbar, armor, off-hand). Public for B2b's rush. */
    public static int count(Player p, Predicate<ItemStack> what) {
```

and replace the method `take`

```java
    private static void take(Player p, Predicate<ItemStack> what, int n) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (what.test(s)) {
                int t = Math.min(n, s.getCount());
                s.shrink(t);
                n -= t;
            }
        }
    }
```

with

```java
    /**
     * Takes {@code n} matching items from the inventory in slot order and returns what it took (a copy per stack it took
     * from); it takes what there is, so check the count first. Public for B2b's rush, which keeps what it took for a refund.
     */
    public static List<ItemStack> take(Player p, Predicate<ItemStack> what, int n) {
        Inventory inv = p.getInventory();
        List<ItemStack> taken = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (what.test(s)) {
                int t = Math.min(n, s.getCount());
                taken.add(s.copyWithCount(t));
                s.shrink(t);
                n -= t;
            }
        }
        return taken;
    }
```

(`pay` calls `take(...)` as a statement: it still compiles and behaves the same.)

- [ ] **Step 5: `TrialProgress` and `TrialStash`**

Create `trial/TrialProgress.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.CAReg;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Each player's Trial wins (B2b decision F), a player attachment copied on death: per rush (its key) the highest tier won
 * and the tiers whose first-win reward (a rush trophy and a Trial Star) was given (bit n for tier n, I included). The
 * Great Rush opens with the other three won at any tier (Rush.unlocked).
 */
public final class TrialProgress {
    public record Entry(int highest, int firsts) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("highest").forGetter(Entry::highest),
                Codec.INT.optionalFieldOf("firsts", 0).forGetter(Entry::firsts)).apply(i, Entry::new));
        public static final Entry NONE = new Entry(0, 0);
    }

    public static final Codec<TrialProgress> CODEC = Codec.unboundedMap(Codec.STRING, Entry.CODEC)
            .xmap(TrialProgress::new, p -> Map.copyOf(p.entries));

    public static final Supplier<AttachmentType<TrialProgress>> TYPE = CAReg.ATTACHMENTS.register("trial",
            () -> AttachmentType.builder(() -> new TrialProgress(Map.of())).serialize(CODEC).copyOnDeath().build());

    private final Map<String, Entry> entries;

    public TrialProgress(Map<String, Entry> entries) {
        this.entries = new HashMap<>(entries);
    }

    public static TrialProgress get(Player p) {
        return p.getData(TYPE);
    }

    public Entry entry(Rush rush) {
        return entries.getOrDefault(rush.key(), Entry.NONE);
    }

    /** The highest tier this player has won the rush at (0: never won). */
    public static int highest(Player p, Rush rush) {
        return Math.max(0, Math.min(AscensionTier.MAX, get(p).entry(rush).highest()));
    }

    public static boolean won(Player p, Rush rush) {
        return highest(p, rush) >= 1;
    }

    /** The tiers whose first win this player has had (bit n for tier n). */
    public static int firstWins(Player p, Rush rush) {
        return get(p).entry(rush).firsts();
    }

    public static boolean firstWon(Player p, Rush rush, AscensionTier tier) {
        return (firstWins(p, rush) & (1 << tier.number)) != 0;
    }

    /** Marks the first win of this rush and tier: true the first time (its trophy and Trial Star are due), false after. */
    public static boolean claimFirst(ServerPlayer p, Rush rush, AscensionTier tier) {
        TrialProgress progress = get(p);
        Entry e = progress.entry(rush);
        int bit = 1 << tier.number;
        if ((e.firsts() & bit) != 0) return false;
        progress.entries.put(rush.key(), new Entry(e.highest(), e.firsts() | bit));
        p.setData(TYPE, progress);
        return true;
    }

    /** Records a win of the rush at {@code tier}: the highest tier won never drops. */
    public static void recordWin(ServerPlayer p, Rush rush, AscensionTier tier) {
        TrialProgress progress = get(p);
        Entry e = progress.entry(rush);
        if (tier.number <= e.highest()) return;
        progress.entries.put(rush.key(), new Entry(tier.number, e.firsts()));
        p.setData(TYPE, progress);
    }

    /** Sets the highest tier won, first wins kept: GameTests, the showcase, an operator's fix. */
    public static void set(ServerPlayer p, Rush rush, int highest) {
        TrialProgress progress = get(p);
        Entry e = progress.entry(rush);
        progress.entries.put(rush.key(), new Entry(Math.max(0, Math.min(AscensionTier.MAX, highest)), e.firsts()));
        p.setData(TYPE, progress);
    }
}
```

Create `trial/TrialStash.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.core.CAReg;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.attachment.AttachmentType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * What a player who died in a run had (B2b decision D11): every inventory slot by index (main, hotbar, armor, off-hand),
 * the XP, and the run's altar (where they respawn while it stands). Taken at the death, so nothing drops and the
 * keepInventory gamerule does not matter; given back at the respawn. A player attachment copied on death; empty, it is
 * not saved.
 */
public record TrialStash(Optional<GlobalPos> altar, List<ItemStack> items, int level, int total, float progress) {
    public static final TrialStash NONE = new TrialStash(Optional.empty(), List.of(), 0, 0, 0f);

    public static final Codec<TrialStash> CODEC = RecordCodecBuilder.create(i -> i.group(
            GlobalPos.CODEC.optionalFieldOf("altar").forGetter(TrialStash::altar),
            ItemStack.OPTIONAL_CODEC.listOf().fieldOf("items").forGetter(TrialStash::items),
            Codec.INT.optionalFieldOf("level", 0).forGetter(TrialStash::level),
            Codec.INT.optionalFieldOf("total", 0).forGetter(TrialStash::total),
            Codec.FLOAT.optionalFieldOf("progress", 0f).forGetter(TrialStash::progress)).apply(i, TrialStash::new));

    public static final Supplier<AttachmentType<TrialStash>> TYPE = CAReg.ATTACHMENTS.register("trial_stash",
            () -> AttachmentType.builder(() -> NONE).serialize(CODEC, s -> !s.isEmpty()).copyOnDeath().build());

    public boolean isEmpty() {
        return altar.isEmpty() && level == 0 && total == 0 && progress == 0 && items.stream().allMatch(ItemStack::isEmpty);
    }

    public static TrialStash get(Player p) {
        return p.getData(TYPE);
    }

    /**
     * At a death in a run: every slot and the XP into the stash with the run's altar; the inventory emptied, the XP 0. Past
     * the slots also the stack on the cursor and the 2 x 2 crafting grid (a death with the inventory open: the menu would
     * drop them at the respawn, at the death spot in the arena); they come back as extra stacks.
     */
    public static void stash(ServerPlayer p, GlobalPos altar) {
        Inventory inv = p.getInventory();
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) items.add(inv.getItem(i).copy());
        items.add(p.containerMenu.getCarried().copy());
        p.containerMenu.setCarried(ItemStack.EMPTY);
        CraftingContainer grid = p.inventoryMenu.getCraftSlots();
        for (int i = 0; i < grid.getContainerSize(); i++) items.add(grid.getItem(i).copy());
        grid.clearContent();
        p.setData(TYPE, new TrialStash(Optional.of(altar), List.copyOf(items), p.experienceLevel, p.totalExperience, p.experienceProgress));
        inv.clearContent();
        p.experienceLevel = 0;
        p.totalExperience = 0;
        p.experienceProgress = 0;
    }

    /**
     * At the respawn: every stack back in its own slot where it is free (else into the inventory, else dropped at the
     * player's feet), the XP back, the stash emptied. False if there was nothing.
     */
    public static boolean restore(ServerPlayer p) {
        TrialStash s = get(p);
        if (s.isEmpty()) return false;
        p.removeData(TYPE);
        Inventory inv = p.getInventory();
        List<ItemStack> later = new ArrayList<>();
        for (int i = 0; i < s.items().size(); i++) {
            ItemStack stack = s.items().get(i).copy();
            if (stack.isEmpty()) continue;
            if (i < inv.getContainerSize() && inv.getItem(i).isEmpty()) inv.setItem(i, stack);
            else later.add(stack);
        }
        for (ItemStack stack : later) {
            inv.add(stack);
            if (!stack.isEmpty()) p.drop(stack, false);
        }
        p.experienceLevel = s.level();
        p.totalExperience = s.total();
        p.experienceProgress = s.progress();
        return true;
    }
}
```

In `CelestialAscent.java`, after `com.celestialascent.boss.ascension.AscensionProgress.TYPE.getClass();` add:

```java
        com.celestialascent.trial.TrialProgress.TYPE.getClass();
        com.celestialascent.trial.TrialStash.TYPE.getClass();
```

- [ ] **Step 6: The rush's unlock, cap and cost**

In `trial/Rush.java` add the imports `com.celestialascent.boss.ascension.AscensionAltar`, `com.celestialascent.boss.ascension.AscensionItems`, `com.celestialascent.boss.ascension.AscensionProgress`, `com.celestialascent.progress.Progress`, `net.minecraft.world.entity.player.Player`, `java.util.ArrayList`; after the method `coinsTwice` add:

```java
    /** Whether {@code p} may start this rush (decision D2): every one of its bosses killed once; the Great Rush: the other three won, any tier. */
    public boolean unlocked(Player p) {
        if (this == GREAT) return TrialProgress.won(p, TITANS) && TrialProgress.won(p, EMPIRE_ABYSS) && TrialProgress.won(p, STARS);
        for (ResourceLocation boss : bosses) if (!Progress.has(p, boss)) return false;
        return true;
    }

    /** The highest tier {@code p} may start it at (decision D3): the lowest tier unlocked among its bosses; I with tiers off. */
    public AscensionTier cap(Player p) {
        if (!AscensionTier.enabled()) return AscensionTier.I;
        int cap = AscensionTier.MAX;
        for (ResourceLocation boss : bosses) cap = Math.min(cap, AscensionProgress.unlocked(p, boss).number);
        return AscensionTier.of(cap);
    }

    /** Whether {@code p} can pay a run at {@code tier} (in creative always). */
    public boolean canPay(Player p, AscensionTier tier) {
        if (p.getAbilities().instabuild) return true;
        if (AscensionAltar.seals(p) < seals()) return false;
        int need = splittersPerBoss(tier);
        for (ResourceLocation boss : bosses) if (AscensionAltar.splitters(p, boss) < need) return false;
        return true;
    }

    /** Takes a run's cost (check {@link #canPay} first) and returns what it took, for a refund (decision D15); nothing in creative. */
    public List<ItemStack> pay(Player p, AscensionTier tier) {
        if (p.getAbilities().instabuild) return List.of();
        List<ItemStack> taken = new ArrayList<>(AscensionAltar.take(p, s -> s.is(AscensionItems.SEAL.get()), seals()));
        int need = splittersPerBoss(tier);
        if (need > 0) {
            for (ResourceLocation boss : bosses) {
                taken.addAll(AscensionAltar.take(p, s -> s.is(AscensionItems.SPLITTER.get()) && boss.equals(AscensionItems.bossOf(s)), need));
            }
        }
        return List.copyOf(taken);
    }

    /** What {@code p} lacks for a run at {@code tier}: "1 Ascension Seal, 2 Sun Herald splitters" (its parts are siblings). */
    public MutableComponent missing(Player p, AscensionTier tier) {
        MutableComponent out = Component.empty();
        boolean first = true;
        int seals = Math.max(0, seals() - AscensionAltar.seals(p));
        if (seals > 0) {
            out.append(seals == 1 ? Component.translatable("trial.celestialascent.cost.seal") : Component.translatable("trial.celestialascent.cost.seals", seals));
            first = false;
        }
        int need = splittersPerBoss(tier);
        for (ResourceLocation boss : bosses) {
            int miss = Math.max(0, need - AscensionAltar.splitters(p, boss));
            if (miss == 0) continue;
            if (!first) out.append(", ");
            Component name = Component.translatable("entity." + boss.getNamespace() + "." + boss.getPath());
            out.append(miss == 1 ? Component.translatable("trial.celestialascent.cost.boss_splitter", name)
                    : Component.translatable("trial.celestialascent.cost.boss_splitters", miss, name));
            first = false;
        }
        return out;
    }
```

- [ ] **Step 7: The cost's texts**

In `datagen/LangGen.java`, append to `trial()`:

```java
        add("trial.celestialascent.cost.seal", "1 Ascension Seal");
        add("trial.celestialascent.cost.seals", "%s Ascension Seals");
        add("trial.celestialascent.cost.boss_splitter", "1 %s splitter");
        add("trial.celestialascent.cost.boss_splitters", "%s %s splitters");
```

In `datagen/LangGenDe.java`, append to `trial()`:

```java
        de("trial.celestialascent.cost.seal", "1 Aufstiegssiegel");
        de("trial.celestialascent.cost.seals", "%s Aufstiegssiegel");
        de("trial.celestialascent.cost.boss_splitter", "1 Aufstiegssplitter (%s)");
        de("trial.celestialascent.cost.boss_splitters", "%s Aufstiegssplitter (%s)");
```

Run: `./gradlew runData`. Expected changes besides the sources: the two lang files.

- [ ] **Step 8: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_(unlock|unlock_off|cost|saves):'`
Expected: `All 6 required tests passed :)`.

- [ ] **Step 9: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 11> required tests passed :)`.

- [ ] **Step 10: Commit**

```bash
git add src/main/java/com/celestialascent/trial src/main/java/com/celestialascent/boss/ascension/AscensionAltar.java src/main/java/com/celestialascent/CelestialAscent.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/TrialPlayerTests.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2b: the player's side (TrialProgress, TrialStash, unlock rules, tier cap, the rush's cost; AscensionAltar.count and take public)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

## Phase 2: the saves

### Task 4: `TrialRecords` and `PendingItems`

**Files:**
- Create: `trial/TrialRecords.java`, `trial/PendingItems.java`
- Modify: `datagen/LangGen.java`, `datagen/LangGenDe.java` (the refund's line)
- Generated: the two lang files
- Test: `test/TrialSaveTests.java`

Two overworld `SavedData`s in the style of `economy/Bank` (hand-written NBT, `Factory` with a public static `load` for the reload tests). `TrialRecords` (decision D16) keeps the server's best five times per rush and tier with the winners' names; a time is written "12:34.5" (minutes, seconds, tenths). `PendingItems` holds stacks owed to players, delivered at their next login (added to the inventory, the rest dropped at their feet; never to a dead player, whose respawn gets them): the stop and crash refunds (decision D15), from Task 19 a win's rewards that did not fit (handed over at the return to the altar), and, from Task 22, the summoning rituals' stakes (decision H: what a summon took, kept until its boss spawns, refunded if a stop comes first).

- [ ] **Step 1: Write the failing tests**

Create `test/TrialSaveTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialRecords;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** The Trial's saves (B2b decisions D15, D16, H): best times, owed items, the rituals' stakes, their NBT. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialSaveTests {
    private TrialSaveTests() {}

    static final String SAVES = "b2b_saves";

    /** Whether two lists hold the same stacks (item, count, components), in order. */
    static boolean same(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }

    /** Decision D16: the best five per rush and tier, fastest first; a place 1 to 5 or 0; ties after the earlier; NBT; the format. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void recordsKeepTheBestFive(GameTestHelper h) {
        TrialRecords r = new TrialRecords();
        CoreTests.eq(h, 1, r.add(Rush.STARS, AscensionTier.II, 300, List.of("Ann")), "the first time is first");
        CoreTests.eq(h, 1, r.add(Rush.STARS, AscensionTier.II, 100, List.of("Bo", "Cy")), "a faster one goes first");
        CoreTests.eq(h, 2, r.add(Rush.STARS, AscensionTier.II, 200, List.of("Di")), "a middle one second");
        CoreTests.eq(h, 3, r.add(Rush.STARS, AscensionTier.II, 200, List.of("Ed")), "a tie comes after the earlier time");
        CoreTests.eq(h, List.of(100L, 200L, 200L, 300L), r.best(Rush.STARS, AscensionTier.II).stream().map(TrialRecords.Entry::ticks).toList(), "in order");
        CoreTests.eq(h, List.of("Di"), r.best(Rush.STARS, AscensionTier.II).get(1).names(), "the earlier tie keeps its place");
        CoreTests.eq(h, 5, r.add(Rush.STARS, AscensionTier.II, 400, List.of("Fa")), "fifth");
        CoreTests.eq(h, 0, r.add(Rush.STARS, AscensionTier.II, 500, List.of("Gu")), "slower than the fifth: not listed");
        CoreTests.eq(h, 2, r.add(Rush.STARS, AscensionTier.II, 150, List.of("Ha")), "a new second");
        CoreTests.eq(h, TrialRecords.KEEP, r.best(Rush.STARS, AscensionTier.II).size(), "five kept");
        CoreTests.eq(h, 300L, r.best(Rush.STARS, AscensionTier.II).get(4).ticks(), "the old fifth fell off");
        CoreTests.eq(h, List.of(), r.best(Rush.STARS, AscensionTier.III), "each tier its own list");
        CoreTests.eq(h, List.of(), r.best(Rush.TITANS, AscensionTier.II), "each rush its own list");
        CompoundTag saved = r.save(new CompoundTag(), h.getLevel().registryAccess());
        TrialRecords back = TrialRecords.load(saved, h.getLevel().registryAccess());
        CoreTests.eq(h, r.best(Rush.STARS, AscensionTier.II), back.best(Rush.STARS, AscensionTier.II), "a round trip");
        CoreTests.eq(h, List.of(), TrialRecords.load(new CompoundTag(), h.getLevel().registryAccess()).best(Rush.STARS, AscensionTier.II), "an empty save");
        CoreTests.eq(h, "12:34.5", TrialRecords.format(20 * 754 + 10), "minutes, seconds, tenths");
        CoreTests.eq(h, "0:05.0", TrialRecords.format(100), "five seconds");
        CoreTests.eq(h, "75:00.0", TrialRecords.format(20L * 4500), "past an hour in minutes");
        h.succeed();
    }

    /** Decision D15: owed stacks are kept per player, saved, and delivered once: into the inventory, the rest at the feet. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void pendingItemsOwedAndDelivered(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        ResourceLocation frost = TrialTestKit.id("frost_titan");
        PendingItems pending = new PendingItems();
        List<ItemStack> paid = List.of(new ItemStack(AscensionItems.SEAL.get(), 3), AscensionItems.splitter(frost, 2));
        pending.add(p.getUUID(), paid);
        h.assertTrue(same(paid, pending.of(p.getUUID())), "owed as paid");
        CompoundTag saved = pending.save(new CompoundTag(), h.getLevel().registryAccess());
        PendingItems back = PendingItems.load(saved, h.getLevel().registryAccess());
        h.assertTrue(same(paid, back.of(p.getUUID())), "a round trip, components and all");
        h.assertTrue(back.deliver(p), "delivered");
        CoreTests.eq(h, 3, p.getInventory().countItem(AscensionItems.SEAL.get()), "the seals in the inventory");
        CoreTests.eq(h, 2, com.celestialascent.boss.ascension.AscensionAltar.splitters(p, frost), "the splitters in the inventory");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.delivered"), "with a line saying so");
        CoreTests.eq(h, List.of(), back.of(p.getUUID()), "nothing owed after");
        h.assertFalse(back.deliver(p), "nothing to deliver twice");
        // A full inventory: the rest lands at the player's feet.
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        back.add(p.getUUID(), List.of(new ItemStack(AscensionItems.SEAL.get(), 1)));
        back.deliver(p);
        List<ItemEntity> dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3),
                e -> e.getItem().is(AscensionItems.SEAL.get()));
        CoreTests.eq(h, 1, dropped.size(), "the seal dropped at the feet");
        dropped.forEach(ItemEntity::discard);
        h.succeed();
    }

    /** Decision H: a ritual's stake recorded at the payment, cleared at the spawn, refunded once; nothing for a creative payer. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void ritualStakesAreRefundedOnce(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        ResourceLocation frost = TrialTestKit.id("frost_titan");
        ItemStack sigil = new ItemStack(Titans.SIGILS.get(Element.FROST).get());
        h.assertTrue(same(List.of(sigil), PendingItems.ritualCost(AscensionTier.I, frost, sigil)), "tier I: the offering only");
        h.assertTrue(same(List.of(new ItemStack(AscensionItems.SEAL.get()), AscensionItems.splitter(frost, 1), sigil),
                PendingItems.ritualCost(AscensionTier.III, frost, sigil)), "tier III: a seal, a splitter, the offering");
        PendingItems pending = new PendingItems();
        UUID done = pending.ritualPaid(p, PendingItems.ritualCost(AscensionTier.II, frost, sigil));
        h.assertTrue(done != null && pending.rituals().containsKey(done), "recorded at the payment");
        pending.ritualDone(done);
        h.assertTrue(pending.rituals().isEmpty(), "cleared as its boss spawns");
        UUID open = pending.ritualPaid(p, PendingItems.ritualCost(AscensionTier.II, frost, sigil));
        PendingItems back = PendingItems.load(pending.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(back.rituals().containsKey(open) && back.rituals().get(open).payer().equals(p.getUUID()), "a pending ritual is saved");
        CoreTests.eq(h, 1, back.refundRituals(), "one ritual refunded");
        h.assertTrue(same(List.of(new ItemStack(AscensionItems.SEAL.get()), sigil), back.of(p.getUUID())), "its stake owed to the payer");
        CoreTests.eq(h, 0, back.refundRituals(), "nothing refunded twice");
        p.setGameMode(GameType.CREATIVE);
        h.assertTrue(back.ritualPaid(p, PendingItems.ritualCost(AscensionTier.II, frost, sigil)) == null, "a creative payer paid nothing");
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class TrialRecords`.

- [ ] **Step 3: Implement `TrialRecords`**

Create `trial/TrialRecords.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The server's best Trial times (B2b spec §3, decision D16): per rush and tier the fastest {@link #KEEP}, each with the
 * names of the players who won it, saved with the world (overworld data {@value #NAME}). The altar's menu shows them.
 */
public final class TrialRecords extends SavedData {
    public static final String NAME = "celestialascent_trial_records";
    /** Times kept per rush and tier. */
    public static final int KEEP = 5;
    private static final Factory<TrialRecords> FACTORY = new Factory<>(TrialRecords::new, TrialRecords::load, null);

    /** One time: ticks from the first boss's spawn to the last boss's death, and the winners' names. */
    public record Entry(long ticks, List<String> names) {
        public Entry {
            names = List.copyOf(names);
        }
    }

    private final Map<String, List<Entry>> best = new LinkedHashMap<>();

    public static TrialRecords get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    private static String key(Rush rush, AscensionTier tier) {
        return rush.key() + "/" + tier.number;
    }

    /** The best times of a rush and tier, fastest first. */
    public List<Entry> best(Rush rush, AscensionTier tier) {
        return List.copyOf(best.getOrDefault(key(rush, tier), List.of()));
    }

    /** Enters a win's time: its place (1 to {@link #KEEP}; a tie comes after the earlier time), or 0 when it is not among them. */
    public int add(Rush rush, AscensionTier tier, long ticks, List<String> names) {
        List<Entry> list = new ArrayList<>(best.getOrDefault(key(rush, tier), List.of()));
        int at = 0;
        while (at < list.size() && list.get(at).ticks() <= ticks) at++;
        if (at >= KEEP) return 0;
        list.add(at, new Entry(ticks, names));
        while (list.size() > KEEP) list.remove(list.size() - 1);
        best.put(key(rush, tier), list);
        setDirty();
        return at + 1;
    }

    /** A time as the menu and the chat show it: minutes, seconds, tenths ("12:34.5"). */
    public static String format(long ticks) {
        long tenths = Math.max(0, ticks) / 2;
        return String.format(Locale.ROOT, "%d:%02d.%d", tenths / 600, (tenths / 10) % 60, tenths % 10);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag lists = new ListTag();
        best.forEach((k, list) -> {
            CompoundTag t = new CompoundTag();
            t.putString("Key", k);
            ListTag entries = new ListTag();
            for (Entry e : list) {
                CompoundTag et = new CompoundTag();
                et.putLong("Ticks", e.ticks());
                ListTag names = new ListTag();
                for (String n : e.names()) names.add(StringTag.valueOf(n));
                et.put("Names", names);
                entries.add(et);
            }
            t.put("Entries", entries);
            lists.add(t);
        });
        tag.put("Best", lists);
        return tag;
    }

    /** Public for the reload tests (ArenaEditData's pattern). */
    public static TrialRecords load(CompoundTag tag, HolderLookup.Provider registries) {
        TrialRecords r = new TrialRecords();
        for (Tag t : tag.getList("Best", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            List<Entry> list = new ArrayList<>();
            for (Tag e : c.getList("Entries", Tag.TAG_COMPOUND)) {
                CompoundTag et = (CompoundTag) e;
                List<String> names = new ArrayList<>();
                for (Tag n : et.getList("Names", Tag.TAG_STRING)) names.add(n.getAsString());
                list.add(new Entry(et.getLong("Ticks"), names));
            }
            list.sort(Comparator.comparingLong(Entry::ticks));
            r.best.put(c.getString("Key"), list.size() > KEEP ? new ArrayList<>(list.subList(0, KEEP)) : list);
        }
        return r;
    }
}
```

- [ ] **Step 4: Implement `PendingItems`**

Create `trial/PendingItems.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Items owed to players (B2b decision D15), delivered at their next login: what a run cost when a server stop or a crash
 * aborted it. Also the summoning rituals' stakes (decision H): what a summon took (the seal, the splitters, the offering),
 * kept from the payment until its boss spawns; a stop or a crash in between turns it into items owed. Overworld data
 * {@value #NAME}.
 */
public final class PendingItems extends SavedData {
    public static final String NAME = "celestialascent_pending_items";
    private static final Factory<PendingItems> FACTORY = new Factory<>(PendingItems::new, PendingItems::load, null);

    /** A summon's stake: who paid and what was taken. */
    public record Ritual(UUID payer, List<ItemStack> items) {}

    private final Map<UUID, List<ItemStack>> owed = new LinkedHashMap<>();
    private final Map<UUID, Ritual> rituals = new LinkedHashMap<>();

    public static PendingItems get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    /** Owes these stacks (copies; empty ones skipped) to the player. */
    public void add(UUID player, Collection<ItemStack> stacks) {
        List<ItemStack> list = owed.computeIfAbsent(player, k -> new ArrayList<>());
        for (ItemStack s : stacks) if (!s.isEmpty()) list.add(s.copy());
        if (list.isEmpty()) owed.remove(player);
        setDirty();
    }

    /** What is owed to the player (copies). */
    public List<ItemStack> of(UUID player) {
        return owed.getOrDefault(player, List.of()).stream().map(ItemStack::copy).toList();
    }

    /** Takes what is owed to the player out of the store. */
    public List<ItemStack> take(UUID player) {
        List<ItemStack> list = owed.remove(player);
        if (list == null) return List.of();
        setDirty();
        return list;
    }

    /**
     * Gives the player what is owed: into the inventory, the rest dropped at their feet; a line says so. False if nothing was
     * owed, or the player is dead (on the death screen: their inventory would be lost with the respawn, which delivers it,
     * TrialEvents.onRespawn).
     */
    public boolean deliver(ServerPlayer p) {
        if (p.isDeadOrDying()) return false;
        List<ItemStack> list = take(p.getUUID());
        if (list.isEmpty()) return false;
        for (ItemStack s : list) {
            p.getInventory().add(s);
            if (!s.isEmpty()) p.drop(s, false);
        }
        p.sendSystemMessage(Component.translatable("trial.celestialascent.delivered").withStyle(ChatFormatting.GOLD));
        return true;
    }

    /** What a summon at {@code tier} took on top of nothing: its seal and its splitters of {@code boss}, and the offering. */
    public static List<ItemStack> ritualCost(AscensionTier tier, ResourceLocation boss, ItemStack offering) {
        List<ItemStack> out = new ArrayList<>();
        if (tier.seals() > 0) out.add(new ItemStack(AscensionItems.SEAL.get(), tier.seals()));
        if (tier.splitters() > 0) out.add(AscensionItems.splitter(boss, tier.splitters()));
        if (!offering.isEmpty()) out.add(offering.copy());
        return out;
    }

    /** Records a summon's stake as it is paid; its id, or null for a creative payer (who paid nothing) or an empty stake. */
    public @Nullable UUID ritualPaid(Player payer, List<ItemStack> stacks) {
        if (payer.getAbilities().instabuild) return null;
        List<ItemStack> copies = stacks.stream().filter(s -> !s.isEmpty()).map(ItemStack::copy).toList();
        if (copies.isEmpty()) return null;
        UUID id = UUID.randomUUID();
        rituals.put(id, new Ritual(payer.getUUID(), copies));
        setDirty();
        return id;
    }

    /** The summon's boss spawned: its stake is spent. */
    public void ritualDone(@Nullable UUID id) {
        if (id != null && rituals.remove(id) != null) setDirty();
    }

    public Map<UUID, Ritual> rituals() {
        return Map.copyOf(rituals);
    }

    /** At a stop, or found at a start (a crash): every pending stake becomes items owed to its payer. Returns how many. */
    public int refundRituals() {
        int n = rituals.size();
        for (Ritual r : rituals.values()) add(r.payer(), r.items());
        rituals.clear();
        if (n > 0) setDirty();
        return n;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag owedList = new ListTag();
        owed.forEach((player, stacks) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("Player", player);
            t.put("Items", writeStacks(stacks, registries));
            owedList.add(t);
        });
        tag.put("Owed", owedList);
        ListTag ritualList = new ListTag();
        rituals.forEach((id, r) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("Id", id);
            t.putUUID("Payer", r.payer());
            t.put("Items", writeStacks(r.items(), registries));
            ritualList.add(t);
        });
        tag.put("Rituals", ritualList);
        return tag;
    }

    /** Public for the reload tests. */
    public static PendingItems load(CompoundTag tag, HolderLookup.Provider registries) {
        PendingItems out = new PendingItems();
        for (Tag t : tag.getList("Owed", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (!c.hasUUID("Player")) continue;
            List<ItemStack> stacks = readStacks(c.getList("Items", Tag.TAG_COMPOUND), registries);
            if (!stacks.isEmpty()) out.owed.put(c.getUUID("Player"), new ArrayList<>(stacks));
        }
        for (Tag t : tag.getList("Rituals", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (!c.hasUUID("Id") || !c.hasUUID("Payer")) continue;
            out.rituals.put(c.getUUID("Id"), new Ritual(c.getUUID("Payer"), readStacks(c.getList("Items", Tag.TAG_COMPOUND), registries)));
        }
        return out;
    }

    static ListTag writeStacks(List<ItemStack> stacks, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (ItemStack s : stacks) if (!s.isEmpty()) list.add(s.save(registries));
        return list;
    }

    static List<ItemStack> readStacks(ListTag list, HolderLookup.Provider registries) {
        List<ItemStack> out = new ArrayList<>();
        for (Tag t : list) {
            ItemStack s = ItemStack.parseOptional(registries, (CompoundTag) t);
            if (!s.isEmpty()) out.add(s);
        }
        return List.copyOf(out);
    }
}
```

- [ ] **Step 5: The refund's line**

In `datagen/LangGen.java`, append to `trial()`:

```java
        add("trial.celestialascent.delivered", "What the Trial or a summoning owed you is back with you: a refund after a server stop, or rewards that did not fit.");
```

In `datagen/LangGenDe.java`, append to `trial()`:

```java
        de("trial.celestialascent.delivered", "Was dir die Prüfung oder eine Beschwörung schuldete, ist bei dir: eine Rückerstattung nach einem Serverstopp oder Belohnungen, die nicht ins Inventar passten.");
```

Run: `./gradlew runData`. Expected changes besides the sources: the two lang files.

- [ ] **Step 6: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_saves:'`
Expected: `All 5 required tests passed :)` (Task 3's two and these three).

- [ ] **Step 7: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 14> required tests passed :)`.

- [ ] **Step 8: Commit**

```bash
git add src/main/java/com/celestialascent/trial src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/TrialSaveTests.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2b: TrialRecords (best five per rush and tier) and PendingItems (refunds, the rituals' stakes)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 5: `TrialRun` and `TrialRuns`

**Files:**
- Create: `trial/TrialRun.java`, `trial/TrialRuns.java`
- Test: `test/TrialSaveTests.java` (two tests added)

`TrialRun` is one run's whole state (decision J): its id, altar (`GlobalPos`, the run's key: one run per altar, decision D6), the arena's level key, slot and centre, rush, tier, timings, the starter and the stacks they paid, the roster and the active players, the boss index, the phase (`ARRIVING`, `FIGHT`, `PAUSE`, `RETURNING`, decision D7) with its deadline, the first boss's spawn tick, the current boss's death tick and UUID, the time of a win; plus its own vanilla boss bar (not saved, made again after a load) and the beacon's first uses (not saved). The flow's transitions are small public methods `TrialFlow` calls (Task 15). `TrialRuns` (overworld data `celestialascent_trial_runs`) keeps the runs by altar, allocates slots (the lowest free), and the pending returns (`UUID` to the run's altar, decision D12). A save without the file (1.1.0, B1, B2a) has no runs.

- [ ] **Step 1: Write the failing tests**

Add to `test/TrialSaveTests.java` the imports

```java
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import java.util.Set;
```

and these tests:

```java
    private static TrialRun run(GameTestHelper h, BlockPos altar, int slot, List<UUID> roster) {
        return new TrialRun(UUID.randomUUID(), GlobalPos.of(Level.OVERWORLD, altar), Level.OVERWORLD, slot, new BlockPos(slot * 2048, 101, 0),
                Rush.STARS, AscensionTier.III, TrialTimings.FAST, roster.get(0),
                List.of(new ItemStack(AscensionItems.SEAL.get(), 3), AscensionItems.splitter(TrialTestKit.id("sun_herald"), 1)), roster, 1005);
    }

    /** A run's every field survives its NBT (decision J); a run whose rush or ids cannot be read is dropped. */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void trialRunRoundTrip(GameTestHelper h) {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), boss = UUID.randomUUID();
        TrialRun run = run(h, new BlockPos(10, 64, -3), 2, List.of(a, b));
        CoreTests.eq(h, TrialRun.Phase.ARRIVING, run.phase(), "a new run arrives");
        CoreTests.eq(h, Set.of(a, b), run.active(), "every rostered player starts active");
        run.fighting(boss, 1005);
        run.died(1300);
        run.pausing(1610);
        run.nextBoss();
        run.leave(b);
        CompoundTag saved = run.save(h.getLevel().registryAccess());
        TrialRun back = TrialRun.load(saved, h.getLevel().registryAccess());
        h.assertTrue(back != null, "it loads");
        CoreTests.eq(h, run.id(), back.id(), "id");
        CoreTests.eq(h, run.altar(), back.altar(), "altar");
        CoreTests.eq(h, run.level(), back.level(), "level");
        CoreTests.eq(h, List.of(2, run.centre()), List.of(back.slot(), back.centre()), "slot and centre");
        CoreTests.eq(h, List.of(Rush.STARS, AscensionTier.III, TrialTimings.FAST), List.of(back.rush(), back.tier(), back.timings()), "rush, tier, timings");
        CoreTests.eq(h, a, back.starter(), "starter");
        h.assertTrue(same(run.paid(), back.paid()), "the stacks paid, components and all");
        CoreTests.eq(h, List.of(a, b), List.copyOf(back.roster()), "roster, in order");
        CoreTests.eq(h, Set.of(a), back.active(), "the active set");
        CoreTests.eq(h, List.of(1, TrialRun.Phase.PAUSE, 1610L), List.of(back.bossIndex(), back.phase(), back.deadline()), "boss index, phase, deadline");
        CoreTests.eq(h, List.of(1005L, 1300L, -1L), List.of(back.startTick(), back.deathTick(), back.timeTicks()), "start, death and time ticks");
        CoreTests.eq(h, null, back.bossId(), "no boss in a pause");
        CoreTests.eq(h, TrialTestKit.id("nebula_leviathan"), back.bossType(), "the second boss is next");
        run.fighting(boss, 1610);
        CoreTests.eq(h, boss, TrialRun.load(run.save(h.getLevel().registryAccess()), h.getLevel().registryAccess()).bossId(), "the boss fought");
        CompoundTag broken = run.save(h.getLevel().registryAccess());
        broken.putString("Rush", "nope");
        h.assertTrue(TrialRun.load(broken, h.getLevel().registryAccess()) == null, "an unknown rush: dropped");
        h.assertTrue(TrialRun.load(new CompoundTag(), h.getLevel().registryAccess()) == null, "no ids: dropped");
        h.succeed();
    }

    /** TrialRuns: runs by altar, slots (the lowest free), pending returns, NBT; a save from before B2b has no runs (spec §4). */
    @GameTest(template = CoreTests.FLOOR, batch = SAVES)
    public static void trialRunsRoundTripAndAnOldSave(GameTestHelper h) {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        TrialRuns runs = new TrialRuns();
        CoreTests.eq(h, 0, runs.freeSlot(), "the first slot");
        TrialRun first = run(h, new BlockPos(0, 64, 0), runs.freeSlot(), List.of(a));
        runs.add(first);
        TrialRun second = run(h, new BlockPos(40, 64, 0), runs.freeSlot(), List.of(b));
        runs.add(second);
        CoreTests.eq(h, List.of(0, 1), List.of(first.slot(), second.slot()), "slots in order");
        CoreTests.eq(h, 2, runs.freeSlot(), "the next free slot");
        runs.setPendingReturn(c, first.altar());
        TrialRuns back = TrialRuns.load(runs.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        CoreTests.eq(h, 2, back.runs().size(), "both runs");
        h.assertTrue(back.at(first.altar()) != null && back.at(first.altar()).id().equals(first.id()), "a run by its altar");
        h.assertTrue(back.byId(second.id()) != null && back.byId(second.id()).altar().equals(second.altar()), "a run by its id");
        CoreTests.eq(h, second.id(), back.runOf(b).id(), "an active player's run");
        CoreTests.eq(h, null, back.runOf(c), "no run for a player in none");
        CoreTests.eq(h, first.altar(), back.pendingReturns().get(c), "the pending return");
        CoreTests.eq(h, first.altar(), back.takePendingReturn(c), "taken once");
        CoreTests.eq(h, null, back.takePendingReturn(c), "and gone");
        back.remove(back.at(first.altar()));
        CoreTests.eq(h, 0, back.freeSlot(), "a freed slot is reused");
        TrialRuns old = TrialRuns.load(new CompoundTag(), h.getLevel().registryAccess());
        h.assertTrue(old.runs().isEmpty() && old.pendingReturns().isEmpty(), "a save from before B2b: no runs, no returns");
        h.succeed();
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class TrialRun`.

- [ ] **Step 3: Implement `TrialRun`**

Create `trial/TrialRun.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One run of the Trial (B2b spec §3, decisions D5 to D8, J): who went (the roster) and who is still in (the active set),
 * the rush, tier and timings, where its arena is (level, slot, centre) and which altar it came from (its key and where
 * its players go back), what the starter paid (refunded if a stop aborts it), and where the flow is: the boss index, the
 * phase and its deadline, the first boss's spawn tick, the current boss and its death tick, a win's time. Saved in
 * {@link TrialRuns}; the boss bar and the beacon's first uses are not saved.
 */
public final class TrialRun {
    /** Decision D7: arriving, a boss fought (its death scene included), the pause before the next, returning after a win. */
    public enum Phase { ARRIVING, FIGHT, PAUSE, RETURNING }

    private final UUID id;
    private final GlobalPos altar;
    private final ResourceKey<Level> level;
    private final int slot;
    private final BlockPos centre;
    private final Rush rush;
    private final AscensionTier tier;
    private final TrialTimings timings;
    private final UUID starter;
    private final List<ItemStack> paid;
    private final LinkedHashSet<UUID> roster;
    private final LinkedHashSet<UUID> active;
    private int bossIndex;
    private Phase phase = Phase.ARRIVING;
    private long deadline;
    private long startTick = -1;
    private long deathTick = -1;
    private long lastSeen;
    private long timeTicks = -1;
    @Nullable
    private UUID bossId;
    @Nullable
    private ServerBossEvent bar;
    private final Map<UUID, Long> giveUp = new HashMap<>();
    /** The players active as the last boss died (decision F: the winners), held for the payout at its removal; not saved. */
    @Nullable
    private Set<UUID> winners;

    public TrialRun(UUID id, GlobalPos altar, ResourceKey<Level> level, int slot, BlockPos centre, Rush rush, AscensionTier tier,
                    TrialTimings timings, UUID starter, List<ItemStack> paid, Collection<UUID> roster, long arrivalEnds) {
        this.id = id;
        this.altar = altar;
        this.level = level;
        this.slot = slot;
        this.centre = centre.immutable();
        this.rush = rush;
        this.tier = tier;
        this.timings = timings;
        this.starter = starter;
        this.paid = paid.stream().map(ItemStack::copy).toList();
        this.roster = new LinkedHashSet<>(roster);
        this.active = new LinkedHashSet<>(roster);
        this.deadline = arrivalEnds;
    }

    public UUID id() { return id; }
    public GlobalPos altar() { return altar; }
    public ResourceKey<Level> level() { return level; }
    public int slot() { return slot; }
    public BlockPos centre() { return centre; }
    public Rush rush() { return rush; }
    public AscensionTier tier() { return tier; }
    public TrialTimings timings() { return timings; }
    public UUID starter() { return starter; }
    /** What the starter paid (copies). */
    public List<ItemStack> paid() { return paid.stream().map(ItemStack::copy).toList(); }
    public Set<UUID> roster() { return Collections.unmodifiableSet(roster); }
    public Set<UUID> active() { return Collections.unmodifiableSet(active); }
    public boolean isActive(UUID player) { return active.contains(player); }
    public int bossIndex() { return bossIndex; }
    public Phase phase() { return phase; }
    /** Game time the running phase ends (ARRIVING, PAUSE, RETURNING). */
    public long deadline() { return deadline; }
    /** Game time the first boss spawned (the clock's start, decision D8), or -1. */
    public long startTick() { return startTick; }
    /** Game time the current boss died, or -1. */
    public long deathTick() { return deathTick; }
    /** Game time the current boss was last found. */
    public long lastSeen() { return lastSeen; }
    /** A win's time in ticks (the last boss's death minus the first boss's spawn), or -1. */
    public long timeTicks() { return timeTicks; }
    public @Nullable UUID bossId() { return bossId; }

    /** Whether the boss now (or last) fought is the rush's last. */
    public boolean lastBoss() {
        return bossIndex >= rush.bosses().size() - 1;
    }

    /** The boss (its id) of the boss index: fought now, or next after a pause. */
    public ResourceLocation bossType() {
        return rush.bosses().get(Math.min(bossIndex, rush.bosses().size() - 1));
    }

    /** The boss after the current one, or null after the last. */
    public @Nullable ResourceLocation nextBossType() {
        int n = bossIndex + 1;
        return n < rush.bosses().size() ? rush.bosses().get(n) : null;
    }

    /** The boss fought now, if it is loaded in {@code level}. */
    public @Nullable CelestialBoss currentBoss(ServerLevel level) {
        return bossId != null && level.getEntity(bossId) instanceof CelestialBoss b ? b : null;
    }

    // ---- the flow's transitions (TrialFlow)

    /** A boss of the run joined: FIGHT; the clock starts with the first. */
    public void fighting(UUID boss, long now) {
        phase = Phase.FIGHT;
        bossId = boss;
        deathTick = -1;
        lastSeen = now;
        if (startTick < 0) startTick = now;
    }

    public void seen(long now) {
        lastSeen = now;
    }

    public void died(long now) {
        deathTick = now;
    }

    /** At the last boss's death: who is active now wins (decision F), whatever happens during its death scene. */
    public void holdWinners() {
        winners = Set.copyOf(active);
    }

    /** The winners held at the last boss's death; the active players if none were held (a run loaded after a restart). */
    public Set<UUID> winners() {
        return winners != null ? winners : active();
    }

    /** The pause before the next boss, until {@code until}. */
    public void pausing(long until) {
        phase = Phase.PAUSE;
        bossId = null;
        deadline = until;
    }

    public void nextBoss() {
        bossIndex = Math.min(bossIndex + 1, rush.bosses().size() - 1);
    }

    /** The last boss died: the time, and RETURNING until {@code until}. */
    public void won(long ticks, long until) {
        phase = Phase.RETURNING;
        bossId = null;
        timeTicks = ticks;
        deadline = until;
    }

    /** The player is out of the run (died, left, gave up, logged out). */
    public void leave(UUID player) {
        active.remove(player);
        giveUp.remove(player);
    }

    /** The beacon (decision D14): true on a second use within the window, else this use starts the window. */
    public boolean confirmGiveUp(UUID player, long now) {
        Long first = giveUp.remove(player);
        if (first != null && now - first <= timings.giveUpWindow()) return true;
        giveUp.put(player, now);
        return false;
    }

    /** The run's own vanilla boss bar (decision D7: arrival, pause, return; no custom payload). */
    public ServerBossEvent bar() {
        if (bar == null) bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        return bar;
    }

    // ---- NBT

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag t = new CompoundTag();
        t.putUUID("Id", id);
        t.put("Altar", writePos(altar));
        t.putString("Level", level.location().toString());
        t.putInt("Slot", slot);
        t.put("Centre", NbtUtils.writeBlockPos(centre));
        t.putString("Rush", rush.key());
        t.putInt("Tier", tier.number);
        t.putIntArray("Timings", timings.toArray());
        t.putUUID("Starter", starter);
        t.put("Paid", PendingItems.writeStacks(paid, registries));
        t.put("Roster", writeUuids(roster));
        t.put("Active", writeUuids(active));
        t.putInt("BossIndex", bossIndex);
        t.putString("Phase", phase.name());
        t.putLong("Deadline", deadline);
        t.putLong("StartTick", startTick);
        t.putLong("DeathTick", deathTick);
        t.putLong("LastSeen", lastSeen);
        t.putLong("TimeTicks", timeTicks);
        if (bossId != null) t.putUUID("Boss", bossId);
        return t;
    }

    /** A saved run, or null when its ids, altar, level, centre or rush cannot be read. */
    public static @Nullable TrialRun load(CompoundTag t, HolderLookup.Provider registries) {
        if (!t.hasUUID("Id") || !t.hasUUID("Starter")) return null;
        GlobalPos altar = readPos(t.getCompound("Altar"));
        Rush rush = Rush.byKey(t.getString("Rush"));
        ResourceLocation level = ResourceLocation.tryParse(t.getString("Level"));
        BlockPos centre = NbtUtils.readBlockPos(t, "Centre").orElse(null);
        if (altar == null || rush == null || level == null || centre == null) return null;
        TrialRun run = new TrialRun(t.getUUID("Id"), altar, ResourceKey.create(Registries.DIMENSION, level), t.getInt("Slot"), centre, rush,
                AscensionTier.of(t.getInt("Tier")), TrialTimings.of(t.getIntArray("Timings")), t.getUUID("Starter"),
                PendingItems.readStacks(t.getList("Paid", Tag.TAG_COMPOUND), registries), readUuids(t.getList("Roster", Tag.TAG_INT_ARRAY)),
                t.getLong("Deadline"));
        run.active.clear();
        run.active.addAll(readUuids(t.getList("Active", Tag.TAG_INT_ARRAY)));
        run.bossIndex = Mth.clamp(t.getInt("BossIndex"), 0, rush.bosses().size() - 1);
        try {
            run.phase = Phase.valueOf(t.getString("Phase"));
        } catch (IllegalArgumentException e) {
            run.phase = Phase.ARRIVING;
        }
        run.startTick = t.contains("StartTick") ? t.getLong("StartTick") : -1;
        run.deathTick = t.contains("DeathTick") ? t.getLong("DeathTick") : -1;
        run.lastSeen = t.getLong("LastSeen");
        run.timeTicks = t.contains("TimeTicks") ? t.getLong("TimeTicks") : -1;
        run.bossId = t.hasUUID("Boss") ? t.getUUID("Boss") : null;
        return run;
    }

    static CompoundTag writePos(GlobalPos p) {
        CompoundTag t = new CompoundTag();
        t.putString("Dim", p.dimension().location().toString());
        t.put("Pos", NbtUtils.writeBlockPos(p.pos()));
        return t;
    }

    static @Nullable GlobalPos readPos(CompoundTag t) {
        ResourceLocation dim = ResourceLocation.tryParse(t.getString("Dim"));
        BlockPos pos = NbtUtils.readBlockPos(t, "Pos").orElse(null);
        return dim == null || pos == null ? null : GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), pos);
    }

    private static ListTag writeUuids(Collection<UUID> ids) {
        ListTag list = new ListTag();
        for (UUID u : ids) list.add(NbtUtils.createUUID(u));
        return list;
    }

    private static List<UUID> readUuids(ListTag list) {
        List<UUID> out = new ArrayList<>();
        for (Tag t : list) out.add(NbtUtils.loadUUID(t));
        return out;
    }
}
```

- [ ] **Step 4: Implement `TrialRuns`**

Create `trial/TrialRuns.java`:

```java
package com.celestialascent.trial;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Every running Trial (B2b decisions D6, D12, J), overworld data {@value #NAME}: the runs by their altar (one run per
 * altar; many altars run at once, one arena slot each), the slots (the lowest free one; {@link #SLOTS} on the grid), and
 * the pending returns (a player who logged out of a run, or was in an arena a server stop ended: their run's altar, for
 * their next login). The start is TrialStart's, the per-tick step TrialFlow's. A save from before B2b has no runs.
 */
public final class TrialRuns extends SavedData {
    public static final String NAME = "celestialascent_trial_runs";
    /** Arena slots: the grid's 32 x 32 (TrialArena.Grid). */
    public static final int SLOTS = 1024;
    private static final Factory<TrialRuns> FACTORY = new Factory<>(TrialRuns::new, TrialRuns::load, null);

    private final Map<GlobalPos, TrialRun> runs = new LinkedHashMap<>();
    private final Map<UUID, GlobalPos> pendingReturns = new LinkedHashMap<>();

    public static TrialRuns get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    /** Every run (a copy: the flow may remove runs while it steps them). */
    public List<TrialRun> runs() {
        return List.copyOf(runs.values());
    }

    public @Nullable TrialRun at(GlobalPos altar) {
        return runs.get(altar);
    }

    public @Nullable TrialRun byId(@Nullable UUID id) {
        if (id == null) return null;
        for (TrialRun r : runs.values()) if (r.id().equals(id)) return r;
        return null;
    }

    /** The run this player is active in, or null. */
    public @Nullable TrialRun runOf(UUID player) {
        for (TrialRun r : runs.values()) if (r.isActive(player)) return r;
        return null;
    }

    public void add(TrialRun run) {
        runs.put(run.altar(), run);
        setDirty();
    }

    public void remove(TrialRun run) {
        if (runs.remove(run.altar(), run)) setDirty();
    }

    /** The lowest slot no run holds, or -1 when all {@link #SLOTS} are taken. */
    public int freeSlot() {
        Set<Integer> used = new HashSet<>();
        for (TrialRun r : runs.values()) used.add(r.slot());
        for (int i = 0; i < SLOTS; i++) if (!used.contains(i)) return i;
        return -1;
    }

    public Map<UUID, GlobalPos> pendingReturns() {
        return Collections.unmodifiableMap(pendingReturns);
    }

    public void setPendingReturn(UUID player, GlobalPos altar) {
        pendingReturns.put(player, altar);
        setDirty();
    }

    /** The player's pending return, taken out of the store, or null. */
    public @Nullable GlobalPos takePendingReturn(UUID player) {
        GlobalPos p = pendingReturns.remove(player);
        if (p != null) setDirty();
        return p;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (TrialRun r : runs.values()) list.add(r.save(registries));
        tag.put("Runs", list);
        ListTag returns = new ListTag();
        pendingReturns.forEach((player, altar) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("Player", player);
            t.put("Altar", TrialRun.writePos(altar));
            returns.add(t);
        });
        tag.put("PendingReturns", returns);
        return tag;
    }

    /** Public for the reload tests. */
    public static TrialRuns load(CompoundTag tag, HolderLookup.Provider registries) {
        TrialRuns out = new TrialRuns();
        for (Tag t : tag.getList("Runs", Tag.TAG_COMPOUND)) {
            TrialRun r = TrialRun.load((CompoundTag) t, registries);
            if (r != null) out.runs.put(r.altar(), r);
        }
        for (Tag t : tag.getList("PendingReturns", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            GlobalPos altar = TrialRun.readPos(c.getCompound("Altar"));
            if (c.hasUUID("Player") && altar != null) out.pendingReturns.put(c.getUUID("Player"), altar);
        }
        return out;
    }
}
```

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_saves:'`
Expected: `All 7 required tests passed :)`.

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 16> required tests passed :)`.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/trial src/main/java/com/celestialascent/test/TrialSaveTests.java
git commit -F - <<'EOF'
B2b: TrialRun (one run's state and NBT) and TrialRuns (runs by altar, slots, pending returns)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 3: the bosses

### Task 6: The rush boss: the short intro, no drops, no records

**Files:**
- Modify: `boss/CelestialBoss.java` (field `rushRun`, `setRushRun`, `rushRun`, `inRush`; five reads; NBT)
- Test: `test/TrialBossTests.java`

Decision E: a saved field `rushRun` (the run's UUID, NBT `RushRun`, null outside a rush), set before `addFreshEntity`. A rush boss plays the veterans' short intro whenever scenes are on (the spec: "each with its short (veteran) intro"; today `beginIntro` gives it only when every watcher has a kill, and a rush roster may hold a newcomer); it drops nothing (no loot table roll, no splitters, no trophy, no XP) and records nothing at its death (no `recordAscension`, no `Progress.recordKill`, no "defeated" broadcast): the run pays and records at its end (Task 19). It is modelled on `diesWithParent`, read at the same places; unlike it, the kill credit and `ArmorStages.onKill` stay (the players fought: armor and weapon resonance is no drop). Group health is B1's as is: `participants()` sees the players in the arena.

- [ ] **Step 1: Write the failing tests**

Create `test/TrialBossTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.progress.Progress;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** The rush boss (B2b decision E): the short intro, no drops and no records at its death, the flag saved. One batch each. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialBossTests {
    private TrialBossTests() {}

    private static FrostTitan frost(GameTestHelper h, UUID run) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FrostTitan b = Titans.FROST_TITAN.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(8.5, 2, 11.5));
        b.moveTo(at.x, at.y, at.z, 180, 0);
        b.setRushRun(run);
        b.setNoAi(true);
        h.getLevel().addFreshEntity(b);
        return b;
    }

    /** A rush boss plays the veterans' 40-tick intro, also when a player watching it never defeated it. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_boss_intro", timeoutTicks = 100)
    public static void rushBossPlaysTheShortIntro(GameTestHelper h) {
        ServerPlayer newcomer = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 3.5));
        h.assertFalse(Progress.has(newcomer, AscensionWinTests.FROST), "the player never defeated it");
        FrostTitan b = frost(h, UUID.randomUUID());
        b.setNoAi(false); // its first AI step starts the intro
        h.assertTrue(b.inRush(), "a rush boss");
        h.succeedWhen(() -> {
            CoreTests.eq(h, BossScene.INTRO, b.scene(), "its intro plays");
            CoreTests.eq(h, CelestialBoss.INTRO_TICKS_SEEN, b.sceneLength(), "the veterans' short intro");
            b.discard();
        });
    }

    /** A rush boss's death pays nothing and records nothing: no loot, no splitters or trophy, no XP, no tier, no kill, no broadcast. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_boss_death", timeoutTicks = 260)
    public static void rushBossDropsAndRecordsNothing(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        FrostTitan b = frost(h, UUID.randomUUID());
        b.skipIntro();
        b.setAscensionTier(AscensionTier.II);
        b.creditDamage(p, b.getMaxHealth() * 0.5f); // a full loot share, as in AscensionWinTests
        AscensionWinTests.kill(b);
        h.succeedWhen(() -> {
            h.assertTrue(b.isRemoved(), "the death scene is over");
            AABB around = new AABB(b.blockPosition()).inflate(24);
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ItemEntity.class, around).size(), "no item dropped");
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around).size(), "no XP dropped");
            CoreTests.eq(h, 0, AscensionWinTests.owned(h, p.getUUID(), s -> s.is(AscensionItems.SPLITTER.get())), "no splitter");
            CoreTests.eq(h, 0, AscensionProgress.highest(p, AscensionWinTests.FROST), "no tier won");
            h.assertFalse(AscensionProgress.hasTrophy(p, AscensionWinTests.FROST, AscensionTier.II), "no trophy claimed");
            h.assertFalse(Progress.has(p, AscensionWinTests.FROST), "no kill recorded");
            h.assertFalse(Bosses2Tests.received(p, "message.celestialascent.boss_defeated"), "no \"defeated\" broadcast");
        });
    }

    /** The rush flag is saved (NBT "RushRun"); a boss saved without it is no rush boss. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_boss_save")
    public static void rushFlagIsSaved(GameTestHelper h) {
        UUID run = UUID.randomUUID();
        FrostTitan b = frost(h, run);
        CompoundTag saved = b.saveWithoutId(new CompoundTag());
        CoreTests.eq(h, run, saved.getUUID("RushRun"), "saved");
        FrostTitan back = Titans.FROST_TITAN.get().create(h.getLevel());
        back.load(saved);
        CoreTests.eq(h, run, back.rushRun(), "loaded");
        saved.remove("RushRun");
        FrostTitan plain = Titans.FROST_TITAN.get().create(h.getLevel());
        plain.load(saved);
        h.assertFalse(plain.inRush(), "a save without the flag: no rush boss");
        b.discard();
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method setRushRun(java.util.UUID)`.

- [ ] **Step 3: The field and its accessors**

In `boss/CelestialBoss.java`, after the field

```java
    /** Set as it dies with its parent boss ({@link #dieWithParent}): no loot, no XP, no kill record. Saved. */
    private boolean diesWithParent;
```

add

```java
    /**
     * The boss rush run (B2b, trial.TrialRun) this boss fights in, or null outside a rush ({@link #setRushRun}). A rush
     * boss plays the veterans' short intro, drops nothing and records nothing at its death (the run pays and records at
     * its end); its kill credit and the armor resonance stay. Saved ("RushRun").
     */
    @org.jetbrains.annotations.Nullable
    private UUID rushRun;
```

After the method

```java
    /** Whether it dies, or died, with its parent boss ({@link #dieWithParent}). Saved. */
    public boolean diesWithParent() {
        return diesWithParent;
    }
```

add

```java
    /** Makes this a boss of the rush run {@code run} (B2b); set it before the boss joins the level. */
    public void setRushRun(@org.jetbrains.annotations.Nullable UUID run) {
        this.rushRun = run;
    }

    /** The rush run it fights in, or null. */
    public @org.jetbrains.annotations.Nullable UUID rushRun() {
        return rushRun;
    }

    /** Whether it fights in a boss rush (B2b). */
    public boolean inRush() {
        return rushRun != null;
    }
```

- [ ] **Step 4: The five reads and the NBT**

In `beginIntro`, replace

```java
        int ticks = introTicks(scenesOn(), Progress.allDefeated(watching, bossId()));
```

with

```java
        // A rush boss always plays the veterans' intro (B2b: each boss of a rush with its short intro).
        int ticks = introTicks(scenesOn(), inRush() || Progress.allDefeated(watching, bossId()));
```

In `die`, replace

```java
        lootRecipients = diesWithParent ? new ArrayList<>() : eligibleIds(); // dying with its parent: nobody's kill
```

with

```java
        // Dying with its parent: nobody's kill. A rush boss: the run records and pays at its end (B2b).
        lootRecipients = diesWithParent || inRush() ? new ArrayList<>() : eligibleIds();
```

In `recordAscension`, replace

```java
        deathTier = tier; // fixed now, for the drop at the end of the scene
        if (minorBoss || diesWithParent) return;
```

with

```java
        deathTier = tier; // fixed now, for the drop at the end of the scene
        if (minorBoss || diesWithParent || inRush()) return; // a rush records its wins at its end (B2b)
```

In `dropAllDeathLoot`, replace

```java
        if (diesWithParent) return; // dying with its parent: no loot, no equipment, no XP
```

with

```java
        if (diesWithParent || inRush()) return; // dying with its parent, or in a rush (B2b): no loot, no equipment, no XP
```

In `finishDeath`, replace

```java
        if (minorBoss || diesWithParent) return; // an add's death, or one that died with its parent, is no news
```

with

```java
        if (minorBoss || diesWithParent || inRush()) return; // an add's death, one with its parent, a rush's boss: no news
```

In `addAdditionalSaveData`, after `if (diesWithParent) tag.putBoolean("DiesWithParent", true);` add

```java
        if (rushRun != null) tag.putUUID("RushRun", rushRun);
```

In `readAdditionalSaveData`, after `diesWithParent = tag.getBoolean("DiesWithParent");` add

```java
        rushRun = tag.hasUUID("RushRun") ? tag.getUUID("RushRun") : null;
```

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_boss_'`
Expected: `All 3 required tests passed :)`.

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 19> required tests passed :)`. No other boss test changes: `rushRun` is null everywhere else.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/test/TrialBossTests.java
git commit -F - <<'EOF'
B2b: the rush boss (CelestialBoss.rushRun): the short intro, no drops and no records at its death, saved

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 7: The Nebula Leviathan's ring of rifts where no rim breaks

**Files:**
- Modify: `stars/NebulaLeviathan.java` (`riftRing()` and its constants; `breakRim`'s no-rim branch; its javadoc), `datagen/LangGen.java`, `datagen/LangGenDe.java` (the ring's hint), `docs/bosses2/BALANCE.md` (a note under "The arena and the bosses")
- Generated: the two lang files
- Test: `test/NebulaLeviathanTests.java` (two tests added, the Stars lane's style)

Decision A2: today `NebulaLeviathan.breakRim` does nothing when `rimColumns()` is empty (no void edge within `RIM_SCAN + RIM_WIDTH` = 26 blocks of home), which is every flat floor wider than about 52 blocks, the Trial's colosseum included. From B2b, with ground at home but no rim, it opens its nebula rifts (`setRifts`, the refused rim's stand-in) on a ring of the ground round home: one spot per stretch of the rim (`RIFTS_MAX` = 12 sectors, the spot at the sector's middle), each on the ground top nearest 17 blocks out (tried 17, 16, 18, 15, 19, 14, 20) that its ray from home reaches over level ground (every column on the way within 1 block of home's ground: a gap, a step, a wall or a pillar stops the ray), with its own hint line (`nebula_rifts`, coordinator answer 2: "Nebula rifts tear open in the floor: keep out of them!"; the rim keeps "The island's edge breaks away"). Over nothing (no ground at home) nothing happens, as before. The rifts are hazards, not arena edits (`arena().count()` stays 0); they renew while stage 3 lasts and are saved, as the refused rim's are. On the GameTest grid another test's floor lies 13 blocks off at the same height (`StructureGridSpawner`: 5 blocks between columns, 6 between rows), but each ray crosses the gap first (the superflat ground 2 below is no level ground) and stops; on the bench the barrier wall at the floor's edge stops it. So no existing test changes (step 5 also runs the Leviathan's two `BossAiTests` on the shared grid).

- [ ] **Step 1: Write the failing tests**

In `test/NebulaLeviathanTests.java`, add these tests and the batch reset after `restoreArenaChanges`:

```java
    /**
     * B2b (decision A2): on ground with no void edge within reach (a disc of radius 27.5: no rim), stage 3 opens the
     * rifts on a ring of the ground round home, one per stretch of the rim, 14 to 20 blocks out on the floor's top; they
     * are hazards, no arena edit, and strike whoever stands in one after the stage change.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = "leviathan_rift_ring", skyAccess = true)
    public static void flatGroundOpensRiftsOnARing(GameTestHelper h) {
        forceAround(h);
        List<BlockPos> island = island(h, 27.5, false);
        TrialTestKit.afterTest(h, () -> { // pass or fail: a floating island left behind would give the next test ground
            clearIsland(h, island);
            unforce(h.getLevel());
        });
        Map<BlockPos, BlockState> before = snapshot(h, island);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, onIsland(8.5, 6.5));
        NebulaLeviathan boss = leviathan(h, onIsland(8.5, 8.5).add(0, 1, 0), 0);
        BossClock clock = BossClock.of(h, boss);
        target(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        h.onEachTick(() -> stand(p));
        Vec3[] rift = {null};
        clock.at(START, () -> {
            h.assertTrue(boss.rimColumns().isEmpty(), "no void edge within reach: no rim");
            CoreTests.eq(h, NebulaLeviathan.RIFTS_MAX, boss.riftRing().size(), "a ring spot per stretch of the rim");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        clock.at(START + 4, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3 has begun");
            List<BlockPos> spots = boss.riftSpots();
            CoreTests.eq(h, NebulaLeviathan.RIFTS_MAX, spots.size(), "the ring's rifts opened");
            BlockPos home = boss.home();
            for (BlockPos s : spots) {
                double d = Math.hypot(s.getX() - home.getX(), s.getZ() - home.getZ());
                h.assertTrue(d >= NebulaLeviathan.RIFT_RING_MIN - 1 && d <= NebulaLeviathan.RIFT_RING_MAX + 1, "a rift " + d + " out");
                h.assertTrue(h.getLevel().getBlockState(s).is(Blocks.STONE_BRICKS) && h.getLevel().getBlockState(s.above()).isAir(),
                        "a rift on the floor's top at " + h.relativePos(s));
            }
            CoreTests.eq(h, spots.size(), zones(h, boss, Telegraph.Shape.CIRCLE, NebulaLeviathan.RIFT_RADIUS, true).size(), "a steady zone on each rift");
            CoreTests.eq(h, 0, boss.arena().count(), "rifts are no arena edit");
            h.assertTrue(Bosses2Tests.received(p, "message.celestialascent.hint.nebula_rifts"), "the ring's own hint (coordinator answer 2)");
            rift[0] = Vec3.atBottomCenterOf(spots.get(0).above());
            dealt[0] = 0; // as arenaChangesOffFallsBack: only what comes after this counts
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS, () -> {
            CoreTests.eq(h, 0f, dealt[0], "no strike during the stage change");
            p.teleportTo(rift[0].x, rift[0].y, rift[0].z);
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS + NebulaLeviathan.RIFT_EVERY + 4, () -> {
            h.assertTrue(dealt[0] > 0, "the rift struck the player standing in it");
            done(h, boss, p);
            CoreTests.eq(h, List.of(), changes(h, before), "island blocks that differ");
            AABB around = new AABB(h.absolutePos(BlockPos.ZERO)).inflate(40);
            for (BossMinion m : h.getLevel().getEntitiesOfClass(BossMinion.class, around)) m.discard();
            h.succeed(); // the island goes with the test's end (afterTest above)
        });
    }

    /** B2b: over nothing (no ground within reach of home) stage 3 still opens no rift. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 160, batch = "leviathan_rift_ring_void")
    public static void noGroundOpensNoRifts(GameTestHelper h) {
        NebulaLeviathan boss = leviathan(h, new Vec3(8.5, 40, 8.5), 0); // 39 above the test floor
        BossClock clock = BossClock.of(h, boss);
        AiRuleTests.idle(boss);
        clock.at(5, () -> {
            h.assertTrue(boss.riftRing().isEmpty(), "no ground: no ring");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        clock.at(10, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3 has begun");
            CoreTests.eq(h, List.of(), boss.riftSpots(), "no rifts");
            boss.discard();
            h.succeed();
        });
    }

    @AfterBatch(batch = "leviathan_rift_ring")
    public static void unforceRiftRing(ServerLevel level) {
        unforce(level);
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method riftRing()`.

- [ ] **Step 3: The ring**

In `stars/NebulaLeviathan.java`, after the constant

```java
    public static final float RIFT_DAMAGE = 6;
```

add

```java
    /**
     * B2b: the rifts' ring where no rim breaks ({@link #riftRing}): each on the ground top nearest {@link #RIFT_RING} blocks
     * out, tried from {@link #RIFT_RING_MIN} to {@link #RIFT_RING_MAX}, reached over ground level with home's within
     * {@link #RIFT_RING_STEP} all the way out.
     */
    public static final int RIFT_RING = 17, RIFT_RING_MIN = 14, RIFT_RING_MAX = 20, RIFT_RING_STEP = 1;
    /** The radii a ring spot is tried at, nearest {@link #RIFT_RING} first. */
    private static final int[] RIFT_RING_ORDER = {17, 16, 18, 15, 19, 14, 20};
```

After the method `rimColumns()` add

```java
    /**
     * Where no rim breaks (B2b, decision A2: a flat arena, the Trial's colosseum, any ground without a void edge within
     * reach): {@link #RIFTS_MAX} spots on the ground round home, one at the middle of each stretch of the rim
     * ({@link #setRifts} picks one per stretch), each the ground top nearest {@link #RIFT_RING} blocks out
     * ({@link #RIFT_RING_ORDER}) that its ray from home reaches over level ground: every column from home out to it within
     * {@link #RIFT_RING_STEP} of home's ground (a gap, a step, a wall or a pillar on the way stops the ray, so the ring
     * stays on the ground home stands on: never another GameTest's floor beyond a gap, never the bench's barrier wall).
     * Empty without ground at home. Public: a GameTest hook.
     */
    public List<BlockPos> riftRing() {
        List<BlockPos> out = new ArrayList<>();
        BlockPos h = home();
        BlockPos homeTop = topAt(h.getX(), h.getZ(), h.getY());
        if (homeTop == null) {
            double y = ZoneGround.groundY(level(), h.getX(), h.getZ(), h.getY(), 16);
            if (Double.isNaN(y)) return out;
            homeTop = BlockPos.containing(h.getX(), y - 0.5, h.getZ());
        }
        int y0 = homeTop.getY();
        for (int k = 0; k < RIFTS_MAX; k++) {
            double a = -Math.PI + (k + 0.5) * 2 * Math.PI / RIFTS_MAX;
            int reach = 0; // how far out the ground stays level along this ray
            for (int r = 1; r <= RIFT_RING_MAX; r++) {
                BlockPos t = topAt(h.getX() + (int) Math.round(Math.cos(a) * r), h.getZ() + (int) Math.round(Math.sin(a) * r), y0);
                if (t == null || Math.abs(t.getY() - y0) > RIFT_RING_STEP) break;
                reach = r;
            }
            for (int r : RIFT_RING_ORDER) {
                if (r > reach) continue;
                out.add(topAt(h.getX() + (int) Math.round(Math.cos(a) * r), h.getZ() + (int) Math.round(Math.sin(a) * r), y0));
                break;
            }
        }
        return out;
    }
```

In `breakRim`, replace

```java
        List<BlockPos> cols = rimColumns();
        if (cols.isEmpty()) return;
        hint("island_edge");
```

with

```java
        List<BlockPos> cols = rimColumns();
        if (cols.isEmpty()) {
            // No void edge within reach (a flat arena, the Trial's colosseum): the rifts open on a ring of the ground (B2b).
            List<BlockPos> ring = riftRing();
            if (ring.isEmpty()) return; // no ground at home either: nothing happens, as before
            hint("nebula_rifts"); // nothing breaks away here: the rifts open in the floor (coordinator answer 2)
            setRifts(ring);
            return;
        }
        hint("island_edge");
```

and in its javadoc replace

```java
     * rifts ({@link #startRifts}). On ground with no void edge nothing happens.
```

with

```java
     * rifts ({@link #startRifts}). On ground with no void edge they open on a ring of that ground instead
     * ({@link #riftRing}, B2b); with no ground at home nothing happens.
```

(`ArrayList`, `ZoneGround`, `topAt` and `setRifts` are already there: `rimColumns` uses them.)

In `datagen/LangGen.java`, in `nebulaLeviathan()`, after the line `add("message.celestialascent.hint.island_edge", "The island's edge breaks away: stay off the rim!");` add:

```java
        add("message.celestialascent.hint.nebula_rifts", "Nebula rifts tear open in the floor: keep out of them!"); // B2b: the ring
```

In `datagen/LangGenDe.java`, in `nebulaLeviathan()`, after the line `de("message.celestialascent.hint.island_edge", "Der Inselrand bricht weg: bleib vom Rand fern!");` add:

```java
        de("message.celestialascent.hint.nebula_rifts", "Nebelrisse reißen im Boden auf: bleib ihnen fern!"); // B2b: der Ring
```

Run: `./gradlew runData`. Expected changes besides the sources: the two lang files (one line each).

- [ ] **Step 4: The BALANCE note**

In `docs/bosses2/BALANCE.md`, under "### The arena and the bosses" of the B2b section, replace `(Filled by Tasks 7, 10 to 13.)` with:

```markdown
- **The Nebula Leviathan's ring of rifts (decision A2).** Its stage-3 rim needs a void edge within 26 blocks of home;
  on wider ground (the Trial's 81-block floor) nothing used to happen. Now its rifts open there on a ring of the
  ground: 12 spots (one per stretch of the rim), 17 blocks out (14 to 20 where the ground asks), each reached over
  level ground from home (a gap, a step or a wall on the way stops its ray). Its own hint: "Nebula rifts tear open in
  the floor: keep out of them!". The rifts are the refused rim's: radius 2.5, 6 damage every 20 ticks outside scenes,
  600 ticks renewed while stage 3 lasts (x1.5 from tier IV). On its sanctum, on the bench (its barrier wall stops the
  rays) and on the GameTest grid (the gap to the next test's floor stops them), nothing changes.

(Tasks 10 to 13 add the arena's notes.)
```

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^leviathan_|^boss_ai:leviathanfights|^boss_ultimates:leviathanultimate'`
Expected: every `leviathan_*` test passes, the two new ones included, and the Leviathan's fight and ultimate of `BossAiTests` (stage 3 on the shared GameTest grid, where the ring must find no other test's floor) (`All <k> required tests passed :)`, `<k>` the count; report it).

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 21> required tests passed :)`.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/stars/NebulaLeviathan.java src/main/java/com/celestialascent/test/NebulaLeviathanTests.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/generated/resources docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2b: the Nebula Leviathan opens its rifts on a ring of level ground where no rim breaks, with its own hint

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 4: the dimension, the blocks, the arena

### Task 8: The dimension `celestialascent:trial`, `Travel.TRIAL` and its starry sky

**Files:**
- Modify: `tools/make_dimensions.py` (`trial()`), `core/Travel.java` (`TRIAL`, `starryNight`), `stars/StellarAbilities.java`, `weapons/WeaponAbilities.java`
- Create (generated by the script): `src/main/resources/data/celestialascent/dimension/trial.json`, `dimension_type/trial.json`, `worldgen/biome/trial.json`
- Test: `test/TrialWorldTests.java`

Decisions B and A4 to A6: a void (the flat generator with no layers, no features, no lakes, no structures), a fixed night (`fixed_time` 18000: `setDayTime` and the weather setters do nothing in a non-overworld level), the Fallen Stars' sky (`effects` `celestialascent:fallen_stars`, no client code), `ambient_light` 0.4 (the arena must be readable), a warm biome without precipitation (temperature 0.8: the Tide Titan refuses its water where it would snow) and no spawners; beds and anchors off. The trial counts as a starry night sky for the Stellar set and the Falling Star ability (`Travel.starryNight`). The GameTest server has no mod dimensions (`server.getLevel(Travel.TRIAL)` is null there), so the test reads the generated JSON through the server's resource manager; the real dimension is seen in the dev world (Task 24).

- [ ] **Step 1: Write the failing tests**

Create `test/TrialWorldTests.java` (Tasks 9 and 10 add to it):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.Travel;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Trial's world (B2b decisions A, B, C): its dimension, its blocks, its arena. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialWorldTests {
    private TrialWorldTests() {}

    static final String DIMENSION = "b2b_dimension";

    /** A data file of the mod as the server reads it (the GameTest server has the files, not the dimension). */
    private static JsonObject data(GameTestHelper h, String path) {
        var res = h.getLevel().getServer().getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, path));
        h.assertTrue(res.isPresent(), path + " exists (run tools/make_dimensions.py)");
        try (var reader = res.get().openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Decision B: a void with a fixed night, the Fallen Stars' sky, no weather, no mobs, no structures, a warm biome. */
    @GameTest(template = CoreTests.FLOOR, batch = DIMENSION)
    public static void trialDimensionFiles(GameTestHelper h) {
        JsonObject type = data(h, "dimension_type/trial.json");
        CoreTests.eq(h, 18000L, type.get("fixed_time").getAsLong(), "a fixed night");
        h.assertTrue(type.get("has_skylight").getAsBoolean() && !type.get("has_ceiling").getAsBoolean(), "an open sky");
        CoreTests.eq(h, "celestialascent:fallen_stars", type.get("effects").getAsString(), "the Fallen Stars' sky");
        CoreTests.eq(h, 0.4, type.get("ambient_light").getAsDouble(), "readable without torches");
        CoreTests.eq(h, 0, type.get("min_y").getAsInt(), "min_y");
        CoreTests.eq(h, 256, type.get("height").getAsInt(), "height");
        CoreTests.eq(h, 256, type.get("logical_height").getAsInt(), "logical height");
        h.assertFalse(type.get("natural").getAsBoolean() || type.get("bed_works").getAsBoolean()
                || type.get("respawn_anchor_works").getAsBoolean() || type.get("has_raids").getAsBoolean(), "no beds, anchors or raids");
        CoreTests.eq(h, 0, type.get("monster_spawn_light_level").getAsInt(), "no monster spawn light");
        JsonObject dim = data(h, "dimension/trial.json");
        CoreTests.eq(h, "celestialascent:trial", dim.get("type").getAsString(), "its type");
        JsonObject gen = dim.getAsJsonObject("generator");
        CoreTests.eq(h, "minecraft:flat", gen.get("type").getAsString(), "a flat generator");
        JsonObject settings = gen.getAsJsonObject("settings");
        CoreTests.eq(h, "celestialascent:trial", settings.get("biome").getAsString(), "its biome");
        CoreTests.eq(h, 0, settings.getAsJsonArray("layers").size(), "no layers: a void");
        h.assertFalse(settings.get("lakes").getAsBoolean() || settings.get("features").getAsBoolean(), "no lakes, no features");
        CoreTests.eq(h, 0, settings.getAsJsonArray("structure_overrides").size(), "no structures");
        JsonObject biome = data(h, "worldgen/biome/trial.json");
        h.assertFalse(biome.get("has_precipitation").getAsBoolean(), "no rain or snow");
        h.assertTrue(biome.get("temperature").getAsDouble() >= 0.8, "warm: the Tide Titan's water never snows");
        CoreTests.eq(h, 0.0, biome.get("downfall").getAsDouble(), "no downfall");
        for (var e : biome.getAsJsonObject("spawners").entrySet()) CoreTests.eq(h, 0, e.getValue().getAsJsonArray().size(), "no " + e.getKey() + " spawns");
        JsonArray features = biome.getAsJsonArray("features");
        for (int i = 0; i < features.size(); i++) CoreTests.eq(h, 0, features.get(i).getAsJsonArray().size(), "no features at step " + i);
        h.succeed();
    }

    /** Decision A6: the trial counts as a starry night sky (the Stellar set, the Falling Star); the overworld does not by its key. */
    @GameTest(template = CoreTests.FLOOR, batch = DIMENSION)
    public static void trialSkyIsStarry(GameTestHelper h) {
        CoreTests.eq(h, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "trial"), Travel.TRIAL.location(), "the key");
        h.assertTrue(Travel.starryNight(Travel.TRIAL), "the trial's sky");
        h.assertTrue(Travel.starryNight(Travel.FALLEN_STARS), "the Fallen Stars' sky");
        h.assertFalse(Travel.starryNight(Level.OVERWORLD) || Travel.starryNight(Travel.ABYSS), "the overworld and the Abyss by their keys");
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... variable TRIAL` in `Travel`.

- [ ] **Step 3: `Travel` and the two sky checks**

In `core/Travel.java`, after the field `ABYSS` add:

```java
    /** The Trial's dimension (B2b): a starry void where each run places its own arena (trial.TrialArena). */
    public static final ResourceKey<Level> TRIAL = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "trial"));

    /** Whether a dimension shows the Fallen Stars' starry night sky at all times: the Fallen Stars and the Trial (B2b decision A6). */
    public static boolean starryNight(ResourceKey<Level> dimension) {
        return FALLEN_STARS.equals(dimension) || TRIAL.equals(dimension);
    }
```

In `stars/StellarAbilities.java`, in `underNightSky`, replace

```java
        return level.dimension() == com.celestialascent.core.Travel.FALLEN_STARS
```

with

```java
        return com.celestialascent.core.Travel.starryNight(level.dimension())
```

In `weapons/WeaponAbilities.java`, in `starrySky`, replace

```java
        return level.dimension() == Travel.FALLEN_STARS || Stars.nightSky(level);
```

with

```java
        return Travel.starryNight(level.dimension()) || Stars.nightSky(level);
```

- [ ] **Step 4: The dimension's files**

In `tools/make_dimensions.py`, after the function `abyss()` add:

```python
def trial():
    """B2b: the Trial's dimension, a starry void. A flat generator without layers (no terrain), features, lakes or
    structures; a fixed night (fixed_time: setDayTime and the weather do nothing in a non-overworld level); the Fallen
    Stars' sky through its effects (no client code); light enough to read the arena; a warm biome without precipitation
    (the Tide Titan's water never snows) and no spawners. Each run places its own arena there (trial/TrialArena)."""
    dump(os.path.join(ROOT, NS, 'dimension_type', 'trial.json'), {
        'ultrawarm': False, 'natural': False, 'coordinate_scale': 1.0, 'has_skylight': True, 'has_ceiling': False,
        'ambient_light': 0.4, 'fixed_time': 18000, 'monster_spawn_light_level': 0, 'monster_spawn_block_light_limit': 0,
        'piglin_safe': False, 'bed_works': False, 'respawn_anchor_works': False, 'has_raids': False,
        'logical_height': 256, 'min_y': 0, 'height': 256, 'infiniburn': '#minecraft:infiniburn_end',
        'effects': ns('fallen_stars')})
    dump(os.path.join(ROOT, NS, 'dimension', 'trial.json'), {
        'type': ns('trial'),
        'generator': {'type': 'minecraft:flat', 'settings': {
            'biome': ns('trial'), 'layers': [], 'lakes': False, 'features': False, 'structure_overrides': []}}})
    dump(os.path.join(ROOT, NS, 'worldgen', 'biome', 'trial.json'), {
        'has_precipitation': False, 'temperature': 0.8, 'downfall': 0.0,
        'effects': {'sky_color': 0x05030F, 'fog_color': 0x140E2E, 'water_color': 0x3F2A8C, 'water_fog_color': 0x1A1040,
                    'particle': {'options': {'type': 'minecraft:end_rod'}, 'probability': 0.0015}},
        'spawners': {k: [] for k in ('monster', 'creature', 'ambient', 'axolotls', 'underground_water_creature',
                                     'water_creature', 'water_ambient', 'misc')},
        'spawn_costs': {}, 'carvers': {}, 'features': [[] for _ in range(11)]})
```

and in the `__main__` block, after `abyss()`, add `trial()`.

Run:

```bash
(cd tools && python make_dimensions.py)
git status --short
```
Expected: `dimensions written`; `git status` shows the three new `trial.json` files and no change to the Fallen Stars' or the Abyss's files (the script is deterministic). If one of those shows as changed (only its line endings can differ), `git restore` it (your own uncommitted change) and commit only the three new files.

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_dimension:'`
Expected: `All 2 required tests passed :)`.

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 23> required tests passed :)`.

- [ ] **Step 7: Commit**

```bash
git add tools/make_dimensions.py src/main/resources/data/celestialascent/dimension/trial.json src/main/resources/data/celestialascent/dimension_type/trial.json src/main/resources/data/celestialascent/worldgen/biome/trial.json src/main/java/com/celestialascent/core/Travel.java src/main/java/com/celestialascent/stars/StellarAbilities.java src/main/java/com/celestialascent/weapons/WeaponAbilities.java src/main/java/com/celestialascent/test/TrialWorldTests.java
git commit -F - <<'EOF'
B2b: the Trial's dimension (a starry void, fixed night, warm, no mobs), Travel.TRIAL, its starry sky

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 9: The Trial's blocks and the Trial Star

**Files:**
- Create: `trial/TrialItems.java`, `trial/TrialAltarBlock.java`, `trial/ReturnBeaconBlock.java`, `tools/art/gen_trial.py`, `src/main/resources/assets/celestialascent/models/block/{trial_stone,trial_bricks,trial_lamp,return_beacon,trial_altar}.json`
- Create (generated by the art script): `textures/block/{trial_stone,trial_bricks,trial_lamp,return_beacon_base,return_beacon_crystal,trial_altar_side,trial_altar_top}.png`, `textures/item/trial_star.png`
- Modify: `CelestialAscent.java` (`TrialItems.init()`), `datagen/BlockTagGen.java`, `datagen/RecipeGen.java`, `datagen/LangGen.java`, `datagen/LangGenDe.java`, `test/EmcTests.java` (`NO_EMC`; `minecraft:lodestone` in `VANILLA`)
- Generated: blockstates, item models, loot tables, the block tags, the recipe and its advancement, the EMC data, the lang files
- Test: `test/TrialWorldTests.java` (three tests added)

Decision C's blocks and decision F's star: the arena's `trial_stone` (the floor's top: in `#celestialascent:arena_natural_ground`, decision A1, so the Frost Titan freezes it and the Magma Titan cracks it; starstone stays out), `trial_bricks`, `trial_lamp` (light 15), the `return_beacon` (in `arena_protected`, an interaction block: its use comes in Task 17), and the `trial_altar` (facing, obsidian-like 50 / 1200, pickaxe, diamond tool, `arena_protected`, recipe `S O S / O L O / S O S` of 4 Ascension Seals, 4 obsidian and a lodestone; its menu comes in Task 20; here it already knows where a player comes back to it, `standBeside`). The arena blocks drop themselves, are not obtainable in survival (players cannot break blocks in the trial, decision D9) and have no EMC (`NO_EMC`, as `ascension_trophy`); they are breakable (hardness 2), since `ArenaEdits.set` refuses unbreakable blocks and the bosses must edit the floor. The Trial Star: rarity EPIC, fire-resistant (as the Void Heart it outranks: a once-per-rush-and-tier reward), a flat sprite, EMC 500,000,000 (twice the Void Heart's 250,000,000; coordinator answer 1).

- [ ] **Step 1: Write the failing tests**

Add to `test/TrialWorldTests.java` the imports

```java
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.compat.Emc;
import com.celestialascent.stars.Stars;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import java.util.List;
```

a constant `static final String ITEMS = "b2b_items";` and these tests:

```java
    /** Decisions A1 and C: the floor's top is natural ground (starstone is not); beacon and altar are never edited; the lamp lights. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trialBlocksInTheirTags(GameTestHelper h) {
        h.assertTrue(TrialItems.TRIAL_STONE.get().defaultBlockState().is(ArenaEdits.NATURAL_GROUND), "trial stone is natural ground");
        h.assertFalse(Stars.STARSTONE.get().defaultBlockState().is(ArenaEdits.NATURAL_GROUND), "starstone stays out");
        h.assertFalse(TrialItems.TRIAL_BRICKS.get().defaultBlockState().is(ArenaEdits.NATURAL_GROUND), "the bricks are no ground");
        h.assertTrue(TrialItems.RETURN_BEACON.get().defaultBlockState().is(ArenaEdits.PROTECTED), "no boss edits the beacon");
        h.assertTrue(TrialItems.TRIAL_ALTAR.get().defaultBlockState().is(ArenaEdits.PROTECTED), "no boss edits the altar");
        h.assertFalse(TrialItems.TRIAL_STONE.get().defaultBlockState().is(BlockTags.ENDERMAN_HOLDABLE), "no enderman carries the floor away");
        CoreTests.eq(h, 15, TrialItems.TRIAL_LAMP.get().defaultBlockState().getLightEmission(), "the lamp's light");
        h.assertTrue(TrialItems.TRIAL_ALTAR.get().defaultBlockState().requiresCorrectToolForDrops(), "the altar wants its tool");
        h.assertTrue(TrialItems.TRIAL_ALTAR.get().defaultBlockState().is(BlockTags.NEEDS_DIAMOND_TOOL), "a diamond pickaxe, as obsidian");
        BlockPos at = h.absolutePos(new BlockPos(8, 2, 8));
        for (Block b : List.of(TrialItems.TRIAL_STONE.get(), TrialItems.TRIAL_BRICKS.get(), TrialItems.TRIAL_LAMP.get(),
                TrialItems.RETURN_BEACON.get(), TrialItems.TRIAL_ALTAR.get())) {
            List<ItemStack> drops = Block.getDrops(b.defaultBlockState(), h.getLevel(), at, null);
            h.assertTrue(drops.size() == 1 && drops.get(0).is(b.asItem()), b + " drops itself");
            h.assertTrue(b.defaultBlockState().getDestroySpeed(h.getLevel(), at) >= 0, b + " is breakable: ArenaEdits refuses unbreakable blocks");
        }
        h.succeed();
    }

    /** Decision F: the Trial Star is epic, worth more than the Void Heart; the altar's recipe (decision G). */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trialStarAndAltarRecipe(GameTestHelper h) {
        CoreTests.eq(h, Rarity.EPIC, new ItemStack(TrialItems.TRIAL_STAR.get()).getRarity(), "an epic star");
        h.assertTrue(new ItemStack(TrialItems.TRIAL_STAR.get()).has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT), "fire-resistant, as the Void Heart");
        CoreTests.eq(h, 500_000_000L, Emc.VALUES.get(TrialItems.TRIAL_STAR), "its EMC");
        h.assertTrue(Emc.VALUES.get(TrialItems.TRIAL_STAR) > Emc.VALUES.get(Abyss.VOID_HEART), "above the Void Heart's");
        var recipe = h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "trial_altar"));
        h.assertTrue(recipe.isPresent() && recipe.get().value() instanceof ShapedRecipe, "a shaped recipe trial_altar");
        ShapedRecipe r = (ShapedRecipe) recipe.get().value();
        h.assertTrue(r.getResultItem(h.getLevel().registryAccess()).is(TrialItems.TRIAL_ALTAR.asItem()), "it makes the altar");
        var in = r.getIngredients();
        CoreTests.eq(h, 9, in.size(), "three by three");
        for (int i : new int[]{0, 2, 6, 8}) h.assertTrue(in.get(i).test(new ItemStack(AscensionItems.SEAL.get())), "a seal in corner " + i);
        for (int i : new int[]{1, 3, 5, 7}) h.assertTrue(in.get(i).test(new ItemStack(Items.OBSIDIAN)), "obsidian at " + i);
        h.assertTrue(in.get(4).test(new ItemStack(Items.LODESTONE)), "a lodestone in the middle");
        h.succeed();
    }

    /** Where a player comes back to the altar: in front of it if free, else beside it, else on top. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void standBesideTheAltar(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 8), abs = h.absolutePos(rel);
        h.setBlock(rel, TrialItems.TRIAL_ALTAR.get().defaultBlockState().setValue(TrialAltarBlock.FACING, Direction.NORTH));
        CoreTests.eq(h, Vec3.atBottomCenterOf(abs.north()), TrialAltarBlock.standBeside(h.getLevel(), abs), "in front of it (north)");
        h.setBlock(rel.north(), Blocks.STONE);
        CoreTests.eq(h, Vec3.atBottomCenterOf(abs.east()), TrialAltarBlock.standBeside(h.getLevel(), abs), "its front blocked: to its side (east)");
        for (Direction d : List.of(Direction.EAST, Direction.WEST, Direction.SOUTH)) h.setBlock(rel.relative(d), Blocks.STONE);
        CoreTests.eq(h, Vec3.atBottomCenterOf(abs.above()), TrialAltarBlock.standBeside(h.getLevel(), abs), "boxed in: on top");
        for (Direction d : Direction.Plane.HORIZONTAL) h.setBlock(rel.relative(d), Blocks.AIR);
        h.setBlock(rel, Blocks.AIR);
        h.succeed();
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `package com.celestialascent.trial` has no `TrialItems`.

- [ ] **Step 3: The blocks and the registrations**

Create `trial/ReturnBeaconBlock.java`:

```java
package com.celestialascent.trial;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Return Beacon at the arena's edge (B2b spec §3, decision D14): a dark stone foot and column with a crystal. Its
 * use (give up the trial: two uses; after a win: one) comes with the run's rules (TrialFlow.beacon).
 */
public class ReturnBeaconBlock extends Block {
    public static final MapCodec<ReturnBeaconBlock> CODEC = simpleCodec(ReturnBeaconBlock::new);
    /** The foot (3 pixels), the column, the crystal on top (models/block/return_beacon.json). */
    static final VoxelShape SHAPE = Shapes.or(Shapes.box(3 / 16.0, 0, 3 / 16.0, 13 / 16.0, 3 / 16.0, 13 / 16.0),
            Shapes.box(5 / 16.0, 3 / 16.0, 5 / 16.0, 11 / 16.0, 12 / 16.0, 11 / 16.0),
            Shapes.box(6 / 16.0, 12 / 16.0, 6 / 16.0, 10 / 16.0, 1, 10 / 16.0));

    public ReturnBeaconBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }
}
```

Create `trial/TrialAltarBlock.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.core.FacingBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * The Trial Altar (B2b spec §3, decision G): it opens the Trial's menu (TrialAltarMenu); a run is keyed by its position
 * (one run per altar), and its players come back to it ({@link #standBeside}). No block entity.
 */
public class TrialAltarBlock extends FacingBlock {
    /** The base, the body and the top slab (models/block/trial_altar.json). */
    static final VoxelShape SHAPE = Shapes.or(Shapes.box(0, 0, 0, 1, 4 / 16.0, 1),
            Shapes.box(2 / 16.0, 4 / 16.0, 2 / 16.0, 14 / 16.0, 10 / 16.0, 14 / 16.0),
            Shapes.box(1 / 16.0, 10 / 16.0, 1 / 16.0, 15 / 16.0, 12 / 16.0, 15 / 16.0));

    public TrialAltarBlock(Properties props) {
        super(props, SHAPE);
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(TrialAltarBlock::new);
    }

    /**
     * Where a player comes back to the altar at {@code altar} (a return, a respawn after a death in the trial): in front of
     * it, else to its right, its left or behind it, where two blocks are free over something to stand on; else on top.
     */
    public static Vec3 standBeside(ServerLevel level, BlockPos altar) {
        BlockState s = level.getBlockState(altar);
        Direction front = s.hasProperty(FACING) ? s.getValue(FACING) : Direction.NORTH;
        for (Direction d : List.of(front, front.getClockWise(), front.getCounterClockWise(), front.getOpposite())) {
            BlockPos spot = altar.relative(d);
            if (free(level, spot) && free(level, spot.above()) && !free(level, spot.below())) return Vec3.atBottomCenterOf(spot);
        }
        return Vec3.atBottomCenterOf(altar.above());
    }

    private static boolean free(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }
}
```

Create `trial/TrialItems.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.compat.Emc;
import com.celestialascent.core.Content;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/** The Trial's blocks and items (B2b decisions C, F, G). */
public final class TrialItems {
    private TrialItems() {}

    /** The arena's blocks: breakable (the bosses edit the floor; ArenaEdits refuses unbreakable blocks), never broken by players there (decision D9). */
    private static BlockBehaviour.Properties arena(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(2.0f, 1200f).sound(SoundType.DEEPSLATE_BRICKS);
    }

    /** The arena floor's top (decision A1): natural ground, so the Frost Titan freezes it and the Magma Titan cracks it. */
    public static final DeferredBlock<Block> TRIAL_STONE = Content.block("trial_stone", () -> new Block(arena(MapColor.COLOR_BLUE)));
    public static final DeferredBlock<Block> TRIAL_BRICKS = Content.block("trial_bricks", () -> new Block(arena(MapColor.COLOR_BLUE)));
    public static final DeferredBlock<Block> TRIAL_LAMP = Content.block("trial_lamp", () -> new Block(arena(MapColor.GOLD).lightLevel(s -> 15)));
    /** The arena's way out (decision D14). */
    public static final DeferredBlock<ReturnBeaconBlock> RETURN_BEACON = Content.block("return_beacon",
            () -> new ReturnBeaconBlock(arena(MapColor.COLOR_LIGHT_BLUE).lightLevel(s -> 10).noOcclusion()));
    /** The Trial Altar (decision G): obsidian-like, a diamond pickaxe. */
    public static final DeferredBlock<TrialAltarBlock> TRIAL_ALTAR = Content.block("trial_altar",
            () -> new TrialAltarBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(50f, 1200f)
                    .requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion()),
            new Item.Properties().rarity(Rarity.RARE));
    /** The Trial Star (decision F): the rare material Evolution 2.0's highest stage needs; a first win per rush and tier pays one. */
    public static final DeferredItem<Item> TRIAL_STAR = Content.item("trial_star", () -> new Item(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));

    static {
        Emc.set(TRIAL_STAR, 500_000_000L); // a reward's fixed value, above the Void Heart's (250,000,000)
    }

    /** Loads the class (its registrations): from the mod's constructor. */
    public static void init() {}
}
```

In `CelestialAscent.java`, after `com.celestialascent.boss.ascension.AscensionItems.init();` add:

```java
        com.celestialascent.trial.TrialItems.init();
```

- [ ] **Step 4: The models**

Create `src/main/resources/assets/celestialascent/models/block/trial_stone.json` (UTF-8, LF):

```json
{
  "parent": "minecraft:block/cube_all",
  "textures": {
    "all": "celestialascent:block/trial_stone"
  }
}
```

Create `trial_bricks.json` and `trial_lamp.json` the same, with `"all": "celestialascent:block/trial_bricks"` and `"all": "celestialascent:block/trial_lamp"`.

Create `return_beacon.json`:

```json
{
  "parent": "minecraft:block/block",
  "ambientocclusion": false,
  "textures": {
    "particle": "celestialascent:block/return_beacon_base",
    "base": "celestialascent:block/return_beacon_base",
    "crystal": "celestialascent:block/return_beacon_crystal"
  },
  "elements": [
    {
      "from": [3, 0, 3], "to": [13, 3, 13],
      "faces": {
        "down":  {"uv": [3, 3, 13, 13], "texture": "#base", "cullface": "down"},
        "up":    {"uv": [3, 3, 13, 13], "texture": "#base"},
        "north": {"uv": [3, 13, 13, 16], "texture": "#base"},
        "south": {"uv": [3, 13, 13, 16], "texture": "#base"},
        "west":  {"uv": [3, 13, 13, 16], "texture": "#base"},
        "east":  {"uv": [3, 13, 13, 16], "texture": "#base"}
      }
    },
    {
      "from": [5, 3, 5], "to": [11, 12, 11],
      "faces": {
        "north": {"uv": [5, 4, 11, 13], "texture": "#base"},
        "south": {"uv": [5, 4, 11, 13], "texture": "#base"},
        "west":  {"uv": [5, 4, 11, 13], "texture": "#base"},
        "east":  {"uv": [5, 4, 11, 13], "texture": "#base"}
      }
    },
    {
      "from": [6, 12, 6], "to": [10, 16, 10],
      "faces": {
        "up":    {"uv": [6, 6, 10, 10], "texture": "#crystal"},
        "north": {"uv": [6, 0, 10, 4], "texture": "#crystal"},
        "south": {"uv": [6, 0, 10, 4], "texture": "#crystal"},
        "west":  {"uv": [6, 0, 10, 4], "texture": "#crystal"},
        "east":  {"uv": [6, 0, 10, 4], "texture": "#crystal"}
      }
    }
  ]
}
```

Create `trial_altar.json`:

```json
{
  "parent": "minecraft:block/block",
  "textures": {
    "particle": "celestialascent:block/trial_altar_side",
    "side": "celestialascent:block/trial_altar_side",
    "top": "celestialascent:block/trial_altar_top",
    "bottom": "celestialascent:block/trial_bricks"
  },
  "elements": [
    {
      "from": [0, 0, 0], "to": [16, 4, 16],
      "faces": {
        "down":  {"uv": [0, 0, 16, 16], "texture": "#bottom", "cullface": "down"},
        "up":    {"uv": [0, 0, 16, 16], "texture": "#bottom"},
        "north": {"uv": [0, 12, 16, 16], "texture": "#side", "cullface": "north"},
        "south": {"uv": [0, 12, 16, 16], "texture": "#side", "cullface": "south"},
        "west":  {"uv": [0, 12, 16, 16], "texture": "#side", "cullface": "west"},
        "east":  {"uv": [0, 12, 16, 16], "texture": "#side", "cullface": "east"}
      }
    },
    {
      "from": [2, 4, 2], "to": [14, 10, 14],
      "faces": {
        "north": {"uv": [2, 4, 14, 10], "texture": "#side"},
        "south": {"uv": [2, 4, 14, 10], "texture": "#side"},
        "west":  {"uv": [2, 4, 14, 10], "texture": "#side"},
        "east":  {"uv": [2, 4, 14, 10], "texture": "#side"}
      }
    },
    {
      "from": [1, 10, 1], "to": [15, 12, 15],
      "faces": {
        "down":  {"uv": [1, 1, 15, 15], "texture": "#bottom"},
        "up":    {"uv": [1, 1, 15, 15], "texture": "#top"},
        "north": {"uv": [1, 0, 15, 2], "texture": "#side"},
        "south": {"uv": [1, 0, 15, 2], "texture": "#side"},
        "west":  {"uv": [1, 0, 15, 2], "texture": "#side"},
        "east":  {"uv": [1, 0, 15, 2], "texture": "#side"}
      }
    }
  ]
}
```

(`BlockStateGen` gives the altar, a `FacingBlock`, a horizontal blockstate and the other four a simple one with these models; `ItemModelGen` gives each block item its block model and the star a flat sprite, as for every block and item of `Content`.)

- [ ] **Step 5: The textures**

Create `tools/art/gen_trial.py`:

```python
"""B2b: the Trial's textures (deterministic).

Writes (under the mod's assets):
  textures/block/trial_stone.png           the arena floor's top: polished night-blue stone, a faint tile seam, three star flecks
  textures/block/trial_bricks.png          the arena's bricks: four courses of night-blue bricks in dark mortar, two gold specks
  textures/block/trial_lamp.png            a lamp of pale gold starlight in a brick frame, a four-point star in its middle
  textures/block/return_beacon_base.png    the beacon's foot and column: dark fluted stone with a gold band
  textures/block/return_beacon_crystal.png its crystal: pale cyan facets, white at the top
  textures/block/trial_altar_side.png      the altar's sides: obsidian-dark stone with a gold seal socket in the middle
  textures/block/trial_altar_top.png       its top: a gold compass rose (four long points, four short) on dark stone, a seal in each corner
  textures/item/trial_star.png             the Trial Star: an eight-point star of white gold round a violet core, two glints
Run from tools/art: python gen_trial.py
"""
import math

from common import N4, Canvas, light_dot, mix, outline, tile_noise

NIGHT = ['#0b1026', '#141c3e', '#1c2752', '#253366', '#30407c', '#3d4f92', '#5266aa']   # dark .. light
GOLD = ['#5a3c0c', '#8a6216', '#b88a24', '#e0b23a', '#f6d674', '#fff2c0']
OBSIDIAN = ['#07050d', '#110c1c', '#1b142b', '#271e3c', '#352a51']
CYAN = ['#1d4f66', '#2f7f9e', '#58b8d8', '#9fe6f6', '#e6fbff']
VIOLET = ['#2a0f52', '#5b2aa8', '#9a5cff', '#c79bff']
MORTAR = '#070a18'


def trial_stone():
    """Polished night-blue stone: a calm noise between three tones (the floor must read as a floor under a boss), a
    darker seam along the top and left edge (it tiles into 16-pixel flags), its lit bevel inside it, three star flecks."""
    cv = Canvas()
    n = tile_noise(16, 16, 4, seed=31, octaves=2)
    for y in range(16):
        for x in range(16):
            v = n[y, x]
            cv.put(x, y, NIGHT[4] if v > 0.68 else NIGHT[3] if v > 0.32 else NIGHT[2])
    for i in range(16):
        cv.put(i, 0, NIGHT[1])
        cv.put(0, i, NIGHT[1])
    for i in range(1, 16):
        cv.put(i, 1, NIGHT[5] if i % 5 else NIGHT[4])
        cv.put(1, i, NIGHT[5] if i % 5 else NIGHT[4])
    for (x, y), col in {(5, 6): '#fff4c4', (11, 10): '#d8e6ff', (8, 13): '#a8c4f4'}.items():
        cv.put(x, y, col)
    return cv


def trial_bricks():
    """Four courses of bricks, 8 wide and offset by half a brick each course, in dark mortar; each brick lit on its top
    and left, shaded on its bottom and right, its face a little noisy; two gold specks."""
    cv = Canvas(fill=MORTAR)
    n = tile_noise(16, 16, 8, seed=47)
    for course in range(4):
        y0 = course * 4
        off = 4 if course % 2 else 0
        for b in range(3):
            x0 = b * 8 - off
            for y in range(y0, y0 + 3):
                for xx in range(x0, x0 + 7):
                    x = xx % 16
                    if y == y0 or xx == x0:
                        col = NIGHT[4]
                    elif y == y0 + 2 or xx == x0 + 6:
                        col = NIGHT[1]
                    else:
                        col = NIGHT[3] if n[y, x] > 0.5 else NIGHT[2]
                    cv.put(x, y, col)
    cv.put(3, 1, GOLD[4])
    cv.put(12, 9, GOLD[3])
    return cv


def trial_lamp():
    """A brick-dark frame two pixels wide round a 12-pixel panel of starlight: white at the middle, gold at the edge (a
    radial ramp), a small four-point star in its middle."""
    cv = Canvas(fill=NIGHT[2])
    for i in range(16):
        cv.put(i, 0, NIGHT[4])
        cv.put(0, i, NIGHT[4])
        cv.put(i, 15, NIGHT[1])
        cv.put(15, i, NIGHT[1])
    glow = ['#fffdf2', '#fff2c0', '#f6d674', '#e0b23a']
    for y in range(2, 14):
        for x in range(2, 14):
            d = math.hypot(x - 7.5, y - 7.5) / 8.5
            cv.put(x, y, glow[min(3, int(d * 4))])
    for (x, y) in ((7, 5), (7, 6), (7, 9), (7, 10), (5, 7), (6, 7), (9, 7), (10, 7), (8, 5), (8, 6), (8, 9), (8, 10),
                   (5, 8), (6, 8), (9, 8), (10, 8)):
        cv.put(x, y, '#ffffff')
    return cv


def return_beacon_base():
    """Dark fluted stone (the foot's top and sides, the column's sides): vertical flutes every 3 pixels, lit on their
    left; a gold band across rows 6 and 7 (lit above, shaded below)."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            k = x % 3
            cv.put(x, y, NIGHT[3] if k == 0 else NIGHT[2] if k == 1 else NIGHT[1])
    for x in range(16):
        cv.put(x, 6, GOLD[4] if x % 4 else GOLD[5])
        cv.put(x, 7, GOLD[2])
        cv.put(x, 8, NIGHT[0])
    return cv


def return_beacon_crystal():
    """A crystal's facets in pale cyan: diagonal bands lit from the upper left, white along the top rows (it glows)."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            band = (x + y) // 3
            col = CYAN[4] if y < 2 else CYAN[3] if band % 3 == 0 else CYAN[2] if band % 3 == 1 else CYAN[1]
            cv.put(x, y, col)
    return cv


def trial_altar_side():
    """Obsidian-dark stone with a little noise, and in its middle a gold socket: a ring (lit upper left) round a seal's
    gold disc, where the four seals of its recipe sit."""
    cv = Canvas()
    n = tile_noise(16, 16, 4, seed=59, octaves=2)
    for y in range(16):
        for x in range(16):
            v = n[y, x]
            cv.put(x, y, OBSIDIAN[3] if v > 0.7 else OBSIDIAN[2] if v > 0.35 else OBSIDIAN[1])
    c = 7.5
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - c, y - c)
            lit = light_dot(x - c, y - c)
            if 3.0 < r <= 4.0:
                cv.put(x, y, GOLD[4] if lit > 0.2 else GOLD[1])
            elif r <= 3.0:
                cv.put(x, y, GOLD[3] if lit > -0.3 else GOLD[2])
    cv.put(7, 6, GOLD[5])
    return cv


def trial_altar_top():
    """Dark stone with a gold compass rose (a lodestone's: four long points to the edges, four short diagonal ones) round a
    violet centre, and a small seal in each corner."""
    cv = Canvas()
    n = tile_noise(16, 16, 4, seed=61)
    for y in range(16):
        for x in range(16):
            cv.put(x, y, OBSIDIAN[2] if n[y, x] > 0.5 else OBSIDIAN[1])
    for i in range(1, 7):
        w = 1 if i > 3 else 2
        for j in range(-w + 1, w):
            for (x, y) in ((7 + j, 7 - i), (8 + j, 8 + i), (7 - i, 8 + j), (8 + i, 7 + j)):
                cv.put(x, y, GOLD[4] if (x + y) % 2 else GOLD[3])
    for i in range(1, 4):
        for (x, y) in ((7 - i, 7 - i), (8 + i, 7 - i), (7 - i, 8 + i), (8 + i, 8 + i)):
            cv.put(x, y, GOLD[2])
    for (x, y) in ((7, 7), (8, 7), (7, 8), (8, 8)):
        cv.put(x, y, VIOLET[2])
    for (x0, y0) in ((1, 1), (13, 1), (1, 13), (13, 13)):
        for dx in range(2):
            for dy in range(2):
                cv.put(x0 + dx, y0 + dy, GOLD[4] if dx == dy == 0 else GOLD[2])
    return cv


# The star: four long points and four short ones, lit from the upper left (A ridges and centre, B lit, C half-lit, D shade).
STAR = [
    "......A.......",
    "......A.......",
    "..B..BAD..C...",
    "...BBBADCC....",
    "....BBACC.....",
    "AAAAAAVCCCCCCC",
    "....DDVVDD....",
    "...DDCCDDD....",
    "..D..CCD..D...",
    "......C.......",
    "......C.......",
]
STAR_TONES = {'A': '#ffffff', 'B': '#fff4c4', 'C': '#f6d674', 'D': '#b88a24', 'V': VIOLET[2]}


def trial_star():
    """The Trial Star: an eight-point star of white gold (long points to four sides, short diagonal ones) round a violet
    core, a dark violet outline, and two white glints beside it."""
    cv = Canvas()
    for j, row in enumerate(STAR):
        for i, ch in enumerate(row):
            if ch != '.':
                cv.put(i + 1, j + 2, STAR_TONES[ch])
    cv.put(7, 7, VIOLET[3])
    outline(cv, VIOLET[1], VIOLET[0])
    for (x, y) in ((13, 2), (2, 13)):
        cv.put(x, y, '#ffffff')
        for dx, dy in N4:
            cv.put(x + dx, y + dy, mix('#ffffff', VIOLET[3], 0.5))
    return cv


if __name__ == '__main__':
    trial_stone().save('textures/block/trial_stone.png')
    trial_bricks().save('textures/block/trial_bricks.png')
    trial_lamp().save('textures/block/trial_lamp.png')
    return_beacon_base().save('textures/block/return_beacon_base.png')
    return_beacon_crystal().save('textures/block/return_beacon_crystal.png')
    trial_altar_side().save('textures/block/trial_altar_side.png')
    trial_altar_top().save('textures/block/trial_altar_top.png')
    trial_star().save('textures/item/trial_star.png')
    print('wrote the Trial textures')
```

Run: `(cd tools/art && python gen_trial.py)`
Expected: `wrote the Trial textures`; the eight PNGs exist. Look at each one with the Read tool (they are 16x16; read them enlarged in a contact sheet if your tool shows them small: `python -c "from common import contact_sheet; ..."` is optional). The floor must read as calm stone (no busy noise), the lamp as light, the star as a star.

- [ ] **Step 6: Tags, recipe, texts, EMC**

In `datagen/BlockTagGen.java`, after the B2a trophy's line (`tag(BlockTags.MINEABLE_WITH_PICKAXE).add(com.celestialascent.boss.ascension.AscensionItems.TROPHY.get());`) add:

```java
        // B2b: the Trial's blocks break fastest with a pickaxe; the altar wants a diamond one, as obsidian.
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(com.celestialascent.trial.TrialItems.TRIAL_ALTAR.get(), com.celestialascent.trial.TrialItems.TRIAL_STONE.get(),
                com.celestialascent.trial.TrialItems.TRIAL_BRICKS.get(), com.celestialascent.trial.TrialItems.TRIAL_LAMP.get(),
                com.celestialascent.trial.TrialItems.RETURN_BEACON.get());
        tag(BlockTags.NEEDS_DIAMOND_TOOL).add(com.celestialascent.trial.TrialItems.TRIAL_ALTAR.get());
```

after `com.celestialascent.boss.SummonAltarBlock.ALL.forEach(a -> arena.add(a.get())); // the Seraph, Leviathan and Herald altars` add:

```java
        arena.add(com.celestialascent.trial.TrialItems.TRIAL_ALTAR.get(), com.celestialascent.trial.TrialItems.RETURN_BEACON.get()); // B2b
```

and after the `NATURAL_GROUND` tag's statement (ending `Blocks.SOUL_SAND, Blocks.SOUL_SOIL, Blocks.END_STONE);`) add:

```java
        // B2b (decision A1): the Trial's floor top is natural ground, so the Frost Titan's freeze and the Magma Titan's cracks act
        // on it there. Starstone stays out (it is the Fallen Stars' building stone).
        tag(com.celestialascent.boss.ArenaEdits.NATURAL_GROUND).add(com.celestialascent.trial.TrialItems.TRIAL_STONE.get());
```

In `datagen/RecipeGen.java`, after the Ascension Seal's recipe add:

```java
        // B2b: the Trial Altar, from four Ascension Seals, four obsidian and a lodestone.
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, com.celestialascent.trial.TrialItems.TRIAL_ALTAR.get())
                .pattern("SOS").pattern("OLO").pattern("SOS")
                .define('S', com.celestialascent.boss.ascension.AscensionItems.SEAL.get()).define('O', Items.OBSIDIAN).define('L', Items.LODESTONE)
                .unlockedBy("has_seal", has(com.celestialascent.boss.ascension.AscensionItems.SEAL.get())).save(out);
```

In `datagen/LangGen.java`, append to `trial()`:

```java
        add("block.celestialascent.trial_stone", "Trial Stone");
        add("block.celestialascent.trial_bricks", "Trial Bricks");
        add("block.celestialascent.trial_lamp", "Trial Lamp");
        add("block.celestialascent.return_beacon", "Return Beacon");
        add("block.celestialascent.trial_altar", "Trial Altar");
        add("item.celestialascent.trial_star", "Trial Star");
```

In `datagen/LangGenDe.java`, append to `trial()`:

```java
        de("block.celestialascent.trial_stone", "Prüfungsstein");
        de("block.celestialascent.trial_bricks", "Prüfungsziegel");
        de("block.celestialascent.trial_lamp", "Prüfungslampe");
        de("block.celestialascent.return_beacon", "Rückkehrfeuer");
        de("block.celestialascent.trial_altar", "Prüfungsaltar");
        de("item.celestialascent.trial_star", "Prüfungsstern");
```

In `test/EmcTests.java`, in `NO_EMC`, replace `"lore_tablet", "ascension_trophy"` with `"lore_tablet", "ascension_trophy", "trial_stone", "trial_bricks", "trial_lamp", "return_beacon"`, and in `VANILLA` (ProjectE's values of the vanilla items our recipes use: `recipes(h)` reads only our own recipes, so the lodestone cannot be resolved from its vanilla recipe), after `Map.entry("minecraft:lightning_rod", 384L),` add:

```java
            Map.entry("minecraft:lodestone", 57_352L), // B2b: the Trial Altar's; 8 chiseled stone bricks (1 each) and a netherite ingot (57,344)
```

Without it `craftingNeverCreatesEmc` reports `recipe celestialascent:trial_altar: an ingredient has no EMC [minecraft:lodestone]` and `celestialascent:trial_altar has no EMC`.

- [ ] **Step 7: Datagen**

Run: `./gradlew runData`, then `git status --short`. Expected, besides this task's sources, models and textures: the blockstates and item models of the five blocks and the star's item model, the five blocks' loot tables, `data/minecraft/tags/block/mineable/pickaxe.json`, `needs_diamond_tool.json`, `data/celestialascent/tags/block/arena_protected.json` and `arena_natural_ground.json`, the recipe `trial_altar.json` and its advancement, the EMC data file, the two lang files.

- [ ] **Step 8: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_items:|craftingnevercreatesemc|emcdataisuptodate'`
Expected: `All 5 required tests passed :)` (the three of `b2b_items` and the two EMC checks).

- [ ] **Step 9: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 26> required tests passed :)`.

- [ ] **Step 10: Commit**

```bash
git add src/main/java/com/celestialascent/trial src/main/java/com/celestialascent/CelestialAscent.java src/main/java/com/celestialascent/datagen/BlockTagGen.java src/main/java/com/celestialascent/datagen/RecipeGen.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/EmcTests.java src/main/java/com/celestialascent/test/TrialWorldTests.java tools/art/gen_trial.py src/main/resources/assets/celestialascent/models/block src/main/resources/assets/celestialascent/textures src/generated/resources
git commit -F - <<'EOF'
B2b: the Trial's blocks (trial stone in natural ground, bricks, lamp, Return Beacon, Trial Altar and its recipe) and the Trial Star

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 10: The colosseum template and `TrialArena`

**Files:**
- Create: `tools/make_trial_arena.py`, `trial/TrialArena.java`
- Create (generated by the script): `src/main/resources/data/celestialascent/structure/trial/colosseum.nbt`
- Modify: `test/TrialTestKit.java` (the far grid, the arena in a test), `docs/bosses2/BALANCE.md` (the arena's note)
- Test: `test/TrialWorldTests.java` (two tests added)

Decision C: one structure template, placed fresh at every run's start after a clear pass (coordinator answer 11: every non-air block and every fluid within radius 40.5 of C, from the floor's top + 1 up to C + 12, set to air without drops; the template then puts the pillars and the beacon back), with only solid blocks written (the void is air). Relative to the arena's centre C (the air block over the floor's middle): a floor disc of radius 42.5, 3 thick, its top Trial Stone (the fight floor to 40.5: 81 across); a ring wall from 40.5 to 42.5, 8 high, Trial Bricks with lamps; on the wall's outer ring, barriers up to C + 56 (56 blocks of clear height; no push or flight throws a player out sideways); 8 cover pillars 3 x 3, 7 high, at radius 24 (outside every boss's 3-to-18-block edit rings, inside its 32-block reach; they save a player from the Sun Herald's supernova); the Return Beacon at C + (0, 0, 36); the arrival pad at C + (0, 0, 30) (players arrive facing north, three abreast, further rows 1.5 apart toward C: 18 rows down to C + (0, 0, 5), a larger roster sharing spots, so no roster puts anyone in the beacon, the wall or a pillar); nothing above the floor within radius 20. Instances sit on a fixed grid (`Grid`): slot i at x = (i mod 32) x 2048, z = (i div 32) x 2048 from the grid's origin, the production origin's C at y 101; tests use far origins in the test overworld (`TrialTestKit.grid(k)`, C at y 151). `place` loads every covered chunk with `level.getChunk`, runs the clear pass and places the template (`StructureTemplate.placeInWorld`, 1.21.1: `(ServerLevelAccessor, BlockPos offset, BlockPos pos, StructurePlaceSettings, RandomSource, int flags)`); `force` force-loads the covered chunks (`setChunkForced`) for the run's life. `sweep` discards every entity in the arena's box (radius 48 round C, from the floor's bottom - 8 to C + 64) that is no player, item or XP orb (decision D10).

- [ ] **Step 1: The template**

Create `tools/make_trial_arena.py`:

```python
"""B2b: the Trial's colosseum (data/celestialascent/structure/trial/colosseum.nbt), placed fresh at every run's start
(trial/TrialArena.place). Decision C, relative to the arena's centre C (the air block over the floor's middle):
  floor    a disc of radius 42.5, three blocks thick under C (the fight floor reaches 40.5: 81 across). Its top is Trial
           Stone (natural ground: the Frost Titan freezes it, the Magma Titan cracks it), the two layers under it Trial
           Bricks. Inlays only outside radius 18 (they are no natural ground): a ring of bricks at radius 20, sixteen lamps
           at radius 34, the arrival pad (3 x 3 bricks) at C + (0, -1, 30)
  wall     radius 40.5 to 42.5, 8 high, Trial Bricks, a lamp every 15 degrees on its inner face, 4 up
  barrier  the wall's outer ring (41.5 to 42.5) of barriers from the wall's top to C + 56: no push or flight throws a
           player out sideways
  pillars  8 cover pillars, 3 x 3, at radius 24, 22.5 degrees off the axes (the arrival pad looks at the middle): 6 bricks
           and a lamp
  beacon   the Return Beacon at C + (0, 0, 36)
Nothing else above the floor: 56 blocks clear. Only solid blocks are written (the void is air); TrialArena.place clears
the space over the floor first (radius 40.5, up to C + 12: coordinator answer 11), so a run's leftovers never stay.
trial/TrialArena's constants match these; the GameTest b2b_arena:colosseumgeometry checks the placed result.
Run from tools: python make_trial_arena.py
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, 'ruins'))
from tpl import Tpl  # noqa: E402
import checks  # noqa: E402

FLOOR_R = 40.5
WALL_R = 42.5
WALL_H = 8
CLEAR = 56
PILLAR_R = 24
PILLARS = 8
PILLAR_H = 7
N = 42                 # C's x and z in the template
CY = 3                 # C's y in the template: the floor is y 0 to 2
W = 2 * N + 1          # 85
H = CY + CLEAR + 1     # 60: the barriers' top at CY + 56
STONE = 'celestialascent:trial_stone'
BRICKS = 'celestialascent:trial_bricks'
LAMP = 'celestialascent:trial_lamp'
BEACON = 'celestialascent:return_beacon'


def pillars():
    """The cover pillars' centres (offsets from C), as TrialArena.pillars() computes them (no value lands on .5)."""
    out = []
    for k in range(PILLARS):
        a = math.radians(22.5 + 45 * k)
        out.append((int(round(PILLAR_R * math.cos(a))), int(round(PILLAR_R * math.sin(a)))))
    return out


def floor_lamps():
    """Sixteen lamps in the floor's top at radius 34, 11.25 degrees off the axes."""
    out = set()
    for k in range(16):
        a = math.radians(22.5 * k + 11.25)
        out.add((int(round(34 * math.cos(a))), int(round(34 * math.sin(a)))))
    return out


def build():
    t = Tpl(W, H, W)
    lamps = floor_lamps()
    for dx in range(-N, N + 1):
        for dz in range(-N, N + 1):
            d = math.hypot(dx, dz)
            if d > WALL_R:
                continue
            x, z = dx + N, dz + N
            t.set(x, 0, z, BRICKS)
            t.set(x, 1, z, BRICKS)
            if d <= FLOOR_R:
                top = STONE
                if (dx, dz) in lamps:
                    top = LAMP
                elif 19.5 < d <= 20.5 or (abs(dx) <= 1 and 29 <= dz <= 31):
                    top = BRICKS
                t.set(x, 2, z, top)
                continue
            t.set(x, 2, z, BRICKS)  # the floor under the wall
            inner = d <= FLOOR_R + 1
            ang = math.degrees(math.atan2(dz, dx)) % 15
            for y in range(CY, CY + WALL_H):
                lamp = inner and y == CY + 3 and (ang < 1.5 or ang > 13.5)
                t.set(x, y, z, LAMP if lamp else BRICKS)
            if d > WALL_R - 1:  # the outer ring: barriers up to C + 56
                for y in range(CY + WALL_H, CY + CLEAR + 1):
                    t.set(x, y, z, 'barrier')
    for (px, pz) in pillars():
        for ox in (-1, 0, 1):
            for oz in (-1, 0, 1):
                for y in range(CY, CY + PILLAR_H - 1):
                    t.set(px + ox + N, y, pz + oz + N, BRICKS)
                t.set(px + ox + N, CY + PILLAR_H - 1, pz + oz + N, LAMP)
    t.set(N, CY, N + 36, BEACON)
    return t


if __name__ == '__main__':
    n = build().write('trial/colosseum')
    checks.run()
    print('wrote structure/trial/colosseum.nbt:', n, 'blocks')
```

Run: `(cd tools && python make_trial_arena.py)`
Expected: `wrote structure/trial/colosseum.nbt: <about 39000> blocks` and no report from `checks.run()` (everything grounded: the barriers stand on the wall, the wall and the pillars on the floor). Run it a second time: `git status --short` shows the `.nbt` unchanged after the second run (the writer is reproducible).

- [ ] **Step 2: Write the failing tests**

In `test/TrialTestKit.java` add the imports `com.celestialascent.trial.TrialArena`, `net.minecraft.core.BlockPos`, `net.minecraft.server.level.ServerLevel`, `net.minecraft.world.entity.ExperienceOrb`, `net.minecraft.world.entity.item.ItemEntity`, `net.minecraft.world.level.block.Block`, `net.minecraft.world.level.block.Blocks`, `net.minecraft.world.level.block.state.BlockState`, and add:

```java
    /** Each test's own far grid (decision K: one origin per test, so tests never overlap): ids below. */
    static final int K_ARENA = 0, K_FROST = 1, K_TIDE = 2, K_STORM = 3, K_MAGMA = 4, K_SENTINEL = 5, K_COLOSSUS = 6, K_VOID = 7,
            K_SERAPH = 8, K_LEVIATHAN = 9, K_HERALD = 10;

    /** Test {@code k}'s grid: origins 8192 blocks apart, C at y 151 (the floor's top at 150), far from the GameTest grid. */
    static TrialArena.Grid grid(int k) {
        return new TrialArena.Grid(new BlockPos(20_000 + k * 8192, 151, 20_000));
    }

    /**
     * The colosseum at slot 0 of test {@code k}'s grid, force-loaded and ticking entities, held as the test's ground and
     * taken away when the test ends. Returns its centre C.
     */
    static BlockPos arena(GameTestHelper h, int k) {
        BlockPos c = grid(k).centre(0);
        ServerLevel level = h.getLevel();
        h.assertTrue(TrialArena.place(level, c), "the colosseum's template placed");
        TrialArena.force(level, c, true);
        CoreTests.untilTheyTick(level, c.getX() >> 4, c.getZ() >> 4, 2); // the forced 6 x 6 runs from -3 to +2: radius 2 checks only forced chunks
        FailedTestCleanup.holdGround(h, TrialArena.box(c));
        afterTest(h, () -> clearArena(level, c));
        return c;
    }

    /** Takes an arena away: every entity in its box but players, every block of the template's box, its chunks let go. */
    static void clearArena(ServerLevel level, BlockPos c) {
        TrialArena.sweep(level, c);
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, TrialArena.box(c))) e.discard();
        for (ExperienceOrb o : level.getEntitiesOfClass(ExperienceOrb.class, TrialArena.box(c))) o.discard();
        BlockPos from = c.offset(TrialArena.OFFSET);
        BlockPos to = from.offset(TrialArena.SIZE.getX() - 1, TrialArena.SIZE.getY() - 1, TrialArena.SIZE.getZ() - 1);
        BlockState air = Blocks.AIR.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            if (!level.getBlockState(p).isAir()) level.setBlock(p, air, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        TrialArena.force(level, c, false);
    }
```

Add to `test/TrialWorldTests.java` the imports

```java
import com.celestialascent.trial.TrialArena;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
```

a constant `static final String ARENA = "b2b_arena";` and these tests:

```java
    /** Decision C: the colosseum as placed: floor, ring, lamps, wall, barrier ring, pillars, beacon, 56 blocks clear, the arrival spots; the sweep; the clear pass. */
    @GameTest(template = CoreTests.FLOOR, batch = ARENA, timeoutTicks = 200)
    public static void colosseumGeometry(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_ARENA);
        for (int dx = -18; dx <= 18; dx++) {
            for (int dz = -18; dz <= 18; dz++) {
                if (dx * dx + dz * dz > 18 * 18) continue;
                BlockPos col = c.offset(dx, 0, dz);
                h.assertTrue(level.getBlockState(col.below()).is(TrialItems.TRIAL_STONE.get()), "trial stone on top at " + dx + ", " + dz);
                h.assertTrue(level.getBlockState(col.below(2)).is(TrialItems.TRIAL_BRICKS.get())
                        && level.getBlockState(col.below(3)).is(TrialItems.TRIAL_BRICKS.get()), "two layers of bricks under it at " + dx + ", " + dz);
                h.assertTrue(level.getBlockState(col.below(4)).isAir(), "the void under the floor at " + dx + ", " + dz);
                for (int y = 0; y < TrialArena.CLEAR; y++) {
                    if (!level.getBlockState(col.above(y)).isAir()) h.fail("a block over the floor within 18 at " + dx + ", " + y + ", " + dz);
                }
            }
        }
        h.assertTrue(level.getBlockState(c.offset(20, -1, 0)).is(TrialItems.TRIAL_BRICKS.get()), "the ring of bricks at radius 20");
        h.assertTrue(level.getBlockState(c.offset(40, -1, 0)).is(TrialItems.TRIAL_STONE.get()), "the fight floor reaches 40");
        for (int y = 0; y < TrialArena.WALL_HEIGHT; y++) h.assertFalse(level.getBlockState(c.offset(41, y, 0)).isAir(), "the wall at 41, " + y);
        h.assertTrue(level.getBlockState(c.offset(0, TrialArena.WALL_HEIGHT, -41)).isAir(), "the wall's inner ring is 8 high");
        for (int deg = 0; deg < 360; deg++) {
            double a = Math.toRadians(deg);
            boolean barrier = false;
            for (double r : new double[]{41.6, 42.0, 42.4}) {
                barrier |= level.getBlockState(c.offset((int) Math.round(r * Math.cos(a)), TrialArena.CLEAR / 2, (int) Math.round(r * Math.sin(a))))
                        .is(Blocks.BARRIER);
            }
            h.assertTrue(barrier, "the barrier ring has no gap at " + deg + " degrees");
        }
        h.assertTrue(level.getBlockState(c.offset(42, TrialArena.CLEAR, 0)).is(Blocks.BARRIER), "the barriers reach C + 56");
        h.assertTrue(level.getBlockState(c.offset(42, TrialArena.CLEAR + 1, 0)).isAir(), "and end there");
        CoreTests.eq(h, TrialArena.PILLARS, TrialArena.pillars().size(), "eight pillars");
        for (BlockPos off : TrialArena.pillars()) {
            BlockPos p = c.offset(off);
            CoreTests.eq(h, TrialArena.PILLAR_RADIUS, (int) Math.round(Math.hypot(off.getX(), off.getZ())), "a pillar at radius 24");
            for (int y = 0; y < TrialArena.PILLAR_HEIGHT - 1; y++) h.assertTrue(level.getBlockState(p.above(y)).is(TrialItems.TRIAL_BRICKS.get()), "pillar bricks");
            h.assertTrue(level.getBlockState(p.above(TrialArena.PILLAR_HEIGHT - 1)).is(TrialItems.TRIAL_LAMP.get()), "a lamp on top");
            h.assertTrue(level.getBlockState(p.above(TrialArena.PILLAR_HEIGHT)).isAir(), "7 high");
        }
        h.assertTrue(level.getBlockState(c.offset(TrialArena.BEACON)).is(TrialItems.RETURN_BEACON.get()), "the Return Beacon at C + (0, 0, 36)");
        Vec3 pad = TrialArena.arrival(c, 0);
        CoreTests.eq(h, new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 30.5), pad, "the first arrival spot on the pad");
        h.assertTrue(level.getBlockState(BlockPos.containing(pad).below()).is(TrialItems.TRIAL_BRICKS.get()), "the pad's bricks");
        for (int i = 0; i <= 120; i++) { // any roster size: never in the beacon, the wall or a pillar, always on the floor
            BlockPos at = BlockPos.containing(TrialArena.arrival(c, i));
            h.assertTrue(level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir() && !level.getBlockState(at.below()).isAir(),
                    "arrival spot " + i + " free and on the floor at " + at.subtract(c));
        }
        // The sweep (decision D10): a mob and a test player inside, an item and an XP orb.
        Pig pig = EntityType.PIG.create(level);
        pig.moveTo(c.getX() + 5.5, c.getY(), c.getZ() + 5.5);
        level.addFreshEntity(pig);
        ItemEntity item = new ItemEntity(level, c.getX() + 4.5, c.getY(), c.getZ() + 4.5, new ItemStack(Items.DIAMOND));
        level.addFreshEntity(item);
        ExperienceOrb orb = new ExperienceOrb(level, c.getX() + 3.5, c.getY(), c.getZ() + 3.5, 5);
        level.addFreshEntity(orb);
        ServerPlayer p = TrialTestKit.player(h, new Vec3(c.getX() + 2.5, c.getY(), c.getZ() + 2.5));
        h.assertTrue(TrialArena.sweep(level, c) >= 1, "the sweep discarded something");
        h.assertTrue(pig.isRemoved(), "the mob is gone");
        h.assertFalse(item.isRemoved() || orb.isRemoved() || p.isRemoved(), "items, XP orbs and players stay");
        // Coordinator answer 11: a stray block and a water source left over the floor are gone after the next placement.
        level.setBlock(c.offset(5, 1, 5), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);  // the floor + 2
        level.setBlock(c.offset(-5, 0, 5), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS); // the floor + 1, a source
        h.assertTrue(TrialArena.place(level, c), "placed again");
        h.assertTrue(level.getBlockState(c.offset(5, 1, 5)).isAir() && level.getFluidState(c.offset(-5, 0, 5)).isEmpty(), "the leftovers are gone");
        BlockPos pillar = c.offset(TrialArena.pillars().get(0));
        h.assertTrue(level.getBlockState(pillar.above(TrialArena.PILLAR_HEIGHT - 1)).is(TrialItems.TRIAL_LAMP.get())
                && level.getBlockState(c.offset(TrialArena.BEACON)).is(TrialItems.RETURN_BEACON.get()), "the pillars and the beacon stand");
        h.succeed();
    }

    /** The grid (decision C): slot to centre; the chunks a colosseum covers; what counts as inside an arena. */
    @GameTest(template = CoreTests.FLOOR, batch = TrialPureTests.PURE)
    public static void arenaGridChunksAndInside(GameTestHelper h) {
        CoreTests.eq(h, new BlockPos(0, 101, 0), TrialArena.Grid.DEFAULT.centre(0), "slot 0");
        CoreTests.eq(h, new BlockPos(2048, 101, 0), TrialArena.Grid.DEFAULT.centre(1), "slot 1");
        CoreTests.eq(h, new BlockPos(0, 101, 2048), TrialArena.Grid.DEFAULT.centre(32), "slot 32: the next row");
        CoreTests.eq(h, new BlockPos(2048, 101, 2048), TrialArena.Grid.DEFAULT.centre(33), "slot 33");
        BlockPos c = TrialTestKit.grid(TrialTestKit.K_ARENA).centre(0);
        List<ChunkPos> chunks = TrialArena.chunks(c);
        CoreTests.eq(h, 36, chunks.size(), "six by six chunks");
        h.assertTrue(chunks.contains(new ChunkPos((c.getX() - 42) >> 4, (c.getZ() + 42) >> 4)), "the template's corner chunk");
        h.assertTrue(TrialArena.inside(c, new Vec3(c.getX() + 40, c.getY(), c.getZ())), "at the wall: inside");
        h.assertTrue(TrialArena.inside(c, new Vec3(c.getX(), c.getY() + 55, c.getZ())), "under the barriers' top: inside");
        h.assertFalse(TrialArena.inside(c, new Vec3(c.getX() + 50, c.getY(), c.getZ())), "past the sweep radius: outside");
        h.assertFalse(TrialArena.inside(c, new Vec3(c.getX(), c.getY() - 20, c.getZ())), "far under the floor: outside");
        h.succeed();
    }
```

- [ ] **Step 3: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class TrialArena`.

- [ ] **Step 4: Implement `TrialArena`**

Create `trial/TrialArena.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.CelestialAscent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The Trial's colosseum (B2b decision C): one structure template ({@link #TEMPLATE}, tools/make_trial_arena.py), placed
 * fresh at every run's start on a fixed grid ({@link Grid}, one slot per run), force-loaded for the run's life, swept
 * between bosses (decision D10). Every boss's home is the arena's centre C, the air block over the floor's middle. The
 * constants here match the template's script.
 */
public final class TrialArena {
    private TrialArena() {}

    public static final ResourceLocation TEMPLATE = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "trial/colosseum");
    /** The fight floor's radius (81 across); the wall's outer radius (the floor runs under the wall). */
    public static final double FLOOR_RADIUS = 40.5, WALL_RADIUS = 42.5;
    /** The floor's thickness, the wall's height, the clear height over the floor (the barriers reach C + CLEAR). */
    public static final int FLOOR_THICK = 3, WALL_HEIGHT = 8, CLEAR = 56;
    /** The cover pillars: how many, their radius, their height (the last block a lamp). */
    public static final int PILLARS = 8, PILLAR_RADIUS = 24, PILLAR_HEIGHT = 7;
    /** The template's corner relative to C, and its size. */
    public static final BlockPos OFFSET = new BlockPos(-42, -FLOOR_THICK, -42);
    public static final Vec3i SIZE = new Vec3i(85, FLOOR_THICK + CLEAR + 1, 85);
    /** The Return Beacon relative to C; the arrival pad's distance south of C. */
    public static final BlockPos BEACON = new BlockPos(0, 0, 36);
    public static final int ARRIVAL_Z = 30;
    /** Rows of arrival spots, three abreast, 1.5 apart from the pad toward C (z 30.5 down to 5); more players share spots. */
    public static final int ARRIVAL_ROWS = 18;
    /** Coordinator answer 11: the clear pass's top over C (C is the floor's top + 1). */
    public static final int CLEAR_PASS_TOP = 12;
    /** The sweep's (and a player's "in the arena") radius round C. */
    public static final double SWEEP_RADIUS = 48;
    /** Blocks between two slots' centres, and slots per row. */
    public static final int GRID_STEP = 2048, GRID_ROW = 32;

    /** Where a level's arenas go: slot i at the origin + ((i mod 32) x 2048, 0, (i div 32) x 2048); the origin is slot 0's C. */
    public record Grid(BlockPos origin) {
        /** The trial dimension's grid: C at y 101, the floor's top at 100. */
        public static final Grid DEFAULT = new Grid(new BlockPos(0, 101, 0));

        public BlockPos centre(int slot) {
            return origin.offset((slot % GRID_ROW) * GRID_STEP, 0, (slot / GRID_ROW) * GRID_STEP);
        }
    }

    /**
     * Places the colosseum with its centre at {@code centre}: every covered chunk loaded first, then the clear pass (what a
     * run left over the floor), then the template, which puts the pillars and the beacon back; false without its template.
     */
    public static boolean place(ServerLevel level, BlockPos centre) {
        StructureTemplate t = level.getStructureManager().get(TEMPLATE).orElse(null);
        if (t == null) return false;
        for (ChunkPos c : chunks(centre)) level.getChunk(c.x, c.z);
        clear(level, centre);
        BlockPos origin = centre.offset(OFFSET);
        return t.placeInWorld(level, origin, origin, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
    }

    /**
     * The clear pass (coordinator answer 11): every non-air block and every fluid within {@link #FLOOR_RADIUS} of C's column,
     * from C (the floor's top + 1) up to C + {@link #CLEAR_PASS_TOP}, set to air without drops: a block or water a run left
     * behind (an edit no removal restored) never stays for the next run.
     */
    static void clear(ServerLevel level, BlockPos c) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -40; dx <= 40; dx++) {
            for (int dz = -40; dz <= 40; dz++) {
                if (dx * dx + dz * dz > FLOOR_RADIUS * FLOOR_RADIUS) continue;
                for (int y = 0; y <= CLEAR_PASS_TOP; y++) {
                    p.set(c.getX() + dx, c.getY() + y, c.getZ() + dz);
                    BlockState s = level.getBlockState(p);
                    if (!s.isAir() || !s.getFluidState().isEmpty()) level.setBlock(p, air, Block.UPDATE_CLIENTS);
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

    /** Force-loads the covered chunks for a run's life ({@code on}), or lets them go. */
    public static void force(ServerLevel level, BlockPos centre, boolean on) {
        for (ChunkPos c : chunks(centre)) level.setChunkForced(c.x, c.z, on);
    }

    /** The cover pillars' centres relative to C: radius 24, 22.5 degrees off the axes, every 45 degrees. */
    public static List<BlockPos> pillars() {
        List<BlockPos> out = new ArrayList<>();
        for (int k = 0; k < PILLARS; k++) {
            double a = Math.toRadians(22.5 + 45 * k);
            out.add(new BlockPos((int) Math.round(PILLAR_RADIUS * Math.cos(a)), 0, (int) Math.round(PILLAR_RADIUS * Math.sin(a))));
        }
        return out;
    }

    /**
     * The {@code index}th arriving player's spot, from the pad 30 south of C: three abreast (the first in the middle), further
     * rows 1.5 apart toward C ({@link #ARRIVAL_ROWS}, down to 5 south of C); a larger roster shares spots (players standing in
     * each other come to no harm). So no roster size puts anyone in the beacon, the wall or a pillar.
     */
    public static Vec3 arrival(BlockPos centre, int index) {
        int spot = index % (3 * ARRIVAL_ROWS);
        int col = spot % 3;
        double dx = col == 0 ? 0 : col == 1 ? -1.5 : 1.5;
        return new Vec3(centre.getX() + 0.5 + dx, centre.getY(), centre.getZ() + ARRIVAL_Z + 0.5 - (spot / 3) * 1.5);
    }

    /** The arena's box: radius 48 round C, from 8 under the floor's bottom to C + 64. */
    public static AABB box(BlockPos centre) {
        return new AABB(centre.getX() - SWEEP_RADIUS, centre.getY() - FLOOR_THICK - 8, centre.getZ() - SWEEP_RADIUS,
                centre.getX() + 1 + SWEEP_RADIUS, centre.getY() + 64, centre.getZ() + 1 + SWEEP_RADIUS);
    }

    /** Whether a position is in the arena (within 48 of C's column, between 8 under the floor and C + 64). */
    public static boolean inside(BlockPos centre, Vec3 at) {
        return Math.hypot(at.x - (centre.getX() + 0.5), at.z - (centre.getZ() + 0.5)) <= SWEEP_RADIUS
                && at.y >= centre.getY() - FLOOR_THICK - 8 && at.y <= centre.getY() + 64;
    }

    /** Discards every entity in the arena's box that is no player, item or XP orb (decision D10); how many. */
    public static int sweep(ServerLevel level, BlockPos centre) {
        List<Entity> gone = level.getEntities((Entity) null, box(centre),
                e -> !(e instanceof Player) && !(e instanceof ItemEntity) && !(e instanceof ExperienceOrb));
        for (Entity e : gone) e.discard();
        return gone.size();
    }
}
```

- [ ] **Step 5: The BALANCE note**

In `docs/bosses2/BALANCE.md`, under "### The arena and the bosses", replace `(Tasks 10 to 13 add the arena's notes.)` with:

```markdown
- **The colosseum (decision C).** A floor of radius 42.5, 3 thick (top Trial Stone, natural ground; two layers of
  Trial Bricks), the fight floor to 40.5; a wall from 40.5 to 42.5, 8 high, with barriers on its outer ring to C + 56;
  8 cover pillars (3 x 3, 7 high) at radius 24; the Return Beacon at C + (0, 0, 36), the arrival pad at C + (0, 0, 30)
  (further arrivals in rows toward C). Each placement first clears every block and fluid over the floor within 40.5 of C
  up to C + 12 (coordinator answer 11).
  Every boss's home is C. Edits reach 32 from home, the leash is 48: the wall at 40.5 to 42.5 keeps both. Slots on a
  2048-block grid (participants look 64 blocks round a boss: instances never see each other).

(Tasks 11 to 13 add each boss's result.)
```

- [ ] **Step 6: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_arena:|arenagridchunksandinside'`
Expected: `All 2 required tests passed :)`.

- [ ] **Step 7: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 28> required tests passed :)`.

- [ ] **Step 8: Commit**

```bash
git add tools/make_trial_arena.py src/main/resources/data/celestialascent/structure/trial/colosseum.nbt src/main/java/com/celestialascent/trial/TrialArena.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/TrialWorldTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2b: the colosseum template (floor, wall, barrier ring, cover pillars, beacon) and TrialArena (grid, placement, force-loading, sweep)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 5: every boss in the arena

Decision A corrected the spec's premise ("every boss mechanic works on it, because they all work on the bench's flat floor today": the bench fights on a 16 x 16 stone floor, 1 thick, in a barrier box with about 9 blocks of headroom). So the arena was designed for the mechanics (Tasks 7, 8, 10), and Tasks 11 to 13 prove it per boss (decision K: one batch per boss, `b2b_arena_<boss>`): each boss stands at the colosseum's centre C with home C, its arena-editing mechanics are forced with the hooks its own test class uses, and the test asserts the edits (or the effect) happened and are restored after the boss's removal (`arena().count()` 0 and the floor's top and the 3 blocks over it, within 32 of C, as before). The boss classes' spawners (`FrostTitanTests.titan(h, at, phase)` and the others) place a boss at a position relative to the test's floor, and the colosseum lies thousands of blocks away; `TrialArenaMechanicsTests.bossAt` does what they do (load `Phase` and `IntroDone`, `moveTo`, `addFreshEntity`) at an absolute place, with `setHome(C)` as the run will. The small private helpers of the boss test classes (`target`, `holdInPlace`, `discardMinionsAsTheyCome`, `tracker`, `sturdy`, `zones`, `stand`) are copied as `pin`, `holdInPlace`, `discardMinions`, `tracker`, `sturdy`, `zones`, `stand`, with the same bodies.

| Boss | Hooks of its own test class this uses | How the edit is forced | What the test asserts | Task |
|---|---|---|---|---|
| Frost Titan | `FrostTitanTests.stageChangesFreezeTheGround` (a stage change by `setHealth(0.6 max)`, `FREEZE_RADIUS`, `FREEZE_STEP`), `glacierWallsRiseAndMelt` (`forceAttack("glacier_wall")`, re-idle after its end, `arena().positions(FrostTitan.FROST)`) | stage 2, then the walls | at least 150 floor tops within 8 of it turned to packed ice (trial stone is natural ground, decision A1); at least 30 frost-tagged wall blocks | 11 |
| Tide Titan | `TideTitanTests.risingTideRuns` / `tideFloodsHeldInAndDrains` (`forceAttack("rising_tide")`, `hasTide()`, `arena().count() > 100`, `TIDE_LAYER_DELAY`) | a stage-2 titan, the forced tide | the tide stands as more than 100 edits, a water source 5 out (the test overworld's plains; A4's warm biome is checked by Task 8's JSON test) | 11 |
| Storm Titan | `StormTitanTests.stageTwoGrowsRodsThatStrike` (`setSkyCalm(true)`, `discardMinionsAsTheyCome`, `holdInPlace`, `setHealth(0.6 max)`, `rodTips()`, two edits per rod; `StormRuinTests.MIN_RODS` = 4) | stage 2 | at least 4 rods, each two lightning rods, the edits two per rod | 11 |
| Magma Titan | `MagmaTitanTests.cracksOnlyIntoOpenGround` (`crack(Vec3, CRACKS, FOREVER)` is `Crack.CHANGED`), `stageTwoCracksTheGround` (`setHealth(0.6 max)`, `positions(CRACKS)`, `CRACK_LINES`) | a crack on the trial stone, then stage 2 | the trial stone cracks; at least `CRACK_LINES` x 3 magma cracks with air over them | 11 |
| Sentinel Construct | `SentinelConstructTests.pylonsRiseZapAndGo` (`noDrones`, `setHealth(0.6 max)`, `positions(PYLONS)`, `livePylons()`, `PYLON_HEIGHT x PYLON_ROW_DELAY`) | stage 2 | 16 pylon blocks, 4 live pylons | 12 |
| Ender Colossus | `EnderColossusTests.stageChangesBringPillarsGuardsAndRiftlings` (yaw 180, the guards and Riftlings held still, `positions(PILLARS)`, its `guards` query) | stage 2 | 9 pillar blocks; 2 guards standing on the floor | 12 |
| Void Sovereign | `VoidSovereignTests.collapseCavesInAndComesBack` (`forceAttack("collapse")`, `COLLAPSE_TAG`, `COLLAPSE_HOLD`) and `throneCrumblesOutsideInAndComesBack` (`forceAttack("abyssal_throne")`, `THRONE_WARN`, `throneRunning()`); no `thickFloor`: the floor is 3 thick | a stage-3 Sovereign, both attacks forced | a pit one block deep under the target (the bricks under it stay), back after the hold; the throne's outer ring (16 to 18) crumbled, the floor within 6 stands | 12 |
| Astral Seraph | `AstralSeraphTests.pillarsShieldUntilBroken` (no player: it stays put; `setHealth(0.6 max)`, `pillarStands(k)`, `arena().count()` 12) | stage 2 | 3 pillars standing, 12 edits | 13 |
| Nebula Leviathan | `NebulaLeviathanTests.arenaChangesOffFallsBack`'s rift checks (`riftSpots()`, steady zones of `RIFT_RADIUS`, a strike after `RIFT_EVERY`, `stand`, `tracker`) and Task 7's `flatGroundOpensRiftsOnARing` (`rimColumns()`, `riftRing()`) | stage 3 by `setHealth(0.3 max)` | no rim; 12 rifts on the floor's top 14 to 20 out, no edit; a rift strikes a player standing in it after the stage change; the rifts close with it | 13 |
| Sun Herald | `SunHeraldTests.stageChangeKindlesSunFire` (`setHealth(0.6 max)`, `sunFireCells()`, `STAGE_PATCHES`, `PATCH_DELAY`, `sturdy`, `clearMinions`), `heliacalRiseRuns` (`forceAttack("heliacal_rise")`, `RISE_HEIGHT`), `supernovaSparesCover` (`coverBetween`) | stage 2, stage 3, the rise | at least 4 sun fire cells on the floor's top; it rises its full 8 (56 clear over the floor); a cover pillar hides a player from its core, the open floor does not | 13 |

### Task 11: The arena and the four titans

**Files:**
- Create: `test/TrialArenaMechanicsTests.java` (its helpers and four tests)
- Modify: `docs/bosses2/BALANCE.md` (the titans' line under "The arena and the bosses")

No production code changes here: if a test fails, the arena or a decision is wrong, not the boss. Report it (NEEDS_CONTEXT) with what the boss did instead; do not change a boss.

- [ ] **Step 1: Write the tests**

Create `test/TrialArenaMechanicsTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEditData;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.StormTitan;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Every boss's arena mechanics in the Trial's colosseum (B2b decisions A and K): the boss at the centre C with home C, its
 * edits forced with the hooks of its own test class, then removed: the edits happened, and are restored. One batch per
 * boss (the arena reaches far past the test's floor; each test has its own far origin, TrialTestKit.grid).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialArenaMechanicsTests {
    private TrialArenaMechanicsTests() {}

    /** When a test starts what it forces (the boss ticks by then: the arena's chunks tick entities, TrialTestKit.arena). */
    static final int START = 20;

    /**
     * A boss loaded straight into stage {@code phase} at C (its feet on the floor, {@code lift} higher for a flier), home
     * C: the boss test classes' spawners at an absolute place. Unpinned when the test ends (the arena's cleanup discards it).
     */
    static <T extends CelestialBoss> T bossAt(GameTestHelper h, EntityType<T> type, BlockPos c, int phase, float yaw, double lift) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful would cancel the damage to players
        T boss = type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        boss.moveTo(c.getX() + 0.5, c.getY() + lift, c.getZ() + 0.5, yaw, 0);
        boss.setHome(c);
        h.getLevel().addFreshEntity(boss);
        TrialTestKit.afterTest(h, () -> {
            AiRuleTests.unpin(boss);
            CoreTests.clearWeather(h.getLevel()); // the Storm Titan's stage change starts a thunderstorm
        });
        return boss;
    }

    /** A survival player at C + {@code offset}, kept at full health, removed when the test ends. */
    static ServerPlayer playerAt(GameTestHelper h, BlockPos c, double dx, double dz) {
        ServerPlayer p = TrialTestKit.player(h, new Vec3(c.getX() + 0.5 + dx, c.getY(), c.getZ() + 0.5 + dz));
        h.onEachTick(() -> p.setHealth(p.getMaxHealth()));
        return p;
    }

    /** The boss keeps this player as its target (FrostTitanTests.target). */
    static void pin(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
    }

    /** Its minions leave as they come (StormTitanTests.discardMinionsAsTheyCome): they would take a rod's or a pylon's spot. */
    static void discardMinions(GameTestHelper h, CelestialBoss boss) {
        h.onEachTick(() -> {
            for (BossMinion m : boss.minions()) m.discard();
        });
    }

    /** The boss stays where it stood (StormTitanTests.holdInPlace). */
    static void holdInPlace(GameTestHelper h, Supplier<? extends CelestialBoss> boss) {
        Vec3[] stand = {null};
        h.onEachTick(() -> {
            CelestialBoss b = boss.get();
            if (b == null || !b.isAlive()) return;
            if (stand[0] == null) stand[0] = b.position();
            else if (b.position().distanceToSqr(stand[0]) > 1e-4) b.teleportTo(stand[0].x, stand[0].y, stand[0].z);
        });
    }

    /** Damage the boss dealt the player, the player healed each tick (StormTitanTests.tracker). */
    static float[] tracker(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        float[] dealt = {0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            DamageSource src = p.getLastDamageSource();
            if (lost > 0 && src != null && src.getEntity() == boss) dealt[0] += lost;
            p.setHealth(p.getMaxHealth());
        });
        return dealt;
    }

    /** A sturdier test player (SunHeraldTests.sturdy): 100 health. */
    static void sturdy(ServerPlayer p) {
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        p.setHealth(p.getMaxHealth());
    }

    /** A test player standing still on the ground (NebulaLeviathanTests.stand). */
    static void stand(ServerPlayer p) {
        p.setOnGround(true);
        p.setDeltaMovement(Vec3.ZERO);
        p.setHealth(p.getMaxHealth());
    }

    /** The boss's warning zones of this shape and size (SunHeraldTests.zones). */
    static List<WarningZone> zones(GameTestHelper h, CelestialBoss boss, Telegraph.Shape shape, double size, boolean steadyOnly) {
        return h.getLevel().getEntitiesOfClass(WarningZone.class, boss.getBoundingBox().inflate(40),
                z -> z.shape() == shape && Math.abs(z.size() - size) < 0.01 && (!steadyOnly || z.isSteady()));
    }

    /** The floor's top and the 3 blocks over it within {@code r} of C's column: what a boss's edits change. */
    static Map<BlockPos, BlockState> snapshot(ServerLevel level, BlockPos c, int r) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                for (int dy = -1; dy <= 3; dy++) {
                    BlockPos p = c.offset(dx, dy, dz);
                    out.put(p, level.getBlockState(p));
                }
            }
        }
        return out;
    }

    /** Up to 8 positions whose state differs from the snapshot. */
    static List<String> changes(ServerLevel level, Map<BlockPos, BlockState> before) {
        List<String> out = new ArrayList<>();
        before.forEach((p, s) -> {
            BlockState now = level.getBlockState(p);
            if (now != s && out.size() < 8) out.add(p + ": " + s + " -> " + now);
        });
        return out;
    }

    /** The boss removed: no edit left, the floor as before. */
    static void restored(GameTestHelper h, CelestialBoss boss, Map<BlockPos, BlockState> before) {
        boss.discard();
        CoreTests.eq(h, 0, boss.arena().count(), "every edit restored");
        CoreTests.eq(h, List.of(), changes(h.getLevel(), before), "the floor as before");
    }

    /** Frost Titan: the stage change freezes the trial stone (natural ground); its glacier walls rise; all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_frost", timeoutTicks = 400)
    public static void frostTitanInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_FROST);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = playerAt(h, c, 0, 8);
        FrostTitan boss = bossAt(h, Titans.FROST_TITAN.get(), c, 0, 0, 0);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack wall = boss.attack("glacier_wall");
        int stage2 = 2, wallAt = stage2 + CelestialBoss.TRANSITION_TICKS + 8, impact = wallAt + 1 + wall.impactTick();
        clock.at(stage2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(stage2 + FrostTitan.FREEZE_RADIUS[1] * FrostTitan.FREEZE_STEP + 6, () -> {
            int frozen = 0;
            for (int dx = -8; dx <= 8; dx++) {
                for (int dz = -8; dz <= 8; dz++) {
                    if (dx * dx + dz * dz <= 64 && level.getBlockState(c.offset(dx, -1, dz)).is(Blocks.PACKED_ICE)) frozen++;
                }
            }
            h.assertTrue(frozen >= 150, "the stage change froze the trial stone within 8: " + frozen + " tops");
        });
        clock.at(wallAt, () -> boss.forceAttack(wall, p));
        clock.at(wallAt + wall.duration() + 3, () -> AiRuleTests.idle(boss)); // its end set its own cooldown
        clock.at(impact + 8, () -> h.assertTrue(boss.arena().positions(FrostTitan.FROST).size() >= 30,
                "three glacier walls rose: " + boss.arena().positions(FrostTitan.FROST).size() + " frost blocks"));
        clock.at(impact + 12, () -> {
            restored(h, boss, before);
            h.succeed();
        });
    }

    /** Tide Titan: its tide floods the floor as water and reef edits (the test overworld's plains: A4's warm biome is Task 8's JSON test); all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_tide", timeoutTicks = 300)
    public static void tideTitanInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_TIDE);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = playerAt(h, c, 0, 14);
        TideTitan boss = bossAt(h, Titans.TIDE_TITAN.get(), c, 1, 0, 0);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        BossAttack tide = boss.attack("rising_tide");
        int impact = START + 1 + tide.impactTick();
        clock.at(START, () -> boss.forceAttack(tide, p));
        clock.at(impact + TideTitan.TIDE_LAYER_DELAY + 12, () -> {
            h.assertTrue(boss.hasTide(), "the tide stands");
            h.assertTrue(boss.arena().count() > 100, "as arena edits: " + boss.arena().count());
            h.assertTrue(level.getFluidState(c.offset(0, 0, 5)).isSource(), "a water source on the floor 5 out");
        });
        clock.at(impact + TideTitan.TIDE_LAYER_DELAY + 14, () -> {
            restored(h, boss, before);
            for (int dx = -12; dx <= 12; dx++) {
                for (int dz = -12; dz <= 12; dz++) {
                    for (int dy = 0; dy <= 1; dy++) h.assertTrue(level.getFluidState(c.offset(dx, dy, dz)).isEmpty(), "no water left at " + dx + ", " + dz);
                }
            }
            h.succeed();
        });
    }

    /** Storm Titan: its stage change grows lightning rods round it (two edits each); all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_storm", timeoutTicks = 300)
    public static void stormTitanInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_STORM);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = playerAt(h, c, 0, 14);
        StormTitan boss = bossAt(h, Titans.STORM_TITAN.get(), c, 0, 0, 0);
        BossClock clock = BossClock.of(h, boss);
        boss.setSkyCalm(true);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinions(h, boss);
        holdInPlace(h, () -> boss);
        clock.at(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(START + 45, () -> {
            CoreTests.eq(h, 1, boss.phase(), "stage 2");
            h.assertTrue(boss.rodTips().size() >= StormRuinTests.MIN_RODS, "rods grew: " + boss.rodTips().size());
            CoreTests.eq(h, boss.rodTips().size() * 2, boss.arena().count(), "two edits per rod");
            for (BlockPos tip : boss.rodTips()) {
                h.assertTrue(level.getBlockState(tip).is(Blocks.LIGHTNING_ROD) && level.getBlockState(tip.below()).is(Blocks.LIGHTNING_ROD),
                        "a rod of two lightning rods at " + tip);
            }
        });
        clock.at(START + 47, () -> {
            restored(h, boss, before);
            h.succeed();
        });
    }

    /** Magma Titan: the trial stone cracks (natural ground) and its stage change runs magma cracks through it; all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_magma", timeoutTicks = 300)
    public static void magmaTitanInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_MAGMA);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = playerAt(h, c, 0, 18);
        MagmaTitan boss = bossAt(h, Titans.MAGMA_TITAN.get(), c, 0, 0, 0);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinions(h, boss);
        holdInPlace(h, () -> boss);
        clock.at(5, () -> {
            CoreTests.eq(h, MagmaTitan.Crack.CHANGED, boss.crack(Vec3.atBottomCenterOf(c.offset(10, 0, 10)), MagmaTitan.CRACKS, ArenaEditData.FOREVER),
                    "the trial stone cracks");
            h.assertTrue(level.getBlockState(c.offset(10, -1, 10)).is(Blocks.MAGMA_BLOCK), "magma in the floor's top");
        });
        clock.at(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(START + CelestialBoss.TRANSITION_TICKS + 4, () -> {
            List<BlockPos> cracks = boss.arena().positions(MagmaTitan.CRACKS);
            h.assertTrue(cracks.size() >= MagmaTitan.CRACK_LINES * 3, "magma cracks through the floor: " + cracks.size());
            for (BlockPos q : cracks) {
                h.assertTrue(level.getBlockState(q).is(Blocks.MAGMA_BLOCK) && level.getBlockState(q.above()).isAir(), "magma with air over it at " + q);
            }
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS + 6, () -> {
            restored(h, boss, before);
            h.succeed();
        });
    }
}
```

- [ ] **Step 2: Run them**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_arena_(frost|tide|storm|magma):'`
Expected: `All 4 required tests passed :)`. A failure here is a finding about the arena (or the decisions), not a reason to change a boss: report the boss's behaviour (the edits it made or refused, its fallback hazard) as NEEDS_CONTEXT.

- [ ] **Step 3: The BALANCE note**

In `docs/bosses2/BALANCE.md`, under "### The arena and the bosses", replace `(Tasks 11 to 13 add each boss's result.)` with:

```markdown
- **The titans in the colosseum (Task 11, `b2b_arena_*`).** Frost: the stage freeze turns the trial stone within 8 to
  packed ice (`<n>` tops), its three walls stand (`<n>` blocks). Tide: the tide stands (`<n>` edits; in the test overworld's plains, the trial's warm biome being checked by its JSON).
  Storm: `<n>` rods (the minions taken away as they come; a wisp in a spot takes a rod, decision of 3c6cfc1b). Magma: the
  trial stone cracks; `<n>` cracks at stage 2. Every edit restored after the boss's removal.

(Tasks 12 and 13 add the others.)
```

Fill the `<n>` from the test log (add the counts to the assertions' messages: they print on failure only; for the note, run once with a temporary `LOGGER.info` or read them in a debugger, then remove it; or write "at least 150 / 30 / 100 / 4 / 21" as the tests assert).

- [ ] **Step 4: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 32> required tests passed :)`.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/celestialascent/test/TrialArenaMechanicsTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2b: the four titans' arena mechanics in the colosseum (freeze, walls, tide, rods, cracks), restored after them

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 12: The arena and the Empire & Abyss

**Files:**
- Modify: `test/TrialArenaMechanicsTests.java` (three tests), `docs/bosses2/BALANCE.md`

The Sentinel's pylons and the Colossus's pillars re-centre on home when the boss stands far from it (`planPylons`, `planPillars`); at C they rise round C. The Colossus's guards need ground within 6 and 44 of home. The Void Sovereign's crumble needs a full block under the floor's top (the floor is 3 thick: no `thickFloor` as its tests use), air over it, a flat floor within 32 of home; collapse pits open under the target.

- [ ] **Step 1: Write the tests**

Add to `test/TrialArenaMechanicsTests.java` the imports

```java
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.trial.TrialItems;
```

and these tests:

```java
    /** Sentinel Construct: its stage change raises four pylons round C; all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_sentinel", timeoutTicks = 300)
    public static void sentinelInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_SENTINEL);
        Map<BlockPos, BlockState> before = snapshot(h.getLevel(), c, 32);
        ServerPlayer p = playerAt(h, c, 0, 16);
        SentinelConstruct boss = bossAt(h, Empire.SENTINEL.get(), c, 0, 0, 0);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinions(h, boss); // SentinelConstructTests.noDrones
        clock.at(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        int risen = START + SentinelConstruct.PYLON_HEIGHT * SentinelConstruct.PYLON_ROW_DELAY + 4;
        clock.at(risen, () -> {
            CoreTests.eq(h, SentinelConstruct.PYLON_COUNT * SentinelConstruct.PYLON_HEIGHT, boss.arena().positions(SentinelConstruct.PYLONS).size(),
                    "every pylon block stands");
            CoreTests.eq(h, SentinelConstruct.PYLON_COUNT, boss.livePylons().size(), "four live pylons");
        });
        clock.at(risen + 2, () -> {
            restored(h, boss, before);
            h.succeed();
        });
    }

    /** Ender Colossus: its stage change raises three crystal pillars and calls two guards onto the floor; all restored, the guards gone. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_colossus", timeoutTicks = 300)
    public static void colossusInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_COLOSSUS);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = playerAt(h, c, 0, -12);
        EnderColossus boss = bossAt(h, Empire.COLOSSUS.get(), c, 0, 180, 0);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        Supplier<List<SentinelConstruct>> guards = () -> level.getEntitiesOfClass(SentinelConstruct.class, boss.getBoundingBox().inflate(32),
                CelestialBoss::minorBoss);
        h.onEachTick(() -> { // EnderColossusTests: the guards and Riftlings held still, so they move nothing the test watches
            for (SentinelConstruct g : guards.get()) g.setNoAi(true);
            for (BossMinion m : boss.minions()) m.setNoAi(true);
        });
        clock.at(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(5 + CelestialBoss.TRANSITION_TICKS - 2, () -> {
            CoreTests.eq(h, EnderColossus.PILLAR_COUNT * EnderColossus.PILLAR_HEIGHT, boss.arena().positions(EnderColossus.PILLARS).size(),
                    "every pillar block stands");
            List<SentinelConstruct> g = guards.get();
            CoreTests.eq(h, 2, g.size(), "two guards at stage 2");
            for (SentinelConstruct s : g) {
                h.assertTrue(s.onGround() || level.getBlockState(s.blockPosition().below()).isSolid(), "a guard stands on the floor");
            }
        });
        clock.at(5 + CelestialBoss.TRANSITION_TICKS, () -> {
            List<SentinelConstruct> g = guards.get();
            restored(h, boss, before);
            h.assertTrue(g.stream().allMatch(SentinelConstruct::isRemoved), "its guards went with it");
            h.succeed();
        });
    }

    /** Void Sovereign: a collapse pit one block deep under its target, back after the hold; its throne crumbles the outer ring; all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_void", timeoutTicks = 520)
    public static void voidSovereignInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_VOID);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer inner = playerAt(h, c, 0, 3);
        VoidSovereign boss = bossAt(h, Abyss.VOID_SOVEREIGN.get(), c, 2, 180, 0);
        boss.setNoAi(true);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, inner);
        AiRuleTests.idle(boss);
        BossAttack collapse = boss.attack("collapse"), throne = boss.attack("abyssal_throne");
        int impact = START + 1 + collapse.impactTick();
        clock.at(START, () -> {
            boss.setNoAi(false);
            boss.forceAttack(collapse, inner);
        });
        clock.at(impact + 1, () -> {
            h.assertTrue(level.getBlockState(c.offset(0, -1, 3)).isAir(), "the floor under the player caved in");
            h.assertTrue(level.getBlockState(c.offset(0, -2, 3)).is(TrialItems.TRIAL_BRICKS.get()), "one block deep: the bricks under it stay");
            h.assertFalse(boss.arena().positions(VoidSovereign.COLLAPSE_TAG).isEmpty(), "the pit is an arena edit");
        });
        int back = impact + VoidSovereign.COLLAPSE_HOLD + 3;
        clock.at(back, () -> {
            h.assertTrue(level.getBlockState(c.offset(0, -1, 3)).is(TrialItems.TRIAL_STONE.get()), "the floor came back after the hold");
            h.assertTrue(boss.arena().positions(VoidSovereign.COLLAPSE_TAG).isEmpty(), "no collapse edit left");
        });
        int throneAt = back + 2, crumble0 = throneAt + 1 + throne.impactTick() + VoidSovereign.THRONE_WARN;
        clock.at(throneAt, () -> {
            AiRuleTests.idle(boss);
            boss.forceAttack(throne, inner);
        });
        clock.at(crumble0 + 2, () -> {
            h.assertTrue(boss.throneRunning(), "the throne runs");
            h.assertTrue(level.getBlockState(c.offset(17, -1, 0)).isAir(), "its outer ring (16 to 18) crumbled");
            h.assertTrue(level.getBlockState(c.offset(17, -2, 0)).is(TrialItems.TRIAL_BRICKS.get()), "one block deep");
            h.assertTrue(level.getBlockState(c.offset(0, -1, 3)).is(TrialItems.TRIAL_STONE.get()), "the floor within 6 stands");
            h.assertFalse(boss.arena().positions(VoidSovereign.THRONE_TAG).isEmpty(), "the ring is an arena edit");
        });
        clock.at(crumble0 + 4, () -> {
            restored(h, boss, before);
            h.succeed();
        });
    }
```

- [ ] **Step 2: Run them**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_arena_(sentinel|colossus|void):'`
Expected: `All 3 required tests passed :)`. A failure is a finding about the arena (report it, NEEDS_CONTEXT; do not change a boss).

- [ ] **Step 3: The BALANCE note**

In `docs/bosses2/BALANCE.md`, replace `(Tasks 12 and 13 add the others.)` with:

```markdown
- **The Empire & Abyss in the colosseum (Task 12).** Sentinel: 4 pylons round C. Colossus: 3 pillars round C, 2 guards
  on the floor at stage 2. Void Sovereign: a collapse pit one deep (the floor is 3 thick: its crumble wants a full block
  under the top), back after 200 ticks; the throne's outer ring crumbles. Every edit restored after the boss's removal.

(Task 13 adds the Stars.)
```

- [ ] **Step 4: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 35> required tests passed :)`.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/celestialascent/test/TrialArenaMechanicsTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2b: the Empire & Abyss bosses' arena mechanics in the colosseum (pylons, pillars and guards, collapse and throne), restored

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 13: The arena and the Stars

**Files:**
- Modify: `test/TrialArenaMechanicsTests.java` (three tests), `docs/bosses2/BALANCE.md`

The Seraph's pillars stand round the ground under it (no target: it stays put). The Leviathan has no rim in the colosseum (the floor's edge is 40 out): Task 7's ring of rifts opens instead. The Herald's patches burn at home's ground level 5 to 11 out; its `heliacal_rise` climbs 8 if the room over it allows (56 clear); a cover pillar between its core and a player blocks the supernova (`coverBetween`, the clip the supernova uses).

- [ ] **Step 1: Write the tests**

Add to `test/TrialArenaMechanicsTests.java` the imports

```java
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.NebulaLeviathan;
import com.celestialascent.stars.Stars;
import com.celestialascent.stars.SunHerald;
import com.celestialascent.trial.TrialArena;
import net.minecraft.world.phys.HitResult;
```

and these tests:

```java
    /** Astral Seraph: its stage change raises three crystal pillars round it; all restored. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_seraph", timeoutTicks = 300)
    public static void seraphInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_SERAPH);
        Map<BlockPos, BlockState> before = snapshot(h.getLevel(), c, 32);
        AstralSeraph boss = bossAt(h, Stars.SERAPH.get(), c, 0, 0, 0); // no player: no target, it stays put (AstralSeraphTests)
        BossClock clock = BossClock.of(h, boss);
        clock.at(5, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        int after = 5 + CelestialBoss.TRANSITION_TICKS + 4;
        clock.at(after, () -> {
            for (int k = 0; k < AstralSeraph.PILLARS; k++) h.assertTrue(boss.pillarStands(k), "pillar " + k + " stands with its crystal");
            CoreTests.eq(h, AstralSeraph.PILLARS * AstralSeraph.PILLAR_HEIGHT, boss.arena().count(), "each pillar's blocks are arena edits");
        });
        clock.at(after + 2, () -> {
            restored(h, boss, before);
            h.succeed();
        });
    }

    /** Nebula Leviathan: no rim in the colosseum; its rifts open on the ring of the floor (Task 7) and strike; no block changes. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_leviathan", timeoutTicks = 300)
    public static void leviathanInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_LEVIATHAN);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = TrialTestKit.player(h, new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 6.5));
        NebulaLeviathan boss = bossAt(h, Stars.LEVIATHAN.get(), c, 0, 0, 1);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        float[] dealt = tracker(h, boss, p);
        h.onEachTick(() -> stand(p));
        Vec3[] rift = {null};
        clock.at(START, () -> {
            h.assertTrue(boss.rimColumns().isEmpty(), "the floor's edge is out of reach: no rim");
            CoreTests.eq(h, NebulaLeviathan.RIFTS_MAX, boss.riftRing().size(), "a ring spot per stretch of the rim");
            boss.setHealth(boss.getMaxHealth() * 0.3f);
        });
        clock.at(START + 4, () -> {
            CoreTests.eq(h, 2, boss.phase(), "stage 3");
            List<BlockPos> spots = boss.riftSpots();
            CoreTests.eq(h, NebulaLeviathan.RIFTS_MAX, spots.size(), "its rifts opened");
            for (BlockPos s : spots) {
                double d = Math.hypot(s.getX() - c.getX(), s.getZ() - c.getZ());
                h.assertTrue(s.getY() == c.getY() - 1 && d >= NebulaLeviathan.RIFT_RING_MIN - 1 && d <= NebulaLeviathan.RIFT_RING_MAX + 1,
                        "a rift on the floor's top, " + d + " out");
            }
            CoreTests.eq(h, spots.size(), zones(h, boss, Telegraph.Shape.CIRCLE, NebulaLeviathan.RIFT_RADIUS, true).size(), "a zone on each rift");
            CoreTests.eq(h, 0, boss.arena().count(), "no arena edit");
            rift[0] = Vec3.atBottomCenterOf(spots.get(0).above());
        });
        clock.at(START + CelestialBoss.TRANSITION_TICKS, () -> p.teleportTo(rift[0].x, rift[0].y, rift[0].z));
        clock.at(START + CelestialBoss.TRANSITION_TICKS + NebulaLeviathan.RIFT_EVERY + 4, () -> {
            h.assertTrue(dealt[0] > 0, "a rift struck the player standing in it");
            restored(h, boss, before);
            CoreTests.eq(h, 0, zones(h, boss, Telegraph.Shape.CIRCLE, NebulaLeviathan.RIFT_RADIUS, true).size(), "the rifts closed with it");
            h.succeed();
        });
    }

    /**
     * Sun Herald: a cover pillar hides a player from its core, the open floor does not; its stage change kindles sun fire on
     * the floor; it rises its full height under the open sky; all restored.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_arena_herald", timeoutTicks = 460)
    public static void heraldInTheArena(GameTestHelper h) {
        BlockPos c = TrialTestKit.arena(h, TrialTestKit.K_HERALD);
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> before = snapshot(level, c, 32);
        ServerPlayer p = playerAt(h, c, 0, 8);
        sturdy(p);
        double a = Math.toRadians(22.5); // pillar 0's angle (TrialArena.pillars)
        ServerPlayer hidden = playerAt(h, c, 27 * Math.cos(a), 27 * Math.sin(a)); // healed every tick: the rise's rain aims at them too
        ServerPlayer open = playerAt(h, c, 27, 0); // between pillars 7 and 0
        SunHerald boss = bossAt(h, Stars.HERALD.get(), c, 0, 0, 0);
        BossClock clock = BossClock.of(h, boss);
        pin(h, boss, p);
        AiRuleTests.idle(boss);
        discardMinions(h, boss); // SunHeraldTests.clearMinions
        double[] highest = {0};
        h.onEachTick(() -> highest[0] = Math.max(highest[0], boss.getY() - c.getY()));
        clock.at(3, () -> {
            Vec3 core = boss.position().add(0, boss.getBbHeight() / 2, 0);
            CoreTests.eq(h, HitResult.Type.BLOCK, boss.coverBetween(core, hidden).getType(), "a cover pillar hides the player behind it");
            CoreTests.eq(h, HitResult.Type.MISS, boss.coverBetween(core, open).getType(), "the open floor hides nobody");
        });
        clock.at(START, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        clock.at(START + SunHerald.PATCH_DELAY + 4, () -> {
            List<BlockPos> cells = boss.sunFireCells();
            h.assertTrue(cells.size() >= SunHerald.STAGE_PATCHES[1], "patches kindled: " + cells.size() + " cells");
            for (BlockPos cell : cells) {
                h.assertTrue(cell.getY() == c.getY() && level.getBlockState(cell).is(Stars.SUN_FIRE.get()), "sun fire on the floor's top at " + cell);
            }
        });
        int stage3 = START + CelestialBoss.TRANSITION_TICKS + 5;
        clock.at(stage3, () -> boss.setHealth(boss.getMaxHealth() * 0.3f));
        BossAttack rise = boss.attack("heliacal_rise");
        int riseAt = stage3 + CelestialBoss.TRANSITION_TICKS + 5;
        clock.at(riseAt, () -> {
            AiRuleTests.idle(boss);
            highest[0] = 0;
            boss.forceAttack(rise, p);
        });
        clock.at(riseAt + rise.duration() + 4, () -> {
            h.assertTrue(highest[0] > SunHerald.RISE_HEIGHT - 0.5, "it rose its full height under the open sky: " + highest[0]);
            restored(h, boss, before);
            for (int dx = -TrialArena.PILLAR_RADIUS; dx <= TrialArena.PILLAR_RADIUS; dx++) {
                for (int dz = -TrialArena.PILLAR_RADIUS; dz <= TrialArena.PILLAR_RADIUS; dz++) {
                    h.assertFalse(level.getBlockState(c.offset(dx, 0, dz)).is(Stars.SUN_FIRE.get()), "no sun fire left at " + dx + ", " + dz);
                }
            }
            h.succeed();
        });
    }
```

- [ ] **Step 2: Run them**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_arena_(seraph|leviathan|herald):'`
Expected: `All 3 required tests passed :)`. A failure is a finding about the arena (report it, NEEDS_CONTEXT; do not change a boss).

- [ ] **Step 3: The BALANCE note**

In `docs/bosses2/BALANCE.md`, replace `(Task 13 adds the Stars.)` with:

```markdown
- **The Stars in the colosseum (Task 13).** Seraph: 3 pillars round it. Leviathan: no rim (the floor's edge is 40 out),
  12 rifts on the ring of the floor instead (Task 7), no block changed. Herald: its patches burn on the floor's top; its
  rise climbs the full 8 (56 clear); a cover pillar blocks its core's line to a player behind it (the supernova), the open
  floor does not. Every edit restored after the boss's removal.
```

- [ ] **Step 4: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 38> required tests passed :)`.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/celestialascent/test/TrialArenaMechanicsTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2b: the Stars' arena mechanics in the colosseum (Seraph pillars, the Leviathan's ring of rifts, the Herald's fire, rise and cover)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 6: the run

### Task 14: Starting a run

**Files:**
- Create: `trial/TrialStart.java`
- Modify: `test/TrialTestKit.java` (the altar, a run in a test), `datagen/LangGen.java`, `datagen/LangGenDe.java` (the refusals)
- Generated: the two lang files
- Test: `test/TrialRunTests.java`

Decisions D4 to D7: the start is validated (the switch, the dimension, a run already at this altar, the starter already in a run, the rush's unlock, the tier cap, the cost, a free slot), then the arena is placed at the run's slot (refused, nothing taken, if the template is missing), the starter pays (the taken stacks kept for a refund), the arena's chunks are force-loaded, the run is created (`ARRIVING` until now + the arrival time) and the roster is teleported onto the arrival pad facing north. The roster is the starter and every other player within 8 blocks of the altar in its level who is alive, not a spectator and not in a run. A refusal is an action-bar line naming why (for a cost: what is missing) and takes nothing. `tryStart` takes the arena's level (`server.getLevel(Travel.TRIAL)` in the game, the test overworld in GameTests), the grid and the timings, so the tests run the real start.

- [ ] **Step 1: The test kit's run helpers**

In `test/TrialTestKit.java` add the imports `com.celestialascent.boss.CelestialBoss`, `com.celestialascent.boss.ascension.AscensionItems`, `com.celestialascent.boss.ascension.AscensionTier`, `com.celestialascent.trial.PendingItems`, `com.celestialascent.trial.TrialItems`, `com.celestialascent.trial.TrialRun`, `com.celestialascent.trial.TrialRuns`, `com.celestialascent.trial.TrialStart`, `com.celestialascent.trial.TrialTimings`, `net.minecraft.core.GlobalPos`, `net.minecraft.server.MinecraftServer`, `net.minecraft.world.item.ItemStack`, `org.jetbrains.annotations.Nullable`, and add:

```java
    /** The run tests' own grids (after the arena tests' 0 to 10). */
    static final int K_START_ROSTER = 11, K_START_REFUSALS = 12, K_START_TIER3 = 13, K_START_CREATIVE = 14;

    /** A Trial Altar on the test's floor at helper (8, 2, 8), facing north; its global position. */
    static GlobalPos altar(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 8);
        h.setBlock(rel, TrialItems.TRIAL_ALTAR.get().defaultBlockState());
        return GlobalPos.of(h.getLevel().dimension(), h.absolutePos(rel));
    }

    /** Gives the player {@code n} Ascension Seals. */
    static void seals(ServerPlayer p, int n) {
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), n));
    }

    /**
     * Starts a run from {@code altar} with the arena in the test overworld on test {@code k}'s grid and the fast timings
     * (TrialStart.tryStart, as the altar's menu does); its chunks ticking, its ground held, and the run taken away when
     * the test ends. Null if refused.
     */
    static @Nullable TrialRun start(GameTestHelper h, ServerPlayer starter, GlobalPos altar, Rush rush, AscensionTier tier, int k) {
        TrialRun run = TrialStart.tryStart(starter, altar, h.getLevel(), rush, tier, grid(k), TrialTimings.FAST);
        if (run != null) {
            BlockPos c = run.centre();
            CoreTests.untilTheyTick(h.getLevel(), c.getX() >> 4, c.getZ() >> 4, 2); // only forced chunks (TrialTestKit.arena)
            FailedTestCleanup.holdGround(h, TrialArena.box(c));
            afterTest(h, () -> endRun(h, run));
        }
        return run;
    }

    /** A test's run taken away: its boss and bar gone, the run removed, its arena cleared, its players' pending returns and items dropped. */
    static void endRun(GameTestHelper h, TrialRun run) {
        MinecraftServer server = h.getLevel().getServer();
        TrialRuns runs = TrialRuns.get(server);
        if (runs.byId(run.id()) != null) {
            CelestialBoss boss = run.currentBoss(h.getLevel());
            if (boss != null) boss.discard();
            run.bar().removeAllPlayers();
            runs.remove(runs.byId(run.id()));
        }
        clearArena(h.getLevel(), run.centre());
        for (UUID id : run.roster()) {
            runs.takePendingReturn(id);
            PendingItems.get(server).take(id);
        }
    }
```

- [ ] **Step 2: Write the failing tests**

Create `test/TrialRunTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;

/** A run of the Trial (B2b spec §3, decisions D4 to D8, D13): the start, the bosses one after another, the pause, the win, the failure. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialRunTests {
    private TrialRunTests() {}

    /** Decisions D4 to D7: paid, the roster within 8 (not the far player, not the spectator), the slot, the arena, the pad, ARRIVING. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_roster", timeoutTicks = 100)
    public static void startTakesTheRosterToItsArena(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(12.5, 2, 8.5));
        ServerPlayer far = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 18.5));
        ServerPlayer watcher = TrialTestKit.playerOnFloor(h, new Vec3(5.5, 2, 8.5));
        watcher.setGameMode(GameType.SPECTATOR);
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        TrialRun run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_ROSTER);
        h.assertTrue(run != null, "the run started");
        CoreTests.eq(h, 0, AscensionAltar.seals(starter), "three seals paid");
        h.assertTrue(TrialSaveTests.same(List.of(new ItemStack(AscensionItems.SEAL.get(), 3)), run.paid()), "what was paid is kept");
        CoreTests.eq(h, starter.getUUID(), run.starter(), "the starter");
        CoreTests.eq(h, Set.of(starter.getUUID(), friend.getUUID()), run.roster(), "the starter and the friend within 8; not the far player, not the spectator");
        CoreTests.eq(h, run.roster(), run.active(), "everyone starts active");
        CoreTests.eq(h, TrialTestKit.grid(TrialTestKit.K_START_ROSTER).centre(run.slot()), run.centre(), "the centre of its slot");
        h.assertTrue(TrialRuns.get(level.getServer()).at(altar) == run, "keyed by its altar");
        for (ServerPlayer p : List.of(starter, friend)) {
            h.assertTrue(p.position().distanceTo(TrialArena.arrival(run.centre(), 0)) < 3, "on the arrival pad: " + p.position());
            CoreTests.eq(h, 180f, p.getYRot(), "facing north, the arena's middle ahead");
        }
        h.assertTrue(far.position().distanceTo(h.absoluteVec(new Vec3(8.5, 2, 18.5))) < 0.01, "the far player stays");
        h.assertTrue(level.getBlockState(run.centre().below()).is(TrialItems.TRIAL_STONE.get())
                && level.getBlockState(run.centre().offset(TrialArena.BEACON)).is(TrialItems.RETURN_BEACON.get()), "the colosseum placed");
        h.assertTrue(level.getForcedChunks().contains(ChunkPos.asLong(run.centre().getX() >> 4, run.centre().getZ() >> 4)), "its chunks force-loaded");
        CoreTests.eq(h, TrialRun.Phase.ARRIVING, run.phase(), "arriving");
        CoreTests.eq(h, level.getGameTime() + TrialTimings.FAST.arrival(), run.deadline(), "until the arrival time is up");
        h.succeed();
    }

    /** Decision D4 and D6: every refusal names why and takes nothing; one run per altar; one run per player. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_refusals", timeoutTicks = 100)
    public static void refusalsTakeNothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        h.assertTrue(TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS) == null, "a locked rush");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.locked"), "refused as locked");
        TrialTestKit.unlock(p, Rush.STARS, 0);
        h.assertTrue(TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.III, TrialTestKit.K_START_REFUSALS) == null, "tier III, II open");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.tier"), "refused for its tier");
        h.assertTrue(TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS) == null, "no seals");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.missing"), "refused for what is missing");
        h.assertTrue(TrialRuns.get(level.getServer()).at(altar) == null, "no run");
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_START_REFUSALS);
        h.assertTrue(run != null, "paid: it starts");
        ServerPlayer q = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 11.5));
        TrialTestKit.unlock(q, Rush.STARS, 0);
        TrialTestKit.seals(q, 3);
        h.assertTrue(TrialStart.tryStart(q, altar, level, Rush.STARS, AscensionTier.I, TrialTestKit.grid(TrialTestKit.K_START_REFUSALS), TrialTimings.FAST) == null,
                "one run per altar");
        h.assertTrue(Bosses2Tests.received(q, "trial.celestialascent.refuse.running"), "refused: a run is going here");
        CoreTests.eq(h, 3, AscensionAltar.seals(q), "nothing taken");
        BlockPos otherRel = new BlockPos(2, 2, 2);
        h.setBlock(otherRel, TrialItems.TRIAL_ALTAR.get().defaultBlockState());
        GlobalPos other = GlobalPos.of(level.dimension(), h.absolutePos(otherRel));
        TrialTestKit.seals(p, 3);
        h.assertTrue(TrialStart.tryStart(p, other, level, Rush.STARS, AscensionTier.I, TrialTestKit.grid(TrialTestKit.K_START_REFUSALS), TrialTimings.FAST) == null,
                "a player in a run starts no other");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.in_run"), "refused: already in a Trial");
        h.assertTrue(TrialStart.tryStart(q, other, null, Rush.STARS, AscensionTier.I, TrialTestKit.grid(TrialTestKit.K_START_REFUSALS), TrialTimings.FAST) == null,
                "no trial dimension");
        h.assertTrue(Bosses2Tests.received(q, "trial.celestialascent.refuse.dimension"), "refused: no dimension");
        h.setBlock(otherRel, net.minecraft.world.level.block.Blocks.AIR);
        h.succeed();
    }

    /** Decision D4: from tier III a splitter of each boss on top of the seals; the stacks kept as paid. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_tier3", timeoutTicks = 100)
    public static void tierThreeCostsASplitterOfEachBoss(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 2);
        TrialTestKit.seals(p, 3);
        for (ResourceLocation b : Rush.STARS.bosses()) p.getInventory().add(AscensionItems.splitter(b, 1));
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.III, TrialTestKit.K_START_TIER3);
        h.assertTrue(run != null, "started at tier III");
        CoreTests.eq(h, AscensionTier.III, run.tier(), "the run's tier");
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "the seals paid");
        for (ResourceLocation b : Rush.STARS.bosses()) CoreTests.eq(h, 0, AscensionAltar.splitters(p, b), b + "'s splitter paid");
        CoreTests.eq(h, 6, run.paid().stream().mapToInt(ItemStack::getCount).sum(), "three seals and three splitters kept as paid");
        h.succeed();
    }

    /** Decision D4: a creative starter pays nothing, and the run starts. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_start_creative", timeoutTicks = 100)
    public static void creativeStarterPaysNothing(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 4);
        p.setGameMode(GameType.CREATIVE);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.V, TrialTestKit.K_START_CREATIVE);
        h.assertTrue(run != null, "started at tier V with nothing in hand");
        CoreTests.eq(h, List.of(), run.paid(), "nothing paid");
        CoreTests.eq(h, AscensionTier.V, AscensionProgress.unlocked(p, Rush.STARS.bosses().get(0)), "tier V open at each");
        h.succeed();
    }
}
```

- [ ] **Step 3: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class TrialStart`.

- [ ] **Step 4: Implement `TrialStart`**

Create `trial/TrialStart.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Starting a run of the Trial (B2b spec §3, decisions D4 to D7): the checks, the roster, the arena, the payment, the
 * teleport. The altar's menu calls {@link #tryStart} with the trial dimension, the default grid and timings; GameTests
 * with the test overworld, a far grid and the fast timings.
 */
public final class TrialStart {
    private TrialStart() {}

    /** Players this close to the altar, in its level, go with the starter (spec §3). */
    public static final double ROSTER_RADIUS = 8;

    /** Why {@code starter} cannot start this run now, or null (decisions D4, D6, D17). */
    public static @Nullable Component refusal(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier) {
        TrialRuns runs = TrialRuns.get(starter.server);
        if (!TrialConfig.enabled()) return Component.translatable("trial.celestialascent.refuse.off");
        if (arena == null) return Component.translatable("trial.celestialascent.refuse.dimension");
        if (runs.at(altar) != null) return Component.translatable("trial.celestialascent.refuse.running");
        if (runs.runOf(starter.getUUID()) != null) return Component.translatable("trial.celestialascent.refuse.in_run");
        if (!rush.unlocked(starter)) return Component.translatable("trial.celestialascent.refuse.locked", rush.title(), rush.condition());
        if (tier.number > rush.cap(starter).number) return Component.translatable("trial.celestialascent.refuse.tier", tier.title());
        if (!rush.canPay(starter, tier)) return Component.translatable("trial.celestialascent.refuse.missing", rush.missing(starter, tier));
        if (runs.freeSlot() < 0) return Component.translatable("trial.celestialascent.refuse.full");
        return null;
    }

    /** The roster (decision D5): the starter, then every other player within 8 of the altar in its level, alive, no spectator, in no run. */
    public static List<ServerPlayer> whoGoes(ServerPlayer starter, BlockPos altar) {
        TrialRuns runs = TrialRuns.get(starter.server);
        Vec3 c = Vec3.atCenterOf(altar);
        List<ServerPlayer> out = new ArrayList<>();
        out.add(starter);
        for (ServerPlayer p : starter.serverLevel().getEntitiesOfClass(ServerPlayer.class, new AABB(altar).inflate(ROSTER_RADIUS))) {
            if (p == starter || !p.isAlive() || p.isSpectator() || p.distanceToSqr(c) > ROSTER_RADIUS * ROSTER_RADIUS) continue;
            if (runs.runOf(p.getUUID()) != null) continue;
            out.add(p);
        }
        return out;
    }

    /**
     * Starts a run, or shows the refusal on the starter's action bar and returns null with nothing taken. The arena goes
     * at the lowest free slot of {@code grid} in {@code arena}; the starter pays (what was taken is kept for a refund,
     * decision D15); the arena's chunks stay loaded for the run's life; the roster lands on the arrival pad facing
     * north; the run arrives until now + the arrival time (decision D7).
     */
    public static @Nullable TrialRun tryStart(ServerPlayer starter, GlobalPos altar, @Nullable ServerLevel arena, Rush rush, AscensionTier tier,
                                              TrialArena.Grid grid, TrialTimings timings) {
        TrialRuns runs = TrialRuns.get(starter.server);
        Component no = refusal(starter, altar, arena, rush, tier);
        if (no == null && !TrialArena.place(arena, grid.centre(runs.freeSlot()))) no = Component.translatable("trial.celestialascent.refuse.arena");
        if (no != null) {
            starter.displayClientMessage(no.copy().withStyle(ChatFormatting.RED), true);
            return null;
        }
        int slot = runs.freeSlot();
        BlockPos centre = grid.centre(slot);
        List<ServerPlayer> going = whoGoes(starter, altar.pos());
        List<ItemStack> paid = rush.pay(starter, tier);
        TrialArena.force(arena, centre, true);
        List<UUID> roster = going.stream().map(Entity::getUUID).toList();
        TrialRun run = new TrialRun(UUID.randomUUID(), altar, arena.dimension(), slot, centre, rush, tier, timings, starter.getUUID(), paid, roster,
                arena.getGameTime() + timings.arrival());
        runs.add(run); // before the teleport: a change of level into the run's own is no leaving (TrialEvents)
        for (int i = 0; i < going.size(); i++) {
            Vec3 at = TrialArena.arrival(centre, i);
            ServerPlayer p = going.get(i);
            p.teleportTo(arena, at.x, at.y, at.z, 180f, 0f);
            p.resetFallDistance();
        }
        return run;
    }
}
```

- [ ] **Step 5: The refusals' texts**

In `datagen/LangGen.java`, append to `trial()`:

```java
        add("trial.celestialascent.refuse.off", "The Trial is off on this server.");
        add("trial.celestialascent.refuse.dimension", "This server has no Trial dimension.");
        add("trial.celestialascent.refuse.running", "A Trial is already running at this altar.");
        add("trial.celestialascent.refuse.in_run", "You are already in a Trial.");
        add("trial.celestialascent.refuse.locked", "%s is locked: %s");
        add("trial.celestialascent.refuse.tier", "You have not unlocked %s for this rush.");
        add("trial.celestialascent.refuse.missing", "Missing: %s");
        add("trial.celestialascent.refuse.full", "Every arena of the Trial is in use.");
        add("trial.celestialascent.refuse.arena", "The Trial's arena could not be built.");
```

In `datagen/LangGenDe.java`, append to `trial()`:

```java
        de("trial.celestialascent.refuse.off", "Die Prüfung ist auf diesem Server abgeschaltet.");
        de("trial.celestialascent.refuse.dimension", "Dieser Server hat keine Prüfungsdimension.");
        de("trial.celestialascent.refuse.running", "An diesem Altar läuft bereits eine Prüfung.");
        de("trial.celestialascent.refuse.in_run", "Du bist bereits in einer Prüfung.");
        de("trial.celestialascent.refuse.locked", "%s ist gesperrt: %s");
        de("trial.celestialascent.refuse.tier", "Du hast %s für diesen Ansturm nicht freigeschaltet.");
        de("trial.celestialascent.refuse.missing", "Es fehlt: %s");
        de("trial.celestialascent.refuse.full", "Alle Arenen der Prüfung sind belegt.");
        de("trial.celestialascent.refuse.arena", "Die Arena der Prüfung konnte nicht gebaut werden.");
```

Run: `./gradlew runData`. Expected changes besides the sources: the two lang files.

- [ ] **Step 6: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_start_'`
Expected: `All 4 required tests passed :)`. (No run steps yet: the tick comes in Task 15. The kit's `endRun` removes each test's run.)

- [ ] **Step 7: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 42> required tests passed :)`.

- [ ] **Step 8: Commit**

```bash
git add src/main/java/com/celestialascent/trial/TrialStart.java src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/TrialRunTests.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2b: starting a run (checks, roster within 8, arena at a free slot, payment kept for a refund, the arrival pad)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 15: The flow: bosses, pause, win, return, failure

**Files:**
- Create: `trial/TrialFlow.java`, `trial/TrialEvents.java`
- Modify: `trial/TrialRecords.java` (`time`), `test/TrialTestKit.java` (grids), `datagen/LangGen.java`, `datagen/LangGenDe.java` (bar, win, failure, the time)
- Generated: the two lang files
- Test: `test/TrialRunTests.java` (three tests added)

Decisions D7, D8, D10, D13: every server tick steps every run. First it drops the active players who are gone (offline, in another level, dead, a spectator, out of the arena's box). With nobody left the run fails (the current boss discarded, its edits restored with it; the arena swept; the chunks let go; the slot freed; the costs spent; the roster told), or, after a win, simply ends. Then by phase: `ARRIVING` until its deadline, then the first boss spawns at C (with its tier, the rush flag and home C; the run's clock starts); `FIGHT` until the boss's removal after its death (its death recorded at `LivingDeathEvent`, priority LOWEST, uncancelled: the death scene plays, and its `remove()` restores the edits and discards its minions), then either `PAUSE` (300 ticks from the removal: every active player below half health healed to half, effects kept; the arena swept) and the next boss, or after the last boss the win (the time is the last boss's death minus the first boss's spawn, pauses included; `RETURNING` for 600 ticks, then everyone still in the arena goes back to the altar: next to it while it stands, else to their respawn point). A boss gone without a death (discarded) comes again after 40 ticks, and a boss type no longer registered counts as beaten; both log a warning (coordinator answer 7). At the last boss's death the players then active are held as its winners (decision F: "in the arena and alive when the last boss died"), paid at its removal. The run's own vanilla boss bar (decision D7; no custom payload) reads "First: Astral Seraph · 5 s", "Next: Nebula Leviathan · 15 s" and "Return in 30 s", counting down, and hides while a boss fights (the boss has its own). Task 19 adds the win's rewards and records; Task 16 the deaths and leaving; Task 17 the stop.

- [ ] **Step 1: Write the failing tests**

In `test/TrialTestKit.java` add the constants

```java
    static final int K_FLOW_SEQUENCE = 15, K_FLOW_FAILURE = 16, K_FLOW_MISSING = 17;
```

Add to `test/TrialRunTests.java` the imports

```java
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialFlow;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;
```

and these tests:

```java
    /**
     * Decisions D7, D8, D10: the bosses come one after another in ladder order at C, each a rush boss of the run at its tier
     * with the short intro (a newcomer watching); the pause heals to half health, sweeps the arena (an item stays) and the
     * bar names the next boss; after the last boss's death the time is recorded and everyone goes back to the altar.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_flow_sequence", timeoutTicks = 300)
    public static void bossesComeOneAfterAnother(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5)); // a newcomer: never defeated a Star boss
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        TrialRun run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.II, TrialTestKit.K_FLOW_SEQUENCE);
        h.assertTrue(run != null, "started");
        List<ResourceLocation> order = new ArrayList<>();
        Set<String> barKeys = new HashSet<>();
        long[] lastKill = {-1};
        boolean[] paused = {false};
        Pig[] pig = {null};
        ItemEntity[] item = {null};
        h.onEachTick(() -> {
            if (TrialRuns.get(level.getServer()).byId(run.id()) == null) return;
            if (run.bar().isVisible() && run.bar().getName().getContents() instanceof TranslatableContents t) barKeys.add(t.getKey());
            if (run.phase() == TrialRun.Phase.PAUSE && !paused[0]) {
                paused[0] = true;
                h.assertTrue(friend.getHealth() >= friend.getMaxHealth() * TrialFlow.HEAL_SHARE - 0.01f, "healed to half: " + friend.getHealth());
                h.assertTrue(pig[0] != null && pig[0].isRemoved(), "the pause swept the mob");
                h.assertFalse(item[0].isRemoved(), "an item stays");
                item[0].discard();
            }
            if (run.phase() != TrialRun.Phase.FIGHT) return;
            h.assertFalse(run.bar().isVisible(), "the run's bar hides while a boss fights");
            CelestialBoss b = run.currentBoss(level);
            if (b == null || !b.isAlive() || b.tickCount < 2) return;
            ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(b.getType());
            order.add(type);
            CoreTests.eq(h, run.id(), b.rushRun(), type + ": a rush boss of this run");
            CoreTests.eq(h, run.centre(), b.home(), type + ": its home is the arena's centre");
            CoreTests.eq(h, AscensionTier.II, b.ascensionTier(), type + ": at the run's tier");
            CoreTests.eq(h, BossScene.INTRO, b.scene(), type + " plays its intro");
            CoreTests.eq(h, CelestialBoss.INTRO_TICKS_SEEN, b.sceneLength(), type + ": the short intro, a newcomer watching");
            if (order.size() == 1) {
                friend.setHealth(4);
                pig[0] = EntityType.PIG.create(level);
                pig[0].moveTo(run.centre().getX() + 6.5, run.centre().getY(), run.centre().getZ() + 6.5);
                level.addFreshEntity(pig[0]);
                item[0] = new ItemEntity(level, run.centre().getX() + 4.5, run.centre().getY(), run.centre().getZ() + 4.5, new ItemStack(Items.DIAMOND));
                level.addFreshEntity(item[0]);
            }
            lastKill[0] = level.getGameTime();
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE); // its death recorded
            b.discard();                                              // its removal at once (no death scene to wait for)
        });
        h.succeedWhen(() -> {
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run is over");
            CoreTests.eq(h, Rush.STARS.bosses(), order, "every boss once, in ladder order");
            h.assertTrue(paused[0], "a pause came between the bosses");
            CoreTests.eq(h, Set.of("trial.celestialascent.bar.first", "trial.celestialascent.bar.next", "trial.celestialascent.bar.return"), barKeys,
                    "the bar's three lines");
            CoreTests.eq(h, lastKill[0] - run.startTick(), run.timeTicks(), "the time: from the first boss's spawn to the last boss's death");
            Vec3 home = TrialAltarBlock.standBeside(level, altar.pos());
            for (ServerPlayer p : List.of(starter, friend)) h.assertTrue(p.position().distanceTo(home) < 1.5, "back at the altar: " + p.position());
            h.assertFalse(level.getForcedChunks().contains(ChunkPos.asLong(run.centre().getX() >> 4, run.centre().getZ() >> 4)), "its chunks let go");
            h.assertTrue(Bosses2Tests.received(starter, "trial.celestialascent.won"), "the win's line");
        });
    }

    /** Decision D13: nobody left in the arena while bosses remain: the run fails, its boss goes, the costs are spent, the roster is told. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_flow_failure", timeoutTicks = 200)
    public static void runFailsWhenNobodyIsLeft(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_FLOW_FAILURE);
        CelestialBoss[] boss = {null};
        h.onEachTick(() -> {
            if (boss[0] != null || run.phase() != TrialRun.Phase.FIGHT || run.currentBoss(level) == null) return;
            boss[0] = run.currentBoss(level);
            Vec3 away = h.absoluteVec(new Vec3(8.5, 2, 3.5));
            p.teleportTo(away.x, away.y, away.z); // out of the arena in the same level
        });
        h.succeedWhen(() -> {
            h.assertTrue(boss[0] != null, "the player left during a fight");
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run failed");
            h.assertTrue(boss[0].isRemoved(), "its boss is gone");
            CoreTests.eq(h, 0, AscensionAltar.seals(p), "the costs are spent");
            CoreTests.eq(h, List.of(), PendingItems.get(level.getServer()).of(p.getUUID()), "and not refunded");
            h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.failed"), "the roster is told");
            h.assertFalse(level.getForcedChunks().contains(ChunkPos.asLong(run.centre().getX() >> 4, run.centre().getZ() >> 4)), "its chunks let go");
        });
    }

    /** A boss gone without a death (discarded) comes again after TrialFlow.MISSING_TICKS: the same boss, a new entity. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_flow_missing", timeoutTicks = 200)
    public static void bossGoneWithoutADeathComesAgain(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_FLOW_MISSING);
        UUID[] first = {null};
        h.onEachTick(() -> {
            if (first[0] != null || run.phase() != TrialRun.Phase.FIGHT) return;
            CelestialBoss b = run.currentBoss(level);
            if (b == null) return;
            first[0] = b.getUUID();
            b.discard();
        });
        h.succeedWhen(() -> {
            h.assertTrue(first[0] != null, "the first boss came and went");
            CelestialBoss again = run.currentBoss(level);
            h.assertTrue(again != null && !again.getUUID().equals(first[0]), "a boss is there again");
            CoreTests.eq(h, 0, run.bossIndex(), "still the first boss of the rush");
            CoreTests.eq(h, Rush.STARS.bosses().get(0), BuiltInRegistries.ENTITY_TYPE.getKey(again.getType()), "the Astral Seraph again");
        });
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class TrialFlow`.

- [ ] **Step 3: The time in the reader's language**

In `trial/TrialRecords.java` add the imports `net.minecraft.network.chat.Component` and `net.minecraft.network.chat.MutableComponent`, and after `format` add:

```java
    /** A time for the chat and the menu in the reader's language: "12:34.5", in German "12:34,5" (key trial.celestialascent.time). */
    public static MutableComponent time(long ticks) {
        long tenths = Math.max(0, ticks) / 2;
        return Component.translatable("trial.celestialascent.time", tenths / 600, String.format(Locale.ROOT, "%02d", (tenths / 10) % 60), tenths % 10);
    }
```

- [ ] **Step 4: Implement `TrialFlow`**

Create `trial/TrialFlow.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.boss.CelestialBoss;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * The Trial's flow (B2b spec §3, decisions D7 to D10, D13): every server tick steps every run through its phases,
 * spawns its bosses one after another, pauses between them, ends it with a win, a failure or (Task 17) an abort, and
 * keeps its boss bar. Players leave through {@link #leave}.
 */
public final class TrialFlow {
    private TrialFlow() {}

    /** At a pause every active player below this share of their max health is set to it (spec §3: at least 50 %; effects stay). */
    public static final float HEAL_SHARE = 0.5f;
    /** A run's boss gone without a death (discarded) for this many ticks comes again. */
    public static final int MISSING_TICKS = 40;
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Steps every run (TrialEvents, every server tick). */
    public static void tick(MinecraftServer server) {
        TrialRuns runs = TrialRuns.get(server);
        List<TrialRun> all = runs.runs();
        if (all.isEmpty()) return;
        for (TrialRun run : all) step(server, runs, run);
        runs.setDirty();
    }

    static void step(MinecraftServer server, TrialRuns runs, TrialRun run) {
        ServerLevel level = server.getLevel(run.level());
        if (level == null) { // its level is gone (a datapack removed): the run cannot go on
            end(server, run);
            return;
        }
        long now = level.getGameTime();
        for (UUID id : List.copyOf(run.active())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null || p.level() != level || !p.isAlive() || p.isSpectator() || !TrialArena.inside(run.centre(), p.position())) run.leave(id);
        }
        if (run.active().isEmpty()) {
            if (run.phase() == TrialRun.Phase.RETURNING) end(server, run);
            else fail(server, run);
            return;
        }
        switch (run.phase()) {
            case ARRIVING -> {
                if (now >= run.deadline()) spawnBoss(level, run, now);
            }
            case FIGHT -> fight(server, level, run, now);
            case PAUSE -> {
                if (now >= run.deadline()) {
                    run.nextBoss();
                    spawnBoss(level, run, now);
                }
            }
            case RETURNING -> {
                if (now >= run.deadline()) {
                    sendHome(server, run);
                    end(server, run);
                    return;
                }
            }
        }
        if (runs.byId(run.id()) != null) syncBar(server, run, now);
    }

    /** FIGHT: wait for the boss's removal after its death; then the pause or, after the last, the win. */
    private static void fight(MinecraftServer server, ServerLevel level, TrialRun run, long now) {
        CelestialBoss boss = run.currentBoss(level);
        if (boss != null && !boss.isRemoved()) { // fighting, or its death scene playing
            run.seen(now);
            return;
        }
        if (run.deathTick() >= 0) {
            if (run.lastBoss()) win(server, level, run, now);
            else pause(level, run, now);
        } else if (now - run.lastSeen() > MISSING_TICKS) {
            LOGGER.warn("Trial run {}: boss {} gone without a death, spawning it again", run.id(), run.bossType());
            spawnBoss(level, run, now); // gone without a death: it comes again
        }
    }

    /** The boss of the run's index at C, facing the arrival pad, at the run's tier, a rush boss of the run with home C (decision E). */
    static void spawnBoss(ServerLevel level, TrialRun run, long now) {
        ResourceLocation id = run.bossType();
        Entity e = BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(t -> t.create(level)).orElse(null);
        if (!(e instanceof CelestialBoss boss)) { // a boss no longer registered (a removed mod's): counted as beaten
            LOGGER.warn("Trial run {}: boss {} is not registered, counted as beaten", run.id(), id);
            run.fighting(UUID.randomUUID(), now);
            run.died(now);
            return;
        }
        BlockPos c = run.centre();
        boss.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0f, 0f);
        boss.setAscensionTier(run.tier());
        boss.setHome(c);
        boss.setRushRun(run.id());
        run.fighting(boss.getUUID(), now); // before it joins: the join check (TrialEvents) knows it
        level.addFreshEntity(boss);
    }

    /** The pause (spec §3): until now + the pause; the arena swept (decision D10); every active player at least at half health. */
    static void pause(ServerLevel level, TrialRun run, long now) {
        run.pausing(now + run.timings().pause());
        TrialArena.sweep(level, run.centre());
        for (ServerPlayer p : online(level.getServer(), run.active())) {
            if (p.getHealth() < p.getMaxHealth() * HEAL_SHARE) p.setHealth(p.getMaxHealth() * HEAL_SHARE);
        }
    }

    /** The last boss died: the time (decision D8), RETURNING, the arena swept, the win's line. */
    static void win(MinecraftServer server, ServerLevel level, TrialRun run, long now) {
        long ticks = Math.max(0, (run.deathTick() >= 0 ? run.deathTick() : now) - run.startTick());
        run.won(ticks, now + run.timings().returning());
        TrialArena.sweep(level, run.centre());
        List<ServerPlayer> winners = online(server, run.winners());
        Component line = Component.translatable("trial.celestialascent.won", run.rush().title(), run.tier().title(), TrialRecords.time(ticks))
                .withStyle(ChatFormatting.GOLD);
        for (ServerPlayer p : winners) p.sendSystemMessage(line);
    }

    /** Nobody is left while bosses remain (decision D13): the roster told, the run ended; the costs are spent. */
    public static void fail(MinecraftServer server, TrialRun run) {
        Component line = Component.translatable("trial.celestialascent.failed", run.rush().title()).withStyle(ChatFormatting.RED);
        for (ServerPlayer p : online(server, run.roster())) p.sendSystemMessage(line);
        end(server, run);
    }

    /** Ends a run: its boss discarded (its edits restored), the arena swept, its chunks let go, its bar gone, its slot freed. */
    public static void end(MinecraftServer server, TrialRun run) {
        ServerLevel level = server.getLevel(run.level());
        if (level != null) {
            CelestialBoss boss = run.currentBoss(level);
            if (boss != null && !boss.isRemoved()) boss.discard();
            TrialArena.sweep(level, run.centre());
            TrialArena.force(level, run.centre(), false);
        }
        run.bar().removeAllPlayers();
        TrialRuns.get(server).remove(run);
    }

    /** After a win's return time: every active player goes back to the altar. */
    private static void sendHome(MinecraftServer server, TrialRun run) {
        for (UUID id : List.copyOf(run.active())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            run.leave(id);
            if (p != null) returnToAltar(p, run.altar());
        }
    }

    /** Puts a player beside the run's altar while it stands (TrialAltarBlock.standBeside), else at their respawn point. */
    public static void returnToAltar(ServerPlayer p, GlobalPos altar) {
        ServerLevel level = p.server.getLevel(altar.dimension());
        if (level != null && level.getBlockState(altar.pos()).getBlock() instanceof TrialAltarBlock) {
            Vec3 at = TrialAltarBlock.standBeside(level, altar.pos());
            p.teleportTo(level, at.x, at.y, at.z, p.getYRot(), p.getXRot());
            p.resetFallDistance();
        } else {
            toRespawnPoint(p);
        }
    }

    /** Puts a player at their respawn point (bed or anchor without using a charge, else the world's spawn). */
    public static void toRespawnPoint(ServerPlayer p) {
        DimensionTransition t = p.findRespawnPositionAndUseSpawnBlock(true, DimensionTransition.DO_NOTHING);
        p.teleportTo(t.newLevel(), t.pos().x, t.pos().y, t.pos().z, t.yRot(), t.xRot());
        p.resetFallDistance();
    }

    /** A rush boss died (TrialEvents, LivingDeathEvent at LOWEST, uncancelled): its run notes the time, and after the last boss its winners. */
    public static void onBossDeath(CelestialBoss boss) {
        if (!(boss.level() instanceof ServerLevel level)) return;
        TrialRuns runs = TrialRuns.get(level.getServer());
        TrialRun run = runs.byId(boss.rushRun());
        if (run == null || !boss.getUUID().equals(run.bossId())) return;
        run.died(level.getGameTime());
        if (run.lastBoss()) run.holdWinners(); // decision F: those active as it dies win, whatever its death scene brings
        runs.setDirty();
    }

    /** The run's bar for its active players: the first boss, the next one, the return, counting down; hidden in a fight. */
    static void syncBar(MinecraftServer server, TrialRun run, long now) {
        ServerBossEvent bar = run.bar();
        for (ServerPlayer p : List.copyOf(bar.getPlayers())) if (!run.isActive(p.getUUID())) bar.removePlayer(p);
        for (ServerPlayer p : online(server, run.active())) if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
        long left = Math.max(0, run.deadline() - now);
        int seconds = (int) ((left + 19) / 20);
        switch (run.phase()) {
            case ARRIVING -> show(bar, Component.translatable("trial.celestialascent.bar.first", bossName(run.bossType()), seconds), left, run.timings().arrival());
            case PAUSE -> {
                ResourceLocation next = run.nextBossType();
                show(bar, Component.translatable("trial.celestialascent.bar.next", bossName(next != null ? next : run.bossType()), seconds), left,
                        run.timings().pause());
            }
            case RETURNING -> show(bar, Component.translatable("trial.celestialascent.bar.return", seconds), left, run.timings().returning());
            case FIGHT -> bar.setVisible(false);
        }
    }

    private static void show(ServerBossEvent bar, Component name, long left, int total) {
        bar.setName(name);
        bar.setProgress(Mth.clamp(left / (float) Math.max(1, total), 0f, 1f));
        bar.setVisible(true);
    }

    static Component bossName(ResourceLocation boss) {
        return Component.translatable("entity." + boss.getNamespace() + "." + boss.getPath());
    }

    /** The online players among these ids. */
    static List<ServerPlayer> online(MinecraftServer server, Collection<UUID> ids) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : ids) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) out.add(p);
        }
        return out;
    }
}
```

- [ ] **Step 5: Implement `TrialEvents`**

Create `trial/TrialEvents.java` (Tasks 16, 17 and 22 add to it):

```java
package com.celestialascent.trial;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The Trial's listeners (B2b decision J): the tick, deaths; later the respawn, login and logout, the stop, the no-building rule. */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class TrialEvents {
    private TrialEvents() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post e) {
        TrialFlow.tick(e.getServer());
    }

    /** Last, and only if no listener cancelled the death: a rush boss's death is noted by its run. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof CelestialBoss boss && boss.inRush()) TrialFlow.onBossDeath(boss);
    }
}
```

- [ ] **Step 6: The texts**

In `datagen/LangGen.java`, append to `trial()`:

```java
        add("trial.celestialascent.time", "%s:%s.%s");
        add("trial.celestialascent.bar.first", "First: %s · %s s");
        add("trial.celestialascent.bar.next", "Next: %s · %s s");
        add("trial.celestialascent.bar.return", "Return in %s s");
        add("trial.celestialascent.won", "%s won at %s in %s.");
        add("trial.celestialascent.failed", "The Trial failed (%s): nobody is left in the arena, and its costs are spent.");
```

In `datagen/LangGenDe.java`, append to `trial()`:

```java
        de("trial.celestialascent.time", "%s:%s,%s");
        de("trial.celestialascent.bar.first", "Zuerst: %s · %s s");
        de("trial.celestialascent.bar.next", "Als Nächstes: %s · %s s");
        de("trial.celestialascent.bar.return", "Rückkehr in %s s");
        de("trial.celestialascent.won", "%s auf %s in %s gewonnen.");
        de("trial.celestialascent.failed", "Die Prüfung ist gescheitert (%s): Niemand ist mehr in der Arena, und ihre Kosten sind verbraucht.");
```

Run: `./gradlew runData`. Expected changes besides the sources: the two lang files.

- [ ] **Step 7: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_(start|flow)_'`
Expected: `All 7 required tests passed :)` (Task 14's four, which now step too, and these three).

- [ ] **Step 8: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 45> required tests passed :)`.

- [ ] **Step 9: Commit**

```bash
git add src/main/java/com/celestialascent/trial src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/TrialRunTests.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2b: the run's flow (bosses one after another, the pause's heal and sweep, the win's time and return, failure, the run's bar)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 16: Death, leaving and the no-building rule

**Files:**
- Modify: `trial/TrialEvents.java` (deaths of players, respawn position, respawn, logout, login, level change, the no-building rule), `trial/TrialFlow.java` (`leave`), `trial/TrialRuns.java` (`arenaAt`), `test/TrialTestKit.java` (grids, `login`), `datagen/LangGen.java`, `datagen/LangGenDe.java` (the return's line)
- Generated: the two lang files
- Test: `test/TrialRuleTests.java`

Decisions D9, D11, D12. A player who dies in a run (at `LivingDeathEvent`, priority LOWEST, only if no listener cancelled it) keeps everything: every slot by index and the XP go into the `TrialStash` (copied on death), the inventory is cleared and the XP set to 0, so nothing drops whatever `keepInventory` says; they are out of the run. At `PlayerRespawnPositionEvent` they respawn next to the run's altar while it is still a Trial Altar (else at their normal respawn point); at `PlayerRespawnEvent` the stash goes back (the same slots where free). A run's player who logs out or changes level by any means is out; one who logged out gets a pending return (saved) and is put at the altar at their next login (its respawn point if the altar is gone); any player who logs in inside the trial dimension without a run goes to their respawn point (a crash); items owed are delivered at the login, or, for a player who logs in dead (they quit on the death screen), at the respawn: `welcome` skips a dead player and the respawn runs it (a dead player's inventory is lost with the respawn). The no-building rule: no player but a creative one breaks or places blocks, or empties a bucket, in the trial dimension (there is no bucket event in NeoForge 21.1: the bucket's right-click is cancelled); boss edits are no player actions and stay. The rule also covers a running arena's box in any level, which is the same in the game (arenas are only in the trial dimension) and makes it testable in the GameTest overworld (coordinator answer 4).

- [ ] **Step 1: Write the failing tests**

In `test/TrialTestKit.java` add the imports `com.mojang.authlib.GameProfile`, `io.netty.channel.embedded.EmbeddedChannel`, `net.minecraft.network.Connection`, `net.minecraft.network.protocol.PacketFlow`, `net.minecraft.server.network.CommonListenerCookie`, the constants

```java
    static final int K_DEATH = 18, K_DEATH_GONE = 19, K_LOGOUT = 20, K_LEVEL = 21, K_BUILD = 22;
```

and

```java
    /** Logs a profile in again (Bosses2Tests.survivalPlayer's connection): the saved player loads, PlayerLoggedInEvent fires. */
    static ServerPlayer login(GameTestHelper h, GameProfile profile) {
        var server = h.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer p = new ServerPlayer(server, h.getLevel(), profile, cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        UUID id = p.getUUID();
        afterTest(h, () -> removePlayer(h, id));
        return p;
    }
```

Create `test/TrialRuleTests.java` (Task 17 adds to it):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialEvents;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStash;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;

/** The Trial's rules (B2b decisions D9, D11, D12, D14, D15, D17): death, leaving, no building, the stop, the beacon, the switch. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialRuleTests {
    private TrialRuleTests() {}

    /** A Stars run at tier I from the test's altar with its starter and a friend, on grid {@code k}. */
    static TrialRun runWithFriend(GameTestHelper h, GlobalPos altar, ServerPlayer starter, ServerPlayer friend, int k) {
        TrialTestKit.unlock(starter, Rush.STARS, 0);
        TrialTestKit.seals(starter, 3);
        TrialRun run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.I, k);
        h.assertTrue(run != null && run.isActive(friend.getUUID()), "the run started with the friend");
        return run;
    }

    /** Decision D11: a death in a run drops nothing, keeps every slot and the XP, respawns beside the altar; the others fight on. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_death_keeps", timeoutTicks = 100)
    public static void deathInARunKeepsEverything(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_DEATH);
        Inventory inv = p.getInventory();
        inv.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        inv.setItem(39, new ItemStack(Items.DIAMOND_HELMET));
        inv.setItem(40, new ItemStack(Items.SHIELD));
        p.experienceLevel = 5;
        p.totalExperience = 55;
        BlockPos died = p.blockPosition();
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(p.isDeadOrDying(), "the player died");
        h.assertTrue(inv.isEmpty(), "nothing left in the inventory to drop");
        CoreTests.eq(h, 0, level.getEntitiesOfClass(ItemEntity.class, new AABB(died).inflate(4)).size(), "nothing dropped");
        CoreTests.eq(h, 0, level.getEntitiesOfClass(ExperienceOrb.class, new AABB(died).inflate(4)).size(), "no XP dropped");
        CoreTests.eq(h, Optional.of(altar), TrialStash.get(p).altar(), "kept with the run's altar");
        h.assertFalse(run.isActive(p.getUUID()), "out of the run");
        h.assertTrue(run.isActive(friend.getUUID()) && TrialRuns.get(level.getServer()).byId(run.id()) != null, "the others fight on");
        ServerPlayer back = level.getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        h.assertTrue(back.level() == level && back.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01,
                "respawned beside the altar: " + back.position());
        Inventory now = back.getInventory();
        h.assertTrue(now.getItem(0).is(Items.DIAMOND_SWORD) && now.getItem(39).is(Items.DIAMOND_HELMET) && now.getItem(40).is(Items.SHIELD),
                "every stack back in its own slot");
        CoreTests.eq(h, 5, back.experienceLevel, "the XP back");
        h.assertTrue(TrialStash.get(back).isEmpty(), "the stash emptied");
        h.succeed();
    }

    /** Decision D11: with the altar gone the respawn is the normal one; everything comes back all the same. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_death_altar_gone", timeoutTicks = 100)
    public static void deathWithTheAltarGoneRespawnsAsUsual(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        runWithFriend(h, altar, p, friend, TrialTestKit.K_DEATH_GONE);
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        Vec3 beside = TrialAltarBlock.standBeside(level, altar.pos());
        h.setBlock(new BlockPos(8, 2, 8), Blocks.AIR); // the altar is gone
        ServerPlayer back = level.getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        h.assertTrue(back.position().distanceTo(beside) > 0.5, "the normal respawn point, not the altar's: " + back.position());
        h.assertTrue(back.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "everything back all the same");
        h.succeed();
    }

    /**
     * Items owed to a player who logs in dead (they quit on the death screen) wait for the respawn: given to the dead
     * player, they would be lost with it (restoreFrom copies an inventory only under keepInventory).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_leave_dead", timeoutTicks = 100)
    public static void owedItemsWaitForTheRespawn(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        PendingItems owed = PendingItems.get(level.getServer());
        owed.add(p.getUUID(), List.of(new ItemStack(AscensionItems.SEAL.get())));
        TrialTestKit.afterTest(h, () -> PendingItems.get(level.getServer()).take(p.getUUID()));
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(p.isDeadOrDying(), "the player is dead, as one who logs in on the death screen");
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(p)); // the login (TrialEvents.welcome)
        CoreTests.eq(h, 0, p.getInventory().countItem(AscensionItems.SEAL.get()), "nothing given to the dead player");
        CoreTests.eq(h, 1, owed.of(p.getUUID()).size(), "still owed");
        ServerPlayer back = level.getServer().getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
        CoreTests.eq(h, 1, back.getInventory().countItem(AscensionItems.SEAL.get()), "handed over at the respawn");
        CoreTests.eq(h, List.of(), owed.of(p.getUUID()), "nothing owed any more");
        h.succeed();
    }

    /** Decision D12: a logout leaves the run with a pending return; the next login puts the player at the altar. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_leave_logout", timeoutTicks = 100)
    public static void logoutReturnsToTheAltarAtTheNextLogin(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_LOGOUT);
        GameProfile profile = friend.getGameProfile();
        level.getServer().getPlayerList().remove(friend);
        h.assertFalse(run.isActive(profile.getId()), "out of the run");
        CoreTests.eq(h, altar, TrialRuns.get(level.getServer()).pendingReturns().get(profile.getId()), "a pending return to the altar");
        h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) != null && run.isActive(p.getUUID()), "the run goes on");
        ServerPlayer again = TrialTestKit.login(h, profile);
        h.assertTrue(again.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back at the altar: " + again.position());
        h.assertFalse(TrialRuns.get(level.getServer()).pendingReturns().containsKey(profile.getId()), "the return is done");
        h.assertTrue(Bosses2Tests.received(again, "trial.celestialascent.returned"), "with a line saying so");
        h.succeed();
    }

    /** Decision D12: a player who goes to another level by any means is out; the run goes on. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_leave_level", timeoutTicks = 100)
    public static void leavingTheLevelLeavesTheRun(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_LEVEL);
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        friend.teleportTo(nether, 0.5, 100, 0.5, 0, 0);
        h.assertTrue(friend.level() == nether, "the friend went to the Nether");
        h.assertFalse(run.isActive(friend.getUUID()), "and is out of the run");
        h.assertTrue(run.isActive(p.getUUID()), "the starter fights on");
        h.succeed();
    }

    /** Decision D9: in an arena no survival player breaks, places or empties a bucket; outside one, or in creative, they may. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_build", timeoutTicks = 100)
    public static void noBuildingInTheArena(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_BUILD);
        BlockPos floor = run.centre().offset(3, -1, 3);
        h.assertTrue(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, floor, level.getBlockState(floor), p)).isCanceled(),
                "a survival player breaks nothing in the arena");
        h.assertTrue(NeoForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(BlockSnapshot.create(level.dimension(), level, floor.above()),
                level.getBlockState(floor), p)).isCanceled(), "nor places a block");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        h.assertTrue(NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(p, InteractionHand.MAIN_HAND)).isCanceled(), "nor empties a bucket");
        ServerPlayer outside = TrialTestKit.playerOnFloor(h, new Vec3(3.5, 2, 3.5));
        BlockPos testFloor = h.absolutePos(new BlockPos(3, 1, 3));
        h.assertFalse(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, testFloor, level.getBlockState(testFloor), outside)).isCanceled(),
                "outside every arena, building is free");
        p.setGameMode(GameType.CREATIVE);
        h.assertFalse(NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, floor, level.getBlockState(floor), p)).isCanceled(), "a creative player may");
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_(death|leave|build)'`
Expected: FAIL: the death drops the inventory (`nothing left in the inventory to drop`), the logout leaves no pending return, the break is not cancelled, the seal owed to a player who logged in dead is not handed over at the respawn (`handed over at the respawn`) (the listeners do not exist yet). (It compiles: the tests use only existing API; the login is the posted event.)

- [ ] **Step 3: `TrialFlow.leave` and `TrialRuns.arenaAt`**

In `trial/TrialFlow.java`, after `onBossDeath` add:

```java
    /** The player leaves the run they are active in, if any (decisions D11, D12, D14): out of it and its bar; {@code home}: back at its altar. */
    public static void leave(ServerPlayer p, boolean home) {
        TrialRuns runs = TrialRuns.get(p.server);
        TrialRun run = runs.runOf(p.getUUID());
        if (run == null) return;
        run.leave(p.getUUID());
        run.bar().removePlayer(p);
        runs.setDirty();
        if (home) returnToAltar(p, run.altar());
    }
```

In `trial/TrialRuns.java` add the imports `net.minecraft.core.BlockPos`, `net.minecraft.world.level.Level`, `net.minecraft.world.phys.Vec3`, and after `freeSlot` add:

```java
    /** Whether a position lies in a running arena of that level (the no-building rule, decision D9). */
    public boolean arenaAt(Level level, BlockPos pos) {
        Vec3 at = Vec3.atCenterOf(pos);
        for (TrialRun r : runs.values()) if (r.level().equals(level.dimension()) && TrialArena.inside(r.centre(), at)) return true;
        return false;
    }
```

- [ ] **Step 4: The listeners**

In `trial/TrialEvents.java`, add the imports

```java
import com.celestialascent.core.Travel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;
import java.util.Optional;
```

replace the method `onDeath` with

```java
    /**
     * Last, and only if no listener cancelled the death: a rush boss's death is noted by its run; a player who dies in a
     * run keeps everything (decision D11: every slot and the XP into the stash, so nothing drops whatever keepInventory
     * says) and is out of it.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof CelestialBoss boss && boss.inRush()) {
            TrialFlow.onBossDeath(boss);
        } else if (e.getEntity() instanceof ServerPlayer p) {
            TrialRun run = TrialRuns.get(p.server).runOf(p.getUUID());
            if (run == null) return;
            TrialStash.stash(p, run.altar());
            TrialFlow.leave(p, false);
        }
    }
```

and add after it:

```java
    /** After a death in a run: the respawn beside the run's altar while it is still a Trial Altar, else the normal one (decision D11). */
    @SubscribeEvent
    public static void onRespawnPosition(PlayerRespawnPositionEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Optional<GlobalPos> altar = TrialStash.get(p).altar();
        if (altar.isEmpty()) return;
        ServerLevel level = p.server.getLevel(altar.get().dimension());
        if (level == null || !(level.getBlockState(altar.get().pos()).getBlock() instanceof TrialAltarBlock)) return;
        Vec3 at = TrialAltarBlock.standBeside(level, altar.get().pos());
        e.setDimensionTransition(new DimensionTransition(level, at, Vec3.ZERO, p.getYRot(), 0f, DimensionTransition.DO_NOTHING));
    }

    /**
     * The respawn: the stash goes back (the same slots where free; the respawn put the player at the altar already, so a
     * pending return from a stop meanwhile is dropped), then what a login does for a player who logged in dead.
     */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.isEndConquered()) return;
        if (TrialStash.restore(p)) TrialRuns.get(p.server).takePendingReturn(p.getUUID());
        welcome(p); // a pending return, the trial-dimension check, items owed
    }

    /** A run's player who logs out is out, and comes back to its altar at their next login (decision D12). */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        TrialRuns runs = TrialRuns.get(p.server);
        TrialRun run = runs.runOf(p.getUUID());
        if (run == null) return;
        TrialFlow.leave(p, false);
        runs.setPendingReturn(p.getUUID(), run.altar());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) welcome(p);
    }

    /**
     * A login (public: tests call it as the login does): a pending return puts the player at its altar (or their respawn
     * point if it is gone); a player in the trial dimension without a run (a crash) goes to their respawn point; what is
     * owed to them is delivered (decision D15). A player who logs in dead waits: their respawn runs this ({@link #onRespawn}).
     */
    public static void welcome(ServerPlayer p) {
        if (p.isDeadOrDying()) return; // on the death screen: the respawn does it
        TrialRuns runs = TrialRuns.get(p.server);
        GlobalPos back = runs.takePendingReturn(p.getUUID());
        if (back != null) {
            TrialFlow.returnToAltar(p, back);
            p.sendSystemMessage(Component.translatable("trial.celestialascent.returned").withStyle(ChatFormatting.GOLD));
        } else if (Travel.TRIAL.equals(p.level().dimension()) && runs.runOf(p.getUUID()) == null) {
            TrialFlow.toRespawnPoint(p);
        }
        PendingItems.get(p.server).deliver(p);
    }

    /** A run's player who goes to another level by any means is out (decision D12); the start's own teleport goes into the run's level. */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        TrialRun run = TrialRuns.get(p.server).runOf(p.getUUID());
        if (run != null && !e.getTo().equals(run.level())) TrialFlow.leave(p, false);
    }

    /**
     * The no-building rule (decision D9): no player but a creative one breaks or places a block, or empties a bucket, in the
     * trial dimension, nor in a running arena of any level (the GameTests' overworld). Boss edits are no player actions.
     */
    public static boolean buildingRefused(@Nullable Entity who, LevelAccessor level, BlockPos pos) {
        if (!(who instanceof Player p) || p.isCreative() || !(level instanceof ServerLevel sl)) return false;
        return Travel.TRIAL.equals(sl.dimension()) || TrialRuns.get(sl.getServer()).arenaAt(sl, pos);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (buildingRefused(e.getPlayer(), e.getLevel(), e.getPos())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (buildingRefused(e.getEntity(), e.getLevel(), e.getPos())) e.setCanceled(true);
    }

    /** NeoForge 21.1 has no bucket event: the bucket's use is refused. */
    @SubscribeEvent
    public static void onBucket(PlayerInteractEvent.RightClickItem e) {
        if (e.getItemStack().getItem() instanceof BucketItem && buildingRefused(e.getEntity(), e.getLevel(), e.getPos())) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.FAIL);
        }
    }
```

- [ ] **Step 5: The return's line**

In `datagen/LangGen.java`, append to `trial()`:

```java
        add("trial.celestialascent.returned", "You were brought back from the Trial to its altar.");
```

In `datagen/LangGenDe.java`, append to `trial()`:

```java
        de("trial.celestialascent.returned", "Du wurdest aus der Prüfung zu ihrem Altar zurückgebracht.");
```

Run: `./gradlew runData`. Expected changes besides the sources: the two lang files.

- [ ] **Step 6: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_(death|leave|build)'`
Expected: `All 6 required tests passed :)`.

- [ ] **Step 7: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 51> required tests passed :)`.

- [ ] **Step 8: Commit**

```bash
git add src/main/java/com/celestialascent/trial src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/TrialRuleTests.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2b: death in a run keeps everything (respawn at the altar), logout and level change leave it (return at login), no building

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 17: Server stop, crash, the stale boss, the Return Beacon, the switch

**Files:**
- Modify: `trial/TrialFlow.java` (`abortAll`, `abort`, `beacon`; a missing level aborts), `trial/TrialEvents.java` (stopping, started, entity join), `trial/ReturnBeaconBlock.java` (its use), `test/TrialTestKit.java` (grids, `killBossesAsTheyCome`), `datagen/LangGen.java`, `datagen/LangGenDe.java` (the beacon's lines)
- Generated: the two lang files
- Test: `test/TrialRuleTests.java` (six tests added)

Decisions D14, D15, D17. `ServerStoppingEvent` (players still online, levels loaded) aborts every run: its current boss discarded (its edits restored), the starter's paid stacks owed back (`PendingItems`, delivered at the next login; not for a run already won, whose costs bought the win), every rostered player still in the arena given a pending return (they are logged out by the stop right after). A crash skips that event, so runs found at `ServerStartedEvent` are aborted the same way (offline players who were active get the pending return). A rush boss that joins a level while its run is not running it (a chunk reloaded after a crash) is discarded on its next tick (`EntityJoinLevelEvent` and a one-tick `Scheduler.later`, so its `remove()` restores its edits). The Return Beacon: a first use shows "Use the beacon again to give up the Trial" (window: the timings' 100 ticks); a second use within it takes that player out and back to the altar; after a win one use returns at once; the run fails only when nobody is left. A player in the trial dimension without a run who uses it goes to their respawn point. With the switch off the altar refuses new runs; runs already going go on (decision D17).

- [ ] **Step 1: Write the failing tests**

In `test/TrialTestKit.java` add the constants

```java
    static final int K_STOP = 23, K_CRASH = 24, K_BEACON = 25, K_BEACON_WON = 26, K_CONFIG = 27;
```

and

```java
    /** Kills each boss of the run as soon as it has ticked (genericKill: its death recorded), then discards it (no death scene to wait for). */
    static void killBossesAsTheyCome(GameTestHelper h, TrialRun run) {
        h.onEachTick(() -> {
            CelestialBoss b = run.currentBoss(h.getLevel());
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
            b.discard();
        });
    }
```

Add to `test/TrialRuleTests.java` the imports

```java
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.core.ModConfig;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.TrialArena;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.phys.BlockHitResult;
import java.util.Map;
import java.util.UUID;
```

and these tests:

```java
    /** Decision D15: a server stop aborts the run: its boss gone, the starter's costs owed back, everyone in the arena returns at the next login. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_stop_refunds", timeoutTicks = 200)
    public static void serverStopRefundsAndReturns(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialTestKit.unlock(p, Rush.STARS, 2);
        TrialTestKit.seals(p, 3);
        for (ResourceLocation b : Rush.STARS.bosses()) p.getInventory().add(AscensionItems.splitter(b, 1));
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.III, TrialTestKit.K_STOP);
        h.assertTrue(run != null && run.isActive(friend.getUUID()), "started at tier III with the friend");
        List<ItemStack> paid = run.paid();
        CelestialBoss[] boss = {null};
        List<List<ItemStack>> owed = new java.util.ArrayList<>();
        List<Map<UUID, GlobalPos>> returns = new java.util.ArrayList<>();
        h.onEachTick(() -> {
            if (boss[0] != null || run.phase() != TrialRun.Phase.FIGHT || run.currentBoss(level) == null) return;
            boss[0] = run.currentBoss(level);
            TrialEvents.stopping(server); // what ServerStoppingEvent runs (a GameTest cannot stop the server)
            owed.add(PendingItems.get(server).of(p.getUUID()));
            returns.add(Map.copyOf(TrialRuns.get(server).pendingReturns()));
            TrialEvents.welcome(p); // the starter's next login
        });
        h.succeedWhen(() -> {
            h.assertTrue(boss[0] != null, "the stop came during a fight");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run was aborted");
            h.assertTrue(boss[0].isRemoved(), "its boss is gone");
            h.assertTrue(TrialSaveTests.same(paid, owed.get(0)), "what the starter paid was owed back");
            CoreTests.eq(h, altar, returns.get(0).get(p.getUUID()), "the starter had a pending return");
            CoreTests.eq(h, altar, returns.get(0).get(friend.getUUID()), "and so had the friend");
            h.assertTrue(p.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "the login put the starter at the altar");
            CoreTests.eq(h, 3, AscensionAltar.seals(p), "the seals back");
            for (ResourceLocation b : Rush.STARS.bosses()) CoreTests.eq(h, 1, AscensionAltar.splitters(p, b), b + "'s splitter back");
            h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.delivered"), "with a line saying so");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "nothing owed after");
        });
    }

    /** Decision D15: a crash skips the stop; the runs saved come back at the start and are aborted there the same way. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_crash", timeoutTicks = 200)
    public static void runsFoundAtAStartAreAborted(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_CRASH);
        CelestialBoss[] boss = {null};
        h.onEachTick(() -> {
            if (boss[0] != null || run.phase() != TrialRun.Phase.FIGHT || run.currentBoss(level) == null) return;
            boss[0] = run.currentBoss(level);
            // The runs as the crash left them on disk, loaded at the restart, then the start's handler.
            CompoundTag saved = TrialRuns.get(server).save(new CompoundTag(), level.registryAccess());
            server.overworld().getDataStorage().set(TrialRuns.NAME, TrialRuns.load(saved, level.registryAccess()));
            TrialEvents.started(server);
        });
        h.succeedWhen(() -> {
            h.assertTrue(boss[0] != null, "the restart came during a fight");
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the saved run was aborted");
            h.assertTrue(boss[0].isRemoved(), "its boss is gone");
            CoreTests.eq(h, 3, PendingItems.get(server).of(p.getUUID()).stream().mapToInt(ItemStack::getCount).sum(), "the seals owed back");
            CoreTests.eq(h, altar, TrialRuns.get(server).pendingReturns().get(p.getUUID()), "a return at the next login");
        });
    }

    /** Decision D15: a rush boss whose run does not run it (a crash, a chunk loaded late) is discarded as it joins. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_stale", timeoutTicks = 60)
    public static void staleRushBossIsDiscarded(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FrostTitan b = Titans.FROST_TITAN.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(8.5, 2, 8.5));
        b.moveTo(at.x, at.y, at.z, 0, 0);
        b.setRushRun(UUID.randomUUID());
        b.setNoAi(true);
        h.getLevel().addFreshEntity(b);
        h.succeedWhen(() -> h.assertTrue(b.isRemoved(), "the stale rush boss is discarded"));
    }

    /** Decision D14: the beacon's first use asks again; a second use within the window takes that player out, home; the run goes on. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_beacon_give_up", timeoutTicks = 100)
    public static void beaconGivesUpOnTheSecondUse(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        TrialRun run = runWithFriend(h, altar, p, friend, TrialTestKit.K_BEACON);
        BlockPos beacon = run.centre().offset(TrialArena.BEACON);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(beacon), Direction.UP, beacon, false);
        level.getBlockState(beacon).useWithoutItem(level, friend, hit);
        h.assertTrue(run.isActive(friend.getUUID()), "one use: still in");
        h.assertTrue(Bosses2Tests.received(friend, "trial.celestialascent.beacon.confirm"), "asked to use it again");
        level.getBlockState(beacon).useWithoutItem(level, friend, hit);
        h.assertFalse(run.isActive(friend.getUUID()), "the second use within the window: out");
        h.assertTrue(friend.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back at the altar");
        h.assertTrue(run.isActive(p.getUUID()) && TrialRuns.get(level.getServer()).byId(run.id()) != null, "the run goes on with the starter");
        h.succeed();
    }

    /** Decision D14: after a win one use of the beacon returns at once; the run then ends without failing. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_beacon_won", timeoutTicks = 200)
    public static void beaconReturnsAtOnceAfterAWin(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_BEACON_WON);
        TrialTestKit.killBossesAsTheyCome(h, run);
        boolean[] used = {false};
        h.onEachTick(() -> {
            if (used[0] || run.phase() != TrialRun.Phase.RETURNING) return;
            used[0] = true;
            BlockPos beacon = run.centre().offset(TrialArena.BEACON);
            level.getBlockState(beacon).useWithoutItem(level, p, new BlockHitResult(Vec3.atCenterOf(beacon), Direction.UP, beacon, false));
            h.assertFalse(run.isActive(p.getUUID()), "one use after a win: out at once");
            h.assertTrue(p.position().distanceTo(TrialAltarBlock.standBeside(level, altar.pos())) < 0.01, "back at the altar");
        });
        h.succeedWhen(() -> {
            h.assertTrue(used[0], "the beacon was used after the win");
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run ended with nobody left");
            h.assertFalse(Bosses2Tests.received(p, "trial.celestialascent.failed"), "a won run does not fail");
        });
    }

    /** Decision D17: off, the altar starts no run and takes nothing; a run already going goes on. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_config_run", timeoutTicks = 200)
    public static void switchOffRefusesNewRunsOnly(GameTestHelper h) {
        TrialTestKit.afterTest(h, () -> restoreTrial(h.getLevel()));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 6);
        ModConfig.ASCENSION_TRIAL_ENABLED.set(false);
        h.assertTrue(TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_CONFIG) == null, "off: no new run");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.off"), "refused as off");
        CoreTests.eq(h, 6, AscensionAltar.seals(p), "nothing taken");
        ModConfig.ASCENSION_TRIAL_ENABLED.set(true);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_CONFIG);
        h.assertTrue(run != null, "on: it starts");
        ModConfig.ASCENSION_TRIAL_ENABLED.set(false);
        h.succeedWhen(() -> CoreTests.eq(h, TrialRun.Phase.FIGHT, run.phase(), "a run already going goes on with the Trial off"));
    }

    @AfterBatch(batch = "b2b_config_run")
    public static void restoreTrial(ServerLevel level) {
        ModConfig.ASCENSION_TRIAL_ENABLED.set(true);
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method stopping(net.minecraft.server.MinecraftServer)` in `TrialEvents`.

- [ ] **Step 3: The abort and the beacon in `TrialFlow`**

In `trial/TrialFlow.java` add the import `com.celestialascent.core.Travel`; in `step`, replace

```java
        if (level == null) { // its level is gone (a datapack removed): the run cannot go on
            end(server, run);
            return;
        }
```

with

```java
        if (level == null) { // its level is gone (a datapack removed): the run cannot go on, as at a stop
            abort(server, run);
            return;
        }
```

and after `leave` add:

```java
    /** A server stop, or runs found at a start (a crash): every run aborted (decision D15). */
    public static void abortAll(MinecraftServer server) {
        for (TrialRun run : TrialRuns.get(server).runs()) abort(server, run);
    }

    /**
     * Aborts a run (decision D15): the starter's paid stacks owed back unless the run was already won (they bought the
     * win), every rostered player still in the arena (offline: still active) given a pending return, the run ended.
     */
    public static void abort(MinecraftServer server, TrialRun run) {
        TrialRuns runs = TrialRuns.get(server);
        if (run.phase() != TrialRun.Phase.RETURNING) PendingItems.get(server).add(run.starter(), run.paid());
        ServerLevel level = server.getLevel(run.level());
        for (UUID id : run.roster()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            boolean there = p != null ? level != null && p.level() == level && TrialArena.inside(run.centre(), p.position()) : run.isActive(id);
            if (there) runs.setPendingReturn(id, run.altar());
        }
        end(server, run);
    }

    /**
     * The Return Beacon (decision D14): a first use asks again; a second within the timings' window takes the player out and
     * back to the altar; after a win one use does. A player in the trial dimension in no run goes to their respawn point.
     */
    public static void beacon(ServerPlayer p) {
        TrialRun run = TrialRuns.get(p.server).runOf(p.getUUID());
        if (run == null) {
            if (Travel.TRIAL.equals(p.level().dimension())) toRespawnPoint(p);
            return;
        }
        if (run.phase() == TrialRun.Phase.RETURNING || run.confirmGiveUp(p.getUUID(), p.serverLevel().getGameTime())) {
            leave(p, true);
            p.displayClientMessage(Component.translatable("trial.celestialascent.beacon.left").withStyle(ChatFormatting.GOLD), true);
        } else {
            p.displayClientMessage(Component.translatable("trial.celestialascent.beacon.confirm").withStyle(ChatFormatting.GOLD), true);
        }
    }
```

- [ ] **Step 4: The beacon's use**

In `trial/ReturnBeaconBlock.java` add the imports `net.minecraft.server.level.ServerPlayer`, `net.minecraft.world.InteractionResult`, `net.minecraft.world.entity.player.Player`, `net.minecraft.world.level.Level`, `net.minecraft.world.phys.BlockHitResult`, and after `getShape` add:

```java
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) TrialFlow.beacon(sp);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
```

- [ ] **Step 5: Stop, start and join in `TrialEvents`**

In `trial/TrialEvents.java` add the imports `com.celestialascent.core.Scheduler`, `net.minecraft.server.MinecraftServer`, `net.neoforged.neoforge.event.entity.EntityJoinLevelEvent`, `net.neoforged.neoforge.event.server.ServerStartedEvent`, `net.neoforged.neoforge.event.server.ServerStoppingEvent`, and after `onServerTick` add:

```java
    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent e) {
        stopping(e.getServer());
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) {
        started(e.getServer());
    }

    /** A server stop (players still online, levels loaded): every run aborted, refunds and returns (decision D15). Public: tests call it. */
    public static void stopping(MinecraftServer server) {
        TrialFlow.abortAll(server);
    }

    /** A start: runs still saved were never ended by a stop (a crash), aborted the same way. Public: tests call it. */
    public static void started(MinecraftServer server) {
        TrialFlow.abortAll(server);
    }

    /** A rush boss joining a level while its run does not run it (a crash, a chunk loaded late) goes on its next tick (its remove() restores its edits). */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !(e.getEntity() instanceof CelestialBoss boss) || !boss.inRush()) return;
        TrialRun run = TrialRuns.get(level.getServer()).byId(boss.rushRun());
        if (run != null && boss.getUUID().equals(run.bossId())) return;
        Scheduler.later(level, 1, () -> {
            if (!boss.isRemoved()) boss.discard();
        });
    }
```

- [ ] **Step 6: The beacon's lines**

In `datagen/LangGen.java`, append to `trial()`:

```java
        add("trial.celestialascent.beacon.confirm", "Use the beacon again to give up the Trial.");
        add("trial.celestialascent.beacon.left", "You left the Trial.");
```

In `datagen/LangGenDe.java`, append to `trial()`:

```java
        de("trial.celestialascent.beacon.confirm", "Benutze das Feuer noch einmal, um die Prüfung aufzugeben.");
        de("trial.celestialascent.beacon.left", "Du hast die Prüfung verlassen.");
```

Run: `./gradlew runData`. Expected changes besides the sources: the two lang files.

- [ ] **Step 7: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_(stop|crash|stale|beacon|config_run)'`
Expected: `All 6 required tests passed :)`.

- [ ] **Step 8: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 57> required tests passed :)`.

- [ ] **Step 9: Commit**

```bash
git add src/main/java/com/celestialascent/trial src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/TrialRuleTests.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2b: server stop and crash abort runs (refunds and returns at login), stale rush bosses go, the Return Beacon, the switch

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 7: rewards

### Task 18: The rush trophy

**Files:**
- Create: `trial/RushTrophyBlock.java`, `trial/RushTrophyItem.java`, `client/TrialClient.java`, `src/main/resources/assets/celestialascent/models/block/{rush_trophy_base,rush_trophy_titans,rush_trophy_empire_abyss,rush_trophy_stars,rush_trophy_great}.json`
- Create (generated by the art script): `textures/block/{rush_trophy_titans,rush_trophy_empire_abyss,rush_trophy_stars,rush_trophy_great}.png`
- Modify: `trial/TrialItems.java` (block, item, `rushTrophy`), `tools/art/gen_trial.py` (the emblems), `datagen/BlockStateGen.java`, `datagen/ItemModelGen.java`, `datagen/BlockLootGen.java`, `datagen/BlockTagGen.java`, `datagen/LangGen.java`, `datagen/LangGenDe.java`, `test/EmcTests.java` (`NO_EMC`)
- Generated: its blockstate, item models (with the rush overrides), loot table, the pickaxe tag, the lang files
- Test: `test/TrialRewardTests.java`

Decision F: a block (facing, a `TIER` property 1 to 5, a `RUSH` property of the four rushes), its item carrying both in the vanilla block-state component (`DataComponents.BLOCK_STATE`: vanilla places the block with those properties, and the loot table's `copy_state` writes them back; no block entity), named "Stars Rush Trophy · Tier IV"; the plinth of B2a's trophy (its textures) with the rush's emblem on a medallion (one static model per rush, no GeckoLib); frames bronze II, silver III, gold IV, starlight V as B2a's (`TrophyBlock.frameColor`) and plain starstone for tier I (a block colour, so the tier needs no extra model); blast resistance 1200 and dropped unconditionally (as the B2a final fix does for the boss trophy), its item fire-resistant (as final fix 2 made the boss trophy's: lava spares a once-only reward), pick-block keeping its rush and tier (as `TrophyBlock`); no EMC. The item's model shows its rush's medallion through the item property `celestialascent:rush` (the rush's ordinal), like the weapons' `stage`.

- [ ] **Step 1: Write the failing tests**

Create `test/TrialRewardTests.java` (Task 19 adds to it):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.TrophyBlock;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RushTrophyBlock;
import com.celestialascent.trial.TrialItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The Trial's rewards (B2b decision F): the rush trophy; what a win pays, once and every time; the best times. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialRewardTests {
    private TrialRewardTests() {}

    static final String TROPHY = "b2b_trophy";

    /** The rush and tier a rush trophy's stack carries. */
    static BlockItemStateProperties props(ItemStack s) {
        return s.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
    }

    /** Placed from its item it takes its rush and tier and faces the player; pick-block and breaking, even in a blast, give it back with both. */
    @GameTest(template = CoreTests.FLOOR, batch = TROPHY)
    public static void rushTrophyPlacedAndBroken(GameTestHelper h) {
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 1.5));
        ItemStack stack = TrialItems.rushTrophy(Rush.STARS, AscensionTier.IV);
        BlockPos floor = h.absolutePos(new BlockPos(8, 1, 6));
        BlockPlaceContext ctx = new BlockPlaceContext(h.getLevel(), p, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
        ((BlockItem) stack.getItem()).place(ctx);
        BlockPos at = floor.above();
        BlockState state = h.getLevel().getBlockState(at);
        h.assertTrue(state.is(TrialItems.RUSH_TROPHY.get()), "placed");
        CoreTests.eq(h, 4, state.getValue(RushTrophyBlock.TIER), "its tier in the block state");
        CoreTests.eq(h, Rush.STARS, state.getValue(RushTrophyBlock.RUSH), "its rush in the block state");
        CoreTests.eq(h, Direction.NORTH, state.getValue(RushTrophyBlock.FACING), "facing the player who placed it (north of it)");
        CoreTests.eq(h, 1200f, state.getBlock().getExplosionResistance(), "blast resistance 1200");
        ItemStack picked = state.getBlock().getCloneItemStack(h.getLevel(), at, state);
        h.assertTrue(picked.is(TrialItems.RUSH_TROPHY_ITEM.get()) && props(picked).get(RushTrophyBlock.RUSH) == Rush.STARS
                && Integer.valueOf(4).equals(props(picked).get(RushTrophyBlock.TIER)), "pick-block gives it with its rush and tier");
        for (int i = 0; i < 20; i++) {
            List<ItemStack> drops = state.getDrops(new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(at))
                    .withParameter(LootContextParams.TOOL, ItemStack.EMPTY).withParameter(LootContextParams.EXPLOSION_RADIUS, 100f));
            h.assertTrue(drops.size() == 1 && drops.get(0).is(TrialItems.RUSH_TROPHY_ITEM.get()), "it drops itself, also in a blast");
            CoreTests.eq(h, 4, props(drops.get(0)).get(RushTrophyBlock.TIER), "with its tier");
            CoreTests.eq(h, Rush.STARS, props(drops.get(0)).get(RushTrophyBlock.RUSH), "with its rush");
        }
        h.getLevel().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        h.succeed();
    }

    /** Its name (rush and tier), fire-resistant, and its frame per tier: starstone at I, then B2a's bronze, silver, gold, starlight. */
    @GameTest(template = CoreTests.FLOOR, batch = TROPHY)
    public static void rushTrophyNameAndFrames(GameTestHelper h) {
        ItemStack s = TrialItems.rushTrophy(Rush.GREAT, AscensionTier.II);
        TranslatableContents name = (TranslatableContents) s.getHoverName().getContents();
        CoreTests.eq(h, "block.celestialascent.rush_trophy.named", name.getKey(), "named after rush and tier");
        h.assertTrue(s.has(DataComponents.FIRE_RESISTANT), "fire-resistant, as B2a's trophy");
        CoreTests.eq(h, "trial.celestialascent.rush.great.trophy", ((TranslatableContents) ((net.minecraft.network.chat.Component) name.getArgs()[0])
                .getContents()).getKey(), "the Great Rush's trophy");
        CoreTests.eq(h, RushTrophyBlock.STARSTONE, RushTrophyBlock.frameColor(1), "tier I: a plain starstone frame");
        for (int t = 2; t <= AscensionTier.MAX; t++) CoreTests.eq(h, TrophyBlock.frameColor(t), RushTrophyBlock.frameColor(t), "tier " + t + " as B2a's trophy");
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class RushTrophyBlock`.

- [ ] **Step 3: The block, the item, the registration**

Create `trial/RushTrophyBlock.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.TrophyBlock;
import com.celestialascent.core.FacingBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A rush trophy (B2b decision F): the first win of a rush at a tier. A plinth (B2a's trophy's) with the rush's emblem on
 * a medallion ({@link #RUSH}: one model each), its rim and band in the tier's colour ({@link #TIER}, {@link #frameColor}:
 * a block colour, client.TrialClient). Both travel with its item in the block-state component; no block entity.
 */
public class RushTrophyBlock extends FacingBlock {
    public static final IntegerProperty TIER = IntegerProperty.create("tier", 1, AscensionTier.MAX);
    public static final EnumProperty<Rush> RUSH = EnumProperty.create("rush", Rush.class);
    /** Tier I's frame: the Fallen Stars' starstone (B2a's trophies start at II). */
    public static final int STARSTONE = 0x4A5E9E;
    /** The base with its rim, the column, the band and cap, the medallion (models/block/rush_trophy_base.json). */
    static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 2, 16), Block.box(3, 2, 3, 13, 7, 13),
            Block.box(2, 7, 2, 14, 8, 14), Block.box(3, 8, 7, 13, 16, 9));

    public RushTrophyBlock(Properties props) {
        super(props, SHAPE);
        registerDefaultState(defaultBlockState().setValue(TIER, 1).setValue(RUSH, Rush.TITANS));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(RushTrophyBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(TIER, RUSH);
    }

    /** The frame's colour (0xRRGGBB) of a tier: starstone at I, then the boss trophy's bronze, silver, gold, starlight. */
    public static int frameColor(int tier) {
        return Mth.clamp(tier, 1, AscensionTier.MAX) <= 1 ? STARSTONE : TrophyBlock.frameColor(tier);
    }

    /** Pick-block gives the trophy as it stands, its rush and its tier (as B2a's TrophyBlock). */
    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return TrialItems.rushTrophy(state.getValue(RUSH), AscensionTier.of(state.getValue(TIER)));
    }
}
```

Create `trial/RushTrophyItem.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Block;

/** The rush trophy's item: "Stars Rush Trophy · Tier IV", its rush and tier in the block-state component. */
public class RushTrophyItem extends BlockItem {
    public RushTrophyItem(Block block, Properties props) {
        super(block, props);
    }

    @Override
    public Component getName(ItemStack stack) {
        BlockItemStateProperties props = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
        Rush rush = props.get(RushTrophyBlock.RUSH);
        if (rush == null) return super.getName(stack);
        Integer tier = props.get(RushTrophyBlock.TIER);
        return Component.translatable("block.celestialascent.rush_trophy.named",
                Component.translatable("trial.celestialascent.rush." + rush.key() + ".trophy"),
                Component.translatable("ascension.celestialascent.tier_plain", AscensionTier.of(tier == null ? 1 : tier).roman()));
    }
}
```

In `trial/TrialItems.java` add the imports `com.celestialascent.boss.ascension.AscensionTier`, `com.celestialascent.core.CAReg`, `net.minecraft.core.component.DataComponents`, `net.minecraft.world.item.ItemStack`, `net.minecraft.world.item.component.BlockItemStateProperties`, `net.minecraft.world.level.material.PushReaction`; after `TRIAL_STAR` add:

```java
    /** The rush trophy (decision F): its rush and tier in its block state and its item's block-state component. */
    public static final DeferredBlock<RushTrophyBlock> RUSH_TROPHY = CAReg.BLOCKS.register("rush_trophy", () -> new RushTrophyBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 1200f).sound(SoundType.STONE).noOcclusion()
                    .pushReaction(PushReaction.BLOCK)));
    public static final DeferredItem<RushTrophyItem> RUSH_TROPHY_ITEM = CAReg.ITEMS.register("rush_trophy",
            () -> new RushTrophyItem(RUSH_TROPHY.get(), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant())); // once only: lava spares it
```

replace the static block

```java
    static {
        Emc.set(TRIAL_STAR, 500_000_000L); // a reward's fixed value, above the Void Heart's (250,000,000)
    }
```

with

```java
    static {
        Emc.set(TRIAL_STAR, 500_000_000L); // a reward's fixed value, above the Void Heart's (250,000,000)
        Content.BLOCKS.add(RUSH_TROPHY); // its blockstate, item model and loot table come from datagen like every block's
        CAReg.TAB_ORDER.add(RUSH_TROPHY_ITEM);
    }

    /** The trophy of a rush and tier. */
    public static ItemStack rushTrophy(Rush rush, AscensionTier tier) {
        ItemStack s = new ItemStack(RUSH_TROPHY_ITEM.get());
        s.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(RushTrophyBlock.TIER, tier.number).with(RushTrophyBlock.RUSH, rush));
        return s;
    }
```

- [ ] **Step 4: The models**

Create `src/main/resources/assets/celestialascent/models/block/rush_trophy_base.json` (UTF-8, LF):

```json
{
  "parent": "minecraft:block/block",
  "textures": {
    "particle": "celestialascent:block/ascension_trophy_plinth",
    "plinth": "celestialascent:block/ascension_trophy_plinth",
    "column": "celestialascent:block/ascension_trophy_column",
    "frame": "celestialascent:block/ascension_trophy_frame"
  },
  "elements": [
    {
      "name": "base",
      "from": [0, 0, 0], "to": [16, 1, 16],
      "faces": {
        "down":  {"uv": [0, 0, 16, 16], "texture": "#plinth", "cullface": "down"},
        "north": {"uv": [0, 15, 16, 16], "texture": "#plinth", "cullface": "north"},
        "south": {"uv": [0, 15, 16, 16], "texture": "#plinth", "cullface": "south"},
        "west":  {"uv": [0, 15, 16, 16], "texture": "#plinth", "cullface": "west"},
        "east":  {"uv": [0, 15, 16, 16], "texture": "#plinth", "cullface": "east"}
      }
    },
    {
      "name": "rim",
      "from": [0, 1, 0], "to": [16, 2, 16],
      "faces": {
        "up":    {"uv": [0, 0, 16, 16], "texture": "#frame", "tintindex": 0},
        "north": {"uv": [0, 0, 16, 1], "texture": "#frame", "tintindex": 0, "cullface": "north"},
        "south": {"uv": [0, 0, 16, 1], "texture": "#frame", "tintindex": 0, "cullface": "south"},
        "west":  {"uv": [0, 0, 16, 1], "texture": "#frame", "tintindex": 0, "cullface": "west"},
        "east":  {"uv": [0, 0, 16, 1], "texture": "#frame", "tintindex": 0, "cullface": "east"}
      }
    },
    {
      "name": "column",
      "from": [3, 2, 3], "to": [13, 7, 13],
      "faces": {
        "north": {"uv": [3, 0, 13, 5], "texture": "#column"},
        "south": {"uv": [3, 0, 13, 5], "texture": "#column"},
        "west":  {"uv": [3, 0, 13, 5], "texture": "#column"},
        "east":  {"uv": [3, 0, 13, 5], "texture": "#column"}
      }
    },
    {
      "name": "band",
      "from": [2, 7, 2], "to": [14, 8, 14],
      "faces": {
        "down":  {"uv": [2, 2, 14, 14], "texture": "#frame", "tintindex": 0},
        "up":    {"uv": [2, 2, 14, 14], "texture": "#plinth"},
        "north": {"uv": [2, 0, 14, 1], "texture": "#frame", "tintindex": 0},
        "south": {"uv": [2, 0, 14, 1], "texture": "#frame", "tintindex": 0},
        "west":  {"uv": [2, 0, 14, 1], "texture": "#frame", "tintindex": 0},
        "east":  {"uv": [2, 0, 14, 1], "texture": "#frame", "tintindex": 0}
      }
    },
    {
      "name": "medallion",
      "from": [3, 8, 7], "to": [13, 16, 9],
      "faces": {
        "north": {"uv": [3, 0, 13, 8], "texture": "#emblem"},
        "south": {"uv": [3, 0, 13, 8], "texture": "#emblem"},
        "west":  {"uv": [7, 0, 9, 8], "texture": "#frame", "tintindex": 0},
        "east":  {"uv": [7, 0, 9, 8], "texture": "#frame", "tintindex": 0},
        "up":    {"uv": [3, 7, 13, 9], "texture": "#frame", "tintindex": 0}
      }
    }
  ]
}
```

Create `rush_trophy_titans.json`:

```json
{
  "parent": "celestialascent:block/rush_trophy_base",
  "textures": {
    "emblem": "celestialascent:block/rush_trophy_titans"
  }
}
```

and `rush_trophy_empire_abyss.json`, `rush_trophy_stars.json`, `rush_trophy_great.json` the same, with `"emblem": "celestialascent:block/rush_trophy_empire_abyss"`, `.../rush_trophy_stars`, `.../rush_trophy_great`.

- [ ] **Step 5: The emblems**

In `tools/art/gen_trial.py`, add to the module docstring's list:

```
  textures/block/rush_trophy_titans.png    the Titans' medallion: four gems (frost, tide, storm, magma) in a gold border
  textures/block/rush_trophy_empire_abyss.png the Empire & Abyss's: an ender eye on violet in a gold border
  textures/block/rush_trophy_stars.png     the Stars': three pale stars on night blue in a gold border
  textures/block/rush_trophy_great.png     the Great Rush's: a ten-point star on violet in a gold border
```

before `if __name__ == '__main__':` add:

```python
# The rush trophies' medallions: 10 x 8 pixels (the model's face uv 3..13 x 0..8), a gold border, the rush's emblem.
EMBLEMS = {
    'titans': ([
        "GGGGGGGGGG",
        "GnnnnnnnnG",
        "GnFFnnTTnG",
        "GnFFnnTTnG",
        "GnSSnnMMnG",
        "GnSSnnMMnG",
        "GnnnnnnnnG",
        "GGGGGGGGGG",
    ], {'n': NIGHT[1], 'F': '#7fe6f5', 'T': '#5c8cff', 'S': '#ffe45c', 'M': '#ff9a3c'}),
    'empire_abyss': ([
        "GGGGGGGGGG",
        "GppppppppG",
        "GppwwwwppG",
        "GpwwEEwwpG",
        "GpwwKKwwpG",
        "GppwwwwppG",
        "GppppppppG",
        "GGGGGGGGGG",
    ], {'p': '#2a1240', 'w': '#d8c8f0', 'E': '#2fbf71', 'K': '#0b1a12'}),
    'stars': ([
        "GGGGGGGGGG",
        "GnnnnnYnnG",
        "GnYnnYYYnG",
        "GYYYnnYnnG",
        "GnYnnnnYnG",
        "GnnnnnYYYG",
        "GnnnnnnYnG",
        "GGGGGGGGGG",
    ], {'n': NIGHT[1], 'Y': '#fff4c4'}),
    'great': ([
        "GGGGGGGGGG",
        "GvvvYYvvvG",
        "GvYvYYvYvG",
        "GvvYWWYvvG",
        "GYYYWWYYYG",
        "GvvYYYYvvG",
        "GvYvYYvYvG",
        "GGGGGGGGGG",
    ], {'v': VIOLET[0], 'Y': '#fff4c4', 'W': '#ffffff'}),
}


def rush_emblem(key):
    """A medallion's face: the emblem's 10 x 8 grid at x 3..12, y 0..7 (the gold border lit on top), the rest night stone."""
    rows, pal = EMBLEMS[key]
    cv = Canvas(fill=NIGHT[1])
    pal = dict(pal, G=GOLD[3])
    for j, row in enumerate(rows):
        assert len(row) == 10, (key, j)
        for i, ch in enumerate(row):
            cv.put(3 + i, j, GOLD[4] if ch == 'G' and j == 0 else pal[ch])
    return cv
```

and in the `__main__` block, before the `print`, add:

```python
    for key in EMBLEMS:
        rush_emblem(key).save('textures/block/rush_trophy_%s.png' % key)
```

and change the print to `print('wrote the Trial textures and the rush emblems')`.

Run: `(cd tools/art && python gen_trial.py)`
Expected: the line printed; the four emblem PNGs exist; the earlier eight are byte-identical (`git status --short tools/art src/main/resources/assets/celestialascent/textures` shows only the four new files and the script).

- [ ] **Step 6: Datagen and the client**

In `datagen/BlockStateGen.java`, in the readiness chain replace

```java
                    : block instanceof StarGatePedestalBlock ? !ready(name) || !ready(name + "_head")
```

with

```java
                    : block instanceof StarGatePedestalBlock ? !ready(name) || !ready(name + "_head")
                    : block instanceof com.celestialascent.trial.RushTrophyBlock ? !ready(name + "_titans")
```

and replace

```java
            } else if (block instanceof FacingBlock) {
                horizontalBlock(block, placed(name));
```

with

```java
            } else if (block instanceof com.celestialascent.trial.RushTrophyBlock) {
                // B2b: one model per rush (its emblem), turned with its facing; the tier is the frame's tint (client.TrialClient).
                getVariantBuilder(block).forAllStates(st -> ConfiguredModel.builder()
                        .modelFile(existing(name + "_" + st.getValue(com.celestialascent.trial.RushTrophyBlock.RUSH).key()))
                        .rotationY(((int) st.getValue(FacingBlock.FACING).toYRot() + 180) % 360).build());
            } else if (block instanceof FacingBlock) {
                horizontalBlock(block, placed(name));
```

In `datagen/ItemModelGen.java`, in the loop over `Content.BLOCKS`, replace

```java
            if (block.get() == Stars.STAR_CRYSTAL.get()) {
```

with

```java
            if (block.get() == com.celestialascent.trial.TrialItems.RUSH_TROPHY.get()) {
                rushTrophy();
            } else if (block.get() == Stars.STAR_CRYSTAL.get()) {
```

and after the method `weapons()` add:

```java
    /** B2b: the rush trophy's item: the Titans' medallion, and per rush (the item property celestialascent:rush, client.TrialClient) its own. */
    private void rushTrophy() {
        ResourceLocation rush = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "rush");
        var base = withExistingParent("rush_trophy", modLoc("block/rush_trophy_titans"));
        for (com.celestialascent.trial.Rush r : com.celestialascent.trial.Rush.values()) {
            if (r.ordinal() == 0) continue;
            base.override().predicate(rush, r.ordinal()).model(withExistingParent("rush_trophy_" + r.key(), modLoc("block/rush_trophy_" + r.key()))).end();
        }
    }
```

In `datagen/BlockLootGen.java`, before the final `else dropSelf(b);` add:

```java
            else if (b == com.celestialascent.trial.TrialItems.RUSH_TROPHY.get()) add(b, net.minecraft.world.level.storage.loot.LootTable.lootTable()
                    .withPool(net.minecraft.world.level.storage.loot.LootPool.lootPool() // no explosion condition: it always drops (decision F)
                            .setRolls(net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(1))
                            .add(net.minecraft.world.level.storage.loot.entries.LootItem.lootTableItem(b)
                                    .apply(net.minecraft.world.level.storage.loot.functions.CopyBlockState.copyState(b)
                                            .copy(com.celestialascent.trial.RushTrophyBlock.TIER)
                                            .copy(com.celestialascent.trial.RushTrophyBlock.RUSH)))));
```

In `datagen/BlockTagGen.java`, in the B2b pickaxe line add `com.celestialascent.trial.TrialItems.RUSH_TROPHY.get()` to the list.

Create `client/TrialClient.java`:

```java
package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.RushTrophyBlock;
import com.celestialascent.trial.TrialItems;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** The Trial's client side (B2b): the rush trophy's frame in its tier's colour, its item's model by its rush. */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class TrialClient {
    private TrialClient() {}

    public static final ResourceLocation RUSH = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "rush");

    private static BlockItemStateProperties props(ItemStack stack) {
        return stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> ItemProperties.register(TrialItems.RUSH_TROPHY_ITEM.get(), RUSH, (stack, level, entity, seed) -> {
            Rush r = props(stack).get(RushTrophyBlock.RUSH);
            return r == null ? 0 : r.ordinal();
        }));
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item e) {
        e.register((stack, tint) -> {
            if (tint != 0) return 0xFFFFFFFF;
            Integer tier = props(stack).get(RushTrophyBlock.TIER);
            return 0xFF000000 | RushTrophyBlock.frameColor(tier == null ? 1 : tier);
        }, TrialItems.RUSH_TROPHY_ITEM.get());
    }

    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.Block e) {
        e.register((state, level, pos, tint) -> tint == 0 ? RushTrophyBlock.frameColor(state.getValue(RushTrophyBlock.TIER)) : -1,
                TrialItems.RUSH_TROPHY.get());
    }
}
```

In `datagen/LangGen.java`, append to `trial()`:

```java
        add("block.celestialascent.rush_trophy", "Rush Trophy");
        add("block.celestialascent.rush_trophy.named", "%s · %s");
        add("trial.celestialascent.rush.titans.trophy", "Titans Rush Trophy");
        add("trial.celestialascent.rush.empire_abyss.trophy", "Empire & Abyss Rush Trophy");
        add("trial.celestialascent.rush.stars.trophy", "Stars Rush Trophy");
        add("trial.celestialascent.rush.great.trophy", "Great Rush Trophy");
```

In `datagen/LangGenDe.java`, append to `trial()`:

```java
        de("block.celestialascent.rush_trophy", "Ansturm-Trophäe");
        de("block.celestialascent.rush_trophy.named", "%s · %s");
        de("trial.celestialascent.rush.titans.trophy", "Trophäe des Titanen-Ansturms");
        de("trial.celestialascent.rush.empire_abyss.trophy", "Trophäe des Ansturms Imperium & Abgrund");
        de("trial.celestialascent.rush.stars.trophy", "Trophäe des Sternen-Ansturms");
        de("trial.celestialascent.rush.great.trophy", "Trophäe des Großen Ansturms");
```

In `test/EmcTests.java`, in `NO_EMC`, add `"rush_trophy"` after `"return_beacon"`.

Run: `./gradlew runData`, then `git status --short`. Expected besides the sources, models and textures: `blockstates/rush_trophy.json` (variants for every facing, tier and rush), `models/item/rush_trophy.json` (with three overrides) and `models/item/rush_trophy_{empire_abyss,stars,great}.json`, `loot_table/blocks/rush_trophy.json` (a `copy_state` with `tier` and `rush`, no `survives_explosion`), the pickaxe tag, the two lang files.

- [ ] **Step 7: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_trophy:|craftingnevercreatesemc|emcdataisuptodate'`
Expected: `All 4 required tests passed :)`.

- [ ] **Step 8: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 59> required tests passed :)`.

- [ ] **Step 9: Commit**

```bash
git add src/main/java/com/celestialascent/trial src/main/java/com/celestialascent/client/TrialClient.java src/main/java/com/celestialascent/datagen src/main/java/com/celestialascent/test/TrialRewardTests.java src/main/java/com/celestialascent/test/EmcTests.java tools/art/gen_trial.py src/main/resources/assets/celestialascent/models/block src/main/resources/assets/celestialascent/textures src/generated/resources
git commit -F - <<'EOF'
B2b: the rush trophy (rush and tier in its block state and item, an emblem per rush, the tier's frame, always dropped)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 19: What a win pays, and the best times

**Files:**
- Create: `trial/TrialRewards.java`
- Modify: `trial/TrialFlow.java` (`win`: the payout and the record; `returnToAltar` and `toRespawnPoint`: what is owed handed over), `trial/TrialRecords.java` (`clear`), `test/TrialTestKit.java` (grids), `datagen/LangGen.java`, `datagen/LangGenDe.java` (the record's line)
- Generated: the two lang files
- Test: `test/TrialRewardTests.java` (three tests added)

Decision F and spec §3: paid at the end to every player active as the last boss died (in the arena and alive then: `TrialRun.winners`, held at its death by `TrialFlow.onBossDeath`, paid at its removal; one who dies during its death scene is still paid, everything owed; one who logged out meanwhile, offline at the payout, gets nothing; dead or departed players before it get nothing). Every win: for each boss of the rush `floor(1.5 x tier.splitterReward())` splitters (II 1, III 3, IV 4, V 6; none at I) and the rush's coins (`Rush.coins()`, fixed, `Coins.give`). The first win per rush and tier (I to V, per player, `TrialProgress.claimFirst`): a rush trophy and a Trial Star. Progress: for each boss in ladder order `AscensionRewards.recordWin` then `Progress.recordKill` (the spec's §2 rule, `min(own + 1, N + 1)` per boss), and `TrialProgress.recordWin` (the Great Rush's unlock); no boss trophies, no single-fight splitters on top (the rush bosses dropped nothing, Task 6). Items go into the inventory; what does not fit (all of it for a winner dead at the payout) is owed (`PendingItems`) and handed over when the player is back at the altar (`TrialFlow.returnToAltar` and `toRespawnPoint` deliver what is owed) or at the respawn: nothing is ever dropped in the arena, which is left after the return and never visited again (a full inventory after a long rush would otherwise lose the once-only trophy and star). The time enters `TrialRecords` (the server's best five per rush and tier, the winners' names); the chat line says the place when it got in.

- [ ] **Step 1: Write the failing tests**

In `test/TrialTestKit.java` add the constants

```java
    static final int K_WIN_FIRST = 28, K_WIN_REPEAT = 29, K_WIN_FULL = 31;
```

Add to `test/TrialRewardTests.java` the imports

```java
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.economy.Coins;
import com.celestialascent.progress.Progress;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.BlockHitResult;
import java.util.Set;
import java.util.stream.Collectors;
```

and these helpers and tests:

```java
    /** Rush trophies of this rush and tier in the player's inventory. */
    static int trophies(ServerPlayer p, Rush rush, AscensionTier tier) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(TrialItems.RUSH_TROPHY_ITEM.get()) && props(s).get(RushTrophyBlock.RUSH) == rush
                    && Integer.valueOf(tier.number).equals(props(s).get(RushTrophyBlock.TIER))) n += s.getCount();
        }
        return n;
    }

    /**
     * Decision F: a first win at tier II pays everyone active at the win a rush trophy, a Trial Star, a splitter of each boss
     * (x1.5 of one, rounded down) and the rush's coins, and counts as a tier II win at each boss; a player who gave up gets
     * nothing; the time is the server's first best time.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_first", timeoutTicks = 300)
    public static void firstWinPaysTrophyStarSplittersAndCoins(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.II);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.II));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer starter = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        ServerPlayer friend = TrialTestKit.playerOnFloor(h, new Vec3(11.5, 2, 8.5));
        ServerPlayer leaver = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 11.5));
        TrialTestKit.unlock(starter, Rush.STARS, 1);
        TrialTestKit.seals(starter, 3);
        TrialRun run = TrialTestKit.start(h, starter, altar, Rush.STARS, AscensionTier.II, TrialTestKit.K_WIN_FIRST);
        h.assertTrue(run != null && run.roster().size() == 3, "all three went");
        BlockPos beacon = run.centre().offset(TrialArena.BEACON);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(beacon), Direction.UP, beacon, false);
        h.getLevel().getBlockState(beacon).useWithoutItem(h.getLevel(), leaver, hit);
        h.getLevel().getBlockState(beacon).useWithoutItem(h.getLevel(), leaver, hit); // gave up before the win
        TrialTestKit.killBossesAsTheyCome(h, run);
        h.succeedWhen(() -> {
            h.assertTrue(TrialRuns.get(server).byId(run.id()) == null, "the run is over");
            for (ServerPlayer p : List.of(starter, friend)) {
                CoreTests.eq(h, 1, trophies(p, Rush.STARS, AscensionTier.II), "a Stars rush trophy of tier II");
                CoreTests.eq(h, 1, p.getInventory().countItem(TrialItems.TRIAL_STAR.get()), "a Trial Star");
                for (ResourceLocation b : Rush.STARS.bosses()) {
                    CoreTests.eq(h, Rush.STARS.splitterReward(AscensionTier.II), AscensionAltar.splitters(p, b), b + ": its splitters x1.5");
                    h.assertFalse(AscensionProgress.hasTrophy(p, b, AscensionTier.II), b + ": no boss trophy on top");
                    h.assertTrue(Progress.has(p, b), b + ": the kill recorded");
                }
                CoreTests.eq(h, Rush.STARS.coins(), Coins.countInventory(p), "the rush's coins");
                CoreTests.eq(h, 2, TrialProgress.highest(p, Rush.STARS), "the rush won at tier II");
                h.assertTrue(TrialProgress.firstWon(p, Rush.STARS, AscensionTier.II), "its first win marked");
                h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.won") && Bosses2Tests.received(p, "trial.celestialascent.record"),
                        "the win's and the record's lines");
            }
            for (ResourceLocation b : Rush.STARS.bosses()) {
                CoreTests.eq(h, 2, AscensionProgress.highest(starter, b), b + ": the starter (tier I won) went up to II");
                CoreTests.eq(h, 1, AscensionProgress.highest(friend, b), b + ": the newcomer went up one tier (spec §2)");
            }
            CoreTests.eq(h, 0, trophies(leaver, Rush.STARS, AscensionTier.II) + leaver.getInventory().countItem(TrialItems.TRIAL_STAR.get()),
                    "the player who gave up got nothing");
            CoreTests.eq(h, 0L, Coins.countInventory(leaver), "no coins either");
            List<TrialRecords.Entry> best = TrialRecords.get(server).best(Rush.STARS, AscensionTier.II);
            CoreTests.eq(h, 1, best.size(), "one best time");
            CoreTests.eq(h, run.timeTicks(), best.get(0).ticks(), "the run's time");
            CoreTests.eq(h, Set.of(starter.getGameProfile().getName(), friend.getGameProfile().getName()), Set.copyOf(best.get(0).names()),
                    "the winners' names");
        });
    }

    /** Decision F: a second win at the same rush and tier pays coins (and splitters from II) again, no second trophy or star; two times listed. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_repeat", timeoutTicks = 400)
    public static void repeatWinPaysNoSecondTrophy(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 6);
        TrialRun[] runs = {TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_WIN_REPEAT), null};
        h.assertTrue(runs[0] != null, "the first run started");
        h.onEachTick(() -> { // one callback for both runs: no callback registers another
            TrialRun now = runs[1] != null ? runs[1] : runs[0];
            if (TrialRuns.get(server).byId(now.id()) == null) {
                if (runs[1] == null && p.position().distanceTo(Vec3.atCenterOf(altar.pos())) < 3) {
                    CoreTests.eq(h, 1, trophies(p, Rush.STARS, AscensionTier.I), "the first win's trophy (tier I)");
                    CoreTests.eq(h, Rush.STARS.coins(), Coins.countInventory(p), "the first win's coins");
                    runs[1] = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_WIN_REPEAT);
                    h.assertTrue(runs[1] != null, "the second run started");
                }
                return;
            }
            var b = now.currentBoss(h.getLevel());
            if (b == null || !b.isAlive() || b.tickCount < 1) return;
            b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
            b.discard();
        });
        h.succeedWhen(() -> {
            h.assertTrue(runs[1] != null && TrialRuns.get(server).byId(runs[1].id()) == null, "the second run is over");
            CoreTests.eq(h, 1, trophies(p, Rush.STARS, AscensionTier.I), "still one trophy");
            CoreTests.eq(h, 1, p.getInventory().countItem(TrialItems.TRIAL_STAR.get()), "still one Trial Star");
            CoreTests.eq(h, 2 * Rush.STARS.coins(), Coins.countInventory(p), "the coins twice");
            for (ResourceLocation b : Rush.STARS.bosses()) CoreTests.eq(h, 0, AscensionAltar.splitters(p, b), b + ": no splitter at tier I");
            CoreTests.eq(h, 1 << 1, TrialProgress.firstWins(p, Rush.STARS), "one first win: tier I");
            List<Long> times = TrialRecords.get(server).best(Rush.STARS, AscensionTier.I).stream().map(TrialRecords.Entry::ticks).collect(Collectors.toList());
            CoreTests.eq(h, 2, times.size(), "both times listed");
            h.assertTrue(times.get(0) <= times.get(1), "fastest first: " + times);
        });
    }

    /**
     * A winner with a full inventory: nothing is dropped in the arena; the trophy, the star and the coins are owed and
     * handed over at the return to the altar.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_win_full", timeoutTicks = 300)
    public static void fullInventoryRewardsComeAtTheReturn(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.I));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialTestKit.seals(p, 3);
        TrialRun run = TrialTestKit.start(h, p, altar, Rush.STARS, AscensionTier.I, TrialTestKit.K_WIN_FULL);
        h.assertTrue(run != null, "the run started");
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) inv.setItem(i, new ItemStack(Items.COBBLESTONE, 64)); // every slot full
        TrialTestKit.killBossesAsTheyCome(h, run);
        boolean[] returning = {false};
        h.onEachTick(() -> {
            if (returning[0] || run.phase() != TrialRun.Phase.RETURNING) return;
            returning[0] = true; // won, before the return
            List<ItemStack> owed = PendingItems.get(server).of(p.getUUID());
            h.assertTrue(owed.stream().anyMatch(s -> s.is(TrialItems.RUSH_TROPHY_ITEM.get())) && owed.stream().anyMatch(s -> s.is(TrialItems.TRIAL_STAR.get())),
                    "the trophy and the star owed, not dropped: " + owed);
            CoreTests.eq(h, 0, h.getLevel().getEntitiesOfClass(ItemEntity.class, TrialArena.box(run.centre())).size(), "nothing dropped in the arena");
            inv.clearContent(); // room made before the return
        });
        h.succeedWhen(() -> {
            h.assertTrue(returning[0] && TrialRuns.get(server).byId(run.id()) == null, "the run is over");
            CoreTests.eq(h, 1, trophies(p, Rush.STARS, AscensionTier.I), "the trophy handed over at the altar");
            CoreTests.eq(h, 1, inv.countItem(TrialItems.TRIAL_STAR.get()), "the star too");
            CoreTests.eq(h, Rush.STARS.coins(), Coins.countInventory(p), "and the coins");
            CoreTests.eq(h, List.of(), PendingItems.get(server).of(p.getUUID()), "nothing owed any more");
            h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.delivered"), "with a line saying so");
        });
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method clear(com.celestialascent.trial.Rush,com.celestialascent.boss.ascension.AscensionTier)`.

- [ ] **Step 3: `TrialRewards`**

Create `trial/TrialRewards.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionRewards;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.economy.Coins;
import com.celestialascent.progress.Progress;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What a won rush pays one player active at the win (B2b spec §3, decision F): progress at every boss of the rush (a win
 * at the run's tier under §2's group rule, then the kill), the rush's own progress, a rush trophy and a Trial Star on the
 * first win of this rush and tier, each boss's splitters x1.5 and the rush's coins every time. No boss trophies and no
 * single-fight splitters: the rush bosses drop nothing (CelestialBoss.inRush).
 */
public final class TrialRewards {
    private TrialRewards() {}

    /** Pays and records one winner's win; true if it was their first win of this rush and tier. */
    public static boolean pay(ServerPlayer p, Rush rush, AscensionTier tier) {
        for (ResourceLocation boss : rush.bosses()) {
            AscensionRewards.recordWin(p, boss, TrialFlow.bossName(boss), tier); // before the kill (AscensionRewards.recordWin's rule)
            if (Progress.recordKill(p, boss)) AscensionProgress.sync(p);
        }
        boolean first = TrialProgress.claimFirst(p, rush, tier);
        TrialProgress.recordWin(p, rush, tier);
        List<ItemStack> items = new ArrayList<>();
        if (first) {
            items.add(TrialItems.rushTrophy(rush, tier));
            items.add(new ItemStack(TrialItems.TRIAL_STAR.get()));
        }
        int n = rush.splitterReward(tier);
        if (n > 0) for (ResourceLocation boss : rush.bosses()) items.add(AscensionItems.splitter(boss, n));
        items.addAll(Coins.breakdown(rush.coins()));
        for (ItemStack s : items) give(p, s);
        return first;
    }

    /**
     * Into the inventory; what does not fit, or everything for a winner who died in the last boss's death scene, is owed
     * (PendingItems, saved) and handed over at the return to the altar or the respawn: never dropped in the arena, which
     * nobody visits again.
     */
    static void give(ServerPlayer p, ItemStack stack) {
        if (!p.isDeadOrDying()) p.getInventory().add(stack);
        if (!stack.isEmpty()) PendingItems.get(p.server).add(p.getUUID(), List.of(stack));
    }
}
```

- [ ] **Step 4: The payout and the record at the win; what is owed handed over at the return**

In `trial/TrialFlow.java`, in `returnToAltar`, replace

```java
            p.teleportTo(level, at.x, at.y, at.z, p.getYRot(), p.getXRot());
            p.resetFallDistance();
        } else {
            toRespawnPoint(p);
        }
```

with

```java
            p.teleportTo(level, at.x, at.y, at.z, p.getYRot(), p.getXRot());
            p.resetFallDistance();
            PendingItems.get(p.server).deliver(p); // what the win could not hand over in the arena (nothing for a dead player)
        } else {
            toRespawnPoint(p);
        }
```

and in `toRespawnPoint` replace

```java
        p.teleportTo(t.newLevel(), t.pos().x, t.pos().y, t.pos().z, t.yRot(), t.xRot());
        p.resetFallDistance();
    }
```

with

```java
        p.teleportTo(t.newLevel(), t.pos().x, t.pos().y, t.pos().z, t.yRot(), t.xRot());
        p.resetFallDistance();
        PendingItems.get(p.server).deliver(p); // what the win could not hand over in the arena (nothing for a dead player)
    }
```

and in their javadocs add "; what is owed to the player is handed over there".

In `trial/TrialRecords.java`, after `add` add:

```java
    /** Forgets a rush and tier's times: an operator's fix, GameTests (the test world keeps its data between runs). */
    public void clear(Rush rush, AscensionTier tier) {
        if (best.remove(key(rush, tier)) != null) setDirty();
    }
```

In `trial/TrialFlow.java`, in `win`, replace

```java
        List<ServerPlayer> winners = online(server, run.winners());
        Component line = Component.translatable("trial.celestialascent.won", run.rush().title(), run.tier().title(), TrialRecords.time(ticks))
                .withStyle(ChatFormatting.GOLD);
        for (ServerPlayer p : winners) p.sendSystemMessage(line);
```

with

```java
        List<ServerPlayer> winners = online(server, run.winners());
        for (ServerPlayer p : winners) TrialRewards.pay(p, run.rush(), run.tier()); // the rush pays at its end (decision F)
        int place = TrialRecords.get(server).add(run.rush(), run.tier(), ticks, winners.stream().map(p -> p.getGameProfile().getName()).toList());
        Component line = Component.translatable("trial.celestialascent.won", run.rush().title(), run.tier().title(), TrialRecords.time(ticks))
                .withStyle(ChatFormatting.GOLD);
        Component record = place > 0
                ? Component.translatable("trial.celestialascent.record", place, TrialRecords.KEEP).withStyle(ChatFormatting.YELLOW) : null;
        for (ServerPlayer p : winners) {
            p.sendSystemMessage(line);
            if (record != null) p.sendSystemMessage(record);
        }
```

and in its javadoc replace `/** The last boss died: the time (decision D8), RETURNING, the arena swept, the win's line. */` with `/** The last boss died: the time (decision D8), RETURNING, the arena swept, the winners paid (decision F), the best times (D16), the lines. */`.

- [ ] **Step 5: The record's line**

In `datagen/LangGen.java`, append to `trial()`:

```java
        add("trial.celestialascent.record", "A new best time on this server: place %s of %s.");
```

In `datagen/LangGenDe.java`, append to `trial()`:

```java
        de("trial.celestialascent.record", "Eine neue Bestzeit auf diesem Server: Platz %s von %s.");
```

Run: `./gradlew runData`. Expected changes besides the sources: the two lang files.

- [ ] **Step 6: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_win_'`
Expected: `All 3 required tests passed :)`.

- [ ] **Step 7: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 62> required tests passed :)`.

- [ ] **Step 8: Commit**

```bash
git add src/main/java/com/celestialascent/trial src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/TrialRewardTests.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2b: what a win pays (first win: rush trophy and Trial Star; every win: splitters and coins x1.5; tier progress) and the best times

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 8: the altar

### Task 20: The Trial Altar's menu (server side)

**Files:**
- Create: `trial/TrialAltarMenu.java`
- Modify: `trial/TrialItems.java` (the menu type), `trial/TrialAltarBlock.java` (its use opens the menu), `test/TrialTestKit.java` (grid), `datagen/LangGen.java`, `datagen/LangGenDe.java` (the menu's title)
- Generated: the two lang files
- Test: `test/TrialMenuTests.java`

Decision G: right-click opens a menu without slots (a `CAMenu`, like `QuestMenu` but with no inventory), its state sent as menu extra data on `openMenu` (no custom payload, no protocol bump): the switch, whether a run is going at this altar, and per rush the opener's unlock, tier cap, first wins per tier, the coins a win pays and the best five times per tier (ticks and names). Costs and splitter rewards are computed on the client from the rush and tier (`Rush`'s pure functions). Start sends a vanilla menu button, id = `rush.ordinal() x 8 + tier`; the server re-validates everything in `clickMenuButton` (`TrialStart.refusal`: the switch, the dimension, a run at this altar, the starter in a run, the unlock, the cap, the cost, a free slot), closes the menu and starts the run on success; a refusal is an action-bar line. The server's menu keeps where its runs go (the trial dimension, the default grid and timings in the game; the tests build it with the test overworld, a far grid and the fast timings). There is no client in GameTests: the tests check the data and `clickMenuButton`; the screen is Task 21's.

- [ ] **Step 1: Write the failing tests**

In `test/TrialTestKit.java` add the constant `static final int K_MENU = 30;`.

Create `test/TrialMenuTests.java` (Task 21 adds to it):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarMenu;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialTimings;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** The Trial Altar's menu (B2b decision G): what it shows a player, its round trip, its Start's checks; the screen's texts fit. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialMenuTests {
    private TrialMenuTests() {}

    /** The data for a player: locks, caps, first wins, coins, best times, the switch, a run at the altar; the extra data's round trip. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_menu_data")
    public static void menuDataForAPlayer(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        TrialRecords.get(server).clear(Rush.STARS, AscensionTier.II);
        TrialTestKit.afterTest(h, () -> TrialRecords.get(server).clear(Rush.STARS, AscensionTier.II));
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialProgress.claimFirst(p, Rush.STARS, AscensionTier.II);
        TrialRecords.get(server).add(Rush.STARS, AscensionTier.II, 1234, List.of("Ann", "Bo"));
        TrialAltarMenu.Data data = TrialAltarMenu.Data.of(p, altar);
        h.assertTrue(data.enabled() && !data.running(), "on, no run at the altar");
        CoreTests.eq(h, Rush.values().length, data.rushes().size(), "every rush");
        h.assertFalse(data.rush(Rush.TITANS).unlocked(), "the Titans are locked");
        h.assertTrue(data.rush(Rush.STARS).unlocked(), "the Stars are open");
        CoreTests.eq(h, 2, data.rush(Rush.STARS).cap(), "its cap: tier II (the kills)");
        CoreTests.eq(h, 1 << 2, data.rush(Rush.STARS).firstWins(), "its first win at II");
        CoreTests.eq(h, Rush.STARS.coins(), data.rush(Rush.STARS).coins(), "the coins a win pays");
        CoreTests.eq(h, AscensionTier.MAX, data.rush(Rush.STARS).best().size(), "best times per tier");
        CoreTests.eq(h, List.of(new TrialRecords.Entry(1234, List.of("Ann", "Bo"))), data.rush(Rush.STARS).best().get(1), "tier II's best time");
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        data.write(buf);
        CoreTests.eq(h, data, TrialAltarMenu.Data.read(buf), "the extra data's round trip");
        TrialRun fake = new TrialRun(UUID.randomUUID(), altar, Level.OVERWORLD, 999, new BlockPos(0, 101, 0), Rush.STARS, AscensionTier.I,
                TrialTimings.FAST, p.getUUID(), List.of(), List.of(p.getUUID()), 0);
        TrialRuns.get(server).add(fake);
        try {
            h.assertTrue(TrialAltarMenu.Data.of(p, altar).running(), "a run at the altar shows");
        } finally {
            TrialRuns.get(server).remove(fake); // the same tick: the flow never stepped it
        }
        h.succeed();
    }

    /** clickMenuButton (decision G): out-of-range ids, a locked rush, a tier above the cap, a missing cost refused; a valid one starts and closes. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_menu_click", timeoutTicks = 100)
    public static void startButtonIsCheckedAgain(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.altar(h);
        TrialTestKit.afterTest(h, () -> { // whatever click starts a run (pass or fail): it goes with the test's end
            TrialRun r = TrialRuns.get(h.getLevel().getServer()).at(altar);
            if (r != null) TrialTestKit.endRun(h, r);
        });
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 5.5));
        TrialTestKit.unlock(p, Rush.STARS, 0);
        TrialAltarMenu menu = new TrialAltarMenu(1, TrialAltarMenu.Data.of(p, altar), altar, h.getLevel(),
                TrialTestKit.grid(TrialTestKit.K_MENU), TrialTimings.FAST);
        p.containerMenu = menu;
        h.assertFalse(menu.clickMenuButton(p, -1) || menu.clickMenuButton(p, Rush.values().length * TrialAltarMenu.BUTTONS)
                || menu.clickMenuButton(p, TrialAltarMenu.BUTTONS * Rush.STARS.ordinal()), "ids out of range (tier 0) do nothing");
        h.assertFalse(menu.clickMenuButton(p, TrialAltarMenu.button(Rush.TITANS, AscensionTier.I)), "a locked rush");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.locked"), "refused as locked");
        h.assertFalse(menu.clickMenuButton(p, TrialAltarMenu.button(Rush.STARS, AscensionTier.III)), "a tier above the cap");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.tier"), "refused for its tier");
        h.assertFalse(menu.clickMenuButton(p, TrialAltarMenu.button(Rush.STARS, AscensionTier.I)), "no seals");
        h.assertTrue(Bosses2Tests.received(p, "trial.celestialascent.refuse.missing"), "refused for what is missing");
        h.assertTrue(p.containerMenu == menu, "a refusal keeps the menu open");
        TrialTestKit.seals(p, 3);
        h.assertTrue(menu.clickMenuButton(p, TrialAltarMenu.button(Rush.STARS, AscensionTier.I)), "paid: it starts");
        TrialRun run = TrialRuns.get(h.getLevel().getServer()).at(altar);
        h.assertTrue(run != null && run.rush() == Rush.STARS, "the run of that rush");
        h.assertTrue(p.containerMenu == p.inventoryMenu, "the menu closed");
        h.succeed();
    }

    /** A right-click on the altar opens its menu, at that altar. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_menu_open")
    public static void altarOpensItsMenu(GameTestHelper h) {
        GlobalPos altar = TrialTestKit.altar(h);
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 6.5));
        h.getLevel().getBlockState(altar.pos()).useWithoutItem(h.getLevel(), p,
                new BlockHitResult(Vec3.atCenterOf(altar.pos()), Direction.UP, altar.pos(), false));
        h.assertTrue(p.containerMenu instanceof TrialAltarMenu m && altar.equals(m.altar()), "its menu, at this altar");
        p.closeContainer();
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class TrialAltarMenu`.

- [ ] **Step 3: Implement `TrialAltarMenu`**

Create `trial/TrialAltarMenu.java`:

```java
package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.CAMenu;
import com.celestialascent.core.Travel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Trial Altar's menu (B2b decision G): no slots; its state comes as extra data ({@link Data}); Start is a vanilla menu
 * button ({@link #button}) that the server checks again before it starts the run.
 */
public class TrialAltarMenu extends CAMenu {
    /** Button ids: rush.ordinal() x BUTTONS + tier (1 to 5). */
    public static final int BUTTONS = 8;

    /** One rush as its player sees it: unlocked, the tier cap, the first wins per tier (bit n: tier n), a win's coins, the best times per tier. */
    public record RushInfo(boolean unlocked, int cap, int firstWins, long coins, List<List<TrialRecords.Entry>> best) {}

    /** The menu's state for the player who opened it (decision G). */
    public record Data(boolean enabled, boolean running, List<RushInfo> rushes) {
        public RushInfo rush(Rush r) {
            return rushes.get(r.ordinal());
        }

        public static Data of(ServerPlayer p, GlobalPos altar) {
            TrialRecords records = TrialRecords.get(p.server);
            List<RushInfo> rushes = new ArrayList<>();
            for (Rush r : Rush.values()) {
                List<List<TrialRecords.Entry>> best = new ArrayList<>();
                for (AscensionTier t : AscensionTier.values()) best.add(records.best(r, t));
                rushes.add(new RushInfo(r.unlocked(p), r.cap(p).number, TrialProgress.firstWins(p, r), r.coins(), List.copyOf(best)));
            }
            return new Data(TrialConfig.enabled(), TrialRuns.get(p.server).at(altar) != null, List.copyOf(rushes));
        }

        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(enabled);
            buf.writeBoolean(running);
            for (RushInfo i : rushes) {
                buf.writeBoolean(i.unlocked());
                buf.writeVarInt(i.cap());
                buf.writeVarInt(i.firstWins());
                buf.writeVarLong(i.coins());
                for (List<TrialRecords.Entry> list : i.best()) {
                    buf.writeVarInt(list.size());
                    for (TrialRecords.Entry e : list) {
                        buf.writeVarLong(e.ticks());
                        buf.writeVarInt(e.names().size());
                        for (String n : e.names()) buf.writeUtf(n);
                    }
                }
            }
        }

        public static Data read(RegistryFriendlyByteBuf buf) {
            boolean enabled = buf.readBoolean(), running = buf.readBoolean();
            List<RushInfo> rushes = new ArrayList<>();
            for (int r = 0; r < Rush.values().length; r++) {
                boolean unlocked = buf.readBoolean();
                int cap = buf.readVarInt(), firsts = buf.readVarInt();
                long coins = buf.readVarLong();
                List<List<TrialRecords.Entry>> best = new ArrayList<>();
                for (int t = 0; t < AscensionTier.MAX; t++) {
                    int n = buf.readVarInt();
                    List<TrialRecords.Entry> list = new ArrayList<>();
                    for (int k = 0; k < n; k++) {
                        long ticks = buf.readVarLong();
                        int names = buf.readVarInt();
                        List<String> who = new ArrayList<>();
                        for (int m = 0; m < names; m++) who.add(buf.readUtf());
                        list.add(new TrialRecords.Entry(ticks, who));
                    }
                    best.add(List.copyOf(list));
                }
                rushes.add(new RushInfo(unlocked, cap, firsts, coins, List.copyOf(best)));
            }
            return new Data(enabled, running, List.copyOf(rushes));
        }
    }

    public final Data data;
    @Nullable
    private final GlobalPos altar;
    @Nullable
    private final ServerLevel arena;
    private final TrialArena.Grid grid;
    private final TrialTimings timings;

    /** The client's menu (IMenuTypeExtension): its state from the extra data. */
    public static TrialAltarMenu client(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        return new TrialAltarMenu(id, Data.read(buf), null, null, TrialArena.Grid.DEFAULT, TrialTimings.DEFAULT);
    }

    /** The server's menu: its altar, and where its runs go (the arena's level, grid and timings). */
    public TrialAltarMenu(int id, Data data, @Nullable GlobalPos altar, @Nullable ServerLevel arena, TrialArena.Grid grid, TrialTimings timings) {
        super(TrialItems.MENU.get(), id);
        this.data = data;
        this.altar = altar;
        this.arena = arena;
        this.grid = grid;
        this.timings = timings;
    }

    /** Opens the menu of the altar at {@code pos} for {@code p}: the state as extra data, runs into the trial dimension. */
    public static void open(ServerPlayer p, BlockPos pos) {
        GlobalPos altar = GlobalPos.of(p.level().dimension(), pos);
        Data data = Data.of(p, altar);
        ServerLevel arena = p.server.getLevel(Travel.TRIAL);
        p.openMenu(new SimpleMenuProvider((id, inv, player) -> new TrialAltarMenu(id, data, altar, arena, TrialArena.Grid.DEFAULT, TrialTimings.DEFAULT),
                Component.translatable("container.celestialascent.trial_altar")), data::write);
    }

    /** The button of a rush and tier. */
    public static int button(Rush rush, AscensionTier tier) {
        return rush.ordinal() * BUTTONS + tier.number;
    }

    /** The server's altar (null on the client). */
    public @Nullable GlobalPos altar() {
        return altar;
    }

    /** Start (decision G): checked again here; on success the menu closes and the run starts; a refusal stays on the action bar. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer sp) || altar == null || id < 0) return false;
        Rush rush = Rush.byIndex(id / BUTTONS);
        int tier = id % BUTTONS;
        if (rush == null || tier < 1 || tier > AscensionTier.MAX) return false;
        AscensionTier t = AscensionTier.of(tier);
        Component no = TrialStart.refusal(sp, altar, arena, rush, t);
        if (no != null) {
            sp.displayClientMessage(no.copy().withStyle(ChatFormatting.RED), true);
            return false;
        }
        sp.closeContainer();
        return TrialStart.tryStart(sp, altar, arena, rush, t, grid, timings) != null;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return altar == null || (player.level().dimension().equals(altar.dimension())
                && player.distanceToSqr(Vec3.atCenterOf(altar.pos())) <= TrialStart.ROSTER_RADIUS * TrialStart.ROSTER_RADIUS
                && player.level().getBlockState(altar.pos()).getBlock() instanceof TrialAltarBlock);
    }
}
```

In `trial/TrialItems.java` add the imports `net.minecraft.world.inventory.MenuType`, `net.neoforged.neoforge.common.extensions.IMenuTypeExtension`, `net.neoforged.neoforge.registries.DeferredHolder`, and after `RUSH_TROPHY_ITEM` add:

```java
    /** The Trial Altar's menu (decision G): its state as extra data. */
    public static final DeferredHolder<MenuType<?>, MenuType<TrialAltarMenu>> MENU =
            CAReg.MENUS.register("trial_altar", () -> IMenuTypeExtension.create(TrialAltarMenu::client));
```

In `trial/TrialAltarBlock.java` add the imports `net.minecraft.server.level.ServerPlayer`, `net.minecraft.world.InteractionResult`, `net.minecraft.world.entity.player.Player`, `net.minecraft.world.level.Level`, `net.minecraft.world.phys.BlockHitResult`, and after `codec` add:

```java
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) TrialAltarMenu.open(sp, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
```

In `datagen/LangGen.java`, append to `trial()`: `add("container.celestialascent.trial_altar", "Trial Altar");`. In `datagen/LangGenDe.java`, append to `trial()`: `de("container.celestialascent.trial_altar", "Prüfungsaltar");`. Run: `./gradlew runData`.

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_menu_'`
Expected: `All 3 required tests passed :)`.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 65> required tests passed :)`.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/trial src/main/java/com/celestialascent/test/TrialTestKit.java src/main/java/com/celestialascent/test/TrialMenuTests.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2b: the Trial Altar's menu (state as extra data, Start as a menu button checked again on the server)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 21: The Trial Altar's screen

**Files:**
- Create: `trial/TrialAltarLayout.java`, `client/TrialAltarScreen.java`
- Create (generated by the art script): `textures/gui/trial_altar.png`
- Modify: `tools/art/gen_trial.py` (the GUI), `client/ClientSetup.java` (the screen), `datagen/LangGen.java`, `datagen/LangGenDe.java` (the screen's texts)
- Generated: the two lang files
- Test: `test/TrialMenuTests.java` (one test added)

Decision G's screen (spec §3: "the four rushes, locked ones greyed with their condition; the tier, at most the lowest tier the player has unlocked among the rush's bosses; the cost; the best times"): the four rushes as buttons in two rows (a locked one inactive, its condition as its tooltip; the chosen one outlined in gold), a tier selector across the screen (`<` Tier III · Unbound `>`, from I to the rush's cap), then two columns: on the left the cost and the rewards (the first win's trophy and Trial Star, or "already yours" for a tier already won; each win's splitters and coins), on the right the chosen tier's best five times; a Start button at the bottom (inactive while the Trial is off, a run is going at this altar, or the rush is locked). Costs and rewards come from `Rush` on the client, the coins and times from the menu's data. The layout lives in `TrialAltarLayout` (no client classes), so a GameTest checks that every text fits in both languages (the B2a JEI page's pattern, `FontWidths`).

- [ ] **Step 1: Write the failing test**

Add to `test/TrialMenuTests.java` the imports `com.celestialascent.economy.Coins`, `com.celestialascent.trial.TrialAltarLayout`, `java.util.Locale`, `java.util.Map`, and:

```java
    /** Every text of the altar's screen fits its place in English and German (the default font): every line the screen draws. */
    @GameTest(template = CoreTests.FLOOR, batch = TrialPureTests.PURE)
    public static void trialScreenTextsFit(GameTestHelper h) {
        for (String lang : List.of("en_us", "de_de")) {
            Map<String, String> text = GuideTests.langFile(lang);
            h.assertTrue(text.containsKey("trial.celestialascent.menu.start"), lang + " has the screen's texts (run runData?)");
            for (Rush r : Rush.values()) {
                String title = text.get("trial.celestialascent.rush." + r.key());
                h.assertTrue(FontWidths.width(title) <= TrialAltarLayout.rushTextWidth(), lang + " \"" + title + "\" (" + FontWidths.width(title) + " px) fits its button");
            }
            for (AscensionTier t : AscensionTier.values()) {
                String line = t == AscensionTier.I ? String.format(Locale.ROOT, text.get("ascension.celestialascent.tier_plain"), t.roman())
                        : String.format(Locale.ROOT, text.get("ascension.celestialascent.tier_line"), t.roman(), text.get(t.nameKey()));
                h.assertTrue(FontWidths.width(line) <= TrialAltarLayout.tierTextWidth(), lang + " \"" + line + "\" fits between the arrows");
            }
            int small = TrialAltarLayout.smallTextWidth();
            String cost = String.format(Locale.ROOT, text.get("trial.celestialascent.menu.cost"),
                    String.format(Locale.ROOT, text.get("trial.celestialascent.cost.seals"), Rush.GREAT.seals()) + ", "
                            + String.format(Locale.ROOT, text.get("trial.celestialascent.menu.each_splitters"), 3));
            h.assertTrue(FontWidths.lines(cost, small) <= TrialAltarLayout.COST_LINES, lang + " the Great Rush's tier V cost: " + cost);
            for (Rush r : Rush.values()) {
                String first = String.format(Locale.ROOT, text.get("trial.celestialascent.menu.first"),
                        text.get("trial.celestialascent.rush." + r.key() + ".trophy"), text.get("item.celestialascent.trial_star"));
                h.assertTrue(FontWidths.lines(first, small) <= TrialAltarLayout.FIRST_LINES, lang + " the first win's rewards: " + first);
            }
            String each = String.format(Locale.ROOT, text.get("trial.celestialascent.menu.each"),
                    String.format(Locale.ROOT, text.get("trial.celestialascent.menu.each_splitters"), 6) + ", " + Coins.format(Rush.GREAT.coins()));
            h.assertTrue(FontWidths.lines(each, small) <= TrialAltarLayout.EACH_LINES, lang + " each win's rewards: " + each);
            String best = String.format(Locale.ROOT, text.get("trial.celestialascent.menu.best_line"), 5, "75:00.0", "Steve_Builder");
            h.assertTrue(FontWidths.lines(best, small) == 1, lang + " a best time with a 13-letter name on one line: " + best);
            for (AscensionTier t : AscensionTier.values()) {
                String heading = String.format(Locale.ROOT, text.get("trial.celestialascent.menu.best"),
                        String.format(Locale.ROOT, text.get("ascension.celestialascent.tier_plain"), t.roman()));
                h.assertTrue(FontWidths.lines(heading, small) == 1, lang + " the best times' heading on one line: " + heading);
            }
            String none = text.get("trial.celestialascent.menu.best_none");
            h.assertTrue(FontWidths.lines(none, small) == 1, lang + " no time yet, on one line: " + none);
            String done = text.get("trial.celestialascent.menu.first_done");
            h.assertTrue(FontWidths.lines(done, small) <= TrialAltarLayout.FIRST_LINES, lang + " a first win already had: " + done);
            String off = text.get("trial.celestialascent.menu.off");
            h.assertTrue(FontWidths.lines(off, small) <= TrialAltarLayout.OFF_LINES, lang + " the Trial off: " + off);
            String running = text.get("trial.celestialascent.menu.running");
            h.assertTrue(FontWidths.width(running) <= TrialAltarLayout.wideTextWidth(), lang + " a run going here, across the screen: " + running);
            String start = text.get("trial.celestialascent.menu.start");
            h.assertTrue(FontWidths.width(start) <= TrialAltarLayout.START_W - 8, lang + " the Start button's text: " + start);
        }
        h.succeed();
    }
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class TrialAltarLayout`.

- [ ] **Step 3: The layout**

Create `trial/TrialAltarLayout.java`:

```java
package com.celestialascent.trial;

/**
 * The Trial Altar's screen without the client (a GameTest checks every text fits, in both languages, for the default
 * font): the rushes as 2 x 2 buttons, the tier selector across the screen, the cost and rewards on the left and the best
 * times on the right in small text, Start at the bottom.
 */
public final class TrialAltarLayout {
    private TrialAltarLayout() {}

    public static final int WIDTH = 252, HEIGHT = 200;
    /** The rush buttons: two rows of two. */
    public static final int RUSH_X = 8, RUSH_Y = 18, RUSH_W = 116, RUSH_H = 20, RUSH_GAP = 4;
    /** The tier selector: two arrow buttons and the tier between them. */
    public static final int TIER_X = 8, TIER_Y = 66, TIER_W = 236, ARROW_W = 14, ARROW_H = 14;
    /** The two text columns (small text). */
    public static final int TEXT_Y = 88, LEFT_X = 8, RIGHT_X = 128, COLUMN_W = 116;
    /** The small text's scale and one small line on the screen. */
    public static final float SMALL = 0.75f;
    public static final int SMALL_LINE = 7;
    /** Lines the cost, the first win's rewards (German: four), each win's rewards and the Trial-is-off line may take. */
    public static final int COST_LINES = 2, FIRST_LINES = 4, EACH_LINES = 2, OFF_LINES = 3;
    /** The Start button. */
    public static final int START_X = 8, START_Y = 174, START_W = 236, START_H = 20;

    public static int rushX(Rush r) {
        return RUSH_X + (r.ordinal() % 2) * (RUSH_W + RUSH_GAP);
    }

    public static int rushY(Rush r) {
        return RUSH_Y + (r.ordinal() / 2) * (RUSH_H + RUSH_GAP);
    }

    /** A rush's name on its button. */
    public static int rushTextWidth() {
        return RUSH_W - 8;
    }

    /** The tier between the arrows. */
    public static int tierTextWidth() {
        return TIER_W - 2 * ARROW_W - 8;
    }

    /** A column's width in small text's unscaled pixels. */
    public static int smallTextWidth() {
        return (int) (COLUMN_W / SMALL);
    }

    /** The whole screen's width inside its margins in small text's unscaled pixels (the running line, under both columns). */
    public static int wideTextWidth() {
        return (int) ((WIDTH - 2 * LEFT_X) / SMALL);
    }

    /** Where the first win's rewards start, under the cost; and each win's, under them. */
    public static int firstY() {
        return TEXT_Y + (COST_LINES + 1) * SMALL_LINE;
    }

    public static int eachY() {
        return firstY() + (FIRST_LINES + 1) * SMALL_LINE;
    }

    /** The best times' heading (i = -1) and its lines (i = 0 to 4) in the right column. */
    public static int bestY(int i) {
        return TEXT_Y + (i + 1) * (SMALL_LINE + 1);
    }
}
```

- [ ] **Step 4: The screen**

Create `client/TrialAltarScreen.java`:

```java
package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.economy.Coins;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarMenu;
import com.celestialascent.trial.TrialRecords;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static com.celestialascent.trial.TrialAltarLayout.*;

/** The Trial Altar's screen (B2b decision G): choose a rush and a tier, see the cost, the rewards and the best times, start. */
public class TrialAltarScreen extends AbstractContainerScreen<TrialAltarMenu> {
    private static final ResourceLocation BG = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "textures/gui/trial_altar.png");
    private static final int TEXT = 0xF2E6C9, DIM = 0x9A9A9A, GOLD = 0xFFD966, HEAD = 0xBFB49A, RED = 0xFF8080;
    private final Map<Rush, Button> rushButtons = new EnumMap<>(Rush.class);
    private Button left, right, start;
    private Rush rush = Rush.TITANS;
    private int tier = 1;

    public TrialAltarScreen(TrialAltarMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = WIDTH;
        imageHeight = HEIGHT;
        for (Rush r : Rush.values()) {
            if (menu.data.rush(r).unlocked()) {
                rush = r;
                break;
            }
        }
    }

    @Override
    protected void init() {
        super.init();
        rushButtons.clear();
        for (Rush r : Rush.values()) {
            Button b = Button.builder(r.title(), btn -> select(r)).bounds(leftPos + rushX(r), topPos + rushY(r), RUSH_W, RUSH_H).build();
            if (!menu.data.rush(r).unlocked()) {
                b.active = false;
                b.setTooltip(Tooltip.create(r.condition()));
            }
            rushButtons.put(r, addRenderableWidget(b));
        }
        left = addRenderableWidget(Button.builder(Component.literal("<"), btn -> tier = Math.max(1, tier - 1))
                .bounds(leftPos + TIER_X, topPos + TIER_Y, ARROW_W, ARROW_H).build());
        right = addRenderableWidget(Button.builder(Component.literal(">"), btn -> tier = Math.min(cap(), tier + 1))
                .bounds(leftPos + TIER_X + TIER_W - ARROW_W, topPos + TIER_Y, ARROW_W, ARROW_H).build());
        start = addRenderableWidget(Button.builder(Component.translatable("trial.celestialascent.menu.start"), btn -> {
            if (minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TrialAltarMenu.button(rush, AscensionTier.of(tier)));
            }
        }).bounds(leftPos + START_X, topPos + START_Y, START_W, START_H).build());
    }

    private int cap() {
        return Math.max(1, menu.data.rush(rush).cap());
    }

    private void select(Rush r) {
        rush = r;
        tier = Math.min(tier, cap());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        left.active = tier > 1;
        right.active = tier < cap();
        start.active = menu.data.enabled() && !menu.data.running() && menu.data.rush(rush).unlocked();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.blit(BG, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        g.renderOutline(leftPos + rushX(rush) - 1, topPos + rushY(rush) - 1, RUSH_W + 2, RUSH_H + 2, 0xFFF2D27A); // the chosen rush
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, TEXT, false);
        AscensionTier t = AscensionTier.of(tier);
        Component tierLine = t.title();
        g.drawString(font, tierLine, TIER_X + TIER_W / 2 - font.width(tierLine) / 2, TIER_Y + 3, TEXT, false);
        if (!menu.data.enabled()) {
            small(g, Component.translatable("trial.celestialascent.menu.off"), LEFT_X, TEXT_Y, RED, OFF_LINES);
            return;
        }
        TrialAltarMenu.RushInfo info = menu.data.rush(rush);
        small(g, Component.translatable("trial.celestialascent.menu.cost", costText(t)), LEFT_X, TEXT_Y, TEXT, COST_LINES);
        boolean won = (info.firstWins() & (1 << t.number)) != 0;
        small(g, won ? Component.translatable("trial.celestialascent.menu.first_done")
                : Component.translatable("trial.celestialascent.menu.first", Component.translatable("trial.celestialascent.rush." + rush.key() + ".trophy"),
                Component.translatable("item.celestialascent.trial_star")), LEFT_X, firstY(), won ? DIM : GOLD, FIRST_LINES);
        small(g, Component.translatable("trial.celestialascent.menu.each", eachText(t, info)), LEFT_X, eachY(), TEXT, EACH_LINES);
        // The heading names the tier by its numeral only: "Bestzeiten (Stufe IV · Bedrängend)" would not fit the column.
        small(g, Component.translatable("trial.celestialascent.menu.best", Component.translatable("ascension.celestialascent.tier_plain", t.roman())),
                RIGHT_X, bestY(-1), HEAD, 1);
        List<TrialRecords.Entry> best = info.best().get(t.number - 1);
        if (best.isEmpty()) small(g, Component.translatable("trial.celestialascent.menu.best_none"), RIGHT_X, bestY(0), DIM, 1);
        for (int i = 0; i < best.size(); i++) {
            TrialRecords.Entry e = best.get(i);
            small(g, Component.translatable("trial.celestialascent.menu.best_line", i + 1, TrialRecords.time(e.ticks()), String.join(", ", e.names())),
                    RIGHT_X, bestY(i), TEXT, 1);
        }
        if (menu.data.running()) { // across the screen: the German line is wider than a column
            small(g, Component.translatable("trial.celestialascent.menu.running"), LEFT_X, START_Y - SMALL_LINE - 2, GOLD, 1, wideTextWidth());
        }
    }

    /** "10 Ascension Seals, 3 splitters of each boss" (Rush's cost, on the client). */
    private MutableComponent costText(AscensionTier t) {
        MutableComponent out = Component.translatable("trial.celestialascent.cost.seals", rush.seals());
        int each = rush.splittersPerBoss(t);
        if (each > 0) out.append(", ").append(splitters(each));
        return out;
    }

    /** "3 splitters of each boss, 585,000 ✦"; tier I the coins only. */
    private MutableComponent eachText(AscensionTier t, TrialAltarMenu.RushInfo info) {
        int each = rush.splitterReward(t);
        MutableComponent out = Component.empty();
        if (each > 0) out.append(splitters(each)).append(", ");
        return out.append(Coins.format(info.coins()));
    }

    private static Component splitters(int n) {
        return n == 1 ? Component.translatable("trial.celestialascent.menu.each_splitter") : Component.translatable("trial.celestialascent.menu.each_splitters", n);
    }

    /** Small text wrapped to a column, at most {@code maxLines} lines (the last cut to fit). */
    private void small(GuiGraphics g, Component text, int x, int y, int color, int maxLines) {
        small(g, text, x, y, color, maxLines, smallTextWidth());
    }

    /** Small text wrapped to {@code width} unscaled pixels, at most {@code maxLines} lines (the last cut to fit). */
    private void small(GuiGraphics g, Component text, int x, int y, int color, int maxLines, int width) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(SMALL, SMALL, 1);
        List<FormattedCharSequence> lines = font.split(maxLines == 1 ? font.substrByWidth(text, width) : text, width);
        for (int i = 0; i < Math.min(maxLines, lines.size()); i++) g.drawString(font, lines.get(i), 0, i * font.lineHeight, color, false);
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
```

(`font.substrByWidth(FormattedText, int)` returns a `FormattedText`; `font.split(FormattedText, int)` the lines. `Component` is a `FormattedText`; for the one-line case the cut text is split again, which yields its one line.)

In `client/ClientSetup.java`, in `screens`, after `e.register(Economy.QUEST_MENU.get(), QuestScreen::new);` add:

```java
        e.register(com.celestialascent.trial.TrialItems.MENU.get(), TrialAltarScreen::new); // B2b
```

- [ ] **Step 5: The GUI texture**

In `tools/art/gen_trial.py`, add to the docstring's list `textures/gui/trial_altar.png  the altar's menu: gen_gui's night-blue panel with gold trim, insets behind the rushes and the two text columns`, before `if __name__ == '__main__':` add:

```python
def trial_altar_gui():
    """The altar's menu (trial/TrialAltarLayout: 252 x 200 on gen_gui's 256 canvas): gen_gui's panel, a recessed band behind
    the rush buttons, the tier row left clear, two recessed columns for the cost and rewards and the best times, specks."""
    from gen_gui import Gui
    g = Gui(252, 200)
    g.panel()
    g.keep_clear(7, 5, 200, 14)          # the title
    g.inset(5, 15, 246, 63)              # behind the 2 x 2 rush buttons (8..240, 18..62)
    g.keep_clear(7, 65, 245, 81)         # the tier selector
    g.inset(5, 85, 123, 168)             # the cost and the rewards
    g.inset(125, 85, 246, 168)           # the best times
    g.keep_clear(7, 173, 245, 195)       # the Start button
    g.specks(seed=97)
    return g
```

and in the `__main__` block, before the `print`, add `trial_altar_gui().save('trial_altar')` (gen_gui's `Gui.save` writes `textures/gui/<name>.png`), and change the print to `print('wrote the Trial textures, the rush emblems and the altar GUI')`.

Run: `(cd tools/art && python gen_trial.py)`. Expected: the new `textures/gui/trial_altar.png`; every earlier texture byte-identical.

- [ ] **Step 6: The screen's texts**

In `datagen/LangGen.java`, append to `trial()`:

```java
        add("trial.celestialascent.menu.start", "Start the Trial");
        add("trial.celestialascent.menu.off", "The Trial is off on this server.");
        add("trial.celestialascent.menu.running", "A Trial is running at this altar.");
        add("trial.celestialascent.menu.cost", "Cost: %s");
        add("trial.celestialascent.menu.first", "First win at this tier: %s, %s");
        add("trial.celestialascent.menu.first_done", "First win at this tier: already yours");
        add("trial.celestialascent.menu.each", "Each win: %s");
        add("trial.celestialascent.menu.each_splitter", "1 splitter of each boss");
        add("trial.celestialascent.menu.each_splitters", "%s splitters of each boss");
        add("trial.celestialascent.menu.best", "Best times (%s)");
        add("trial.celestialascent.menu.best_none", "No time yet.");
        add("trial.celestialascent.menu.best_line", "%s. %s  %s");
```

In `datagen/LangGenDe.java`, append to `trial()`:

```java
        de("trial.celestialascent.menu.start", "Prüfung beginnen");
        de("trial.celestialascent.menu.off", "Die Prüfung ist auf diesem Server abgeschaltet.");
        de("trial.celestialascent.menu.running", "An diesem Altar läuft eine Prüfung.");
        de("trial.celestialascent.menu.cost", "Kosten: %s");
        de("trial.celestialascent.menu.first", "Erster Sieg auf dieser Stufe: %s, %s");
        de("trial.celestialascent.menu.first_done", "Erster Sieg auf dieser Stufe: schon deiner");
        de("trial.celestialascent.menu.each", "Jeder Sieg: %s");
        de("trial.celestialascent.menu.each_splitter", "1 Aufstiegssplitter je Boss");
        de("trial.celestialascent.menu.each_splitters", "%s Aufstiegssplitter je Boss");
        de("trial.celestialascent.menu.best", "Bestzeiten (%s)");
        de("trial.celestialascent.menu.best_none", "Noch keine Zeit.");
        de("trial.celestialascent.menu.best_line", "%s. %s  %s");
```

Run: `./gradlew runData`. Expected changes besides the sources: the two lang files.

- [ ] **Step 7: Run the test to see it pass, and build**

Run: `./gradlew runGameTestServer -PtestOnly='trialscreentextsfit'` then `./gradlew build`
Expected: `All 1 required tests passed :)`; `BUILD SUCCESSFUL` (the screen compiles against the client). If a text does not fit, shorten the text (both languages keep their meaning), never the check.

- [ ] **Step 8: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 66> required tests passed :)`.

- [ ] **Step 9: Commit**

```bash
git add src/main/java/com/celestialascent/trial/TrialAltarLayout.java src/main/java/com/celestialascent/client/TrialAltarScreen.java src/main/java/com/celestialascent/client/ClientSetup.java src/main/java/com/celestialascent/test/TrialMenuTests.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java tools/art/gen_trial.py src/main/resources/assets/celestialascent/textures/gui/trial_altar.png src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2b: the Trial Altar's screen (rushes, tier, cost, rewards, best times, Start) and its GUI texture

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 9: the rituals' stakes

### Task 22: Ritual refunds at the summoning sites (decision H)

**Files:**
- Modify: `titans/AltarBlock.java`, `boss/SummonAltarBlock.java`, `empire/ThroneBlock.java`, `abyss/AbyssItems.java` (a pending ritual at the payment, cleared once the boss joins the level), `trial/TrialEvents.java` (refunds at stop and start)
- Test: `test/TrialRitualTests.java`

Decision H (from the B2a final review): the summon sites take the payment at the click and spawn the boss from an in-memory `Scheduler` task 60 to 80 ticks later, so a stop or a crash in between loses the seal, the splitters and the offering. Each site that pays before a delayed spawn (the titan altars, the celestial altars, the throne, the Abyssal Beacon; the pylon pays and spawns in the same tick) now records a pending ritual when it pays (`PendingItems.ritualPaid`: the payer and what was taken: `ritualCost(tier, boss, offering)`, the offering copied before it is used up; nothing for a creative payer) and clears it when the boss has joined the level (`ritualDone` only if `addFreshEntity` succeeded: a spawn that fails, its entity not created or not added, stays refundable). Leftovers at `ServerStoppingEvent`, or found at `ServerStartedEvent` (a crash), become items owed to the payer (`refundRituals`, run before the runs' aborts so an abort that throws cannot skip it), delivered at the next login (Task 16's `welcome`). Each site's change is a few added lines; a private method gains a parameter.

The tests never leave a boss behind, passed or failed: a summon's boss comes 60 to 80 ticks after the click from a task that does not check its block, so each test captures every value right after the click (and after the stop or start it calls), then waits for the boss with B2a's `AscensionAltarTests.afterTheBoss`, which discards it first and only then runs the checks. One test per site (the titan altar, a celestial altar, the throne, the Abyssal Beacon), and one for the refunds at a stop and at a start.

- [ ] **Step 1: Write the failing tests**

Create `test/TrialRitualTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.AbyssItems;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.boss.SummonAltarBlock;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.core.FacingBlock;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.AltarBlock;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import com.celestialascent.trial.PendingItems;
import com.celestialascent.trial.TrialEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * The summoning rituals' stakes (B2b decision H): kept from the payment to the spawn, refunded if a stop or a crash comes
 * between. Every check runs in {@link AscensionAltarTests#afterTheBoss}, after the boss came and was discarded: a check
 * failing earlier would leave the scheduled boss to arrive after the test, in later batches.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TrialRitualTests {
    private TrialRitualTests() {}

    /** The shrine altar's place in the titan tests (helper coordinates). */
    static final BlockPos FROST_ALTAR = new BlockPos(8, 2, 4);

    /** This payer's pending rituals' stakes. */
    static List<List<ItemStack>> stakes(MinecraftServer server, ServerPlayer p) {
        return PendingItems.get(server).rituals().values().stream().filter(r -> r.payer().equals(p.getUUID())).map(PendingItems.Ritual::items).toList();
    }

    /** The seal and the Frost sigil, a tier II titan summon's stake. */
    static List<ItemStack> frostStake() {
        return List.of(new ItemStack(AscensionItems.SEAL.get()), new ItemStack(Titans.SIGILS.get(Element.FROST).get()));
    }

    /** A shrine altar at {@link #FROST_ALTAR} and a player who summons the Frost Titan there at tier II (seal and sigil in hand). */
    static ServerPlayer summonFrost(GameTestHelper h) {
        BlockPos abs = h.absolutePos(FROST_ALTAR);
        h.setBlock(FROST_ALTAR, Titans.ALTARS.get(Element.FROST).get());
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 1.5));
        AscensionProgress.set(p, AscensionAltarTests.FROST, 1);
        ((AltarBlock.AltarBlockEntity) h.getLevel().getBlockEntity(abs)).tierSelections().set(p.getUUID(), 2);
        ItemStack sigil = new ItemStack(Titans.SIGILS.get(Element.FROST).get());
        p.setItemInHand(InteractionHand.MAIN_HAND, sigil);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        h.getLevel().getBlockState(abs).useItemOn(sigil, h.getLevel(), p, InteractionHand.MAIN_HAND, AscensionAltarTests.hit(abs));
        TrialTestKit.afterTest(h, () -> h.setBlock(FROST_ALTAR, Blocks.AIR)); // the titan: afterTheBoss discards it
        return p;
    }

    /** Where a titan test's titan comes. */
    static AABB aroundFrost(GameTestHelper h) {
        return new AABB(h.absolutePos(FROST_ALTAR)).inflate(32);
    }

    /** Decision H: the stake (the seal and the sigil) is recorded at the payment and cleared as the titan comes. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_ritual_titan", timeoutTicks = 160)
    public static void titanRitualStakeClearedAtTheSpawn(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = summonFrost(h);
        int seals = AscensionAltar.seals(p);
        List<List<ItemStack>> stake = stakes(server, p);
        AscensionAltarTests.afterTheBoss(h, FrostTitan.class, aroundFrost(h), "the titan came", titan -> {
            CoreTests.eq(h, 0, seals, "the seal paid");
            CoreTests.eq(h, 1, stake.size(), "one pending ritual");
            h.assertTrue(TrialSaveTests.same(frostStake(), stake.get(0)), "its stake: the seal and the sigil");
            CoreTests.eq(h, List.of(), stakes(server, p), "its stake is spent");
        });
    }

    /**
     * Decision H: a stop between the payment and the spawn refunds the stake at the next login; a ritual still pending at a
     * start (a crash skipped the stop) is owed the same way.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_ritual_refund", timeoutTicks = 160)
    public static void stopBeforeTheSpawnRefundsTheStake(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = summonFrost(h);
        TrialTestKit.afterTest(h, () -> PendingItems.get(server).take(p.getUUID()));
        TrialEvents.stopping(server); // what ServerStoppingEvent runs (the Scheduler's task would then be dropped)
        List<List<ItemStack>> afterStop = stakes(server, p);
        List<ItemStack> owed = PendingItems.get(server).of(p.getUUID());
        TrialEvents.welcome(p); // the next login
        int seals = AscensionAltar.seals(p), sigils = p.getInventory().countItem(Titans.SIGILS.get(Element.FROST).get());
        UUID crashed = PendingItems.get(server).ritualPaid(p, List.of(new ItemStack(AscensionItems.SEAL.get()))); // paid, then a crash
        TrialEvents.started(server); // what ServerStartedEvent runs
        boolean crashedGone = !PendingItems.get(server).rituals().containsKey(crashed);
        List<ItemStack> owedAfterStart = PendingItems.get(server).of(p.getUUID());
        AscensionAltarTests.afterTheBoss(h, FrostTitan.class, aroundFrost(h), "the titan came (the game server goes on here)", titan -> {
            CoreTests.eq(h, List.of(), afterStop, "no pending ritual after the stop");
            h.assertTrue(TrialSaveTests.same(frostStake(), owed), "the stake owed to the payer");
            CoreTests.eq(h, 1, seals, "the seal back at the login");
            CoreTests.eq(h, 1, sigils, "the sigil back");
            h.assertTrue(crashedGone, "a ritual found at a start is no longer pending");
            h.assertTrue(TrialSaveTests.same(List.of(new ItemStack(AscensionItems.SEAL.get())), owedAfterStart), "and is owed to its payer (a crash)");
        });
    }

    /** Decision H at a celestial altar (a SummonAltarBlock): the Seraph's stake (a seal and its Stardust) recorded and spent as it comes. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_ritual_stars", timeoutTicks = 160)
    public static void celestialAltarStakeClearedAtTheSpawn(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        BlockPos rel = new BlockPos(8, 2, 3), abs = h.absolutePos(rel);
        h.setBlock(rel, Stars.SERAPH_ALTAR.get());
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 1.5));
        AscensionProgress.set(p, TrialTestKit.id("astral_seraph"), 1);
        ((SummonAltarBlock.AltarEntity) h.getLevel().getBlockEntity(abs)).tierSelections().set(p.getUUID(), 2);
        ItemStack dust = new ItemStack(Stars.STARDUST.get(), 16);
        p.setItemInHand(InteractionHand.MAIN_HAND, dust);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        h.getLevel().getBlockState(abs).useItemOn(dust, h.getLevel(), p, InteractionHand.MAIN_HAND, AscensionAltarTests.hit(abs));
        TrialTestKit.afterTest(h, () -> h.setBlock(rel, Blocks.AIR));
        List<List<ItemStack>> stake = stakes(server, p);
        AscensionAltarTests.afterTheBoss(h, AstralSeraph.class, new AABB(abs).inflate(32), "the Seraph came", boss -> {
            CoreTests.eq(h, 1, stake.size(), "one pending ritual");
            h.assertTrue(TrialSaveTests.same(List.of(new ItemStack(AscensionItems.SEAL.get()), new ItemStack(Stars.STARDUST.get(), 16)), stake.get(0)),
                    "its stake: the seal and the Stardust");
            CoreTests.eq(h, List.of(), stakes(server, p), "its stake is spent");
        });
    }

    /** Decision H: the throne's stake (the heart, tier I) recorded and cleared as the Colossus wakes. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_ritual_throne", timeoutTicks = 160)
    public static void throneRitualStakeClearedAtTheSpawn(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        BlockPos rel = new BlockPos(8, 2, 3), abs = h.absolutePos(rel);
        h.setBlock(rel, Empire.THRONE.get().defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 1.5));
        ItemStack heart = new ItemStack(Empire.DRAGON_HEART.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, heart);
        h.getLevel().getBlockState(abs).useItemOn(heart, h.getLevel(), p, InteractionHand.MAIN_HAND, AscensionAltarTests.hit(abs));
        TrialTestKit.afterTest(h, () -> h.setBlock(rel, Blocks.AIR));
        List<List<ItemStack>> stake = stakes(server, p);
        AscensionAltarTests.afterTheBoss(h, EnderColossus.class, new AABB(abs).inflate(32), "the Colossus woke", boss -> {
            CoreTests.eq(h, 1, stake.size(), "one pending ritual");
            h.assertTrue(TrialSaveTests.same(List.of(new ItemStack(Empire.DRAGON_HEART.get())), stake.get(0)), "the heart is the stake");
            CoreTests.eq(h, List.of(), stakes(server, p), "its stake is spent");
        });
    }

    /** Decision H at the Abyssal Beacon: its stake (the seal, and the beacon with its tier) recorded and spent as the Sovereign wakes. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2b_ritual_beacon", timeoutTicks = 200)
    public static void beaconStakeClearedAtTheSpawn(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = TrialTestKit.playerOnFloor(h, new Vec3(8.5, 2, 8.5));
        AscensionProgress.set(p, TrialTestKit.id("void_sovereign"), 1);
        ItemStack beacon = new ItemStack(Abyss.ABYSSAL_BEACON.get());
        beacon.set(AscensionItems.TIER.get(), 2);
        p.setItemInHand(InteractionHand.MAIN_HAND, beacon);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        AABB around = new AABB(p.blockPosition()).inflate(128);
        AbyssItems.AbyssalBeacon.summon(h.getLevel(), p, InteractionHand.MAIN_HAND, beacon); // its summon path, as B2a's beacon test calls it
        List<List<ItemStack>> stake = stakes(server, p);
        AscensionAltarTests.afterTheBoss(h, VoidSovereign.class, around, "the Sovereign woke", boss -> {
            CoreTests.eq(h, 1, stake.size(), "one pending ritual");
            CoreTests.eq(h, 2, stake.get(0).size(), "its stake: the seal and the beacon");
            h.assertTrue(stake.get(0).get(0).is(AscensionItems.SEAL.get()), "the seal");
            ItemStack kept = stake.get(0).get(1);
            h.assertTrue(kept.is(Abyss.ABYSSAL_BEACON.get()) && Integer.valueOf(2).equals(kept.get(AscensionItems.TIER.get())), "the beacon with its tier");
            CoreTests.eq(h, List.of(), stakes(server, p), "its stake is spent");
        });
    }
}
```

(`AscensionAltarTests.afterTheBoss`, `hit` and `FROST` are package-private in the same `test` package; `TrialSaveTests.same` compares two lists stack by stack, Task 4.)

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_ritual_'`
Expected: FAIL: `one pending ritual: expected 1 but was 0` (the titan, celestial altar, throne and beacon tests) and `the stake owed to the payer` (the refund test): no site records a stake yet, and the stop refunds none. Each boss still came and was discarded before the check.

- [ ] **Step 3: The four sites**

In `titans/AltarBlock.java`, in `useItemOn`, replace

```java
        AscensionTier tier = AscensionAltar.payFor(player, be.tierSelections(), ascensionBoss(state));
        if (tier == null) return ItemInteractionResult.CONSUME;
        if (!player.getAbilities().instabuild) stack.shrink(1);
```

with

```java
        AscensionTier tier = AscensionAltar.payFor(player, be.tierSelections(), ascensionBoss(state));
        if (tier == null) return ItemInteractionResult.CONSUME;
        // B2b (decision H): the stake is kept until the titan comes; a stop or a crash before that refunds it.
        java.util.UUID ritual = com.celestialascent.trial.PendingItems.get(sl.getServer()).ritualPaid(player,
                com.celestialascent.trial.PendingItems.ritualCost(tier, ascensionBoss(state), stack.copyWithCount(1)));
        if (!player.getAbilities().instabuild) stack.shrink(1);
```

replace `startRitual(sl, pos, dir, be, tier);` with `startRitual(sl, pos, dir, be, tier, ritual);`, the signature

```java
    private void startRitual(ServerLevel sl, BlockPos pos, Vec3 dir, AltarBlockEntity be, AscensionTier tier) {
```

with

```java
    private void startRitual(ServerLevel sl, BlockPos pos, Vec3 dir, AltarBlockEntity be, AscensionTier tier, @org.jetbrains.annotations.Nullable java.util.UUID ritual) {
```

and in its spawn task replace

```java
            sl.addFreshEntity(titan);
```

with

```java
            // The stake is spent once the titan is in the level; a spawn that failed stays refundable (decision H).
            if (sl.addFreshEntity(titan)) com.celestialascent.trial.PendingItems.get(sl.getServer()).ritualDone(ritual);
```

In `boss/SummonAltarBlock.java`, in `useItemOn`, replace

```java
        AscensionTier tier = AscensionAltar.payFor(player, be.tierSelections(), ascensionBoss(state));
        if (tier == null) return ItemInteractionResult.CONSUME;
        if (!player.getAbilities().instabuild) stack.shrink(count);
```

with

```java
        AscensionTier tier = AscensionAltar.payFor(player, be.tierSelections(), ascensionBoss(state));
        if (tier == null) return ItemInteractionResult.CONSUME;
        // B2b (decision H): the stake is kept until the boss comes; a stop or a crash before that refunds it.
        java.util.UUID ritual = com.celestialascent.trial.PendingItems.get(sl.getServer()).ritualPaid(player,
                com.celestialascent.trial.PendingItems.ritualCost(tier, ascensionBoss(state), stack.copyWithCount(count)));
        if (!player.getAbilities().instabuild) stack.shrink(count);
```

and in its spawn task replace

```java
            sl.addFreshEntity(b);
```

with

```java
            // The stake is spent once the boss is in the level; a spawn that failed stays refundable (decision H).
            if (sl.addFreshEntity(b)) com.celestialascent.trial.PendingItems.get(sl.getServer()).ritualDone(ritual);
```

In `empire/ThroneBlock.java`, in `useItemOn`, replace

```java
        if (tier == null) return ItemInteractionResult.CONSUME;
        if (!player.getAbilities().instabuild) stack.shrink(1);
        Vec3 c = Vec3.atCenterOf(pos);
```

with

```java
        if (tier == null) return ItemInteractionResult.CONSUME;
        // B2b (decision H): the stake is kept until the Colossus wakes; a stop or a crash before that refunds it.
        java.util.UUID ritual = com.celestialascent.trial.PendingItems.get(sl.getServer()).ritualPaid(player,
                com.celestialascent.trial.PendingItems.ritualCost(tier, ascensionBoss(state), stack.copyWithCount(1)));
        if (!player.getAbilities().instabuild) stack.shrink(1);
        Vec3 c = Vec3.atCenterOf(pos);
```

and in its spawn task replace

```java
            sl.addFreshEntity(boss);
```

with

```java
            // The stake is spent once the Colossus is in the level; a spawn that failed stays refundable (decision H).
            if (sl.addFreshEntity(boss)) com.celestialascent.trial.PendingItems.get(sl.getServer()).ritualDone(ritual);
```

In `abyss/AbyssItems.java`, in `AbyssalBeacon.summon`, replace

```java
            if (tier == null) return InteractionResultHolder.fail(stack);
            if (!player.getAbilities().instabuild) stack.shrink(1);
```

with

```java
            if (tier == null) return InteractionResultHolder.fail(stack);
            // B2b (decision H): the stake (the beacon with its tier) is kept until the Sovereign comes; a stop or a crash refunds it.
            java.util.UUID ritual = com.celestialascent.trial.PendingItems.get(sl.getServer()).ritualPaid(player,
                    com.celestialascent.trial.PendingItems.ritualCost(tier, sovereign, stack.copyWithCount(1)));
            if (!player.getAbilities().instabuild) stack.shrink(1);
```

and in its spawn task replace

```java
                sl.addFreshEntity(boss);
```

with

```java
                // The stake is spent once the Sovereign is in the level; a spawn that failed stays refundable (decision H).
                if (sl.addFreshEntity(boss)) com.celestialascent.trial.PendingItems.get(sl.getServer()).ritualDone(ritual);
```

(Each `ritual` is effectively final: the lambdas capture it. `ascensionBoss(state)` is each block's `SummoningBlock` boss, the id `payFor` used. Each replaced `addFreshEntity` line is the only one in its file. A refunded summon leaves its altar on its saved cooldown, the titan altars' `lastSummon` and the celestial altars' `last`: accepted, BALANCE.md says so, Task 25.)

- [ ] **Step 4: The refunds at stop and start**

In `trial/TrialEvents.java`, replace

```java
    public static void stopping(MinecraftServer server) {
        TrialFlow.abortAll(server);
    }
```

with

```java
    public static void stopping(MinecraftServer server) {
        PendingItems.get(server).refundRituals(); // decision H: summons paid but not yet spawned (first: an abort cannot skip it)
        TrialFlow.abortAll(server);
    }
```

and

```java
    public static void started(MinecraftServer server) {
        TrialFlow.abortAll(server);
    }
```

with

```java
    public static void started(MinecraftServer server) {
        PendingItems.get(server).refundRituals(); // decision H: summons a crash cut short (first: an abort cannot skip it)
        TrialFlow.abortAll(server);
    }
```

and in the javadocs of both, add "and the summoning rituals' stakes refunded (decision H)".

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2b_ritual_|^b2a_altar'`
Expected: every test passes (the five new ones and B2a's altar tests, whose summons now record and clear a stake; report the count).

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 71> required tests passed :)`.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/titans/AltarBlock.java src/main/java/com/celestialascent/boss/SummonAltarBlock.java src/main/java/com/celestialascent/empire/ThroneBlock.java src/main/java/com/celestialascent/abyss/AbyssItems.java src/main/java/com/celestialascent/trial/TrialEvents.java src/main/java/com/celestialascent/test/TrialRitualTests.java
git commit -F - <<'EOF'
B2b: the summoning rituals' stakes kept from the payment to the spawn, refunded after a stop or a crash (decision H)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 10: texts

### Task 23: The Codex chapter "The Trial" and the JEI pages

**Files:**
- Modify: `guide/GuideChapters.java` (chapter `trial` after `ascension_tiers`), `compat/jei/CelestialJeiPlugin.java` (three info pages, the rush trophy's subtypes), `datagen/LangGen.java`, `datagen/LangGenDe.java` (the JEI texts), `test/GuideTests.java` (two tests)
- Generated: the two lang files

Decision I: the chapter `trial`, "The Trial" / "Die Prüfung" (the `ascendant` chapter owns "Ascension"), right after `ascension_tiers`: the rushes and their unlocks, the altar and the costs, the run and the pause, death and leaving, rewards and best times, the no-building rule, the switch. Every number it quotes is checked against the code (`TrialStart.ROSTER_RADIUS`, `TrialTimings.DEFAULT`, `TrialFlow.HEAL_SHARE`, `Rush.REWARD`, `Rush.splitterReward`, `TrialRecords.KEEP`); it quotes no coin amount (the coins depend on the boss drops and the reader's number format: the altar shows them). JEI: info pages for the Trial Star, the rush trophy (each rush and tier its own item, through a subtype interpreter on the block-state component) and the Trial Altar (its recipe shows by itself). German numbers; the B2b terms ("Ansturm", "Prüfung", "Prüfungsstern").

- [ ] **Step 1: Write the failing tests**

Add to `test/GuideTests.java` the imports `com.celestialascent.trial.Rush`, `com.celestialascent.trial.TrialFlow`, `com.celestialascent.trial.TrialRecords`, `com.celestialascent.trial.TrialStart`, `com.celestialascent.trial.TrialTimings`, and:

```java
    /**
     * The chapter "The Trial" (B2b decision I): right after Ascension Tiers, every string in both generated language files,
     * German numbers, and every number the code's: the roster's radius, a seal per boss, the pause, the heal to half, the
     * rewards x1.5 and their splitters per tier, the best five times.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void trialChapter(GameTestHelper h) {
        GuideBook.Chapter c = GuideChapters.byId("trial");
        h.assertTrue(c != null, "the codex has a Trial chapter");
        List<String> order = GuideChapters.ALL.stream().map(GuideBook.Chapter::id).toList();
        h.assertTrue(order.indexOf("trial") == order.indexOf("ascension_tiers") + 1, "right after Ascension Tiers: " + order);
        Map<String, String> en = langFile("en_us"), de = langFile("de_de");
        CoreTests.eq(h, "The Trial", en.get(c.titleKey()), "the English title");
        CoreTests.eq(h, "Die Prüfung", de.get(c.titleKey()), "the German title");
        List<String> keys = new ArrayList<>();
        keys.add(c.titleKey());
        for (GuideBook.Element e : c.elements()) {
            if (e instanceof GuideBook.Heading hd) keys.add(hd.key());
            else if (e instanceof GuideBook.Text t) keys.add(t.key());
        }
        var strings = GuideBook.strings();
        for (String key : keys) {
            String e = en.get(key), d = de.get(key);
            h.assertTrue(e != null && !e.isBlank() && !e.equals(key), "English text for " + key + " (run runData?)");
            h.assertTrue(d != null && !d.isBlank() && !d.equals(key), "German text for " + key + " (run runData?)");
            h.assertTrue(!e.equals(d), "German differs from English: " + key);
            CoreTests.eq(h, strings.get(key)[0], e, "en_us is up to date for " + key);
            CoreTests.eq(h, strings.get(key)[1], d, "de_de is up to date for " + key);
            h.assertFalse(d.matches("(?s).*\\d\\.\\d.*"), "no decimal point in German: " + d);
            h.assertFalse(d.matches("(?s).*\\d%.*"), "a space before the percent sign in German: " + d);
        }
        String p = GuideBook.PREFIX + "trial.";
        String altar = en.get(p + "altar.text"), altarDe = de.get(p + "altar.text");
        int radius = (int) TrialStart.ROSTER_RADIUS;
        h.assertTrue(altar.contains("within " + radius + " blocks") && altarDe.contains("Umkreis von " + radius + " Blöcken"), "the roster's radius: " + altar);
        h.assertTrue(altar.contains("1 Ascension Seal per boss") && altarDe.contains("1 Aufstiegssiegel je Boss"), "a seal per boss");
        String flow = en.get(p + "flow.text"), flowDe = de.get(p + "flow.text");
        int pause = TrialTimings.DEFAULT.pause() / 20;
        h.assertTrue(flow.contains(pause + "-second pause") && flowDe.contains("Pause von " + pause + " Sekunden"), "the pause: " + flow);
        CoreTests.eq(h, 0.5f, TrialFlow.HEAL_SHARE, "the heal the text calls half");
        h.assertTrue(flow.contains("healed to half") && flowDe.contains("auf die Hälfte geheilt"), "healed to half");
        String rewards = en.get(p + "rewards.text"), rewardsDe = de.get(p + "rewards.text");
        CoreTests.eq(h, 1.5, Rush.REWARD, "the rewards the text calls one and a half times");
        h.assertTrue(rewards.contains("one and a half times") && rewardsDe.contains("eineinhalbmal"), "x1.5");
        String seq = Rush.STARS.splitterReward(AscensionTier.II) + " at tier II, " + Rush.STARS.splitterReward(AscensionTier.III) + " at III, "
                + Rush.STARS.splitterReward(AscensionTier.IV) + " at IV, " + Rush.STARS.splitterReward(AscensionTier.V) + " at V";
        String seqDe = Rush.STARS.splitterReward(AscensionTier.II) + " auf Stufe II, " + Rush.STARS.splitterReward(AscensionTier.III) + " auf III, "
                + Rush.STARS.splitterReward(AscensionTier.IV) + " auf IV, " + Rush.STARS.splitterReward(AscensionTier.V) + " auf V";
        h.assertTrue(rewards.contains(seq) && rewardsDe.contains(seqDe), "the splitters per tier: " + seq);
        CoreTests.eq(h, 5, TrialRecords.KEEP, "the best times the text calls five");
        h.assertTrue(en.get(p + "rewards.times").contains("five best times") && de.get(p + "rewards.times").contains("fünf besten Zeiten"), "the best five");
        h.succeed();
    }

    /** B2b's JEI pages: the Trial Star, the rush trophy, the Trial Altar, in both languages with German numbers. */
    @GameTest(template = CoreTests.FLOOR)
    public static void trialJeiTexts(GameTestHelper h) {
        Map<String, String> en = langFile("en_us"), de = langFile("de_de");
        for (String key : List.of("jei.celestialascent.info.trial_star", "jei.celestialascent.info.rush_trophy", "jei.celestialascent.info.trial_altar")) {
            h.assertTrue(en.get(key) != null && !en.get(key).isBlank(), "English " + key + " (run runData?)");
            h.assertTrue(de.get(key) != null && !de.get(key).isBlank() && !de.get(key).equals(en.get(key)), "German " + key);
            h.assertFalse(de.get(key).matches("(?s).*\\d\\.\\d.*"), "no decimal point in German: " + de.get(key));
        }
        int radius = (int) TrialStart.ROSTER_RADIUS;
        h.assertTrue(en.get("jei.celestialascent.info.trial_altar").contains(radius + " blocks"), "the altar's page quotes the roster's radius");
        h.succeed();
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='trialchapter|trialjeitexts'`
Expected: FAIL, `the codex has a Trial chapter` and `English jei.celestialascent.info.trial_star (run runData?)`.

- [ ] **Step 3: The chapter**

In `guide/GuideChapters.java`, right before

```java
            // ------------------------------------------------------------------ titans
            chapter("titans", Titans.CORES.get(Element.FROST), "Elemental Titans", "Elementar-Titanen")
```

add:

```java
            // ------------------------------------------------------------------ the Trial (B2b)
            chapter("trial", com.celestialascent.trial.TrialItems.TRIAL_ALTAR, "The Trial", "Die Prüfung")
                    .p("intro",
                            "The Trial sends a group through the bosses of a region one after another, in an arena of its own: a rush. Win it, and every boss of the rush counts as beaten at the rush's tier.",
                            "Die Prüfung schickt eine Gruppe nacheinander durch die Bosse einer Region, in einer eigenen Arena: ein Ansturm. Gewinnst du ihn, zählt jeder Boss des Ansturms als auf dessen Stufe besiegt.")
                    .h("rushes", "The rushes", "Die Anstürme")
                    .p("rushes.text",
                            "Titans: the Frost, Tide, Storm and Magma Titan, open once you have defeated all four. Empire & Abyss: the Sentinel Construct, the Ender Colossus and the Void Sovereign, open once you have defeated all three. Stars: the Astral Seraph, the Nebula Leviathan and the Sun Herald, open once you have defeated all three. The Great Rush: all ten, from the Frost Titan to the Void Sovereign, open once you have won the other three rushes at any tier.",
                            "Titanen: der Frost-, Gezeiten-, Sturm- und Magmatitan, offen, sobald du alle vier besiegt hast. Imperium & Abgrund: das Wächterkonstrukt, der Ender-Koloss und der Leerenherrscher, offen, sobald du alle drei besiegt hast. Sterne: der Astralseraph, der Nebelleviathan und der Sonnenherold, offen, sobald du alle drei besiegt hast. Der Große Ansturm: alle zehn, vom Frosttitan bis zum Leerenherrscher, offen, sobald du die anderen drei Anstürme auf beliebiger Stufe gewonnen hast.")
                    .h("altar", "The Trial Altar", "Der Prüfungsaltar")
                    .p("altar.text",
                            "Craft a Trial Altar from 4 Ascension Seals, 4 obsidian and a lodestone and right-click it. Choose a rush and a tier: at most the lowest tier you have unlocked among the rush's bosses. A run costs 1 Ascension Seal per boss, and from tier III on also the splitters of each boss that a single summon at that tier costs. The player who starts pays, and everyone within 8 blocks of the altar goes along.",
                            "Stelle einen Prüfungsaltar aus 4 Aufstiegssiegeln, 4 Obsidian und einem Leitstein her und klicke ihn mit Rechts an. Wähle einen Ansturm und eine Stufe: höchstens die niedrigste Stufe, die du bei den Bossen des Ansturms freigeschaltet hast. Ein Durchgang kostet 1 Aufstiegssiegel je Boss und ab Stufe III außerdem die Aufstiegssplitter jedes Bosses, die eine einzelne Beschwörung auf dieser Stufe kostet. Wer startet, bezahlt, und jeder im Umkreis von 8 Blöcken um den Altar kommt mit.")
                    .craft("trial_altar")
                    .h("flow", "The run", "Der Durchgang")
                    .p("flow.text",
                            "The group arrives in a colosseum floating in a starry void, one for each run. The bosses come one after another, each with its short intro. Between two bosses there is a 15-second pause: everyone below half health is healed to half (their effects stay), and the arena is cleared of adds and restored. Food and potions are allowed. Your time runs from the first boss to the last boss's death, pauses included.",
                            "Die Gruppe kommt in einem Kolosseum an, das in einer sternenklaren Leere schwebt, eines für jeden Durchgang. Die Bosse kommen nacheinander, jeder mit seiner kurzen Einleitung. Zwischen zwei Bossen gibt es eine Pause von 15 Sekunden: Wer unter der Hälfte seiner Lebenspunkte ist, wird auf die Hälfte geheilt (seine Effekte bleiben), und die Arena wird von Helfern geräumt und wiederhergestellt. Essen und Tränke sind erlaubt. Deine Zeit läuft vom ersten Boss bis zum Tod des letzten, Pausen eingeschlossen.")
                    .tip("flow.build",
                            "Nobody can break or place blocks in the Trial, nor empty a bucket: take cover behind the arena's pillars instead.",
                            "In der Prüfung kann niemand Blöcke abbauen oder setzen und keinen Eimer ausleeren: Geh stattdessen hinter den Säulen der Arena in Deckung.")
                    .h("death", "Death and leaving", "Tod und Verlassen")
                    .p("death.text",
                            "Nothing is lost in the Trial: if you die, you keep your inventory and respawn at the altar, and the others fight on. Right-click the Return Beacon at the arena's edge twice to give up. If you log out, you are back at the altar when you log in again. When nobody is left in the arena, the run has failed and its costs are spent. If the server stops during a run, the player who paid gets the costs back at their next login.",
                            "In der Prüfung geht nichts verloren: Stirbst du, behältst du dein Inventar und erscheinst am Altar wieder, und die anderen kämpfen weiter. Klicke zweimal mit Rechts auf das Rückkehrfeuer am Rand der Arena, um aufzugeben. Meldest du dich ab, bist du beim nächsten Anmelden wieder am Altar. Ist niemand mehr in der Arena, ist der Durchgang gescheitert, und seine Kosten sind verbraucht. Hält der Server während eines Durchgangs an, bekommt der Spieler, der bezahlt hat, die Kosten beim nächsten Anmelden zurück.")
                    .h("rewards", "Rewards", "Belohnungen")
                    .p("rewards.text",
                            "A win pays everyone still in the arena: of each boss the splitters of that tier one and a half times over, rounded down (1 at tier II, 3 at III, 4 at IV, 6 at V; none at tier I), and coins worth one and a half times the normal coin loot of all the rush's bosses. Your first win of each rush at each tier also brings a rush trophy (the rush's emblem on a plinth, framed for its tier) and a Trial Star, a rare material the armor's coming highest stage will need. The bosses of a rush drop nothing themselves, but the win counts as a win at its tier at each of them.",
                            "Ein Sieg belohnt jeden, der noch in der Arena ist: von jedem Boss die Aufstiegssplitter dieser Stufe eineinhalbmal, abgerundet (1 auf Stufe II, 3 auf III, 4 auf IV, 6 auf V; keine auf Stufe I), und Münzen im Wert des Eineinhalbfachen der normalen Münzbeute aller Bosse des Ansturms. Dein erster Sieg jedes Ansturms auf jeder Stufe bringt außerdem eine Ansturm-Trophäe (das Wappen des Ansturms auf einem Sockel, gerahmt für seine Stufe) und einen Prüfungsstern, ein seltenes Material, das die kommende höchste Stufe der Rüstung brauchen wird. Die Bosse eines Ansturms lassen selbst nichts fallen, aber der Sieg zählt bei jedem von ihnen als Sieg auf seiner Stufe.")
                    .tip("rewards.times",
                            "The altar shows the server's five best times for each rush and tier, with the winners' names.",
                            "Der Altar zeigt die fünf besten Zeiten des Servers für jeden Ansturm und jede Stufe, mit den Namen der Sieger.")
                    .tip("config",
                            "Server owners: trialEnabled in the config's section ascension turns the Trial off (false); runs already going finish.",
                            "Für Serverbetreiber: trialEnabled im Abschnitt ascension der Konfiguration schaltet die Prüfung ab (false); laufende Durchgänge werden zu Ende gespielt.")
                    .build(),

```

- [ ] **Step 4: The JEI pages**

In `compat/jei/CelestialJeiPlugin.java`, after `info(registration, trophies, "ascension_trophy");` add:

```java
        // B2b: the Trial's items. Each rush trophy (rush and tier) is an item of its own to JEI (registerItemSubtypes).
        info(registration, List.of(new ItemStack(com.celestialascent.trial.TrialItems.TRIAL_STAR.get())), "trial_star");
        List<ItemStack> rushTrophies = new ArrayList<>();
        rushTrophies.add(new ItemStack(com.celestialascent.trial.TrialItems.RUSH_TROPHY_ITEM.get()));
        for (com.celestialascent.trial.Rush r : com.celestialascent.trial.Rush.values()) {
            for (AscensionTier t : AscensionTier.values()) rushTrophies.add(com.celestialascent.trial.TrialItems.rushTrophy(r, t));
        }
        info(registration, rushTrophies, "rush_trophy");
        info(registration, List.of(new ItemStack(com.celestialascent.trial.TrialItems.TRIAL_ALTAR.get())), "trial_altar");
```

and after `registration.registerSubtypeInterpreter(AscensionItems.TROPHY_ITEM.get(), byBoss);` add:

```java
        // B2b: a rush trophy's rush and tier (its block-state component); one without them is the plain item.
        registration.registerSubtypeInterpreter(com.celestialascent.trial.TrialItems.RUSH_TROPHY_ITEM.get(), new ISubtypeInterpreter<>() {
            @Override
            public Object getSubtypeData(ItemStack stack, UidContext context) {
                var props = stack.get(net.minecraft.core.component.DataComponents.BLOCK_STATE);
                if (props == null) return null;
                var rush = props.get(com.celestialascent.trial.RushTrophyBlock.RUSH);
                Integer tier = props.get(com.celestialascent.trial.RushTrophyBlock.TIER);
                return rush == null ? null : rush.key() + "/" + (tier == null ? 1 : tier);
            }

            @Override
            public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                Object data = getSubtypeData(stack, context);
                return data == null ? "" : data.toString();
            }
        });
```

In `datagen/LangGen.java`, append to `trial()`:

```java
        add("jei.celestialascent.info.trial_star", "A rare material: one comes with your first win of each rush at each tier of the Trial. The armor's coming highest stage will need it.");
        add("jei.celestialascent.info.rush_trophy", "Given for your first win of a rush at a tier of the Trial: the rush's emblem on a plinth, framed in starstone for tier I, bronze for II, silver for III, gold for IV and starlight for V. It keeps its rush and tier when you break it.");
        add("jei.celestialascent.info.trial_altar", "Right-click it to start a rush of the Trial for everyone within 8 blocks: choose a rush you have unlocked and a tier. A run costs 1 Ascension Seal per boss, and from tier III on the splitters of each boss that a single summon costs.");
```

In `datagen/LangGenDe.java`, append to `trial()`:

```java
        de("jei.celestialascent.info.trial_star", "Ein seltenes Material: Einen gibt es für deinen ersten Sieg jedes Ansturms auf jeder Stufe der Prüfung. Die kommende höchste Stufe der Rüstung wird ihn brauchen.");
        de("jei.celestialascent.info.rush_trophy", "Für deinen ersten Sieg eines Ansturms auf einer Stufe der Prüfung: das Wappen des Ansturms auf einem Sockel, gerahmt in Sternenstein für Stufe I, Bronze für II, Silber für III, Gold für IV und Sternenlicht für V. Sie behält Ansturm und Stufe, wenn du sie abbaust.");
        de("jei.celestialascent.info.trial_altar", "Klicke ihn mit Rechts an, um für jeden im Umkreis von 8 Blöcken einen Ansturm der Prüfung zu beginnen: Wähle einen freigeschalteten Ansturm und eine Stufe. Ein Durchgang kostet 1 Aufstiegssiegel je Boss und ab Stufe III die Aufstiegssplitter jedes Bosses, die eine einzelne Beschwörung kostet.");
```

Run: `./gradlew runData`. Expected changes besides the sources: the two lang files (the chapter's strings, from `GuideBook.strings()`, and the three pages).

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='trialchapter|trialjeitexts|codextextiscomplete|codexrecipesexist|codexheadingskeeptheirtext|ascensionchapter'`
Expected: `All 6 required tests passed :)` (the two new ones and the Codex's own checks: arguments, the `trial_altar` recipe, headings).

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All <N + 73> required tests passed :)`.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/guide/GuideChapters.java src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/GuideTests.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2b: the Codex chapter The Trial / Die Prüfung and the JEI pages (Trial Star, rush trophy, Trial Altar)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---


## Phase 11: the showcase, the docs, the closing

### Task 24: Showcase: the altar's menu, a run in the trial dimension, the rush trophies

**Files:**
- Modify: `client/Showcase.java` (imports, `b2bShots()` and its helpers and fields, its call in `build()`)

The spec's in-game shots for B2b (§4: "the trial altar menu and the arena"), in the dev world, where the trial dimension is real (the GameTest server has none). The menu, the run's bar and the boss's intro card carry text, so they are shot in English and German; the trophies once. The camera player gets what the shots need and gives it back after them (B2a's pattern: `b2aTake`, `b2aMode`, `b2aGiveBack` keep and give back the inventory, game mode and flying; `setKills` the kills): the three regional rushes' kills (the rushes open), tier III unlocked at the four titans (the run's tier), wins of the three regional rushes (the Great Rush opens), and three best times of the Titans at tier I instead of the server's (the menu's list). The run starts as the menu's Start would (`TrialStart.tryStart`, the camera in creative pays nothing) at the default grid's slot 0 in `celestialascent:trial`, with its own arrival time (`B2B_ARRIVAL`, so the steps between the start and the first boss are known), and ends as `TrialFlow.end` ends it, the camera put back at the altar (`TrialFlow.returnToAltar`). The first boss's death is noted as its death event would note it (`TrialFlow.onBossDeath`) and the boss discarded, without `die()`: a real death sends the DEATH scene, whose "defeated" card and bars the client keeps up after the boss is gone (`SceneOverlay`), over the pause's shot; so the pause's bar follows, alone. The arrival step also logs whether the trial counts as a starry sky for the weapons' Falling Star and the Stellar set (`WeaponAbilities.starrySky`, `StellarAbilities.underNightSky`): a GameTest cannot reach the trial level, so the dev world checks that wiring of Task 8.

Steps without a shot run under every filter (the runner skips only steps whose shot does not match `-PshowcaseOnly`), so every helper here does nothing when the steps that set things up were skipped (`b2bRun` null, `b2bKillsBefore` null). Shoot them with `hud_b2b_.*`: a narrower filter skips the steps that start the run.

The timing of the fight shot: the step that starts the run, the overview's and the walk back to the pad add up to 180 ticks; the fight shot's step lasts `B2B_ARRIVAL + B2B_CARD - 180`, so the shot comes `B2B_CARD` (19) ticks into the boss's short intro (a rush boss's, `CelestialBoss.INTRO_TICKS_SEEN`, 40 ticks), where `SceneOverlay.card` shows the card at full strength (from tick 15 to about 23 of a 40-tick scene). Client and server both tick at 20 per second in a single-player world; if the card is missed, step 3 says what to change.

- [ ] **Step 1: Add the steps**

In `client/Showcase.java`, add the imports (in the file's import block, each next to its neighbours):

```java
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.core.Travel;
import com.celestialascent.trial.Rush;
import com.celestialascent.trial.TrialAltarBlock;
import com.celestialascent.trial.TrialAltarMenu;
import com.celestialascent.trial.TrialArena;
import com.celestialascent.trial.TrialFlow;
import com.celestialascent.trial.TrialItems;
import com.celestialascent.trial.TrialProgress;
import com.celestialascent.trial.TrialRecords;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialStart;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
```

(The file names `net.minecraft.resources.ResourceLocation` in full in many places; with the import those still compile. If the compiler reports a clash with a nested class of the same simple name, use the full name in the new code instead of the import.)

After the method `b2aBeacon` (the end of the B2a section, before the comment line `// ------------------------------------------------------------------ the Storm Titan (Titans lane)`), add:

```java
    // ------------------------------------------------------------------ B2b: the Trial

    /** Where the B2b shots put the Trial Altar on the stage (B2a's altar spot), facing north: the camera stands north of it. */
    private static final BlockPos B2B_ALTAR = new BlockPos(0, 200, 2);
    /**
     * The showcase run's arrival time (ticks from its start to its first boss), and how far into the first boss's short
     * intro (40 ticks) the fight shot comes: the card is at full strength from tick 15 to about 23 (SceneOverlay.card).
     */
    private static final int B2B_ARRIVAL = 200, B2B_CARD = 19;
    /** The ticks of the steps from the run's start to the fight shot's step: the arrival's, the overview's, the walk back. */
    private static final int B2B_BEFORE_FIGHT = 80 + 50 + 50;
    /** What {@link #b2bGrant} changed, kept by its first call and given back by {@link #b2bGiveBack}; null: nothing taken. */
    private static List<ResourceLocation> b2bKillsBefore;
    private static Map<ResourceLocation, Integer> b2bTiersBefore;
    private static Map<Rush, Integer> b2bTrialBefore;
    private static List<TrialRecords.Entry> b2bRecordsBefore;
    /** The three regional rushes: their kills and wins open every rush in the menu. */
    private static final List<Rush> B2B_REGIONAL = List.of(Rush.TITANS, Rush.EMPIRE_ABYSS, Rush.STARS);

    /**
     * B2b: the Trial Altar's menu (the four rushes, the tier, the cost and rewards, the best times), then a real run in
     * the trial dimension: the arrival with the run's bar, the colosseum from above, the first boss's short intro with its
     * tier on the card, its own bar, the pause's bar after its death, the Return Beacon; in English and German. Then four
     * rush trophies (tiers I, II, IV, V; the four emblems) and one up close.
     */
    private static void b2bShots() {
        for (String suffix : new String[]{"", "_de"}) {
            // The stage: the altar on quartz, the camera north of it facing it; the grants for the shots.
            STEPS.add(new Step(40, p -> {
                cmd(p, "tick unfreeze");
                b2aTake(p);
                discardBosses(p);
                cmd(p, "execute in minecraft:overworld run tp @s 0.5 200 -0.5 0 20");
                cmd(p, "kill @e[type=!minecraft:player]");
                cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
                cmd(p, "fill -24 199 -12 24 199 24 minecraft:smooth_quartz");
                cmd(p, "time set 6000");
                b2bGrant(p);
                p.server.overworld().setBlock(B2B_ALTAR, TrialItems.TRIAL_ALTAR.get().defaultBlockState()
                        .setValue(TrialAltarBlock.FACING, Direction.NORTH), 3);
                if (suffix.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
            }, "hud_b2b_setup" + suffix, 0, 20, CameraType.FIRST_PERSON));
            // The menu, as a click on the altar opens it: the Titans chosen (the first rush open), tier I, its cost and
            // rewards, the three best times.
            step(30, "hud_b2b_menu" + suffix, 0, 20, CameraType.FIRST_PERSON, p -> TrialAltarMenu.open(p, B2B_ALTAR));
            // The run, started as the menu's Start does (the menu closed first): tier III, slot 0 of the default grid in
            // the trial dimension. The camera lands on the arrival pad facing north; the run's bar counts down to the
            // first boss ("First: Frost Titan · 6 s").
            step(80, "hud_b2b_arrival" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> {
                p.closeContainer();
                TrialRun run = TrialStart.tryStart(p, GlobalPos.of(p.server.overworld().dimension(), B2B_ALTAR), p.server.getLevel(Travel.TRIAL),
                        Rush.TITANS, AscensionTier.III, TrialArena.Grid.DEFAULT, new TrialTimings(B2B_ARRIVAL, 300, 600, 100));
                if (run == null) com.mojang.logging.LogUtils.getLogger().warn("[Showcase] b2b: the run did not start (the refusal is on the action bar)");
                ServerLevel trial = p.server.getLevel(Travel.TRIAL);
                if (trial != null) com.mojang.logging.LogUtils.getLogger().info("[Showcase] b2b: starry sky in the trial: weapons {}, Stellar set {}",
                        com.celestialascent.weapons.WeaponAbilities.starrySky(trial), com.celestialascent.stars.StellarAbilities.underNightSky(p));
            });
            // The colosseum from above, inside the run's box (within 48 of C's column, below C + 64): the floor, the
            // pillars, the wall and its lamps, the pad and the beacon under the starry sky.
            step(50, "hud_b2b_overview" + suffix, 180, 48, CameraType.FIRST_PERSON, p -> b2bLook(p, 0.5, 52, 46.5, 180, 48));
            // Back on the pad, facing the middle, where the first boss comes.
            STEPS.add(new Step(50, p -> b2bLook(p, 0.5, 0, 30.5, 180, -5), null, 0, 0, CameraType.FIRST_PERSON));
            // The first boss's short intro: the card with "Tier III · Unbound" over "Frost Titan".
            step(B2B_ARRIVAL + B2B_CARD - B2B_BEFORE_FIGHT, "hud_b2b_fight" + suffix, 180, -5, CameraType.FIRST_PERSON, p -> {});
            // Its own bar ("Frost Titan III"); the run's bar is hidden while a boss fights.
            step(60, "hud_b2b_fight_bar" + suffix, 180, -5, CameraType.FIRST_PERSON, p -> {});
            // Its death noted as the death event would (no die(): no DEATH scene, whose card would cover the shot), the boss
            // discarded; then the pause: "Next: Tide Titan · 10 s".
            step(100, "hud_b2b_pause" + suffix, 180, 0, CameraType.FIRST_PERSON, p -> {
                TrialRun run = b2bRun(p);
                ServerLevel level = run == null ? null : p.server.getLevel(run.level());
                CelestialBoss boss = level == null ? null : run.currentBoss(level);
                if (boss != null) {
                    TrialFlow.onBossDeath(boss);
                    boss.discard();
                }
                b2bLook(p, 0.5, 0, 30.5, 180, 0);
            });
            // The Return Beacon up close (36 south of C, behind the pad), the pause's bar above it.
            step(40, "hud_b2b_beacon" + suffix, 0, 20, CameraType.FIRST_PERSON, p -> b2bLook(p, 0.5, 0, 33.5, 0, 20));
            // The run ends (the arena swept, its chunks let go, the bar gone, the slot free); the camera back at the altar.
            STEPS.add(new Step(40, p -> {
                TrialRun run = b2bRun(p);
                if (run == null) return;
                TrialFlow.end(p.server, run);
                TrialFlow.returnToAltar(p, run.altar());
            }, null, 0, 0, CameraType.FIRST_PERSON));
        }
        STEPS.add(new Step(10, p -> {
            b2bGiveBack(p);
            b2aMode(p);
            client(() -> {
                Minecraft.getInstance().setScreen(null);
                if (languageBefore != null) language(languageBefore);
                languageBefore = null;
            });
        }, null, 0, 0, CameraType.FIRST_PERSON));
        // The rush trophies, facing the camera (north; facing south, +x is on the left): from left to right the Titans' at
        // tier I (plain starstone), Empire & Abyss at II (bronze), the Stars at IV (gold), the Great Rush at V
        // (starlight); then the Great Rush's medallion up close. Without the HUD: no hotbar or crosshair over them.
        step(40, "hud_b2b_trophies", 0, 14, CameraType.FIRST_PERSON, p -> {
            b2aTake(p);
            discardBosses(p);
            cmd(p, "execute in minecraft:overworld run tp @s 0.5 200.5 -0.5 0 14");
            String[][] row = {{"3", "1", "titans"}, {"1", "2", "empire_abyss"}, {"-1", "4", "stars"}, {"-3", "5", "great"}};
            for (String[] t : row) {
                cmd(p, "setblock " + t[0] + " 200 3 celestialascent:rush_trophy[facing=north,tier=" + t[1] + ",rush=" + t[2] + "]");
            }
            client(() -> Minecraft.getInstance().options.hideGui = true);
        });
        step(30, "hud_b2b_trophy_close", 0, 40, CameraType.FIRST_PERSON, p -> {
            cmd(p, "tp @s -2.5 200.2 2 0 40");
            client(() -> Minecraft.getInstance().options.hideGui = true);
        });
        STEPS.add(new Step(5, p -> {
            cmd(p, "fill -4 200 3 4 200 3 minecraft:air");
            b2aGiveBack(p);
        }, null, 0, 0, CameraType.FIRST_PERSON));
    }

    /** The camera player's run, or null (none started, or a filter skipped the start). */
    private static TrialRun b2bRun(ServerPlayer p) {
        return TrialRuns.get(p.server).runOf(p.getUUID());
    }

    /** Puts the camera at C + (dx, dy, dz) of its run's arena, facing {@code yaw} and {@code pitch}; nothing without a run. */
    private static void b2bLook(ServerPlayer p, double dx, double dy, double dz, float yaw, float pitch) {
        TrialRun run = b2bRun(p);
        ServerLevel level = run == null ? null : p.server.getLevel(run.level());
        if (level == null) return;
        BlockPos c = run.centre();
        p.teleportTo(level, c.getX() + dx, c.getY() + dy, c.getZ() + dz, yaw, pitch);
        p.resetFallDistance();
    }

    /**
     * For the shots: the three regional rushes' kills (every rush opens), tier III unlocked at the four titans (the run's
     * tier), wins of the three regional rushes (the Great Rush opens), and three best times of the Titans at tier I in
     * place of the server's (the menu's list). The first call keeps what it changes; {@link #b2bGiveBack} gives it back.
     */
    private static void b2bGrant(ServerPlayer p) {
        TrialRecords records = TrialRecords.get(p.server);
        if (b2bKillsBefore == null) {
            b2bKillsBefore = new ArrayList<>(Progress.get(p).kills());
            b2bTiersBefore = new HashMap<>();
            for (ResourceLocation boss : Rush.TITANS.bosses()) b2bTiersBefore.put(boss, AscensionProgress.highest(p, boss));
            b2bTrialBefore = new EnumMap<>(Rush.class);
            for (Rush r : B2B_REGIONAL) b2bTrialBefore.put(r, TrialProgress.highest(p, r));
            b2bRecordsBefore = List.copyOf(records.best(Rush.TITANS, AscensionTier.I));
        }
        List<ResourceLocation> kills = new ArrayList<>(Progress.get(p).kills());
        for (Rush r : B2B_REGIONAL) {
            for (ResourceLocation boss : r.bosses()) if (!kills.contains(boss)) kills.add(boss);
        }
        setKills(p, kills);
        for (ResourceLocation boss : Rush.TITANS.bosses()) AscensionProgress.set(p, boss, Math.max(2, b2bTiersBefore.get(boss)));
        for (Rush r : B2B_REGIONAL) TrialProgress.set(p, r, Math.max(1, b2bTrialBefore.get(r)));
        records.clear(Rush.TITANS, AscensionTier.I);
        records.add(Rush.TITANS, AscensionTier.I, 7452, List.of(p.getGameProfile().getName())); // 6:12.6
        records.add(Rush.TITANS, AscensionTier.I, 8013, List.of("Alex", "Steve"));             // 6:40.6
        records.add(Rush.TITANS, AscensionTier.I, 9640, List.of("Kai"));                       // 8:02.0
    }

    /** Gives back what {@link #b2bGrant} changed and takes the altar away (nothing if it changed nothing). */
    private static void b2bGiveBack(ServerPlayer p) {
        if (b2bKillsBefore == null) return;
        setKills(p, b2bKillsBefore);
        b2bTiersBefore.forEach((boss, highest) -> AscensionProgress.set(p, boss, highest));
        b2bTrialBefore.forEach((r, highest) -> TrialProgress.set(p, r, highest));
        TrialRecords records = TrialRecords.get(p.server);
        records.clear(Rush.TITANS, AscensionTier.I);
        for (TrialRecords.Entry e : b2bRecordsBefore) records.add(Rush.TITANS, AscensionTier.I, e.ticks(), e.names());
        p.server.overworld().setBlock(B2B_ALTAR, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        b2bKillsBefore = null;
        b2bTiersBefore = null;
        b2bTrialBefore = null;
        b2bRecordsBefore = null;
    }
```

In `build()`, right after `b2aShots();`, add `b2bShots();`.

Check the names against the code before you build: `TrialRun.currentBoss(ServerLevel)`, `TrialRun.level()`, `TrialRun.centre()`, `TrialRun.altar()` (Task 5), `TrialStart.tryStart` (Task 14), `TrialFlow.end` and `TrialFlow.returnToAltar` (Task 15, both public), `TrialAltarMenu.open(ServerPlayer, BlockPos)` (Task 20), `TrialRecords.best`, `add`, `clear`, `Entry.ticks()`, `Entry.names()` (Tasks 4, 19), `TrialProgress.highest` and `set` (Task 3), `AscensionProgress.highest(Player, ResourceLocation)` and `set(ServerPlayer, ResourceLocation, int)` (B2a), `Progress.get(p).kills()` and the private `setKills` (this file, beside `forgetKill`).

- [ ] **Step 2: Build**

Run: `./gradlew build`
Expected: `BUILD SUCCESSFUL` (the GameTests are not part of `build`; nothing else changed).

- [ ] **Step 3: Shoot them**

```bash
rm -rf run/saves/devworld && mkdir -p run/saves && cp -r run/devworld run/saves/devworld
F=C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh
bash -c "bash $F wait b2b run/b2b_showcase_lock.log && ./gradlew runClient -Pshowcase -PshowcaseOnly='hud_b2b_.*'; bash $F release b2b"
```

The lock may queue behind another lane's run (`bash $F status` shows the queue). The shots land in `run/screenshots/ca_hud_b2b_*.png` (check the file times: the folder keeps old shots). Look at each with the Read tool:
- `ca_hud_b2b_menu.png`: the Trial Altar's screen over the stage: four rush buttons ("Titans", "Empire & Abyss", "Stars", "Great Rush"; all active, the Titans outlined in gold), the tier selector at tier I (its `<` inactive), the cost line, "First win at this tier: Titans Rush Trophy, Trial Star", the "Each win" line with its coins, "Best times (Tier I)" with "1. 6:12.6" and the camera player's name, "2. 6:40.6  Alex, Steve", "3. 8:02.0  Kai", and "Start the Trial" active; no text crosses its box or the panel's edge. `_de`: "Titanen", "Imperium & Abgrund", "Sterne", "Großer Ansturm", "Kosten: ...", "Erster Sieg auf dieser Stufe: Trophäe des Titanen-Ansturms, Prüfungsstern", "Bestzeiten (Stufe I)", "1. 6:12,6", "Prüfung beginnen";
- the log: `[Showcase] b2b: starry sky in the trial: weapons true, Stellar set true` (else Task 8's `Travel.starryNight` wiring in `WeaponAbilities.starrySky` or `StellarAbilities.underNightSky` is missing);
- `ca_hud_b2b_arrival.png`: on the pad facing north, the colosseum's night-blue flagstone floor with the brick ring and the lamps, the pillars, the far wall with its lamps, the starry night sky (no void fog, no sunlight); at the top the run's bar "First: Frost Titan · 6 s" (5 to 7 s); `_de`: "Zuerst: Frosttitan · 6 s";
- `ca_hud_b2b_overview.png`: the whole colosseum from above and behind the pad: the round floor, the eight pillars on their ring, the wall all round, the pad and the beacon in the foreground, nothing outside the wall but the void and the stars; the bar "First: Frost Titan · 3 s" (2 to 4 s);
- `ca_hud_b2b_fight.png`: the Frost Titan in the middle, the letterbox bars, the card "Tier III · Unbound" over "Frost Titan"; `_de`: "Stufe III · Entfesselt" over "Frosttitan";
- `ca_hud_b2b_fight_bar.png`: the boss's own bar "Frost Titan III" (`_de`: "Frosttitan III"), no run bar;
- `ca_hud_b2b_pause.png`: no boss and no "defeated" card or letterbox bars; the run's bar "Next: Tide Titan · 10 s" (9 to 11 s); `_de`: "Als Nächstes: Gezeitentitan · 10 s";
- `ca_hud_b2b_beacon.png`: the Return Beacon up close on the night-blue floor, its pale cyan crystal glowing, the pause's bar at the top;
- `ca_hud_b2b_trophies.png`: four plinths, frames from left to right plain starstone, bronze, gold, pale starlight; medallions: four coloured squares (cyan, blue, yellow, orange), a pale eye with a green iris on violet, three small pale stars on night stone, a white star with gold rays on violet; `ca_hud_b2b_trophy_close.png`: the Great Rush's medallion, its pixels sharp, the gold border lit on top.

Fix what looks wrong and shoot again:
- no run (the log line `[Showcase] b2b: the run did not start`, the refusal on the action bar of the arrival shot): the refusal names the cause (`refuse.dimension`: the dev world copy has no trial dimension, so `run/saves/devworld` was not copied fresh or the dimension JSON is missing from the build; `refuse.locked` or `refuse.tier`: `b2bGrant`);
- the card missed (the fight shot shows the titan without the card, or the card fading): count the ticks between the start and the shot (the steps' lengths) against `B2B_ARRIVAL` and change `B2B_CARD` by the difference you see (a fading-in card: a few ticks more; a fading-out one: fewer);
- a key instead of text: `./gradlew runData`;
- a menu text over its box: `TrialAltarLayout` (the fit test of Task 21 should have caught it: make the test see the case, then fix);
- the arena with holes or no lamps: the template (`tools/make_trial_arena.py`) or the blocks' models;
- a medallion blank or a frame without colour: the emblem textures (`gen_trial.py`), the model's `#emblem` face, `TrialClient`'s block colours and the frame's `tintindex`.

Kill every waiter and runner you started before you report (`bash $F status` shows none of `b2b`).

- [ ] **Step 4: Commit**

```bash
git add src/main/java/com/celestialascent/client/Showcase.java
git commit -F - <<'EOF'
B2b: showcase of the altar's menu, a run in the trial dimension and the rush trophies

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

If step 3 led to fixes in other files, commit them first, each with a message naming what it fixes (`B2b: ...`), with a GameTest first where the fix is testable.

### Task 25: Docs: the Trial API, the decisions, the spec's note, phase 3

**Files:**
- Modify: `docs/bosses2/LANE-GUIDE.md` (new §3.14, hard rule 22, the contents' rule count), `docs/bosses2/BALANCE.md` ("Decisions taken where the spec was silent" of the B2b section), `docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md` (a note under §3's arena premise, decision A, and one under §4's network line, coordinator answer 14), `docs/bosses2/PHASE3.md` (Balance, Framework, Port pass)

Docs only: no code change, no Gradle run. All four files are CRLF in the working copy: keep it (the Edit tool, or Python writing `\r\n`). Anchors are as of `af29cb30`; the B2a final fix may have added lines near them, so find each by its text.

- [ ] **Step 1: LANE-GUIDE §3.14 and rule 22**

In `docs/bosses2/LANE-GUIDE.md`, after §3.13's last paragraph (it ends `boss (B3) needs nothing more than its \`BossReference\` row and its id in \`BOSSES\` to join both.`), before the `---` that precedes "## 4. Hard rules", add:

```markdown

### 3.14 The Trial (B2b: `trial/`)

Spec: `docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md`, Part B2b; numbers and decisions:
`docs/bosses2/BALANCE.md`, "B2b: the boss rush (the Trial)". A Trial Altar sends its starter and everyone within 8
blocks into a colosseum of their own in `celestialascent:trial`; the rush's bosses come one after another at the chosen
tier, a 15-second pause between them; a win pays the rush's own rewards. All server side: the client has the altar's
screen (its state from the menu's extra data, Start a vanilla menu button) and vanilla boss bars. No custom payload,
protocol unchanged.

| Call | Meaning |
|---|---|
| `Rush` (`TITANS`, `EMPIRE_ABYSS`, `STARS`, `GREAT`): `bosses()`, `unlocked(p)`, `cap(p)`, `seals()`, `splittersPerBoss(t)`, `canPay`, `pay`, `missing`, `splitterReward(t)`, `coins()` | the rushes. Bosses: `BossReference.BOSSES` in ladder order, filtered by each regional rush's set; **the Great Rush takes every row**, so a new boss joins it by its row alone. Unlock: every boss killed once (the Great Rush: the other three won, `TrialProgress`). Cap: the lowest `AscensionProgress.unlocked` among its bosses. Cost: a seal per boss, from III the summon's splitters of each (creative: nothing). Rewards: splitters x1.5 rounded down, coins x1.5 of the bosses' mean coin loot (`BossDrops`) |
| `TrialStart.refusal`, `whoGoes`, `tryStart(starter, altar, arena, rush, tier, grid, timings)` | a start: the checks (off, no dimension, a run at this altar, already in a run, locked, over the cap, cannot pay, no free slot), the roster, the arena placed, the payment kept for a refund, the teleport. The menu passes the trial dimension, `TrialArena.Grid.DEFAULT` and `TrialTimings.DEFAULT`; tests the test overworld, `TrialTestKit.grid(k)` and `TrialTimings.FAST` |
| `TrialFlow.tick` (each server tick, `TrialEvents`), `end`, `fail`, `abort`, `abortAll`, `leave(p, home)`, `returnToAltar`, `toRespawnPoint`, `beacon`, `onBossDeath` | the run's steps: arrival, boss, pause (heal to half, sweep), win, return; failure when nobody is left; abort at a stop or after a crash (refund unless won, pending returns); a player leaving; the Return Beacon (two uses to give up; one after a win) |
| `TrialRuns.get(server)`: `runs()`, `runOf(player)`, `at(altar)`, `byId`, `freeSlot`, `arenaAt(level, pos)`, `setPendingReturn`, `takePendingReturn` | the overworld saved data: one run per altar (`GlobalPos`), slots 0 to 1023, the returns owed at the next login |
| `TrialRun` | one run: altar, level, slot, centre C, rush, tier, timings, starter and paid stacks, roster and active players, boss index, phase and deadline, start, death and win ticks, current boss; its own `ServerBossEvent` and the winners held at the last boss's death (`holdWinners`, `winners`; neither saved) |
| `TrialArena`: `place`, `clear`, `force`, `sweep`, `box`, `inside`, `arrival`, `pillars`, `Grid`, the geometry constants | the colosseum: one template (`structure/trial/colosseum.nbt`, `tools/make_trial_arena.py`) placed fresh at every start after a clear pass (every block and fluid within 40.5 of C, from C up to C + 12), its chunks forced for the run's life; arrivals three abreast in rows from the pad toward C; slot i at x = (i mod 32) x 2048, z = (i div 32) x 2048 from the grid's origin (production C at y 101) |
| `CelestialBoss.setRushRun(id)`, `rushRun()`, `inRush()` | a rush boss (saved as `RushRun`): the short intro, no loot, splitters, trophy, XP, kill record, ascension record or "defeated" line at its death; resonance stays. **A boss's own death-time drop or record path checks `inRush()`.** A rush boss whose run is gone is discarded on its first tick (`TrialEvents`), so `remove()` restores its edits |
| `TrialProgress`, `TrialStash`, `TrialRecords`, `PendingItems` | per player: rushes won (highest tier, first wins) and a death's stash (attachments, copied on death); per server: the best five times per rush and tier, and items owed (refunds, a win's rewards that did not fit, and the summoning rituals' stakes: `ritualPaid` at a payment, `ritualDone` once the boss is in the level, `refundRituals` at a stop or start), delivered at a login, a return to the altar or a respawn, never to a dead player |
| `TrialRewards.pay(p, rush, tier)` | a winner's pay: each boss's `AscensionRewards.recordWin` and kill, the rush's progress, first-win trophy and Trial Star, splitters and coins; what does not fit is owed (`PendingItems`), never dropped in the arena |
| `TrialConfig.enabled()` | `ascension.trialEnabled`: off refuses new runs; runs going finish |

The rules a boss lives by in the trial: home is C for every boss, edits reach 32 and the leash is 48 (the arena's floor
is 81 across, the barrier ring keeps players in up to C + 56); the floor's top is Trial Stone (in
`arena_natural_ground`), 3 thick; eight cover pillars stand at radius 24, outside every edit ring; no player but a
creative one builds in the trial dimension or in a running arena's box. Every boss's edit mechanics are proven in the
colosseum by `TrialArenaMechanicsTests` (`b2b_arena_<boss>`), in the test overworld at a far origin (the GameTest server
has no mod dimension), with the boss's own test hooks.
```

At the end of section 4's list, after rule 21 (its last line: `escapes the one-shot cap, or tier III brings a heal forward.`), add:

```markdown
22. **A boss works in the Trial (§3.14).** Its `BossReference` row puts it in the Great Rush (and `Rush`'s set in its
    region's rush, if it has one), so its fight must work in the colosseum: an arena test in
    `TrialArenaMechanicsTests` (`b2b_arena_<boss>`) forces its edit attacks there and checks they happen and restore;
    any drop or record it makes at its death itself checks `inRush()`; its summoning site, if it pays before a delayed
    spawn, records the stake (`PendingItems.ritualPaid`, `ritualDone` at the spawn). Otherwise the Great Rush stalls on a
    mechanic the colosseum lacks, a rush boss pays its loot on top of the rush's, or a stop eats a summon's payment.
```

In "## Contents", replace `4. [Hard rules](#4-hard-rules) (21)` with `4. [Hard rules](#4-hard-rules) (22)`.

- [ ] **Step 2: The decisions**

In `docs/bosses2/BALANCE.md`, under the B2b section's "### Decisions taken where the spec was silent", replace `(Filled by Task 25.)` with:

```markdown
1. **The arena premise.** The spec's "every boss mechanic works on it, because they all work on the bench's flat floor"
   did not hold: the bench fights on a 16 x 16 stone floor, 1 thick, in a barrier box. So the colosseum is built for
   the mechanics and a test proves each boss there (`b2b_arena_<boss>`): its floor's top is Trial Stone, in
   `arena_natural_ground` (freeze, cracks); 3 thick (the Void throne's pit); the Nebula Leviathan opens its rifts on a
   ring of floor where no void edge is in reach (above, "The arena and the bosses"); 8 cover pillars (the Sun Herald's
   supernova); a warm, dry biome (the Tide Titan's water); a fixed night (the Storm Titan's weather does nothing there).
2. **The dimension.** A void (the flat generator with no layers, features, lakes or structures), `fixed_time` 18000,
   the Fallen Stars' sky, `ambient_light` 0.4, no beds or anchors, no spawners; it counts as a starry night sky for
   the Stellar set and the Falling Star ability (`Travel.starryNight`).
3. **The arena's blocks.** Trial Stone, Trial Bricks, Trial Lamp and the Return Beacon have hardness 2 and blast
   resistance 1200, not unbreakable: arena edits refuse unbreakable blocks, and the bosses must edit the floor. No
   player breaks them in the trial (the no-building rule); outside it they are creative-only blocks with no EMC.
4. **The geometry.** Floor radius 40.5 (81 across), wall 40.5 to 42.5 and 8 high, barriers on the wall's outer ring
   up to C + 56 (56 blocks clear), pillars 3 x 3 and 7 high at radius 24 and 22.5 degrees off the axes, the pad at
   C + (0, 0, 30) and the beacon at C + (0, 0, 36); inlays (bricks, lamps) only outside radius 18. Before each
   placement a clear pass sets every non-air block and every fluid within radius 40.5 of C, from the floor's top + 1 up
   to C + 12, to air without drops (coordinator answer 11); the template then puts the pillars and the beacon back.
5. **The grid.** Slots 2048 apart, 32 to a row, 1024 slots, the lowest free first, C at y 101; a run forces its
   arena's chunks until it ends.
6. **One run per altar; who goes.** Runs are keyed by the altar's position. The starter and every player within 8 of
   the altar in its level, alive, no spectator, in no run. Players arrive facing north, three abreast from the pad,
   further rows 1.5 apart toward C (18 rows; a larger roster shares spots): never in the beacon, the wall or a pillar.
7. **The cost and its refund.** The starter pays at the start (a seal per boss, from III the splitters); what was
   taken is kept on the run (`AscensionAltar.take` returns the taken stacks) and owed back at a stop or after a crash,
   unless the run was already won. A failed run's costs are spent. Creative starters pay nothing.
8. **The flow's times.** Arrival 100 ticks, pause 300 counted from the dead boss's removal (after its death scene),
   return 600, the beacon's confirmation window 100. A boss gone without a death (discarded) comes again after 40
   ticks; a boss no longer registered counts as beaten; both log a warning (coordinator answer 7). The time runs from
   the first boss's spawn to the last boss's death, pauses included.
9. **The bar.** The run's own vanilla boss bar: "First: <boss> · n s", "Next: <boss> · n s", "Return in n s",
   hidden while a boss fights (the boss shows its own). No custom payload, so the protocol stays.
10. **Who is in the run.** An active player is out when they die, log out, change level by any means, become a
    spectator or leave the arena's box (radius 48 round C, from 8 under the floor to C + 64). One who logged out is
    owed a return to the altar at their next login; anyone who logs in inside the trial dimension without a run goes to
    their respawn point.
11. **Death keeps everything.** At `LivingDeathEvent` (lowest priority, not cancelled) every slot by index and the XP
    go into the stash, so nothing drops whatever `keepInventory` says; the respawn is next to the altar while it is a
    Trial Altar, else the normal one; the stash comes back in the same slots where free. The stack on the cursor and
    the 2 x 2 crafting grid are stashed too (a death with the inventory open). A return without a standing altar (a
    login, the beacon) goes to the player's respawn point, a bed or anchor without using a charge.
12. **No building.** No player but a creative one breaks or places a block, or empties a bucket (its right-click
    cancelled: NeoForge 21.1 has no bucket event), in the trial dimension, and in any running arena's box (for the
    tests; coordinator answer 4); boss edits are no player actions.
13. **Stop and crash.** A stop aborts every run (the boss discarded, the refund unless won, pending returns for those
    in the arena); runs found at a start are aborted the same way; items owed are delivered at the next login (added,
    the rest dropped at the feet), or at the respawn for a player who logs in dead.
14. **Rewards.** Paid to the players active as the last boss died (held at its death, paid at its removal after the
    death scene; a winner who logs out meanwhile is not paid): per boss of the rush its win at the tier
    (`AscensionRewards` `recordWin`, then the kill), the rush's own progress, splitters x1.5 rounded down, coins x1.5 of
    the mean coin loot (fixed, exact in the menu: today Titans 15 900, Empire & Abyss 2 956 500, Stars 585 000, Great
    Rush 3 557 400); first win per rush and tier: a rush trophy and a Trial Star. No boss trophies and no single-fight
    splitters. What does not fit, or everything for a winner dead at the payout, is owed (`PendingItems`) and handed
    over at the return to the altar or the respawn: nothing is ever dropped in the arena.
15. **The rush trophy.** A block with `TIER` and `RUSH` properties, its item carrying both in the vanilla block-state
    component (no block entity); B2a's plinth with the rush's emblem; frames plain starstone I, bronze II, silver III,
    gold IV, starlight V; blast resistance 1200, always dropped, its item fire-resistant, pick-block keeping rush and
    tier, no EMC.
16. **The Trial Star.** Rarity epic, fire-resistant (as the Void Heart), EMC 500 000 000, twice the Void Heart's
    250 000 000 (coordinator answer 1), a flat sprite. What it crafts into is sub-project C's.
17. **Best times.** The server's best five per rush and tier, with the winners' names, in the altar's menu; written
    "6:12.6" (German "6:12,6"); a win's line says when it entered the list.
18. **The altar.** Obsidian's strength, a pickaxe, protected from boss edits, no block entity (runs are keyed by its
    position). Its menu's state goes as extra data at the opening; Start is the vanilla menu button
    `rush x 8 + tier`, checked again on the server; a refusal is an action-bar line.
19. **The rituals' stakes (decision H).** The titan altars, the celestial altars, the throne and the Abyssal Beacon
    record what a summon took (the offering copied before it is used up) and clear it once the boss is in the level (a
    spawn that fails stays refundable); leftovers at a stop or a start are owed to the payer, refunded before the runs'
    aborts. The pylon pays and spawns in the same tick and needs none. A refunded summon leaves its altar on its saved
    cooldown (the titan altars' `lastSummon`, the celestial altars' `last`): accepted.
20. **Texts.** The Codex chapter is "The Trial" / "Die Prüfung" (`trial`, after "Ascension Tiers"); German rush names
    "Titanen", "Imperium & Abgrund", "Sterne", "Großer Ansturm", the trophies "Trophäe des Titanen-Ansturms" (and so on),
    the star "Prüfungsstern", the beacon "Rückkehrfeuer", the altar "Prüfungsaltar".
21. **The switch.** `ascension.trialEnabled = false` refuses new runs and shows the Trial as off in the menu; runs
    already going finish.
22. **The Leviathan's ring and its hint.** Each ring spot is reached over level ground from home (a gap, a step or a
    wall on the way stops its ray: no rift on another GameTest's floor or on the bench), and the ring has its own hint,
    "Nebula rifts tear open in the floor: keep out of them!" / "Nebelrisse reißen im Boden auf: bleib ihnen fern!"
    (`message.celestialascent.hint.nebula_rifts`, coordinator answer 2); the rim keeps its own line.
23. **The menu's German lines.** The first win's rewards take up to four small lines (German); the best times'
    heading names the tier by its numeral only ("Bestzeiten (Stufe IV)"); the running line goes across the screen. A
    GameTest checks every line the screen draws, in both languages.
```

- [ ] **Step 3: The spec's note**

In `docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md`, after the line

```markdown
- Every boss mechanic works on it, because they all work on the bench's flat floor today. Arena edits restore as in a ruin.
```

add:

```markdown
  - *Corrected in planning (2026-12-06):* the bench fights on a 16 × 16 stone floor 1 block thick inside a barrier box, so this premise did not hold. The colosseum is built so that every mechanic works, and a test proves it per boss: the floor's top is Trial Stone (natural ground for the freeze and the cracks), the Nebula Leviathan opens its rifts on a ring of floor where no void edge is in reach, eight pillars give cover from the Sun Herald's supernova, and the biome is warm and dry. Details: `docs/bosses2/BALANCE.md`, "B2b: the boss rush (the Trial)".
```

After the line

```markdown
**Network:** the boss stage payload carries the tier and the rage flag (protocol bump). The altar menu has its own payloads.
```

add:

```markdown

*Corrected in planning (2026-12-06):* the Trial Altar's menu sends its state as the menu's extra data when it opens and Start as a vanilla menu-button click (decision G), so B2b adds no custom payload and no protocol bump.
```

- [ ] **Step 4: PHASE3**

In `docs/bosses2/PHASE3.md`:

- at the end of "### Balance (with sub-project B's presets)" (before the line `### Effects (Fx 2.0, \`feature/bosses-2-fx\`)`), add:

```markdown
- [x] **The boss rush (the Trial)** (B2b, plan `docs/superpowers/plans/2026-12-06-endgame-b2b-trial.md`): four rushes
  in their own colosseum, the rush's rewards and best times; the Nebula Leviathan's ring of rifts where no void edge is
  in reach. Numbers and decisions in `docs/bosses2/BALANCE.md`, "B2b: the boss rush (the Trial)". Open: a rush's
  length is not benched (the best times will show it in play).
```

- at the end of "### Framework" (before the line `### Hazards and blows`), add:

```markdown
- [ ] **B3's final boss joins the Trial** (LANE-GUIDE §3.14, rule 22): its `BossReference` row puts it in the Great
  Rush; an arena test `b2b_arena_<boss>` in `TrialArenaMechanicsTests`; its own death-time drops and records check
  `inRush()`; its summoning site records the ritual's stake if it pays before a delayed spawn.
```

- at the end of "### Port pass (sub-project E)", add:

```markdown
- [ ] **B2b per version:** the trial dimension's JSON (dimension type, flat generator, biome), the attachments `trial`
  and `trial_stash` and the rush trophy's block-state item component (1.20.1 has neither attachments nor data
  components), the respawn at the altar (NeoForge 21.1's `PlayerRespawnPositionEvent` and `DimensionTransition`;
  1.21.2 and later `TeleportTransition`), `StructureTemplate.placeInWorld`, the menu's extra data
  (`IMenuTypeExtension`), the no-building listeners and the bucket's right-click.
```

- [ ] **Step 5: Check and commit**

```bash
python -c "import sys;[open(f,'rb').read().decode('utf-8') for f in sys.argv[1:]]" docs/bosses2/LANE-GUIDE.md docs/bosses2/BALANCE.md docs/bosses2/PHASE3.md docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md
python -c "import sys
for f in sys.argv[1:]:
    b=open(f,'rb').read(); print(f, b.count(b'\r\n'), b.count(b'\n')-b.count(b'\r\n'))" docs/bosses2/LANE-GUIDE.md docs/bosses2/BALANCE.md docs/bosses2/PHASE3.md docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md
git diff --stat
```
Expected: no decode error; for each file the second number (bare LF lines) is 0; `git diff --stat` shows only the four docs, with insertions where this task adds text and only the replaced lines removed (no file rewritten whole).

```bash
git add docs/bosses2/LANE-GUIDE.md docs/bosses2/BALANCE.md docs/bosses2/PHASE3.md docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md
git commit -F - <<'EOF'
B2b docs: the Trial API (LANE-GUIDE 3.14, rule 22), the decisions, the spec's arena and network notes, phase 3

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 26: The closing runs: suite three times, runData clean, encodings, the Leviathan's bench rows, the gallery, the preview jar

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (the closing note)

- [ ] **Step 1: The tree and the history**

```bash
git status --short
BASE=$(git rev-parse "$(git log --format=%H --grep='^B2b: anchors on the base' -1)^")
echo "base $BASE"
git log --oneline "$BASE"..HEAD | cat
```
Expected: a clean tree; the base is the commit Task 1's BALANCE section names; one commit per task (more where a task's step 3 or a review fixed something), Tasks 1 to 25.

- [ ] **Step 2: Build, and runData leaves the tree clean**

```bash
./gradlew build
./gradlew runData
git status --short
```
Expected: `BUILD SUCCESSFUL` twice; `git status --short` prints nothing. A changed generated file means a task did not commit it: commit it with a message naming that task (`B2b: generated files of Task <n>`).

- [ ] **Step 3: Encodings and line endings of everything B2b touched**

```bash
python - "$BASE" <<'EOF'
import subprocess, sys
base = sys.argv[1]
changed = subprocess.run(["git", "diff", "--name-only", "--diff-filter=AM", base + "..HEAD"], capture_output=True, text=True).stdout.split()
bad = []
for f in changed:
    if f.endswith((".png", ".jar", ".nbt")):
        continue
    data = open(f, "rb").read()
    try:
        text = data.decode("utf-8")
    except UnicodeDecodeError as e:
        bad.append(f"{f}: not UTF-8 ({e})")
        continue
    if data.startswith(b"\xef\xbb\xbf"):
        bad.append(f"{f}: BOM")
    if "\ufffd" in text:
        bad.append(f"{f}: U+FFFD")
    crlf = data.count(b"\r\n")
    bare = data.count(b"\n") - crlf
    if crlf and bare:
        bad.append(f"{f}: mixed line endings ({crlf} CRLF, {bare} LF)")
print("\n".join(bad) if bad else f"{len(changed)} files fine")
EOF
```
Expected: `<n> files fine`. Fix each line it prints (Python, bytes: give the file one line ending, its own) and commit (`B2b: line endings of <file>`).

- [ ] **Step 4: The full suite three times in a row**

Run `./gradlew runGameTestServer` three times.
Expected: `All <N + 73> required tests passed :)` each time (`<N>` from Task 1, 1528 at `957ea80c`; B2b adds 73 tests; the showcase and the docs none). A failure: read the FIRST failure in the log; if it is the grid's flakiness (LANE-GUIDE §6), the run counts as failed and the three start again; if it is a bug, fix it with a test and start again (the count then grows by that test: say so in the note).

- [ ] **Step 5: The Nebula Leviathan's bench rows once**

B2b changes no balance number. Its one boss behaviour change, the Leviathan's ring of rifts (Task 7), finds no ring on the bench (each ray from home must cross level ground all the way out to 14 to 20 blocks, and the bench's barrier wall at its 16 x 16 floor's edge stops every ray), so its bench fights must not move. Check it:

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_.*nebula_leviathan'`
Expected: every Leviathan row passes as in B2a's closing run (BALANCE.md, B2a section, "Closing runs" and the bench tables), its fight lengths within ±10 % of the recorded ones. A row that moves is a regression of Task 7: find it (the ring's walk along each ray, its `RIFT_RING_STEP` and its radii).

- [ ] **Step 6: The gallery**

```bash
rm -rf run/saves/devworld && mkdir -p run/saves && cp -r run/devworld run/saves/devworld
F=C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh
bash -c "bash $F wait b2b run/b2b_showcase_lock.log && ./gradlew runClient -Pshowcase -PshowcaseOnly='hud_b2b_.*'; bash $F release b2b"
```

Look at the new `run/screenshots/ca_hud_b2b_*.png` as in Task 24 (check the file times). Kill every waiter and runner you started before you report (`bash $F status` shows none of `b2b`).

- [ ] **Step 7: The preview jar**

```bash
./gradlew jar -Pmod_version=2.0.0-preview10
unzip -p build/libs/celestialascent-2.0.0-preview10.jar META-INF/neoforge.mods.toml | grep -n "version"
cp build/libs/celestialascent-2.0.0-preview10.jar /c/modwork/ca_feature/preview/
ls -la /c/modwork/ca_feature/preview/
```
Expected: `BUILD SUCCESSFUL`; the toml's mod version is `2.0.0-preview10`; the jar sits next to `celestialascent-2.0.0-preview9.jar` (the B2a final fix's). `gradle.properties` is not changed (`git status --short` still prints nothing).

- [ ] **Step 8: The closing note and commit**

At the end of the B2b section of `docs/bosses2/BALANCE.md`, add:

```markdown
### Closing runs

On `<git rev-parse --short HEAD>`: Tasks 1 to 25 with their fixes, `<n>` commits since the base (`<BASE short>`).

- **The full suite three times in a row** (`./gradlew runGameTestServer`): "All `<n>` required tests passed" each time,
  in `<m>`, `<m>` and `<m>` minutes.
- **`./gradlew build` and `./gradlew runData`**: both successful; `runData` left the tree clean.
- **Encodings.** Every file B2b added or changed since the base (`<n>`: `<n>` `.java`, `<n>` `.json`, `<n>` `.md`,
  `<n>` `.py`, `<n>` `.png`, `<n>` `.nbt`) decodes as strict UTF-8, with no byte order mark and no U+FFFD; no working
  copy mixes line endings.
- **The Leviathan's bench rows** (`-PtestOnly='^bench_.*nebula_leviathan'`): `<n>` of `<n>` passed, fight lengths
  `<within ±10 % of B2a's, or each with its numbers>`.
- **The gallery**: Task 24's shots, `run/screenshots/ca_hud_b2b_*.png`, in English and German: the altar's menu, the
  arrival with the run's bar, the colosseum from above, the first boss's intro card with its tier and its bar, the
  pause's bar, the Return Beacon, the rush trophies.
- **The preview jar**: `./gradlew jar -Pmod_version=2.0.0-preview10` built
  `build/libs/celestialascent-2.0.0-preview10.jar` (its `neoforge.mods.toml` says version 2.0.0-preview10), copied to
  `C:\modwork\ca_feature\preview\` next to the earlier previews. The coordinator makes the preview's gallery from it
  (spec §4, build order).
```

Fill every `<...>` from this task's runs.

```bash
git add docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2b: closing runs (suite three times, runData clean, encodings, the Leviathan's bench rows, gallery, preview jar)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Self-review

### Spec coverage (Part B2b: §3 and the B2b parts of §4)

| Spec requirement | Tasks |
|---|---|
| §3 the four rushes, their bosses in ladder order | 2 (`Rush`, `rushesAndTheirBosses`) |
| §3 unlocks: every boss killed once; the Great Rush when the other three are won at any tier | 3 (`rushesOpenWithTheirKillsAndWins`) |
| §3 B3's final boss joins the Great Rush later | 2 (the Great Rush takes every `BossReference.BOSSES` row), 25 (LANE-GUIDE rule 22, PHASE3) |
| §3 the Trial Altar: 4 seals, 4 obsidian, 1 lodestone | 9 (`trialStarAndAltarRecipe`; the lodestone's EMC in `EmcTests.VANILLA`) |
| §3 the menu: the four rushes (locked greyed with their condition), the tier (at most the lowest unlocked among the rush's bosses), the cost, the best times | 3 (`cap`), 20 (the data, Start checked again), 21 (the screen; `trialScreenTextsFit` checks every line it draws, both languages), 24 (shots) |
| §3 the cost: a seal per boss; from III the summon's splitters of each boss | 2 (`seals`, `splittersPerBoss`), 3 (`canPay`, `pay`, `missing`), 14 (paid at the start; `tierThreeCostsASplitterOfEachBoss`, `creativeStarterPaysNothing`) |
| §3 start: everyone within 8 goes into `celestialascent:trial` (void, fixed time, no natural mobs, no weather) | 8 (the dimension), 14 (`whoGoes`, `tryStart`, `startTakesTheRosterToItsArena`), 10 (arrival spots for any roster, `colosseumGeometry`) |
| §3 an arena instance per run on a fixed grid; the run remembers its altar | 5 (slots, runs by altar), 10 (`Grid`, `place` with its clear pass), 14 |
| §3 the arena: a colosseum floating in a starry void, a structure template by the existing tooling, about 80 across, at least 3 thick, a wall no push throws a player over, at least 48 clear, a Return Beacon at the edge | 8 (the sky; the dev world's sky check in 24), 9 (the blocks), 10 (`make_trial_arena.py` on `tools/ruins/tpl.py`, `colosseumGeometry`: 81 across, 3 thick, the barrier ring, 56 clear, the beacon, the clear pass) |
| §3 every boss mechanic works on it; edits restore as in a ruin | decision A: 7 (the Leviathan's ring over level ground), 9 (Trial Stone natural ground), 10 (pillars), 11 to 13 (each boss forced through its edits in the colosseum, restored after removal; the Leviathan's rifts close with it) |
| §3 flow: one boss after another, each with its short intro; B1's group health counts the players in the arena | 6 (`rushBossPlaysTheShortIntro`), 15 (`bossesComeOneAfterAnother`); group health is B1's `participants()` unchanged (decision E; the 2048-block grid keeps instances apart) |
| §3 the pause: 15 s, the bar names the next boss, players healed to at least half (effects stay), adds and projectiles removed, edits restored | 15 (pause, heal, sweep, bar), 11 to 13 (edits restored at the boss's removal) |
| §3 food and potions allowed | 16 (the no-building rule cancels block breaking and placing and bucket use only) |
| §3 the time: first boss to last boss's death, pauses included | 15 (`TrialRun` ticks), 19 (records) |
| §3 death keeps the inventory; respawn at the altar, else the normal respawn; the others fight on | 3 (the stash takes the cursor and the crafting grid too), 16 (`deathInARunKeepsEverything`, `deathWithTheAltarGoneRespawnsAsUsual`, `owedItemsWaitForTheRespawn`) |
| §3 everyone dead or out: failed, costs spent | 15 (`runFailsWhenNobodyIsLeft`) |
| §3 the Return Beacon gives up, with a confirmation | 17 (`beaconGivesUpOnTheSecondUse`, `beaconReturnsAtOnceAfterAWin`) |
| §3 a player who logs out is put at the altar at the next login | 16 (`logoutReturnsToTheAltarAtTheNextLogin`) |
| §3 a server stop aborts every run and refunds the starters at their next login | 4 (`PendingItems`), 17 (`serverStopRefundsAndReturns`, `runsFoundAtAStartAreAborted`) |
| §3 rewards per player in the run at the win; the bosses drop nothing on their own | 6 (`rushBossDropsAndRecordsNothing`), 15 (the winners held at the last death), 19 (`firstWinPaysTrophyStarSplittersAndCoins`, `fullInventoryRewardsComeAtTheReturn`) |
| §3 first win per rush and tier: a rush trophy (emblem on a plinth, tier frame) and a Trial Star | 9 (the star, fire-resistant), 18 (the trophy: fire-resistant, pick-block), 19 |
| §3 every win: splitters x1.5 rounded down, coins x1.5 of the rush's bosses' coin loot; tier I coins only | 2 (`rushCostsAndRewards`, `rushCoinsFromTheBossDrops`), 19 (`repeatWinPaysNoSecondTrophy`) |
| §3 best times: the server's best five per rush and tier with names, in the menu, saved | 4 (`recordsKeepTheBestFive`), 19, 20, 21 |
| §3 tier progress: a won rush at tier N is a win at N at each boss under §2's rule; no boss trophies or single-fight splitters on top | 19 (`TrialRewards.pay`: `AscensionRewards.recordWin` per boss) |
| §3 config `ascension.trialEnabled` | 2 (`trialSwitch`), 17 (`switchOffRefusesNewRunsOnly`), 20 (the menu shows it off) |
| §4 code: `trial/` (dimension, runs, rules, records, altar and menu, beacon) | File structure; Tasks 2 to 22 |
| §4 network: "the altar menu has its own payloads" | decision G instead: the menu's extra data and a vanilla menu button (20, 21); no payload, no protocol bump (decision M); the spec's note (25, coordinator answer 14) |
| §4 saves: symmetric; an older save loads with no runs | 3, 4, 5 (`trialRunsRoundTripAndAnOldSave`), 6 (`rushFlagIsSaved`) |
| §4 texts: the Codex chapter "The Trial" / "Die Prüfung"; JEI info pages for the Trial Star and the trophies | 23 (`trialChapter`, `trialJeiTexts`; the Trial Altar's page too) |
| §4 tests of the rush: start and placement; pause, heal, restore; death and respawn; logout, stop and refund; give-up; rewards once per rush and tier; best times | 10, 14; 11 to 13, 15; 16; 16, 17; 17; 19; 4, 19 |
| §4 shots: the trial altar menu, the arena | 24 |
| §4 build order: B2b's tasks, then a preview jar and the gallery | 26 (`2.0.0-preview10`, `hud_b2b_*`) |
| §4 port pass: the trial dimension and the menus per version | 25 (PHASE3's port-pass entry) |
| Decision H (B2a's ritual payment) | 4 (`PendingItems` rituals), 22 (five tests: the titan altar, a celestial altar, the throne, the Abyssal Beacon, the refunds at a stop and at a start; no boss left behind, pass or fail) |
| Coordinator answers 2, 7, 11, 14 | 7 (the hint `nebula_rifts`), 15 (the two warnings), 10 (the clear pass and its test; 25's decision 4), 25 (the spec's §4 note) |

### Placeholder scan

Fill-ins the agent takes from its own run, by design: the base commit, the anchors' line numbers and the suite count
`<N>` in Task 1 (1528 at `957ea80c`; every later "Expected" count is written `<N + k>`); the fields of Task 26's
closing note. Task 24's `B2B_CARD` is a measured timing with its rule for correcting it. No step says "add tests",
"handle errors" or "similar to Task n" without its code; every code step shows the code; every edit names its anchor.
The edit anchors in existing files were checked against `957ea80c` (every `replace` and `after` block and inline anchor
found as written).

### Names used across tasks

| Name | Defined in | Used in |
|---|---|---|
| `Rush` (`TITANS`, `EMPIRE_ABYSS`, `STARS`, `GREAT`, `key`, `bosses`, `byKey`, `byIndex`, `title`, `condition`, `seals`, `splittersPerBoss`, `splitterReward`, `coins`, `coinsTwice`, `REWARD`) | 2 | 3 to 24 |
| `Rush.unlocked`, `cap`, `canPay`, `pay`, `missing` | 3 | 14, 20, 21, 24 |
| `TrialTimings` (`DEFAULT`, `FAST`, `arrival`, `pause`, `returning`, `giveUpWindow`) | 2 | 5, 14 to 20, 24 |
| `TrialConfig.enabled()`, `ModConfig.ASCENSION_TRIAL_ENABLED` | 2 | 14, 17, 20 |
| `TrialProgress` (`get`, `entry`, `highest`, `won`, `firstWins`, `firstWon`, `claimFirst`, `recordWin`, `set`, `TYPE`) | 3 | 19, 20, 24 |
| `TrialStash` (`TYPE`, `stash` with the cursor and the crafting grid, `restore`) | 3 | 16 |
| `AscensionAltar.count`, `take` (public, `take` returning the taken stacks) | 3 | 3 (`Rush.pay`), 14 |
| `TrialTestKit` (`afterTest`, `player`, `playerOnFloor`, `unlock`, `id` from 3; `grid(k)`, `arena`, `clearArena`, `K_*` from 10 on; `altar`, `seals`, `start`, `endRun` from 14; `login` from 16; `killBossesAsTheyCome` from 17; `K_WIN_FULL` from 19) | 3, 10, 14, 16, 17, 19 | 7, 10 to 22 |
| `TrialRecords` (`get`, `best`, `add`, `format`, `KEEP`, `Entry`; `time` from 15; `clear` from 19) | 4, 15, 19 | 15, 19, 20, 21, 24 |
| `PendingItems` (`get`, `add`, `of`, `take`, `deliver` (never to a dead player; the line `trial.celestialascent.delivered`), `ritualCost`, `ritualPaid`, `ritualDone`, `rituals`, `refundRituals`) | 4 | 16, 17, 19, 22 |
| `TrialRun` (`Phase`, the accessors, `fighting`, `seen`, `died`, `holdWinners`, `winners`, `pausing`, `nextBoss`, `won`, `leave`, `confirmGiveUp`, `bar`, `currentBoss`, `bossType`, `nextBossType`, `lastBoss`, `save`, `load`) | 5 | 14 to 20, 24 |
| `TrialRuns` (`get`, `runs`, `at`, `byId`, `runOf`, `add`, `remove`, `freeSlot`, `setPendingReturn`, `takePendingReturn`, `load`, `SLOTS`; `arenaAt` from 16) | 5, 16 | 14 to 22, 24 |
| `CelestialBoss.setRushRun`, `rushRun`, `inRush` | 6 | 15, 17, 19 |
| `NebulaLeviathan.riftRing`, `RIFT_RING`, `RIFT_RING_MIN`, `RIFT_RING_MAX`, `RIFT_RING_STEP`; the hint `nebula_rifts` | 7 | 13 |
| `Travel.TRIAL`, `Travel.starryNight` | 8 | 14, 17, 20, 24 |
| `TrialItems` (`TRIAL_STONE`, `TRIAL_BRICKS`, `TRIAL_LAMP`, `RETURN_BEACON`, `TRIAL_ALTAR`, `TRIAL_STAR`; `MENU` from 20; `RUSH_TROPHY`, `RUSH_TROPHY_ITEM`, `rushTrophy` from 18) | 9, 18, 20 | 10 to 24 |
| `TrialAltarBlock` (`FACING`, `standBeside`), `ReturnBeaconBlock` | 9 (use from 17 and 20) | 14 to 17, 20, 24 |
| `TrialArena` (`TEMPLATE`, `FLOOR_RADIUS`, `WALL_RADIUS`, `FLOOR_THICK`, `WALL_HEIGHT`, `CLEAR`, `PILLARS`, `PILLAR_RADIUS`, `PILLAR_HEIGHT`, `BEACON`, `ARRIVAL_Z`, `ARRIVAL_ROWS`, `CLEAR_PASS_TOP`, `SWEEP_RADIUS`, `Grid`, `place`, `clear`, `chunks`, `force`, `pillars`, `arrival`, `box`, `inside`, `sweep`) | 10 | 11 to 17, 19, 24 |
| `TrialArenaMechanicsTests` (`bossAt`, `pin`, `holdInPlace`, `discardMinions`, `tracker`, `sturdy`, `zones`, `stand`, `playerAt`, `snapshot`, `restored`) | 11 | 12, 13 |
| `TrialStart` (`ROSTER_RADIUS`, `refusal`, `whoGoes`, `tryStart`) | 14 | 15 to 20, 24 |
| `TrialFlow` (`tick`, `spawnBoss`, `pause`, `win`, `fail`, `end`, `returnToAltar`, `toRespawnPoint`, `onBossDeath`, `bossName`, `LOGGER`; `leave` from 16; `abortAll`, `abort`, `beacon` from 17; the deliveries in `returnToAltar` and `toRespawnPoint` from 19) | 15, 16, 17, 19 | 16 to 24 |
| `TrialEvents` (`onServerTick`; the death, respawn position, respawn (with `welcome`), login, logout and level listeners, `welcome` (skips a dead player), `buildingRefused` from 16; `onStopping`, `onStarted`, `stopping`, `started`, the join check from 17) | 15, 16, 17 | 17, 22 |
| `RushTrophyBlock` (`TIER`, `RUSH`, `getCloneItemStack`), `RushTrophyItem`, `TrialClient` | 18 | 19, 23, 24 |
| `TrialRewards.pay`, `give` (overflow owed) | 19 | 19 (in `TrialFlow.win`) |
| `TrialAltarMenu` (`Data`, `RushInfo`, `open`, `client`, `button`, `BUTTONS`, `clickMenuButton`, `stillValid`) | 20 | 21, 24 |
| `TrialAltarLayout` (sizes and places, `COST_LINES`, `FIRST_LINES` 4, `EACH_LINES`, `OFF_LINES`, `smallTextWidth`, `wideTextWidth`), `TrialAltarScreen` | 21 | 21 |
| `TrialRitualTests` (`stakes`, `frostStake`, `summonFrost`, `aroundFrost`, `FROST_ALTAR`); `AscensionAltarTests.afterTheBoss` (B2a) | 22 | 22 |

### Suite counts

Task 1: `<N>` (1528 at `957ea80c`); 2: N + 5; 3: N + 11; 4: N + 14; 5: N + 16; 6: N + 19; 7: N + 21; 8: N + 23;
9: N + 26; 10: N + 28; 11: N + 32; 12: N + 35; 13: N + 38; 14: N + 42; 15: N + 45; 16: N + 51; 17: N + 57;
18: N + 59; 19: N + 62; 20: N + 65; 21: N + 66; 22: N + 71; 23 to 26: N + 73 (73 GameTests added in all; with
N = 1528, 1601).

---

## Coordinator decisions on the open questions (2026-12-06)

The planner's open questions were answered by the coordinator; with `decisions.md` these answers are binding. Quoted
from `docs/superpowers/plans/2026-12-06-endgame-b2b-trial-decisions.md (section "Coordinator decisions on the planner's open questions")`:

> The base is `957ea80c` (B2a final fix and final fix 2 on top of `af29cb30`; 1528 tests). Final fix 2 added to the B2a code: a transient `trophiesPaid` set and `releaseUnpaidTrophies()` called after the payout in `finishDeath` and from `remove()` only when `shouldDestroy() && lootPending`; `TROPHY_ITEM` is `fireResistant()`.
>
> 1. **Trial Star EMC:** 500 000 000 stays (the coordinator's "the Void Heart's" figure was wrong; the Heart is 250 000 000, the Star is worth twice that).
> 2. **Leviathan hint:** approved: a new key `message.celestialascent.hint.nebula_rifts` for the ring only, EN "Nebula rifts tear open in the floor: keep out of them!", DE "Nebelrisse reißen im Boden auf: bleib ihnen fern!".
> 3. **Arena blocks:** approved: breakable (hardness 2, blast resistance 1200), no recipe, in the creative tab, protected by the no-building rule.
> 4. **No-building rule** also over a running arena's box in any level: approved.
> 5. **Barrier ring** one block thick on the wall's outer ring with the per-degree gap check: approved.
> 6. **A won run aborted while returning** is not refunded (its rewards were paid at the win): approved.
> 7. **Boss gaps** (a rush boss gone without a death respawns after `MISSING_TICKS`; an unregistered type counts as beaten): approved; log a warning in both cases.
> 8. **Task 7's batch names** in the Stars lane's style: approved.
> 9. **Copied private helpers** in the arena tests: approved (tests only).
> 10. **26 tasks:** approved.
> 11. **Template placement: changed.** Before placing the template, a clear pass: every non-air block and every fluid within radius 40.5 of C, from the floor's top + 1 up to C.y + 12, is set to air (with `Block.UPDATE_CLIENTS`, no drops); then the template is placed (it puts the pillars and the beacon back). A test: a stray block at floor + 2 and a water source at floor + 1 placed before the run's placement are gone after it, and the pillars and the beacon stand.
> 12. **Final-fix names:** fine as planned.
> 13. **Splits** (`TrialStart`, `TrialFlow`; the trophy item's block-state component): approved.
> 14. **Spec §4 note:** Task 25 also adds a note under the spec's §4 "Network" that the altar menu uses the menu's extra data and its button clicks (decision G), so no custom payload and no protocol bump.

Where each lands in this plan:

| Answer | Where |
|---|---|
| 1 | Task 9 (`Emc.set(TRIAL_STAR, 500_000_000L)`, its test), Task 25 decision 16 |
| 2 | Task 7 (`hint("nebula_rifts")` in the ring branch, the two lang lines, `flatGroundOpensRiftsOnARing` asserts it), Task 25 decision 22 |
| 3 | Task 9 (`TrialItems.arena`: strength 2 / 1200; `Content.block`'s creative tab), Task 16 (the rule), Task 25 decision 3 |
| 4 | Task 16 (`buildingRefused`, `TrialRuns.arenaAt`), Task 25 decision 12 |
| 5 | Task 10 (the template script, `colosseumGeometry`'s gap check), Task 25 decision 4 |
| 6 | Task 17 (`TrialFlow.abort`), Task 25 decision 7 |
| 7 | Task 15 (`TrialFlow.LOGGER`: the warnings in `spawnBoss` and `fight`), Task 25 decision 8 |
| 8 | Task 7 (`leviathan_rift_ring`, `leviathan_rift_ring_void`) |
| 9 | Tasks 11 to 13 (`TrialArenaMechanicsTests`' copied helpers) |
| 10 | the task list |
| 11 | Task 10 (`TrialArena.clear`, `CLEAR_PASS_TOP`, `place` calls it first; the test at the end of `colosseumGeometry`), Task 25 decision 4 and the LANE-GUIDE row |
| 12 | Task 1 (the names checked at `957ea80c`) |
| 13 | the file structure, Tasks 14, 15, 18 |
| 14 | Task 25 step 3 (the note after the spec's "**Network:**" line) |
