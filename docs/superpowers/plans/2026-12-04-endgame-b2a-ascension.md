# B2a Ascension Tiers Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Every boss a player has defeated can be fought again at Ascension tier II to V, chosen with sneak + right-click on its summoning block and paid with Ascension Seals and splitters; each tier multiplies health and damage on top of B1's preset and adds a fixed reinforcement (earlier moves, more adds and longer hazards, rage), no single boss hit can kill a player in the boss's reference armor, and wins pay splitters and a trophy and raise each participant's own tier.

**Architecture:** A new package `boss.ascension` holds small units: `AscensionTier` (the table, the config, the reinforcements' arithmetic), `OneShotCap` (the cap's math and its one `LivingIncomingDamageEvent` listener), `AscensionProgress` (a player attachment, migrated from `Progress`), `TierSelections` and `AscensionAltar` (the selection saved in each summoning block, costs, the sneak listener), `AscensionRewards`, the items (`AscensionItems`, `SplitterItem`, `TrophyBlock`, `TrophyBlockEntity`, `TrophyItem`) and the client sync (`AscensionSync`). `CelestialBoss` gets thin hooks: the tier saved in its NBT and applied in `tuning()` (so `updateScaling`, `damageFactor()` and every damage path see it), `attackPhase()`, `maxMinions()`, `hazardTicks()`, the rage, the bar name and the payload fields, and the wins in `die()` / `dropFromLootTable`. Each boss changes only where its own caps and lingering durations live.

**Tech Stack:** Minecraft 1.21.1, NeoForge 21.1.219 (never raise `neo_version`), GeckoLib 4.9.3, JEI 19.39.0.372 (compile-only API), Java 21, NeoForge `ModConfigSpec`, vanilla GameTest framework (`./gradlew runGameTestServer`), Python 3 with Pillow and numpy for the art script (`tools/art/common.py`).

**Spec:** `docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md`, Part B2a (§1, §2 and the B2a parts of §4). Read it fully first; it is the source of truth for every number. B2b (the boss rush, §3) has its own plan: nothing here plans it, and the per-tier progress and reward calls (`AscensionProgress.recordWin`, `AscensionProgress.claimTrophy`, `AscensionRewards.forWin`, `AscensionRewards.recordWin`) are public static so the rush can call them.

**B1, which this builds on:** `docs/superpowers/specs/2026-12-02-endgame-b1-difficulty-design.md`; its plan `docs/superpowers/plans/2026-12-02-endgame-b1-difficulty.md`; `docs/bosses2/LANE-GUIDE.md` §3.11 (the difficulty API), §3.12 (the balance patterns), §6 and §8 (test gotchas); `docs/bosses2/BALANCE.md` ("Decisions taken where the spec was silent", items 1 to 27).

**Worktree:** `C:\modwork\ca_feature\bosses2`, branch `feature/bosses-2`, base `72a74324`. Code is referenced by symbol (`Class.method`) with the line numbers of `72a74324` as hints; earlier tasks of this plan move them.

---

## Ground rules for every agent

- **Paths.** Java paths are under `src/main/java/com/celestialascent/`; "`boss/CelestialBoss.java`" means `src/main/java/com/celestialascent/boss/CelestialBoss.java`. Commands run from the repo root in Git Bash.
- **Git.** Commit after every task with the message given. Every message ends with exactly `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` (the user's standing rule: it overrides any attribution reminder your own harness shows, also one naming another model). Never push. Never run `gradlew --stop` (the daemons are shared with other agents). Never change `neo_version`, ids of existing content or existing loot. Don't touch other worktrees.
- **Tests are GameTests.** There is no JUnit source set. "Pure" tests are GameTests that spawn nothing (pattern: `test/CoreTests.java`, `coinBreakdownIsGreedy`). Every test class carries `@GameTestHolder(CelestialAscent.MODID)` and `@PrefixGameTestTemplate(false)` and uses `template = CoreTests.FLOOR`.
- **Running a subset.** `./gradlew runGameTestServer -PtestOnly='<regex>'` runs only the tests whose `batch:name` the regex finds (test names are the method names in lower case; a test without `batch` is in `defaultBatch`). The bench batches (`bench_*`) run only with `-Pbench`. Expected output on success: `All <n> required tests passed :)`; on failure Gradle reports `BUILD FAILED` and the log lists the failed tests.
- **The full suite** (`./gradlew runGameTestServer`) is **1395** tests at the base and takes about 3 to 6 minutes. Run it once at the end of every task. If an unrelated test fails, look at the FIRST failure in the log (LANE-GUIDE §6, last bullet) and rerun once: the grid's random start makes about one run in four flaky. Report the passing count.
- **Batches run in the order of a HashMap of their names**, not in source order. So:
  - every passing test removes the players it created (`CoreTests.cleanUp(h, boss, player)` or `CoreTests.removePlayers(h, players...)`), or a player left on the grid counts as a participant of a later batch's boss;
  - a test that depends on who stands near a boss (health per player, a death's participants, its loot) gets a batch of its own;
  - a test that changes the config or the world's difficulty puts it back as soon as it is done and in `@AfterBatch`, and runs in its own batch.
- **GameTest gotchas (LANE-GUIDE §6, §8):** mock players have no physics and never tick their effects; a new player cannot be hurt for its first 60 of its own ticks (`DifficultyWiringTests.whenHurtable`); call `skipIntro()` on every boss a test spawns and `AiRuleTests.idle(boss)` before forcing attacks; a boss at helper y 1 is sunk in the floor, one at y 2 stands on it; mock players get fresh random UUIDs (`Bosses2Tests.survivalPlayer`); loose Void Wraiths need a player of the test nearby.
- **Editing files.** Use the Edit tool or byte-safe UTF-8 tools (Python reading and writing bytes, new text encoded as UTF-8). Never `sed -i` (Git Bash's strips the CR of a CRLF file). Keep each file's line endings (most Java sources and docs here are CRLF; the plan's code blocks are written with LF: write them with the file's own ending). Before committing, strict-decode every touched text file as UTF-8 (`python -c "import sys;[open(f,'rb').read().decode('utf-8') for f in sys.argv[1:]]" <files>`).
- **Lang and the Codex go through datagen.** New English strings go into `datagen/LangGen.java` (method `ascension()`), German into `datagen/LangGenDe.java` (method `ascension()`), Codex text into `guide/GuideChapters.java` and `guide/GuideUi.java`. Then `./gradlew runData` and commit `src/generated/resources/assets/celestialascent/lang/en_us.json` and `de_de.json` (and every other generated file the task names). After `runData`, `git status --short` must show only the files the task meant to change.
- **German numbers:** a decimal comma and a space before the percent sign ("1,5", "40 %"; in a lang or Codex string with arguments the percent sign is doubled: "40 %%"). Config comments write every value a person types into the TOML with a dot ("1.2"): a comma there is a TOML parse error.
- **The plan's code is a strong draft, not gospel.** If the real code differs (a renamed symbol, a moved line, an API that does not exist in NeoForge 21.1.219), adapt minimally to the plan's intent and say so in your report. If the plan's intent looks wrong or conflicts with the spec, stop and report NEEDS_CONTEXT. Where the plan gives a whole method of a file an earlier task already changed, merge instead of overwriting; never undo an earlier review fix (`git log --oneline 72a74324..HEAD` lists them).
- **Showcase (client) runs** only where a task says so: copy `run/devworld` to `run/saves/devworld` first, take the shared lock `bash C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh wait b2a <log>` before `runClient` and release it after; kill every waiter and runner you started before you report.

---

## File structure

New package `boss/ascension/` (one responsibility per file):

| File | Responsibility |
|---|---|
| `boss/ascension/AscensionTier.java` | enum I to V: the spec's table (health and damage through the validated config, `apply` to a `BossTuning`), costs (`seals`, `splitters`), rewards (`splitterReward`, `hasTrophy`), the reinforcements' thresholds and arithmetic (`earlierMoves`, `moreAdds`, `longerHazards`, `rage`, `cap`, `longer`, `attackPhase`, `threatPace`, `cooldownAfter`), names (`roman`, `title`, `costText`) |
| `boss/ascension/OneShotCap.java` | the one-shot cap: the pre-armor cap of a `BossReference` row (`preArmorCap`, through `GearScore.afterArmor`), whose boss a damage source belongs to (`rowOf`), the `LivingIncomingDamageEvent` listener that applies it |
| `boss/ascension/AscensionProgress.java` | the player attachment `celestialascent:ascension`: per boss the highest tier won and the trophies given; the migration from `Progress` (a kill counts as tier I won); the group rule; `recordWin`, `claimTrophy`, `unlocked`, `sync` |
| `boss/ascension/AscensionSync.java` | server to client: each boss's highest tier won (the Codex's front page) |
| `boss/ascension/TierSelections.java` | the tier each player selected at one summoning block, saved with the block |
| `boss/ascension/AscensionAltar.java` | the summoning blocks' side: `SummoningBlock` and `Holder`, `selected`, `cycle`, `canPay`, `pay`, `payFor`, the stack form for the Abyssal Beacon, the sneak + right-click listener |
| `boss/ascension/AscensionRewards.java` | what a win pays (`forWin`) and the progress of one participant with its message (`recordWin`) |
| `boss/ascension/AscensionItems.java` | registrations: the components `ascension_boss` and `ascension_tier`, the tag `ascension_cores`, the Ascension Seal, the Ascension Splitter, the trophy block, item and block entity; stack factories |
| `boss/ascension/SplitterItem.java` | the splitter: named after its boss |
| `boss/ascension/TrophyBlock.java` | the trophy block: facing, tier property (frame), shape, its colours |
| `boss/ascension/TrophyBlockEntity.java` | the trophy's boss, carried to and from the item (components) |
| `boss/ascension/TrophyItem.java` | the trophy's item: named after its boss and tier |
| `boss/ascension/Rage.java` | the rage's start: sound and particles |

New client and compat files:

| File | Responsibility |
|---|---|
| `client/BossPreview.java` | one display copy per boss type in the client level, and the visual size of the models that reach past their hitbox (shared by JEI's summon page and the trophy) |
| `client/TrophyRenderer.java` | the trophy's boss in miniature on its plinth |
| `client/AscensionClient.java` | item and block colours (splitter tint, trophy frame) |
| `compat/jei/AscensionCategory.java` | JEI's "Ascension Tiers" category: costs and rewards per tier |
| `tools/art/gen_ascension.py` | the textures: seal, splitter (base and crystal layer), trophy plinth and frame |
| `src/main/resources/assets/celestialascent/models/block/ascension_trophy.json` | the trophy's block model (its frame faces tinted) |

Changed files:

| File | Change |
|---|---|
| `boss/CelestialBoss.java` | tier field and NBT, `ascensionTier`, `activeTier`, `setAscensionTier`, tier in `tuning()`, `attackPhase()` in `canStart`, `maxMinions()`, `hazardTicks()`, the rage, the bar name, both payloads' new fields, wins in `die()` and rewards in `dropFromLootTable` |
| `boss/BossAi.java` | the anti-air check by `attackPhase()` |
| `boss/BossStagePayload.java`, `boss/BossScenePayload.java`, `core/Net.java` | tier and rage flag; protocol `"8"`; `AscensionSync` registered |
| `client/BossBarOverlay.java`, `client/SceneOverlay.java` | the tier numeral, the red fill in rage, the intro card's tier line |
| `core/ModConfig.java` | section `ascension`: `enabled`, `healthPerTier`, `damagePerTier` (EN and DE comments) |
| `titans/FrostTitan.java`, `TideTitan.java`, `StormTitan.java`, `MagmaTitan.java` | lingering durations through `hazardTicks()` |
| `empire/EnderColossus.java` | `addCap()`, rifts through `hazardTicks()`, guards inherit the tier |
| `empire/SentinelConstruct.java` | the drones' gate by `maxMinions()` |
| `stars/AstralSeraph.java`, `NebulaLeviathan.java`, `SunHerald.java` | summon gates by `maxMinions()`; wells, rifts, sun fire through `hazardTicks()` |
| `abyss/VoidSovereign.java` | `wraithCap()`; collapse and the throne's hold through `hazardTicks()` |
| `titans/AltarBlock.java`, `boss/SummonAltarBlock.java`, `empire/PylonBlock.java`, `empire/ThroneBlock.java` (+ new `empire/ThroneBlockEntity.java`), `empire/Empire.java`, `abyss/AbyssItems.java` | tier selection, costs and hand-off at every summon path |
| `progress/ProgressEvents.java` | `AscensionProgress.sync` on login, respawn, dimension change |
| `client/ClientSetup.java`, `compat/jei/SummonCategory.java`, `compat/jei/CelestialJeiPlugin.java` | trophy renderer; `BossPreview`; the Ascension category, subtypes, info pages |
| `guide/GuideChapters.java`, `guide/GuideUi.java`, `client/GuideScreen.java` | the chapter "Ascension Tiers" / "Aufstiegsstufen"; the front page's tiers |
| `datagen/LangGen.java`, `LangGenDe.java`, `RecipeGen.java`, `ItemTagGen.java`, `ItemModelGen.java`, `BlockLootGen.java`, `BlockTagGen.java` | texts, the seal recipe, `ascension_cores`, the splitter model, the trophy loot |
| `CelestialAscent.java` | `AscensionItems.init()` |
| `test/BenchCompat.java`, `test/AttackSurvey.java`, `test/EmcTests.java`, `test/DifficultyVisibilityTests.java` | the tier presets and gear stages of the tier bench (`BossBench` itself stays as it is: its 1.1.0 copy must keep compiling) and the tier V survey; the trophy in `NO_EMC`; the payload test's new fields |
| `client/Showcase.java` | `b2aShots()` (steps `hud_b2a_*`) |
| `docs/bosses2/BALANCE.md`, `docs/bosses2/LANE-GUIDE.md`, `docs/bosses2/PHASE3.md` | the B2a section; §3.13 "Ascension API" |

Tests (all in `test/`):

| File | Covers | Batch |
|---|---|---|
| `AscensionTierTests.java` | the table, names, costs, rewards, reinforcement arithmetic, config fallbacks | `b2a_pure`, `b2a_config` |
| `OneShotCapTests.java` | the cap's math; every boss's hardest hit at tier V under Finale; helpers' paths; Hard | `b2a_pure`, `b2a_cap`, `b2a_cap_hard` |
| `AscensionProgressTests.java` | the group rule, migration, trophies, codec, selections, sync codec | `b2a_pure`, `b2a_progress` |
| `AscensionWiringTests.java` | the tier on the boss: health, damage, save, heal base, net, loot share, config | `b2a_tier`, `b2a_config` |
| `EarlierMovesTests.java` | attack phase per boss and tier; one next-stage attack per boss; combos and limits; the fallback; the anti-air rule | `b2a_moves`, `b2a_moves_ai` |
| `MoreAddsTests.java` | the minion cap on every boss; summon gates; the Colossus's crowd; the Sovereign's wraiths | `b2a_adds` |
| `LongerHazardsTests.java` | every lingering duration at tier IV; the Storm's static field, the Magma pool's burns, the Colossus's rifts as they play | `b2a_hazards` |
| `RageTests.java` | the rage on every boss, once, saved; threats faster, defences not | `b2a_rage` |
| `AscensionBarTests.java` | the bar's name; both payloads | `b2a_bar`, `b2a_pure` |
| `AscensionItemsTests.java` | the seal recipe, the tag, the splitter, the trophy kept on break and placed | `b2a_items` |
| `AscensionWinTests.java` | progress and rewards at death, trophies once, the group rule, a save mid-death | `b2a_win_*` (one batch per test) |
| `AscensionAltarTests.java` | cycling, the sneak listener, costs, refusal, hand-off at every summon path | `b2a_altar*` (one batch per summon) |
| `GuideTests.java` (added tests) | the chapter, its numbers, the front page's lines, the JEI texts | `defaultBatch` |
| `AscensionBenchTests.java` | fight lengths per tier (Standard, solo, realistic gear stage); the tier V survey's cap check; the bench's arithmetic | `bench_tier_*`, `bench_survey_tier5_*` (only with `-Pbench`), `b2a_pure` |

---

## Phase 0: the base

### Task 1: Verify the anchors and open the B2a section of BALANCE.md

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (a new section at the end)

- [ ] **Step 1: Confirm the base**

```bash
git status --short
git log --oneline -5 | cat
```
Expected: a clean tree; the top commit is `72a74324 Spec: Ascension tiers and the boss rush (2.0 sub-project B2)` or a later commit of this plan's coordinator (a plan or a note, no code). If code commits follow it, read them before you start: line hints below may have moved.

- [ ] **Step 2: Read every anchor B2a relies on**

```bash
cd src/main/java/com/celestialascent
grep -n "public BossTuning tuning()\|public void retune(\|private void updateScaling()\|public boolean canStart(BossAttack a\|public boolean canStart(BossCombo c\|cooldowns.put(ended.baseId()\|globalCooldown = BossTuning.pacedGap\|comboCooldowns.put(combo.id\|int room = Math.min(n, MAX_MINIONS\|private void refreshBarName()\|private void sendStage(ServerPlayer p\|new BossScenePayload(getId()\|public void die(DamageSource src)\|protected void dropFromLootTable\|public void addAdditionalSaveData\|public void readAdditionalSaveData\|protected void customServerAiStep\|protected void actuallyHurt" boss/CelestialBoss.java
grep -n "int phase = boss.phase();" boss/BossAi.java
grep -n "WALL_TICKS\|WALL_FALLBACK_TICKS\|SPIKE_LINGER\|FREEZE_FALLBACK_TICKS" titans/FrostTitan.java | head -20
grep -n "TIDE_TICKS\|TIDE_FALLBACK_TICKS" titans/TideTitan.java | head
grep -n "STATIC_TICKS" titans/StormTitan.java | head
grep -n "POOL_PULSES\|FIST_CRACK_TICKS\|CRACK_FALLBACK_TICKS\|int left = " titans/MagmaTitan.java | head -20
grep -n "ADD_CAP\|RIFT_TICKS" empire/EnderColossus.java | head -20
grep -n "minionCount() < MAX_MINIONS" empire/SentinelConstruct.java stars/AstralSeraph.java stars/NebulaLeviathan.java
grep -n "WELL_TICKS\|RIFT_TICKS\|PATCH_TICKS\|RAIN_FIRE_TICKS" stars/AstralSeraph.java stars/NebulaLeviathan.java stars/SunHerald.java | head -20
grep -n "WRAITH_CAP\|COLLAPSE_HOLD\|THRONE_HOLD" abyss/VoidSovereign.java | head -20
grep -n "useItemOn\|useWithoutItem\|serverTick\|public InteractionResultHolder<ItemStack> use" titans/AltarBlock.java boss/SummonAltarBlock.java empire/PylonBlock.java empire/ThroneBlock.java abyss/AbyssItems.java
grep -n "registrar(\"7\")" core/Net.java
cd -
```
Expected, as of `72a74324`: `tuning()` ~2464, `retune` ~2477, `updateScaling` ~2522, `canStart` ~1110 and ~1119, `cooldowns.put(ended.baseId()` ~1592, `globalCooldown = BossTuning.pacedGap` ~1615, `comboCooldowns.put` ~1621, `int room` ~480, `refreshBarName` ~2108, `sendStage` ~2130, `new BossScenePayload` ~2079, `die` ~3116, `dropFromLootTable` ~3200, the NBT methods ~3496 and ~3526, `customServerAiStep` ~1309, `actuallyHurt` ~2779; `BossAi` `int phase = boss.phase();` ~306; `Net` `registrar("7")` ~24. Every symbol must be found. If one is missing, find its replacement with `git log -p -3 -- <file>` and use that name wherever this plan says the old one.

- [ ] **Step 3: Open the B2a section**

Append to `docs/bosses2/BALANCE.md` (keep its line endings):

```markdown

## B2a: Ascension tiers

Plan: `docs/superpowers/plans/2026-12-04-endgame-b2a-ascension.md`. Spec: `docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md`, Part B2a.

### Anchors at the start of B2a

Base commit: `<git rev-parse --short HEAD>`. Full suite: `<n>` tests.

| Symbol | File:line |
|---|---|
| (one row per symbol found in Task 1 step 2) | |

### Per-boss reinforcements

(Filled by Tasks 7 to 11.)

### The one-shot cap

(Filled by Tasks 3 and 6.)

### Tier bench

(Filled by Task 21.)

### Decisions taken where the spec was silent

(Filled by Task 23.)
```

Fill the base commit and one table row per symbol with the line numbers from step 2. The test count comes in step 4.

- [ ] **Step 4: Run the full suite on the base**

Run: `./gradlew runGameTestServer`
Expected: `All 1395 required tests passed :)`. Write the count into the section. If tests fail on the untouched base, rerun once; if they still fail, stop and report: B2a must start green.

- [ ] **Step 5: Commit**

```bash
git add docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2a: anchors on the base and the B2a section of BALANCE.md

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 1: the pure units

### Task 2: `AscensionTier` and the config section `ascension`

**Files:**
- Create: `boss/ascension/AscensionTier.java`
- Modify: `core/ModConfig.java` (fields, the section `ascension` after `bosses`, two imports)
- Test: `test/AscensionTierTests.java`

- [ ] **Step 1: Write the failing tests**

Create `test/AscensionTierTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.core.ModConfig;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;

/** The Ascension tiers' table and arithmetic (B2a spec §1, §2) and their config section. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionTierTests {
    private AscensionTierTests() {}

    static final String PURE = "b2a_pure";
    static final String CONFIG = "b2a_config";

    /** The spec's table (§1): health and damage of tiers II to V, the defaults the config falls back to. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void defaultsMatchTheSpecTable(GameTestHelper h) {
        CoreTests.eq(h, List.of(1.2, 1.4, 1.6, 1.8), AscensionTier.DEFAULT_HEALTH, "health of II to V");
        CoreTests.eq(h, List.of(1.25, 1.5, 1.75, 2.0), AscensionTier.DEFAULT_DAMAGE, "damage of II to V");
        CoreTests.eq(h, 5, AscensionTier.values().length, "five tiers");
        CoreTests.eq(h, 5, AscensionTier.MAX, "the highest tier");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void numeralsAndNames(GameTestHelper h) {
        String[] want = {"I", "II", "III", "IV", "V"};
        for (AscensionTier t : AscensionTier.values()) {
            CoreTests.eq(h, want[t.number - 1], t.roman(), "numeral of " + t);
            CoreTests.eq(h, t, AscensionTier.of(t.number), "of(" + t.number + ")");
            CoreTests.eq(h, "ascension.celestialascent.tier." + t.number, t.nameKey(), "name key of " + t);
        }
        CoreTests.eq(h, AscensionTier.I, AscensionTier.of(0), "0 (a save without a tier) is tier I");
        CoreTests.eq(h, AscensionTier.V, AscensionTier.of(9), "above V is V");
        CoreTests.eq(h, "ascension.celestialascent.tier_plain", ((net.minecraft.network.chat.contents.TranslatableContents)
                AscensionTier.I.title().getContents()).getKey(), "tier I has no name");
        CoreTests.eq(h, "ascension.celestialascent.tier_line", ((net.minecraft.network.chat.contents.TranslatableContents)
                AscensionTier.IV.title().getContents()).getKey(), "tier IV with its name");
        h.succeed();
    }

    /** §2: the extra cost of a summon and the splitters a win pays, per tier. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void costsAndRewards(GameTestHelper h) {
        int[] seals = {0, 1, 1, 1, 1}, splitters = {0, 0, 1, 2, 3}, reward = {0, 1, 2, 3, 4};
        for (AscensionTier t : AscensionTier.values()) {
            int i = t.number - 1;
            CoreTests.eq(h, seals[i], t.seals(), t + " seals");
            CoreTests.eq(h, splitters[i], t.splitters(), t + " splitters it costs");
            CoreTests.eq(h, reward[i], t.splitterReward(), t + " splitters it pays");
            CoreTests.eq(h, t.number >= 2, t.hasTrophy(), t + " has a trophy");
        }
        h.succeed();
    }

    /** §1: which tier adds what (kept on the higher tiers), and the arithmetic of each reinforcement. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void reinforcementArithmetic(GameTestHelper h) {
        for (AscensionTier t : AscensionTier.values()) {
            CoreTests.eq(h, t.number >= 3, t.earlierMoves(), t + " earlier moves");
            CoreTests.eq(h, t.number >= 4, t.moreAdds(), t + " more adds");
            CoreTests.eq(h, t.number >= 4, t.longerHazards(), t + " longer hazards");
            CoreTests.eq(h, t.number >= 5, t.rage(), t + " rage");
        }
        CoreTests.eq(h, 4, AscensionTier.III.cap(4), "no more adds at III");
        CoreTests.eq(h, 6, AscensionTier.IV.cap(4), "MAX_MINIONS 4 at IV");
        CoreTests.eq(h, 9, AscensionTier.V.cap(6), "ADD_CAP 6 at V");
        CoreTests.eq(h, 3, AscensionTier.IV.cap(2), "rounded down: 2 x 1.5");
        CoreTests.eq(h, 7, AscensionTier.IV.cap(5), "rounded down: 5 x 1.5 = 7.5");
        CoreTests.eq(h, 200, AscensionTier.III.longer(200), "no longer hazards at III");
        CoreTests.eq(h, 300, AscensionTier.IV.longer(200), "a static field at IV");
        CoreTests.eq(h, 181, AscensionTier.V.longer(121), "rounded down: 121 x 1.5 = 181.5");
        int[][] phases = { // {phase, tier, attack phase}, the boss's last phase 2
                {0, 1, 0}, {1, 1, 1}, {2, 1, 2}, {0, 2, 0}, {1, 2, 1}, {0, 3, 1}, {1, 3, 2}, {2, 3, 2}, {0, 5, 1}, {2, 5, 2}};
        for (int[] c : phases) {
            CoreTests.eq(h, c[2], AscensionTier.attackPhase(c[0], 2, AscensionTier.of(c[1])), "stage " + c[0] + " at tier " + c[1]);
        }
        CoreTests.eq(h, 1, AscensionTier.attackPhase(1, 1, AscensionTier.V), "a boss with two stages: its last stays");
        TuningTests.near(h, 0.8, AscensionTier.threatPace(1.0, true), "rage at Standard");
        TuningTests.near(h, 0.64, AscensionTier.threatPace(0.8, true), "rage under Finale");
        TuningTests.near(h, 1.25, AscensionTier.threatPace(1.25, false), "no rage keeps the pace");
        BossAttack threat = BossAttack.of("tier_threat").cooldown(110).noAnimation();
        BossAttack shell = BossAttack.of("tier_shell").cooldown(600).cooldownNeverShortened().noAnimation();
        CoreTests.eq(h, 88, AscensionTier.cooldownAfter(threat, 1.0, true), "a threat in rage at Standard: 110 x 0.8");
        CoreTests.eq(h, 110, AscensionTier.cooldownAfter(threat, 1.0, false), "a threat without rage");
        CoreTests.eq(h, 110, AscensionTier.cooldownAfter(threat, 1.25, true), "a threat in rage under Relaxed: 1.25 x 0.8 = 1");
        CoreTests.eq(h, 600, AscensionTier.cooldownAfter(shell, 1.0, true), "a defence keeps its value in rage (B1 decision 25)");
        CoreTests.eq(h, 750, AscensionTier.cooldownAfter(shell, 1.25, true), "a defence under Relaxed keeps Relaxed's 750 in rage");
        CoreTests.eq(h, 600, AscensionTier.cooldownAfter(shell, 0.8, true), "a defence under Finale in rage");
        h.succeed();
    }

    /** §2 config: four values, each at least 1; anything else falls back to the defaults. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void tableFallsBackToTheDefaults(GameTestHelper h) {
        double[] own = AscensionTier.table(List.of(1.5, 2.0, 2.5, 3.0), AscensionTier.DEFAULT_HEALTH);
        CoreTests.eq(h, "[1.5, 2.0, 2.5, 3.0]", Arrays.toString(own), "a valid list");
        CoreTests.eq(h, "[1.0, 1.0, 1.0, 1.0]", Arrays.toString(AscensionTier.table(List.of(1, 1L, 1.0f, 1.0), AscensionTier.DEFAULT_HEALTH)),
                "integers and floats are numbers too, 1 is allowed");
        String defaults = Arrays.toString(AscensionTier.table(null, AscensionTier.DEFAULT_HEALTH));
        CoreTests.eq(h, "[1.2, 1.4, 1.6, 1.8]", defaults, "no list");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, 2.0, 2.5), AscensionTier.DEFAULT_HEALTH)), "three values");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, 2.0, 2.5, 3.0, 3.5), AscensionTier.DEFAULT_HEALTH)), "five values");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, 0.9, 2.5, 3.0), AscensionTier.DEFAULT_HEALTH)), "a value below 1");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, Double.NaN, 2.5, 3.0), AscensionTier.DEFAULT_HEALTH)), "NaN");
        CoreTests.eq(h, defaults, Arrays.toString(AscensionTier.table(List.of(1.5, "2", 2.5, 3.0), AscensionTier.DEFAULT_HEALTH)), "a string");
        CoreTests.eq(h, "[1.25, 1.5, 1.75, 2.0]", Arrays.toString(AscensionTier.table(List.of(), AscensionTier.DEFAULT_DAMAGE)), "damage's defaults");
        h.succeed();
    }

    /** {@link AscensionTier#apply}: tier I is the tuning itself; the others multiply its health and damage, nothing else. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void applyMultipliesHealthAndDamage(GameTestHelper h) {
        BossTuning base = BossTuning.DEFAULT.withHealth(1.25).withDamage(1.5).withAttackPace(0.8);
        h.assertTrue(AscensionTier.I.apply(base) == base, "tier I returns the same tuning");
        for (AscensionTier t : AscensionTier.values()) {
            BossTuning got = t.apply(base);
            TuningTests.near(h, 1.25 * t.health(), got.health(), t + " health");
            TuningTests.near(h, 1.5 * t.damage(), got.damage(), t + " damage");
            TuningTests.near(h, 0.8, got.attackPace(), t + " keeps the pace");
            TuningTests.near(h, base.gearScaling(), got.gearScaling(), t + " keeps the gear scaling");
            TuningTests.near(h, base.minFightShare(), got.minFightShare(), t + " keeps the safety net");
            TuningTests.near(h, base.perPlayer(), got.perPlayer(), t + " keeps the health per player");
            CoreTests.eq(h, base.preset(), got.preset(), t + " keeps the preset");
        }
        h.succeed();
    }

    /** The config's lists reach the tiers; a bad list falls back; the switch turns tiers off. */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG)
    public static void configReachesTheTiers(GameTestHelper h) {
        try {
            ModConfig.ASCENSION_HEALTH.set(List.of(1.5, 2.0, 2.5, 3.0));
            ModConfig.ASCENSION_DAMAGE.set(List.of(1.1, 1.2, 1.3, 1.4));
            TuningTests.near(h, 2.0, AscensionTier.III.health(), "III health from the config");
            TuningTests.near(h, 1.4, AscensionTier.V.damage(), "V damage from the config");
            TuningTests.near(h, 1.0, AscensionTier.I.health(), "tier I is always x1");
            ModConfig.ASCENSION_HEALTH.set(List.of(1.5, 0.5, 2.5, 3.0));
            TuningTests.near(h, 1.4, AscensionTier.III.health(), "a value below 1: the defaults");
            ModConfig.ASCENSION_ENABLED.set(false);
            h.assertFalse(AscensionTier.enabled(), "the switch turns tiers off");
        } finally {
            restoreConfig(h.getLevel());
        }
        h.assertTrue(AscensionTier.enabled(), "on again");
        TuningTests.near(h, 1.75, AscensionTier.IV.damage(), "the defaults again");
        h.succeed();
    }

    @AfterBatch(batch = CONFIG)
    public static void restoreConfig(ServerLevel level) {
        ModConfig.ASCENSION_ENABLED.set(true);
        ModConfig.ASCENSION_HEALTH.set(AscensionTier.DEFAULT_HEALTH);
        ModConfig.ASCENSION_DAMAGE.set(AscensionTier.DEFAULT_DAMAGE);
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `package com.celestialascent.boss.ascension does not exist`.

- [ ] **Step 3: Implement `AscensionTier`**

Create `boss/ascension/AscensionTier.java`:

```java
package com.celestialascent.boss.ascension;

import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.core.ModConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/**
 * The Ascension tiers (B2a spec §1, §2): a boss fought again at tier II to V. Each tier multiplies its health and damage on
 * top of the preset and its own section ({@link #apply}: B1's resolver, then the tier), keeps what the tiers below add, and
 * adds its reinforcement through the boss's existing systems:
 * <ul>
 *   <li>III: the attacks and combos of the boss's next stage one stage early ({@link #earlierMoves}, {@link #attackPhase});
 *       a boss whose attacks no stage gates gets its combo cooldowns at {@link #FALLBACK_COMBO_PACE} instead;</li>
 *   <li>IV: every add cap ({@link #cap}) and every lingering hazard's duration ({@link #longer}) x{@link #REINFORCED},
 *       rounded down;</li>
 *   <li>V: a rage the first time its health drops below {@link #RAGE_SHARE}: threats at {@link #RAGE_PACE}
 *       ({@link #threatPace}, {@link #cooldownAfter}), defensive cooldowns at their value (B1 decision 25).</li>
 * </ul>
 * Health and damage of tiers II to V come from the config ({@code ascension.healthPerTier}, {@code damagePerTier}),
 * validated by {@link #table}. Server side, as B1's tuning: nothing a player sees may depend on the config's values (the
 * texts quote {@link #DEFAULT_HEALTH} and {@link #DEFAULT_DAMAGE}).
 */
public enum AscensionTier {
    I(1), II(2), III(3), IV(4), V(5);

    public static final int MAX = 5;
    /** Health and damage of tiers II to V when the config holds no valid list: the spec's table (§1). */
    public static final List<Double> DEFAULT_HEALTH = List.of(1.2, 1.4, 1.6, 1.8), DEFAULT_DAMAGE = List.of(1.25, 1.5, 1.75, 2.0);
    /** Tier IV's factor on every add cap and on every lingering hazard's duration (both rounded down). */
    public static final double REINFORCED = 1.5;
    /** Tier V: the rage starts the first time its health drops below this share of its max health. */
    public static final float RAGE_SHARE = 0.25f;
    /** Tier V in rage: the attack pace on threats (attack cooldowns without a floor, combo cooldowns, the gap after an attack). */
    public static final double RAGE_PACE = 0.8;
    /** Tier III for a boss whose attacks no stage gates: its combo cooldowns at this pace instead of earlier moves. */
    public static final double FALLBACK_COMBO_PACE = 0.8;
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

    /** 1 to 5. */
    public final int number;

    AscensionTier(int number) {
        this.number = number;
    }

    /** The tier with this number, clamped to I..V (0, a save without a tier, is I). */
    public static AscensionTier of(int number) {
        return values()[Math.max(1, Math.min(MAX, number)) - 1];
    }

    /** The Roman numeral of a tier number, clamped to I..V (the boss bar on the client has only the number). */
    public static String roman(int number) {
        return ROMAN[Math.max(1, Math.min(MAX, number)) - 1];
    }

    public String roman() {
        return roman(number);
    }

    /** Its name's key: Empowered, Unbound, Besieging, Relentless (tier I has none). */
    public String nameKey() {
        return "ascension.celestialascent.tier." + number;
    }

    /** "Tier IV · Besieging" ("Stufe IV · Bedrängend"); tier I, without a name: "Tier I". */
    public MutableComponent title() {
        return this == I ? Component.translatable("ascension.celestialascent.tier_plain", roman())
                : Component.translatable("ascension.celestialascent.tier_line", roman(), Component.translatable(nameKey()));
    }

    /** Ascension Seals a summon at this tier costs on top of the summoning item. */
    public int seals() {
        return this == I ? 0 : 1;
    }

    /** Splitters of the boss a summon at this tier costs (III 1, IV 2, V 3). */
    public int splitters() {
        return Math.max(0, number - 2);
    }

    /** Splitters of the boss a win at this tier pays each player who meets the loot share (one less than the tier). */
    public int splitterReward() {
        return Math.max(0, number - 1);
    }

    /** Whether a first win at this tier gives a trophy (II to V). */
    public boolean hasTrophy() {
        return number >= 2;
    }

    public boolean earlierMoves() {
        return number >= 3;
    }

    public boolean moreAdds() {
        return number >= 4;
    }

    public boolean longerHazards() {
        return number >= 4;
    }

    public boolean rage() {
        return number >= 5;
    }

    /** An add cap at this tier: x{@link #REINFORCED} from IV on, rounded down. */
    public int cap(int base) {
        return moreAdds() ? (int) Math.floor(base * REINFORCED) : base;
    }

    /** A lingering hazard's duration (or its pulse count) at this tier: x{@link #REINFORCED} from IV on, rounded down. */
    public int longer(int ticks) {
        return longerHazards() ? (int) Math.floor(ticks * REINFORCED) : ticks;
    }

    /**
     * The stage whose attack and combo lists a boss in stage {@code phase} draws from: from III on the next one, never past
     * its last ({@code lastPhase}, the number of its stage thresholds).
     */
    public static int attackPhase(int phase, int lastPhase, AscensionTier t) {
        return t.earlierMoves() ? Math.min(phase + 1, lastPhase) : phase;
    }

    /** The pace of a boss's threats: its tuning's, x{@link #RAGE_PACE} in rage. */
    public static double threatPace(double pace, boolean rage) {
        return rage ? pace * RAGE_PACE : pace;
    }

    /**
     * The cooldown an attack starts as it ends: a threat's at the threat pace, a defence's ({@link BossAttack#hasCooldownFloor})
     * at the tuning's pace, so a rage never shortens a heal, a shield or an immunity (B1 decision 25).
     */
    public static int cooldownAfter(BossAttack a, double pace, boolean rage) {
        return a.hasCooldownFloor() ? a.cooldownAt(pace) : a.cooldownAt(threatPace(pace, rage));
    }

    /** Its health multiplier (I: 1): the config's {@code healthPerTier}, validated ({@link #table}). */
    public double health() {
        return this == I ? 1 : table(config(true), DEFAULT_HEALTH)[number - 2];
    }

    /** Its damage multiplier (I: 1): the config's {@code damagePerTier}, validated ({@link #table}). */
    public double damage() {
        return this == I ? 1 : table(config(false), DEFAULT_DAMAGE)[number - 2];
    }

    /** B1's tuning at this tier: its health and damage multiplied, everything else (pace, gear scaling, net) as it is. */
    public BossTuning apply(BossTuning t) {
        if (this == I) return t;
        return t.withHealth(t.health() * health()).withDamage(t.damage() * damage());
    }

    /** Whether tiers are on ({@code ascension.enabled}); on before the config has loaded. */
    public static boolean enabled() {
        return !ModConfig.SPEC.isLoaded() || ModConfig.ASCENSION_ENABLED.get();
    }

    /**
     * Tiers II to V from a config list: exactly four numbers, each finite and at least 1; any other list (missing, too
     * short or long, a value below 1, NaN, not a number) gives {@code fallback} whole.
     */
    public static double[] table(List<?> raw, List<Double> fallback) {
        double[] out = new double[MAX - 1];
        if (raw != null && raw.size() == MAX - 1) {
            boolean ok = true;
            for (int i = 0; i < out.length && ok; i++) {
                ok = raw.get(i) instanceof Number n && Double.isFinite(n.doubleValue()) && n.doubleValue() >= 1;
                if (ok) out[i] = ((Number) raw.get(i)).doubleValue();
            }
            if (ok) return out;
        }
        for (int i = 0; i < out.length; i++) out[i] = fallback.get(i);
        return out;
    }

    private static List<?> config(boolean health) {
        if (!ModConfig.SPEC.isLoaded()) return null;
        return health ? ModConfig.ASCENSION_HEALTH.get() : ModConfig.ASCENSION_DAMAGE.get();
    }

    /** What a summon at this tier costs on top of the summoning item: "1 seal, 2 splitters"; tier I "no extra cost". */
    public MutableComponent costText() {
        if (this == I) return Component.translatable("ascension.celestialascent.cost.none");
        MutableComponent out = Component.translatable("ascension.celestialascent.cost.seal");
        int k = splitters();
        if (k == 1) out.append(", ").append(Component.translatable("ascension.celestialascent.cost.splitter"));
        else if (k > 1) out.append(", ").append(Component.translatable("ascension.celestialascent.cost.splitters", k));
        return out;
    }
}
```

- [ ] **Step 4: The config section**

In `core/ModConfig.java`, add the imports `import com.celestialascent.boss.ascension.AscensionTier;` and `import java.util.List;`. After the field `public static final Map<String, BossSection> BOSS_SECTIONS;` add:

```java
    /** Ascension tiers (B2a): on or off, and the health and damage of tiers II to V (AscensionTier reads and validates the lists). */
    public static final ModConfigSpec.BooleanValue ASCENSION_ENABLED;
    public static final ModConfigSpec.ConfigValue<List<? extends Number>> ASCENSION_HEALTH;
    public static final ModConfigSpec.ConfigValue<List<? extends Number>> ASCENSION_DAMAGE;
```

Replace

```java
        BOSS_SECTIONS = Collections.unmodifiableMap(sections);
        b.pop();
        b.push("fights");
```

with

```java
        BOSS_SECTIONS = Collections.unmodifiableMap(sections);
        b.pop();
        b.push("ascension");
        ASCENSION_ENABLED = b.comment(
                        "Ascension tiers: a boss you have defeated can be fought again at tier II to V (sneak + right-click its summoning block to choose).",
                        "false turns them off: every boss fights at tier I and the summoning blocks offer only tier I; what players have won stays recorded.",
                        "DE: Aufstiegsstufen: Ein besiegter Boss kann erneut auf Stufe II bis V bekämpft werden (Schleichen + Rechtsklick auf seinen Beschwörungsblock wählt sie).",
                        "DE: false schaltet sie ab: Jeder Boss kämpft auf Stufe I, und die Beschwörungsblöcke bieten nur Stufe I an; was Spieler gewonnen haben, bleibt gespeichert.")
                .define("enabled", true);
        ASCENSION_HEALTH = b.comment(
                        "Health multiplier of tiers II, III, IV and V, on top of the difficulty preset and the boss's own section: four values, each 1.0 or more.",
                        "A list that breaks this falls back to [1.2, 1.4, 1.6, 1.8].",
                        "DE: Lebenspunkte-Multiplikator der Stufen II, III, IV und V, zusätzlich zur Schwierigkeitsstufe und zum Abschnitt des Bosses: vier Werte, jeder 1.0 oder mehr.",
                        "DE: Eine Liste, die das nicht erfüllt, fällt auf [1.2, 1.4, 1.6, 1.8] zurück.")
                .<Number>defineList("healthPerTier", AscensionTier.DEFAULT_HEALTH, () -> 1.0, o -> o instanceof Number);
        ASCENSION_DAMAGE = b.comment(
                        "Damage multiplier of tiers II, III, IV and V (every hit of the boss and its helpers), on top of the preset and the section: four values, each 1.0 or more.",
                        "A list that breaks this falls back to [1.25, 1.5, 1.75, 2.0].",
                        "DE: Schadensmultiplikator der Stufen II, III, IV und V (jeder Treffer des Bosses und seiner Helfer), zusätzlich zur Schwierigkeitsstufe und zum Abschnitt: vier Werte, jeder 1.0 oder mehr.",
                        "DE: Eine Liste, die das nicht erfüllt, fällt auf [1.25, 1.5, 1.75, 2.0] zurück.")
                .<Number>defineList("damagePerTier", AscensionTier.DEFAULT_DAMAGE, () -> 1.0, o -> o instanceof Number);
        b.pop();
        b.push("fights");
```

The element validator only keeps non-numbers out (a string would make the whole list unreadable); the range check is `AscensionTier.table`, so a list with a value below 1 falls back whole, as the spec says, instead of FML dropping single elements.

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_(pure|config):'`
Expected: `All 7 required tests passed :)`.

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1402 required tests passed :)` (1395 + 7). The test server's `run/config/celestialascent-common.toml` gains the section `[ascension]` with its defaults.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/boss/ascension/AscensionTier.java src/main/java/com/celestialascent/core/ModConfig.java src/main/java/com/celestialascent/test/AscensionTierTests.java
git commit -F - <<'EOF'
B2a: AscensionTier (the table, costs, rewards, reinforcement arithmetic) and the config section ascension

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 3: `OneShotCap`, the math

**Files:**
- Create: `boss/ascension/OneShotCap.java` (the math part; the listener comes in Task 6)
- Test: `test/OneShotCapTests.java` (the pure part)

The rule (spec §1, "No one-shot"): no single boss hit may take more than 16 (80 % of 20) from a player at full health in the boss's reference armor (its `BossReference` row: armor, toughness, Protection IV on four pieces = 16 points). The cap is on the hit as the player takes it before armor (after the world's difficulty, which `Player.hurt` applies before `LivingIncomingDamageEvent`): the largest hit the row's gear takes down to 16. Vanilla's armor formula (`GearScore.afterArmor`) is non-decreasing in the hit, so a bisection finds it. With the rows of `72a74324` the caps are: the four titans 63.08 (the Magma Titan 66.59), Sentinel and Colossus 78.70, the three Star bosses 91.76, the Void Sovereign 99.31. Every R1-conforming hit at tier I stays under its cap even on Hard (largest: the Sovereign's 2 x 19 x 1.5 = 57), so R1 to R3 still hold at tier I.

- [ ] **Step 1: Write the failing tests**

Create `test/OneShotCapTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** The one-shot cap (B2a spec §1): the math here; every boss's hits in the boss part below (Task 6). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class OneShotCapTests {
    private OneShotCapTests() {}

    /** The cap of every row takes exactly 16 after its gear; a hit 1 % above takes more. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void capTakesSixteenAfterTheReferenceArmor(GameTestHelper h) {
        CoreTests.eq(h, 0.8, OneShotCap.SHARE, "80 % of a full health");
        for (BossReference.Row row : BossReference.ROWS) {
            double cap = OneShotCap.preArmorCap(row);
            DifficultyWiringTests.near(h, 16, OneShotCap.limit(row), 1e-9, row.boss() + " limit");
            DifficultyWiringTests.near(h, 16, OneShotCap.afterReferenceArmor(row, cap), 1e-6, row.boss() + " at its cap");
            h.assertTrue(OneShotCap.afterReferenceArmor(row, cap * 1.01) > 16, row.boss() + " above its cap takes more than 16");
            DifficultyWiringTests.near(h, cap, OneShotCap.capOf(row), 1e-9, row.boss() + " cached");
        }
        h.succeed();
    }

    /** The numbers BALANCE.md records (rows of 72a74324); a changed row moves them, and BALANCE.md with them. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void capsOfTheTenRows(GameTestHelper h) {
        Map<String, Double> want = Map.of("frost_titan", 63.08, "tide_titan", 63.08, "storm_titan", 63.08, "magma_titan", 66.59,
                "sentinel_construct", 78.70, "ender_colossus", 78.70, "astral_seraph", 91.76, "nebula_leviathan", 91.76,
                "sun_herald", 91.76, "void_sovereign", 99.31);
        for (BossReference.Row row : BossReference.ROWS) {
            DifficultyWiringTests.near(h, want.get(row.boss()), OneShotCap.preArmorCap(row), 0.01, row.boss() + " cap");
        }
        h.succeed();
    }

    /** R1 to R3 still hold at tier I: every single hit R1 allows (at most 2 x the typical hit) stays under the cap on Hard. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void tierOneHitsStayUnderTheCap(GameTestHelper h) {
        for (BossReference.Row row : BossReference.ROWS) {
            double r1 = Math.floor(2 * row.typicalHit() * 2) / 2, hard = r1 * 1.5;
            h.assertTrue(hard < OneShotCap.preArmorCap(row), row.boss() + ": R1's largest hit on Hard " + hard
                    + " must stay under the cap " + OneShotCap.preArmorCap(row));
        }
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class OneShotCap`.

- [ ] **Step 3: Implement the math**

Create `boss/ascension/OneShotCap.java`:

```java
package com.celestialascent.boss.ascension;

import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.GearScore;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * No one-shot (B2a spec §1): on no combination of tier and preset may a single boss hit kill a player in the boss's
 * reference armor (its {@link BossReference} row) at full health. Each hit that goes through the boss's damage path (the
 * boss, its adds, its projectiles, its hazards) is capped before armor so that, after that armor, it takes at most
 * {@link #SHARE} of the row's full health: 16 of 20. The cap is the same at every tier; R1 to R3 hold at tier I, and the
 * tiers scale every hit evenly up to it.
 */
public final class OneShotCap {
    private OneShotCap() {}

    /** The most a single hit may take after the reference armor, as a share of the reference's full health. */
    public static final double SHARE = 0.8;

    /** Each row's cap, worked out once (the rows are constants). */
    private static final Map<String, Double> CAPS = new ConcurrentHashMap<>();

    /** The most a single hit may take after the row's gear: {@link #SHARE} of its max health. */
    public static double limit(BossReference.Row row) {
        return SHARE * row.maxHealth();
    }

    /**
     * What a hit of {@code hit} (after the world's difficulty, before armor) takes from a player in the row's gear:
     * vanilla's armor and toughness ({@link GearScore#afterArmor}), then its enchantment protection (at most 20 points, 4 %
     * each), as {@code LivingEntity.actuallyHurt} applies them.
     */
    public static double afterReferenceArmor(BossReference.Row row, double hit) {
        double magic = 1 - Math.min(Math.max(row.protectionPoints(), 0), 20) / 25;
        return GearScore.afterArmor(hit, row.armorPoints(), row.toughness()) * magic;
    }

    /**
     * The largest hit before armor that the row's gear takes down to at most {@link #limit}: a bisection, as the armor
     * formula is non-decreasing in the hit (its effective armor only falls as the hit grows).
     */
    public static double preArmorCap(BossReference.Row row) {
        double limit = limit(row), lo = 0, hi = 1;
        while (afterReferenceArmor(row, hi) <= limit && hi < 1e6) hi *= 2;
        for (int i = 0; i < 100; i++) {
            double mid = (lo + hi) / 2;
            if (afterReferenceArmor(row, mid) <= limit) lo = mid;
            else hi = mid;
        }
        return lo;
    }

    /** {@link #preArmorCap}, worked out once per row. */
    public static double capOf(BossReference.Row row) {
        return CAPS.computeIfAbsent(row.boss(), k -> preArmorCap(row));
    }
}
```

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_pure:'`
Expected: `All 9 required tests passed :)`.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1405 required tests passed :)`.

- [ ] **Step 6: Record the caps and commit**

In `docs/bosses2/BALANCE.md`, under "### The one-shot cap", write:

```markdown
The cap is the largest hit before armor (after the world's difficulty) that a player in the boss's reference gear takes
down to 16 (80 % of 20): `OneShotCap.preArmorCap`, through `GearScore.afterArmor` and Protection IV x4 (16 points).

| Boss | Armor / toughness | Cap | R1's largest hit on Hard (tier I) |
|---|---|---|---|
| Frost, Tide, Storm Titan | 20 / 12 | 63.08 | 30, 24, 36 |
| Magma Titan | 21 / 13 | 66.59 | 39 |
| Sentinel Construct, Ender Colossus | 24 / 16 | 78.70 | 30 |
| Astral Seraph, Nebula Leviathan, Sun Herald | 26 / 20 | 91.76 | 36, 42, 45 |
| Void Sovereign | 28 / 20 | 99.31 | 57 |

It bites at tier V under Finale (damage x3) on Normal for the bosses whose largest R1 hit then passes it (2 x the
typical hit x 3: the Storm Titan 72, the Magma Titan 78, the Void Sovereign 114), and whenever the gear scaling raises
the damage further. R1 to R3 hold at tier I (`OneShotCapTests.tierOneHitsStayUnderTheCap`).
```

Then:

```bash
git add src/main/java/com/celestialascent/boss/ascension/OneShotCap.java src/main/java/com/celestialascent/test/OneShotCapTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2a: the one-shot cap's math (pre-armor cap per BossReference row)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 4: `AscensionProgress`, `AscensionSync` and `TierSelections`

**Files:**
- Create: `boss/ascension/AscensionProgress.java`, `boss/ascension/AscensionSync.java`, `boss/ascension/TierSelections.java`
- Modify: `core/Net.java` (protocol `"8"`, `AscensionSync`), `progress/ProgressEvents.java` (sync on login, respawn, dimension change), `CelestialAscent.java` (load the attachment)
- Test: `test/AscensionProgressTests.java`

Saved per player and boss: the highest tier won (spec §2). A player who has the boss in their `Progress` counts as having won tier I (the migration, done on read: an old save loads with every killed boss at tier I and needs no conversion). The tier a player may select at a boss is the one after the highest won, at most V (`unlocked`). The group rule: after a win at tier N every participant goes to `min(own + 1, N + 1)` as unlocked tiers, which in tiers won reads `won' = max(won, min(won + 1, N))`: a newcomer who helps at tier V wins tier I (and unlocks II), a player repeating a lower tier keeps what they had.

- [ ] **Step 1: Write the failing tests**

Create `test/AscensionProgressTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionSync;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.TierSelections;
import com.celestialascent.progress.Progress;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.UUID;

/** Each player's tiers (B2a spec §2): the group rule, the migration from Progress, trophies once, the saves. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionProgressTests {
    private AscensionProgressTests() {}

    static final String PROGRESS = "b2a_progress";
    static final ResourceLocation FROST = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");

    /** won' = max(won, min(won + 1, N)): the spec's min(own + 1, N + 1) on the unlocked tier. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void groupRuleTable(GameTestHelper h) {
        int[][] cases = { // {won before, tier of the win, won after}
                {0, 1, 1}, {0, 5, 1}, {1, 1, 1}, {1, 2, 2}, {2, 5, 3}, {3, 3, 3}, {3, 4, 4}, {4, 2, 4}, {4, 5, 5}, {5, 5, 5}};
        for (int[] c : cases) {
            CoreTests.eq(h, c[2], AscensionProgress.afterWin(c[0], c[1]), "won " + c[0] + ", a win at " + c[1]);
        }
        h.succeed();
    }

    /** The attachment's codec writes and reads every boss's tier and trophies. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void codecRoundTrip(GameTestHelper h) {
        ResourceLocation void_ = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
        AscensionProgress p = new AscensionProgress(Map.of(FROST, new AscensionProgress.Entry(3, 0b1100), void_, new AscensionProgress.Entry(1, 0)));
        Tag tag = AscensionProgress.CODEC.encodeStart(NbtOps.INSTANCE, p).getOrThrow();
        AscensionProgress back = AscensionProgress.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        CoreTests.eq(h, new AscensionProgress.Entry(3, 0b1100), back.entry(FROST), "frost");
        CoreTests.eq(h, new AscensionProgress.Entry(1, 0), back.entry(void_), "void");
        CoreTests.eq(h, AscensionProgress.Entry.NONE, back.entry(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sun_herald")), "none");
        h.succeed();
    }

    /** A block's selections: per player, default I, at most V, saved and loaded; tier I is not stored. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void selectionsSaveAndLoad(GameTestHelper h) {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        TierSelections s = new TierSelections();
        CoreTests.eq(h, 1, s.get(a), "default tier I");
        s.set(a, 3);
        s.set(b, 9);
        s.set(c, 2);
        s.set(c, 1);
        CoreTests.eq(h, 3, s.get(a), "a's tier");
        CoreTests.eq(h, 5, s.get(b), "at most V");
        CoreTests.eq(h, 1, s.get(c), "set back to I");
        CompoundTag tag = new CompoundTag();
        s.save(tag);
        CoreTests.eq(h, 2, tag.getList(TierSelections.KEY, Tag.TAG_COMPOUND).size(), "tier I is not stored");
        TierSelections back = new TierSelections();
        back.load(tag);
        CoreTests.eq(h, 3, back.get(a), "a after a load");
        CoreTests.eq(h, 5, back.get(b), "b after a load");
        CoreTests.eq(h, 1, back.get(c), "c after a load");
        CompoundTag empty = new CompoundTag();
        new TierSelections().save(empty);
        h.assertFalse(empty.contains(TierSelections.KEY), "no selections: no tag");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void syncPayloadRoundTrip(GameTestHelper h) {
        AscensionSync m = new AscensionSync(Map.of(FROST, 3, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "tide_titan"), 0));
        ByteBuf buf = Unpooled.buffer();
        AscensionSync.STREAM_CODEC.encode(buf, m);
        CoreTests.eq(h, m, AscensionSync.STREAM_CODEC.decode(buf), "round trip");
        CoreTests.eq(h, 0, buf.readableBytes(), "the decode reads the whole payload");
        buf.release();
        h.succeed();
    }

    /** Old saves: a kill in Progress counts as tier I won, so tier II is selectable at once; no kill: tier I only. */
    @GameTest(template = CoreTests.FLOOR, batch = PROGRESS)
    public static void aKillCountsAsTierOneWon(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        CoreTests.eq(h, 0, AscensionProgress.highest(p, FROST), "never killed");
        CoreTests.eq(h, AscensionTier.I, AscensionProgress.unlocked(p, FROST), "only tier I");
        Progress.recordKill(p, FROST);
        CoreTests.eq(h, 1, AscensionProgress.highest(p, FROST), "a kill is tier I won");
        CoreTests.eq(h, AscensionTier.II, AscensionProgress.unlocked(p, FROST), "tier II selectable");
        CoreTests.eq(h, 1, AscensionProgress.wonByBoss(p).get(FROST), "the Codex's number");
        CoreTests.eq(h, 10, AscensionProgress.wonByBoss(p).size(), "all ten bosses");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** One player's wins under the group rule, and the trophies: each tier's once, none for tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = PROGRESS)
    public static void winsAndTrophies(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        AscensionProgress.set(p, FROST, 2);
        h.assertTrue(AscensionProgress.recordWin(p, FROST, AscensionTier.V), "a win at V raises a tier II winner");
        CoreTests.eq(h, 3, AscensionProgress.highest(p, FROST), "to tier III won (one step)");
        CoreTests.eq(h, AscensionTier.IV, AscensionProgress.unlocked(p, FROST), "tier IV selectable");
        h.assertFalse(AscensionProgress.recordWin(p, FROST, AscensionTier.II), "a win at II raises nothing");
        CoreTests.eq(h, 3, AscensionProgress.highest(p, FROST), "still III");
        h.assertTrue(AscensionProgress.claimTrophy(p, FROST, AscensionTier.III), "the first tier III trophy");
        h.assertFalse(AscensionProgress.claimTrophy(p, FROST, AscensionTier.III), "never a second");
        h.assertTrue(AscensionProgress.claimTrophy(p, FROST, AscensionTier.V), "tier V's is its own");
        h.assertFalse(AscensionProgress.claimTrophy(p, FROST, AscensionTier.I), "tier I has none");
        h.assertTrue(AscensionProgress.hasTrophy(p, FROST, AscensionTier.III), "recorded");
        CoreTests.eq(h, 3, AscensionProgress.highest(p, FROST), "trophies leave the tier alone");
        AscensionProgress.set(p, FROST, 9);
        CoreTests.eq(h, 5, AscensionProgress.highest(p, FROST), "set clamps to V");
        CoreTests.eq(h, AscensionTier.V, AscensionProgress.unlocked(p, FROST), "nothing above V");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class AscensionProgress`.

- [ ] **Step 3: Implement the three classes**

Create `boss/ascension/AscensionProgress.java`:

```java
package com.celestialascent.boss.ascension;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.CAReg;
import com.celestialascent.progress.Progress;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Each player's Ascension tiers (B2a spec §2), a player attachment copied on death: per boss (its id) the highest tier
 * won and the tiers whose trophy was given. A boss's tiers open with its first kill: a player who has the boss in their
 * {@link Progress} counts as having won tier I ({@link #highest}), so old saves need no conversion.
 */
public final class AscensionProgress {
    /**
     * One boss: the highest tier won here (0: none recorded; the migration reads {@link Progress} on top) and the trophies
     * given (bit n for tier n).
     */
    public record Entry(int highest, int trophies) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("highest").forGetter(Entry::highest),
                Codec.INT.optionalFieldOf("trophies", 0).forGetter(Entry::trophies)).apply(i, Entry::new));
        public static final Entry NONE = new Entry(0, 0);
    }

    public static final Codec<AscensionProgress> CODEC = Codec.unboundedMap(ResourceLocation.CODEC, Entry.CODEC)
            .xmap(AscensionProgress::new, p -> Map.copyOf(p.entries));

    public static final Supplier<AttachmentType<AscensionProgress>> TYPE = CAReg.ATTACHMENTS.register("ascension",
            () -> AttachmentType.builder(() -> new AscensionProgress(Map.of())).serialize(CODEC).copyOnDeath().build());

    private final Map<ResourceLocation, Entry> entries;

    public AscensionProgress(Map<ResourceLocation, Entry> entries) {
        this.entries = new HashMap<>(entries);
    }

    public static AscensionProgress get(Player p) {
        return p.getData(TYPE);
    }

    /** This boss's entry as stored ({@link Entry#NONE} for none). */
    public Entry entry(ResourceLocation boss) {
        return entries.getOrDefault(boss, Entry.NONE);
    }

    /** The highest tier this player has won at that boss (0 to 5): the stored one, at least 1 with a kill in Progress. */
    public static int highest(Player p, ResourceLocation boss) {
        int own = Math.max(0, Math.min(AscensionTier.MAX, get(p).entry(boss).highest()));
        return Math.max(own, Progress.has(p, boss) ? 1 : 0);
    }

    /** The highest tier this player may select at that boss: the one after the highest won, at most V (never killed: I). */
    public static AscensionTier unlocked(Player p, ResourceLocation boss) {
        return AscensionTier.of(highest(p, boss) + 1);
    }

    /**
     * The group rule (spec §2): after a win at tier {@code tier}, a participant who had won {@code won} has won
     * {@code max(won, min(won + 1, tier))}; in unlocked tiers that is the spec's {@code min(own + 1, N + 1)}, never lower.
     */
    public static int afterWin(int won, int tier) {
        return Math.max(won, Math.min(won + 1, tier));
    }

    /**
     * Records a win at {@code tier} for one participant under the group rule ({@link #afterWin}, from {@link #highest}),
     * and sends the Codex its new number. Returns whether the highest tier won rose.
     */
    public static boolean recordWin(ServerPlayer p, ResourceLocation boss, AscensionTier tier) {
        int before = highest(p, boss), after = afterWin(before, tier.number);
        AscensionProgress progress = get(p);
        Entry e = progress.entry(boss);
        if (after > e.highest()) {
            progress.entries.put(boss, new Entry(after, e.trophies()));
            p.setData(TYPE, progress); // marks the attachment for saving
            sync(p);
        }
        return after > before;
    }

    /** Marks the trophy of that boss and tier as given: true the first time (never for tier I), false after. */
    public static boolean claimTrophy(ServerPlayer p, ResourceLocation boss, AscensionTier tier) {
        if (!tier.hasTrophy()) return false;
        AscensionProgress progress = get(p);
        Entry e = progress.entry(boss);
        int bit = 1 << tier.number;
        if ((e.trophies() & bit) != 0) return false;
        progress.entries.put(boss, new Entry(e.highest(), e.trophies() | bit));
        p.setData(TYPE, progress);
        return true;
    }

    /** Whether that boss's trophy of that tier was given to this player. */
    public static boolean hasTrophy(Player p, ResourceLocation boss, AscensionTier tier) {
        return (get(p).entry(boss).trophies() & (1 << tier.number)) != 0;
    }

    /** Sets the highest tier won at a boss (0 to 5), trophies kept: GameTests, the showcase, an operator's fix. */
    public static void set(ServerPlayer p, ResourceLocation boss, int highest) {
        AscensionProgress progress = get(p);
        Entry e = progress.entry(boss);
        progress.entries.put(boss, new Entry(Math.max(0, Math.min(AscensionTier.MAX, highest)), e.trophies()));
        p.setData(TYPE, progress);
        sync(p);
    }

    /** The highest tier won at each of the ten bosses, in ladder order (the Codex's front page). */
    public static Map<ResourceLocation, Integer> wonByBoss(Player p) {
        Map<ResourceLocation, Integer> out = new LinkedHashMap<>();
        for (String id : BossReference.BOSSES) {
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id);
            out.put(rl, highest(p, rl));
        }
        return out;
    }

    /** Sends the player's tiers to its client; nothing for mock players and clients without the mod. */
    public static void sync(ServerPlayer p) {
        if (p.connection == null || !p.connection.hasChannel(AscensionSync.TYPE)) return;
        PacketDistributor.sendToPlayer(p, new AscensionSync(wonByBoss(p)));
    }
}
```

Create `boss/ascension/AscensionSync.java`:

```java
package com.celestialascent.boss.ascension;

import com.celestialascent.CelestialAscent;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

/** Server to client: the highest tier the player has won at each boss (the Codex's front page). */
public record AscensionSync(Map<ResourceLocation, Integer> won) implements CustomPacketPayload {
    public static final Type<AscensionSync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ascension_sync"));
    public static final StreamCodec<ByteBuf, AscensionSync> STREAM_CODEC = ByteBufCodecs.<ByteBuf, ResourceLocation, Integer, Map<ResourceLocation, Integer>>map(
            HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.VAR_INT).map(AscensionSync::new, AscensionSync::won);

    /** The client's copy, read by the Codex. */
    public static volatile Map<ResourceLocation, Integer> clientWon = Map.of();

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(AscensionSync msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> clientWon = Map.copyOf(msg.won()));
    }
}
```

Create `boss/ascension/TierSelections.java`:

```java
package com.celestialascent.boss.ascension;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The tier each player has selected at one summoning block (B2a spec §2), saved with the block ({@link #KEY}). The
 * default is tier I, which is not stored. What a player may summon is clamped to what they have unlocked when they
 * summon ({@link AscensionAltar#selected}), so a selection never outlives a lost tier.
 */
public final class TierSelections {
    /** The block entity's NBT key. */
    public static final String KEY = "AscensionTiers";

    private final Map<UUID, Integer> chosen = new HashMap<>();

    /** This player's selection (1 to 5; 1 for none). */
    public int get(UUID player) {
        return chosen.getOrDefault(player, 1);
    }

    /** Selects a tier for a player (clamped to V; I or less clears it). */
    public void set(UUID player, int tier) {
        if (tier <= 1) chosen.remove(player);
        else chosen.put(player, Math.min(tier, AscensionTier.MAX));
    }

    public void save(CompoundTag tag) {
        if (chosen.isEmpty()) return;
        ListTag list = new ListTag();
        chosen.forEach((id, t) -> {
            CompoundTag e = new CompoundTag();
            e.putUUID("Player", id);
            e.putInt("Tier", t);
            list.add(e);
        });
        tag.put(KEY, list);
    }

    public void load(CompoundTag tag) {
        chosen.clear();
        for (Tag t : tag.getList(KEY, Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            if (e.hasUUID("Player")) set(e.getUUID("Player"), e.getInt("Tier"));
        }
    }
}
```

The javadoc of `TierSelections` names `AscensionAltar#selected`, which Task 17 creates: until then write it as `{@code AscensionAltar.selected}` so the javadoc build has no broken link, and Task 17 may turn it into a link.

- [ ] **Step 4: Register the attachment and the payload**

In `CelestialAscent.java`, after `Progress.TYPE.getClass();` add:

```java
        com.celestialascent.boss.ascension.AscensionProgress.TYPE.getClass();
```

In `core/Net.java`, extend the comment's last sentence and the version:

```java
        // the ruins), so neither branch's 5 connects to the merged build. 7: BossStagePayload's flags byte and finale (B1).
        // 8: B2a, the Ascension tiers: AscensionSync, and the tier and rage of BossStagePayload and BossScenePayload.
        PayloadRegistrar r = e.registrar("8");
```

and after the `ProgressSync` registration add:

```java
        r.playToClient(com.celestialascent.boss.ascension.AscensionSync.TYPE, com.celestialascent.boss.ascension.AscensionSync.STREAM_CODEC,
                com.celestialascent.boss.ascension.AscensionSync::handle);
```

In `progress/ProgressEvents.java`, after each `Progress.sync(sp);` (login and respawn) add `com.celestialascent.boss.ascension.AscensionProgress.sync(sp);`, and change `onDimension` to:

```java
    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) {
            Progress.sync(sp);
            com.celestialascent.boss.ascension.AscensionProgress.sync(sp);
        }
    }
```

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_(pure|progress):'`
Expected: `All 15 required tests passed :)` (9 + 4 pure, 2 in `b2a_progress`).

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1411 required tests passed :)`.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/boss/ascension/AscensionProgress.java src/main/java/com/celestialascent/boss/ascension/AscensionSync.java src/main/java/com/celestialascent/boss/ascension/TierSelections.java src/main/java/com/celestialascent/core/Net.java src/main/java/com/celestialascent/progress/ProgressEvents.java src/main/java/com/celestialascent/CelestialAscent.java src/main/java/com/celestialascent/test/AscensionProgressTests.java
git commit -F - <<'EOF'
B2a: AscensionProgress (attachment, migration from Progress, group rule, trophies), its sync, and TierSelections

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 2: the boss

### Task 5: The tier on the boss (B1's resolver, the save, `setAscensionTier`)

**Files:**
- Modify: `boss/CelestialBoss.java` (import, two fields, `tuning()`, `retune`, `updateScaling`, three new methods, the NBT methods)
- Test: `test/AscensionWiringTests.java`

The tier layers on top of B1's resolver (spec §1, "Layering"): `tuning()` returns the config's (or the retune's) values with the active tier applied (`AscensionTier.apply`), so `updateScaling` (health), `damageFactor()` (every damage path: strike, minions, bullets, sun fire, tridents, wraiths), `healBase()` and the gear score's typical hit all see it, and nothing else changes: the pace, the gear scaling's strength, the safety net (`minFightShare`) and the health per player stay B1's. Loot shares are shares of max health, so a tier changes no one's share.

- [ ] **Step 1: Write the failing tests**

Create `test/AscensionWiringTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.core.ModConfig;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** The tier on the boss (B2a spec §1, "Layering"; §4 "Saves"): health, damage, the save, what stays B1's. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionWiringTests {
    private AscensionWiringTests() {}

    static final String TIER = "b2a_tier";
    static final String CONFIG = "b2a_config_boss";

    /** B1's tuning without the gear scaling, the safety net and the health per player: the tier alone moves the numbers. */
    static BossTuning plain() {
        return BossTuning.DEFAULT.withGearScaling(0).withMinFightShare(0).withPerPlayer(0);
    }

    /** Each tier multiplies the boss's health and its damage factor; a tier change keeps its health fraction. */
    @GameTest(template = CoreTests.FLOOR, batch = TIER)
    public static void tierScalesHealthAndDamage(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.retune(plain());
        for (AscensionTier t : AscensionTier.values()) {
            boss.setAscensionTier(t);
            CoreTests.eq(h, t, boss.ascensionTier(), "set");
            CoreTests.eq(h, t, boss.activeTier(), "active");
            DifficultyWiringTests.near(h, boss.baseMaxHealth() * t.health(), boss.effectiveMaxHealth(), 0.05, t + " health");
            DifficultyWiringTests.near(h, t.damage(), boss.damageFactor(), 1e-9, t + " damage factor");
        }
        boss.setHealth(boss.getMaxHealth() / 2);
        boss.setAscensionTier(AscensionTier.II);
        DifficultyWiringTests.near(h, 0.5, boss.getHealth() / boss.getMaxHealth(), 1e-3, "a tier change keeps the fraction");
        boss.discard();
        h.succeed();
    }

    /** The boss saves its tier; a save without one (1.1.0, B1) loads at tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = TIER)
    public static void tierSurvivesASave(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.setAscensionTier(AscensionTier.IV);
        CompoundTag tag = boss.saveWithoutId(new CompoundTag());
        CoreTests.eq(h, 4, tag.getInt("AscensionTier"), "saved");
        FrostTitan back = Titans.FROST_TITAN.get().create(h.getLevel());
        back.load(tag);
        CoreTests.eq(h, AscensionTier.IV, back.ascensionTier(), "loaded");
        CompoundTag old = tag.copy();
        old.remove("AscensionTier");
        FrostTitan before = Titans.FROST_TITAN.get().create(h.getLevel());
        before.load(old);
        CoreTests.eq(h, AscensionTier.I, before.ascensionTier(), "an old save is tier I");
        FrostTitan plainOne = DifficultyWiringTests.frost(h);
        h.assertFalse(plainOne.saveWithoutId(new CompoundTag()).contains("AscensionTier"), "tier I writes nothing");
        boss.discard();
        plainOne.discard();
        h.succeed();
    }

    /** The heal base keeps the tier's health; the safety net's length and the loot share are untouched by it. */
    @GameTest(template = CoreTests.FLOOR, batch = TIER)
    public static void tierKeepsHealBaseNetAndLootShare(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.retune(BossTuning.DEFAULT.withGearScaling(0).withPerPlayer(0));
        int net = boss.minFightTicks();
        h.assertTrue(net > 0, "Standard has a safety net");
        boss.setAscensionTier(AscensionTier.V);
        DifficultyWiringTests.near(h, boss.baseMaxHealth() * AscensionTier.V.health(), boss.healBase(), 0.05,
                "the heal base counts the tier's health (as it counts the preset's)");
        CoreTests.eq(h, net, boss.minFightTicks(), "the minimum fight length is the same at every tier");
        UUID player = UUID.randomUUID();
        boss.creditDamage(player, boss.getMaxHealth() * 0.1f);
        DifficultyWiringTests.near(h, 0.1, boss.lootShare(player), 1e-6, "a share of max health at its tier");
        boss.discard();
        h.succeed();
    }

    /** The config's tier values reach the boss at its next scaling; tiers switched off fight at tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG)
    public static void configTierReachesTheBoss(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        try {
            boss.retune(plain());
            boss.setAscensionTier(AscensionTier.III);
            ModConfig.ASCENSION_HEALTH.set(List.of(1.5, 2.0, 2.5, 3.0));
            boss.rescaleNow();
            DifficultyWiringTests.near(h, boss.baseMaxHealth() * 2.0, boss.effectiveMaxHealth(), 0.05, "III's health from the config");
            ModConfig.ASCENSION_ENABLED.set(false);
            boss.rescaleNow();
            CoreTests.eq(h, AscensionTier.III, boss.ascensionTier(), "its tier is kept");
            CoreTests.eq(h, AscensionTier.I, boss.activeTier(), "but it fights at tier I");
            DifficultyWiringTests.near(h, boss.baseMaxHealth(), boss.effectiveMaxHealth(), 0.05, "tier I's health");
        } finally {
            restoreConfig(h.getLevel());
            boss.discard();
        }
        h.succeed();
    }

    @AfterBatch(batch = CONFIG)
    public static void restoreConfig(ServerLevel level) {
        ModConfig.ASCENSION_ENABLED.set(true);
        ModConfig.ASCENSION_HEALTH.set(AscensionTier.DEFAULT_HEALTH);
        ModConfig.ASCENSION_DAMAGE.set(AscensionTier.DEFAULT_DAMAGE);
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method setAscensionTier(AscensionTier)`.

- [ ] **Step 3: Implement the tier on the boss**

In `boss/CelestialBoss.java`:

Add `import com.celestialascent.boss.ascension.AscensionTier;` to the imports.

After the field `private BossTuning tuningOverride;` (~275) add:

```java
    /**
     * Its Ascension tier (B2a spec §1), set by its summoning block before it joins the level ({@link #setAscensionTier});
     * I for one that came any other way. Saved ("AscensionTier").
     */
    private AscensionTier ascensionTier = AscensionTier.I;
    /** What {@link #tuning()} returns: the config's or the retune's values at the active tier, made again after a change. */
    private BossTuning tiered;
```

Replace the method `tuning()` (~2464, with its javadoc) with:

```java
    /**
     * The boss's difficulty values (B1 spec §1) at its Ascension tier (B2a spec §1): a {@link #retune} if one is set, else
     * the config's for this boss type, read again on every scaling update, so a changed config takes effect within
     * {@link #SCALING_EVERY} ticks; then the active tier multiplies their health and damage ({@link AscensionTier#apply},
     * {@link #activeTier()}), so the health scaling, {@link #damageFactor()} and every damage path see it.
     * <p>
     * Server side only. The config (COMMON) is not synced: a client would read its own file, so on a client this is
     * {@link BossTuning#DEFAULT}, never the client's config, and nothing a player sees may depend on it (what players see
     * of the scaling comes from the server: the health attribute, the boss bar).
     */
    public BossTuning tuning() {
        if (tuningOverride == null && level().isClientSide) return BossTuning.DEFAULT;
        if (tiered == null) {
            if (tuningOverride == null && tuning == null) tuning = configTuning();
            tiered = activeTier().apply(tuningOverride != null ? tuningOverride : tuning);
        }
        return tiered;
    }
```

In `retune`, replace `tuningOverride = t;` with:

```java
        tuningOverride = t;
        tiered = null;
```

In `updateScaling`, replace

```java
        if (tuningOverride == null) tuning = configTuning();
        BossTuning t = tuning();
```

with

```java
        if (tuningOverride == null) tuning = configTuning();
        tiered = null; // the tier's values (the config's lists, its switch) are read again too
        BossTuning t = tuning();
```

After the method `barName()` (~2608) add:

```java
    // ---- Ascension tiers (B2a: boss/ascension) ----

    /** Its Ascension tier as set ({@link #setAscensionTier}): I unless a summoning block chose another. */
    public AscensionTier ascensionTier() {
        return ascensionTier;
    }

    /** The tier that acts: its own while tiers are on ({@code ascension.enabled}), else I. Read where a tier acts. */
    public AscensionTier activeTier() {
        return AscensionTier.enabled() ? ascensionTier : AscensionTier.I;
    }

    /**
     * Sets its tier: a summoning block, before the boss joins the level; GameTests; the bench. Its health and damage follow
     * at once (a boss that has scaled rescales, keeping its health fraction), its bar's name and state too.
     */
    public void setAscensionTier(AscensionTier t) {
        ascensionTier = t == null ? AscensionTier.I : t;
        tiered = null;
        if (level().isClientSide) return;
        if (scaledOnce) updateScaling();
        refreshBarName();
        syncBar();
    }
```

In `addAdditionalSaveData`, after `if (diesWithParent) tag.putBoolean("DiesWithParent", true);` add:

```java
        if (ascensionTier != AscensionTier.I) tag.putInt("AscensionTier", ascensionTier.number);
```

In `readAdditionalSaveData`, right before its last line `refreshBarName();` add:

```java
        ascensionTier = AscensionTier.of(tag.getInt("AscensionTier")); // none (1.1.0, B1, a plain /summon): tier I
        tiered = null;
```

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_(tier|config_boss):'`
Expected: `All 4 required tests passed :)`.

- [ ] **Step 5: Check the mutation**

Temporarily change `tiered = activeTier().apply(...)` to `tiered = (tuningOverride != null ? tuningOverride : tuning);` and run the same command: `tierScalesHealthAndDamage` and `configTierReachesTheBoss` must FAIL (health and damage stay x1). Put the line back.

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1415 required tests passed :)`. Every B1 test runs at tier I, where `apply` returns B1's tuning itself.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/test/AscensionWiringTests.java
git commit -F - <<'EOF'
B2a: the tier on the boss: saved, applied on top of B1's resolver (health, damage, every damage path)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 6: The one-shot cap on every boss hit

**Files:**
- Modify: `boss/ascension/OneShotCap.java` (the listener and the source's boss)
- Test: `test/OneShotCapTests.java` (the boss part)

The cap applies to every hit that goes through a boss's damage path (spec §1): the boss's own (`strike`, `strikeHazard`, `hitTarget`, `hitArea`: all `strike(e, dmg, hazard)`, source entity the boss), its minions' (`BossMinion.doHurtTarget`, `BossMinion.hitTarget`: source entity the minion, its boss known or its `bossType`), its projectiles (the Colossus's bullets `mobProjectile(bullet, colossus)`, the Tide Titan's tridents: source entity the owner), its hazards (`BossHazardDamage.of(boss)`, the Herald's `SunFireDamage.of(herald)`: source entity the boss) and the Sovereign's wraiths (`mobAttack(wraith)`, a `VoidWraith` that `fightsForBoss`). One listener on the victim covers all of them: `LivingIncomingDamageEvent` fires in `LivingEntity.hurt` after `Player.hurt` scaled the hit by the world's difficulty and before armor, so the cap compares like with like. It runs at priority LOW: after the normal-priority listeners that cut a hit (Steadfast, armor abilities), before the AttackSurvey's recorder (LOWEST), which therefore records capped hits (Task 21). Damage with no boss behind it (wither, freezing, a fall after a throw, a vanilla add like a drowned) is not a boss hit and passes. A minion with no boss and no type (a ruin's guardian) has no row and passes.

The test is each boss's hardest single hit (the survey's largest, `BALANCE.md` "Attack survey") at tier V under Finale with the gear scaling at its top (x2.5): base hit x 1.5 x 2.5 x 2 = x7.5, more than kills a player in the reference gear without the cap (the Sentinel's 12 the closest: 20.7 after its armor).

| Boss | Hardest hit | Constant | Kind |
|---|---|---|---|
| Frost Titan | slam 14 | literal in `FrostTitan.slamHit` call | blow |
| Tide Titan | tsunami 12 | literal in `TideTitan` (`strike(e, 12)`) | blow |
| Storm Titan | lightning_call 15 | `StormTitan.LIGHTNING_DAMAGE` | hazard |
| Magma Titan | eruption 16 | `MagmaTitan.ERUPTION_DAMAGE` | blow |
| Sentinel Construct | charge 12 | `SentinelConstruct.CHARGE_DAMAGE` | blow |
| Ender Colossus | gravity_well 20 | `EnderColossus.WELL_DAMAGE` | hazard |
| Astral Seraph | dive 18 | `AstralSeraph.DIVE_DAMAGE` | blow |
| Nebula Leviathan | devour 24 | `NebulaLeviathan.DEVOUR_DAMAGE` | blow |
| Sun Herald | supernova 30 | `SunHerald.NOVA_DAMAGE` | hazard |
| Void Sovereign | void_cleave 26 | `VoidSovereign.CLEAVE_DAMAGE` | blow |

- [ ] **Step 1: Write the failing tests**

Add to `test/OneShotCapTests.java` the imports

```java
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.GearScaling;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.NebulaLeviathan;
import com.celestialascent.stars.Stars;
import com.celestialascent.stars.SunHerald;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.StormTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.phys.Vec3;
```

and these members:

```java
    static final String CAP = "b2a_cap";
    static final String CAP_HARD = "b2a_cap_hard";
    private static final Vec3 VICTIM = new Vec3(8.5, 2, 4.5);

    /** Tier V's worst case: Finale with the gear scaling's top damage (x2.5), no safety net: x7.5 with the tier's x2. */
    static BossTuning worst() {
        return BossTuning.forPreset(Preset.FINALE).withGearScaling(0).withMinFightShare(0)
                .withDamage(Preset.FINALE.damage * GearScaling.MAX_DAMAGE);
    }

    /** A boss without AI at tier V under {@code tuning}, and a victim in its reference gear at full health. */
    private static <T extends CelestialBoss> void fight(GameTestHelper h, EntityType<T> type, BossTuning tuning,
                                                        java.util.function.BiConsumer<T, ServerPlayer> hit, String what) {
        T boss = h.spawn(type, DifficultyWiringTests.AT);
        boss.setNoAi(true);
        boss.skipIntro();
        boss.retune(tuning);
        boss.setAscensionTier(AscensionTier.V);
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        BossReference.Row row = BossReference.row(boss.bossId().getPath());
        BenchGear.equip(victim, row);
        DifficultyWiringTests.whenHurtable(h, victim, () -> {
            float before = victim.getHealth(), taken;
            try {
                hit.accept(boss, victim);
                taken = before - victim.getHealth();
            } finally {
                for (BossMinion m : boss.minions()) m.discard();
                CoreTests.cleanUp(h, boss, victim);
            }
            DifficultyWiringTests.near(h, 20, before, 1e-3, what + ": the victim was whole");
            if (Math.abs(taken - OneShotCap.limit(row)) > 0.05) {
                h.fail(what + ": took " + taken + " after the reference armor, the cap allows " + OneShotCap.limit(row));
            }
            h.succeed();
        });
    }

    /** The boss's hardest hit at tier V, worst case: well above its cap before it, exactly 16 taken after the armor. */
    private static <T extends CelestialBoss> void hardest(GameTestHelper h, EntityType<T> type, float base, boolean hazard) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, type, worst(), (boss, victim) -> {
            double dealt = base * boss.damageFactor();
            h.assertTrue(dealt > OneShotCap.capOf(BossReference.row(boss.bossId().getPath())), "the hit " + dealt + " is above the cap");
            boss.strike(victim, base, hazard);
        }, boss(type));
    }

    private static String boss(EntityType<?> type) {
        return EntityType.getKey(type).getPath();
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void frostSlamIsCapped(GameTestHelper h) {
        hardest(h, Titans.FROST_TITAN.get(), 14, false);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void tideTsunamiIsCapped(GameTestHelper h) {
        hardest(h, Titans.TIDE_TITAN.get(), 12, false);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void stormLightningIsCapped(GameTestHelper h) {
        hardest(h, Titans.STORM_TITAN.get(), StormTitan.LIGHTNING_DAMAGE, true);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void magmaEruptionIsCapped(GameTestHelper h) {
        hardest(h, Titans.MAGMA_TITAN.get(), MagmaTitan.ERUPTION_DAMAGE, false);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void sentinelChargeIsCapped(GameTestHelper h) {
        hardest(h, Empire.SENTINEL.get(), SentinelConstruct.CHARGE_DAMAGE, false);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void colossusWellIsCapped(GameTestHelper h) {
        hardest(h, Empire.COLOSSUS.get(), EnderColossus.WELL_DAMAGE, true);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void seraphDiveIsCapped(GameTestHelper h) {
        hardest(h, Stars.SERAPH.get(), AstralSeraph.DIVE_DAMAGE, false);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void leviathanDevourIsCapped(GameTestHelper h) {
        hardest(h, Stars.LEVIATHAN.get(), NebulaLeviathan.DEVOUR_DAMAGE, false);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void heraldSupernovaIsCapped(GameTestHelper h) {
        hardest(h, Stars.HERALD.get(), SunHerald.NOVA_DAMAGE, true);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void sovereignCleaveIsCapped(GameTestHelper h) {
        hardest(h, Abyss.VOID_SOVEREIGN.get(), VoidSovereign.CLEAVE_DAMAGE, false);
    }

    /** A helper's damage factor far above anything real, so even a small hit (a bullet's 4, sun fire's 2) passes the cap. */
    private static BossTuning huge() {
        return worst().withDamage(50);
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void minionHitIsCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, Titans.FROST_TITAN.get(), huge(), (boss, victim) -> {
            h.assertTrue(boss.summonMinions(1) == 1, "a minion appears");
            boss.minions().get(0).hitTarget(victim, 5);
        }, "a minion's hit");
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void colossusBulletIsCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, Empire.COLOSSUS.get(), huge(), (boss, victim) -> {
            ShulkerBullet bullet = EntityType.SHULKER_BULLET.create(h.getLevel());
            bullet.moveTo(victim.getX(), victim.getY() + 1, victim.getZ());
            h.getLevel().addFreshEntity(bullet);
            boss.bulletHit(bullet, victim);
        }, "a bullet");
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void heraldSunFireIsCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, Stars.HERALD.get(), huge(), (boss, victim) -> boss.burn(victim), "sun fire");
    }

    @GameTest(template = CoreTests.FLOOR, batch = CAP, timeoutTicks = 200)
    public static void wraithHitIsCapped(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        fight(h, Abyss.VOID_SOVEREIGN.get(), huge(), (boss, victim) -> {
            VoidWraith w = Abyss.VOID_WRAITH.get().create(h.getLevel());
            w.moveTo(victim.getX() + 1, victim.getY(), victim.getZ());
            w.setNoAi(true);
            h.getLevel().addFreshEntity(w);
            w.setSovereign(boss);
            w.doHurtTarget(victim);
            w.discard();
        }, "a Sovereign's wraith");
    }

    /** On Hard the hit grows x1.5 before the cap, which still holds it to 16 after the armor (its own batch: the difficulty). */
    @GameTest(template = CoreTests.FLOOR, batch = CAP_HARD, timeoutTicks = 200)
    public static void capHoldsOnHard(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.HARD, true);
        fight(h, Abyss.VOID_SOVEREIGN.get(), worst(), (boss, victim) -> {
            try {
                boss.strike(victim, VoidSovereign.CLEAVE_DAMAGE, false);
            } finally {
                h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
            }
        }, "a cleave on Hard");
    }

    @AfterBatch(batch = CAP_HARD)
    public static void normalAgain(ServerLevel level) {
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_cap(_hard)?:'`
Expected: FAIL. With no cap the victims die (`took 20.0 after the reference armor, the cap allows 16.0`) in all 15 tests.

- [ ] **Step 3: Implement the listener**

In `boss/ascension/OneShotCap.java` add the imports

```java
import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jetbrains.annotations.Nullable;
```

annotate the class with `@EventBusSubscriber(modid = CelestialAscent.MODID)` and add:

```java
    /**
     * Caps a boss's hit on its victim (any living victim: a player's pet is spared a one-shot too) before armor, after the
     * world's difficulty: at priority LOW, after the listeners that cut a hit, before the attack survey's recorder.
     * Server side.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void cap(LivingIncomingDamageEvent e) {
        if (e.getEntity().level().isClientSide()) return;
        BossReference.Row row = rowOf(e.getSource());
        if (row == null) return;
        float cap = (float) capOf(row);
        if (e.getAmount() > cap) e.setAmount(cap);
    }

    /**
     * The reference row of the boss a hit belongs to, or null for a hit of no boss: the source's entity (a projectile's
     * owner, a hazard's boss) is a boss, a minion (its boss, or while that is not loaded its boss's type), or a
     * Sovereign's wraith.
     */
    public static @Nullable BossReference.Row rowOf(DamageSource src) {
        String path = bossPath(src.getEntity());
        return path == null ? null : BossReference.row(path);
    }

    private static @Nullable String bossPath(@Nullable Entity by) {
        if (by instanceof CelestialBoss b) return b.bossId().getPath();
        if (by instanceof BossMinion m) {
            CelestialBoss b = m.boss();
            return b != null ? b.bossId().getPath() : m.bossType();
        }
        if (by instanceof VoidWraith w && w.fightsForBoss()) return Abyss.VOID_SOVEREIGN.getId().getPath();
        return null;
    }
```

Update the class javadoc's last sentence to: "The listener ({@link #cap}) applies it on the victim's side, so every path is covered by the one place."

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_cap(_hard)?:'`
Expected: `All 15 required tests passed :)`.

- [ ] **Step 5: Check the mutation**

Comment out `if (e.getAmount() > cap) e.setAmount(cap);` and run the command again: all 15 must FAIL. Put it back.

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1430 required tests passed :)`. B1's `DamageRoutingTests` (tier I, x2, no armor) stay: their hits are far below every cap.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/boss/ascension/OneShotCap.java src/main/java/com/celestialascent/test/OneShotCapTests.java
git commit -F - <<'EOF'
B2a: the one-shot cap on every boss hit (boss, minions, projectiles, hazards, wraiths), one victim-side listener

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 7: Tier III, earlier moves

**Files:**
- Modify: `boss/CelestialBoss.java` (`attackPhase`, both `canStart`, `finishCombo` with `comboPace` and `stageGated`), `boss/BossAi.java` (`antiAirAttack`)
- Test: `test/EarlierMovesTests.java`

**The mechanism.** Attacks are gated by stage through `BossAttack.phase(min)` / `phases(min, max)` (`allowedIn`, `usable`: `boss/BossAttack.java:80`, `:305`) and combos through `BossCombo.phase(min)` plus each link's window (`BossCombo.usable`, `:129`). The boss picks from what `canStart(a, target)` and `canStart(c, target)` allow (`CelestialBoss.java:1110`, `:1119`, both pass `phase()`), and so do the AI's rules (`BossAi.checkRanged` and `antiAirAttack` through `canStart`; `antiAirAttack` also checks `a.allowedIn(boss.phase())` itself, `BossAi.java:306`). So one method, `attackPhase()` (the stage the lists come from: from tier III on the next one, never past the last), passed instead of `phase()` in those three places gives the spec's rule exactly: in stage n the boss draws from the lists it would have in stage n + 1, an attack that ends with stage n (`phases(0, 1)`, a base its stage-3 variant replaces) is dropped with them, and the last stage is unchanged. Only the lists change: an attack's own behaviour, the stage's auras and ambient hazards, the stage-change minions and arena changes, and the global gap after an attack (12 or 6 ticks by stage) all follow the real stage.

**Each boss's case** (from each `registerAttacks` at `72a74324`; every boss is gated by stage, so the spec's fallback, a combo cooldown x0.8 for a boss without stage gating, applies to none of the ten: it is implemented for future bosses and tested on the test boss):

| Boss | Gained in stage 1 (index 0) at tier III | Gained in stage 2 (index 1) at tier III | Notes |
|---|---|---|---|
| Frost Titan | blizzard, glacier_wall, avalanche | slam_triple (replaces slam: `slam` is `phases(0,1)`), absolute_zero (ultimate), shatter, combo glacial_shatter | `tripleSlam`'s last wave leaves frost spikes only in its real stage 3 (`phase() >= 2`); shatter still needs frost (`hasFrost`) |
| Tide Titan | water_jet, bubble_prison, rising_tide, combo riptide_rush | tsunami (ultimate), undertow | rising_tide's height and trident_throw's count follow the real stage; `rising_tide` waits while a tide stands |
| Storm Titan | storm_dash (gap closer: the ranged rule then dashes instead of raising the ward in stage 1), chain_lightning, static_field, combo storm_surge | tempest (ultimate), eye_of_storm | sky strikes, rods and rain stay from the real stage 2 (`auraTick`, `onPhaseChange`) |
| Magma Titan | lava_pool, obsidian_shell (floored), lava_geysers, combo magma_surge | cataclysm (ultimate), molten_rain | the heat aura, cracks, streams and enrage follow the real stage |
| Sentinel Construct | charge (gap closer), shield_drones (floored), combo siege_protocol | overload (ultimate), self_repair (floored) | pylons from the real stage 2; a minor-boss guard still raises no drones (`!minorBoss()`) |
| Ender Colossus | shulker_barrage, healing_crystals (floored), inversion, combo rift_ambush | gravity_well (ultimate), rift_storm | pillars and guards from the real stage changes |
| Astral Seraph | radiant_nova, feather_storm, crystal_wardens, combo falling_light | crystal_choir (ultimate, floored), judgement_beam | its pillars rise at the real stage 2 |
| Nebula Leviathan | star_rain, burrow_dive (gap closer; its hiding answer burrows in stage 1 too, `onTargetHidden` through `canStart`), starspawn, combo constrict | devour (ultimate), gravity_tide | the rim and rifts at the real stage 3 |
| Sun Herald | eclipse, sunspear_volley, solar_wind, combo high_noon | supernova (ultimate), heliacal_rise (gap closer: the ranged rule has it in stage 2) | the kindling (`auraTick`) by the real stage |
| Void Sovereign | wraith_call, collapse, void_chains, combo shadow_rend | unmaking (ultimate), abyssal_throne | wraith_call's count `2 + phase()` and the darkness aura follow the real stage |

- [ ] **Step 1: Write the failing tests**

Create `test/EarlierMovesTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAi;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.effects.GroundedEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** Tier III's earlier moves (B2a spec §1): the next stage's attack and combo lists one stage early, the last stage kept. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EarlierMovesTests {
    private EarlierMovesTests() {}

    static final String MOVES = "b2a_moves";
    static final String MOVES_AI = "b2a_moves_ai";

    /** One attack of each boss's stage 2 (index 1) without a check its test player would fail, and in reach at 7 blocks. */
    static final Map<String, String> NEXT_STAGE = Map.of("frost_titan", "blizzard", "tide_titan", "water_jet",
            "storm_titan", "chain_lightning", "magma_titan", "lava_pool", "sentinel_construct", "charge",
            "ender_colossus", "shulker_barrage", "astral_seraph", "radiant_nova", "nebula_leviathan", "star_rain",
            "sun_herald", "eclipse", "void_sovereign", "collapse");

    static EntityType<?> type(String boss) {
        return BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss));
    }

    /** A boss made (not added to the level) in a stage at a tier, as a save would load it. */
    static CelestialBoss loaded(GameTestHelper h, EntityType<?> type, int stage, AscensionTier tier) {
        CelestialBoss b = (CelestialBoss) type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", stage);
        tag.putBoolean("IntroDone", true);
        tag.putInt("AscensionTier", tier.number);
        b.load(tag);
        return b;
    }

    /** Every boss, every stage, every tier: from III on the next stage's lists, never past the last. */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES)
    public static void attackPhaseOfEveryBoss(GameTestHelper h) {
        for (String boss : BossReference.BOSSES) {
            for (int stage = 0; stage <= 2; stage++) {
                for (AscensionTier t : AscensionTier.values()) {
                    CelestialBoss b = loaded(h, type(boss), stage, t);
                    int want = t.number >= 3 ? Math.min(stage + 1, 2) : stage;
                    CoreTests.eq(h, want, b.attackPhase(), boss + " stage " + stage + " tier " + t);
                    CoreTests.eq(h, stage, b.phase(), boss + " keeps its own stage");
                }
            }
        }
        h.succeed();
    }

    /** Each boss in its first stage can pick one of its second stage's attacks at tier III, not at tier II. */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void everyBossDrawsItsNextStageAtTierThree(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 6.5));
        for (String boss : BossReference.BOSSES) {
            CelestialBoss b = AttackSurvey.spawnInStage(h, type(boss), 0);
            b.setNoAi(true);
            BossAttack a = b.attack(NEXT_STAGE.get(boss));
            h.assertTrue(a != null && a.minPhase() == 1, boss + ": " + NEXT_STAGE.get(boss) + " is a stage-2 attack");
            b.setAscensionTier(AscensionTier.II);
            h.assertFalse(b.canStart(a, p), boss + ": not at tier II in stage 1");
            b.setAscensionTier(AscensionTier.III);
            h.assertTrue(b.canStart(a, p), boss + ": at tier III in stage 1 (distance " + b.distanceTo(p) + ")");
            b.discard();
        }
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** A test boss whose phase is loaded, at a spot on the floor, with a player 2 blocks off (its swipe reaches 3). */
    private static TestBoss testBoss(GameTestHelper h, int stage) {
        TestBoss boss = new TestBoss(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", stage);
        tag.putBoolean("IntroDone", true);
        boss.load(tag);
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(8, 1, 10)));
        boss.moveTo(at.x, at.y, at.z, 180, 0);
        boss.setNoAi(true);
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    /** The lists of the next stage, exactly: a later attack comes, one that ends with this stage goes, combos follow. */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void stageListsWithTheirLimitsAndCombos(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        for (int stage = 0; stage <= 2; stage++) {
            TestBoss boss = testBoss(h, stage);
            BossAttack early = BossAttack.of("tier_early").phase(1).range(0, 10).windup(2).active(2).noAnimation();
            BossAttack baseOnly = BossAttack.of("tier_base_only").phases(0, 0).range(0, 10).windup(2).active(2).noAnimation();
            BossAttack last = BossAttack.of("tier_last").phase(2).range(0, 10).windup(2).active(2).noAnimation();
            boss.addAttack(early);
            boss.addAttack(baseOnly);
            boss.addAttack(last);
            BossCombo combo = BossCombo.of("tier_combo", "test_swipe", "tier_early").phase(1).range(0, 10);
            boss.addCombo(combo);
            for (AscensionTier t : new AscensionTier[]{AscensionTier.I, AscensionTier.III}) {
                boss.setAscensionTier(t);
                int from = boss.attackPhase();
                String at = "stage " + stage + " tier " + t;
                CoreTests.eq(h, from >= 1, boss.canStart(early, p), at + ": a stage-2 attack");
                CoreTests.eq(h, from == 0, boss.canStart(baseOnly, p), at + ": an attack of stage 1 only");
                CoreTests.eq(h, from >= 2, boss.canStart(last, p), at + ": a stage-3 attack");
                CoreTests.eq(h, from >= 1, boss.canStart(combo, p), at + ": a stage-2 combo");
            }
            boss.discard();
        }
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /**
     * The fallback for a boss whose attacks no stage gates (the test boss: one attack of every stage): from tier III its
     * combo cooldowns x0.8 instead. A gated boss gets earlier moves, not the fallback. The combo ends at once (an abort
     * starts its cooldown as an end does).
     */
    private static void comboCooldown(GameTestHelper h, boolean gated, AscensionTier tier, int want) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        TestBoss boss = testBoss(h, 0);
        boss.retune(BossTuning.legacy());
        BossAttack jab = BossAttack.of("tier_jab").range(0, 10).windup(2).active(2).noAnimation();
        boss.addAttack(jab);
        if (gated) boss.addAttack(BossAttack.of("tier_gate").phase(1).range(0, 10).windup(2).active(2).noAnimation());
        BossCombo combo = BossCombo.of("tier_fallback_combo", "test_swipe", "tier_jab").cooldown(200).range(0, 10);
        boss.addCombo(combo);
        boss.setAscensionTier(tier);
        boss.forceCombo(combo, p);
        boss.abortAttack();
        CoreTests.eq(h, want, boss.cooldownLeft(combo), (gated ? "gated" : "ungated") + " at tier " + tier);
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void ungatedBossCombosAreFasterAtTierThree(GameTestHelper h) {
        comboCooldown(h, false, AscensionTier.III, 160);
    }

    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void ungatedBossCombosKeepTheirPaceAtTierTwo(GameTestHelper h) {
        comboCooldown(h, false, AscensionTier.II, 200);
    }

    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 100)
    public static void gatedBossGetsNoComboFallback(GameTestHelper h) {
        comboCooldown(h, true, AscensionTier.III, 200);
    }

    /**
     * The AI's flying rule at tier III picks an anti-air move of the next stage (here the test boss's own, of stage 2), not
     * the framework's grounding pulse, which it uses only without one for the stage its lists come from.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = MOVES_AI, skyAccess = true)
    public static void antiAirOfTheNextStage(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 10, 3.5));
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        TestBoss boss = new TestBoss(h.getLevel());
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(8, 1, 13)));
        boss.moveTo(at.x, at.y, at.z, 180, 0);
        boss.skipIntro();
        boss.addAttack(BossAttack.of("tier_anti_air").phase(1).antiAir().range(0, 40).cooldown(200).windup(4).active(2).recovery(2)
                .noAnimation().onImpact((b, t, i) -> {
                    if (t != null) BossAi.groundTarget(b, t);
                }));
        boss.setAscensionTier(AscensionTier.III);
        h.getLevel().addFreshEntity(boss);
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        boolean[] own = {false}, pulse = {false};
        h.onEachTick(() -> {
            p.setHealth(p.getMaxHealth());
            if (boss.isAlive()) boss.setTarget(p);
            BossAttack now = boss.currentAttack();
            if (now != null && now.id.equals("tier_anti_air")) own[0] = true;
            if (now == BossAi.GROUNDING_PULSE) pulse[0] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(own[0], "the next stage's anti-air move ran");
            h.assertFalse(pulse[0], "not the grounding pulse");
            h.assertTrue(p.hasEffect(GroundedEffect.GROUNDED), "the flier is grounded");
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
        });
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method attackPhase()`.

- [ ] **Step 3: Implement earlier moves and the fallback**

In `boss/CelestialBoss.java`, replace both `canStart` methods (~1110 to ~1121) with:

```java
    /** Whether the attack could be picked against this target now: off cooldown, in its phases (as {@link #attackPhase()} lists them), range and check. */
    public boolean canStart(BossAttack a, LivingEntity target) {
        return cooldownLeft(a) == 0 && a.usable(this, target, attackPhase());
    }

    /**
     * Whether the combo could be picked against this target now: off cooldown, in its phase and range, every link
     * allowed in this phase ({@link #attackPhase()}), and its first link could start on its own
     * ({@link #canStart(BossAttack, LivingEntity)}). The later links' range and cooldown don't matter: once started, the
     * chain is committed.
     */
    public boolean canStart(BossCombo c, LivingEntity target) {
        return cooldownLeft(c) == 0 && c.usable(this, target, attackPhase()) && canStart(c.link(0, this), target);
    }

    /**
     * The stage whose attack and combo lists the boss draws from (B2a spec §1, tier III's earlier moves): its own; from
     * tier III on the next one, never past its last ({@link AscensionTier#attackPhase}). Only the lists: an attack's own
     * behaviour, the stage's auras, ambient hazards, minions, arena changes and the gap after an attack follow its real
     * stage ({@link #phase()}).
     */
    public int attackPhase() {
        return AscensionTier.attackPhase(phase(), phaseThresholds().length, activeTier());
    }
```

Replace the method `finishCombo` (~1619) with:

```java
    /** Ends the running combo, if any: its cooldown starts now, when it ends, whether it completed or was cut short. */
    private void finishCombo() {
        if (combo == null) return;
        comboCooldowns.put(combo.id, BossTuning.pacedGap(combo.cooldown, comboPace()));
        combo = null;
    }

    /**
     * The pace of its combo cooldowns: its tuning's attack pace; from tier III on, for a boss whose attacks no stage gates
     * (it has no earlier moves to gain), x{@link AscensionTier#FALLBACK_COMBO_PACE} instead (B2a spec §1).
     */
    private double comboPace() {
        double pace = tuning().attackPace();
        return activeTier().earlierMoves() && !stageGated() ? pace * AscensionTier.FALLBACK_COMBO_PACE : pace;
    }

    /** Whether any of its attacks or combos is gated by stage: a first stage above 0, or a last below its last stage. */
    private boolean stageGated() {
        int last = phaseThresholds().length;
        for (BossAttack a : attacks) if (a.minPhase > 0 || a.maxPhase < last) return true;
        for (BossCombo c : combos) if (c.minPhase > 0) return true;
        return false;
    }
```

(`BossAttack.minPhase`, `maxPhase` and `BossCombo.minPhase` are package-private fields of `boss/`, the package `CelestialBoss` is in.)

In `boss/BossAi.java`, in `antiAirAttack`, replace `int phase = boss.phase();` with:

```java
        int phase = boss.attackPhase(); // the stage its lists come from (tier III draws the next one's, B2a)
```

and in that method's javadoc replace "for this phase" (both times) with "for the stage its lists come from".

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_moves(_ai)?:'`
Expected: `All 7 required tests passed :)`.

- [ ] **Step 5: Check the mutations**

1. In `canStart(BossAttack...)` pass `phase()` instead of `attackPhase()`: `everyBossDrawsItsNextStageAtTierThree` and `stageListsWithTheirLimitsAndCombos` must FAIL.
2. In `comboPace()` return `tuning().attackPace()` alone: `ungatedBossCombosAreFasterAtTierThree` must FAIL.
3. In `BossAi.antiAirAttack` put `boss.phase()` back: `antiAirOfTheNextStage` must FAIL (the grounding pulse runs).
Put all three back.

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1437 required tests passed :)`.

- [ ] **Step 7: Record and commit**

In `docs/bosses2/BALANCE.md`, under "### Per-boss reinforcements", add a subsection "#### Tier III: earlier moves" with the mechanism paragraph and the per-boss table of this task (copy them). Then:

```bash
git add src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/boss/BossAi.java src/main/java/com/celestialascent/test/EarlierMovesTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2a: tier III, earlier moves (the next stage's attack and combo lists), the combo fallback for ungated bosses

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 8: Tier IV, more adds

**Files:**
- Modify: `boss/CelestialBoss.java` (`maxMinions`, `scaledCap`, `summonMinions`), `empire/EnderColossus.java` (`addCap`), `abyss/VoidSovereign.java` (`wraithCap`), `empire/SentinelConstruct.java`, `stars/AstralSeraph.java`, `stars/NebulaLeviathan.java` (their summon gates)
- Test: `test/MoreAddsTests.java`

Every strict add cap scales x1.5, rounded down (spec §1), and every gate derived from one scales with it; the strict-cap logic of B1 Tasks 30 and 32 stays exactly as it is, on the larger number (the pending guards count against the Colossus's cap, a newcomer over it sends the youngest Riftling away, an unloaded wraith keeps its slot for its grace, a returning one over the cap leaves). The per-call counts stay (the pending-summon counts the spec names are those the caps count: `guardsPending`, the missing wraiths); see the coordinator question in the report.

| Cap | Where | Tier I | Tier IV/V | Used by |
|---|---|---|---|---|
| `CelestialBoss.MAX_MINIONS` | `summonMinions` room (`CelestialBoss.java:480`) | 4 | 6 (`maxMinions()`) | every boss with a minion type: the four titans' minions, the Sentinel's drones, the Colossus's Riftlings (also under `ADD_CAP`), the Seraph's wardens, the Leviathan's starlings, the Herald's acolytes |
| `crystal_wardens` gate | `AstralSeraph.java:446` `minionCount() < MAX_MINIONS - 1` | 3 | 5 | starts with up to 4 alive at IV |
| `starspawn` gate | `NebulaLeviathan.java:486` the same | 3 | 5 | |
| `shield_drones` gate | `SentinelConstruct.java:508` `minionCount() < MAX_MINIONS` | 4 | 6 | |
| `EnderColossus.ADD_CAP` | `summonMinions` override (`:1762`), `dismissSurplusRiftlings` (`:1775`) | 6 | 9 (`addCap()`) | guards + Riftlings, `guardsPending` counted |
| `VoidSovereign.WRAITH_CAP` | `wraith_call`'s check and count (`:597`, `:599`), `reportWraith` (`:1593`) | 4 | 6 (`wraithCap()`) | wraiths, the missing ones within `WRAITH_GRACE` counted |

Unchanged on purpose: the per-call counts (`STAGE_MINIONS` {0, 2, 3}, `SHIELD_DRONES` 2, `WARDENS_SUMMONED` 2, `STARLINGS_SUMMONED` 2, the guards' `phase + 1`, the wraiths' `2 + phase()`), and what is no add: the Storm's static fields and chain links, the Leviathan's rift spots, the Colossus's rifts (a hazard, Task 10), its healing crystals and the Seraph's choir crystals (heals: defensive, B1 decision 25), the Tide's bubbles and tridents.

- [ ] **Step 1: Write the failing tests**

Create `test/MoreAddsTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.stars.Stars;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Tier IV's more adds (B2a spec §1): every add cap x1.5, rounded down, the strict-cap logic on the larger number. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class MoreAddsTests {
    private MoreAddsTests() {}

    static final String ADDS = "b2a_adds";

    /** A boss loaded in a stage (no stage change), without AI, standing on the floor at {@code at}. */
    static <T extends CelestialBoss> T inStage(GameTestHelper h, EntityType<T> type, int stage, BlockPos at) {
        T b = type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", stage);
        tag.putBoolean("IntroDone", true);
        b.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        b.moveTo(pos.x, pos.y, pos.z, 180, 0);
        b.setNoAi(true);
        h.getLevel().addFreshEntity(b);
        return b;
    }

    /** Every boss with minions: four at tier III, six at tier IV (the Colossus too: no guards hold a slot). */
    @GameTest(template = CoreTests.FLOOR, batch = ADDS, timeoutTicks = 100)
    public static void everyBossMinionCapAtItsTier(GameTestHelper h) {
        for (String boss : BossReference.BOSSES) {
            EntityType<?> type = EarlierMovesTests.type(boss);
            @SuppressWarnings("unchecked")
            CelestialBoss b = inStage(h, (EntityType<CelestialBoss>) type, 0, new BlockPos(8, 2, 8));
            if (b.ownMinionType() == null) {
                CoreTests.eq(h, "void_sovereign", boss, "only the Void Sovereign has no minions");
                b.discard();
                continue;
            }
            b.setAscensionTier(AscensionTier.III);
            CoreTests.eq(h, 4, b.maxMinions(), boss + " cap at III");
            CoreTests.eq(h, 4, b.summonMinions(10), boss + ": minions at III");
            for (BossMinion m : b.minions()) m.discard();
            b.setAscensionTier(AscensionTier.IV);
            CoreTests.eq(h, 6, b.maxMinions(), boss + " cap at IV");
            CoreTests.eq(h, 6, b.summonMinions(10), boss + ": minions at IV");
            CoreTests.eq(h, 0, b.summonMinions(2), boss + ": none past the cap");
            for (BossMinion m : b.minions()) m.discard();
            b.discard();
        }
        h.succeed();
    }

    /** The summon attacks' gates follow the cap: with four minions alive they may still call at tier IV, not at tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = ADDS, timeoutTicks = 100)
    public static void summonGatesFollowTheCap(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        Object[][] cases = {{Stars.SERAPH.get(), "crystal_wardens"}, {Stars.LEVIATHAN.get(), "starspawn"}, {Empire.SENTINEL.get(), "shield_drones"}};
        for (Object[] c : cases) {
            @SuppressWarnings("unchecked")
            CelestialBoss b = inStage(h, (EntityType<CelestialBoss>) c[0], 1, new BlockPos(8, 2, 8));
            String id = (String) c[1];
            b.setAscensionTier(AscensionTier.IV);
            CoreTests.eq(h, 4, b.summonMinions(4), id + ": four minions");
            h.assertTrue(b.canStart(b.attack(id), p), id + ": may call with four alive at tier IV");
            b.setAscensionTier(AscensionTier.I);
            h.assertFalse(b.canStart(b.attack(id), p), id + ": not with four alive at tier I");
            for (BossMinion m : b.minions()) m.discard();
            b.discard();
        }
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** The Colossus at tier IV: four guards leave five of nine slots, and the framework's six minions allow four Riftlings. */
    @GameTest(template = CoreTests.FLOOR, batch = ADDS, timeoutTicks = 100)
    public static void colossusCrowdAtTierFour(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus c = h.spawn(Empire.COLOSSUS.get(), new BlockPos(8, 1, 8)); // the middle: room round it for five Riftlings
        c.setNoAi(true);
        c.skipIntro();
        c.setAscensionTier(AscensionTier.IV);
        CoreTests.eq(h, 9, c.addCap(), "ADD_CAP at IV");
        List<SentinelConstruct> guards = new ArrayList<>();
        for (int k = 0; k < 4; k++) {
            SentinelConstruct g = h.spawn(Empire.SENTINEL.get(), new BlockPos(2 + 4 * k, 2, 2));
            g.setNoAi(true);
            g.setMinorBoss(true);
            g.setGuardOf(c);
            guards.add(g);
        }
        CoreTests.eq(h, 4, c.summonMinions(4), "four Riftlings beside four guards at IV (two at tier I)");
        h.assertTrue(c.minionCount() + guards.size() <= c.addCap(), "adds alive within the cap: " + (c.minionCount() + guards.size()));
        CoreTests.eq(h, 1, c.summonMinions(4), "then one more: nine adds");
        for (var m : c.minions()) m.discard();
        for (SentinelConstruct g : guards) g.discard();
        c.discard();
        h.succeed();
    }

    /** The Sovereign at tier IV calls while it has five wraiths, not with six; at tier I not with four. */
    @GameTest(template = CoreTests.FLOOR, batch = ADDS, timeoutTicks = 100)
    public static void sovereignWraithCapAtTierFour(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 6.5)); // wraiths need a player of the test nearby
        VoidSovereign boss = inStage(h, Abyss.VOID_SOVEREIGN.get(), 1, new BlockPos(8, 1, 11));
        boss.setAscensionTier(AscensionTier.IV);
        CoreTests.eq(h, 6, boss.wraithCap(), "WRAITH_CAP at IV");
        List<VoidWraith> wraiths = new ArrayList<>();
        for (int k = 0; k < 6; k++) {
            if (k == 4) {
                boss.setAscensionTier(AscensionTier.I);
                h.assertFalse(boss.canStart(boss.attack("wraith_call"), p), "four wraiths fill tier I's cap");
                boss.setAscensionTier(AscensionTier.IV);
            }
            if (k == 5) h.assertTrue(boss.canStart(boss.attack("wraith_call"), p), "five of six at tier IV: it may call");
            VoidWraith w = Abyss.VOID_WRAITH.get().create(h.getLevel());
            w.moveTo(h.absoluteVec(new Vec3(2.5 + 2 * k, 4, 3.5)));
            w.setNoAi(true);
            h.getLevel().addFreshEntity(w);
            w.setSovereign(boss);
            wraiths.add(w);
        }
        CoreTests.eq(h, 6, boss.wraithCount(), "six wraiths counted");
        h.assertFalse(boss.canStart(boss.attack("wraith_call"), p), "six fill tier IV's cap");
        for (VoidWraith w : wraiths) w.discard();
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method maxMinions()`.

- [ ] **Step 3: Implement the caps**

In `boss/CelestialBoss.java`, after the method `minionsEnabled()` add:

```java
    /** Most of its minions alive at a time: {@link #MAX_MINIONS}, from tier IV on x1.5 (B2a spec §1, more adds). */
    public int maxMinions() {
        return scaledCap(MAX_MINIONS);
    }

    /**
     * An add cap of this boss at its tier ({@link AscensionTier#cap}): x1.5 from tier IV on, rounded down. Every strict cap
     * on adds takes its number from here (and every gate derived from one), the counting stays the boss's own.
     */
    public int scaledCap(int base) {
        return activeTier().cap(base);
    }
```

In `summonMinions`, replace `int room = Math.min(n, MAX_MINIONS - minionCount());` with:

```java
        int room = Math.min(n, maxMinions() - minionCount());
```

and in its javadoc replace "at most {@link #MAX_MINIONS} alive at a time" with "at most {@link #maxMinions()} alive at a time".

In `empire/EnderColossus.java`, after the field `private int guardsPending;` add:

```java
    /** {@link #ADD_CAP} at its tier (x1.5 from tier IV on, B2a): the most guards and Riftlings alive at once. */
    public int addCap() {
        return scaledCap(ADD_CAP);
    }
```

In its `summonMinions` override replace `ADD_CAP - guards - minionCount()` with `addCap() - guards - minionCount()`, and in `dismissSurplusRiftlings` replace `guards + rifts.size() <= ADD_CAP` with `guards + rifts.size() <= addCap()`. In both javadocs replace `{@link #ADD_CAP}` with `{@link #addCap()}`.

In `abyss/VoidSovereign.java`, after the field `WRAITH_GRACE` add:

```java
    /** {@link #WRAITH_CAP} at its tier (x1.5 from tier IV on, B2a): the most of its wraiths at once. */
    public int wraithCap() {
        return scaledCap(WRAITH_CAP);
    }
```

In `registerStageTwo`, replace

```java
                .when((b, t) -> minionsEnabled() && wraithCount() < WRAITH_CAP)
                .onImpact((b, t, i) -> {
                    callWraiths(Math.min(2 + phase(), WRAITH_CAP - wraithCount()), t);
```

with

```java
                .when((b, t) -> minionsEnabled() && wraithCount() < wraithCap())
                .onImpact((b, t, i) -> {
                    callWraiths(Math.min(2 + phase(), wraithCap() - wraithCount()), t);
```

and in `reportWraith` replace `wraithCount() >= WRAITH_CAP` with `wraithCount() >= wraithCap()` (its javadoc: `{@link #wraithCap()}`).

In `empire/SentinelConstruct.java` (`shield_drones`, ~508), replace `minionCount() < MAX_MINIONS` with `minionCount() < maxMinions()`. In `stars/AstralSeraph.java` (`crystal_wardens`, ~446) and `stars/NebulaLeviathan.java` (`starspawn`, ~486), replace `minionCount() < MAX_MINIONS - 1` with `minionCount() < maxMinions() - 1`, and in the comment above each ("at most four of its minions alive") write "at most its cap of minions alive (4, at tier IV 6)".

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_adds:'`
Expected: `All 4 required tests passed :)`.

- [ ] **Step 5: Check the mutations**

Put `MAX_MINIONS` back into `summonMinions` (`everyBossMinionCapAtItsTier` must FAIL), `ADD_CAP` into the Colossus's override (`colossusCrowdAtTierFour` must FAIL), `WRAITH_CAP` into `wraith_call`'s check (`sovereignWraithCapAtTierFour` must FAIL), `MAX_MINIONS - 1` into the Seraph (`summonGatesFollowTheCap` must FAIL). Restore all four.

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1441 required tests passed :)`. B1's strict-cap tests (`BalanceTests.colossus*`, `sovereign*`, `MinionTests.minionCapHolds`, `SentinelConstructTests.shieldKeepsTheMinionCap`, `AstralSeraphTests.wardensKeepTheCapAndDieWithTheSeraph`, `NebulaLeviathanTests.starlingsKeepTheCapAndDieWithTheLeviathan`) run at tier I and pass unchanged.

- [ ] **Step 7: Record and commit**

In `docs/bosses2/BALANCE.md`, under "### Per-boss reinforcements", add "#### Tier IV: more adds" with this task's table and its "Unchanged on purpose" paragraph. Then:

```bash
git add src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/empire/EnderColossus.java src/main/java/com/celestialascent/abyss/VoidSovereign.java src/main/java/com/celestialascent/empire/SentinelConstruct.java src/main/java/com/celestialascent/stars/AstralSeraph.java src/main/java/com/celestialascent/stars/NebulaLeviathan.java src/main/java/com/celestialascent/test/MoreAddsTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2a: tier IV, more adds (every add cap x1.5, the strict-cap logic on the larger number)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 9: Tier IV, longer hazards: the framework and the four titans

**Files:**
- Modify: `boss/CelestialBoss.java` (`hazardTicks`), `titans/FrostTitan.java`, `titans/TideTitan.java`, `titans/StormTitan.java`, `titans/MagmaTitan.java`
- Test: `test/LongerHazardsTests.java`

Arena hazards and lingering zones last x1.5 (spec §1); the damage per pulse stays, so rule R3 (damage over time per second) is unchanged. There is no single place every duration goes through: `Hazard.start` takes its ticks from its caller, and most lingering things are hand-rolled (timed arena edits, entity sets with an expiry, the Magma pool's burn count). So the central place is one method, `CelestialBoss.hazardTicks(int)`, and each boss routes its own lingering durations through it, each behind a small accessor (`wallTicks()`, `staticTicks()`, ...) that both the site and the test read. Excluded on purpose (they are no arena hazard or lingering zone): an attack's own windows and channels, the drawn effects of an attack, the warnings before a hit, the effects a hit leaves on a player (Wither, Darkness, Slowness, a Tide bubble's air drain: B1 keeps effects at their vanilla length), the defensive states (the Magma shell's `SHELL_TICKS`, the Sentinel's `SHIELD_MAX`, the Colossus's crystals' `CRYSTAL_LIFE`, the Seraph's choir's `CHOIR_TICKS`: heals and shields, B1 decision 25; the choir also sits at BalanceTests' quarter limit), the hazards on their own clocks that have no duration (the Storm's sky strikes and rods, the Sentinel's pylon zaps, the Herald's sun-fire burn clock), and what stands for the whole fight (frozen ground, rods, cracks, streams, pillars, the rim). The Magma Titan's burn clock (`BURN_CAP`) and the Void Sovereign's `DOT_GATE` stay as they are.

The four titans' lingering durations (at `72a74324`):

| Titan | Hazard | Constant | Where it is consumed | Tier IV |
|---|---|---|---|---|
| Frost | glacier walls (timed edits, tag `FROST`) and their crystals | `WALL_TICKS` 600 | `raiseWalls`: `arena().group(FROST, now + WALL_TICKS)`, the crystals' `Fx2.wall(..., WALL_TICKS)` | 900 |
| Frost | frost line (a refused wall) | `WALL_FALLBACK_TICKS` 300 | `frostLine`: `Hazard.start(..., WALL_FALLBACK_TICKS, 20, ...)`, its ridge | 450 |
| Frost | stage-3 frost spikes (shatter's targets) | `SPIKE_LINGER` 120 | `spikeRing`, `spikeWave`: their spikes' expiry and walls | 180 |
| Frost | frost field (a refused freeze) | `FREEZE_FALLBACK_TICKS` 100 | `onPhaseChange`: `Hazard.start(..., FREEZE_FALLBACK_TICKS, 20, ...)` | 150 |
| Tide | the tide (timed edits, `tideUntil`) | `TIDE_TICKS` 600 | `raiseTide`: `long until = now + TIDE_TICKS` | 900 |
| Tide | tide field (a refused tide) | `TIDE_FALLBACK_TICKS` 200 | `tideField`: both `Hazard.start` | 300 |
| Storm | static fields | `STATIC_TICKS` 200 | `staticField`: `Hazard.start`, its disc, arcs and pulse loop | 300 |
| Magma | lava pool (burns on the burn clock) | `POOL_PULSES` 5 (and its backstop `POOL_TICKS + BURN_EVERY + 1`) | `lavaPool`: `Pool.left`, the backstop `Hazard.start(..., life, life, ...)` | 7 burns (backstop 161) |
| Magma | magma_fist's crack (timed magma) | `FIST_CRACK_TICKS` 200 | the crack's `until`, its embers, its refused-line hazard | 300 |
| Magma | stage-2 crack fallback (a refused line) | `CRACK_FALLBACK_TICKS` 600 | `Hazard.start(this, line, CRACK_FALLBACK_TICKS, CRACK_FALLBACK_TICKS, ...)` | 900 |

Not lengthened (see above): the Tide's bubble (`BUBBLE_TICKS`, a trap on a player), its tridents' 80-tick cleanup, its sea storm; the Storm's chain-link hops (the attack's own hop sequence), the rods (fight-long), the sky strikes (own clock); the Magma shell; the stage-2 cracks and stage-3 streams (fight-long), the heat aura (no duration). Note for the Storm Titan: tempest and eye_of_storm wait while a static field stands (`staticFieldStands`); at tier IV a field stands 300 ticks against static_field's 240-tick cooldown, so the ultimates wait somewhat more often (a field is picked about once every 770 ticks at its weight, so they still come: about 39 % of the time blocked against 26 %). Recorded as a risk, not changed.

- [ ] **Step 1: Write the failing tests**

Create `test/LongerHazardsTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.Hazard;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.StormTitan;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.function.IntSupplier;

/** Tier IV's longer hazards (B2a spec §1): every arena hazard and lingering zone x1.5, the damage per pulse kept. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class LongerHazardsTests {
    private LongerHazardsTests() {}

    static final String HAZARDS = "b2a_hazards";

    /** A duration at tier III (its constant) and at tier IV (x1.5, rounded down), read through its accessor. */
    static void longer(GameTestHelper h, com.celestialascent.boss.CelestialBoss boss, IntSupplier ticks, int base, String what) {
        boss.setAscensionTier(AscensionTier.III);
        CoreTests.eq(h, base, ticks.getAsInt(), what + " at III");
        boss.setAscensionTier(AscensionTier.IV);
        CoreTests.eq(h, (int) Math.floor(base * 1.5), ticks.getAsInt(), what + " at IV");
    }

    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS)
    public static void titanDurationsAtTierFour(GameTestHelper h) {
        FrostTitan frost = Titans.FROST_TITAN.get().create(h.getLevel());
        longer(h, frost, frost::wallTicks, FrostTitan.WALL_TICKS, "glacier walls");
        longer(h, frost, frost::wallFallbackTicks, FrostTitan.WALL_FALLBACK_TICKS, "frost line");
        longer(h, frost, frost::spikeLinger, FrostTitan.SPIKE_LINGER, "frost spikes");
        longer(h, frost, frost::freezeFallbackTicks, FrostTitan.FREEZE_FALLBACK_TICKS, "frost field");
        TideTitan tide = Titans.TIDE_TITAN.get().create(h.getLevel());
        longer(h, tide, tide::tideTicks, TideTitan.TIDE_TICKS, "the tide");
        longer(h, tide, tide::tideFallbackTicks, TideTitan.TIDE_FALLBACK_TICKS, "tide field");
        StormTitan storm = Titans.STORM_TITAN.get().create(h.getLevel());
        longer(h, storm, storm::staticTicks, StormTitan.STATIC_TICKS, "static fields");
        MagmaTitan magma = Titans.MAGMA_TITAN.get().create(h.getLevel());
        longer(h, magma, magma::poolPulses, MagmaTitan.POOL_PULSES, "lava pool burns");
        longer(h, magma, magma::fistCrackTicks, MagmaTitan.FIST_CRACK_TICKS, "magma_fist's crack");
        longer(h, magma, magma::crackFallbackTicks, MagmaTitan.CRACK_FALLBACK_TICKS, "a refused crack line");
        h.succeed();
    }

    /** The Storm Titan's static field, as it plays at tier IV: its hazard stands 300 ticks, not 200. */
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS, timeoutTicks = 200)
    public static void staticFieldLastsLongerAtTierFour(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        StormTitan boss = MoreAddsTests.inStage(h, Titans.STORM_TITAN.get(), 1, new BlockPos(8, 2, 11));
        boss.setNoAi(false);
        boss.setSkyCalm(true);
        boss.retune(BossTuning.legacy());
        boss.setAscensionTier(AscensionTier.IV);
        AiRuleTests.idle(boss);
        AiRuleTests.pin(boss, p);
        BossClock clock = BossClock.of(h, boss);
        long[] life = {-1};
        clock.at(5, () -> boss.forceAttack("static_field", p));
        h.onEachTick(() -> {
            if (life[0] >= 0 || boss.staticFields().isEmpty()) return;
            Hazard field = boss.staticFields().get(0);
            life[0] = field.until() - h.getLevel().getGameTime();
        });
        clock.at(80, () -> {
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
            h.assertTrue(life[0] >= 0, "a static field stood");
            CoreTests.eq(h, (long) Math.floor(StormTitan.STATIC_TICKS * 1.5), life[0], "its ticks at tier IV");
            h.succeed();
        });
    }

    /** The Magma Titan's lava pool at tier IV: seven burns on the burn clock, its backstop 7 x 20 + 21 ticks. */
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS, timeoutTicks = 200)
    public static void lavaPoolBurnsLongerAtTierFour(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        MagmaTitan boss = MoreAddsTests.inStage(h, Titans.MAGMA_TITAN.get(), 1, new BlockPos(8, 2, 11));
        boss.setNoAi(false);
        boss.setHeatCalm(true);
        boss.retune(BossTuning.legacy());
        boss.setAscensionTier(AscensionTier.IV);
        AiRuleTests.idle(boss);
        AiRuleTests.pin(boss, p);
        BossClock clock = BossClock.of(h, boss);
        long[] life = {-1};
        int[] burns = {-1};
        clock.at(5, () -> boss.forceAttack("lava_pool", p));
        h.onEachTick(() -> {
            if (life[0] >= 0 || boss.pools().isEmpty()) return;
            life[0] = boss.pools().get(0).until() - h.getLevel().getGameTime();
            burns[0] = boss.poolBurnsLeft().get(0);
        });
        clock.at(60, () -> {
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
            h.assertTrue(life[0] >= 0, "a pool stood");
            CoreTests.eq(h, 7, burns[0], "burns left as it wells up");
            CoreTests.eq(h, (long) (7 * MagmaTitan.POOL_EVERY + MagmaTitan.BURN_EVERY + 1), life[0], "its backstop");
            h.succeed();
        });
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method wallTicks()`.

- [ ] **Step 3: The framework's method**

In `boss/CelestialBoss.java`, after `scaledCap` (Task 8) add:

```java
    /**
     * A lingering hazard's duration, or its count of pulses, at its tier ({@link AscensionTier#longer}): from tier IV on
     * x1.5, rounded down (B2a spec §1, longer hazards). Every arena hazard and lingering zone a boss leaves (a Hazard, a
     * timed arena edit, a field, a pool, a set of rifts) takes its time from here, its drawn effect too; an attack's own
     * windows and channels, the effects a hit leaves on a player and a defensive state (a shell, a shield, a heal) do
     * not. The damage per pulse stays (rule R3).
     */
    public int hazardTicks(int ticks) {
        return activeTier().longer(ticks);
    }
```

- [ ] **Step 4: The Frost Titan**

In `titans/FrostTitan.java`, right before the javadoc of `raiseWalls()` add:

```java
    // ---- its lingering durations at its tier (B2a: CelestialBoss.hazardTicks) ----

    /** Ticks a glacier wall and its crystals stand ({@link #WALL_TICKS}; x1.5 from tier IV on). */
    public int wallTicks() {
        return hazardTicks(WALL_TICKS);
    }

    /** Ticks a refused wall's frost line lasts ({@link #WALL_FALLBACK_TICKS}; x1.5 from tier IV on). */
    public int wallFallbackTicks() {
        return hazardTicks(WALL_FALLBACK_TICKS);
    }

    /** Ticks its stage-3 frost spikes stand ({@link #SPIKE_LINGER}; x1.5 from tier IV on). */
    public int spikeLinger() {
        return hazardTicks(SPIKE_LINGER);
    }

    /** Ticks a refused freeze's frost field lasts ({@link #FREEZE_FALLBACK_TICKS}; x1.5 from tier IV on). */
    public int freezeFallbackTicks() {
        return hazardTicks(FREEZE_FALLBACK_TICKS);
    }
```

Then:
- in `raiseWalls`, replace `arena().group(FROST, level().getGameTime() + WALL_TICKS)` with `arena().group(FROST, level().getGameTime() + wallTicks())`, and in the crystals' `Fx2.wall(w.from().add(up), w.to().add(up), WALL_CRYSTAL_HEIGHT, WALL_TICKS)` replace `WALL_TICKS` with `wallTicks()`;
- in `frostLine`, replace `Telegraph.line(w.from(), w.to(), 0.75), WALL_FALLBACK_TICKS, 20,` with `Telegraph.line(w.from(), w.to(), 0.75), wallFallbackTicks(), 20,`, and in the ridge `Fx2.wall(w.from(), w.to(), 0.9, WALL_FALLBACK_TICKS)` replace `WALL_FALLBACK_TICKS` with `wallFallbackTicks()`;
- in `spikeRing`, replace `int ticks = frost ? SPIKE_LINGER : life;` with `int ticks = frost ? spikeLinger() : life;`, and in its last line replace `level().getGameTime() + SPIKE_LINGER);` with `level().getGameTime() + ticks);`;
- in `spikeWave`, after `boolean frost = phase() >= 2;` add `int linger = spikeLinger();`, replace `level().getGameTime() + SPIKE_LINGER);` with `level().getGameTime() + linger);` and `frost ? SPIKE_LINGER : 34` with `frost ? linger : 34`;
- in `onPhaseChange`, replace `Telegraph.circle(centre, radius), FREEZE_FALLBACK_TICKS, 20,` with `Telegraph.circle(centre, radius), freezeFallbackTicks(), 20,`.

Check: `grep -n "SPIKE_LINGER\|WALL_TICKS\|WALL_FALLBACK_TICKS\|FREEZE_FALLBACK_TICKS" src/main/java/com/celestialascent/titans/FrostTitan.java` now finds them only in their declarations, javadocs and the four accessors.

- [ ] **Step 5: The Tide Titan**

In `titans/TideTitan.java`, before the javadoc of `raiseTide` add:

```java
    // ---- its lingering durations at its tier (B2a: CelestialBoss.hazardTicks) ----

    /** Ticks the tide stands ({@link #TIDE_TICKS}; x1.5 from tier IV on). */
    public int tideTicks() {
        return hazardTicks(TIDE_TICKS);
    }

    /** Ticks a refused tide's field lasts ({@link #TIDE_FALLBACK_TICKS}; x1.5 from tier IV on). */
    public int tideFallbackTicks() {
        return hazardTicks(TIDE_FALLBACK_TICKS);
    }
```

In `raiseTide`, replace `long until = level().getGameTime() + TIDE_TICKS;` with `long until = level().getGameTime() + tideTicks();`. In `tideField`, replace both `TIDE_FALLBACK_TICKS` with `tideFallbackTicks()`.

- [ ] **Step 6: The Storm Titan**

In `titans/StormTitan.java`, replace the method `staticField(Telegraph zone)` with:

```java
    /** One static field: a steady circle that stings everyone in it every {@link #STATIC_EVERY} ticks (it outlives its attack). */
    private void staticField(Telegraph zone) {
        int life = staticTicks();
        Hazard h = Hazard.start(this, zone, life, STATIC_EVERY, e -> strikeHazard(e, STATIC_DAMAGE));
        staticFields.removeIf(Hazard::gone);
        staticFields.add(h);
        Vec3 c = zone.origin();
        // The charged ground, drawn for the field's life: a disc of its light, arcs crackling across it all the time.
        List<Fx2.Handle> drawn = new ArrayList<>();
        drawn.add(fx(Fx2.pool(c, STATIC_RADIUS, life).height(0.04).material(Fx2.Material.LIGHT).color(BOLT_COLOR)));
        for (int k = 0; k < STATIC_ARCS; k++) drawn.add(groundCrackle(zone, STATIC_RADIUS, life));
        staticFx.keySet().removeIf(Hazard::gone);
        staticFx.put(h, drawn);
        for (int k = STATIC_EVERY; k < life; k += STATIC_EVERY) {
            laterUnlessDead(k, () -> {
                if (h.gone()) {
                    for (Fx2.Handle d : drawn) d.stop();
                    return;
                }
                staticPulse(c);
            });
        }
    }

    /** Ticks a static field stands ({@link #STATIC_TICKS}; x1.5 from tier IV on, B2a: CelestialBoss.hazardTicks). */
    public int staticTicks() {
        return hazardTicks(STATIC_TICKS);
    }
```

- [ ] **Step 7: The Magma Titan**

In `titans/MagmaTitan.java`:

In the class `Pool`, replace `int left = POOL_PULSES;` with `int left;` and its constructor with:

```java
        Pool(Hazard hazard, Fx2.Handle drawn, int pulses) {
            this.hazard = hazard;
            this.drawn = drawn;
            this.left = pulses;
        }
```

In `lavaPool`, replace

```java
        int life = POOL_TICKS + BURN_EVERY + 1;
```

with

```java
        int pulses = poolPulses();
        int life = pulses * POOL_EVERY + BURN_EVERY + 1; // POOL_TICKS + BURN_EVERY + 1 at tier I (100 = 5 x 20)
```

and `Pool pool = new Pool(h, drawn);` with `Pool pool = new Pool(h, drawn, pulses);`. (`grep -n "new Pool(" src/main/java/com/celestialascent/titans/MagmaTitan.java` must find only that one.)

In the magma_fist crack code (~985), replace

```java
        int[] refused = {0};
        long until = level().getGameTime() + FIST_SLIDE_TICKS + 1 + CRACK_LENGTH + FIST_CRACK_TICKS;
```

with

```java
        int[] refused = {0};
        int crackTicks = fistCrackTicks();
        long until = level().getGameTime() + FIST_SLIDE_TICKS + 1 + CRACK_LENGTH + crackTicks;
```

and inside that loop's lambda replace `fx(Fx2.embers(from.add(dir.scale(CRACK_LENGTH * f)), 2.4, 2.5, FIST_CRACK_TICKS).density(1.2));` with `fx(Fx2.embers(from.add(dir.scale(CRACK_LENGTH * f)), 2.4, 2.5, crackTicks).density(1.2));` and `crackHazards.add(Hazard.start(this, line, FIST_CRACK_TICKS, FIST_CRACK_TICKS, e -> {}));` with `crackHazards.add(Hazard.start(this, line, crackTicks, crackTicks, e -> {}));`.

In the stage-2 crack plan (~1623), replace `crackHazards.add(Hazard.start(this, line, CRACK_FALLBACK_TICKS, CRACK_FALLBACK_TICKS, e -> {}));` with:

```java
                int fallback = crackFallbackTicks();
                crackHazards.add(Hazard.start(this, line, fallback, fallback, e -> {}));
```

After the method `pools()` add:

```java
    /** The burns its standing lava pools have left, oldest first (a GameTest hook). */
    public List<Integer> poolBurnsLeft() {
        pools.removeIf(p -> p.hazard.gone());
        return pools.stream().map(p -> p.left).toList();
    }

    // ---- its lingering durations at its tier (B2a: CelestialBoss.hazardTicks) ----

    /** Burns a lava pool has on the burn clock ({@link #POOL_PULSES}; x1.5 from tier IV on, so it stands that much longer). */
    public int poolPulses() {
        return hazardTicks(POOL_PULSES);
    }

    /** Ticks magma_fist's crack line stays magma ({@link #FIST_CRACK_TICKS}; x1.5 from tier IV on). */
    public int fistCrackTicks() {
        return hazardTicks(FIST_CRACK_TICKS);
    }

    /** Ticks a refused stage-2 crack line stands as a hazard ({@link #CRACK_FALLBACK_TICKS}; x1.5 from tier IV on). */
    public int crackFallbackTicks() {
        return hazardTicks(CRACK_FALLBACK_TICKS);
    }
```

(`POOL_EVERY`, `BURN_EVERY`, `POOL_PULSES`, `FIST_CRACK_TICKS` and `CRACK_FALLBACK_TICKS` are public already: the test reads them.)

- [ ] **Step 8: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_hazards:'`
Expected: `All 3 required tests passed :)`.

- [ ] **Step 9: Check the mutations**

Return `STATIC_TICKS` from `staticTicks()`: `titanDurationsAtTierFour` and `staticFieldLastsLongerAtTierFour` must FAIL. Keep `staticTicks()` and put `STATIC_TICKS` back into `Hazard.start` in `staticField`: `staticFieldLastsLongerAtTierFour` must FAIL. Construct the pool with `POOL_PULSES`: `lavaPoolBurnsLongerAtTierFour` must FAIL. Restore all.

- [ ] **Step 10: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1444 required tests passed :)`. Every titan test runs at tier I, where each accessor returns its constant.

- [ ] **Step 11: Record and commit**

In `docs/bosses2/BALANCE.md`, under "### Per-boss reinforcements", add "#### Tier IV: longer hazards" with this task's first paragraph, its table and the "Not lengthened" paragraph. Then:

```bash
git add src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/titans/FrostTitan.java src/main/java/com/celestialascent/titans/TideTitan.java src/main/java/com/celestialascent/titans/StormTitan.java src/main/java/com/celestialascent/titans/MagmaTitan.java src/main/java/com/celestialascent/test/LongerHazardsTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2a: tier IV, longer hazards: hazardTicks and the four titans' lingering durations

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 10: Tier IV, longer hazards: the Empire, the Stars and the Void

**Files:**
- Modify: `empire/EnderColossus.java`, `stars/AstralSeraph.java`, `stars/NebulaLeviathan.java`, `stars/SunHerald.java`, `abyss/VoidSovereign.java`
- Test: `test/LongerHazardsTests.java` (two tests added)

| Boss | Hazard | Constant | Where it is consumed | Tier IV |
|---|---|---|---|---|
| Sentinel Construct | none with a duration: its pylons stand all fight and zap on their own clock (`ZAP_EVERY`); `SHIELD_MAX` is a defence | – | – | – |
| Ender Colossus | rift_storm's rifts (they fire bullets until they close) | `RIFT_TICKS` 160 | `openRifts`: `riftsUntil = now + RIFT_TICKS` (saved; `riftTick` closes them at it, `showRifts` draws them for what is left) | 240 (about 15 bullets instead of 10) |
| Astral Seraph | radiant well (a refused pillar's stand-in) | `WELL_TICKS` 400 | `radiantWell`: `Hazard.start(..., WELL_TICKS, WELL_EVERY, ...)`, `wellSpec` | 600 |
| Nebula Leviathan | nebula rifts (a refused rim's stand-in, renewed while all are gone) | `RIFT_TICKS` 600 | `startRifts`: `Hazard.start(..., RIFT_TICKS, RIFT_EVERY, ...)`, `riftSpec` | 900 |
| Sun Herald | stage sun-fire patches (kindled every `PATCH_EVERY` 600) | `PATCH_TICKS` 500 | `kindle`: both `ignitePatch(..., PATCH_TICKS, ...)` (timed edits `until`, the fallback patch, the glow) | 750 (they now overlap the next kindling) |
| Sun Herald | heliacal_rise's rain patches | `RAIN_FIRE_TICKS` 160 | `glob`: `ignitePatch(at, RAIN_FIRE_RADIUS, RAIN_FIRE_TICKS, ...)` | 240 |
| Void Sovereign | collapse pits (timed edits, tag `collapse`) | `COLLAPSE_HOLD` 200 | `caveIn`: `until = now + COLLAPSE_HOLD`, `collapseFx`'s pit | 300 |
| Void Sovereign | abyssal_throne (rings crumble and come back; 541 ticks from impact to the last ring) | `THRONE_HOLD` 40 within `THRONE_SPAN` 541 | `ringRestoreAt`: the hold with every ring down | hold 310, the throne 811 |

The throne keeps every beat a player reads (each ring's warning, crumble and return): only the hold with all rings down grows, by what makes the whole throne last x1.5 (811 - 541 = 270 ticks). Its cooldown (900) stays longer than the throne at tier IV, and `.when(!throneRunning())` keeps two from overlapping. Its band's damage (8 per pulse through `dotStrike`, `DOT_GATE` 20) is unchanged. The collapse's cooldown (180, paced 144 under Finale) was already shorter than its pits (200), and `crumble` refuses the floor of an open pit, so longer pits only mean more open ground at once.

Not lengthened: the Colossus's healing crystals (`CRYSTAL_LIFE`, a heal, and its floored cooldown), its pillars (fight-long); the Seraph's pillars (fight-long), its choir (a heal: `CHOIR_TICKS`, BalanceTests' quarter limit); the Leviathan's rim (fight-long); the Herald's burn clock (`SUN_FIRE_EVERY`, R3); the Sovereign's black hole (the attack's own channel) and its throne band's gate.

- [ ] **Step 1: Write the failing tests**

Add to `test/LongerHazardsTests.java` the imports

```java
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.NebulaLeviathan;
import com.celestialascent.stars.Stars;
import com.celestialascent.stars.SunHerald;
```

and these tests:

```java
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS)
    public static void empireStarsAndVoidDurationsAtTierFour(GameTestHelper h) {
        EnderColossus colossus = Empire.COLOSSUS.get().create(h.getLevel());
        longer(h, colossus, colossus::riftTicks, EnderColossus.RIFT_TICKS, "rift_storm's rifts");
        AstralSeraph seraph = Stars.SERAPH.get().create(h.getLevel());
        longer(h, seraph, seraph::wellTicks, AstralSeraph.WELL_TICKS, "radiant well");
        NebulaLeviathan leviathan = Stars.LEVIATHAN.get().create(h.getLevel());
        longer(h, leviathan, leviathan::riftTicks, NebulaLeviathan.RIFT_TICKS, "nebula rifts");
        SunHerald herald = Stars.HERALD.get().create(h.getLevel());
        longer(h, herald, herald::patchTicks, SunHerald.PATCH_TICKS, "stage sun fire");
        longer(h, herald, herald::rainFireTicks, SunHerald.RAIN_FIRE_TICKS, "rain sun fire");
        VoidSovereign sovereign = Abyss.VOID_SOVEREIGN.get().create(h.getLevel());
        longer(h, sovereign, sovereign::collapseHold, VoidSovereign.COLLAPSE_HOLD, "collapse pits");
        CoreTests.eq(h, 541, VoidSovereign.THRONE_SPAN, "the throne's span at tier I");
        IntSupplier span = () -> (int) (sovereign.ringRestoreAt(0) + 1 - (sovereign.ringCrumbleAt(0) - VoidSovereign.THRONE_WARN));
        longer(h, sovereign, span, VoidSovereign.THRONE_SPAN, "the throne");
        sovereign.setAscensionTier(AscensionTier.III);
        CoreTests.eq(h, VoidSovereign.THRONE_HOLD, sovereign.throneHold(), "the hold at III");
        sovereign.setAscensionTier(AscensionTier.IV);
        CoreTests.eq(h, 310, sovereign.throneHold(), "the hold at IV: 40 + 811 - 541");
        CoreTests.eq(h, (long) VoidSovereign.THRONE_STEP, sovereign.ringCrumbleAt(1) - sovereign.ringCrumbleAt(0), "the rings' beat stays");
        h.succeed();
    }

    /** The Colossus's rifts at tier IV: still open 200 ticks after they opened (they close at 160 at tier I), gone at 250. */
    @GameTest(template = CoreTests.FLOOR, batch = HAZARDS, timeoutTicks = 360)
    public static void colossusRiftsLastLongerAtTierFour(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 3.5));
        EnderColossus boss = MoreAddsTests.inStage(h, Empire.COLOSSUS.get(), 2, new BlockPos(8, 2, 11));
        boss.setNoAi(false);
        boss.retune(BossTuning.legacy());
        boss.setAscensionTier(AscensionTier.IV);
        AiRuleTests.idle(boss);
        AiRuleTests.pin(boss, p);
        BossClock clock = BossClock.of(h, boss);
        int impact = 5 + boss.attack("rift_storm").impactTick() + 1;
        clock.at(5, () -> boss.forceAttack("rift_storm", p));
        clock.at(impact + 2, () -> h.assertFalse(boss.riftSpots().isEmpty(), "the rifts opened"));
        clock.at(impact + 200, () -> h.assertFalse(boss.riftSpots().isEmpty(), "open 200 ticks on at tier IV"));
        clock.at(impact + 250, () -> {
            boolean gone = boss.riftSpots().isEmpty();
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
            h.assertTrue(gone, "closed after 240 ticks");
            h.succeed();
        });
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method riftTicks()`.

- [ ] **Step 3: The Ender Colossus**

In `empire/EnderColossus.java`, in `openRifts`, replace `riftsUntil = now + RIFT_TICKS;` with `riftsUntil = now + riftTicks();`, and after `openRifts` add:

```java
    /** Ticks rift_storm's rifts stay open and fire ({@link #RIFT_TICKS}; x1.5 from tier IV on, B2a: CelestialBoss.hazardTicks). */
    public int riftTicks() {
        return hazardTicks(RIFT_TICKS);
    }
```

- [ ] **Step 4: The Astral Seraph**

In `stars/AstralSeraph.java`, replace the method `radiantWell` and `wellSpec` with:

```java
    private void radiantWell(BlockPos bottom) {
        Vec3 at = Vec3.atBottomCenterOf(bottom);
        int ticks = wellTicks();
        fx(wellSpec(at, ticks)); // a pool of light over the well's circle for its whole time (a late joiner gets it too)
        Hazard.start(this, Telegraph.circle(at, WELL_RADIUS), ticks, WELL_EVERY, e -> {
            if (inScene()) return;
            strikeHazard(e, WELL_DAMAGE);
            fx(Fx2.beam(e.position().add(0, 6, 0), e.position(), 0.5, 8).inner(0.16).color(GOLD)); // a shaft of its light comes down on whom it burns
        });
    }

    /** Ticks a radiant well lasts ({@link #WELL_TICKS}; x1.5 from tier IV on, B2a: CelestialBoss.hazardTicks). */
    public int wellTicks() {
        return hazardTicks(WELL_TICKS);
    }

    /** A radiant well's pool of light: over its circle, for its whole time at tier I. */
    public static Fx2.Spec wellSpec(Vec3 at) {
        return wellSpec(at, WELL_TICKS);
    }

    /** A radiant well's pool of light over its circle for {@code ticks}. */
    public static Fx2.Spec wellSpec(Vec3 at, int ticks) {
        return Fx2.pool(at, WELL_RADIUS, ticks).material(Fx2.Material.LIGHT).color(GOLD);
    }
```

(keep the javadoc above `radiantWell` as it is).

- [ ] **Step 5: The Nebula Leviathan**

In `stars/NebulaLeviathan.java`, in `startRifts`, replace

```java
        for (BlockPos p : riftSpots) {
            Vec3 at = Vec3.atBottomCenterOf(p.above());
            riftFx.add(fx(riftSpec(at))); // a swirl of nebula sinking into the rift for its whole time (late joiners get it)
```

with

```java
        int ticks = riftTicks();
        for (BlockPos p : riftSpots) {
            Vec3 at = Vec3.atBottomCenterOf(p.above());
            riftFx.add(fx(riftSpec(at, ticks))); // a swirl of nebula sinking into the rift for its whole time (late joiners get it)
```

and in the same loop `Hazard.start(this, Telegraph.circle(at, RIFT_RADIUS), RIFT_TICKS, RIFT_EVERY, e -> {` with `Hazard.start(this, Telegraph.circle(at, RIFT_RADIUS), ticks, RIFT_EVERY, e -> {`. Replace `riftSpec(Vec3 at)` with:

```java
    /** A rift's swirl: a small whirlpool of nebula on its circle for its whole time at tier I. */
    public static Fx2.Spec riftSpec(Vec3 at) {
        return riftSpec(at, RIFT_TICKS);
    }

    /** A rift's swirl on its circle for {@code ticks}. */
    public static Fx2.Spec riftSpec(Vec3 at, int ticks) {
        return Fx2.whirlpool(at, RIFT_RADIUS, ticks).material(Fx2.Material.NEBULA);
    }

    /** Ticks a nebula rift lasts before it is renewed ({@link #RIFT_TICKS}; x1.5 from tier IV on, B2a: CelestialBoss.hazardTicks). */
    public int riftTicks() {
        return hazardTicks(RIFT_TICKS);
    }
```

- [ ] **Step 6: The Sun Herald**

In `stars/SunHerald.java`, in `kindle`, replace both `ignitePatch(s, PATCH_RADIUS, PATCH_TICKS, ` with `ignitePatch(s, PATCH_RADIUS, patchTicks(), `; in `glob`, replace `ignitePatch(at, RAIN_FIRE_RADIUS, RAIN_FIRE_TICKS, false, false);` with `ignitePatch(at, RAIN_FIRE_RADIUS, rainFireTicks(), false, false);`. After `kindle` add:

```java
    /** Ticks a stage sun-fire patch burns ({@link #PATCH_TICKS}; x1.5 from tier IV on, B2a: CelestialBoss.hazardTicks). */
    public int patchTicks() {
        return hazardTicks(PATCH_TICKS);
    }

    /** Ticks heliacal_rise's rain leaves its sun fire burning ({@link #RAIN_FIRE_TICKS}; x1.5 from tier IV on). */
    public int rainFireTicks() {
        return hazardTicks(RAIN_FIRE_TICKS);
    }
```

(`BalanceTests.heraldSingleHitsInTheirBand` reflects over `*_DAMAGE` fields only: no new constant here.)

- [ ] **Step 7: The Void Sovereign**

In `abyss/VoidSovereign.java`:

In `collapseFx`, replace `COLLAPSE_RADIUS - 0.3, COLLAPSE_HOLD)` with `COLLAPSE_RADIUS - 0.3, collapseHold())`; in `caveIn`, replace `long until = level().getGameTime() + COLLAPSE_HOLD;` with `long until = level().getGameTime() + collapseHold();`, and after `caveIn` add:

```java
    /** Ticks a collapse pit stays open ({@link #COLLAPSE_HOLD}; x1.5 from tier IV on, B2a: CelestialBoss.hazardTicks). */
    public int collapseHold() {
        return hazardTicks(COLLAPSE_HOLD);
    }
```

After the constant line `public static final int THRONE_WARN = 40, THRONE_STEP = 72, THRONE_HOLD = 40, THRONE_RESTORE_EVERY = 20, THRONE_PULSE = 20;` add:

```java
    /** The throne's whole span at tier I: from its impact to the tick after its outermost ring is back (541). */
    public static final int THRONE_SPAN = THRONE_WARN + (THRONE_RINGS - 1) * THRONE_STEP + THRONE_HOLD
            + (THRONE_RINGS - 1) * THRONE_RESTORE_EVERY + 1;
```

In `ringRestoreAt`, replace `THRONE_HOLD` with `throneHold()`, and after `ringRestoreAt` add:

```java
    /**
     * Ticks every ring stays down at its tier: {@link #THRONE_HOLD}, and from tier IV on what makes the whole throne last
     * x1.5 ({@link #hazardTicks} of {@link #THRONE_SPAN}, B2a). The rings crumble and come back on their own beats; only
     * the hold with all of them down grows.
     */
    public int throneHold() {
        return THRONE_HOLD + hazardTicks(THRONE_SPAN) - THRONE_SPAN;
    }
```

(The outermost ring, k = 0, comes back last: `ringRestoreAt(0)` is the latest.)

- [ ] **Step 8: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_hazards:'`
Expected: `All 5 required tests passed :)`.

- [ ] **Step 9: Check the mutations**

Put `RIFT_TICKS` back into `openRifts`: `colossusRiftsLastLongerAtTierFour` must FAIL. Return `THRONE_HOLD` from `throneHold()`: `empireStarsAndVoidDurationsAtTierFour` must FAIL. Restore both.

- [ ] **Step 10: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1446 required tests passed :)`. The throne tests (`throneSurvivesAReload`, `ringsDueAfterALoadComeOneAtATime`, ...) run at tier I, where `throneHold()` is `THRONE_HOLD`.

- [ ] **Step 11: Record and commit**

In `docs/bosses2/BALANCE.md`, add this task's table, its throne and collapse paragraph and its "Not lengthened" paragraph to "#### Tier IV: longer hazards". Then:

```bash
git add src/main/java/com/celestialascent/empire/EnderColossus.java src/main/java/com/celestialascent/stars/AstralSeraph.java src/main/java/com/celestialascent/stars/NebulaLeviathan.java src/main/java/com/celestialascent/stars/SunHerald.java src/main/java/com/celestialascent/abyss/VoidSovereign.java src/main/java/com/celestialascent/test/LongerHazardsTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2a: tier IV, longer hazards of the Colossus, the three Star bosses and the Void Sovereign (its throne's hold)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 11: Tier V, the rage

**Files:**
- Create: `boss/ascension/Rage.java`
- Modify: `boss/CelestialBoss.java` (the field, `rage()`, `threatPace()`, `updateRage()`, its two call sites, `finishAttack`, `comboPace`, the NBT methods, `barColorNow`)
- Test: `test/RageTests.java`

The rage (spec §1): the first time health drops below 25 % at tier V, once (it never ends), a sound and particles, the boss bar red (the vanilla bar's colour here; the custom bar's fill in Task 12), and from then on threats come 20 % faster. Where the pace is applied today: `finishAttack` stores `ended.cooldownAt(tuning().attackPace())` (`CelestialBoss.java:1592`), the gap after an attack `BossTuning.pacedGap(base, tuning().attackPace())` (`:1615`), a combo's cooldown in `finishCombo` (`comboPace`, Task 7). In rage the threats take `tuning().attackPace() x 0.8` (`AscensionTier.threatPace`); an attack with a floored cooldown (`BossAttack.hasCooldownFloor`: the heals and shields of B1 decision 25) keeps `cooldownAt(tuning().attackPace())`, so under Relaxed it stays at 750 rather than dropping to 600 (`AscensionTier.cooldownAfter`). `BossTuning.pacedGap` keeps its floor: never below 20 ticks, never a shorter gap shortened, so the 12- and 6-tick gaps of stages 2 and 3 stay. The Colossus's `crystalsGone` re-arms its floored crystals with `cooldownAt(tuning().attackPace())`: unchanged, as it should be. Health can drop below a quarter in `actuallyHurt` (a hit) or otherwise (a command): both call sites check.

- [ ] **Step 1: Write the failing tests**

Create `test/RageTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Tier V's rage (B2a spec §1): once below a quarter of its health; threats 20 % faster, defences at their value. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RageTests {
    private RageTests() {}

    static final String RAGE = "b2a_rage";

    /** A small hit with no attacker (no poise): below the 8 % cap, past the boss's hurt immunity. */
    static void nick(CelestialBoss b) {
        b.invulnerableTime = 0;
        b.hurt(b.damageSources().generic(), b.getMaxHealth() * 0.02f);
    }

    /** Every boss: no rage at tier IV below a quarter; at tier V the next hit below it starts the rage and turns the bar red. */
    @GameTest(template = CoreTests.FLOOR, batch = RAGE, timeoutTicks = 100)
    public static void everyBossRagesBelowAQuarterAtTierFive(GameTestHelper h) {
        for (String boss : BossReference.BOSSES) {
            EntityType<?> type = EarlierMovesTests.type(boss);
            @SuppressWarnings("unchecked")
            CelestialBoss b = MoreAddsTests.inStage(h, (EntityType<CelestialBoss>) type, 2, new BlockPos(8, 1, 11));
            b.retune(BossTuning.legacy().withPerPlayer(0)); // no safety net to hold the nick back
            b.setAscensionTier(AscensionTier.IV);
            b.setHealth(b.getMaxHealth() * 0.26f);
            nick(b);
            h.assertTrue(b.getHealth() < b.getMaxHealth() * 0.25f, boss + ": below a quarter");
            h.assertFalse(b.rage(), boss + ": no rage at tier IV");
            b.setAscensionTier(AscensionTier.V);
            h.assertFalse(b.rage(), boss + ": not before a hit (or its AI step) sees it");
            nick(b);
            h.assertTrue(b.rage(), boss + ": rage at tier V");
            CoreTests.eq(h, BossEvent.BossBarColor.RED, b.barColorNow(), boss + ": the bar turns red");
            b.discard();
        }
        h.succeed();
    }

    /** The rage starts once and stays (healed above a quarter too); it is saved; a fresh boss has none. */
    @GameTest(template = CoreTests.FLOOR, batch = RAGE, timeoutTicks = 100)
    public static void rageStaysAndIsSaved(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.retune(BossTuning.legacy().withPerPlayer(0));
        boss.setAscensionTier(AscensionTier.V);
        h.assertFalse(boss.rage(), "none at full health");
        boss.setHealth(boss.getMaxHealth() * 0.24f);
        nick(boss);
        h.assertTrue(boss.rage(), "below a quarter");
        boss.setHealth(boss.getMaxHealth());
        h.assertTrue(boss.rage(), "once begun it stays");
        CompoundTag tag = boss.saveWithoutId(new CompoundTag());
        h.assertTrue(tag.getBoolean("Rage"), "saved");
        FrostTitan back = Titans.FROST_TITAN.get().create(h.getLevel());
        back.load(tag);
        h.assertTrue(back.rage(), "loaded");
        CoreTests.eq(h, BossEvent.BossBarColor.RED, back.barColorNow(), "its bar red after a load");
        boss.discard();
        h.succeed();
    }

    /**
     * In rage a threat's cooldown and the gap after it take the pace x0.8, a defence's cooldown its own: the Magma
     * Titan's meteor (110) and its obsidian shell (600, floored), at Standard and under Relaxed's 1.25.
     */
    @GameTest(template = CoreTests.FLOOR, batch = RAGE, timeoutTicks = 100)
    public static void rageQuickensThreatsNotDefences(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        MagmaTitan boss = MoreAddsTests.inStage(h, Titans.MAGMA_TITAN.get(), 0, new BlockPos(8, 1, 11));
        boss.retune(BossTuning.legacy().withPerPlayer(0));
        boss.setAscensionTier(AscensionTier.V);
        boss.setHealth(boss.getMaxHealth() * 0.2f);
        nick(boss);
        h.assertTrue(boss.rage(), "in rage");
        BossAttack meteor = boss.attack("meteor"), shell = boss.attack("obsidian_shell");
        boss.forceAttack(meteor, p);
        boss.abortAttack();
        CoreTests.eq(h, 88, boss.cooldownLeft(meteor), "a threat in rage at Standard: 110 x 0.8");
        CoreTests.eq(h, 20, boss.globalCooldownLeft(), "the gap after it keeps its floor of 20");
        boss.forceAttack(shell, p);
        boss.abortAttack();
        CoreTests.eq(h, 600, boss.cooldownLeft(shell), "a defence keeps its value");
        boss.retune(BossTuning.legacy().withPerPlayer(0).withAttackPace(1.25));
        h.assertTrue(boss.rage(), "a retune keeps the rage");
        boss.forceAttack(meteor, p);
        boss.abortAttack();
        CoreTests.eq(h, 110, boss.cooldownLeft(meteor), "a threat in rage under Relaxed: 1.25 x 0.8 = 1");
        CoreTests.eq(h, 20, boss.globalCooldownLeft(), "the gap: 20 x 1.25 x 0.8 (25 without the rage)");
        boss.forceAttack(shell, p);
        boss.abortAttack();
        CoreTests.eq(h, 750, boss.cooldownLeft(shell), "a defence keeps Relaxed's 750");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /** In rage a combo's cooldown takes the pace x0.8 too (a gated test boss: no tier III fallback on top). */
    @GameTest(template = CoreTests.FLOOR, batch = RAGE, timeoutTicks = 100)
    public static void rageQuickensCombos(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        TestBoss boss = new TestBoss(h.getLevel());
        Vec3 at = h.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(8, 1, 10)));
        boss.moveTo(at.x, at.y, at.z, 180, 0);
        boss.skipIntro();
        boss.setNoAi(true);
        h.getLevel().addFreshEntity(boss);
        boss.retune(BossTuning.legacy().withPerPlayer(0));
        boss.addAttack(BossAttack.of("rage_jab").range(0, 10).windup(2).active(2).noAnimation());
        boss.addAttack(BossAttack.of("rage_gate").phase(1).range(0, 10).windup(2).active(2).noAnimation());
        BossCombo combo = BossCombo.of("rage_combo", "test_swipe", "rage_jab").cooldown(200).range(0, 10);
        boss.addCombo(combo);
        boss.setAscensionTier(AscensionTier.V);
        boss.forceCombo(combo, p);
        boss.abortAttack();
        CoreTests.eq(h, 200, boss.cooldownLeft(combo), "before the rage");
        boss.setHealth(boss.getMaxHealth() * 0.2f);
        nick(boss);
        h.assertTrue(boss.rage(), "in rage");
        boss.forceCombo(combo, p);
        boss.abortAttack();
        CoreTests.eq(h, 160, boss.cooldownLeft(combo), "in rage: 200 x 0.8");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method rage()`.

- [ ] **Step 3: The rage's burst**

Create `boss/ascension/Rage.java`:

```java
package com.celestialascent.boss.ascension;

import com.celestialascent.boss.CelestialBoss;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** The start of a tier V boss's rage (B2a spec §1): a roar and a ring of red at its feet, once. */
public final class Rage {
    private Rage() {}

    /** The rage's red (0xRRGGBB): the custom bar's fill (BossBarOverlay) and the burst. */
    public static final int RED = 0xE0302A;

    public static void start(CelestialBoss boss, ServerLevel sl) {
        boss.playSound(SoundEvents.RAVAGER_ROAR, 3f, 0.6f);
        Vec3 c = boss.position();
        double r = boss.getBbWidth() / 2 + 1.0;
        DustParticleOptions red = new DustParticleOptions(new Vector3f(((RED >> 16) & 255) / 255f, ((RED >> 8) & 255) / 255f,
                (RED & 255) / 255f), 2.0f);
        int n = 24 + (int) (r * 6);
        for (int k = 0; k < n; k++) {
            double a = Math.PI * 2 * k / n;
            sl.sendParticles(red, c.x + Math.cos(a) * r, c.y + 0.3, c.z + Math.sin(a) * r, 1, 0.05, 0.3, 0.05, 0);
        }
        sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, c.x, c.y + boss.getBbHeight() + 0.5, c.z, 3, 0.6, 0.2, 0.6, 0);
    }
}
```

- [ ] **Step 4: The rage on the boss**

In `boss/CelestialBoss.java`:

After the field `private BossTuning tiered;` (Task 5) add:

```java
    /**
     * Whether it is in its rage (B2a spec §1, tier V): from the first time its health dropped below a quarter, for good.
     * Saved ("Rage").
     */
    private boolean rage;
```

After `setAscensionTier` (Task 5) add:

```java
    /** Whether its rage is on: begun, and its tier still V (tiers on). */
    public boolean rage() {
        return rage && activeTier().rage();
    }

    /** The pace of its threats now: its tuning's attack pace, x0.8 in rage ({@link AscensionTier#threatPace}). */
    private double threatPace() {
        return AscensionTier.threatPace(tuning().attackPace(), rage());
    }

    /** Its rage begins the first time its health is below {@link AscensionTier#RAGE_SHARE} at tier V: roar, red burst, red bar. */
    private void updateRage() {
        if (rage || level().isClientSide || !activeTier().rage() || isDeadOrDying()
                || getHealth() >= getMaxHealth() * AscensionTier.RAGE_SHARE) return;
        rage = true;
        bossEvent.setColor(BossEvent.BossBarColor.RED);
        if (level() instanceof ServerLevel sl) com.celestialascent.boss.ascension.Rage.start(this, sl);
        syncBar();
    }

    /** The vanilla boss bar's colour now: its own, red in rage (a GameTest hook). */
    public BossEvent.BossBarColor barColorNow() {
        return bossEvent.getColor();
    }
```

In `customServerAiStep`, replace

```java
        int newPhase = phaseFor(getHealth() / getMaxHealth(), phaseThresholds());
        if (newPhase > phase()) beginPhase(newPhase);
```

with

```java
        int newPhase = phaseFor(getHealth() / getMaxHealth(), phaseThresholds());
        if (newPhase > phase()) beginPhase(newPhase);
        updateRage(); // health set some other way than a hit (a command) still starts it
```

In `actuallyHurt`, replace

```java
        super.actuallyHurt(src, amount);
        if (level().isClientSide) return;
```

with

```java
        super.actuallyHurt(src, amount);
        if (level().isClientSide) return;
        updateRage();
```

In `finishAttack`, replace `cooldowns.put(ended.baseId(), ended.cooldownAt(tuning().attackPace()));` with:

```java
        // Its cooldown at the tuning's pace; in rage a threat's x0.8, a defence's (a floored cooldown) its own (B2a).
        cooldowns.put(ended.baseId(), AscensionTier.cooldownAfter(ended, tuning().attackPace(), rage()));
```

and `globalCooldown = BossTuning.pacedGap(phase() >= 2 ? 6 : phase() == 1 ? 12 : 20, tuning().attackPace());` with:

```java
        globalCooldown = BossTuning.pacedGap(phase() >= 2 ? 6 : phase() == 1 ? 12 : 20, threatPace());
```

In `comboPace()` (Task 7), replace `double pace = tuning().attackPace();` with `double pace = threatPace();` and its javadoc's first clause with "its threats' pace ({@link #threatPace()}: in rage x0.8)".

In `addAdditionalSaveData`, after the `AscensionTier` line (Task 5) add `if (rage) tag.putBoolean("Rage", true);`. In `readAdditionalSaveData`, after `tiered = null;` (Task 5) add:

```java
        rage = tag.getBoolean("Rage");
        bossEvent.setColor(rage ? BossEvent.BossBarColor.RED : barColor());
```

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_rage:'`
Expected: `All 4 required tests passed :)`.

- [ ] **Step 6: Check the mutations**

Make `threatPace()` return `tuning().attackPace()`: `rageQuickensThreatsNotDefences` (the Relaxed gap) and `rageQuickensCombos` must FAIL. Store `ended.cooldownAt(AscensionTier.threatPace(tuning().attackPace(), rage()))` for every attack: `rageQuickensThreatsNotDefences` must FAIL on the shell under Relaxed (600, not 750). Remove `updateRage()` from `actuallyHurt`: `everyBossRagesBelowAQuarterAtTierFive` must FAIL. Restore all.

- [ ] **Step 7: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1450 required tests passed :)`. B1's `AttackPaceTests` run at tier I without rage: unchanged.

- [ ] **Step 8: Record and commit**

In `docs/bosses2/BALANCE.md`, under "### Per-boss reinforcements", add "#### Tier V: the rage" with this task's first paragraph. Then:

```bash
git add src/main/java/com/celestialascent/boss/ascension/Rage.java src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/test/RageTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2a: tier V, the rage below a quarter of its health (threats x0.8, defences at their value, the bar red)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 12: The bar's tier and rage, the intro card's tier line, protocol 8

**Files:**
- Modify: `boss/BossStagePayload.java` (tier, rage flag), `boss/BossScenePayload.java` (tier), `boss/CelestialBoss.java` (`refreshBarName`, `sendStage`, `sendScene`), `client/BossBarOverlay.java`, `client/SceneOverlay.java`, `datagen/LangGen.java`, `datagen/LangGenDe.java`, `test/DifficultyVisibilityTests.java` (its payload test's new fields)
- Generated: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json`
- Test: `test/AscensionBarTests.java`

What players see (spec §1): the boss bar's name carries the tier as a Roman numeral after the name and the Finale star ("Frost Titan IV", "Frost Titan ✦ IV"; tier I shows nothing); the intro card shows "Tier IV · Besieging" / "Stufe IV · Bedrängend" above the boss's name, in the full intro and the veterans' 40-tick one alike (the card is the same, `SceneOverlay.card`); in rage the custom bar's fill is red (`Rage.RED`). The server's vanilla bar gets the same name (vanilla clients, `refreshBarName`). The client knows a boss's tier only from the payloads: `BossStagePayload` gains the tier (VarInt) and the rage flag (bit 8 of its flags byte), `BossScenePayload` the tier (its sixth and last composite field). The protocol is already `"8"` (Task 4, whose comment names these fields).

- [ ] **Step 1: Write the failing tests**

Create `test/AscensionBarTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.BossScenePayload;
import com.celestialascent.boss.BossStagePayload;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.titans.FrostTitan;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** What players see of a tier (B2a spec §1): the bar's numeral after the name and the star, the payloads' fields. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionBarTests {
    private AscensionBarTests() {}

    static final String BAR = "b2a_bar";

    /** The stage payload carries the tier and the rage flag with the three other flags, in every combination. */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void stagePayloadCarriesTierAndRage(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        for (int flags = 0; flags < 16; flags++) {
            for (int tier = 1; tier <= AscensionTier.MAX; tier++) {
                BossStagePayload m = new BossStagePayload(UUID.randomUUID(), frost, 2, 0x7FE6F5, (flags & 1) != 0, (flags & 2) != 0,
                        (flags & 4) != 0, tier, (flags & 8) != 0);
                ByteBuf buf = Unpooled.buffer();
                BossStagePayload.STREAM_CODEC.encode(buf, m);
                CoreTests.eq(h, m, BossStagePayload.STREAM_CODEC.decode(buf), "round trip, flags " + flags + ", tier " + tier);
                CoreTests.eq(h, 0, buf.readableBytes(), "the decode reads the whole payload");
                buf.release();
            }
        }
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void scenePayloadCarriesTheTier(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        for (int tier = 1; tier <= AscensionTier.MAX; tier++) {
            BossScenePayload m = new BossScenePayload(42, frost, BossScene.INTRO.ordinal(), 0, 120, tier);
            ByteBuf buf = Unpooled.buffer();
            BossScenePayload.STREAM_CODEC.encode(buf, m);
            CoreTests.eq(h, m, BossScenePayload.STREAM_CODEC.decode(buf), "round trip, tier " + tier);
            CoreTests.eq(h, 0, buf.readableBytes(), "the decode reads the whole payload");
            buf.release();
        }
        h.succeed();
    }

    /** The vanilla bar's name: the numeral after the name and after the Finale star; nothing at tier I. */
    @GameTest(template = CoreTests.FLOOR, batch = BAR)
    public static void barNameCarriesTheTier(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.retune(BossTuning.forPreset(Preset.STANDARD));
        String plain = boss.barName().getString();
        h.assertFalse(plain.endsWith(" I"), "tier I shows no numeral: " + plain);
        boss.setAscensionTier(AscensionTier.IV);
        String four = boss.barName().getString();
        h.assertTrue(four.endsWith(" IV"), "tier IV after the name: " + four);
        boss.retune(BossTuning.forPreset(Preset.FINALE));
        String star = boss.barName().getString();
        h.assertTrue(star.endsWith(" ✦ IV"), "the numeral after the Finale star: " + star);
        boss.discard();
        h.succeed();
    }
}
```

In `test/DifficultyVisibilityTests.java`, in `stagePayloadCarriesTheFinaleFlag`, replace the payload's construction with

```java
            BossStagePayload m = new BossStagePayload(UUID.randomUUID(), frost, 2, 0x7FE6F5, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0,
                    1, false);
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `constructor BossStagePayload in record BossStagePayload cannot be applied to given types`.

- [ ] **Step 3: The payloads**

Replace `boss/BossStagePayload.java` with:

```java
package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * Server to client: which boss a boss bar belongs to, its stage, whether it is exhausted (staggered), whether the server
 * plays Modpack Finale (B1: a star after the name), its Ascension tier (B2a: a numeral after the name and the star) and
 * whether it rages (B2a: a red fill), for the custom boss bar; {@code announce} plays the stage banner because the boss has
 * just evolved. Sent when the player starts seeing the boss, when it evolves, when a stagger begins or ends, when the
 * preset or its tier changes and when its rage begins. The four flags travel in one byte, the tier as a VarInt.
 */
public record BossStagePayload(UUID bar, ResourceLocation boss, int stage, int color, boolean announce, boolean staggered,
                               boolean finale, int tier, boolean rage) implements CustomPacketPayload {
    public static final Type<BossStagePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "boss_stage"));
    public static final StreamCodec<ByteBuf, BossStagePayload> STREAM_CODEC = StreamCodec.of(BossStagePayload::write, BossStagePayload::read);

    private static void write(ByteBuf buf, BossStagePayload m) {
        UUIDUtil.STREAM_CODEC.encode(buf, m.bar);
        ResourceLocation.STREAM_CODEC.encode(buf, m.boss);
        ByteBufCodecs.VAR_INT.encode(buf, m.stage);
        ByteBufCodecs.INT.encode(buf, m.color);
        buf.writeByte((m.announce ? 1 : 0) | (m.staggered ? 2 : 0) | (m.finale ? 4 : 0) | (m.rage ? 8 : 0));
        ByteBufCodecs.VAR_INT.encode(buf, m.tier);
    }

    private static BossStagePayload read(ByteBuf buf) {
        UUID bar = UUIDUtil.STREAM_CODEC.decode(buf);
        ResourceLocation boss = ResourceLocation.STREAM_CODEC.decode(buf);
        int stage = ByteBufCodecs.VAR_INT.decode(buf);
        int color = ByteBufCodecs.INT.decode(buf);
        int flags = buf.readByte();
        int tier = ByteBufCodecs.VAR_INT.decode(buf);
        return new BossStagePayload(bar, boss, stage, color, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0, tier, (flags & 8) != 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BossStagePayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> com.celestialascent.client.BossBarOverlay.accept(msg)); // only ever runs on the client
    }
}
```

In `boss/BossScenePayload.java`, add to the javadoc's parameters `@param tier the boss's Ascension tier (1 to 5): the intro card's tier line from II on (B2a)`, and replace the record header and codec with:

```java
public record BossScenePayload(int entity, ResourceLocation boss, int scene, int stage, int length, int tier) implements CustomPacketPayload {
    public static final Type<BossScenePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "boss_scene"));
    public static final StreamCodec<ByteBuf, BossScenePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BossScenePayload::entity,
            ResourceLocation.STREAM_CODEC, BossScenePayload::boss,
            ByteBufCodecs.VAR_INT, BossScenePayload::scene,
            ByteBufCodecs.VAR_INT, BossScenePayload::stage,
            ByteBufCodecs.VAR_INT, BossScenePayload::length,
            ByteBufCodecs.VAR_INT, BossScenePayload::tier,
            BossScenePayload::new);
```

(its javadoc's remark that `BossStagePayload` "already has more fields than a StreamCodec composite takes (six)" stays true).

- [ ] **Step 4: The boss's side**

In `boss/CelestialBoss.java`:

Next to the field `finaleShown` add:

```java
    /** The tier its bar's name shows now ({@link #refreshBarName} records it), so a scaling update notices the switch. */
    private AscensionTier barTier = AscensionTier.I;
```

Replace `refreshBarName` with:

```java
    private void refreshBarName() {
        Component stage = stageName();
        MutableComponent name = Component.empty().append(getDisplayName());
        finaleShown = finaleMarked();
        AscensionTier tier = activeTier();
        barTier = tier;
        if (finaleShown) name.append(Component.literal(" ✦").withColor(stageColor())); // Modpack Finale (B1)
        if (tier != AscensionTier.I) name.append(Component.literal(" " + tier.roman()).withColor(stageColor())); // its tier (B2a)
        if (stage != null) name.append(Component.literal(" · ").withColor(0xAAAAAA)).append(stage.copy().withColor(stageColor()));
        bossEvent.setName(name);
    }
```

In `updateScaling`, replace the line `if (finaleMarked() != finaleShown) { // the preset changed: rename the bar (which records it) and resend the flag` with:

```java
        if (finaleMarked() != finaleShown || activeTier() != barTier) { // the preset or the tier (its switch) changed: rename, resend
```

In `sendStage`, replace the payload with:

```java
                new BossStagePayload(bossEvent.getId(), bossId(), phase(), stageColor(), announce, isStaggered(), finaleMarked(),
                        activeTier().number, rage()));
```

and in its javadoc "the exhaustion and the Finale star" with "the exhaustion, the Finale star, its tier and its rage". In `sendScene`, replace the payload with:

```java
                new BossScenePayload(getId(), bossId(), scene().ordinal(), phase(), left, activeTier().number));
```

- [ ] **Step 5: The client's side**

In `client/BossBarOverlay.java`:

Replace the record `Info` with:

```java
    private record Info(ResourceLocation boss, int stage, int color, long changedAt, boolean staggered, boolean finale, int tier,
                        boolean rage) {}
```

and in `accept` the `BARS.put(...)` with:

```java
        BARS.put(m.bar(), new Info(m.boss(), m.stage(), m.color(), changed ? now : old == null ? Long.MIN_VALUE / 2 : old.changedAt(), m.staggered(),
                m.finale(), m.tier(), m.rage()));
```

In `bossBar`, replace

```java
        if (info.finale()) name.append(" ✦"); // Modpack Finale (B1)
```

with

```java
        if (info.finale()) name.append(" ✦"); // Modpack Finale (B1)
        if (info.tier() >= 2) name.append(" " + com.celestialascent.boss.ascension.AscensionTier.roman(info.tier())); // its tier (B2a)
```

and the fill's `tint(g, info.color(), 1f);` right before `g.blit(TEX, x + 3, y + 3, 0, 16, filled, FILL_H, TW, TH);` with:

```java
        tint(g, info.rage() ? com.celestialascent.boss.ascension.Rage.RED : info.color(), 1f); // red in its rage (B2a)
```

Add to the class javadoc: "a numeral after the star for an Ascension tier from II on, and a red fill while a tier V boss rages (B2a)."

In `client/SceneOverlay.java`, add the field `private static int tier = 1;` next to `stage, length`, set it in `accept` after `length = m.length();` with `tier = m.tier();`, and in `card` replace the INTRO case with:

```java
            case INTRO -> {
                // Its Ascension tier above its name from II on, in the full intro and the veterans' short one (B2a).
                if (tier >= 2) above = com.celestialascent.boss.ascension.AscensionTier.of(tier).title();
                main = upper(name);
                below = Component.translatable("boss." + ns + "." + path + ".epithet");
            }
```

- [ ] **Step 6: The texts**

In `datagen/LangGen.java`, add the call `ascension();` after `difficulty();` in `addTranslations`, and the method at the end of the class:

```java
    // ---- B2a: Ascension tiers ----

    private void ascension() {
        add("ascension.celestialascent.tier.2", "Empowered");
        add("ascension.celestialascent.tier.3", "Unbound");
        add("ascension.celestialascent.tier.4", "Besieging");
        add("ascension.celestialascent.tier.5", "Relentless");
        add("ascension.celestialascent.tier_line", "Tier %s · %s");
        add("ascension.celestialascent.tier_plain", "Tier %s");
        add("ascension.celestialascent.cost.none", "no extra cost");
        add("ascension.celestialascent.cost.seal", "1 seal");
        add("ascension.celestialascent.cost.splitter", "1 splitter");
        add("ascension.celestialascent.cost.splitters", "%s splitters");
    }
```

In `datagen/LangGenDe.java`, add the call `ascension();` after `difficulty();` in the static block, and the method at the end of the class:

```java
    // ---- B2a: Ascension tiers ----

    private static void ascension() {
        de("ascension.celestialascent.tier.2", "Erstarkt");
        de("ascension.celestialascent.tier.3", "Entfesselt");
        de("ascension.celestialascent.tier.4", "Bedrängend");
        de("ascension.celestialascent.tier.5", "Unerbittlich");
        de("ascension.celestialascent.tier_line", "Stufe %s · %s");
        de("ascension.celestialascent.tier_plain", "Stufe %s");
        de("ascension.celestialascent.cost.none", "keine Zusatzkosten");
        de("ascension.celestialascent.cost.seal", "1 Aufstiegssiegel"); // "Siegel" alone would read as a sigil (Frostsiegel)
        de("ascension.celestialascent.cost.splitter", "1 Aufstiegssplitter"); // "Splitter" alone: the Titanensplitter
        de("ascension.celestialascent.cost.splitters", "%s Aufstiegssplitter");
    }
```

Then run `./gradlew runData` and check `git status --short`: only the two lang files besides this task's sources.

- [ ] **Step 7: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_(pure|bar):|stagepayloadcarriesthefinaleflag'`
Expected: `All 17 required tests passed :)` (15 pure, 1 in `b2a_bar`, B1's payload test).

- [ ] **Step 8: Check the mutation**

Drop the tier line from `refreshBarName`: `barNameCarriesTheTier` must FAIL. Restore it.

- [ ] **Step 9: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1453 required tests passed :)`.

- [ ] **Step 10: Commit**

```bash
git add src/main/java/com/celestialascent/boss/BossStagePayload.java src/main/java/com/celestialascent/boss/BossScenePayload.java src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/client/BossBarOverlay.java src/main/java/com/celestialascent/client/SceneOverlay.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/AscensionBarTests.java src/main/java/com/celestialascent/test/DifficultyVisibilityTests.java src/generated/resources/assets/celestialascent/lang/en_us.json src/generated/resources/assets/celestialascent/lang/de_de.json
git commit -F - <<'EOF'
B2a: the tier on the boss bar and the intro card, the red bar in rage (payload fields, protocol 8)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 3: items, wins and the summoning blocks

### Task 13: The Ascension Seal and the Ascension Splitter

**Files:**
- Create: `boss/ascension/AscensionItems.java`, `boss/ascension/SplitterItem.java`, `client/AscensionClient.java`, `tools/art/gen_ascension.py`
- Create (the script writes them): `src/main/resources/assets/celestialascent/textures/item/ascension_seal.png`, `ascension_splitter.png`, `ascension_splitter_crystal.png`, `textures/block/ascension_trophy_plinth.png`, `ascension_trophy_frame.png` (the trophy's, used from Task 14)
- Modify: `CelestialAscent.java` (`AscensionItems.init()`), `datagen/RecipeGen.java`, `datagen/ItemTagGen.java`, `datagen/ItemModelGen.java`, `datagen/LangGen.java`, `datagen/LangGenDe.java`
- Generated: the lang files, `data/celestialascent/recipe/ascension_seal.json`, its advancement, `data/celestialascent/tags/item/ascension_cores.json`, `assets/celestialascent/models/item/ascension_seal.json`, `ascension_splitter.json`, `data/celestialascent/pe_custom_conversions/celestialascent.json`
- Test: `test/AscensionItemsTests.java`

The spec (§2, Items): the Ascension Seal (`ascension_seal`, one item for all bosses), crafted shapeless from one boss core and 4 gold ingots, "boss core" being the item tag `celestialascent:ascension_cores` (the four titan cores, the Colossus Core, the Dormant Star Core, the Void Heart; the Sentinel's drops are too common); the Ascension Splitter (`ascension_splitter`), one item with a boss component, ten variants, each tinted in its boss's colour (`CelestialBoss.accentColor`) and named after the boss. The splitter is a dropped item, so it gets a fixed EMC like the cores (`Emc.set`, `EmcTests.craftingNeverCreatesEmc` wants every item of ours to have one); the seal takes its EMC from its recipe. The creative tab shows the plain splitter and its ten variants after it (`CAReg.TAB_EXTRAS`), which is also what JEI lists (Task 20 registers the subtype).

- [ ] **Step 1: Write the failing tests**

Create `test/AscensionItemsTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.core.CAReg;
import com.celestialascent.empire.Empire;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.Titans;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The Ascension items (B2a spec §2, Items): the seal and its recipe, the cores' tag, the splitter of each boss. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionItemsTests {
    private AscensionItemsTests() {}

    static final String ITEMS = "b2a_items";

    static List<Item> cores() {
        List<Item> out = new ArrayList<>();
        for (Element e : Element.values()) out.add(Titans.CORES.get(e).get());
        out.add(Empire.COLOSSUS_CORE.get());
        out.add(Stars.DORMANT_STAR_CORE.get());
        out.add(Abyss.VOID_HEART.get());
        return out;
    }

    private static CraftingInput grid(ItemStack... items) {
        List<ItemStack> all = new ArrayList<>(List.of(items));
        while (all.size() < 9) all.add(ItemStack.EMPTY);
        return CraftingInput.of(3, 3, all);
    }

    /** One boss core and four gold ingots, shapeless, make a seal; a Sentinel drop or three gold do not. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void sealFromAnyCoreAndFourGold(GameTestHelper h) {
        var found = h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ascension_seal"));
        h.assertTrue(found.isPresent(), "the seal's recipe");
        RecipeHolder<?> holder = found.get();
        h.assertTrue(holder.value() instanceof CraftingRecipe, "a crafting recipe");
        CraftingRecipe recipe = (CraftingRecipe) holder.value();
        ItemStack gold = new ItemStack(Items.GOLD_INGOT);
        for (Item core : cores()) {
            CraftingInput in = grid(gold, new ItemStack(core), gold.copy(), gold.copy(), gold.copy());
            h.assertTrue(recipe.matches(in, h.getLevel()), "a seal from " + BuiltInRegistries.ITEM.getKey(core));
            h.assertTrue(recipe.assemble(in, h.getLevel().registryAccess()).is(AscensionItems.SEAL.get()), "makes a seal");
        }
        h.assertFalse(recipe.matches(grid(new ItemStack(Empire.IMPERIAL_PLATING.get()), gold, gold.copy(), gold.copy(), gold.copy()),
                h.getLevel()), "not from the Sentinel's plating");
        h.assertFalse(recipe.matches(grid(new ItemStack(Titans.CORES.get(Element.FROST).get()), gold, gold.copy(), gold.copy()),
                h.getLevel()), "not with three gold");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void coresTagHoldsTheSevenCores(GameTestHelper h) {
        for (Item core : cores()) h.assertTrue(new ItemStack(core).is(AscensionItems.ASCENSION_CORES), BuiltInRegistries.ITEM.getKey(core) + " is a core");
        h.assertFalse(new ItemStack(Empire.IMPERIAL_PLATING.get()).is(AscensionItems.ASCENSION_CORES), "the Sentinel's plating is no core");
        h.assertFalse(new ItemStack(Empire.ENDER_GEAR.get()).is(AscensionItems.ASCENSION_CORES), "nor its gears");
        CoreTests.eq(h, 7, BuiltInRegistries.ITEM.getTag(AscensionItems.ASCENSION_CORES).map(t -> t.size()).orElse(0), "seven cores");
        h.succeed();
    }

    /** A splitter carries its boss and is named after it; the plain item keeps its own name. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void splitterOfABoss(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        ItemStack s = AscensionItems.splitter(frost, 3);
        CoreTests.eq(h, 3, s.getCount(), "count");
        CoreTests.eq(h, frost, AscensionItems.bossOf(s), "its boss");
        TranslatableContents name = (TranslatableContents) s.getHoverName().getContents();
        CoreTests.eq(h, "item.celestialascent.ascension_splitter.boss", name.getKey(), "named after its boss");
        CoreTests.eq(h, "entity.celestialascent.frost_titan", ((TranslatableContents) ((net.minecraft.network.chat.Component) name.getArgs()[0])
                .getContents()).getKey(), "the boss's name");
        TranslatableContents plain = (TranslatableContents) new ItemStack(AscensionItems.SPLITTER.get()).getHoverName().getContents();
        CoreTests.eq(h, "item.celestialascent.ascension_splitter", plain.getKey(), "a splitter of no boss");
        h.assertTrue(AscensionItems.bossOf(new ItemStack(AscensionItems.SPLITTER.get())) == null, "no boss");
        h.succeed();
    }

    /** The creative tab (and so JEI) shows the ten splitters, in ladder order, right after the plain one. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void tabShowsTheTenSplitters(GameTestHelper h) {
        List<Supplier<ItemStack>> extras = CAReg.TAB_EXTRAS.get(AscensionItems.SPLITTER);
        h.assertTrue(extras != null, "variants after the splitter");
        CoreTests.eq(h, 10, extras.size(), "one per boss");
        for (int i = 0; i < 10; i++) {
            CoreTests.eq(h, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, BossReference.BOSSES.get(i)),
                    AscensionItems.bossOf(extras.get(i).get()), "variant " + i);
        }
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class AscensionItems`.

- [ ] **Step 3: The items**

Create `boss/ascension/SplitterItem.java`:

```java
package com.celestialascent.boss.ascension;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The Ascension Splitter (B2a spec §2): one item, its boss in the component {@code celestialascent:ascension_boss}, named
 * after it ("Ascension Splitter (Frost Titan)") and tinted in its colour (client.AscensionClient). What higher tiers cost
 * and what Evolution 2.0 (sub-project C) will consume; B2 only makes and drops it.
 */
public class SplitterItem extends Item {
    public SplitterItem(Properties props) {
        super(props);
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation boss = AscensionItems.bossOf(stack);
        if (boss == null) return super.getName(stack);
        return Component.translatable("item.celestialascent.ascension_splitter.boss",
                Component.translatable("entity." + boss.getNamespace() + "." + boss.getPath()));
    }
}
```

Create `boss/ascension/AscensionItems.java`:

```java
package com.celestialascent.boss.ascension;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.compat.Emc;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.Content;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The Ascension tiers' items and components (B2a spec §2, Items). */
public final class AscensionItems {
    private AscensionItems() {}

    /** Whose a splitter or a trophy is: the boss's id (its entity type's id). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> BOSS =
            CAReg.COMPONENTS.registerComponentType("ascension_boss", b -> b.persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC));
    /** A trophy's tier (2 to 5), and the tier selected on an Abyssal Beacon (2 to 5; none: I). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> TIER =
            CAReg.COMPONENTS.registerComponentType("ascension_tier", b -> b.persistent(Codec.intRange(1, AscensionTier.MAX)).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** The boss cores a seal is made from: the four titan cores, the Colossus Core, the Dormant Star Core, the Void Heart. */
    public static final TagKey<Item> ASCENSION_CORES = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ascension_cores"));

    /** What every summon from tier II on costs (one), crafted from a boss core and four gold ingots. */
    public static final DeferredItem<Item> SEAL = Content.item("ascension_seal", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));
    /** Each boss's splitter (its boss in {@link #BOSS}): won from tier II on, spent from tier III on. */
    public static final DeferredItem<SplitterItem> SPLITTER = Content.customItem("ascension_splitter",
            () -> new SplitterItem(new Item.Properties().rarity(Rarity.RARE)));

    static {
        // The creative tab, and JEI with it, show the ten bosses' splitters after the plain one.
        List<Supplier<ItemStack>> variants = new ArrayList<>();
        for (String boss : BossReference.BOSSES) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss);
            variants.add(() -> splitter(id, 1));
        }
        CAReg.TAB_EXTRAS.put(SPLITTER, List.copyOf(variants));
        Emc.set(SPLITTER, 10_000_000); // a dropped item, as the cores (the seal takes its value from its recipe)
    }

    /** Loads the class (its registrations) and the attachment: from the mod's constructor. */
    public static void init() {
        AscensionProgress.TYPE.getClass();
    }

    /** {@code count} splitters of a boss. */
    public static ItemStack splitter(ResourceLocation boss, int count) {
        ItemStack s = new ItemStack(SPLITTER.get(), count);
        s.set(BOSS.get(), boss);
        return s;
    }

    /** Whose a splitter or a trophy is, or null. */
    public static @Nullable ResourceLocation bossOf(ItemStack s) {
        return s.get(BOSS.get());
    }
}
```

In `CelestialAscent.java`, after `com.celestialascent.abyss.Abyss.init();` add `com.celestialascent.boss.ascension.AscensionItems.init();` (it touches the attachment too; the line added in Task 4 may stay).

- [ ] **Step 4: The textures**

Create `tools/art/gen_ascension.py`:

```python
"""B2a: the Ascension items and the trophy's block textures (deterministic).

Writes (under the mod's assets):
  textures/item/ascension_seal.png             a gold seal with a pale star
  textures/item/ascension_splitter.png         the splitter's gold setting (layer0, untinted)
  textures/item/ascension_splitter_crystal.png its crystal in greys (layer1, tinted with the boss's colour)
  textures/block/ascension_trophy_plinth.png   the trophy's dark starstone plinth
  textures/block/ascension_trophy_frame.png    its frame band in greys (tinted bronze, silver, gold or starlight)
Run from tools/art: python gen_ascension.py
"""
import math
import random

from common import Canvas, ramp

GOLD = ramp(['#6b430e', '#b97f22', '#e9c257', '#fff0b3'], 4)
OUTLINE = '#2e1d07'

def seal():
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - 8, y + 0.5 - 8
            r = math.hypot(dx, dy)
            if r > 7.0:
                continue
            if r > 6.2:
                cv.put(x, y, OUTLINE)
            elif r > 5.2:
                cv.put(x, y, GOLD[2] if dx + dy < 0 else GOLD[1])
            elif abs(dx) + abs(dy) <= 3.2 or (abs(dx) < 0.9 and abs(dy) < 4.6) or (abs(dy) < 0.9 and abs(dx) < 4.6):
                cv.put(x, y, '#eef7ff' if dx + dy < 0 else '#b8d4f0')
            else:
                cv.put(x, y, GOLD[2] if dx + dy < -2 else GOLD[1] if dx + dy < 3 else GOLD[0])
    return cv

SPLITTER = [
    "................",
    "............cc..",
    "...........cccc.",
    "..........ccccc.",
    ".........ccccc..",
    "........ccccc...",
    ".......ccccc....",
    "......ccccc.....",
    ".....ccccc......",
    "....ccccc.......",
    "...gcccc........",
    "..gggcc.........",
    ".ggggg..........",
    ".gggg...........",
    "..gg............",
    "................",
]

def splitter():
    base, crystal = Canvas(), Canvas()

    def at(x, y):
        return SPLITTER[y][x] if 0 <= x < 16 and 0 <= y < 16 else '.'

    for y in range(16):
        assert len(SPLITTER[y]) == 16, y
        for x in range(16):
            ch = at(x, y)
            edge = any(at(x + dx, y + dy) == '.' for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if ch == 'g':
                base.put(x, y, OUTLINE if edge else GOLD[2] if x + y < 14 else GOLD[1])
            elif ch == 'c':
                ridge = abs((x + y) - 14) <= 0
                v = 108 if edge else 238 if ridge else 196 if x + y < 14 else 156
                crystal.put(x, y, (v, v, v, 255))
    return base, crystal

def plinth():
    cv = Canvas()
    rnd = random.Random(7)
    for y in range(16):
        for x in range(16):
            v = 44 + rnd.randint(-7, 7) + (6 if y == 0 else -6 if y == 15 else 0)
            cv.put(x, y, (v, v + 3, v + 16, 255))
    return cv

def frame():
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            v = 236 if y % 4 == 0 else 150 if y % 4 == 3 else 205
            if x % 4 == 0:
                v -= 14
            cv.put(x, y, (v, v, v, 255))
    return cv

if __name__ == '__main__':
    seal().save('textures/item/ascension_seal.png')
    b, c = splitter()
    b.save('textures/item/ascension_splitter.png')
    c.save('textures/item/ascension_splitter_crystal.png')
    plinth().save('textures/block/ascension_trophy_plinth.png')
    frame().save('textures/block/ascension_trophy_frame.png')
    print('wrote the five Ascension textures')
```

Run it:

```bash
cd tools/art && python gen_ascension.py && cd -
```
Expected: `wrote the five Ascension textures`, and the five PNGs exist under `src/main/resources/assets/celestialascent/textures/`. Look at the two item sprites with the Read tool (zoomed in your viewer): a round gold seal with a pale four-pointed star; a crystal shard rising to the upper right from a small gold setting. They are placeholders of the mod's style, good enough to ship; the coordinator may ask the user for finer art.

- [ ] **Step 5: Recipe, tag, models, colours and texts**

In `datagen/RecipeGen.java`, at the end of `buildRecipes` (before the `sigil(...)` calls) add:

```java
        // B2a: the Ascension Seal, from any boss core (the tag) and four gold ingots.
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, com.celestialascent.boss.ascension.AscensionItems.SEAL.get())
                .requires(com.celestialascent.boss.ascension.AscensionItems.ASCENSION_CORES).requires(Items.GOLD_INGOT, 4)
                .unlockedBy("has_core", has(com.celestialascent.boss.ascension.AscensionItems.ASCENSION_CORES)).save(out);
```

In `datagen/ItemTagGen.java`, at the end of `addTags` add:

```java
        // B2a: the boss cores an Ascension Seal is made from (not the Sentinel's drops: too common).
        tag(com.celestialascent.boss.ascension.AscensionItems.ASCENSION_CORES)
                .add(Titans.CORES.get(com.celestialascent.titans.Element.FROST).get(), Titans.CORES.get(com.celestialascent.titans.Element.TIDE).get(),
                        Titans.CORES.get(com.celestialascent.titans.Element.STORM).get(), Titans.CORES.get(com.celestialascent.titans.Element.MAGMA).get(),
                        com.celestialascent.empire.Empire.COLOSSUS_CORE.get(), com.celestialascent.stars.Stars.DORMANT_STAR_CORE.get(),
                        com.celestialascent.abyss.Abyss.VOID_HEART.get());
```

In `datagen/ItemModelGen.java`, after `weapons();` add:

```java
        // B2a: the splitter's gold setting, and its crystal tinted with its boss's colour (client.AscensionClient).
        withExistingParent("ascension_splitter", mcLoc("item/generated"))
                .texture("layer0", modLoc("item/ascension_splitter")).texture("layer1", modLoc("item/ascension_splitter_crystal"));
```

Create `client/AscensionClient.java`:

```java
package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.ascension.AscensionItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** The Ascension items' colours (B2a): each splitter's crystal in its boss's colour. */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class AscensionClient {
    private AscensionClient() {}

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item e) {
        e.register((stack, tint) -> tint == 1 ? 0xFF000000 | splitterColor(stack) : 0xFFFFFFFF, AscensionItems.SPLITTER.get());
    }

    /** A splitter's crystal: its boss's accent colour (CelestialBoss.accentColor), white for one of no boss. */
    static int splitterColor(ItemStack stack) {
        ResourceLocation boss = AscensionItems.bossOf(stack);
        return boss == null ? 0xFFFFFF : CelestialBoss.accentColor(boss.getPath());
    }
}
```

In `datagen/LangGen.java`, append to `ascension()`:

```java
        add("item.celestialascent.ascension_seal", "Ascension Seal");
        add("item.celestialascent.ascension_splitter", "Ascension Splitter");
        add("item.celestialascent.ascension_splitter.boss", "Ascension Splitter (%s)");
```

In `datagen/LangGenDe.java`, append to `ascension()`:

```java
        de("item.celestialascent.ascension_seal", "Aufstiegssiegel");
        de("item.celestialascent.ascension_splitter", "Aufstiegssplitter");
        de("item.celestialascent.ascension_splitter.boss", "Aufstiegssplitter (%s)");
```

- [ ] **Step 6: Datagen**

Run: `./gradlew runData`
Then `git status --short`. Expected, besides this task's sources and textures: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json`, `src/generated/resources/assets/celestialascent/models/item/ascension_seal.json`, `ascension_splitter.json`, `src/generated/resources/data/celestialascent/recipe/ascension_seal.json`, `src/generated/resources/data/celestialascent/advancement/recipes/misc/ascension_seal.json`, `src/generated/resources/data/celestialascent/tags/item/ascension_cores.json`, `src/generated/resources/data/celestialascent/pe_custom_conversions/celestialascent.json`. Nothing else.

- [ ] **Step 7: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_items:|craftingnevercreatesemc|emcdataisuptodate'`
Expected: `All 6 required tests passed :)` (the 4 of `b2a_items`, `EmcTests.craftingNeverCreatesEmc` and `EmcTests.emcDataIsUpToDate`, which checks the committed EMC file).

- [ ] **Step 8: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1457 required tests passed :)`.

- [ ] **Step 9: Commit**

```bash
git add src/main/java/com/celestialascent/boss/ascension/AscensionItems.java src/main/java/com/celestialascent/boss/ascension/SplitterItem.java src/main/java/com/celestialascent/client/AscensionClient.java src/main/java/com/celestialascent/CelestialAscent.java src/main/java/com/celestialascent/datagen/RecipeGen.java src/main/java/com/celestialascent/datagen/ItemTagGen.java src/main/java/com/celestialascent/datagen/ItemModelGen.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/AscensionItemsTests.java tools/art/gen_ascension.py src/main/resources/assets/celestialascent/textures/item/ascension_seal.png src/main/resources/assets/celestialascent/textures/item/ascension_splitter.png src/main/resources/assets/celestialascent/textures/item/ascension_splitter_crystal.png src/main/resources/assets/celestialascent/textures/block/ascension_trophy_plinth.png src/main/resources/assets/celestialascent/textures/block/ascension_trophy_frame.png src/generated/resources
git commit -F - <<'EOF'
B2a: the Ascension Seal (recipe, ascension_cores) and the Ascension Splitter (boss component, tint, ten variants)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 14: The trophy block

**Files:**
- Create: `boss/ascension/TrophyBlock.java`, `boss/ascension/TrophyBlockEntity.java`, `boss/ascension/TrophyItem.java`, `src/main/resources/assets/celestialascent/models/block/ascension_trophy.json`
- Modify: `boss/ascension/AscensionItems.java` (block, item, block entity, `trophy`), `client/AscensionClient.java` (frame colours), `datagen/BlockLootGen.java`, `datagen/BlockTagGen.java`, `datagen/LangGen.java`, `datagen/LangGenDe.java`, `test/EmcTests.java` (`NO_EMC`)
- Generated: `assets/celestialascent/blockstates/ascension_trophy.json`, `models/item/ascension_trophy.json`, `data/celestialascent/loot_table/blocks/ascension_trophy.json`, the block tag, the lang files
- Test: `test/AscensionItemsTests.java` (three tests added)

The trophy (spec §2): a block with a block entity, given on the first win per boss and tier II to V; it shows the boss's model in miniature on a plinth (Task 15) and its frame shows the tier: bronze II, silver III, gold IV, starlight V; placeable, it keeps its boss and its tier when broken. The tier lives in the block state (`tier` 2 to 5: the frame's tint is a block colour, rebuilt with the chunk) and the boss in the block entity; both travel to and from the item as components (`collectImplicitComponents` / `applyImplicitComponents`, the loot table's `copy_components` from the block entity, as the lore tablet does). It faces the player who placed it (`FacingBlock`), and so does its boss. It has no EMC (`NO_EMC`): a unique reward.

- [ ] **Step 1: Write the failing tests**

Add to `test/AscensionItemsTests.java` the imports

```java
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.TrophyBlock;
import com.celestialascent.boss.ascension.TrophyBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
```

and these tests:

```java
    /** A trophy broken drops itself with its boss and tier. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trophyKeepsItsBossAndTierWhenBroken(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        BlockPos rel = new BlockPos(4, 2, 4), abs = h.absolutePos(rel);
        BlockState state = AscensionItems.TROPHY.get().defaultBlockState().setValue(TrophyBlock.TIER, 4);
        h.setBlock(rel, state);
        h.assertTrue(h.getLevel().getBlockEntity(abs) instanceof TrophyBlockEntity, "a trophy has its block entity");
        TrophyBlockEntity be = (TrophyBlockEntity) h.getLevel().getBlockEntity(abs);
        be.setBoss(frost);
        List<ItemStack> drops = Block.getDrops(h.getLevel().getBlockState(abs), h.getLevel(), abs, be);
        CoreTests.eq(h, 1, drops.size(), "one drop");
        ItemStack drop = drops.get(0);
        h.assertTrue(drop.is(AscensionItems.TROPHY_ITEM.get()), "the trophy itself");
        CoreTests.eq(h, frost, AscensionItems.bossOf(drop), "its boss");
        CoreTests.eq(h, 4, drop.get(AscensionItems.TIER.get()), "its tier");
        h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        h.succeed();
    }

    /** A trophy placed from its item takes its tier into the block state and its boss into the block entity. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trophyPlacedFromItsItem(GameTestHelper h) {
        ResourceLocation voidId = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        ItemStack stack = AscensionItems.trophy(voidId, AscensionTier.V);
        BlockPos floor = h.absolutePos(new BlockPos(8, 1, 6));
        BlockPlaceContext ctx = new BlockPlaceContext(h.getLevel(), p, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
        ((BlockItem) stack.getItem()).place(ctx);
        BlockPos at = floor.above();
        BlockState state = h.getLevel().getBlockState(at);
        h.assertTrue(state.is(AscensionItems.TROPHY.get()), "placed");
        CoreTests.eq(h, 5, state.getValue(TrophyBlock.TIER), "its tier in the block state");
        h.assertTrue(h.getLevel().getBlockEntity(at) instanceof TrophyBlockEntity be && voidId.equals(be.boss()), "its boss in the block entity");
        h.getLevel().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** The trophy item: named after its boss and tier, its frame's colour per tier. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void trophyNameAndFrames(GameTestHelper h) {
        ItemStack s = AscensionItems.trophy(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sun_herald"), AscensionTier.III);
        TranslatableContents name = (TranslatableContents) s.getHoverName().getContents();
        CoreTests.eq(h, "block.celestialascent.ascension_trophy.named", name.getKey(), "named after boss and tier");
        CoreTests.eq(h, 3, s.get(AscensionItems.TIER.get()), "tier III");
        int[] want = {0xCD7F32, 0xC9D1D9, 0xF2C53D, 0xBDE6FF};
        for (int t = 2; t <= 5; t++) CoreTests.eq(h, want[t - 2], TrophyBlock.frameColor(t), "frame of tier " + t);
        CoreTests.eq(h, 2, AscensionItems.trophy(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sun_herald"), AscensionTier.I)
                .get(AscensionItems.TIER.get()), "a trophy is at least tier II");
        h.succeed();
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class TrophyBlock`.

- [ ] **Step 3: The block, its entity and its item**

Create `boss/ascension/TrophyBlock.java`:

```java
package com.celestialascent.boss.ascension;

import com.celestialascent.core.FacingBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * An Ascension trophy (B2a spec §2): a plinth with the boss in miniature on it (client.TrophyRenderer), its frame in the
 * tier's colour ({@link #TIER}, {@link #frameColor}: a block colour, client.AscensionClient). Its boss is in its block
 * entity; both travel with the item.
 */
public class TrophyBlock extends FacingBlock implements EntityBlock {
    /** The tier the trophy was won at: 2 to 5. */
    public static final IntegerProperty TIER = IntegerProperty.create("tier", 2, AscensionTier.MAX);
    /** The plinth (with its frame band) and the top it stands on, 5 pixels high. */
    static final VoxelShape SHAPE = Shapes.or(Shapes.box(1 / 16.0, 0, 1 / 16.0, 15 / 16.0, 4 / 16.0, 15 / 16.0),
            Shapes.box(2 / 16.0, 4 / 16.0, 2 / 16.0, 14 / 16.0, 5 / 16.0, 14 / 16.0));

    public TrophyBlock(Properties props) {
        super(props, SHAPE);
        registerDefaultState(defaultBlockState().setValue(TIER, 2));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(TrophyBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(TIER);
    }

    /** Facing the player who places it, at the item's tier. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        int tier = ctx.getItemInHand().getOrDefault(AscensionItems.TIER.get(), 2);
        return super.getStateForPlacement(ctx).setValue(TIER, Mth.clamp(tier, 2, AscensionTier.MAX));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TrophyBlockEntity(pos, state);
    }

    /** The frame's colour (0xRRGGBB) of a tier: bronze II, silver III, gold IV, starlight V. */
    public static int frameColor(int tier) {
        return switch (Mth.clamp(tier, 2, AscensionTier.MAX)) {
            case 2 -> 0xCD7F32;
            case 3 -> 0xC9D1D9;
            case 4 -> 0xF2C53D;
            default -> 0xBDE6FF;
        };
    }
}
```

Create `boss/ascension/TrophyBlockEntity.java`:

```java
package com.celestialascent.boss.ascension;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * A trophy's boss ({@code "Boss"} in its NBT), carried to and from the item ({@link AscensionItems#BOSS}, and the block
 * state's tier as {@link AscensionItems#TIER}). The client gets it too (chunk data, updates): its renderer draws the boss.
 */
public class TrophyBlockEntity extends BlockEntity {
    @Nullable
    private ResourceLocation boss;

    public TrophyBlockEntity(BlockPos pos, BlockState state) {
        super(AscensionItems.TROPHY_BE.get(), pos, state);
    }

    public @Nullable ResourceLocation boss() {
        return boss;
    }

    /** Its boss's entity type, or null (none, or an id no longer registered). */
    public @Nullable EntityType<?> bossType() {
        return boss == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(boss).orElse(null);
    }

    public void setBoss(@Nullable ResourceLocation boss) {
        this.boss = boss;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        if (boss != null) tag.putString("Boss", boss.toString());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        boss = tag.contains("Boss") ? ResourceLocation.tryParse(tag.getString("Boss")) : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        CompoundTag tag = super.getUpdateTag(lookup);
        if (boss != null) tag.putString("Boss", boss.toString());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        ResourceLocation id = input.get(AscensionItems.BOSS.get());
        if (id != null) boss = id;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (boss != null) components.set(AscensionItems.BOSS.get(), boss);
        components.set(AscensionItems.TIER.get(), getBlockState().getValue(TrophyBlock.TIER));
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("Boss");
    }
}
```

Create `boss/ascension/TrophyItem.java`:

```java
package com.celestialascent.boss.ascension;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** The trophy's item: "Frost Titan Trophy (Tier IV)"; its frame tinted by its tier (client.AscensionClient). */
public class TrophyItem extends BlockItem {
    public TrophyItem(Block block, Properties props) {
        super(block, props);
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation boss = AscensionItems.bossOf(stack);
        if (boss == null) return super.getName(stack);
        AscensionTier tier = AscensionTier.of(stack.getOrDefault(AscensionItems.TIER.get(), 2));
        return Component.translatable("block.celestialascent.ascension_trophy.named",
                Component.translatable("entity." + boss.getNamespace() + "." + boss.getPath()),
                Component.translatable("ascension.celestialascent.tier_plain", tier.roman()));
    }
}
```

In `boss/ascension/AscensionItems.java`, add the imports `com.celestialascent.core.Content` (already there), `net.minecraft.world.level.block.SoundType`, `net.minecraft.world.level.block.entity.BlockEntityType`, `net.minecraft.world.level.block.state.BlockBehaviour`, `net.minecraft.world.level.material.MapColor`, `net.minecraft.world.level.material.PushReaction`, `net.neoforged.neoforge.registries.DeferredBlock`; after `SPLITTER` add:

```java
    /** The trophy (spec §2): the boss in miniature on a plinth, its frame in the tier's colour. */
    public static final DeferredBlock<TrophyBlock> TROPHY = CAReg.BLOCKS.register("ascension_trophy", () -> new TrophyBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5f, 6f).sound(SoundType.STONE).noOcclusion()
                    .pushReaction(PushReaction.BLOCK)));
    public static final DeferredItem<TrophyItem> TROPHY_ITEM = CAReg.ITEMS.register("ascension_trophy",
            () -> new TrophyItem(TROPHY.get(), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TrophyBlockEntity>> TROPHY_BE =
            CAReg.BLOCK_ENTITIES.register("ascension_trophy", () -> BlockEntityType.Builder.of(TrophyBlockEntity::new, TROPHY.get()).build(null));
```

and at the start of the `static` block:

```java
        Content.BLOCKS.add(TROPHY); // its blockstate, item model and loot table come from datagen like every block's
        CAReg.TAB_ORDER.add(TROPHY_ITEM);
```

and after `splitter(...)`:

```java
    /** The trophy of a boss and tier (at least II). */
    public static ItemStack trophy(ResourceLocation boss, AscensionTier tier) {
        ItemStack s = new ItemStack(TROPHY_ITEM.get());
        s.set(BOSS.get(), boss);
        s.set(TIER.get(), Math.max(2, tier.number));
        return s;
    }
```

- [ ] **Step 4: Model, loot, tag, colours, texts, EMC**

Create `src/main/resources/assets/celestialascent/models/block/ascension_trophy.json` (UTF-8, LF):

```json
{
  "parent": "minecraft:block/block",
  "textures": {
    "particle": "celestialascent:block/ascension_trophy_plinth",
    "plinth": "celestialascent:block/ascension_trophy_plinth",
    "frame": "celestialascent:block/ascension_trophy_frame"
  },
  "elements": [
    {
      "from": [1, 0, 1], "to": [15, 3, 15],
      "faces": {
        "down":  {"uv": [1, 1, 15, 15], "texture": "#plinth", "cullface": "down"},
        "up":    {"uv": [1, 1, 15, 15], "texture": "#plinth"},
        "north": {"uv": [1, 13, 15, 16], "texture": "#plinth"},
        "south": {"uv": [1, 13, 15, 16], "texture": "#plinth"},
        "west":  {"uv": [1, 13, 15, 16], "texture": "#plinth"},
        "east":  {"uv": [1, 13, 15, 16], "texture": "#plinth"}
      }
    },
    {
      "from": [0.5, 3, 0.5], "to": [15.5, 4, 15.5],
      "faces": {
        "down":  {"uv": [0.5, 0.5, 15.5, 15.5], "texture": "#frame", "tintindex": 0},
        "up":    {"uv": [0.5, 0.5, 15.5, 15.5], "texture": "#frame", "tintindex": 0},
        "north": {"uv": [0.5, 0, 15.5, 1], "texture": "#frame", "tintindex": 0},
        "south": {"uv": [0.5, 0, 15.5, 1], "texture": "#frame", "tintindex": 0},
        "west":  {"uv": [0.5, 0, 15.5, 1], "texture": "#frame", "tintindex": 0},
        "east":  {"uv": [0.5, 0, 15.5, 1], "texture": "#frame", "tintindex": 0}
      }
    },
    {
      "from": [2, 4, 2], "to": [14, 5, 14],
      "faces": {
        "up":    {"uv": [2, 2, 14, 14], "texture": "#plinth"},
        "north": {"uv": [2, 11, 14, 12], "texture": "#plinth"},
        "south": {"uv": [2, 11, 14, 12], "texture": "#plinth"},
        "west":  {"uv": [2, 11, 14, 12], "texture": "#plinth"},
        "east":  {"uv": [2, 11, 14, 12], "texture": "#plinth"}
      }
    }
  ]
}
```

(`BlockStateGen` gives every `FacingBlock` of `Content.BLOCKS` a horizontal blockstate with this existing model, the tier property included through `forAllStates`; `ItemModelGen` gives its item a model with it as parent, whose tinted faces `AscensionClient` colours.)

In `datagen/BlockLootGen.java`, before the final `else dropSelf(b);` add:

```java
            else if (b == com.celestialascent.boss.ascension.AscensionItems.TROPHY.get()) add(b, net.minecraft.world.level.storage.loot.LootTable.lootTable()
                    .withPool(applyExplosionCondition(b, net.minecraft.world.level.storage.loot.LootPool.lootPool()
                            .setRolls(net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(1))
                            .add(net.minecraft.world.level.storage.loot.entries.LootItem.lootTableItem(b)
                                    .apply(net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction
                                            .copyComponents(net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction.Source.BLOCK_ENTITY)
                                            .include(com.celestialascent.boss.ascension.AscensionItems.BOSS.get())
                                            .include(com.celestialascent.boss.ascension.AscensionItems.TIER.get()))))));
```

In `datagen/BlockTagGen.java`, after the lore tablet's two lines add:

```java
        // B2a: the Ascension trophy breaks fastest with a pickaxe, and with any tool or none it drops itself.
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(com.celestialascent.boss.ascension.AscensionItems.TROPHY.get());
```

In `client/AscensionClient.java` add the import `com.celestialascent.boss.ascension.TrophyBlock`; in `itemColors` add

```java
        e.register((stack, tint) -> tint == 0 ? 0xFF000000 | TrophyBlock.frameColor(stack.getOrDefault(AscensionItems.TIER.get(), 2)) : 0xFFFFFFFF,
                AscensionItems.TROPHY_ITEM.get());
```

and the method

```java
    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.Block e) {
        e.register((state, level, pos, tint) -> tint == 0 ? TrophyBlock.frameColor(state.getValue(TrophyBlock.TIER)) : -1,
                AscensionItems.TROPHY.get());
    }
```

and in its javadoc "each splitter's crystal in its boss's colour" with "each splitter's crystal in its boss's colour, each trophy's frame in its tier's".

In `datagen/LangGen.java`, append to `ascension()`:

```java
        add("block.celestialascent.ascension_trophy", "Ascension Trophy");
        add("block.celestialascent.ascension_trophy.named", "%s Trophy (%s)");
```

In `datagen/LangGenDe.java`, append to `ascension()`:

```java
        de("block.celestialascent.ascension_trophy", "Aufstiegstrophäe");
        de("block.celestialascent.ascension_trophy.named", "Trophäe: %s (%s)");
```

In `test/EmcTests.java`, add `"ascension_trophy"` to `NO_EMC` (after `"lore_tablet"`).

- [ ] **Step 5: Datagen**

Run: `./gradlew runData`, then `git status --short`. Expected, besides this task's sources and model: `src/generated/resources/assets/celestialascent/blockstates/ascension_trophy.json`, `models/item/ascension_trophy.json`, `src/generated/resources/data/celestialascent/loot_table/blocks/ascension_trophy.json`, `src/generated/resources/data/minecraft/tags/block/mineable/pickaxe.json`, the two lang files.

- [ ] **Step 6: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_items:|craftingnevercreatesemc|emcdataisuptodate'`
Expected: `All 9 required tests passed :)` (the 7 of `b2a_items` and the two EMC checks).

- [ ] **Step 7: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1460 required tests passed :)`.

- [ ] **Step 8: Commit**

```bash
git add src/main/java/com/celestialascent/boss/ascension src/main/java/com/celestialascent/client/AscensionClient.java src/main/java/com/celestialascent/datagen/BlockLootGen.java src/main/java/com/celestialascent/datagen/BlockTagGen.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/AscensionItemsTests.java src/main/java/com/celestialascent/test/EmcTests.java src/main/resources/assets/celestialascent/models/block/ascension_trophy.json src/generated/resources
git commit -F - <<'EOF'
B2a: the Ascension trophy block (tier frame, boss kept on break and placement)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 15: The trophy's miniature boss (client)

**Files:**
- Create: `client/BossPreview.java`, `client/TrophyRenderer.java`
- Modify: `compat/jei/SummonCategory.java` (the display copies and sizes from `BossPreview`), `client/ClientSetup.java` (the renderer)

The JEI summon page draws a boss from a display copy made in the client level (`SummonCategory.entity`: `type.create(level)`, one per type, dropped when the level changes) through vanilla's entity renderer (`InventoryScreen.renderEntityInInventory`, which calls `EntityRenderDispatcher.render`), sized by its hitbox or, for the two models that reach far past theirs, by `VISUAL_SIZE` (Seraph 4.6 x 3.6, Leviathan 6.5 x 3.0 with 0.5 lift). The trophy reuses exactly that: `BossPreview` holds the display copies and the sizes for both, and `TrophyRenderer` draws the copy with `EntityRenderDispatcher.render` in the world, scaled to `HEIGHT` (0.7 blocks), its feet on the plinth's top (5 pixels), facing where the block faces, its `tickCount` set from the level's time so its GeckoLib idle loop plays (GeckoLib reads an entity's tick count plus the partial tick). There is no GameTest for a renderer (the GameTest server has no client); the build compiles it, and Task 22's showcase shoots it.

- [ ] **Step 1: The shared display copies**

Create `client/BossPreview.java`:

```java
package com.celestialascent.client;

import com.celestialascent.stars.Stars;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * A boss shown outside the fight: one display copy per type in the current client level (made once, dropped with the
 * level), and the size its model really takes. JEI's summon page and the Ascension trophy (TrophyRenderer) draw it.
 */
public final class BossPreview {
    private BossPreview() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<EntityType<?>, Optional<LivingEntity>> ENTITIES = new HashMap<>();
    private static ClientLevel entityLevel;

    /** The display copy of this type in the current client level (empty if none can be made). */
    public static Optional<LivingEntity> entity(EntityType<?> type) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return Optional.empty();
        if (level != entityLevel) {
            ENTITIES.clear();
            entityLevel = level;
        }
        return ENTITIES.computeIfAbsent(type, t -> {
            try {
                Entity e = t.create(level);
                return e instanceof LivingEntity living ? Optional.of(living) : Optional.empty();
            } catch (RuntimeException ex) {
                LOGGER.warn("cannot create a display copy of {}", t, ex);
                return Optional.empty();
            }
        });
    }

    /** A copy that failed to draw is not tried again in this level. */
    public static void broken(EntityType<?> type) {
        ENTITIES.put(type, Optional.empty());
    }

    /**
     * {width while turning, height, lift} in blocks for a boss whose model reaches well past its hitbox (lift raises the
     * feet of a model that hangs below its origin), or null: its hitbox is its size.
     */
    public static float[] visualSize(EntityType<?> type) {
        if (type == Stars.SERAPH.get()) return new float[]{4.6f, 3.6f, 0f};
        if (type == Stars.LEVIATHAN.get()) return new float[]{6.5f, 3.0f, 0.5f};
        return null;
    }
}
```

- [ ] **Step 2: JEI's summon page uses it**

In `compat/jei/SummonCategory.java`:
- remove the field `VISUAL_SIZE` and its two `put` lines in the constructor (the constructor keeps `this.icon = ...`);
- remove the fields `entities` and `entityLevel`;
- replace the body of `entity(EntityType<?> type)` with `return com.celestialascent.client.BossPreview.entity(type);` (keep its javadoc: "One display copy per boss type, made in the current client level (empty if it cannot be made).");
- in `renderBoss`, replace `float[] size = VISUAL_SIZE.get(e.getType());` with `float[] size = com.celestialascent.client.BossPreview.visualSize(e.getType());` and, in its `catch`, `entities.put(e.getType(), Optional.empty());` with `com.celestialascent.client.BossPreview.broken(e.getType());`;
- remove imports no longer used (`ClientLevel`, `Entity`, `HashMap`, `Map`; keep `Optional`).

- [ ] **Step 3: The trophy's renderer**

Create `client/TrophyRenderer.java`:

```java
package com.celestialascent.client;

import com.celestialascent.boss.ascension.TrophyBlockEntity;
import com.celestialascent.core.FacingBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import java.util.Optional;

/**
 * An Ascension trophy's boss: its real GeckoLib model in miniature on the plinth (B2a spec §2), as JEI's summon page
 * draws it ({@link BossPreview}), {@link #HEIGHT} blocks tall, facing where the block faces, its idle loop playing.
 */
public final class TrophyRenderer implements BlockEntityRenderer<TrophyBlockEntity> {
    /** The miniature's height in blocks (its width counts at 0.8, so a wide model fits the plinth too). */
    public static final float HEIGHT = 0.7f;
    /** The plinth's top (TrophyBlock's shape): 5 pixels. */
    public static final float PLINTH_TOP = 5 / 16f;

    public TrophyRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(TrophyBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        EntityType<?> type = be.bossType();
        if (type == null || be.getLevel() == null) return;
        Optional<LivingEntity> shown = BossPreview.entity(type);
        if (shown.isEmpty()) return;
        LivingEntity e = shown.get();
        float[] size = BossPreview.visualSize(type);
        float height = size != null ? size[1] : e.getBbHeight(), width = size != null ? size[0] : e.getBbWidth();
        float scale = HEIGHT / Math.max(height, width * 0.8f);
        float yaw = be.getBlockState().getValue(FacingBlock.FACING).toYRot();
        e.yBodyRot = e.yBodyRotO = yaw;
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.yHeadRot = e.yHeadRotO = yaw;
        e.setXRot(0);
        e.xRotO = 0;
        e.tickCount = (int) (be.getLevel().getGameTime() % 24000L); // GeckoLib's clock: its idle loop plays
        pose.pushPose();
        pose.translate(0.5, PLINTH_TOP + (size != null ? size[2] * scale : 0), 0.5);
        pose.scale(scale, scale, scale);
        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        dispatcher.setRenderShadow(false);
        try {
            dispatcher.render(e, 0, 0, 0, yaw, partialTick, pose, buffers, light);
        } catch (RuntimeException ex) {
            BossPreview.broken(type);
        } finally {
            dispatcher.setRenderShadow(true);
            pose.popPose();
        }
    }

    /** The miniature stands within the block above the plinth. */
    @Override
    public AABB getRenderBoundingBox(TrophyBlockEntity be) {
        return new AABB(be.getBlockPos()).expandTowards(0, 1, 0);
    }

    /** A miniature is small: drawn within 32 blocks (vanilla's 64), so a hall of trophies (each a whole boss model) costs less. */
    @Override
    public int getViewDistance() {
        return 32;
    }
}
```

In `client/ClientSetup.java`, in `blockEntityRenderers`, add:

```java
        e.registerBlockEntityRenderer(com.celestialascent.boss.ascension.AscensionItems.TROPHY_BE.get(), TrophyRenderer::new);
```

- [ ] **Step 4: Build**

Run: `./gradlew build`
Expected: `BUILD SUCCESSFUL` (it compiles the client classes and JEI's category; `build` also runs no GameTests).

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1460 required tests passed :)` (nothing server-side changed).

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/client/BossPreview.java src/main/java/com/celestialascent/client/TrophyRenderer.java src/main/java/com/celestialascent/compat/jei/SummonCategory.java src/main/java/com/celestialascent/client/ClientSetup.java
git commit -F - <<'EOF'
B2a: the trophy's miniature boss (TrophyRenderer), display copies shared with JEI's summon page (BossPreview)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 16: Wins: progress, splitters and trophies at a boss's death

**Files:**
- Create: `boss/ascension/AscensionRewards.java`
- Modify: `boss/CelestialBoss.java` (`die`, `recordAscension`, `dropFromLootTable`, the death's NBT, `ascensionTrophies`), `datagen/LangGen.java`, `datagen/LangGenDe.java`
- Generated: the lang files
- Test: `test/AscensionWinTests.java`

Spec §2: after a win at tier N every participant goes up under the group rule (`AscensionProgress.recordWin`); "participant" is B1's rule (`participants()`: the players within 64 blocks, alive, no spectators) widened by every loot recipient online (one who fought and died, or stepped away, still fought); a newcomer who helps at tier V wins tier I and unlocks II. Rewards go to each participant who meets the loot share (`lootRecipients`, through the owned-loot path of `dropFromLootTable`): N - 1 splitters of this boss from tier II on, the trophy on a first win at that tier (`AscensionProgress.claimTrophy`, decided as the boss dies and saved with its death, like the first kills), and the boss's normal loot unchanged. The progress is recorded before `Progress.recordKill`, so a first kill counts from what the player had won before it (tier I, not II). A recipient who is offline at the death gets the splitters at the drop spot, no trophy (as no kill record). Nothing for a minor boss (the Colossus's guards: an add's death is no win) or a boss dying with its parent. A player whose unlocked tier rises hears of it ("Frost Titan: Tier II · Empowered unlocked"), also after a first kill: that is how players learn tiers exist. `AscensionRewards.forWin` and `AscensionRewards.recordWin` are public for B2b's rush.

- [ ] **Step 1: Write the failing tests**

Create `test/AscensionWinTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.progress.Progress;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.function.Predicate;

/**
 * Wins (B2a spec §2): progress for every participant, splitters and the trophy of a first win for each loot recipient.
 * Every test has a batch of its own: the players of a death's batch are its participants.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionWinTests {
    private AscensionWinTests() {}

    static final ResourceLocation FROST = AscensionProgressTests.FROST;

    static FrostTitan frostAt(GameTestHelper h, AscensionTier tier) {
        FrostTitan b = DifficultyWiringTests.frost(h);
        b.setAscensionTier(tier);
        return b;
    }

    /** The killing blow: past every guard, as /kill; the loot comes at the end of the DEATH scene (140 ticks). */
    static void kill(FrostTitan b) {
        b.hurt(b.damageSources().genericKill(), Float.MAX_VALUE);
    }

    /** Owned drops at a player's feet that match. */
    static int count(GameTestHelper h, ServerPlayer p, Predicate<ItemStack> what) {
        int n = 0;
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(2.5))) {
            if (what.test(e.getItem())) n += e.getItem().getCount();
        }
        return n;
    }

    static Predicate<ItemStack> splitters() {
        return s -> s.is(AscensionItems.SPLITTER.get()) && FROST.equals(AscensionItems.bossOf(s));
    }

    static Predicate<ItemStack> trophy(AscensionTier t) {
        return s -> s.is(AscensionItems.TROPHY_ITEM.get()) && FROST.equals(AscensionItems.bossOf(s))
                && Integer.valueOf(t.number).equals(s.get(AscensionItems.TIER.get()));
    }

    /** A tier II win: one splitter and the tier II trophy for the loot recipient, who goes from tier I won to II. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_tier2", timeoutTicks = 260)
    public static void tierTwoWinPaysASplitterAndATrophy(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        Progress.recordKill(a, FROST);
        FrostTitan boss = frostAt(h, AscensionTier.II);
        boss.creditDamage(a, boss.getMaxHealth() * 0.5f);
        kill(boss);
        h.assertTrue(boss.ascensionTrophies().contains(a.getUUID()), "its trophy decided as it dies");
        CoreTests.eq(h, 2, AscensionProgress.highest(a, FROST), "tier II won");
        h.succeedWhen(() -> {
            CoreTests.eq(h, 1, count(h, a, splitters()), "one splitter of the Frost Titan");
            CoreTests.eq(h, 1, count(h, a, trophy(AscensionTier.II)), "the tier II trophy");
            CoreTests.cleanUp(h, boss, a);
        });
    }

    /** Two tier V wins: four splitters each time, the tier V trophy only the first time. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_repeat", timeoutTicks = 420)
    public static void trophyOncePerTier(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        AscensionProgress.set(a, FROST, 4);
        FrostTitan first = frostAt(h, AscensionTier.V);
        first.creditDamage(a, first.getMaxHealth() * 0.5f);
        kill(first);
        FrostTitan[] second = new FrostTitan[1];
        h.runAfterDelay(160, () -> {
            CoreTests.eq(h, 4, count(h, a, splitters()), "four splitters from the first win");
            CoreTests.eq(h, 1, count(h, a, trophy(AscensionTier.V)), "the tier V trophy");
            second[0] = frostAt(h, AscensionTier.V);
            second[0].creditDamage(a, second[0].getMaxHealth() * 0.5f);
            kill(second[0]);
            h.assertTrue(second[0].ascensionTrophies().isEmpty(), "no second trophy");
        });
        h.runAfterDelay(320, () -> {
            CoreTests.eq(h, 8, count(h, a, splitters()), "four more splitters");
            CoreTests.eq(h, 1, count(h, a, trophy(AscensionTier.V)), "still one trophy");
            CoreTests.eq(h, 5, AscensionProgress.highest(a, FROST), "tier V won");
            CoreTests.cleanUp(h, second[0], a);
            first.discard();
            h.succeed();
        });
    }

    /**
     * The group rule at tier V: a tier IV winner goes to V, a newcomer to I (tier II unlocked), a tier II winner who dealt
     * too little goes to III without rewards; both recipients get four splitters and the tier V trophy.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_group", timeoutTicks = 260)
    public static void groupRuleAtTierFive(GameTestHelper h) {
        ServerPlayer veteran = Bosses2Tests.survivalPlayer(h, new Vec3(2.5, 2, 2.5));
        ServerPlayer newcomer = Bosses2Tests.survivalPlayer(h, new Vec3(13.5, 2, 2.5));
        ServerPlayer bystander = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        AscensionProgress.set(veteran, FROST, 4);
        AscensionProgress.set(bystander, FROST, 2);
        FrostTitan boss = frostAt(h, AscensionTier.V);
        boss.creditDamage(veteran, boss.getMaxHealth() * 0.4f);
        boss.creditDamage(newcomer, boss.getMaxHealth() * 0.4f);
        boss.creditDamage(bystander, boss.getMaxHealth() * 0.01f); // under the loot share (0.05)
        kill(boss);
        CoreTests.eq(h, 5, AscensionProgress.highest(veteran, FROST), "the veteran: IV to V");
        CoreTests.eq(h, 1, AscensionProgress.highest(newcomer, FROST), "the newcomer: tier I won");
        CoreTests.eq(h, AscensionTier.II, AscensionProgress.unlocked(newcomer, FROST), "tier II unlocked");
        CoreTests.eq(h, 3, AscensionProgress.highest(bystander, FROST), "the bystander still climbs: II to III");
        h.assertFalse(Progress.has(bystander, FROST), "but it is no kill of its");
        h.succeedWhen(() -> {
            CoreTests.eq(h, 4, count(h, veteran, splitters()), "the veteran's splitters");
            CoreTests.eq(h, 4, count(h, newcomer, splitters()), "the newcomer's splitters");
            CoreTests.eq(h, 0, count(h, bystander, splitters()), "none for the bystander");
            CoreTests.eq(h, 1, count(h, veteran, trophy(AscensionTier.V)), "the veteran's trophy");
            CoreTests.eq(h, 1, count(h, newcomer, trophy(AscensionTier.V)), "the newcomer's trophy");
            CoreTests.eq(h, 0, count(h, bystander, trophy(AscensionTier.V)), "none for the bystander");
            boss.discard();
            CoreTests.removePlayers(h, veteran, newcomer, bystander);
        });
    }

    /** A tier I win pays no splitters and no trophy; a first kill unlocks tier II and says so. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_tier1", timeoutTicks = 260)
    public static void tierOneWinUnlocksTierTwo(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        FrostTitan boss = frostAt(h, AscensionTier.I);
        boss.creditDamage(a, boss.getMaxHealth() * 0.5f);
        kill(boss);
        CoreTests.eq(h, 1, AscensionProgress.highest(a, FROST), "tier I won, not II: progress before the kill record");
        h.assertTrue(DifficultyVisibilityTests.sent(a, "ascension.celestialascent.unlocked") != null, "told that tier II opened");
        h.succeedWhen(() -> {
            h.assertTrue(!boss.isAlive() && boss.isRemoved(), "the death scene is over");
            CoreTests.eq(h, 0, count(h, a, splitters()), "no splitters at tier I");
            CoreTests.eq(h, 0, count(h, a, s -> s.is(AscensionItems.TROPHY_ITEM.get())), "no trophy at tier I");
            CoreTests.removePlayers(h, a);
        });
    }

    /** A boss saved while dying keeps whose trophy comes with its loot. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_win_save", timeoutTicks = 100)
    public static void dyingBossKeepsItsTrophiesOnASave(GameTestHelper h) {
        ServerPlayer a = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        AscensionProgress.set(a, FROST, 2);
        FrostTitan boss = frostAt(h, AscensionTier.III);
        boss.creditDamage(a, boss.getMaxHealth() * 0.5f);
        kill(boss);
        CompoundTag tag = boss.saveWithoutId(new CompoundTag());
        CoreTests.eq(h, 1, tag.getList("AscensionTrophies", Tag.TAG_INT_ARRAY).size(), "saved");
        FrostTitan back = Titans.FROST_TITAN.get().create(h.getLevel());
        back.load(tag);
        h.assertTrue(back.ascensionTrophies().contains(a.getUUID()), "loaded");
        CoreTests.cleanUp(h, boss, a);
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method ascensionTrophies()`.

- [ ] **Step 3: The rewards**

Create `boss/ascension/AscensionRewards.java`:

```java
package com.celestialascent.boss.ascension;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What a win at a tier pays and records (B2a spec §2). A boss's death calls both ({@code CelestialBoss.die},
 * {@code dropFromLootTable}); the boss rush (B2b) will too.
 */
public final class AscensionRewards {
    private AscensionRewards() {}

    /** The colour of the line that tells a player a new tier opened. */
    public static final int UNLOCK_COLOR = 0xFFD966;

    /**
     * What a win at {@code tier} pays one player who met the loot share: tier - 1 splitters of the boss from tier II on,
     * and its trophy if {@code trophy} (the first win at that tier). The boss's normal loot is its own.
     */
    public static List<ItemStack> forWin(ResourceLocation boss, AscensionTier tier, boolean trophy) {
        List<ItemStack> out = new ArrayList<>();
        if (tier.splitterReward() > 0) out.add(AscensionItems.splitter(boss, tier.splitterReward()));
        if (trophy && tier.hasTrophy()) out.add(AscensionItems.trophy(boss, tier));
        return out;
    }

    /**
     * One participant's win at {@code tier}: their progress under the group rule ({@link AscensionProgress#recordWin}), and
     * when their unlocked tier rises a line saying so ("Frost Titan: Tier II · Empowered unlocked"), while tiers are on.
     */
    public static void recordWin(ServerPlayer p, ResourceLocation boss, Component bossName, AscensionTier tier) {
        AscensionTier before = AscensionProgress.unlocked(p, boss);
        AscensionProgress.recordWin(p, boss, tier);
        AscensionTier after = AscensionProgress.unlocked(p, boss);
        if (after.number > before.number && AscensionTier.enabled()) {
            p.sendSystemMessage(Component.translatable("ascension.celestialascent.unlocked", bossName, after.title()).withColor(UNLOCK_COLOR));
        }
    }
}
```

- [ ] **Step 4: The boss's death**

In `boss/CelestialBoss.java`:

Add the imports `com.celestialascent.boss.ascension.AscensionProgress` and `com.celestialascent.boss.ascension.AscensionRewards`. After the field `private final List<UUID> firstKills = new ArrayList<>();` add:

```java
    /**
     * The loot recipients whose trophy comes with their loot (B2a: their first win at its tier), fixed as it dies and saved
     * with its death, as {@link #firstKills}.
     */
    private final List<UUID> ascensionTrophies = new ArrayList<>();
```

In `die`, replace

```java
        lootRecipients = diesWithParent ? new ArrayList<>() : eligibleIds(); // dying with its parent: nobody's kill
        firstKills.clear();
```

with

```java
        lootRecipients = diesWithParent ? new ArrayList<>() : eligibleIds(); // dying with its parent: nobody's kill
        recordAscension(); // before the kills: a first kill counts from what the player had won before it
        firstKills.clear();
```

After `die` add:

```java
    /**
     * Its win for the Ascension tiers (B2a spec §2), as it dies: every participant (the players round it, as for its health
     * per player, and every loot recipient online: one who fought it and died or stepped away still fought it) goes up
     * under the group rule ({@link AscensionRewards#recordWin}), and each loot recipient online whose first win at its tier
     * this is gets the trophy with the loot ({@link #ascensionTrophies}). Nothing for a minor boss (an add's death is no
     * win) or one dying with its parent.
     */
    private void recordAscension() {
        ascensionTrophies.clear();
        if (minorBoss || diesWithParent) return;
        AscensionTier tier = activeTier();
        java.util.LinkedHashMap<UUID, ServerPlayer> fought = new java.util.LinkedHashMap<>();
        for (Player p : participants()) if (p instanceof ServerPlayer sp) fought.put(sp.getUUID(), sp);
        for (UUID id : lootRecipients) {
            ServerPlayer sp = getServer().getPlayerList().getPlayer(id);
            if (sp != null) fought.putIfAbsent(id, sp);
        }
        for (ServerPlayer sp : fought.values()) AscensionRewards.recordWin(sp, bossId(), getDisplayName(), tier);
        if (!tier.hasTrophy()) return;
        for (UUID id : lootRecipients) {
            ServerPlayer sp = getServer().getPlayerList().getPlayer(id);
            if (sp != null && AscensionProgress.claimTrophy(sp, bossId(), tier)) ascensionTrophies.add(id);
        }
    }

    /** The loot recipients whose trophy comes with their loot (a GameTest hook). */
    public List<UUID> ascensionTrophies() {
        return List.copyOf(ascensionTrophies);
    }
```

In `dropFromLootTable`, right after the inner loop

```java
            for (ItemStack stack : table.getRandomItems(params.create(LootContextParamSets.ENTITY))) {
                if (here) giveOwned(sl, sp, stack);
                else hold(dropOwned(sl, id, dropSpot.pos(), stack), dropSpot).lifespan = OWNED_AT_BOSS_LIFESPAN;
            }
```

add

```java
            // Its Ascension rewards (B2a): splitters from tier II on, the trophy of a first win at its tier; none from an add.
            if (minorBoss) continue;
            for (ItemStack stack : AscensionRewards.forWin(bossId(), activeTier(), ascensionTrophies.contains(id))) {
                if (here) giveOwned(sl, sp, stack);
                else hold(dropOwned(sl, id, dropSpot.pos(), stack), dropSpot).lifespan = OWNED_AT_BOSS_LIFESPAN;
            }
```

In `addAdditionalSaveData`, inside `if (lootPending || defeatPending) {`, after `tag.put("FirstKills", writeUuids(firstKills));` add `tag.put("AscensionTrophies", writeUuids(ascensionTrophies));`. In `readAdditionalSaveData`, inside `if (tag.contains("DeathTicks")) {`, after `firstKills.addAll(readUuids(tag, "FirstKills"));` add:

```java
            ascensionTrophies.clear();
            ascensionTrophies.addAll(readUuids(tag, "AscensionTrophies"));
```

- [ ] **Step 5: The text**

In `datagen/LangGen.java`, append to `ascension()`: `add("ascension.celestialascent.unlocked", "%s: %s unlocked");`. In `datagen/LangGenDe.java`, append to `ascension()`: `de("ascension.celestialascent.unlocked", "%s: %s freigeschaltet");`. Run `./gradlew runData` (only the two lang files change).

- [ ] **Step 6: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_win_'`
Expected: `All 5 required tests passed :)`.

- [ ] **Step 7: Check the mutations**

Remove the rewards loop from `dropFromLootTable`: the three paying tests must FAIL. Move `recordAscension();` after the `Progress.recordKill` loop: `tierOneWinUnlocksTierTwo` must FAIL (tier II won after a first kill). Restore both.

- [ ] **Step 8: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1465 required tests passed :)`. `TitanTests.titanKillRecordsProgressAndOwnedLoot` (a tier I kill) still sees its core and no extra drop.

- [ ] **Step 9: Commit**

```bash
git add src/main/java/com/celestialascent/boss/ascension/AscensionRewards.java src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/AscensionWinTests.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2a: wins: every participant climbs (group rule), loot recipients get splitters and a first trophy per tier

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 17: Choosing a tier: the altars of the titans and the stars

**Files:**
- Create: `boss/ascension/AscensionAltar.java`
- Modify: `titans/AltarBlock.java`, `boss/SummonAltarBlock.java`, `boss/ascension/TierSelections.java` (its javadoc's link), `datagen/LangGen.java`, `datagen/LangGenDe.java`
- Generated: the lang files
- Test: `test/AscensionAltarTests.java`

Spec §2, Choosing: sneak + right-click on a boss's summoning block cycles through the tiers the player has unlocked at that boss; the action bar shows the tier and its cost ("Tier III · Unbound: 1 seal, 1 splitter"); a normal right-click summons as before, at the selected tier; the block remembers each player's selection (saved with it), default tier I. The summoning paths (`BossSummons.all()`):

| Boss | Summoning block | Its class | Block entity | Summon |
|---|---|---|---|---|
| Frost, Tide, Storm, Magma Titan | Shrine altar (`Titans.ALTARS`) | `titans/AltarBlock` (not a `SummonAltarBlock`) | `AltarBlock.AltarBlockEntity` (cooldown) | right-click with the element's sigil (`useItemOn`), ritual of 60 ticks, `titan.setHome(pos)` |
| Astral Seraph, Nebula Leviathan, Sun Herald | Seraph, Leviathan, Herald Altar (`Stars.altar`) | `boss/SummonAltarBlock` (only the stars use it) | `SummonAltarBlock.AltarEntity` (cooldown) | right-click with 16 Stardust, 60 ticks, `b.setHome(pos)` |
| Sentinel Construct | Imperial Pylon (unrestored) | `empire/PylonBlock` | `PylonBlock.PylonBlockEntity` (spawn timer) | no click: spawns when a player comes within 14 (every 40 ticks, 3600 apart); right-click restores the pylon (Task 18) |
| Ender Colossus | Empty Throne | `empire/ThroneBlock` | none yet (Task 18 adds `ThroneBlockEntity`) | right-click with a Dragon Heart, 60 ticks |
| Void Sovereign | Abyssal Beacon | `abyss/AbyssItems.AbyssalBeacon`: an item, no block | – (Task 18: the selection on the stack) | use deep in the Abyss, 80 ticks |

One listener (`AscensionAltar.sneakCycle`, on `PlayerInteractEvent.RightClickBlock`, both sides) handles the sneak + right-click for every block: vanilla skips a block's own use while its player sneaks with an item in hand (`ServerPlayerGameMode.useItemOn`), so the blocks' own methods could not see it; the event comes first. It acts unless the main hand holds a block (`BlockItem`): then vanilla's sneak-place runs, so players can still build against a summoning block (coordinator decision on the planner's question 15). Each block says which boss it summons (`AscensionAltar.SummoningBlock`) and its block entity holds the selections (`AscensionAltar.Holder`, `TierSelections`). At the summon, after the block's own refusals (wrong item, a boss present, the cooldown), `AscensionAltar.payFor` takes the tier's cost (nothing in creative, as the summoning item) or refuses with the missing cost on the action bar and takes nothing; the tier goes to the boss before it joins the level (`setAscensionTier`). The selection is clamped to what the player has unlocked when they summon, so a stored tier never outlives a lost one. With tiers off (`ascension.enabled`) every block offers tier I only.

- [ ] **Step 1: Write the failing tests**

Create `test/AscensionAltarTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.TierSelections;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.Stars;
import com.celestialascent.titans.AltarBlock;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Choosing a tier at the summoning blocks (B2a spec §2): cycling, the sneak listener, costs, refusal, the hand-off. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionAltarTests {
    private AscensionAltarTests() {}

    static final String ALTAR = "b2a_altar";
    static final ResourceLocation FROST = AscensionProgressTests.FROST;

    static BlockHitResult hit(BlockPos abs) {
        return new BlockHitResult(Vec3.atCenterOf(abs).add(0, 0.5, 0), Direction.UP, abs, false);
    }

    /** I to the highest unlocked and round again; per player; a stored tier above what is unlocked counts as that. */
    @GameTest(template = CoreTests.FLOOR, batch = ALTAR)
    public static void cycleThroughTheUnlockedTiers(GameTestHelper h) {
        ServerPlayer a = h.makeMockServerPlayerInLevel(), b = h.makeMockServerPlayerInLevel();
        TierSelections sel = new TierSelections();
        CoreTests.eq(h, AscensionTier.I, AscensionAltar.cycle(sel, a, FROST), "never killed: only tier I");
        AscensionProgress.set(a, FROST, 2); // tier III unlocked
        CoreTests.eq(h, AscensionTier.II, AscensionAltar.cycle(sel, a, FROST), "II");
        CoreTests.eq(h, AscensionTier.III, AscensionAltar.cycle(sel, a, FROST), "III");
        CoreTests.eq(h, AscensionTier.I, AscensionAltar.cycle(sel, a, FROST), "round to I");
        CoreTests.eq(h, AscensionTier.II, AscensionAltar.cycle(sel, a, FROST), "II again");
        CoreTests.eq(h, AscensionTier.I, AscensionAltar.selected(sel, b, FROST), "another player's own: I");
        sel.set(a.getUUID(), 5);
        CoreTests.eq(h, AscensionTier.III, AscensionAltar.selected(sel, a, FROST), "clamped to what is unlocked");
        CoreTests.eq(h, 1, AscensionAltar.next(5, 3), "next after the top is I");
        CoreTests.removePlayers(h, a, b);
        h.succeed();
    }

    /** The cost check and payment: a seal from II on, the boss's own splitters from III on, nothing taken in creative. */
    @GameTest(template = CoreTests.FLOOR, batch = ALTAR)
    public static void costsArePaidOrRefused(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(3.5, 2, 3.5));
        ResourceLocation tide = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "tide_titan");
        h.assertTrue(AscensionAltar.canPay(p, FROST, AscensionTier.I), "tier I is free");
        h.assertFalse(AscensionAltar.canPay(p, FROST, AscensionTier.II), "no seal");
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get(), 2));
        p.getInventory().add(AscensionItems.splitter(tide, 3));
        h.assertTrue(AscensionAltar.canPay(p, FROST, AscensionTier.II), "a seal is enough for II");
        h.assertFalse(AscensionAltar.canPay(p, FROST, AscensionTier.III), "another boss's splitters don't count");
        p.getInventory().add(AscensionItems.splitter(FROST, 2));
        h.assertTrue(AscensionAltar.canPay(p, FROST, AscensionTier.IV), "a seal and two of its splitters for IV");
        h.assertFalse(AscensionAltar.canPay(p, FROST, AscensionTier.V), "not three");
        CoreTests.eq(h, AscensionTier.IV, AscensionAltar.payFor(p, AscensionTier.IV, FROST), "paid");
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "one seal taken");
        CoreTests.eq(h, 0, AscensionAltar.splitters(p, FROST), "two splitters taken");
        CoreTests.eq(h, 3, AscensionAltar.splitters(p, tide), "the other boss's kept");
        h.assertTrue(AscensionAltar.payFor(p, AscensionTier.III, FROST) == null, "refused without its splitter");
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "nothing taken on a refusal");
        p.getAbilities().instabuild = true;
        CoreTests.eq(h, AscensionTier.V, AscensionAltar.payFor(p, AscensionTier.V, FROST), "creative pays nothing");
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "still one seal");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** Sneak + right-click on a shrine altar cycles (and keeps the block's own use from running); the selection is saved; a block in hand is sneak-placed instead. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_sneak")
    public static void sneakRightClickCyclesAndIsSaved(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 8), abs = h.absolutePos(rel);
        h.setBlock(rel, Titans.ALTARS.get(Element.FROST).get());
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 5.5));
        AscensionProgress.set(p, FROST, 1); // tier II unlocked
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Titans.SIGILS.get(Element.FROST).get()));
        p.setShiftKeyDown(true);
        PlayerInteractEvent.RightClickBlock e = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        h.assertTrue(e.isCanceled(), "the sneak click is the tier's, not the altar's");
        AltarBlock.AltarBlockEntity be = (AltarBlock.AltarBlockEntity) h.getLevel().getBlockEntity(abs);
        CoreTests.eq(h, 2, be.tierSelections().get(p.getUUID()), "tier II selected");
        CoreTests.eq(h, 1, p.getMainHandItem().getCount(), "the sigil is not offered");
        p.setShiftKeyDown(false);
        PlayerInteractEvent.RightClickBlock plain = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        h.assertFalse(plain.isCanceled(), "a plain click is the altar's own");
        CompoundTag tag = be.saveWithoutMetadata(h.getLevel().registryAccess());
        AltarBlock.AltarBlockEntity back = new AltarBlock.AltarBlockEntity(abs, h.getLevel().getBlockState(abs));
        back.loadWithComponents(tag, h.getLevel().registryAccess());
        CoreTests.eq(h, 2, back.tierSelections().get(p.getUUID()), "the selection survives a save");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.level.block.Blocks.STONE));
        p.setShiftKeyDown(true);
        PlayerInteractEvent.RightClickBlock build = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        h.assertFalse(build.isCanceled(), "a block in hand is sneak-placed, not a tier click");
        CoreTests.eq(h, 2, be.tierSelections().get(p.getUUID()), "a sneak-place leaves the selection");
        p.setShiftKeyDown(false);
        h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
        CoreTests.removePlayers(h, p);
        h.succeed();
    }

    /** A shrine altar refuses a tier III summon without its splitter: no titan, the sigil and the seal kept. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_refuse", timeoutTicks = 120)
    public static void summonRefusedWithoutTheCost(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 4), abs = h.absolutePos(rel);
        h.setBlock(rel, Titans.ALTARS.get(Element.FROST).get());
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        AscensionProgress.set(p, FROST, 2);
        AltarBlock.AltarBlockEntity be = (AltarBlock.AltarBlockEntity) h.getLevel().getBlockEntity(abs);
        be.tierSelections().set(p.getUUID(), 3);
        ItemStack sigil = new ItemStack(Titans.SIGILS.get(Element.FROST).get());
        p.setItemInHand(InteractionHand.MAIN_HAND, sigil);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        BlockState state = h.getLevel().getBlockState(abs);
        CoreTests.eq(h, ItemInteractionResult.CONSUME, state.useItemOn(sigil, h.getLevel(), p, InteractionHand.MAIN_HAND, hit(abs)), "answered");
        CoreTests.eq(h, 1, p.getMainHandItem().getCount(), "the sigil kept");
        CoreTests.eq(h, 1, AscensionAltar.seals(p), "the seal kept");
        h.runAfterDelay(80, () -> {
            List<FrostTitan> titans = h.getLevel().getEntitiesOfClass(FrostTitan.class, new AABB(abs).inflate(32));
            h.assertTrue(titans.isEmpty(), "no titan came");
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            CoreTests.removePlayers(h, p);
            h.succeed();
        });
    }

    /** A paid tier III summon at a shrine altar: the seal and the titan's splitter taken, the titan comes at tier III. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_summon", timeoutTicks = 160)
    public static void titanAltarSummonsAtTheSelectedTier(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 4), abs = h.absolutePos(rel);
        h.setBlock(rel, Titans.ALTARS.get(Element.FROST).get());
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        AscensionProgress.set(p, FROST, 2);
        AltarBlock.AltarBlockEntity be = (AltarBlock.AltarBlockEntity) h.getLevel().getBlockEntity(abs);
        be.tierSelections().set(p.getUUID(), 3);
        ItemStack sigil = new ItemStack(Titans.SIGILS.get(Element.FROST).get());
        p.setItemInHand(InteractionHand.MAIN_HAND, sigil);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        p.getInventory().add(AscensionItems.splitter(FROST, 1));
        h.getLevel().getBlockState(abs).useItemOn(sigil, h.getLevel(), p, InteractionHand.MAIN_HAND, hit(abs));
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "the seal taken");
        CoreTests.eq(h, 0, AscensionAltar.splitters(p, FROST), "the splitter taken");
        CoreTests.eq(h, 0, p.getMainHandItem().getCount(), "the sigil offered");
        h.succeedWhen(() -> {
            List<FrostTitan> titans = h.getLevel().getEntitiesOfClass(FrostTitan.class, new AABB(abs).inflate(32));
            h.assertTrue(titans.size() == 1, "the titan came");
            FrostTitan titan = titans.get(0);
            CoreTests.eq(h, AscensionTier.III, titan.ascensionTier(), "at tier III");
            titan.discard();
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            CoreTests.removePlayers(h, p);
        });
    }

    /** A celestial altar (a SummonAltarBlock) hands its tier over too: the Seraph at tier II for a seal and its Stardust. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_stars", timeoutTicks = 160)
    public static void celestialAltarSummonsAtTheSelectedTier(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 3), abs = h.absolutePos(rel);
        h.setBlock(rel, Stars.SERAPH_ALTAR.get());
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        ResourceLocation seraph = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "astral_seraph");
        AscensionProgress.set(p, seraph, 1);
        ItemStack dust = new ItemStack(Stars.STARDUST.get(), 16);
        p.setItemInHand(InteractionHand.MAIN_HAND, dust);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        p.setShiftKeyDown(true);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        p.setShiftKeyDown(false);
        h.getLevel().getBlockState(abs).useItemOn(dust, h.getLevel(), p, InteractionHand.MAIN_HAND, hit(abs));
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "the seal taken");
        CoreTests.eq(h, 0, p.getMainHandItem().getCount(), "the Stardust offered");
        h.succeedWhen(() -> {
            List<AstralSeraph> found = h.getLevel().getEntitiesOfClass(AstralSeraph.class, new AABB(abs).inflate(32));
            h.assertTrue(found.size() == 1, "the Seraph came");
            CoreTests.eq(h, AscensionTier.II, found.get(0).ascensionTier(), "at tier II");
            found.get(0).discard();
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            CoreTests.removePlayers(h, p);
        });
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class AscensionAltar`.

- [ ] **Step 3: The altar logic and the listener**

Create `boss/ascension/AscensionAltar.java`:

```java
package com.celestialascent.boss.ascension;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * The summoning blocks' side of the tiers (B2a spec §2, Choosing and Costs): what a player has selected at a block, the
 * sneak + right-click that cycles it, what a tier costs on top of the summoning item and the payment at the summon.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class AscensionAltar {
    private AscensionAltar() {}

    /** A boss's summoning block: the boss (its id) it summons in this state, or null when it summons none now. */
    public interface SummoningBlock {
        @Nullable
        ResourceLocation ascensionBoss(BlockState state);
    }

    /** A summoning block's entity: the tier each player has selected there, saved with it. */
    public interface Holder {
        TierSelections tierSelections();
    }

    /** The tier a player summons a boss at for a stored choice: the choice, clamped to what they have unlocked; I with tiers off. */
    public static AscensionTier selected(int chosen, Player p, ResourceLocation boss) {
        if (!AscensionTier.enabled()) return AscensionTier.I;
        return AscensionTier.of(Math.min(chosen, AscensionProgress.unlocked(p, boss).number));
    }

    /** The tier this player summons the boss at from this block. */
    public static AscensionTier selected(TierSelections sel, Player p, ResourceLocation boss) {
        return selected(sel.get(p.getUUID()), p, boss);
    }

    /** The tier after {@code now} among I to {@code unlocked}, round to I after the top. */
    public static int next(int now, int unlocked) {
        return now >= unlocked ? 1 : now + 1;
    }

    /** Sneak + right-click: the next unlocked tier, stored for the player, shown on the action bar. */
    public static AscensionTier cycle(TierSelections sel, ServerPlayer p, ResourceLocation boss) {
        AscensionTier t = cycled(sel.get(p.getUUID()), p, boss);
        sel.set(p.getUUID(), t.number);
        return t;
    }

    private static AscensionTier cycled(int chosen, ServerPlayer p, ResourceLocation boss) {
        if (!AscensionTier.enabled()) {
            p.displayClientMessage(Component.translatable("ascension.celestialascent.off").withStyle(ChatFormatting.GRAY), true);
            return AscensionTier.I;
        }
        AscensionTier unlocked = AscensionProgress.unlocked(p, boss);
        AscensionTier t = AscensionTier.of(next(selected(chosen, p, boss).number, unlocked.number));
        Component line = unlocked == AscensionTier.I ? Component.translatable("ascension.celestialascent.first_kill")
                : Component.translatable("ascension.celestialascent.selected", t.title(), t.costText());
        p.displayClientMessage(line.copy().withColor(CelestialBoss.accentColor(boss.getPath())), true);
        return t;
    }

    /** Ascension Seals in the player's inventory. */
    public static int seals(Player p) {
        return count(p, s -> s.is(AscensionItems.SEAL.get()));
    }

    /** That boss's splitters in the player's inventory. */
    public static int splitters(Player p, ResourceLocation boss) {
        return count(p, s -> s.is(AscensionItems.SPLITTER.get()) && boss.equals(AscensionItems.bossOf(s)));
    }

    /** Whether the player can pay a summon at this tier on top of its item (in creative always). */
    public static boolean canPay(Player p, ResourceLocation boss, AscensionTier t) {
        return p.getAbilities().instabuild || (seals(p) >= t.seals() && splitters(p, boss) >= t.splitters());
    }

    /** Takes a tier's cost from the inventory (nothing in creative). Check {@link #canPay} first. */
    public static void pay(Player p, ResourceLocation boss, AscensionTier t) {
        if (p.getAbilities().instabuild) return;
        take(p, s -> s.is(AscensionItems.SEAL.get()), t.seals());
        take(p, s -> s.is(AscensionItems.SPLITTER.get()) && boss.equals(AscensionItems.bossOf(s)), t.splitters());
    }

    /** The refusal on the action bar: "Tier III · Unbound needs 1 seal, 1 splitter". */
    public static void refuse(Player p, AscensionTier t) {
        p.displayClientMessage(Component.translatable("ascension.celestialascent.missing", t.title(), t.costText())
                .withStyle(ChatFormatting.RED), true);
    }

    /** A summon at this tier, paid: the tier, its cost taken; or null after the refusal was shown, nothing taken. */
    public static @Nullable AscensionTier payFor(Player p, AscensionTier t, ResourceLocation boss) {
        if (!canPay(p, boss, t)) {
            refuse(p, t);
            return null;
        }
        pay(p, boss, t);
        return t;
    }

    /** A summon at a block, paid: the player's selection there ({@link #selected}), or null after a refusal. */
    public static @Nullable AscensionTier payFor(Player p, TierSelections sel, ResourceLocation boss) {
        return payFor(p, selected(sel, p, boss), boss);
    }

    /** The Abyssal Beacon (an item): the tier selected on the stack ({@link AscensionItems#TIER}), clamped as at a block. */
    public static AscensionTier selectedOnStack(ItemStack stack, Player p, ResourceLocation boss) {
        return selected(stack.getOrDefault(AscensionItems.TIER.get(), 1), p, boss);
    }

    /** Sneak + use of the Abyssal Beacon: the next unlocked tier, kept on the stack (none for tier I). */
    public static AscensionTier cycleStack(ItemStack stack, ServerPlayer p, ResourceLocation boss) {
        AscensionTier t = cycled(stack.getOrDefault(AscensionItems.TIER.get(), 1), p, boss);
        if (t == AscensionTier.I) stack.remove(AscensionItems.TIER.get());
        else stack.set(AscensionItems.TIER.get(), t.number);
        return t;
    }

    private static int count(Player p, Predicate<ItemStack> what) {
        Inventory inv = p.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (what.test(s)) n += s.getCount();
        }
        return n;
    }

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

    /**
     * Sneak + right-click on a summoning block, with anything but a block in the main hand (a block is sneak-placed as in
     * vanilla, so players can still build against it): the next tier there, instead of the block's own use
     * or the item's (both sides cancel, the client swings). Vanilla skips a block's own use while its player sneaks with
     * an item in hand, so the blocks could not see it themselves.
     */
    @SubscribeEvent
    public static void sneakCycle(PlayerInteractEvent.RightClickBlock e) {
        Player p = e.getEntity();
        if (e.getHand() != InteractionHand.MAIN_HAND || !p.isSecondaryUseActive()) return;
        if (p.getMainHandItem().getItem() instanceof net.minecraft.world.item.BlockItem) return; // sneak-place stays vanilla's
        BlockState state = e.getLevel().getBlockState(e.getPos());
        if (!(state.getBlock() instanceof SummoningBlock block)) return;
        ResourceLocation boss = block.ascensionBoss(state);
        if (boss == null) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide()));
        BlockEntity be = e.getLevel().getBlockEntity(e.getPos());
        if (p instanceof ServerPlayer sp && be instanceof Holder holder) {
            cycle(holder.tierSelections(), sp, boss);
            be.setChanged();
        }
    }
}
```

In `boss/ascension/TierSelections.java`, turn the javadoc's `{@code AscensionAltar.selected}` into `{@link AscensionAltar#selected(TierSelections, net.minecraft.world.entity.player.Player, net.minecraft.resources.ResourceLocation)}`.

- [ ] **Step 4: The shrine altars**

In `titans/AltarBlock.java`:
- add the imports `com.celestialascent.boss.ascension.AscensionAltar`, `com.celestialascent.boss.ascension.AscensionTier`, `com.celestialascent.boss.ascension.TierSelections`, `net.minecraft.resources.ResourceLocation`;
- change the class header to `public class AltarBlock extends FacingBlock implements EntityBlock, AscensionAltar.SummoningBlock {` and add:

```java
    /** The titan of its element (B2a: the tier its players select here is for it). */
    @Override
    public ResourceLocation ascensionBoss(BlockState state) {
        return EntityType.getKey(Titans.titanType(element));
    }
```

- in `useItemOn`, replace

```java
        if (!player.getAbilities().instabuild) stack.shrink(1);
        be.lastSummon = level.getGameTime();
```

with

```java
        // The selected tier's cost (B2a), after the altar's own refusals: a refusal takes nothing, not the sigil either.
        AscensionTier tier = AscensionAltar.payFor(player, be.tierSelections(), ascensionBoss(state));
        if (tier == null) return ItemInteractionResult.CONSUME;
        if (!player.getAbilities().instabuild) stack.shrink(1);
        be.lastSummon = level.getGameTime();
```

and `startRitual(sl, pos, dir, be);` with `startRitual(sl, pos, dir, be, tier);`;
- change `private void startRitual(ServerLevel sl, BlockPos pos, Vec3 dir, AltarBlockEntity be)` to `private void startRitual(ServerLevel sl, BlockPos pos, Vec3 dir, AltarBlockEntity be, AscensionTier tier)` and in it replace `titan.setHome(pos);` with

```java
            titan.setAscensionTier(tier); // before it joins the level: its intro, bar and health know it
            titan.setHome(pos);
```

- replace the class `AltarBlockEntity` with:

```java
    /** Remembers the last summon time so each altar has a cooldown, and each player's selected tier (B2a). */
    public static class AltarBlockEntity extends BlockEntity implements AscensionAltar.Holder {
        long lastSummon;
        boolean ritualActive;
        private final TierSelections tiers = new TierSelections();

        public AltarBlockEntity(BlockPos pos, BlockState state) {
            super(Titans.ALTAR_BE.get(), pos, state);
        }

        @Override
        public TierSelections tierSelections() {
            return tiers;
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
            super.saveAdditional(tag, lookup);
            tag.putLong("LastSummon", lastSummon);
            tiers.save(tag);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
            super.loadAdditional(tag, lookup);
            lastSummon = tag.getLong("LastSummon");
            tiers.load(tag);
        }
    }
```

- [ ] **Step 5: The celestial altars**

In `boss/SummonAltarBlock.java`:
- add the imports `com.celestialascent.boss.ascension.AscensionAltar`, `com.celestialascent.boss.ascension.AscensionTier`, `com.celestialascent.boss.ascension.TierSelections`;
- change the class header to `public class SummonAltarBlock extends FacingBlock implements EntityBlock, AscensionAltar.SummoningBlock {` and add:

```java
    /** The boss it summons (B2a: the tier its players select here is for it). */
    @Override
    public ResourceLocation ascensionBoss(BlockState state) {
        return EntityType.getKey(boss.get());
    }
```

- in `useItemOn`, replace

```java
        if (!player.getAbilities().instabuild) stack.shrink(count);
        be.last = level.getGameTime();
```

with

```java
        // The selected tier's cost (B2a), after the altar's own refusals: a refusal takes nothing, not the offering either.
        AscensionTier tier = AscensionAltar.payFor(player, be.tierSelections(), ascensionBoss(state));
        if (tier == null) return ItemInteractionResult.CONSUME;
        if (!player.getAbilities().instabuild) stack.shrink(count);
        be.last = level.getGameTime();
```

and inside the `Scheduler.later(sl, 60, ...)` replace `b.setHome(pos);` with

```java
            b.setAscensionTier(tier); // before it joins the level: its intro, bar and health know it
            b.setHome(pos);
```

- replace the class `AltarEntity` with:

```java
    public static class AltarEntity extends BlockEntity implements AscensionAltar.Holder {
        long last;
        boolean ritual;
        private final TierSelections tiers = new TierSelections();

        public AltarEntity(BlockPos pos, BlockState state) {
            super(BE.get(), pos, state);
        }

        @Override
        public TierSelections tierSelections() {
            return tiers;
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
            super.saveAdditional(tag, lookup);
            tag.putLong("Last", last);
            tiers.save(tag);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
            super.loadAdditional(tag, lookup);
            last = tag.getLong("Last");
            tiers.load(tag);
        }
    }
```

- [ ] **Step 6: The texts**

In `datagen/LangGen.java`, append to `ascension()`:

```java
        add("ascension.celestialascent.selected", "%s: %s");
        add("ascension.celestialascent.first_kill", "Tier II opens with the first kill");
        add("ascension.celestialascent.off", "Ascension tiers are off on this server");
        add("ascension.celestialascent.missing", "%s needs %s");
```

In `datagen/LangGenDe.java`, append to `ascension()`:

```java
        de("ascension.celestialascent.selected", "%s: %s");
        de("ascension.celestialascent.first_kill", "Stufe II öffnet sich mit dem ersten Sieg");
        de("ascension.celestialascent.off", "Aufstiegsstufen sind auf diesem Server abgeschaltet");
        de("ascension.celestialascent.missing", "%s braucht %s");
```

Run `./gradlew runData` (only the two lang files change).

- [ ] **Step 7: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_altar'`
Expected: `All 6 required tests passed :)`.

- [ ] **Step 8: Check the mutations**

Remove `if (tier == null) return ItemInteractionResult.CONSUME;` from `AltarBlock.useItemOn`: `summonRefusedWithoutTheCost` must FAIL. Remove `titan.setAscensionTier(tier);`: `titanAltarSummonsAtTheSelectedTier` must FAIL. Make `sneakCycle` return at once: `sneakRightClickCyclesAndIsSaved` and `celestialAltarSummonsAtTheSelectedTier` must FAIL. Remove the `BlockItem` check: `sneakRightClickCyclesAndIsSaved` must FAIL at "a block in hand is sneak-placed". Restore all.

- [ ] **Step 9: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1471 required tests passed :)`.

- [ ] **Step 10: Commit**

```bash
git add src/main/java/com/celestialascent/boss/ascension/AscensionAltar.java src/main/java/com/celestialascent/boss/ascension/TierSelections.java src/main/java/com/celestialascent/titans/AltarBlock.java src/main/java/com/celestialascent/boss/SummonAltarBlock.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/AscensionAltarTests.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2a: choosing a tier (sneak + right-click), its cost and the hand-off at the shrine and celestial altars

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 18: The pylon, the throne and the Abyssal Beacon

**Files:**
- Create: `empire/ThroneBlockEntity.java`
- Modify: `empire/PylonBlock.java`, `empire/ThroneBlock.java`, `empire/Empire.java` (`THRONE_BE`), `abyss/AbyssItems.java`
- Test: `test/AscensionAltarTests.java` (three tests added)

- **The Imperial Pylon** summons no one by a click: an unrestored pylon calls a Sentinel when a survival player comes within 14 blocks (`PylonBlockEntity.serverTick`, every 40 ticks, 3600 apart; its right-click restores it). So: sneak + right-click selects the tier there (the listener; a restored pylon calls no one, so it offers nothing: `ascensionBoss` null), and the Sentinel it calls comes at the tier of the nearest player within those 14 blocks, paid from that player's inventory; one who cannot pay gets the refusal on the action bar and the Sentinel at tier I (the pylon calls whatever happens, as before).
- **The Empty Throne** has no block entity: it gets `ThroneBlockEntity` (holding only the selections). A throne already placed in a world has none saved; `Level.getBlockEntity` makes one on first use (`LevelChunk.EntityCreationType.IMMEDIATE`), so old capitals work without a conversion.
- **The Abyssal Beacon** is an item (use it deep in the Abyss): the selection lives on the stack (`AscensionItems.TIER`); sneak + use cycles it (anywhere: choosing summons nothing), a plain use summons at it, clamped to what the user has unlocked and paid as at a block. The beacon is consumed by the summon, its selection with it.

- [ ] **Step 1: Write the failing tests**

Add to `test/AscensionAltarTests.java` the imports

```java
import com.celestialascent.abyss.Abyss;
import com.celestialascent.core.FacingBlock;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.empire.PylonBlock;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.empire.ThroneBlockEntity;
```

and these tests:

```java
    /** The throne gets its block entity, cycles, and wakes the Colossus at the selected tier for a seal and its heart. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_throne", timeoutTicks = 160)
    public static void throneSummonsAtTheSelectedTier(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 3), abs = h.absolutePos(rel);
        h.setBlock(rel, Empire.THRONE.get().defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
        h.assertTrue(h.getLevel().getBlockEntity(abs) instanceof ThroneBlockEntity, "the throne has its block entity");
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 1.5));
        ResourceLocation colossus = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "ender_colossus");
        AscensionProgress.set(p, colossus, 1);
        ItemStack heart = new ItemStack(Empire.DRAGON_HEART.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, heart);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        p.setShiftKeyDown(true);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, abs, hit(abs)));
        p.setShiftKeyDown(false);
        CoreTests.eq(h, 2, ((ThroneBlockEntity) h.getLevel().getBlockEntity(abs)).tierSelections().get(p.getUUID()), "tier II selected");
        h.getLevel().getBlockState(abs).useItemOn(heart, h.getLevel(), p, InteractionHand.MAIN_HAND, hit(abs));
        CoreTests.eq(h, 0, AscensionAltar.seals(p), "the seal taken");
        h.succeedWhen(() -> {
            List<EnderColossus> found = h.getLevel().getEntitiesOfClass(EnderColossus.class, new AABB(abs).inflate(32));
            h.assertTrue(found.size() == 1, "the Colossus woke");
            CoreTests.eq(h, AscensionTier.II, found.get(0).ascensionTier(), "at tier II");
            found.get(0).discard();
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            CoreTests.removePlayers(h, p);
        });
    }

    /** The pylon calls its Sentinel at the tier of the nearest player near it, paid from that player's seal. */
    @GameTest(template = CoreTests.FLOOR, batch = "b2a_altar_pylon", timeoutTicks = 160)
    public static void pylonCallsAtTheNearestPlayersTier(GameTestHelper h) {
        BlockPos rel = new BlockPos(8, 2, 3), abs = h.absolutePos(rel);
        h.setBlock(rel, Empire.PYLON.get());
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 9.5));
        ResourceLocation sentinel = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "sentinel_construct");
        AscensionProgress.set(p, sentinel, 1);
        p.getInventory().add(new ItemStack(AscensionItems.SEAL.get()));
        PylonBlock.PylonBlockEntity be = (PylonBlock.PylonBlockEntity) h.getLevel().getBlockEntity(abs);
        be.tierSelections().set(p.getUUID(), 2);
        h.succeedWhen(() -> {
            List<SentinelConstruct> found = h.getLevel().getEntitiesOfClass(SentinelConstruct.class, new AABB(abs).inflate(32));
            h.assertTrue(found.size() == 1, "the pylon called its Sentinel");
            CoreTests.eq(h, AscensionTier.II, found.get(0).ascensionTier(), "at the player's tier II");
            CoreTests.eq(h, 0, AscensionAltar.seals(p), "paid with the player's seal");
            found.get(0).discard();
            h.setBlock(rel, net.minecraft.world.level.block.Blocks.AIR);
            CoreTests.removePlayers(h, p);
        });
    }

    /** Sneak + use of the Abyssal Beacon cycles the tier kept on it (anywhere); the summon clamps it to what is unlocked. */
    @GameTest(template = CoreTests.FLOOR, batch = ALTAR)
    public static void beaconKeepsItsTierOnTheStack(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        ResourceLocation sovereign = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "void_sovereign");
        AscensionProgress.set(p, sovereign, 2);
        ItemStack beacon = new ItemStack(Abyss.ABYSSAL_BEACON.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, beacon);
        p.setShiftKeyDown(true);
        beacon.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        CoreTests.eq(h, 2, beacon.get(AscensionItems.TIER.get()), "II on the beacon");
        beacon.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        CoreTests.eq(h, 3, beacon.get(AscensionItems.TIER.get()), "III");
        beacon.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        h.assertFalse(beacon.has(AscensionItems.TIER.get()), "round to I: no tier kept");
        CoreTests.eq(h, 1, beacon.getCount(), "choosing never uses it up");
        beacon.set(AscensionItems.TIER.get(), 5);
        CoreTests.eq(h, AscensionTier.III, AscensionAltar.selectedOnStack(beacon, p, sovereign), "clamped to what is unlocked");
        CoreTests.removePlayers(h, p);
        h.succeed();
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class ThroneBlockEntity`.

- [ ] **Step 3: The pylon**

In `empire/PylonBlock.java`:
- add the imports `com.celestialascent.boss.ascension.AscensionAltar`, `com.celestialascent.boss.ascension.AscensionTier`, `com.celestialascent.boss.ascension.TierSelections`, `net.minecraft.resources.ResourceLocation`, `net.minecraft.world.phys.Vec3`, `java.util.Comparator`, `java.util.List`;
- change the class header to `public class PylonBlock extends Block implements EntityBlock, AscensionAltar.SummoningBlock {` and add:

```java
    /** The Sentinel Construct, while it is unrestored (a restored pylon calls no one: no tier to choose). */
    @Override
    public ResourceLocation ascensionBoss(BlockState state) {
        return state.getValue(RESTORED) ? null : EntityType.getKey(Empire.SENTINEL.get());
    }
```

- replace the class `PylonBlockEntity` with:

```java
    /**
     * Spawns a Sentinel Construct when players approach an unrestored pylon (3 min cooldown), at the tier the nearest of
     * them selected here (B2a), paid from their inventory; one who cannot pay calls it at tier I.
     */
    public static class PylonBlockEntity extends BlockEntity implements AscensionAltar.Holder {
        private long lastSpawn = -100000;
        private final TierSelections tiers = new TierSelections();

        public PylonBlockEntity(BlockPos pos, BlockState state) {
            super(Empire.PYLON_BE.get(), pos, state);
        }

        @Override
        public TierSelections tierSelections() {
            return tiers;
        }

        void serverTick(ServerLevel level, BlockPos pos) {
            if (level.getGameTime() % 40 != 0 || level.getGameTime() - lastSpawn < 3600) return;
            AABB near = new AABB(pos).inflate(14);
            List<Player> close = level.getEntitiesOfClass(Player.class, near, p -> !p.isSpectator() && !p.isCreative());
            if (close.isEmpty()) return;
            if (!level.getEntitiesOfClass(SentinelConstruct.class, new AABB(pos).inflate(32)).isEmpty()) return;
            SentinelConstruct s = Empire.SENTINEL.get().create(level);
            if (s == null) return;
            Vec3 c = Vec3.atCenterOf(pos);
            Player caller = close.stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(c))).orElseThrow();
            ResourceLocation id = EntityType.getKey(Empire.SENTINEL.get());
            AscensionTier tier = AscensionAltar.selected(tiers, caller, id);
            if (AscensionAltar.canPay(caller, id, tier)) {
                AscensionAltar.pay(caller, id, tier);
            } else {
                AscensionAltar.refuse(caller, tier);
                tier = AscensionTier.I;
            }
            s.setAscensionTier(tier);
            s.moveTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 3.5, 180, 0);
            s.setHome(pos);
            level.addFreshEntity(s);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, s.getX(), s.getY() + 1.5, s.getZ(), 60, 0.6, 1.2, 0.6, 0.1);
            level.playSound(null, pos, SoundEvents.IRON_GOLEM_REPAIR, SoundSource.HOSTILE, 2f, 0.5f);
            lastSpawn = level.getGameTime();
            setChanged();
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
            super.saveAdditional(tag, lookup);
            tag.putLong("LastSpawn", lastSpawn);
            tiers.save(tag);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
            super.loadAdditional(tag, lookup);
            lastSpawn = tag.getLong("LastSpawn");
            tiers.load(tag);
        }
    }
```

- [ ] **Step 4: The throne**

Create `empire/ThroneBlockEntity.java`:

```java
package com.celestialascent.empire;

import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.boss.ascension.TierSelections;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Empty Throne's entity (B2a): each player's selected tier. A throne placed before B2a has none saved; the level
 * makes one the first time it is asked for ({@code Level.getBlockEntity}).
 */
public class ThroneBlockEntity extends BlockEntity implements AscensionAltar.Holder {
    private final TierSelections tiers = new TierSelections();

    public ThroneBlockEntity(BlockPos pos, BlockState state) {
        super(Empire.THRONE_BE.get(), pos, state);
    }

    @Override
    public TierSelections tierSelections() {
        return tiers;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        tiers.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        tiers.load(tag);
    }
}
```

In `empire/Empire.java`, after `PYLON_BE` add:

```java
    /** The Empty Throne's entity: the tier each player selected there (B2a). */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ThroneBlockEntity>> THRONE_BE =
            CAReg.BLOCK_ENTITIES.register("empty_throne", () -> BlockEntityType.Builder.of(ThroneBlockEntity::new, THRONE.get()).build(null));
```

In `empire/ThroneBlock.java`:
- add the imports `com.celestialascent.boss.ascension.AscensionAltar`, `com.celestialascent.boss.ascension.AscensionTier`, `net.minecraft.resources.ResourceLocation`, `net.minecraft.world.entity.EntityType`, `net.minecraft.world.level.block.EntityBlock`, `net.minecraft.world.level.block.entity.BlockEntity`, `org.jetbrains.annotations.Nullable`;
- change the class header to `public class ThroneBlock extends FacingBlock implements EntityBlock, AscensionAltar.SummoningBlock {` and add:

```java
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ThroneBlockEntity(pos, state);
    }

    /** The Ender Colossus (B2a: the tier its players select here is for it). */
    @Override
    public ResourceLocation ascensionBoss(BlockState state) {
        return EntityType.getKey(Empire.COLOSSUS.get());
    }
```

- in `useItemOn`, replace

```java
        if (!player.getAbilities().instabuild) stack.shrink(1);
        Vec3 c = Vec3.atCenterOf(pos);
```

with

```java
        // The selected tier's cost (B2a), after the throne's own refusal: a refusal takes nothing, not the heart either.
        if (!(level.getBlockEntity(pos) instanceof ThroneBlockEntity be)) return ItemInteractionResult.FAIL;
        AscensionTier tier = AscensionAltar.payFor(player, be.tierSelections(), ascensionBoss(state));
        if (tier == null) return ItemInteractionResult.CONSUME;
        if (!player.getAbilities().instabuild) stack.shrink(1);
        Vec3 c = Vec3.atCenterOf(pos);
```

and in the `Scheduler.later(sl, 60, ...)` replace `boss.setHome(pos);` with

```java
            boss.setAscensionTier(tier); // before it joins the level: its intro, bar and health know it
            boss.setHome(pos);
```

- [ ] **Step 5: The Abyssal Beacon**

In `abyss/AbyssItems.java`, add the imports `com.celestialascent.boss.ascension.AscensionAltar`, `com.celestialascent.boss.ascension.AscensionTier`, `net.minecraft.resources.ResourceLocation`, `net.minecraft.world.entity.EntityType`. In `AbyssalBeacon.use`, replace

```java
            ItemStack stack = player.getItemInHand(hand);
            if (!(level instanceof ServerLevel sl)) return InteractionResultHolder.success(stack);
```

with

```java
            ItemStack stack = player.getItemInHand(hand);
            ResourceLocation sovereign = EntityType.getKey(Abyss.VOID_SOVEREIGN.get());
            if (player.isSecondaryUseActive()) {
                // Sneak + use: the next tier unlocked at the Void Sovereign, kept on the beacon (B2a); choosing summons nothing.
                if (player instanceof ServerPlayer sp) AscensionAltar.cycleStack(stack, sp, sovereign);
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
            }
            if (!(level instanceof ServerLevel sl)) return InteractionResultHolder.success(stack);
```

replace

```java
            if (!player.getAbilities().instabuild) stack.shrink(1);
            Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
```

with

```java
            // The tier kept on the beacon, clamped to what this player has unlocked, and its cost (B2a).
            AscensionTier tier = AscensionAltar.payFor(player, AscensionAltar.selectedOnStack(stack, player, sovereign), sovereign);
            if (tier == null) return InteractionResultHolder.fail(stack);
            if (!player.getAbilities().instabuild) stack.shrink(1);
            Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
```

and in the `Scheduler.later(sl, 80, ...)` replace `boss.setHome(g);` with

```java
                boss.setAscensionTier(tier); // before it joins the level: its intro, bar and health know it
                boss.setHome(g);
```

- [ ] **Step 6: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b2a_altar'`
Expected: `All 9 required tests passed :)`.

- [ ] **Step 7: Check the mutations**

Remove `s.setAscensionTier(tier);` from the pylon: `pylonCallsAtTheNearestPlayersTier` must FAIL. Remove `boss.setAscensionTier(tier);` from the throne: `throneSummonsAtTheSelectedTier` must FAIL. Restore both.

- [ ] **Step 8: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1474 required tests passed :)`. The Colossus, Sentinel and Sovereign tests that spawn their bosses directly are untouched; the pylon and throne tests (if any) at tier I behave as before.

- [ ] **Step 9: Commit**

```bash
git add src/main/java/com/celestialascent/empire/PylonBlock.java src/main/java/com/celestialascent/empire/ThroneBlock.java src/main/java/com/celestialascent/empire/ThroneBlockEntity.java src/main/java/com/celestialascent/empire/Empire.java src/main/java/com/celestialascent/abyss/AbyssItems.java src/main/java/com/celestialascent/test/AscensionAltarTests.java
git commit -F - <<'EOF'
B2a: tiers at the Imperial Pylon (nearest player's), the Empty Throne (new block entity) and the Abyssal Beacon (on the stack)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 4: texts

### Task 19: The Codex chapter "Ascension Tiers" / "Aufstiegsstufen" and the front page's tiers

**Files:**
- Modify: `guide/GuideChapters.java` (the chapter after `difficulty`), `guide/GuideUi.java` (the front page's tier lines), `client/GuideScreen.java` (their tooltip), `test/GuideTests.java` (two tests)
- Generated: the lang files

The spec (§4, Texts) asks for a chapter "Ascension" / "Aufstieg"; the Codex already has a chapter titled "Ascension" / "Der Aufstieg" (`ascendant`, the Ascendant armor), so this one is "Ascension Tiers" / "Aufstiegsstufen" (id `ascension_tiers`; see the report's question). Its numbers come from the code and a test checks them, as `difficultyChapter` does: the table from `AscensionTier.DEFAULT_HEALTH` / `DEFAULT_DAMAGE` (the texts quote the defaults, never the server's config, as B1's chapter quotes the presets), the costs and rewards from `seals()`, `splitters()`, `splitterReward()`, the adds' 4 to 6 from `CelestialBoss.MAX_MINIONS` and `AscensionTier.cap`, the 50 % from `REINFORCED`, the rage's 25 % and 20 % from `RAGE_SHARE` and `RAGE_PACE`, the cap's 16 from `OneShotCap.SHARE` and `BossReference.BASE_HEALTH`. German: the boss's stages are "Kampfphasen" here, because "Stufe" is the tier (the spec's "Stufe IV · Bedrängend"). "The Codex shows each boss's reached tier" (§2): the front page's "Bosses defeated" line gets a tooltip listing each boss's highest tier won (`GuideUi.tierLines`, from `AscensionSync.clientWon`).

- [ ] **Step 1: Write the failing tests**

In `test/GuideTests.java`, add the imports `com.celestialascent.boss.ascension.AscensionTier`, `com.celestialascent.boss.ascension.OneShotCap`, `com.celestialascent.boss.difficulty.BossReference`, `com.celestialascent.guide.GuideUi`, `net.minecraft.network.chat.Component`, `net.minecraft.network.chat.contents.TranslatableContents`, and these tests:

```java
    /** The chapter "Ascension Tiers" (B2a spec §4): after Difficulty, both languages, every number from the code. */
    @GameTest(template = CoreTests.FLOOR)
    public static void ascensionChapter(GameTestHelper h) {
        GuideBook.Chapter c = GuideChapters.byId("ascension_tiers");
        h.assertTrue(c != null, "the codex has an Ascension Tiers chapter");
        List<String> order = GuideChapters.ALL.stream().map(GuideBook.Chapter::id).toList();
        h.assertTrue(order.indexOf("ascension_tiers") == order.indexOf("difficulty") + 1, "right after Difficulty: " + order);
        Map<String, String> en = langFile("en_us"), de = langFile("de_de");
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
        String p = GuideBook.PREFIX + "ascension_tiers.";
        String tiers = en.get(p + "tiers.list"), tiersDe = de.get(p + "tiers.list");
        String[] names = {"Empowered", "Unbound", "Besieging", "Relentless"};
        for (AscensionTier t : List.of(AscensionTier.II, AscensionTier.III, AscensionTier.IV, AscensionTier.V)) {
            int i = t.number - 2;
            for (String part : List.of("Tier " + t.roman() + ", " + names[i], pct(AscensionTier.DEFAULT_HEALTH.get(i)) + "%% health",
                    pct(AscensionTier.DEFAULT_DAMAGE.get(i)) + "%% damage")) {
                h.assertTrue(tiers.contains(part), "the tiers say \"" + part + "\": " + tiers);
            }
            h.assertTrue(tiersDe.contains(pct(AscensionTier.DEFAULT_HEALTH.get(i)) + " %% Lebenspunkte"), "German health of " + t);
        }
        int cap = CelestialBoss.MAX_MINIONS;
        for (String part : List.of(pct(AscensionTier.REINFORCED - 1) + "%% more minions", "(" + AscensionTier.IV.cap(cap) + " instead of " + cap + ")",
                "last " + pct(AscensionTier.REINFORCED - 1) + "%% longer", "below " + pct(AscensionTier.RAGE_SHARE) + "%%",
                pct(1 - AscensionTier.RAGE_PACE) + "%% faster")) {
            h.assertTrue(tiers.contains(part), "the tiers say \"" + part + "\": " + tiers);
        }
        String costs = en.get(p + "costs.text");
        for (String part : List.of("tier II costs " + AscensionTier.II.seals() + " Ascension Seal",
                "tier III 1 seal and " + AscensionTier.III.splitters() + " Ascension Splitter", "tier IV 1 seal and " + AscensionTier.IV.splitters() + " splitters",
                "tier V 1 seal and " + AscensionTier.V.splitters() + " splitters")) {
            h.assertTrue(costs.contains(part), "the costs say \"" + part + "\": " + costs);
        }
        String rewards = en.get(p + "rewards.text");
        String counts = AscensionTier.II.splitterReward() + " at tier II, " + AscensionTier.III.splitterReward() + " at III, "
                + AscensionTier.IV.splitterReward() + " at IV, " + AscensionTier.V.splitterReward() + " at V";
        h.assertTrue(rewards.contains(counts), "the rewards say \"" + counts + "\": " + rewards);
        String capText = en.get(p + "tiers.cap");
        h.assertTrue(capText.contains("more than " + Math.round(OneShotCap.SHARE * BossReference.BASE_HEALTH) + " health"), "the cap: " + capText);
        h.succeed();
    }

    /** The front page's tooltip: each boss's highest tier won, in ladder order. */
    @GameTest(template = CoreTests.FLOOR)
    public static void frontPageTierLines(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        List<Component> lines = GuideUi.tierLines(Map.of(frost, 3));
        CoreTests.eq(h, 11, lines.size(), "a heading and ten bosses");
        CoreTests.eq(h, GuideUi.TIERS, ((TranslatableContents) lines.get(0).getContents()).getKey(), "the heading");
        TranslatableContents first = (TranslatableContents) lines.get(1).getContents();
        CoreTests.eq(h, GuideUi.TIER_WON, first.getKey(), "the Frost Titan has a tier");
        CoreTests.eq(h, "III", first.getArgs()[1], "tier III");
        CoreTests.eq(h, GuideUi.TIER_NONE, ((TranslatableContents) lines.get(2).getContents()).getKey(), "the Tide Titan none yet");
        h.succeed();
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method tierLines(...)`.

- [ ] **Step 3: The chapter**

In `guide/GuideChapters.java`, right after the `difficulty` chapter's `.build(),` (before the `titans` comment) add:

```java
            // ------------------------------------------------------------------ ascension tiers (B2a)
            // The numbers mirror AscensionTier (DEFAULT_HEALTH, DEFAULT_DAMAGE, seals, splitters, splitterReward, REINFORCED,
            // RAGE_SHARE, RAGE_PACE), CelestialBoss.MAX_MINIONS and OneShotCap; GuideTests.ascensionChapter checks them. German:
            // a boss's stages are "Kampfphasen" here, as "Stufe" is the tier.
            chapter("ascension_tiers", com.celestialascent.boss.ascension.AscensionItems.SEAL, "Ascension Tiers", "Aufstiegsstufen")
                    .p("intro",
                            "Every boss you have defeated can be fought again at a higher Ascension tier, from II to V. Each tier makes it tougher, and every win from tier II on pays splitters and, the first time at each tier, a trophy.",
                            "Jeden Boss, den du besiegt hast, kannst du auf einer höheren Aufstiegsstufe erneut bekämpfen, von II bis V. Jede Stufe macht ihn zäher, und jeder Sieg ab Stufe II bringt Aufstiegssplitter und beim ersten Sieg auf jeder Stufe eine Trophäe.")
                    .h("choose", "Choosing a tier", "Eine Stufe wählen")
                    .p("choose.text",
                            "Sneak and right-click a boss's summoning block (with anything but a block in your hand) to cycle through the tiers you have unlocked there: a shrine altar, the Imperial Pylon, the Empty Throne or a star altar. For the Void Sovereign, sneak and use the Abyssal Beacon. Your action bar shows the tier and its cost. Then summon as usual, and the boss comes at that tier. The block remembers each player's choice; tier I is the normal fight.",
                            "Schleiche und klicke mit Rechts auf den Beschwörungsblock eines Bosses (ohne einen Block in der Hand), um die Stufen durchzugehen, die du dort freigeschaltet hast: einen Schrein-Altar, den Imperialen Pylon, den Leeren Thron oder einen Sternen-Altar. Für den Leerenherrscher schleichst du und benutzt das Abgrundleuchtfeuer. Deine Aktionsleiste zeigt die Stufe und ihre Kosten. Dann beschwörst du wie gewohnt, und der Boss erscheint auf dieser Stufe. Der Block merkt sich die Wahl jedes Spielers; Stufe I ist der normale Kampf.")
                    .tip("choose.unlock",
                            "A boss's tiers open with its first kill: then tier II is yours, and each win at your highest tier unlocks the next. In a group, everyone who fought goes up one tier of their own, at most to the tier after the one beaten.",
                            "Die Stufen eines Bosses öffnen sich mit dem ersten Sieg über ihn: Dann gehört dir Stufe II, und jeder Sieg auf deiner höchsten Stufe schaltet die nächste frei. In einer Gruppe steigt jeder, der mitgekämpft hat, eine eigene Stufe auf, höchstens bis zu der Stufe nach der besiegten.")
                    .tip("choose.pylon",
                            "The Imperial Pylon calls its guardian by itself when you come near: it comes at the tier of the nearest player who chose one there, paid from that player's inventory.",
                            "Der Imperiale Pylon ruft seinen Wächter von selbst, wenn du näher kommst: Er erscheint auf der Stufe des nächsten Spielers, der dort eine gewählt hat, bezahlt aus dessen Inventar.")
                    .h("costs", "Costs", "Kosten")
                    .p("costs.text",
                            "On top of the usual offering, tier II costs 1 Ascension Seal, tier III 1 seal and 1 Ascension Splitter of that boss, tier IV 1 seal and 2 splitters, tier V 1 seal and 3 splitters. A lost fight costs only what you paid.",
                            "Zusätzlich zum üblichen Opfer kostet Stufe II 1 Aufstiegssiegel, Stufe III 1 Aufstiegssiegel und 1 Aufstiegssplitter dieses Bosses, Stufe IV 1 Aufstiegssiegel und 2 Aufstiegssplitter, Stufe V 1 Aufstiegssiegel und 3 Aufstiegssplitter. Ein verlorener Kampf kostet nur, was du bezahlt hast.")
                    .craft("ascension_seal")
                    .tip("costs.seal",
                            "A seal is made from any boss core (the four titan cores, the Colossus Core, a Dormant Star Core or the Void Heart) and 4 gold ingots. The Sentinel Construct's drops are no core: climbing it takes another boss's.",
                            "Ein Aufstiegssiegel entsteht aus einem beliebigen Bosskern (den vier Titanenkernen, dem Kolosskern, einem Ruhenden Sternkern oder dem Leerenherz) und 4 Goldbarren. Was das Wächterkonstrukt fallen lässt, ist kein Kern: Wer es herausfordert, nimmt den eines anderen Bosses.")
                    .h("tiers", "What a tier changes", "Was eine Stufe ändert")
                    .p("tiers.list",
                            "Tier II, Empowered: 120%% health, 125%% damage.\n\nTier III, Unbound: 140%% health, 150%% damage, and the boss uses the attacks of its next stage one stage early.\n\nTier IV, Besieging: 160%% health, 175%% damage, up to 50%% more minions and adds at once (6 instead of 4), and its hazards and lingering zones last 50%% longer.\n\nTier V, Relentless: 180%% health, 200%% damage, and the first time its health drops below 25%% it flies into a rage: its bar turns red and its attacks come 20%% faster. Its heals and shields keep their pace.",
                            "Stufe II, Erstarkt: 120 %% Lebenspunkte, 125 %% Schaden.\n\nStufe III, Entfesselt: 140 %% Lebenspunkte, 150 %% Schaden, und der Boss setzt die Angriffe seiner nächsten Kampfphase eine Phase früher ein.\n\nStufe IV, Bedrängend: 160 %% Lebenspunkte, 175 %% Schaden, bis zu 50 %% mehr Schergen und Helfer gleichzeitig (6 statt 4), und seine Gefahren und Zonen am Boden bleiben 50 %% länger.\n\nStufe V, Unerbittlich: 180 %% Lebenspunkte, 200 %% Schaden, und sinkt er zum ersten Mal unter 25 %% seiner Lebenspunkte, gerät er in Raserei: Seine Leiste färbt sich rot, und seine Angriffe kommen 20 %% schneller. Heilung und Schilde behalten ihr Tempo.")
                    .tip("tiers.keep",
                            "Each tier keeps what the tiers below it add, on top of the difficulty preset. The boss bar shows the tier after the name and the ✦, the intro card its name.",
                            "Jede Stufe behält, was die Stufen darunter hinzufügen, zusätzlich zur Schwierigkeitsstufe des Servers. Die Lebensleiste zeigt die Stufe hinter dem Namen und dem ✦, die Titeleinblendung ihren Namen.")
                    .tip("tiers.cap",
                            "No single hit can kill you outright: wearing the armor you can have by that boss (Protection IV on every piece), no hit takes more than 16 health (8 hearts) from you, whatever the tier, the preset and the world's difficulty.",
                            "Kein einzelner Treffer tötet dich sofort: In der Rüstung, die du bis zu diesem Boss haben kannst (Schutz IV auf jedem Teil), nimmt dir kein Treffer mehr als 16 Lebenspunkte (8 Herzen), egal auf welcher Stufe, Schwierigkeitsstufe des Servers und Schwierigkeit der Welt.")
                    .tip("tiers.config",
                            "Server owners: the config's section ascension holds enabled, healthPerTier and damagePerTier.",
                            "Für Serverbetreiber: Der Abschnitt ascension der Konfiguration enthält enabled, healthPerTier und damagePerTier.")
                    .h("rewards", "Rewards", "Belohnungen")
                    .p("rewards.text",
                            "Every win from tier II on gives each player who dealt enough damage for the loot splitters of that boss: 1 at tier II, 2 at III, 3 at IV, 4 at V, on top of its normal loot. The first win at each tier also brings a trophy: the boss in miniature on a plinth, framed in bronze for tier II, silver for III, gold for IV and starlight for V. It keeps its boss and tier when you break it.",
                            "Jeder Sieg ab Stufe II gibt jedem Spieler, der genug Schaden für die Beute verursacht hat, Aufstiegssplitter dieses Bosses: 1 auf Stufe II, 2 auf III, 3 auf IV, 4 auf V, zusätzlich zu seiner normalen Beute. Der erste Sieg auf jeder Stufe bringt außerdem eine Trophäe: den Boss in Miniatur auf einem Sockel, gerahmt in Bronze für Stufe II, Silber für III, Gold für IV und Sternenlicht für V. Sie behält ihren Boss und ihre Stufe, wenn du sie abbaust.")
                    .tip("rewards.codex",
                            "This book's first page lists the tier you have won at each boss: hover over the number of bosses defeated.",
                            "Die erste Seite dieses Buchs zeigt die Stufe, die du bei jedem Boss gewonnen hast: Fahr mit der Maus über die Zahl der besiegten Bosse.")
                    .build(),
```

- [ ] **Step 4: The front page's tiers**

In `guide/GuideUi.java`, add the imports `com.celestialascent.CelestialAscent`, `com.celestialascent.boss.ascension.AscensionTier`, `com.celestialascent.boss.difficulty.BossReference`, `net.minecraft.ChatFormatting`, `net.minecraft.network.chat.Component`, `java.util.Map`; after `WEAR_SET` add:

```java
    public static final String TIERS = GuideBook.text("ui.tiers", "Ascension tiers won", "Gewonnene Aufstiegsstufen");
    public static final String TIER_WON = GuideBook.text("ui.tier_won", "%s: tier %s", "%s: Stufe %s");
    public static final String TIER_NONE = GuideBook.text("ui.tier_none", "%s: none yet", "%s: noch keine");
```

and at the end of the class:

```java
    /** The front page's tooltip over the bosses defeated (B2a): each boss's highest Ascension tier won, in ladder order. */
    public static List<Component> tierLines(Map<ResourceLocation, Integer> won) {
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable(TIERS).withStyle(ChatFormatting.GOLD));
        for (String id : BossReference.BOSSES) {
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id);
            Component name = Component.translatable("entity." + rl.getNamespace() + "." + id);
            int w = won.getOrDefault(rl, 0);
            out.add(w >= 1 ? Component.translatable(TIER_WON, name, AscensionTier.roman(w)).withStyle(ChatFormatting.GRAY)
                    : Component.translatable(TIER_NONE, name).withStyle(ChatFormatting.DARK_GRAY));
        }
        return out;
    }
```

In `client/GuideScreen.java`, in `renderFront`, right after

```java
        Component total = Component.translatable(GuideUi.DEFEATED, done, GuideUi.bossCount());
        g.drawString(font, total, x + (PAGE_W - font.width(total)) / 2, y, INK_SOFT, false);
```

add

```java
        // Each boss's Ascension tier won (B2a), over the bosses defeated.
        if (over(mx, my, x, y, PAGE_W, 9)) hoverLines = GuideUi.tierLines(com.celestialascent.boss.ascension.AscensionSync.clientWon);
```

- [ ] **Step 5: Datagen**

Run `./gradlew runData`; `git status --short` shows only the two lang files besides this task's sources.

- [ ] **Step 6: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='ascensionchapter|frontpagetierlines|codexrecipesexist|codextextiscomplete|codexheadingskeeptheirtext'`
Expected: `All 5 required tests passed :)` (`codexRecipesExist` finds the seal's recipe on the page, `codexTextIsComplete` and `codexHeadingsKeepTheirText` check every new string).

- [ ] **Step 7: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1476 required tests passed :)`.

- [ ] **Step 8: Commit**

```bash
git add src/main/java/com/celestialascent/guide/GuideChapters.java src/main/java/com/celestialascent/guide/GuideUi.java src/main/java/com/celestialascent/client/GuideScreen.java src/main/java/com/celestialascent/test/GuideTests.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2a: the Codex chapter Ascension Tiers / Aufstiegsstufen and each boss's tier on the front page

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 20: JEI: the "Ascension Tiers" category, the subtypes and the info pages

**Files:**
- Create: `compat/jei/AscensionCategory.java`
- Modify: `compat/jei/CelestialJeiPlugin.java`, `datagen/LangGen.java`, `datagen/LangGenDe.java`, `test/GuideTests.java` (one test)
- Generated: the lang files

JEI (spec §4, Texts): the seal's recipe (JEI shows it from the recipe manager by itself), an "Ascension" category with the costs and rewards per tier, and info pages for the splitters and the trophies (the Trial Star's page is B2b's). The category shows one page per tier II to V: on the left what a summon costs on top of its offering (the seal; the splitters, cycling through the ten bosses), on the right what a win pays (the splitters; the trophy of that tier, cycling through the bosses), in the middle the tier's name, its health and damage (the defaults, as the Codex) and what it adds. Its catalysts are the seal and every summoning block. The splitter and the trophy get a subtype interpreter (their boss, the trophy's tier too), so JEI lists each boss's splitter as its own item. JEI is a compile-only dependency here: nothing runs it in the GameTest server, so the test checks the texts and the build compiles the plugin.

- [ ] **Step 1: Write the failing test**

In `test/GuideTests.java`, add:

```java
    /** The JEI texts of the Ascension tiers (B2a): both languages, their numbers from the code. */
    @GameTest(template = CoreTests.FLOOR)
    public static void ascensionJeiTexts(GameTestHelper h) {
        Map<String, String> en = langFile("en_us"), de = langFile("de_de");
        for (String key : List.of("jei.celestialascent.ascension", "jei.celestialascent.ascension.stats", "jei.celestialascent.ascension.moves",
                "jei.celestialascent.ascension.adds", "jei.celestialascent.ascension.rage", "jei.celestialascent.ascension.cost",
                "jei.celestialascent.ascension.each_win", "jei.celestialascent.ascension.first_win", "jei.celestialascent.info.ascension_seal",
                "jei.celestialascent.info.ascension_splitter", "jei.celestialascent.info.ascension_trophy")) {
            h.assertTrue(en.get(key) != null && !en.get(key).isBlank(), "English " + key + " (run runData?)");
            h.assertTrue(de.get(key) != null && !de.get(key).isBlank() && !de.get(key).equals(en.get(key)), "German " + key);
        }
        String adds = en.get("jei.celestialascent.ascension.adds"), rage = en.get("jei.celestialascent.ascension.rage");
        h.assertTrue(adds.contains(pct(AscensionTier.REINFORCED - 1) + "%%"), "the adds' 50 %: " + adds);
        h.assertTrue(rage.contains(pct(AscensionTier.RAGE_SHARE) + "%%") && rage.contains(pct(1 - AscensionTier.RAGE_PACE) + "%%"), "the rage: " + rage);
        String splitter = en.get("jei.celestialascent.info.ascension_splitter");
        h.assertTrue(splitter.contains("(" + AscensionTier.II.splitterReward() + " to " + AscensionTier.V.splitterReward() + ")"), "the rewards: " + splitter);
        h.assertTrue(splitter.contains("Tier III costs " + AscensionTier.III.splitters() + " splitter of that boss, IV "
                + AscensionTier.IV.splitters() + ", V " + AscensionTier.V.splitters()), "the costs: " + splitter);
        h.assertTrue(en.get("jei.celestialascent.info.ascension_seal").contains("4 gold ingots"), "the seal's recipe");
        h.succeed();
    }
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew runGameTestServer -PtestOnly='ascensionjeitexts'`
Expected: FAIL, `English jei.celestialascent.ascension (run runData?)`.

- [ ] **Step 3: The category**

Create `compat/jei/AscensionCategory.java`:

```java
package com.celestialascent.compat.jei;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ascension.AscensionItems;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * JEI's "Ascension Tiers" (B2a spec §4): one page per tier II to V. Left, what a summon costs on top of its offering; right,
 * what a win pays (splitters each win, the trophy the first time); in the middle the tier, its health and damage (the
 * shipped table, as the Codex: never the server's config) and what it adds.
 */
final class AscensionCategory implements IRecipeCategory<AscensionTier> {
    static final RecipeType<AscensionTier> TYPE = RecipeType.create(CelestialAscent.MODID, "ascension", AscensionTier.class);

    private static final int WIDTH = 160, HEIGHT = 62;
    private static final int TEXT = 0xFF404040;
    /** What the tier adds: a dark red, as the summon page's fight lines. */
    private static final int ADDS = 0xFF7A2E2E;
    private static final float SMALL = 0.75f;

    private final IDrawable icon;
    private final Component title = Component.translatable("jei.celestialascent.ascension");

    AscensionCategory(IGuiHelper gui) {
        this.icon = gui.createDrawableItemLike(AscensionItems.SEAL.get());
    }

    /** The pages: tiers II to V. */
    static List<AscensionTier> recipes() {
        return List.of(AscensionTier.II, AscensionTier.III, AscensionTier.IV, AscensionTier.V);
    }

    /** Each boss's splitter, {@code count} of it, in ladder order (also the plugin's info page). */
    static List<ItemStack> splitters(int count) {
        List<ItemStack> out = new ArrayList<>();
        for (String boss : BossReference.BOSSES) out.add(AscensionItems.splitter(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss), count));
        return out;
    }

    private static List<ItemStack> trophies(AscensionTier t) {
        List<ItemStack> out = new ArrayList<>();
        for (String boss : BossReference.BOSSES) out.add(AscensionItems.trophy(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss), t));
        return out;
    }

    @Override
    public RecipeType<AscensionTier> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return title;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AscensionTier t, IFocusGroup focuses) {
        Component cost = Component.translatable("jei.celestialascent.ascension.cost").withStyle(ChatFormatting.GOLD);
        builder.addSlot(RecipeIngredientRole.INPUT, 4, 4).setStandardSlotBackground()
                .addItemStack(new ItemStack(AscensionItems.SEAL.get(), t.seals()))
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(cost));
        if (t.splitters() > 0) {
            builder.addSlot(RecipeIngredientRole.INPUT, 4, 24).setStandardSlotBackground().addItemStacks(splitters(t.splitters()))
                    .addRichTooltipCallback((view, tooltip) -> tooltip.add(cost));
        }
        builder.addSlot(RecipeIngredientRole.OUTPUT, WIDTH - 22, 4).setStandardSlotBackground().addItemStacks(splitters(t.splitterReward()))
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.celestialascent.ascension.each_win").withStyle(ChatFormatting.GOLD)));
        builder.addSlot(RecipeIngredientRole.OUTPUT, WIDTH - 22, 24).setStandardSlotBackground().addItemStacks(trophies(t))
                .addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("jei.celestialascent.ascension.first_win").withStyle(ChatFormatting.GOLD)));
    }

    @Override
    public void draw(AscensionTier t, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        Component name = t.title();
        g.drawString(font, name, (WIDTH - font.width(name)) / 2, 4, TEXT, false);
        int i = t.number - 2;
        Component stats = Component.translatable("jei.celestialascent.ascension.stats",
                Math.round(AscensionTier.DEFAULT_HEALTH.get(i) * 100), Math.round(AscensionTier.DEFAULT_DAMAGE.get(i) * 100));
        g.drawString(font, stats, (WIDTH - font.width(stats)) / 2, 16, TEXT, false);
        List<Component> adds = new ArrayList<>();
        if (t.earlierMoves()) adds.add(Component.translatable("jei.celestialascent.ascension.moves"));
        if (t.moreAdds()) adds.add(Component.translatable("jei.celestialascent.ascension.adds"));
        if (t.rage()) adds.add(Component.translatable("jei.celestialascent.ascension.rage"));
        int width = Math.round((WIDTH - 52) / SMALL);
        g.pose().pushPose();
        g.pose().translate(26, 28, 0);
        g.pose().scale(SMALL, SMALL, 1);
        int y = 0;
        for (Component line : adds) {
            for (FormattedCharSequence part : font.split(line, width)) {
                g.drawString(font, part, (width - font.width(part)) / 2, y, ADDS, false);
                y += font.lineHeight;
            }
        }
        g.pose().popPose();
    }
}
```

- [ ] **Step 4: The plugin**

In `compat/jei/CelestialJeiPlugin.java`, add the imports `com.celestialascent.boss.ascension.AscensionItems`, `mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter`, `mezz.jei.api.ingredients.subtypes.UidContext`, `mezz.jei.api.registration.ISubtypeRegistration`.

In `registerCategories`, after `registration.addRecipeCategories(new SummonCategory(gui));` add `registration.addRecipeCategories(new AscensionCategory(gui));`.

In `registerRecipes`, after `registration.addRecipes(SummonCategory.TYPE, BossSummons.all());` add:

```java
        registration.addRecipes(AscensionCategory.TYPE, AscensionCategory.recipes());
```

and before the Celestial Crystal's lookup add:

```java
        // B2a: the Ascension items.
        info(registration, List.of(new ItemStack(AscensionItems.SEAL.get())), "ascension_seal");
        List<ItemStack> splitters = new ArrayList<>();
        splitters.add(new ItemStack(AscensionItems.SPLITTER.get()));
        splitters.addAll(AscensionCategory.splitters(1));
        info(registration, splitters, "ascension_splitter");
        info(registration, List.of(new ItemStack(AscensionItems.TROPHY_ITEM.get())), "ascension_trophy");
```

In `registerRecipeCatalysts`, after the summon catalysts add:

```java
        registration.addRecipeCatalyst(AscensionItems.SEAL.get(), AscensionCategory.TYPE);
        for (var altar : Titans.ALTARS.values()) registration.addRecipeCatalyst(altar.get(), AscensionCategory.TYPE);
        registration.addRecipeCatalyst(Empire.PYLON.get(), AscensionCategory.TYPE);
        registration.addRecipeCatalyst(Empire.THRONE.get(), AscensionCategory.TYPE);
        for (Supplier<? extends Block> altar : SummonAltarBlock.ALL) registration.addRecipeCatalyst(altar.get(), AscensionCategory.TYPE);
        registration.addRecipeCatalyst(com.celestialascent.abyss.Abyss.ABYSSAL_BEACON.get(), AscensionCategory.TYPE);
```

and add the method:

```java
    /** Each boss's splitter, and each boss and tier's trophy, as an item of its own (B2a). */
    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        ISubtypeInterpreter<ItemStack> byBoss = new ISubtypeInterpreter<>() {
            @Override
            public Object getSubtypeData(ItemStack stack, UidContext context) {
                ResourceLocation boss = AscensionItems.bossOf(stack);
                if (boss == null) return null;
                Integer tier = stack.get(AscensionItems.TIER.get());
                return tier == null ? boss.toString() : boss + "/" + tier;
            }

            @Override
            public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                Object data = getSubtypeData(stack, context);
                return data == null ? "" : data.toString();
            }
        };
        registration.registerSubtypeInterpreter(AscensionItems.SPLITTER.get(), byBoss);
        registration.registerSubtypeInterpreter(AscensionItems.TROPHY_ITEM.get(), byBoss);
    }
```

- [ ] **Step 5: The texts**

In `datagen/LangGen.java`, append to `ascension()`:

```java
        add("jei.celestialascent.ascension", "Ascension Tiers");
        add("jei.celestialascent.ascension.stats", "%s%% health, %s%% damage");
        add("jei.celestialascent.ascension.moves", "Its next stage's attacks one stage early");
        add("jei.celestialascent.ascension.adds", "Up to 50%% more minions and adds at once; hazards last 50%% longer");
        add("jei.celestialascent.ascension.rage", "Below 25%% health a rage: attacks 20%% faster");
        add("jei.celestialascent.ascension.cost", "Costs on top of the offering");
        add("jei.celestialascent.ascension.each_win", "Each win, for every player with enough damage");
        add("jei.celestialascent.ascension.first_win", "The first win at this tier");
        add("jei.celestialascent.info.ascension_seal", "Pays for a boss summon at Ascension tier II or higher: one per summon, on top of the offering. Crafted from any boss core (the four titan cores, the Colossus Core, a Dormant Star Core or the Void Heart) and 4 gold ingots.\n\nSneak and right-click a boss's summoning block to choose the tier.");
        add("jei.celestialascent.info.ascension_splitter", "Won at Ascension tier II or higher: one less than the tier per win (1 to 4), for each player who dealt enough damage. Tier III costs 1 splitter of that boss, IV 2, V 3, on top of a seal.\n\nEach boss has its own splitter, in its colour.");
        add("jei.celestialascent.info.ascension_trophy", "The first win at each Ascension tier from II on gives a trophy: the boss in miniature on a plinth. Its frame shows the tier: bronze II, silver III, gold IV, starlight V. It keeps its boss and tier when broken.");
```

In `datagen/LangGenDe.java`, append to `ascension()`:

```java
        de("jei.celestialascent.ascension", "Aufstiegsstufen");
        de("jei.celestialascent.ascension.stats", "%s %% Lebenspunkte, %s %% Schaden");
        de("jei.celestialascent.ascension.moves", "Die Angriffe seiner nächsten Kampfphase eine Phase früher");
        de("jei.celestialascent.ascension.adds", "Bis zu 50 %% mehr Schergen und Helfer gleichzeitig; Gefahren am Boden bleiben 50 %% länger");
        de("jei.celestialascent.ascension.rage", "Unter 25 %% Lebenspunkten Raserei: Angriffe 20 %% schneller");
        de("jei.celestialascent.ascension.cost", "Kosten zusätzlich zum Opfer");
        de("jei.celestialascent.ascension.each_win", "Jeder Sieg, für jeden Spieler mit genug Schaden");
        de("jei.celestialascent.ascension.first_win", "Der erste Sieg auf dieser Stufe");
        de("jei.celestialascent.info.ascension_seal", "Bezahlt eine Bossbeschwörung ab Aufstiegsstufe II: eines je Beschwörung, zusätzlich zum Opfer. Hergestellt aus einem beliebigen Bosskern (den vier Titanenkernen, dem Kolosskern, einem Ruhenden Sternkern oder dem Leerenherz) und 4 Goldbarren.\n\nSchleiche und klicke mit Rechts auf den Beschwörungsblock eines Bosses, um die Stufe zu wählen.");
        de("jei.celestialascent.info.ascension_splitter", "Gewonnen ab Aufstiegsstufe II: je Sieg einer weniger als die Stufe (1 bis 4), für jeden Spieler, der genug Schaden verursacht hat. Stufe III kostet 1 Aufstiegssplitter dieses Bosses, IV 2, V 3, zusätzlich zu einem Aufstiegssiegel.\n\nJeder Boss hat seinen eigenen Aufstiegssplitter, in seiner Farbe.");
        de("jei.celestialascent.info.ascension_trophy", "Der erste Sieg auf jeder Aufstiegsstufe ab II bringt eine Trophäe: den Boss in Miniatur auf einem Sockel. Ihr Rahmen zeigt die Stufe: Bronze II, Silber III, Gold IV, Sternenlicht V. Abgebaut behält sie ihren Boss und ihre Stufe.");
```

Run `./gradlew runData` (only the two lang files change).

- [ ] **Step 6: Run the test to see it pass, and build**

Run: `./gradlew runGameTestServer -PtestOnly='ascensionjeitexts'` — Expected: `All 1 required tests passed :)`.
Run: `./gradlew build` — Expected: `BUILD SUCCESSFUL` (the JEI plugin compiles against JEI's API).

- [ ] **Step 7: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1477 required tests passed :)`.

- [ ] **Step 8: Commit**

```bash
git add src/main/java/com/celestialascent/compat/jei/AscensionCategory.java src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/GuideTests.java src/generated/resources/assets/celestialascent/lang
git commit -F - <<'EOF'
B2a: JEI's Ascension Tiers category (costs and rewards per tier), subtypes for splitters and trophies, info pages

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 5: bench and shots

### Task 21: The tier bench and the tier V survey

**Files:**
- Create: `test/AscensionBenchTests.java`
- Modify: `test/BenchCompat.java` (`TIER_MARK`, `tierPreset`, `prepare`, `stageGear`), `test/AttackSurvey.java` (a tier V mode: `run(h, boss, tier5)`, `tune`, `label`, `capProblems`, `finish`), `docs/bosses2/BALANCE.md` ("Tier bench")

The spec (§1, Bench goal; §4, Bench): "with gear a player realistically has at that tier, a tier V fight lasts at most 1.5× its tier I fight (Standard, solo). Until Evolution 2.0 adds stages IV and V, the bench measures tiers III–V with stage III reference gear and records the result; C re-measures"; and "the bench also checks that no hit in the survey breaks the one-shot cap". So:

- **Tier fights** (`bench_tier_<boss>_<n>`, n = 2 to 5): B1's fight bench (`BossBench.fights`, its seeds, runs per boss, chores and median) with a tier preset `standard_t<n>`. `BenchCompat.prepare` reads it: the boss at that tier (`setAscensionTier`), Standard's tuning, and every attacker's evolving items at the stage a player realistically has there (`AscensionBenchTests.gearStage`: the tier's own stage, at most `ArmorStages.MAX_STAGE`, so II for tier II and III for tiers III to V until sub-project C). The stages stay out of the gear score (B1, `ArmorStages.asFirstStage`), so the boss's gear scaling stays x1 and only the players' stage bonuses (armor, toughness, weapon damage +1 / +2) change. Tier I is each boss's target length (`BossReference.Row.targetTicks`, which `BenchTests` holds within 10 % of the Standard solo median), so the 40 tests need no pairing and run in any order. `BossBench` itself does not change: its 1.1.0 copy (B1 Task 22) must keep compiling, and only `BenchCompat` is 2.0's own.
- **The check.** Every tier: the fight may grow at most `STRETCH` (1.15) x what its health grows (`tier.health()`): better gear only shortens it, so a longer fight means a reinforcement (adds, hazards, rage) drags it out, against the spec's guideline "more dangerous, not much longer". Tier V: the goal (at most 1.5 x tier I) is logged as met or missed and checked only once the gear stage reaches the tier (`goalChecked`: a stage V exists), so C's re-measure turns the check on by itself; until then it is recorded (spec). The guideline "damage rises faster than health" is a pure check on the shipped table.
- **Tier V survey** (`bench_survey_tier5_<boss>`): the attack survey (`AttackSurvey`, B1 Task 20) with each job's boss at tier V under Finale with the gear scaling's top damage (`OneShotCapTests.worst()`, x7.5 on every hit), instead of legacy tuning. Its recorder listens at priority LOWEST, after the cap (LOW), so every row's `maxHit` and `addsHit` is the hit as the cap left it, before armor; a hit above `OneShotCap.capOf(row)` is a damage path the cap does not know (a source without the boss behind it). The victim wears no armor, as in B1's survey: the cap is a pre-armor number, so the check needs none. Its rows are logged with the boss as `<id>_tier5`, so B1's `[Survey]` lines stay apart.

- [ ] **Step 1: Write the failing test**

Create `test/AscensionBenchTests.java` with the pure test only (the rest comes in step 3):

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionBenchTests {
    private AscensionBenchTests() {}

    /** The tier bench's arithmetic, the survey's cap check, and the spec's guideline (damage rises faster than health). */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void tierBenchArithmetic(GameTestHelper h) {
        for (int i = 0; i < TIERS.size(); i++) {
            h.assertTrue(AscensionTier.DEFAULT_DAMAGE.get(i) > AscensionTier.DEFAULT_HEALTH.get(i),
                    TIERS.get(i) + ": damage rises faster than health (spec §1)");
        }
        CoreTests.eq(h, 2, gearStage(AscensionTier.II), "tier II: stage II gear");
        CoreTests.eq(h, Math.min(5, ArmorStages.MAX_STAGE), gearStage(AscensionTier.V), "tier V: the highest stage there is");
        CoreTests.eq(h, ArmorStages.MAX_STAGE >= 5, goalChecked(AscensionTier.V), "the goal is checked once a stage V exists");
        h.assertFalse(goalChecked(AscensionTier.IV), "the goal is tier V's");
        h.assertTrue(tierProblem(1150, 1000, AscensionTier.II, 1.0) == null, "x1.15 of x1 health: on the edge, inside");
        h.assertTrue(tierProblem(1151, 1000, AscensionTier.II, 1.0) != null, "past the edge");
        h.assertTrue(goalChecked(AscensionTier.V) || tierProblem(2000, 1000, AscensionTier.V, 1.8) == null,
                "x2.0 at x1.8 health: within the stretch, the goal recorded until stage V");
        double cap = OneShotCap.capOf(BossReference.row("frost_titan"));
        AttackSurvey.Row under = new AttackSurvey.Row.Builder("slam", 0).hit((float) cap, 1).loss(1, 1).timing(10, 1, 20).build();
        AttackSurvey.Row over = new AttackSurvey.Row.Builder("slam", 1).hit((float) cap + 1, 1).loss(1, 1).timing(10, 1, 20).build();
        AttackSurvey.Row add = new AttackSurvey.Row.Builder("summon", 2).hit(0, 0).loss(0, 0).adds(5, (float) cap + 1)
                .timing(10, 1, 20).build();
        h.assertTrue(AttackSurvey.capProblems("frost_titan", List.of(under)) == null, "a hit at the cap passes");
        String found = AttackSurvey.capProblems("frost_titan", List.of(under, over, add));
        h.assertTrue(found != null && found.contains("slam/1 hit") && found.contains("summon/2 add hit") && !found.contains("slam/0"),
                "the rows over the cap: " + found);
        h.succeed();
    }
}
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... variable TIERS` (and `gearStage`, `goalChecked`, `tierProblem`, `capProblems`).

- [ ] **Step 3: The tier bench**

Replace `test/AscensionBenchTests.java` with:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.OneShotCap;
import com.celestialascent.boss.difficulty.BossReference;
import com.mojang.logging.LogUtils;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * The tier bench (B2a spec §4, Bench), run only with {@code -Pbench}: every boss's Standard solo fight at tiers II to V
 * ({@code bench_tier_<boss>_<n>}: BossBench's fights, the tier and the gear stage set by {@link BenchCompat#prepare}),
 * and the attack survey at tier V's worst case ({@code bench_survey_tier5_<boss>}: Finale, the gear scaling's top
 * damage), which must find no hit above the boss's one-shot cap ({@link AttackSurvey#capProblems}).
 * <p>
 * <b>The goal</b> (spec §1): with gear a player realistically has at that tier, a tier V fight lasts at most {@link #GOAL}
 * x its tier I fight (Standard, solo; tier I is the boss's target length in {@link BossReference}, which BenchTests holds
 * within 10 % of the median). Until Evolution 2.0 (sub-project C) adds stages IV and V, tiers III to V are fought with
 * stage III gear ({@link #gearStage}) and tier V's ratio is recorded, not checked ({@link #goalChecked}); C re-measures,
 * and the check turns itself on once a stage V exists. Every tier is held to {@link #STRETCH}: its fight may grow no more
 * than its health does (better gear only shortens it), so its adds, hazards and rage never drag it out.
 * <p>
 * Log, one line per tier fight (BALANCE.md "Tier bench" reads it):
 * <pre>
 * [BenchTier] boss=&lt;id&gt; tier=&lt;II-V&gt; stage=&lt;gear stage&gt; median= tierI= ratio= health= damage= goal=&lt;-|met|missed&gt;[(recorded)]
 * </pre>
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscensionBenchTests {
    private AscensionBenchTests() {}

    public static final String LOG_TIER = "[BenchTier]";
    /** The spec's bench goal: a tier V fight at most this many times its tier I fight, with realistic gear. */
    static final double GOAL = 1.5;
    /** The most a tier's fight may grow beyond what its health grows: x1.15 of its health factor. */
    static final double STRETCH = 1.15;
    static final List<AscensionTier> TIERS = List.of(AscensionTier.II, AscensionTier.III, AscensionTier.IV, AscensionTier.V);

    @GameTestGenerator
    public static Collection<TestFunction> tierBench() {
        List<TestFunction> out = new ArrayList<>();
        for (String boss : BossReference.BOSSES) {
            int runs = BossBench.runs(boss);
            for (AscensionTier tier : TIERS) {
                String name = BossBench.BATCH_PREFIX + "tier_" + boss + "_" + tier.number;
                out.add(new TestFunction(name, name, CelestialAscent.MODID + ":" + CoreTests.FLOOR, BossBench.timeout(runs), 0, true,
                        h -> BossBench.fights(h, boss, BenchCompat.tierPreset(tier), 1, runs, m -> check(h, m, tier))));
            }
            String survey = BossBench.BATCH_PREFIX + "survey_tier5_" + boss;
            out.add(new TestFunction(survey, survey, CelestialAscent.MODID + ":" + CoreTests.FLOOR, AttackSurvey.TIMEOUT * 2, 0, true,
                    h -> AttackSurvey.run(h, boss, true)));
        }
        return out;
    }

    /** Logs the median and its ratio to tier I; fails on a fight that did not end, a stretch, or a missed goal once checked. */
    static void check(GameTestHelper h, BossBench.Median r, AscensionTier tier) {
        Logger log = LogUtils.getLogger();
        log.info(r.line());
        if (!r.finished()) {
            BossBench.Result last = r.runs().get(r.runs().size() - 1);
            h.fail("a fight did not end within " + BossBench.MAX_TICKS + " ticks: " + last.line());
            return;
        }
        int target = BossReference.row(r.boss()).targetTicks();
        double ratio = (double) r.fightTicks() / target;
        String goal = tier != AscensionTier.V ? "-" : (ratio <= GOAL ? "met" : "missed") + (goalChecked(tier) ? "" : "(recorded)");
        log.info(String.format(Locale.ROOT, "%s boss=%s tier=%s stage=%d median=%d tierI=%d ratio=%.3f health=x%.2f damage=x%.2f goal=%s",
                LOG_TIER, r.boss(), tier.roman(), gearStage(tier), r.fightTicks(), target, ratio, tier.health(), tier.damage(), goal));
        String problem = tierProblem(r.fightTicks(), target, tier, tier.health());
        if (problem != null) {
            h.fail(r.boss() + " tier " + tier.roman() + ": " + problem);
            return;
        }
        h.succeed();
    }

    /** The gear stage a player realistically has at a tier: the tier's own, at most the highest there is (III until C). */
    static int gearStage(AscensionTier t) {
        return Math.min(t.number, ArmorStages.MAX_STAGE);
    }

    /** Whether the goal is checked, not only recorded: tier V, fought with gear of its own stage (C's stage V). */
    static boolean goalChecked(AscensionTier t) {
        return t == AscensionTier.V && gearStage(t) >= t.number;
    }

    /** The verdict on a tier's median against tier I: null when fine, else what is wrong. */
    static String tierProblem(int ticks, int target, AscensionTier t, double health) {
        double ratio = (double) ticks / target;
        if (ratio > STRETCH * health + 1e-9) {
            return String.format(Locale.ROOT, "%d fight ticks against tier I's %d (x%.2f): more than x%.2f its health (x%.2f) allows",
                    ticks, target, ratio, STRETCH * health, health);
        }
        if (goalChecked(t) && ratio > GOAL + 1e-9) {
            return String.format(Locale.ROOT, "%d fight ticks against tier I's %d (x%.2f): the goal is at most x%.2f",
                    ticks, target, ratio, GOAL);
        }
        return null;
    }

    /** The tier bench's arithmetic, the survey's cap check, and the spec's guideline (damage rises faster than health). */
    @GameTest(template = CoreTests.FLOOR, batch = AscensionTierTests.PURE)
    public static void tierBenchArithmetic(GameTestHelper h) {
        for (int i = 0; i < TIERS.size(); i++) {
            h.assertTrue(AscensionTier.DEFAULT_DAMAGE.get(i) > AscensionTier.DEFAULT_HEALTH.get(i),
                    TIERS.get(i) + ": damage rises faster than health (spec §1)");
        }
        CoreTests.eq(h, 2, gearStage(AscensionTier.II), "tier II: stage II gear");
        CoreTests.eq(h, Math.min(5, ArmorStages.MAX_STAGE), gearStage(AscensionTier.V), "tier V: the highest stage there is");
        CoreTests.eq(h, ArmorStages.MAX_STAGE >= 5, goalChecked(AscensionTier.V), "the goal is checked once a stage V exists");
        h.assertFalse(goalChecked(AscensionTier.IV), "the goal is tier V's");
        h.assertTrue(tierProblem(1150, 1000, AscensionTier.II, 1.0) == null, "x1.15 of x1 health: on the edge, inside");
        h.assertTrue(tierProblem(1151, 1000, AscensionTier.II, 1.0) != null, "past the edge");
        h.assertTrue(goalChecked(AscensionTier.V) || tierProblem(2000, 1000, AscensionTier.V, 1.8) == null,
                "x2.0 at x1.8 health: within the stretch, the goal recorded until stage V");
        double cap = OneShotCap.capOf(BossReference.row("frost_titan"));
        AttackSurvey.Row under = new AttackSurvey.Row.Builder("slam", 0).hit((float) cap, 1).loss(1, 1).timing(10, 1, 20).build();
        AttackSurvey.Row over = new AttackSurvey.Row.Builder("slam", 1).hit((float) cap + 1, 1).loss(1, 1).timing(10, 1, 20).build();
        AttackSurvey.Row add = new AttackSurvey.Row.Builder("summon", 2).hit(0, 0).loss(0, 0).adds(5, (float) cap + 1)
                .timing(10, 1, 20).build();
        h.assertTrue(AttackSurvey.capProblems("frost_titan", List.of(under)) == null, "a hit at the cap passes");
        String found = AttackSurvey.capProblems("frost_titan", List.of(under, over, add));
        h.assertTrue(found != null && found.contains("slam/1 hit") && found.contains("summon/2 add hit") && !found.contains("slam/0"),
                "the rows over the cap: " + found);
        h.succeed();
    }
}
```

In `test/BenchCompat.java`, add the imports `com.celestialascent.armor.ArmorStages`, `com.celestialascent.boss.ascension.AscensionTier`, `net.minecraft.world.entity.EquipmentSlot`, `net.minecraft.world.entity.player.Player`, `net.minecraft.world.item.ItemStack`, and replace `prepare` (with its javadoc) by:

```java
    /** The tier bench's presets (B2a): {@code "standard_t2"} to {@code "standard_t5"}, Standard at that tier ({@link #prepare}). */
    static final String TIER_MARK = "_t";

    static String tierPreset(AscensionTier t) {
        return "standard" + TIER_MARK + t.number;
    }

    /**
     * After the attackers stand: no intro, and the preset, which rescales at once (players and their gear). Only this boss
     * gets the bench's preset: the Ender Colossus's guards are bosses of their own type and take their tuning from the
     * config (preset and the sentinel_construct section), as in a real fight. A tier preset ({@link #tierPreset}, B2a)
     * also puts the boss at its tier and every attacker's evolving gear at the stage a player realistically has there
     * ({@link AscensionBenchTests#gearStage}); the stages stay out of the gear score, so the boss's gear scaling stays x1.
     */
    static void prepare(CelestialBoss boss, String preset) {
        boss.skipIntro();
        int mark = preset.indexOf(TIER_MARK);
        if (mark >= 0) {
            AscensionTier tier = AscensionTier.of(Integer.parseInt(preset.substring(mark + TIER_MARK.length())));
            int stage = AscensionBenchTests.gearStage(tier);
            for (Player p : boss.participants()) if (p instanceof ServerPlayer sp) stageGear(sp, stage);
            boss.setAscensionTier(tier);
            preset = preset.substring(0, mark);
        }
        boss.retune(BossTuning.forPreset(Preset.byName(preset)));
    }

    /** A bench attacker's worn and hotbar items that evolve, at an evolution stage; its equipment applied again. */
    static void stageGear(ServerPlayer p, int stage) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack s = p.getItemBySlot(slot);
            if (ArmorStages.evolves(s)) s.set(ArmorStages.STAGE.get(), stage);
        }
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (ArmorStages.evolves(s)) s.set(ArmorStages.STAGE.get(), stage);
        }
        BenchGear.applyEquipment(p);
    }
```

In `test/AttackSurvey.java`:
- add the imports `com.celestialascent.boss.ascension.AscensionTier` and `com.celestialascent.boss.ascension.OneShotCap`;
- at the end of the class javadoc, before `*/`, add:

```java
 * <p>
 * <b>Tier V</b> (B2a, {@code bench_survey_tier5_<boss>}, generated by AscensionBenchTests): the same jobs with each
 * job's boss at tier V under Finale with the gear scaling's top damage ({@code OneShotCapTests.worst()}) instead of
 * legacy tuning; the rows are logged with the boss as {@code <id>_tier5}, and instead of the typical-hit pin the survey
 * fails on any hit above the boss's one-shot cap ({@link #capProblems}: the recorder listens after the cap).
```

- after `public static final String LOG = "[Survey]";` add `public static final String LOG_CAP = "[SurveyCap]";`;
- in `Survey`, add the field `final boolean tier5;` after `final BossBench.Arena arena;`, change the constructor to

```java
        Survey(GameTestHelper h, String bossId, EntityType<?> type, ServerPlayer victim, double floorY, BossBench.Arena arena,
               boolean tier5) {
            this.h = h;
            this.bossId = bossId;
            this.type = type;
            this.victim = victim;
            this.floorY = floorY;
            this.arena = arena;
            this.tier5 = tier5;
        }

        /** The boss's name in the log: its id, {@code <id>_tier5} for the tier V survey. */
        String label() {
            return tier5 ? bossId + "_tier5" : bossId;
        }
```

- replace `static void run(GameTestHelper h, String bossId) {` with

```java
    static void run(GameTestHelper h, String bossId) {
        run(h, bossId, false);
    }

    /** A survey of one boss; {@code tier5}: at tier V's worst case, checked against the one-shot cap (B2a). */
    static void run(GameTestHelper h, String bossId, boolean tier5) {
```

  and in it `new Survey(h, bossId, type, victim, h.absoluteVec(new Vec3(0, 2, 0)).y, arena)` with `new Survey(h, bossId, type, victim, h.absoluteVec(new Vec3(0, 2, 0)).y, arena, tier5)`;
- in `startJob`, replace `s.boss.retune(BossTuning.legacy());` with `tune(s);` and add after `startJob`:

```java
    /** A job's boss: legacy tuning (the survey's raw numbers), or tier V's worst case for the cap check (B2a). */
    private static void tune(Survey s) {
        if (!s.tier5) {
            s.boss.retune(BossTuning.legacy());
            return;
        }
        s.boss.retune(OneShotCapTests.worst());
        s.boss.setAscensionTier(AscensionTier.V);
    }
```

- in `endJob`, both `LOGGER.info(r.line(s.bossId));` become `LOGGER.info(r.line(s.label()));`;
- in `finish`, the summary line's `s.bossId` argument (after `LOG`) becomes `s.label()`, and right after `s.arena.release(); // before the test passes: see BossBench.Arena` add:

```java
        if (s.tier5) {
            List<Row> all = new ArrayList<>(s.ambient);
            all.addAll(s.rows);
            double cap = OneShotCap.capOf(BossReference.row(s.bossId));
            float maxHit = 0, maxAdds = 0;
            for (Row r : all) {
                maxHit = Math.max(maxHit, r.maxHit());
                maxAdds = Math.max(maxAdds, r.addsHit());
            }
            String over = capProblems(s.bossId, all);
            LOGGER.info(String.format(Locale.ROOT, "%s boss=%s cap=%.2f maxHit=%.2f maxAddsHit=%.2f over=%s", LOG_CAP, s.bossId, cap,
                    maxHit, maxAdds, over == null ? "none" : over));
            if (over != null) {
                h.fail(s.bossId + " at tier V: " + over);
                return;
            }
            h.succeed();
            return;
        }
```

- add before `finish`:

```java
    /**
     * Tier V's check (B2a spec §4, Bench): no hit of the survey, the boss's own or an add's, above the boss's one-shot cap
     * before armor ({@link OneShotCap#capOf}; the recorder listens after the cap). Null when none is, else the rows over it.
     */
    static String capProblems(String bossId, List<Row> rows) {
        double cap = OneShotCap.capOf(BossReference.row(bossId));
        List<String> over = new ArrayList<>();
        for (Row r : rows) {
            if (r.maxHit() > cap + 0.01) over.add(String.format(Locale.ROOT, "%s/%d hit %.2f", r.attack(), r.stage(), r.maxHit()));
            if (r.addsHit() > cap + 0.01) over.add(String.format(Locale.ROOT, "%s/%d add hit %.2f", r.attack(), r.stage(), r.addsHit()));
        }
        return over.isEmpty() ? null : String.format(Locale.ROOT, "above the cap %.2f: ", cap) + String.join(", ", over);
    }
```

- [ ] **Step 4: Run the test to see it pass**

Run: `./gradlew runGameTestServer -PtestOnly='tierbencharithmetic'`
Expected: `All 1 required tests passed :)`.

- [ ] **Step 5: Check the mutation**

Set `STRETCH` to `1.1` and run the command again: it must FAIL (`x1.15 of x1 health: on the edge, inside`). Put it back.

- [ ] **Step 6: Run the tier fights**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_tier_' 2>&1 | tee run/b2a_tier_bench.log`
Expected: `All 40 required tests passed :)`, in roughly 15 to 30 minutes (the Sentinel's, the Colossus's and the Seraph's tests fight 49 times each). Collect the `[BenchTier]` lines: `grep -F "[BenchTier]" run/b2a_tier_bench.log`.

A test that fails on `STRETCH` names the boss, the tier and the ratio. Look at its `[Bench]` lines (`maxAdds`, `healed`, `staggers`, `netHeld`) against the tier I fight's in BALANCE.md to see which reinforcement drags it out. Don't change the spec's table, the reinforcements or `STRETCH` on your own: record the numbers in BALANCE.md (step 9), commit, and report DONE_WITH_CONCERNS naming each miss; the coordinator decides with the user.

- [ ] **Step 7: Run the tier V survey**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_survey_tier5_' 2>&1 | tee run/b2a_survey_tier5.log`
Expected: `All 10 required tests passed :)` (about 15 minutes). Collect the `[SurveyCap]` lines: `grep -F "[SurveyCap]" run/b2a_survey_tier5.log`.

A failure names each attack and stage whose hit passed the cap: that hit came through a source the cap does not trace to a boss (`OneShotCap.rowOf`: its entity is not the boss, a `BossMinion` or a Sovereign's wraith). Find the attack's damage call and route it through the boss's damage path (`strike`, or a source with the boss as its entity: `BossHazardDamage.of(boss)`), or, for a helper that is no `BossMinion`, add it to `OneShotCap.bossPath`. Add a test for it to `OneShotCapTests` (as `wraithHitIsCapped`), run `^b2a_cap(_hard)?:` and this step again.

- [ ] **Step 8: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `All 1478 required tests passed :)` (the bench batches are left out without `-Pbench`).

- [ ] **Step 9: Record the bench**

In `docs/bosses2/BALANCE.md`, under "### Tier bench", write (the numbers from steps 6 and 7):

```markdown
Run on `<git rev-parse --short HEAD>`: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_tier_'` (40 tests,
<minutes> minutes) and `-PtestOnly='^bench_survey_tier5_'` (10 tests, <minutes> minutes). Standard, solo, the boss's
reference gear at the stage a player realistically has (`AscensionBenchTests.gearStage`: tier II stage II, tiers III to
V stage III until sub-project C adds stages IV and V). Tier I is each boss's target length (`BossReference`). Medians in
ticks the boss can be hurt; *V/I* is the spec's goal, at most x1.5 with realistic gear: recorded, not checked, until a
stage V exists (`AscensionBenchTests.goalChecked`); C re-measures. Every tier stays within x1.15 of its health factor
(`STRETCH`).

| Boss | I (target) | II | III | IV | V | V/I | Goal |
|---|---|---|---|---|---|---|---|
| (one row per boss, from its four `[BenchTier]` lines) | | | | | | | |

Tier V survey (Finale, gear damage x2.5, tier V: every hit x7.5 before the cap), from the `[SurveyCap]` lines:

| Boss | Cap | Largest hit | Largest add hit |
|---|---|---|---|
| (one row per boss) | | | |
```

- [ ] **Step 10: Commit**

```bash
git add src/main/java/com/celestialascent/test/AscensionBenchTests.java src/main/java/com/celestialascent/test/BenchCompat.java src/main/java/com/celestialascent/test/AttackSurvey.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2a: the tier bench (Standard solo per tier, realistic gear stage) and the tier V survey against the one-shot cap

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 22: Showcase: the bar, the intro card, the rage, the altar's action bar, the trophies

**Files:**
- Modify: `client/Showcase.java` (new `b2aShots()`, its call, a field)

The spec's in-game shots for B2a (§4): the boss bar with tier and star, the intro card, rage, the altar's action bar, a trophy (the trial altar menu and the arena are B2b's). The bar, the card and the action bar carry text, so they are shot in English and German; the rage and the trophies once. The boss's tier comes from its summon NBT (`AscensionTier`, Task 5), the rage from the same nick as `RageTests` (a boss already in its last stage, so no stage-change card covers the shot), the action bar from `AscensionAltar.cycle` on a shrine altar's selections with tier IV unlocked for the camera player (given back after), the trophies from `setblock` with their block entity's `Boss`.

- [ ] **Step 1: Add the steps**

In `client/Showcase.java`, after the field `private static boolean b1Geared;` and its method `b1Shots()`, add:

```java
    // ------------------------------------------------------------------ B2a: Ascension tiers

    /** The camera player's highest Frost Titan tier won before the altar shot, given back after it; -1: not taken. */
    private static int b2aFrostBefore = -1;

    /**
     * B2a: the boss bar with the tier after the Finale star ("Frost Titan ✦ IV"), the intro card's tier line ("Tier IV ·
     * Besieging"), the altar's action bar after a sneak click (tier IV selected, its cost), in English and German; then
     * the rage (the red bar, the roar's particles) and four trophies, one per frame (bronze, silver, gold, starlight), and
     * one up close. Bosses are discarded, not killed: a death scene would keep its bar up into the next shot.
     */
    private static void b2aShots() {
        net.minecraft.resources.ResourceLocation frost = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        for (String suffix : new String[]{"", "_de"}) {
            STEPS.add(new Step(40, p -> {
                discardBosses(p);
                cmd(p, "kill @e[type=!minecraft:player]");
                cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
                cmd(p, "fill -24 199 -12 24 199 24 minecraft:smooth_quartz");
                cmd(p, "time set 6000");
                cmd(p, "tp @s 0 202 -3 0 5");
                if (suffix.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
            }, "hud_b2a_setup" + suffix, 0, 5, CameraType.FIRST_PERSON));
            // The bar: tier IV under Finale.
            step(40, "hud_b2a_bar" + suffix, 0, 5, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,NoAI:1b,AscensionTier:4}");
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.retune(com.celestialascent.boss.difficulty.BossTuning.forPreset(com.celestialascent.boss.difficulty.Preset.FINALE));
                }
            });
            // The intro card (120 ticks; the card holds from tick 22 to 94). The kill is forgotten first, or (having
            // defeated every boss) the player would get the veterans' 40-tick intro; it comes back after.
            step(45, "hud_b2a_intro" + suffix, 0, 5, CameraType.FIRST_PERSON, p -> {
                discardBosses(p);
                forgetKill(p, "frost_titan");
                cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,AscensionTier:4}");
                cmd(p, "tp @s 0 202 -3 0 5");
            });
            step(85, "hud_b2a_intro_end" + suffix, 0, 5, "tp @s 0 202 -3 0 5");
            STEPS.add(new Step(1, Showcase::restoreKills, null, 0, 0, CameraType.FIRST_PERSON)); // the kill back
            // The altar's action bar: a frost altar, tier IV unlocked, the selection cycled from III to IV (as a sneak
            // click does: AscensionAltar.sneakCycle calls cycle).
            step(30, "hud_b2a_altar" + suffix, 0, 20, CameraType.FIRST_PERSON, p -> {
                discardBosses(p);
                BlockPos at = new BlockPos(0, 200, 2);
                p.serverLevel().setBlock(at, com.celestialascent.titans.Titans.ALTARS.get(com.celestialascent.titans.Element.FROST).get()
                        .defaultBlockState(), 3);
                if (b2aFrostBefore < 0) b2aFrostBefore = com.celestialascent.boss.ascension.AscensionProgress.highest(p, frost);
                com.celestialascent.boss.ascension.AscensionProgress.set(p, frost, 3);
                if (p.serverLevel().getBlockEntity(at) instanceof com.celestialascent.boss.ascension.AscensionAltar.Holder holder) {
                    holder.tierSelections().set(p.getUUID(), 3);
                    com.celestialascent.boss.ascension.AscensionAltar.cycle(holder.tierSelections(), p, frost);
                }
                cmd(p, "tp @s 0 200 -0.5 0 20");
            });
        }
        STEPS.add(new Step(10, p -> {
            discardBosses(p);
            cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
            if (b2aFrostBefore >= 0) {
                com.celestialascent.boss.ascension.AscensionProgress.set(p, frost, b2aFrostBefore);
                b2aFrostBefore = -1;
            }
            client(() -> {
                if (languageBefore != null) language(languageBefore);
                languageBefore = null;
            });
        }, null, 0, 0, CameraType.FIRST_PERSON));
        // The rage: a tier V Frost Titan in its last stage, nicked below a quarter (RageTests.nick); 8 ticks later the
        // burst, 40 ticks later the red bar on its own.
        step(40, "hud_b2a_rage_setup", 0, 5, CameraType.FIRST_PERSON, p -> {
            discardBosses(p);
            cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,NoAI:1b,Phase:2,AscensionTier:5}");
            cmd(p, "tp @s 0 202 -3 0 5");
        });
        step(8, "hud_b2a_rage", 0, 5, CameraType.FIRST_PERSON, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                b.retune(com.celestialascent.boss.difficulty.BossTuning.legacy().withPerPlayer(0));
                b.setHealth(b.getMaxHealth() * 0.26f);
                b.invulnerableTime = 0;
                b.hurt(b.damageSources().generic(), b.getMaxHealth() * 0.02f);
            }
        });
        step(40, "hud_b2a_rage_after", 0, 5, "tp @s 0 202 -3 0 5");
        // The trophies: one per frame, facing the camera (north), then the Void Sovereign's up close.
        step(40, "hud_b2a_trophies", 0, 25, CameraType.FIRST_PERSON, p -> {
            discardBosses(p);
            String[][] row = {{"-3", "2", "frost_titan"}, {"-1", "3", "magma_titan"}, {"1", "4", "astral_seraph"}, {"3", "5", "void_sovereign"}};
            for (String[] t : row) {
                cmd(p, "setblock " + t[0] + " 200 3 celestialascent:ascension_trophy[facing=north,tier=" + t[1]
                        + "]{Boss:\"celestialascent:" + t[2] + "\"}");
            }
            cmd(p, "tp @s 0 200.5 -0.5 0 25");
        });
        step(30, "hud_b2a_trophy_close", 0, 30, "tp @s 3 200.4 1.6 0 30");
        STEPS.add(new Step(5, p -> cmd(p, "fill -4 200 3 4 200 3 minecraft:air"), null, 0, 0, CameraType.FIRST_PERSON));
    }
```

and in `build()`, right after `b1Shots();`, add `b2aShots();`.

- [ ] **Step 2: Build**

Run: `./gradlew build`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: Shoot them**

```bash
rm -rf run/saves/devworld && mkdir -p run/saves && cp -r run/devworld run/saves/devworld
F=C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh
bash -c "bash $F wait b2a run/b2a_showcase_lock.log && ./gradlew runClient -Pshowcase -PshowcaseOnly='hud_b2a_.*'; bash $F release b2a"
```

The lock may queue behind another lane's run (`bash $F status` shows the queue). The shots land in `run/screenshots/ca_hud_b2a_*.png` (check the file times: the folder keeps old shots). Look at each with the Read tool:
- `ca_hud_b2a_bar.png`: the bar "Frost Titan ✦ IV"; `_de`: "Frosttitan ✦ IV";
- `ca_hud_b2a_intro.png`: the card with "Tier IV · Besieging" above the name; `_de`: "Stufe IV · Bedrängend";
- `ca_hud_b2a_altar.png`: the altar, and above the hotbar "Tier IV · Besieging: 1 seal, 2 splitters" in the Frost Titan's colour; `_de`: "Stufe IV · Bedrängend: 1 Aufstiegssiegel, 2 Aufstiegssplitter";
- `ca_hud_b2a_rage.png`: the red burst round the titan; `ca_hud_b2a_rage_after.png`: the custom bar's fill red, "Frost Titan V";
- `ca_hud_b2a_trophies.png`: four plinths with frames bronze, silver, gold, pale blue, each boss in miniature standing on its plinth's top and facing the camera; `ca_hud_b2a_trophy_close.png`: the Void Sovereign's, its model whole, its idle animation (not a T-pose).

Fix what looks wrong (no numeral: `refreshBarName` or the payload's tier; a key instead of text: `runData`; a boss sunk into its plinth or too large: `TrophyRenderer.PLINTH_TOP`, `HEIGHT`, `BossPreview` sizes; a frame without colour: `AscensionClient.blockColors` and the model's `tintindex`) and shoot again. Kill every waiter and runner you started before you report (`bash $F status` shows none of `b2a`).

- [ ] **Step 4: Commit**

```bash
git add src/main/java/com/celestialascent/client/Showcase.java
git commit -F - <<'EOF'
B2a: showcase of the tier on the bar and the intro card, the rage, the altar's action bar and the trophies

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

If step 3 led to fixes in other files, commit them first, each with a message naming what it fixes (`B2a: ...`).

---

## Phase 6: docs and the closing runs

### Task 23: Docs: the Ascension API, the decisions, phase 3

**Files:**
- Modify: `docs/bosses2/LANE-GUIDE.md` (§3.11's bench sentence, new §3.13, hard rule 21, the contents' rule count), `docs/bosses2/BALANCE.md` ("Decisions taken where the spec was silent" of the B2a section), `docs/bosses2/PHASE3.md` (Balance, Framework, Port pass)

Docs only: no code changes, no Gradle run. All three files are CRLF: keep it (Edit tool, or Python writing `\r\n`).

- [ ] **Step 1: LANE-GUIDE §3.13 and rule 21**

In `docs/bosses2/LANE-GUIDE.md`, in §3.11's last paragraph, replace

```markdown
The bench: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'` (70 required tests: 60 fight tests and 10
surveys, about 14 minutes; BALANCE.md says how to read them). Every target and pin comes from one such full run (§8).
```

with

```markdown
The bench: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'` (120 required tests: B1's 60 fight tests and 10
surveys, about 14 minutes, and B2a's 40 tier fights and 10 tier V surveys, §3.13; BALANCE.md says how to read them).
Every target and pin comes from one such full run (§8).
```

After §3.12's last bullet (the gear stages), before the `---` that precedes "## 4. Hard rules", add:

```markdown

### 3.13 Ascension tiers (B2a: `boss/ascension/`)

Spec: `docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md`, Part B2a; numbers and decisions:
`docs/bosses2/BALANCE.md`, "B2a: Ascension tiers". Each player climbs each boss's tiers I to V on their own; a tier
multiplies health and damage on top of B1's tuning and adds one reinforcement: III earlier moves, IV more adds and longer
hazards, V the rage. Everything below is server side except the payloads' fields.

| Call | Meaning |
|---|---|
| `ascensionTier()`, `activeTier()`, `setAscensionTier(t)` | the boss's tier (saved as `AscensionTier`; a save without one is tier I); the tier it fights at (I while `ascension.enabled` is false); set it before the boss joins the level (every summon path does), or any time in tests (it rescales, keeping the health fraction) |
| `tuning()` | now B1's tuning with `activeTier().apply(...)` on top: health and damage multiplied, nothing else, so `updateScaling`, `damageFactor()`, `healBase()` and the gear score see the tier |
| `attackPhase()` | the stage whose attack and combo lists the boss draws from: from tier III the next one, never past its last. `canStart` (both) and `BossAi.antiAirAttack` use it; an attack's behaviour, auras, stage minions and the gap after an attack keep the real `phase()`. **A new boss gates its attacks by stage** (`BossAttack.phase` / `phases`, `BossCombo.phase`) and gets earlier moves for free; one that gates none gets its combo cooldowns at `AscensionTier.FALLBACK_COMBO_PACE` instead (`stageGated()`) |
| `maxMinions()`, `scaledCap(base)` | an add cap at the boss's tier: x1.5 from IV, rounded down (`AscensionTier.cap`). **Every add cap and every gate derived from one goes through `scaledCap`** (`EnderColossus.addCap()`, `VoidSovereign.wraithCap()`); per-call summon counts stay; strict caps keep counting pending summons (§3.12) |
| `hazardTicks(ticks)` | a lingering hazard's duration (or pulse count) at the boss's tier: x1.5 from IV. **Every arena hazard and lingering zone's duration goes through it**, behind an accessor the site and its test both read (`FrostTitan.wallTicks()`, `StormTitan.staticTicks()`, `VoidSovereign.throneHold()`); not an attack's windows or channels, warnings, the effects a hit leaves, defensive states (B1 decision 25) or what stands all fight. Damage per pulse stays (R3) |
| `rage()`, `barColorNow()` | tier V: on from the first time health is below `AscensionTier.RAGE_SHARE` (checked in `actuallyHurt` and the AI step), never off, saved as `Rage`; the bar red. In rage threats take `tuning().attackPace() x RAGE_PACE`: attack cooldowns without a floor, combo cooldowns, the gap after an attack (never below 20); a floored cooldown keeps its value (`AscensionTier.cooldownAfter`). **A new pace site inside `CelestialBoss` uses `threatPace()`** for a threat and `tuning().attackPace()` for a defence |
| `OneShotCap` | caps every hit of a boss before armor (`LivingIncomingDamageEvent`, priority LOW) so that a player in the boss's `BossReference` gear takes at most 16. It finds the boss from the source's entity: the boss, a `BossMinion` (its boss, or its boss type while the boss is unloaded), a projectile owned by either, a hazard source with the boss (`BossHazardDamage.of`), a `VoidWraith` that fights for the Sovereign. **A new helper that is no `BossMinion` is added to `OneShotCap.bossPath`**, and a new damage source carries the boss as its entity; the tier V survey (`bench_survey_tier5_*`) finds any hit that escapes |
| `AscensionProgress.highest`, `unlocked`, `recordWin`, `claimTrophy`, `hasTrophy`, `set`, `sync` | the player attachment `ascension` (boss to highest tier won and trophies given; a `Progress` kill reads as tier I won; copied on death). `recordWin` applies the group rule (`afterWin`: `won' = max(won, min(won + 1, N))`) |
| `AscensionRewards.forWin(boss, tier, trophy)`, `recordWin(player, boss, name, tier)` | what a win pays (tier - 1 splitters from II, the trophy) and one participant's progress with its unlock message. Public for B2b's rush, which calls them per rush and tier |
| `AscensionAltar.SummoningBlock`, `Holder`, `payFor`, `selected`, `cycle`, `selectedOnStack`, `cycleStack` | the summoning side. **A new summoning block implements `SummoningBlock` (which boss) and its block entity `Holder` (a `TierSelections`, saved)**; its summon calls `payFor(player, selections, boss)` after its own refusals (null: refused, nothing taken) and gives the boss the tier before `addFreshEntity`. The sneak + right-click listener (`sneakCycle`) needs nothing more |
| `BossStagePayload` tier and rage flag, `BossScenePayload` tier | what the client knows of a boss's tier (bar numeral, red fill, intro card line); protocol `"8"` |
| `AscensionItems.splitter(boss, n)`, `trophy(boss, tier)`, `bossOf(stack)`, `BOSS`, `TIER` | the items' stacks and components (`ascension_boss`, `ascension_tier`); the trophy's tier is its block state, its boss its block entity |

The tier bench (`AscensionBenchTests`, only with `-Pbench`): `bench_tier_<boss>_<n>` fights each boss at Standard,
solo, tiers II to V, with the attackers' gear at the stage a player realistically has (`gearStage`), against its tier I
target; `bench_survey_tier5_<boss>` surveys every attack at tier V under Finale with the gear's top damage and fails on
any hit above the cap. A new boss (B3) needs nothing more than its `BossReference` row to join both.
```

At the end of section 4's list, after rule 20, add:

```markdown
21. **A boss works with the Ascension tiers (§3.13).** Its attacks are gated by stage (earlier moves), its add caps go
    through `scaledCap`, its lingering durations through `hazardTicks`, a pace site uses `threatPace()`, a helper that is
    no `BossMinion` is known to `OneShotCap`, and its summoning block implements `AscensionAltar.SummoningBlock` with a
    `Holder` and pays through `payFor`. Otherwise a tier silently skips the boss: its fight at tier IV has no more adds,
    its hazard no longer lasts, or one of its hits escapes the one-shot cap.
```

In "## Contents", replace `4. [Hard rules](#4-hard-rules) (20)` with `4. [Hard rules](#4-hard-rules) (21)`.

- [ ] **Step 2: The decisions**

In `docs/bosses2/BALANCE.md`, under the B2a section's "### Decisions taken where the spec was silent", replace `(Filled by Task 23.)` with:

```markdown
1. **The group rule in tiers won.** The spec's `min(own + 1, N + 1)` counts unlocked tiers; the attachment stores the
   highest tier won, so a win at tier N gives each participant `max(won, min(won + 1, N))` (`AscensionProgress.afterWin`)
   and the unlocked tier is `won + 1`, at most V. It never lowers a tier: a player repeating a lower tier keeps theirs.
2. **Who goes up, who is paid.** Progress: every participant (B1's `participants()`) and every loot recipient online
   (one who fought and died or stepped away still fought). Splitters and trophies: the loot recipients (the owned-loot
   path and its share), as the spec's rewards line says; a recipient offline at the death gets the splitters at the drop
   spot and no trophy, as no kill record. A minor boss (the Colossus's guards) and a boss dying with its parent give
   nothing. The trophies are decided as the boss dies and saved with its death, as the first kills are.
3. **The cap's mechanics.** Victim side, on `LivingIncomingDamageEvent` at priority LOW (after the world's difficulty,
   before armor; after the listeners that cut a hit, before the survey's recorder), for any living victim (a pet is
   spared a one-shot too). The row is the boss the source belongs to; the Colossus's guards use the Sentinel's, which
   caps the same. The cap is `0.8 x row.maxHealth()` after the row's armor, toughness and Protection IV (16 for every
   row of `72a74324`).
4. **Earlier moves change only the lists.** `attackPhase()` feeds `canStart` and the anti-air check; an attack's own
   behaviour, the stage's auras and ambient hazards, the stage-change minions and arena edits and the gap after an
   attack follow the real stage (an attack whose effect needs its stage's setup, such as the Frost Titan's shatter
   without frost, is weaker a stage early). All ten bosses gate by stage; the fallback (combo cooldowns x0.8) is built
   for future bosses and tested on the test boss.
5. **More adds: caps, not waves.** Every add cap and every gate derived from one scales; the per-call summon counts
   (`STAGE_MINIONS`, `SHIELD_DRONES`, `WARDENS_SUMMONED`, `STARLINGS_SUMMONED`, the guards' `phase + 1`, the wraiths'
   `2 + phase()`) stay. The pending-summon counts the spec names are those the caps count (`guardsPending`, the missing
   wraiths within their grace): they count against the larger cap. Heals, shields and hazards are no adds.
6. **Longer hazards: an explicit list.** Arena hazards and lingering zones only (Tasks 9 and 10 list each with its
   constant); not windows, warnings, the effects a hit leaves, defensive states (B1 decision 25: the Magma shell, the
   Sentinel's shield, the Colossus's crystals, the Seraph's choir), hazards on their own clocks or what stands all fight.
   The Abyssal Throne keeps every beat a player reads: only its hold with every ring down grows (40 to 310 ticks), so
   the whole throne lasts x1.5 (541 to 811).
7. **The rage.** Never ends once begun (healed above a quarter too), saved; at tier V only, so turning tiers off ends
   its effect. It quickens attack cooldowns without a floor, combo cooldowns and the gap after an attack (never below
   20 ticks), never windups, scenes or hazards on their own clocks.
8. **What players see.** The numeral follows the name and the Finale star; tier I shows none; the vanilla bar gets the
   same name (vanilla clients). The client knows a tier only from the payloads; the intro card's tier line shows in the
   full and the veterans' intro alike.
9. **Choosing at the blocks that are no altar.** The Imperial Pylon calls its Sentinel by itself: it comes at the tier
   of the nearest player within 14 blocks who selected one there, paid from that player's inventory; one who cannot pay
   sees the refusal and the Sentinel comes at tier I (the pylon calls whatever happens, as before). The Empty Throne
   gets a block entity for its selections; a throne placed before B2a gets one on first use. The Abyssal Beacon is an
   item: its selection lives on the stack, sneak + use cycles it anywhere, and it goes with the beacon.
10. **Selections and the switch.** A selection is clamped to what the player has unlocked when they summon; creative
    players pay nothing (as for the summoning item). With `ascension.enabled = false` every block offers tier I, a boss
    keeps its saved tier but fights at I, and wins still count as tier I won.
11. **Items.** The splitter has a fixed EMC (`Emc.set`, 10,000,000: a dropped item gets a fixed value, as the cores do,
    the Colossus Core 15,000,000); the seal takes its
    EMC from its recipe; the trophy has none (`NO_EMC`, a unique reward). The trophy faces the player who placed it; its
    tier is its block state (the frame's tint), its boss its block entity.
12. **Texts.** The Codex chapter is "Ascension Tiers" / "Aufstiegsstufen" (`ascension_tiers`), as "Ascension" / "Der
    Aufstieg" is the Ascendant armor's chapter. The texts quote the shipped table, never the server's config. German:
    a boss's stages are "Kampfphasen" in the tier texts ("Stufe" is the tier); the items are always "Aufstiegssiegel" and
    "Aufstiegssplitter" ("Siegel" is a titan's sigil, "Splitter" the Titan Shard). A rising tier is announced
    ("Frost Titan: Tier II · Empowered unlocked"), also after the first kill: that is how players learn tiers exist.
13. **The tier bench.** Tier n is fought with gear at stage min(n, III) (`AscensionBenchTests.gearStage`), against each
    boss's tier I target (`BossReference`). Every tier is held to x1.15 of its health factor (`STRETCH`: the plan's
    reading of "more dangerous, not much longer"); the spec's goal (tier V at most x1.5 of tier I) is recorded until a
    stage V exists, then checked (`goalChecked`). The tier V survey's victim wears no armor: the cap is a pre-armor
    number.
```

- [ ] **Step 3: PHASE3**

In `docs/bosses2/PHASE3.md`:

- at the end of "### Balance (with sub-project B's presets)", add:

```markdown
- [x] **Ascension tiers** (B2a, plan `docs/superpowers/plans/2026-12-04-endgame-b2a-ascension.md`): tiers II to V on
  every boss, the one-shot cap, the tier bench. Numbers and decisions in `docs/bosses2/BALANCE.md`, "B2a: Ascension
  tiers". Open: sub-project C re-measures the tier bench with stage IV and V gear (`AscensionBenchTests.goalChecked`
  turns the goal's check on by itself).
```

- at the end of "### Framework", add:

```markdown
- [ ] **B3's final boss joins the tiers** (LANE-GUIDE §3.13, rule 21): stage-gated attacks, `scaledCap`,
  `hazardTicks`, its helpers in `OneShotCap.bossPath`, its summoning block a `SummoningBlock` with a `Holder`, its
  `BossReference` row (the tier bench then covers it).
```

- at the end of "### Port pass (sub-project E)", add:

```markdown
- [ ] **B2a per version:** the attachment `ascension` and the components `ascension_boss` / `ascension_tier` (1.20.1
  has neither data components nor NeoForge attachments), the trophy's renderer (`TrophyRenderer`, `BossPreview`: the
  entity render dispatcher's signature), JEI's `AscensionCategory` and subtype interpreters (JEI's API per version), the
  sneak listener (`PlayerInteractEvent.RightClickBlock`'s cancellation on Forge).
```

- [ ] **Step 4: Check and commit**

```bash
python -c "import sys;[open(f,'rb').read().decode('utf-8') for f in sys.argv[1:]]" docs/bosses2/LANE-GUIDE.md docs/bosses2/BALANCE.md docs/bosses2/PHASE3.md
python -c "import sys
for f in sys.argv[1:]:
    b=open(f,'rb').read(); print(f, b.count(b'\r\n'), b.count(b'\n')-b.count(b'\r\n'))" docs/bosses2/LANE-GUIDE.md docs/bosses2/BALANCE.md docs/bosses2/PHASE3.md
git diff --stat
```
Expected: no decode error; for each file the second number (bare LF lines) is 0; `git diff --stat` shows only the three docs, with insertions only where this task adds text (no file rewritten whole).

```bash
git add docs/bosses2/LANE-GUIDE.md docs/bosses2/BALANCE.md docs/bosses2/PHASE3.md
git commit -F - <<'EOF'
B2a docs: the Ascension API (LANE-GUIDE 3.13, rule 21), the decisions, phase 3

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 24: The closing runs: suite three times, runData clean, encodings, the bench, the gallery, the preview jar

**Files:**
- Modify: `docs/bosses2/BALANCE.md` (the closing note)

- [ ] **Step 1: The tree and the history**

```bash
git status --short
git log --oneline 72a74324..HEAD | cat
```
Expected: a clean tree; one commit per task (more where a review fixed something), Tasks 1 to 23.

- [ ] **Step 2: Build, and runData leaves the tree clean**

```bash
./gradlew build
./gradlew runData
git status --short
```
Expected: `BUILD SUCCESSFUL` twice; `git status --short` prints nothing. A changed generated file means a task did not commit it: commit it with a message naming that task (`B2a: generated files of Task <n>`).

- [ ] **Step 3: Encodings and line endings of everything B2a touched**

```bash
python - <<'EOF'
import subprocess
changed = subprocess.run(["git", "diff", "--name-only", "--diff-filter=AM", "72a74324..HEAD"], capture_output=True, text=True).stdout.split()
bad = []
for f in changed:
    if f.endswith((".png", ".jar")):
        continue
    data = open(f, "rb").read()
    try:
        data.decode("utf-8")
    except UnicodeDecodeError as e:
        bad.append(f"{f}: not UTF-8 ({e})")
        continue
    if data.startswith(b"\xef\xbb\xbf"):
        bad.append(f"{f}: BOM")
    old = subprocess.run(["git", "show", f"72a74324:{f}"], capture_output=True).stdout
    bare_old = old.count(b"\n") - old.count(b"\r\n")
    bare_new = data.count(b"\n") - data.count(b"\r\n")
    if old.count(b"\r\n") > 0 and bare_new > bare_old:
        bad.append(f"{f}: a CRLF file with {bare_new - bare_old} more bare LF lines")
print("\n".join(bad) if bad else f"{len(changed)} files fine")
EOF
```
Expected: `<n> files fine`. Fix each line it prints (Python, bytes) and commit (`B2a: line endings of <file>`).

- [ ] **Step 4: The full suite three times in a row**

Run `./gradlew runGameTestServer` three times.
Expected: `All 1478 required tests passed :)` each time. A failure: read the FIRST failure in the log; if it is the grid's flakiness (LANE-GUIDE §6), the run counts as failed and the three start again; if it is a bug, fix it with a test and start again.

- [ ] **Step 5: The bench once**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'`
Expected: `All 120 required tests passed :)` (B1's 60 fights and 10 surveys unchanged at tier I, B2a's 40 tier fights and 10 tier V surveys), in about an hour. The only failures allowed are the tier misses Task 21 recorded as concerns, with the same numbers (±10 %); anything else is a regression: find it.

- [ ] **Step 6: The gallery**

```bash
rm -rf run/saves/devworld && mkdir -p run/saves && cp -r run/devworld run/saves/devworld
F=C:/Users/thesk/AppData/Local/Temp/claude/60eb67a2ef544695/5ce1c9a8-253e-414c-a81f-e4fc326e3965/scratchpad/tools/fairlock.sh
bash -c "bash $F wait b2a run/b2a_showcase_lock.log && ./gradlew runClient -Pshowcase -PshowcaseOnly='hud_(b1|b2a|boss2_scene)_.*'; bash $F release b2a"
```

Look at the new `run/screenshots/ca_hud_b2a_*.png` as in Task 22, and at the tier I shots the B2a changes must leave alone: `ca_hud_b1_finale_chat.png` ("Frost Titan ✦", no numeral), `ca_hud_boss2_scene_intro.png` and `_de` (the card without a tier line), `ca_hud_boss2_scene_transition.png` (the bar in its normal colour). Kill every waiter and runner you started before you report (`bash $F status`).

- [ ] **Step 7: The preview jar**

Run: `ls -la build/libs`
Expected: the mod's jar from step 2 (and its sources jar, if the build makes one). Name it in the closing note: the coordinator makes the preview jar's gallery from it (spec §4, build order).

- [ ] **Step 8: The closing note and commit**

At the end of the B2a section of `docs/bosses2/BALANCE.md`, add:

```markdown
### Closing runs

On `<git rev-parse --short HEAD>`: the full suite three times in a row (`<n>`, `<n>`, `<n>` tests, all passed);
`runData` left the tree clean; every file B2a touched is UTF-8 with its line endings kept; the bench once
(`<n>` of 120 passed; misses: <none, or each with its numbers>); the gallery `run/screenshots/ca_hud_b2a_*.png`
(and the tier I shots `ca_hud_b1_finale_chat`, `ca_hud_boss2_scene_intro`, `ca_hud_boss2_scene_transition` unchanged);
the preview jar `build/libs/<jar>`.
```

```bash
git add docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B2a: closing runs (suite three times, runData clean, encodings, bench, gallery, preview jar)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Self-review

### Spec coverage (Part B2a)

| Spec requirement | Tasks |
|---|---|
| §1 the table: health and damage per tier II to V, through the config | 2 (table, `apply`, config), 5 (on the boss) |
| §1 guideline: more dangerous, not much longer (damage rises faster than health) | 21 (`tierBenchArithmetic` on the table; `STRETCH` on every tier's fight) |
| §1 layering on the preset and the boss's section; gear scaling, group health, safety net, B1 rules unchanged | 5 (`tuning()` applies the tier last; `tierKeepsHealBaseNetAndLootShare`) |
| §1 earlier moves (III): next stage's attacks and combos, last stage unchanged, fallback x0.8 for bosses without stage gating, each boss's case listed | 7 (per-boss table, tests per boss, combos, fallback on the test boss, anti-air) |
| §1 more adds (IV): `ADD_CAP`, `WRAITH_CAP`, every `MAX_MINIONS`, the pending counts; strict-cap logic unchanged | 8 |
| §1 longer hazards (IV): x1.5, R3 unchanged | 9 (framework, titans), 10 (Empire, Stars, Void) |
| §1 rage (V): once below 25 %, sound, particles, red bar; threats 20 % faster, defences keep their cooldowns | 11 (+ 12: the custom bar's red fill) |
| §1 no one-shot: 16 after the reference armor, every damage path, R1 to R3 at tier I | 3 (math, R1 check), 6 (listener, every boss's hardest hit at tier V under Finale, helpers, Hard), 21 (tier V survey) |
| §1 what players see: numeral after name and star, intro card's tier line (veterans' too), red bar | 12, 22 (shots) |
| §1 bench goal: tier V at most 1.5 x tier I with realistic gear; stage III gear until C, recorded | 21 |
| §2 choosing: sneak + right-click at every summoning block, action bar with cost, plain click summons at the selected tier, per player, saved, default I | 4 (`TierSelections`), 17 (listener, altars), 18 (pylon, throne, beacon) |
| §2 costs table | 2 (`seals`, `splitters`), 17 (`canPay`, `pay`, `payFor`, refusal) |
| §2 Ascension Seal and the `ascension_cores` tag (no Sentinel drop) | 13 |
| §2 Ascension Splitter: boss component, ten variants, tinted, named | 13 (+ 20: JEI subtypes) |
| §2 trophy: block + entity, first win per boss and tier II to V, miniature GeckoLib model on a plinth, frame per tier, keeps boss and tier | 14 (block, entity, item, loot), 15 (renderer), 16 (given), 22 (shot) |
| §2 rewards at N ≥ II: N - 1 splitters, trophy on first win, normal loot unchanged, owned loot per participant meeting the share | 16 |
| §2 progress: highest tier won per player and boss; first kill opens the tiers; group rule; newcomer at V unlocks II; a lost fight costs only what was paid | 4 (attachment, migration, `afterWin`), 16 (at death), 17 (refusal takes nothing; payment only at the summon) |
| §2 the Codex shows each boss's reached tier | 19 (front page tooltip, `AscensionSync`) |
| §2 old saves: kills count as tier I won | 4 (migration on read), 5 (a boss without `AscensionTier` is I), 18 (old thrones) |
| §2 config `ascension`: `enabled`, `healthPerTier`, `damagePerTier`, EN + DE comments, validated, fallback | 2 (+ 5: `configTierReachesTheBoss`) |
| §4 code layout `boss/ascension/` | File structure; 2 to 18 |
| §4 network: tier and rage flag in the stage payload, protocol bump | 4 (protocol `"8"`, `AscensionSync`), 12 (payload fields) |
| §4 saves: the boss's tier, attachments and block entities symmetric, old saves | 4, 5, 11 (`Rage`), 14 (trophy), 16 (death's trophies), 17, 18 (selections) |
| §4 texts: the Codex chapter EN and DE; JEI seal recipe, Ascension category, splitter and trophy info pages | 19, 20 (the Trial Star's page is B2b's) |
| §4 tests: tier math and config fallbacks; altar cycling, costs, refusal; progress and group rule; drops, trophies once per tier; the cap per boss at tier V under Finale; every reinforcement on every boss; old-save migration | 2; 17, 18; 4, 16; 16; 6; 7, 8, 9, 10, 11; 4, 5, 18 |
| §4 bench: fight lengths per tier with the goal; no survey hit above the cap | 21 |
| §4 shots: bar with tier and star, intro card, rage, altar's action bar, trophy | 22, 24 |
| §4 build order: B2a tasks, then preview jar and gallery; every task reviewed as in B1 | 24 (jar, gallery); the coordinator's review loop |

B2b (§3, the trial and its parts of §4) is not planned here; its hooks are public: `AscensionProgress.recordWin`,
`claimTrophy`, `AscensionRewards.forWin`, `recordWin`, `AscensionTier`'s costs and rewards.

### Placeholder scan

Fill-ins the agent takes from its own run, by design: the base commit, line numbers and suite count in Task 1; the bench
and survey numbers in Task 21's BALANCE tables; the counts, commit and jar name in Task 24's closing note. No step says
"add tests" without their code; every code step shows the code.

### Names used across tasks

| Name | Defined in | Used in |
|---|---|---|
| `AscensionTier` (`of`, `roman`, `title`, `seals`, `splitters`, `splitterReward`, `hasTrophy`, `cap`, `longer`, `attackPhase`, `threatPace`, `cooldownAfter`, `health`, `damage`, `apply`, `enabled`, `costText`, `DEFAULT_HEALTH`, `DEFAULT_DAMAGE`, `REINFORCED`, `RAGE_SHARE`, `RAGE_PACE`, `FALLBACK_COMBO_PACE`, `MAX`) | 2 | 5 to 22 |
| `OneShotCap` (`SHARE`, `limit`, `afterReferenceArmor`, `preArmorCap`, `capOf`, `cap`, `rowOf`) | 3, 6 | 19, 21 |
| `AscensionProgress` (`highest`, `unlocked`, `afterWin`, `recordWin`, `claimTrophy`, `hasTrophy`, `set`, `wonByBoss`, `sync`) | 4 | 16, 17, 18, 22 |
| `AscensionSync.clientWon`, `TierSelections` (`get`, `set`, `KEY`) | 4 | 17, 18, 19, 22 |
| `CelestialBoss.ascensionTier()`, `activeTier()`, `setAscensionTier()` | 5 | 6 to 22 |
| `CelestialBoss.attackPhase()`, `comboPace()`, `stageGated()` | 7 | 11 |
| `CelestialBoss.maxMinions()`, `scaledCap()`, `EnderColossus.addCap()`, `VoidSovereign.wraithCap()` | 8 | 23 |
| `CelestialBoss.hazardTicks()` and the per-boss accessors | 9, 10 | 23 |
| `CelestialBoss.rage()`, `threatPace()`, `barColorNow()`, `Rage.RED` | 11 | 12, 22 |
| `BossStagePayload` tier and rage flag, `BossScenePayload` tier | 12 | 22 |
| `AscensionItems` (`BOSS`, `TIER`, `SEAL`, `SPLITTER`, `TROPHY`, `TROPHY_ITEM`, `TROPHY_BE`, `splitter`, `trophy`, `bossOf`) | 13, 14 | 16, 17, 18, 20, 22 |
| `TrophyBlock.TIER`, `frameColor`; `TrophyBlockEntity` `Boss` | 14 | 15, 22 |
| `BossPreview`, `TrophyRenderer` | 15 | 22 |
| `AscensionRewards.forWin`, `recordWin`, `UNLOCK_COLOR` | 16 | B2b |
| `AscensionAltar` (`SummoningBlock`, `Holder`, `selected`, `next`, `cycle`, `canPay`, `pay`, `refuse`, `payFor`, `selectedOnStack`, `cycleStack`, `sneakCycle`) | 17 | 18, 22 |
| `GuideUi.TIERS`, `TIER_WON`, `TIER_NONE`, `tierLines` | 19 | 19 (GuideScreen) |
| `AscensionCategory.TYPE`, `recipes` | 20 | 20 (plugin) |
| `AscensionBenchTests.gearStage`, `goalChecked`, `tierProblem`, `STRETCH`, `GOAL`; `BenchCompat.tierPreset`; `AttackSurvey.capProblems`, `run(h, boss, tier5)` | 21 | 23, 24 |

Suite counts expected after each task (from 1395 at the base): 1, 1395; 2, 1402; 3, 1405; 4, 1411; 5, 1415; 6, 1430;
7, 1437; 8, 1441; 9, 1444; 10, 1446; 11, 1450; 12, 1453; 13, 1457; 14, 1460; 15, 1460; 16, 1465; 17, 1471; 18, 1474;
19, 1476; 20, 1477; 21, 1478; 22 to 24, 1478. A task that finds a different count reports it; the counts after it move
by the same amount.

## Coordinator decisions on the planner's open questions (2026-12-04)

The planner raised 17 questions; the plan already assumed an answer for each. The coordinator accepts the plan's answers except number 15:

1. The Codex chapter is "Ascension Tiers" / "Aufstiegsstufen" (`ascension_tiers`), because "Ascension" / "Der Aufstieg" (the Ascendant armor) already exists.
2. Progress stores tiers won: `won' = max(won, min(won + 1, N))`. This equals the spec's unlock rule.
3. Progress goes to every participant plus online loot recipients. Splitters and trophies go only to those who meet the loot share.
4. Caps and the gates derived from them scale ×1.5. Per-call wave sizes stay.
5. Hazard durations are scaled only where the plan lists them explicitly. Defensive states, warnings and effects on players are excluded.
6. Earlier moves change the attack and combo lists only. Behaviour and stage setup follow the real stage.
7. Rage never ends once started and is saved. Floored (defensive) cooldowns keep their value.
8. The one-shot cap is checked on the victim, at `LivingIncomingDamageEvent` priority LOW, before armor.
9. Imperial Pylon: the tier is that of the nearest player within 14 blocks who chose one, paid from that player.
10. Abyssal Beacon: the selection lives on the item stack, and sneak + use cycles it.
11. Empty Throne: a new block entity; old thrones get one on first use.
12. `ascension.enabled = false`: only tier I is offered, and wins count as tier I.
13. The tier bench fights tier N with stage min(N, III) gear. The `STRETCH` check (a tier's fight ≤ 1.15× its health factor) fails a run. The spec's tier V goal is recorded only until stage V exists. If `STRETCH` fails for a boss, report it with numbers; don't tune.
14. The German terms are "Aufstiegssiegel", "Aufstiegssplitter" and "Kampfphasen".
15. **Changed:** sneak + right-click on a summoning block cycles the tier **unless the main hand holds a block** (`BlockItem`). Then vanilla's sneak-place runs, so players can still build against a summoning block. Task 17's code, test, mutation step and the Codex text are amended.
16. The splitter's EMC is 10,000,000.
17. A rising tier is announced, including after the first kill.
