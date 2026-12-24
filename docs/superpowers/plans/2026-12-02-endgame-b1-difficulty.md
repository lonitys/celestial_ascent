# B1 Boss Difficulty Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One config value (`bosses.preset`) sets a server's boss difficulty; bosses scale up to the participants' gear, a safety net caps how fast any boss can be melted, every boss damage path goes through one resolver, players see what happens (chat line, boss bar ✦, Codex page, operator command), and the open phase-3 balance items are decided with numbers from a repeatable fight bench measured against 1.1.0.

**Architecture:** A new package `boss.difficulty` holds small pure units (`Preset`, `BossTuning`, `GearScore`, `BossReference`, `GearScaling`, `FightPace`, `ScalingNotice`) that `CelestialBoss` calls from its existing 100-tick scaling update (`updateScaling`), its `hurt`/`strike` path and its attack end (`finishAttack`). `BossTuning` resolves preset, then global options, then the boss's own config section; every hit of a boss, its minions, the Colossus's bullets, the Herald's sun fire and the Sovereign's wraiths is multiplied by the boss's `damageFactor()`. A GameTest fight bench (`BossBench`, `AttackSurvey`) measures fight lengths and attack damage the same way on 2.0 and on 1.1.0 (in a temporary worktree), and the balance tasks turn those numbers into values with fixed rules.

**Tech Stack:** Minecraft 1.21.1, NeoForge 21.1.219 (never raise `neo_version`), GeckoLib 4.9.3, Java 21, NeoForge `ModConfigSpec` (NightConfig TOML), vanilla GameTest framework (`./gradlew runGameTestServer`).

**Spec:** `docs/superpowers/specs/2026-12-02-endgame-b1-difficulty-design.md`. Read it fully first; it is the source of truth for every number.

**Worktree:** `C:\modwork\ca_feature\bosses2`, branch `feature/bosses-2`. B1 starts after the P3-C animation lanes (SE: spinning bones, `HeadLookModel`, `animTransition()` of Seraph/Herald/Void; T: the Magma Titan's shell as model bones) have merged into this branch. Code is referenced by symbol (`Class.method`); line numbers are hints from commit `16bd7fd5` and will have moved. Task 1 re-reads every anchor on the merged base.

---

## Ground rules for every agent

- **Paths.** Java paths are under `src/main/java/com/celestialascent/`; "`boss/CelestialBoss.java`" means `src/main/java/com/celestialascent/boss/CelestialBoss.java`. Commands run from the repo root in Git Bash.
- **Git.** Commit after every task with the message given (each ends with the `Co-Authored-By` line). Never push. Never run `gradlew --stop` (the daemons are shared with other agents). Don't touch other worktrees, except the temporary `bench110` worktree Task 22 creates and removes.
- **Tests are GameTests.** There is no JUnit source set. "Pure" tests are GameTests that spawn nothing (pattern: `test/CoreTests.java`, `coinBreakdownIsGreedy`). Every test class carries `@GameTestHolder(CelestialAscent.MODID)` and `@PrefixGameTestTemplate(false)` and uses `template = CoreTests.FLOOR`.
- **Running a subset.** Task 1 adds `TestFilter`: `./gradlew runGameTestServer -PtestOnly='<regex>'` runs only the tests whose `batch:name` the regex finds (test names are the method names in lower case; a test without `batch` is in `defaultBatch`). The bench batches (`bench_*`) run only with `-Pbench`. Each step below gives its exact command. Expected output on success: `All <n> required tests passed :)`; on failure Gradle reports `BUILD FAILED` and the log lists the failed tests.
- **The full suite** (`./gradlew runGameTestServer`, about 1220 tests, about 5 minutes) runs once at the end of every task. If an unrelated test fails, look at the FIRST failure in the log (LANE-GUIDE §6, last bullet) and rerun once: the grid's random start makes about one run in four flaky.
- **GameTest gotchas (LANE-GUIDE §6, §8):**
  - mock players have no physics: they never move, fall or tick effects; read velocities, set positions by hand;
  - a new player cannot be hurt for its first 60 of its own ticks: time a hit by `p.tickCount`, never by test ticks (helper `whenHurtable` in this plan);
  - test players from other tests in the same batch stand within 64 blocks and count as a boss's participants: every test that depends on who is near a boss (health per player, gear scaling, the chat line) gets a batch of its own (`b1_gear_apply`, `b1_chat`, ...);
  - a test that changes the config puts it back as soon as it is done and in `@AfterBatch`, and runs in its own batch;
  - tests that reach past the 16×16 floor or hold far ground use `FailedTestCleanup.holdGround` and their own batch; the bench runs one fight per batch for the same reason;
  - call `skipIntro()` on every boss a test spawns; `AiRuleTests.idle(boss)` before forcing attacks;
  - clean up with `CoreTests.cleanUp(h, boss, player)` (or discard and `getPlayerList().remove(p)`).
- **Lang and the Codex go through datagen.** New strings go into `datagen/LangGen.java` and `datagen/LangGenDe.java` (a new `difficulty()` method in each); Codex text into `guide/GuideChapters.java`. Then `./gradlew runData` and commit `src/generated/resources/assets/celestialascent/lang/en_us.json` and `de_de.json`. After `runData`, `git status --short` must show only the files the task meant to change.
- **German numbers:** a decimal comma and a space before the percent sign ("2,5", "40 %"; in a lang or Codex string the percent sign is doubled: "40 %%").
- **Never** change `neo_version`, ids of existing content or existing loot.

---

## File structure

New package `boss/difficulty/` (one responsibility per file):

| File | Responsibility |
|---|---|
| `boss/difficulty/Preset.java` | enum `RELAXED`, `STANDARD`, `FINALE` with the spec table (health, damage, attack pace, gear scaling strength, minimum fight share, per-player factor); `byName` (unknown → Standard) |
| `boss/difficulty/BossTuning.java` | record of one boss type's effective values; `resolve(preset, globals, section)`; `forBoss(path)` reads `ModConfig`; `pacedGap`; `DEFAULT`, `legacy()`, `with...` copies for tests |
| `boss/difficulty/GearScore.java` | pure math (vanilla attribute formula, armor formula, effective health) and the per-player offense (best hotbar melee DPS against this boss) and defense (effective health against the boss's typical hit) |
| `boss/difficulty/BossReference.java` | pure data: per boss its reference items and enchantments, reference offense, armor, toughness, protection, typical hit and target fight length; `BOSSES` in ladder order |
| `boss/difficulty/GearScaling.java` | pure: ratios to multipliers, clamps (health ≤ 4, damage ≤ 2.5), the per-fight ratchet of each player's best ratios, NBT |
| `boss/difficulty/FightPace.java` | pure: the 100-tick ring buffer of health lost, the per-window allowance, min fight ticks |
| `boss/difficulty/ScalingNotice.java` | pure: when the chat line goes out (first above ×1.05, then changes > 0.1), the translatable decimal |
| `boss/difficulty/SafetyNet.java` | `LivingDamageEvent.Pre` listener that lets the boss clamp a hit's final damage (`CelestialBoss.paceDamage`) |
| `boss/difficulty/BossInfo.java` | the text lines of `/celestialascent boss info` |
| `boss/difficulty/BossCommands.java` | registers `/celestialascent boss info` (operators, also in production) |

Changed files:

| File | Change |
|---|---|
| `boss/CelestialBoss.java` | `tuning()`, `retune`, `rescaleNow`, `participants()`, `damageFactor()`, gear scaling and ratchet in `updateScaling`, the safety net in `hurt` plus `paceDamage`, paced gaps in `finishAttack`/`finishCombo`, chat line, ✦ marker, shimmer event, NBT of the ratchet, test hooks (`addPoise`, `globalCooldownLeft`, `absorbShimmers`, `barName`) |
| `boss/BossAttack.java`, `boss/BossCombo.java` | read-only getters (`cooldownTicks`, `minPhase`, `minRange`, `maxRange`) |
| `boss/BossMinion.java` | instance `damageFactor()` (its boss's) replaces the static `damageMultiplier()` |
| `empire/EnderColossus.java` | bullets through `damageFactor()`; balance: crystals, levitation, stage-3 crowd |
| `stars/SunHerald.java` | sun fire through `damageFactor()` (`burn` public); balance: single hits |
| `abyss/VoidWraith.java` | a Sovereign's wraith hits through its Sovereign's `damageFactor()` |
| `abyss/VoidSovereign.java` | balance: throne band, Unmaking cap, wraith count after an unload |
| `titans/MagmaTitan.java` | balance: burn cap, molten rain, lava pool |
| `titans/TideTitan.java` | balance: the tsunami's jump |
| `boss/BossStagePayload.java`, `client/BossBarOverlay.java` | the ✦ flag on the boss bar |
| `core/ModConfig.java` | `preset`, `showScaling`, ten per-boss sections; EN and DE comments |
| `guide/GuideChapters.java` | new chapter `difficulty`; the exhaustion numbers |
| `datagen/LangGen.java`, `datagen/LangGenDe.java` | chat line, decimal, boss names with article, JEI exhaustion line |
| `client/Showcase.java` | poise top-up in the stagger shots; new steps `hud_b1_*` |
| `build.gradle` | `-PtestOnly`, `-Pbench` on the gameTestServer run |
| `docs/bosses2/BALANCE.md` (new) | anchors, test count, survey, bench, 1.1.0 baseline, every balance decision with its rule |
| `docs/bosses2/LANE-GUIDE.md`, `docs/bosses2/PHASE3.md` | the B1 API section; balance items ticked |

Tests (all in `test/`):

| File | Covers | Batch |
|---|---|---|
| `TestFilter.java`, `TestFilterTests.java` | the subset filter | `b1_pure` |
| `TuningTests.java` | presets, resolver, `-1` fall-through, paced gaps, old config, config reaches the resolver | `b1_pure`, `b1_config` |
| `GearScoreTests.java` | the math against vanilla; offense and defense of mock players | `b1_pure`, `b1_items` |
| `BenchGear.java` | equips a player with a `BossReference` row (shared by tests and bench) | – |
| `BossReferenceTests.java` | the table matches the real items | `b1_items` |
| `GearScalingTests.java`, `FightPaceTests.java`, `ScalingNoticeTests.java` | pure units | `b1_pure` |
| `DifficultyWiringTests.java` | presets applied, gear scaling, ratchet, a player leaving, reload | `b1_presets*`, `b1_strike`, `b1_gear_*` |
| `SafetyNetTests.java` | steady source capped, burst passes, bypass, poise, shimmer | `b1_net`, `b1_net_poise` |
| `AttackPaceTests.java` | gaps scaled, windows kept | `b1_pace` |
| `DamageRoutingTests.java` | every damage path ×2 | `b1_routing` |
| `DifficultyVisibilityTests.java` | chat line, ✦ flag, payload codec, info lines, command | `b1_chat`, `b1_chat_off`, `b1_bar`, `b1_info` |
| `GuideTests.java` | `difficultyChapter`; exhaustion numbers | `defaultBatch` |
| `BossBench.java`, `BenchCompat.java`, `BenchTests.java` | the fight bench (2.0 and the 1.1.0 copy) | `bench_fight_*` |
| `AttackSurvey.java` | per-attack damage, DoT per second, capped-hit share | `bench_survey_*` |
| `BalanceTests.java` | pins every balance decision | `b1_balance` |

---

## Phase 0: the base

### Task 1: Verify the anchors on the merged base and add the test subset filter

**Files:**
- Create: `test/TestFilter.java`, `test/TestFilterTests.java`, `docs/bosses2/BALANCE.md`
- Modify: `build.gradle` (the `gameTestServer` run)

- [ ] **Step 1: Confirm the base**

```bash
git status --short
git log --oneline -15 | cat
git log --oneline --merges -10 | cat
```
Expected: a clean tree; the merges of the P3-C lanes SE and T are in the log. If they are not, stop and report: B1 starts after them.

- [ ] **Step 2: Read every anchor B1 relies on**

```bash
cd src/main/java/com/celestialascent
grep -n "private void updateScaling\|public static double scaledHealth\|public double effectiveMaxHealth\|public static double damageScaleFor\|POISE_SHARE = \|POISE_WINDOW = \|private final Map<String, Integer> cooldowns\|comboCooldowns = new\|private int globalCooldown\|globalCooldown = phase()\|0.08f \* damageScale\|ModConfig.BOSS_DAMAGE_MULT\|% 100 == 0) updateScaling\|public boolean strike(LivingEntity e, float damage, boolean hazard)\|private void finishAttack\|private void finishCombo\|public boolean hurt(DamageSource src, float amount)\|private void sendStage\|private void refreshBarName\|public float wardShell\|public void handleEntityEvent\|private void recordPoise\|public void addAdditionalSaveData\|public void readAdditionalSaveData\|BLINK_EVENT = " boss/CelestialBoss.java
grep -rn "BOSS_DAMAGE_MULT\|BOSS_HEALTH_MULT\|BOSS_SCALE_PER_PLAYER" --include=*.java . | grep -v "/test/"
grep -n "public static double damageMultiplier\|private boolean burn(LivingEntity e)\|BULLET_DAMAGE \* ModConfig\|float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE)" boss/BossMinion.java stars/SunHerald.java empire/EnderColossus.java abyss/VoidWraith.java
grep -n "private void burnTick\|GLOB_DAMAGE = \|POOL_DAMAGE = \|POOL_PULSES = " titans/MagmaTitan.java
grep -n "static boolean clearsTheWave\|TSUNAMI_JUMP = \|private void tsunami()" titans/TideTitan.java
grep -n "FLARE_DAMAGE = \|NOVA_DAMAGE = \|SUNBURST_DAMAGE = " stars/SunHerald.java
grep -n "CRYSTAL_HEAL = \|BULLET_LEVITATION = \|healing_crystals\").phase\|protected void onPhaseChange\|public void bulletHit" empire/EnderColossus.java
grep -n "THRONE_DAMAGE = \|UNMAKING_DAMAGE = \|private void unmakingBlink\|public List<VoidWraith> wraiths()" abyss/VoidSovereign.java
cd -
```
Expected, as of `16bd7fd5`: `updateScaling` ~2260, `scaledHealth` ~794, `damageScaleFor`/`effectiveMaxHealth` ~2251-2257, the cap `0.08f * damageScale` ~2406, `POISE_WINDOW`/`POISE_SHARE` ~145-147, `cooldowns`/`comboCooldowns` ~161-163, `globalCooldown` ~240, the four non-test reads of `BOSS_DAMAGE_MULT` (`BossMinion` ~388, `CelestialBoss.strike` ~2511, `EnderColossus.bulletHit` ~1201, `SunHerald.burn` ~1540). Every symbol must be found; if one is missing, a lane renamed it: find the replacement with `git log -p --merges -3 -- <file>` and use that name wherever this plan says the old one.

- [ ] **Step 3: Write the anchors file**

Create `docs/bosses2/BALANCE.md`:

```markdown
# Boss balance (B1)

The numbers behind B1, the difficulty sub-project of 2.0: the anchors it was built on, the attack survey and the fight
bench, the 1.1.0 baseline and every balance decision with the rule that made it.
Spec: `docs/superpowers/specs/2026-12-02-endgame-b1-difficulty-design.md`.
Plan: `docs/superpowers/plans/2026-12-02-endgame-b1-difficulty.md`.

## Anchors at the start of B1

Base commit: `<git rev-parse --short HEAD>`. Full suite: `<n>` tests.

| Symbol | File:line |
|---|---|
| `CelestialBoss.updateScaling` | `boss/CelestialBoss.java:<line>` |
| (one row per symbol found in Task 1 step 2) | |

## Tests pinned to legacy tuning

Old tests that got `boss.retune(BossTuning.legacy())` because B1's defaults (gear scaling, safety net) changed what they
measure, with the reason. (Filled by Tasks 11 and 12.)

## Attack survey (2.0)

## Fight bench (2.0)

## 1.1.0 baseline

## Balance decisions
```
Fill the base commit and one table row per symbol with the line numbers from step 2. The test count comes in step 4.

- [ ] **Step 4: Run the full suite on the merged base**

Run: `./gradlew runGameTestServer`
Expected: `All <n> required tests passed :)`. Write `<n>` into `BALANCE.md`. If tests fail on the untouched base, stop and report: B1 must start green.

- [ ] **Step 5: Write the failing test**

Create `test/TestFilterTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.regex.Pattern;

/** The GameTest subset filter ({@link TestFilter}): by batch or name, and the bench only with -Pbench. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TestFilterTests {
    private TestFilterTests() {}

    @GameTest(template = CoreTests.FLOOR, batch = "b1_pure")
    public static void filterKeepsByBatchOrName(GameTestHelper h) {
        Pattern only = TestFilter.pattern("^b1_pure:|:filterkeeps");
        h.assertTrue(TestFilter.keep("b1_pure", "anything", only, false), "a test of the named batch");
        h.assertTrue(TestFilter.keep("defaultBatch", "filterkeepsbybatchorname", only, false), "a test whose name matches");
        h.assertFalse(TestFilter.keep("boss_stagger", "staggeronpoise", only, false), "another test");
        h.assertTrue(TestFilter.keep("boss_stagger", "staggeronpoise", null, false), "no filter keeps every test");
        h.assertFalse(TestFilter.keep("bench_fight_frost_titan_standard_1", "bench_fight_frost_titan_standard_1", null, false),
                "the bench needs -Pbench");
        h.assertTrue(TestFilter.keep("bench_fight_frost_titan_standard_1", "bench_fight_frost_titan_standard_1", null, true),
                "with -Pbench it runs");
        h.assertFalse(TestFilter.keep("bench_fight_frost_titan_standard_1", "x", TestFilter.pattern("^b1_"), true),
                "the filter applies to the bench too");
        h.assertTrue(TestFilter.pattern("") == null && TestFilter.pattern("  ") == null && TestFilter.pattern(null) == null,
                "a blank filter is none");
        h.assertTrue(TestFilter.keep("B1_PURE", "x", TestFilter.pattern("^b1_pure:"), false), "case-insensitive");
        h.succeed();
    }
}
```

- [ ] **Step 6: Run it to see it fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class TestFilter`.

- [ ] **Step 7: Implement the filter**

Create `test/TestFilter.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.mojang.logging.LogUtils;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Runs part of the GameTest suite. {@code ./gradlew runGameTestServer -PtestOnly=<regex>} keeps the tests whose
 * {@code batch:name} the regex finds (Java regex, case-insensitive; names are the test methods in lower case, a test
 * without a batch is in {@code defaultBatch}); the bench batches ({@link #BENCH_PREFIX}) run only with {@code -Pbench}.
 * <p>
 * The GameTest server copies the registry's tests in its constructor and groups them into batches in
 * {@code initServer}, right after {@code ServerAboutToStartEvent}: this listener filters that copy in between. Other
 * servers (the dev server, a client's integrated server) are left alone.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class TestFilter {
    private TestFilter() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    /** Every bench batch starts with this (BossBench.BATCH_PREFIX says the same; TestFilterTests checks it). */
    public static final String BENCH_PREFIX = "bench_";

    @SubscribeEvent
    public static void filter(ServerAboutToStartEvent e) {
        if (!(e.getServer() instanceof GameTestServer server)) return;
        Pattern only = pattern(System.getProperty("celestialascent.test.only", ""));
        boolean bench = Boolean.getBoolean("celestialascent.bench");
        List<TestFunction> tests = testFunctions(server);
        int before = tests.size();
        tests.removeIf(t -> !keep(t.batchName(), t.testName(), only, bench));
        LOGGER.info("[TestFilter] {} of {} tests run (filter '{}', bench {})", tests.size(), before,
                only == null ? "" : only.pattern(), bench);
    }

    /** The filter for a -PtestOnly value, or null for none (blank). */
    public static Pattern pattern(String regex) {
        return regex == null || regex.isBlank() ? null : Pattern.compile(regex.trim(), Pattern.CASE_INSENSITIVE);
    }

    /** Whether a test runs: no bench batch without -Pbench, and the filter (if any) finds its {@code batch:name}. */
    public static boolean keep(String batch, String name, Pattern only, boolean bench) {
        if (batch.toLowerCase(java.util.Locale.ROOT).startsWith(BENCH_PREFIX) && !bench) return false;
        return only == null || only.matcher(batch + ":" + name).find();
    }

    @SuppressWarnings("unchecked")
    private static List<TestFunction> testFunctions(GameTestServer server) {
        try {
            Field f = ObfuscationReflectionHelper.findField(GameTestServer.class, "testFunctions");
            return (List<TestFunction>) f.get(server);
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("cannot read the GameTest server's tests", ex);
        }
    }
}
```

In `build.gradle`, inside `runs { gameTestServer { ... } }`, after the `writeTimings` line, add:

```groovy
            // -PtestOnly=<regex>: only the tests whose "batch:name" the regex finds (test/TestFilter); -Pbench adds the
            // bench batches (bench_*), which a normal run leaves out.
            if (project.hasProperty('testOnly')) systemProperty 'celestialascent.test.only', project.findProperty('testOnly').toString()
            if (project.hasProperty('bench')) systemProperty 'celestialascent.bench', 'true'
```

- [ ] **Step 8: Run the subset to see it pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_pure:'`
Expected: the log shows `[TestFilter] 1 of <n+1> tests run (filter '^b1_pure:', bench false)` and `All 1 required tests passed :)`.

- [ ] **Step 9: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: `[TestFilter] <n+1> of <n+1> tests run` and `All <n+1> required tests passed :)`.

- [ ] **Step 10: Commit**

```bash
git add build.gradle src/main/java/com/celestialascent/test/TestFilter.java src/main/java/com/celestialascent/test/TestFilterTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1: GameTest subset filter (-PtestOnly, -Pbench) and the anchors on the merged base

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 1: the pure units

### Task 2: `Preset` and the `BossTuning` resolver

**Files:**
- Create: `boss/difficulty/Preset.java`, `boss/difficulty/BossTuning.java`
- Test: `test/TuningTests.java`

- [ ] **Step 1: Write the failing tests**

Create `test/TuningTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The difficulty presets and the one resolver (B1 spec §1). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TuningTests {
    private TuningTests() {}

    static final String PURE = "b1_pure";

    /** Doubles equal to 1e-6 (B1's pure tests compare floats widened to double too). */
    static void near(GameTestHelper h, double expected, double actual, String what) {
        if (Math.abs(expected - actual) > 1e-6) h.fail(what + ": expected " + expected + " but was " + actual);
    }

    /** The spec's table, value for value. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void presetsMatchTheSpecTable(GameTestHelper h) {
        double[][] want = {
                // health, damage, attack pace, gear scaling, min fight share, per-player factor
                {0.7, 0.7, 1.25, 0.0, 0.0, 0.7},
                {1.0, 1.0, 1.0, 0.5, 0.4, 1.0},
                {1.25, 1.5, 0.8, 1.0, 0.7, 1.2}};
        Preset[] presets = {Preset.RELAXED, Preset.STANDARD, Preset.FINALE};
        for (int i = 0; i < 3; i++) {
            Preset p = presets[i];
            double[] got = {p.health, p.damage, p.attackPace, p.gearScaling, p.minFightShare, p.perPlayerFactor};
            for (int k = 0; k < 6; k++) near(h, want[i][k], got[k], p.id + " value " + k);
        }
        CoreTests.eq(h, List.of("relaxed", "standard", "finale"), Preset.ids(), "config ids in order");
        h.succeed();
    }

    /** An unknown, empty or missing preset reads as Standard, as an old config file without the key does. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void presetByNameDefaultsToStandard(GameTestHelper h) {
        CoreTests.eq(h, Preset.FINALE, Preset.byName("finale"), "finale");
        CoreTests.eq(h, Preset.RELAXED, Preset.byName(" Relaxed "), "any case, trimmed");
        CoreTests.eq(h, Preset.STANDARD, Preset.byName("hardcore"), "unknown");
        CoreTests.eq(h, Preset.STANDARD, Preset.byName(""), "empty");
        CoreTests.eq(h, Preset.STANDARD, Preset.byName(null), "missing");
        h.succeed();
    }

    /** The preset, then the global options, then the boss's section; -1 falls through to the preset. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void resolveTakesPresetThenGlobalsThenSection(GameTestHelper h) {
        BossTuning.Globals g = new BossTuning.Globals(2.0, 3.0, 0.5, true);
        BossTuning std = BossTuning.resolve(Preset.STANDARD, g, BossTuning.Overrides.NONE);
        near(h, 2.0, std.health(), "standard health x global");
        near(h, 3.0, std.damage(), "standard damage x global");
        near(h, 0.5, std.perPlayer(), "standard per player");
        BossTuning fin = BossTuning.resolve(Preset.FINALE, g, BossTuning.Overrides.NONE);
        near(h, 2.5, fin.health(), "finale health x global");
        near(h, 4.5, fin.damage(), "finale damage x global");
        near(h, 0.6, fin.perPlayer(), "finale per player: 0.5 x 1.2");
        near(h, 0.8, fin.attackPace(), "finale pace");
        near(h, 1.0, fin.gearScaling(), "finale gear scaling");
        near(h, 0.7, fin.minFightShare(), "finale min fight share");
        near(h, 1.0, fin.referenceGear(), "reference gear without a section");

        BossTuning.Overrides o = new BossTuning.Overrides(1.5, -1, 0.5, 0, 0.2, 2.0);
        BossTuning own = BossTuning.resolve(Preset.FINALE, BossTuning.Globals.DEFAULT, o);
        near(h, 1.5, own.health(), "the section's health replaces the preset's");
        near(h, 1.5, own.damage(), "-1 damage falls through to the preset");
        near(h, 0.5, own.attackPace(), "the section's pace");
        near(h, 0.0, own.gearScaling(), "0 gear scaling is a value (off), not a fall-through");
        near(h, 0.2, own.minFightShare(), "the section's min fight share");
        near(h, 2.0, own.referenceGear(), "the section's reference gear");
        BossTuning withGlobal = BossTuning.resolve(Preset.FINALE, g, o);
        near(h, 3.0, withGlobal.health(), "the global multiplier still multiplies the section's health");

        BossTuning fallThrough = BossTuning.resolve(Preset.FINALE, BossTuning.Globals.DEFAULT, BossTuning.Overrides.NONE);
        CoreTests.eq(h, BossTuning.forPreset(Preset.FINALE), fallThrough, "every -1 falls through to the preset");
        CoreTests.eq(h, Preset.STANDARD, BossTuning.DEFAULT.preset(), "the default is Standard");
        h.succeed();
    }

    /** Attack pace scales the gaps between attacks; a faster pace never takes a gap below 20 ticks. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void pacedGapScalesTheGaps(GameTestHelper h) {
        CoreTests.eq(h, 160, BossTuning.pacedGap(160, 1.0), "standard keeps it");
        CoreTests.eq(h, 128, BossTuning.pacedGap(160, 0.8), "finale shortens it");
        CoreTests.eq(h, 200, BossTuning.pacedGap(160, 1.25), "relaxed lengthens it");
        CoreTests.eq(h, 20, BossTuning.pacedGap(22, 0.8), "never below 20 ticks");
        CoreTests.eq(h, 20, BossTuning.pacedGap(20, 0.8), "20 stays 20");
        CoreTests.eq(h, 12, BossTuning.pacedGap(12, 0.8), "a gap already shorter than 20 is never shortened");
        CoreTests.eq(h, 6, BossTuning.pacedGap(6, 0.8), "the stage-3 global gap stays");
        CoreTests.eq(h, 25, BossTuning.pacedGap(20, 1.25), "relaxed global gap");
        CoreTests.eq(h, 8, BossTuning.pacedGap(6, 1.25), "relaxed stage-3 global gap (7.5 rounds up)");
        CoreTests.eq(h, 0, BossTuning.pacedGap(0, 0.8), "no gap stays none");
        h.succeed();
    }

    /** legacy(): Standard without gear scaling and safety net, the boss as phase 3 left it (for old tests). */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void legacyHasNoGearScalingOrSafetyNet(GameTestHelper h) {
        BossTuning l = BossTuning.legacy();
        CoreTests.eq(h, Preset.STANDARD, l.preset(), "standard");
        near(h, 0, l.gearScaling(), "no gear scaling");
        near(h, 0, l.minFightShare(), "no safety net");
        near(h, 1, l.health(), "health");
        near(h, 1, l.damage(), "damage");
        near(h, 2.5, BossTuning.DEFAULT.withDamage(2.5).damage(), "withDamage");
        h.assertFalse(BossTuning.DEFAULT.withShowScaling(false).showScaling(), "withShowScaling");
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `package com.celestialascent.boss.difficulty does not exist`.

- [ ] **Step 3: Implement `Preset`**

Create `boss/difficulty/Preset.java`:

```java
package com.celestialascent.boss.difficulty;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The three boss difficulty presets (B1 spec §1): one config value sets a whole server's boss difficulty
 * ({@code bosses.preset}). Health and damage multiply the global multipliers; the attack pace scales only the gaps
 * between attacks ({@link BossTuning#pacedGap}); gear scaling is the strength of {@link GearScaling}; the minimum fight
 * length is a share of the boss's target length ({@link FightPace}); the per-player factor multiplies the global
 * {@code scalePerPlayer}.
 */
public enum Preset {
    RELAXED("relaxed", 0.7, 0.7, 1.25, 0.0, 0.0, 0.7),
    STANDARD("standard", 1.0, 1.0, 1.0, 0.5, 0.4, 1.0),
    FINALE("finale", 1.25, 1.5, 0.8, 1.0, 0.7, 1.2);

    /** The config value. */
    public final String id;
    public final double health, damage, attackPace, gearScaling, minFightShare, perPlayerFactor;

    Preset(String id, double health, double damage, double attackPace, double gearScaling, double minFightShare,
           double perPlayerFactor) {
        this.id = id;
        this.health = health;
        this.damage = damage;
        this.attackPace = attackPace;
        this.gearScaling = gearScaling;
        this.minFightShare = minFightShare;
        this.perPlayerFactor = perPlayerFactor;
    }

    /** The preset with this config id (any case, trimmed); Standard for an unknown or missing one (an old config file). */
    public static Preset byName(String id) {
        if (id == null) return STANDARD;
        String key = id.trim().toLowerCase(Locale.ROOT);
        for (Preset p : values()) if (p.id.equals(key)) return p;
        return STANDARD;
    }

    /** The config ids in order: relaxed, standard, finale. */
    public static List<String> ids() {
        return Arrays.stream(values()).map(p -> p.id).toList();
    }
}
```

- [ ] **Step 4: Implement `BossTuning`**

Create `boss/difficulty/BossTuning.java`:

```java
package com.celestialascent.boss.difficulty;

/**
 * A boss type's effective difficulty values (B1 spec §1): the preset, then the global options, then the boss's own
 * config section. The one resolver: the health scaling and every damage path of a boss read it
 * ({@code CelestialBoss.tuning()}, {@code CelestialBoss.damageFactor()}).
 *
 * @param health        multiplies the base health: the section's value or the preset's, times the global healthMultiplier
 * @param damage        multiplies every hit of the boss and its helpers: section or preset, times the global damageMultiplier
 * @param attackPace    multiplies the gaps between attacks ({@link #pacedGap}), never windups, active windows or scenes
 * @param gearScaling   strength of the gear scaling, 0 (off) to 1
 * @param minFightShare share of the boss's target length it lasts at least (0: no safety net)
 * @param perPlayer     extra health per added player: the global scalePerPlayer times the preset's factor
 * @param referenceGear multiplies the boss's reference gear (2 = expect gear twice as strong)
 * @param showScaling   whether the participants get the chat line when the boss adapts to their gear
 */
public record BossTuning(Preset preset, double health, double damage, double attackPace, double gearScaling,
                         double minFightShare, double perPlayer, double referenceGear, boolean showScaling) {

    /** The server-wide options of the {@code [bosses]} section. */
    public record Globals(double healthMultiplier, double damageMultiplier, double scalePerPlayer, boolean showScaling) {
        public static final Globals DEFAULT = new Globals(1.0, 1.0, 0.5, true);
    }

    /**
     * One boss's own section ({@code [bosses.<id>]}). A negative value (the file writes -1) takes the preset's value;
     * health, damage, attack pace and reference gear must also be above 0 to count, while 0 gear scaling and 0 minimum
     * fight share are real values (off).
     */
    public record Overrides(double health, double damage, double attackPace, double gearScaling, double minFightShare,
                            double referenceGear) {
        public static final Overrides NONE = new Overrides(-1, -1, -1, -1, -1, -1);
    }

    /** The shortest gap after an attack a faster pace may leave (a gap that is already shorter is never shortened). */
    public static final int MIN_GAP = 20;

    /** Standard with the default global options and no section: what a fresh install gives every boss. */
    public static final BossTuning DEFAULT = resolve(Preset.STANDARD, Globals.DEFAULT, Overrides.NONE);

    /** The preset, then the global options, then the boss's section. */
    public static BossTuning resolve(Preset p, Globals g, Overrides o) {
        return new BossTuning(p,
                (o.health() > 0 ? o.health() : p.health) * g.healthMultiplier(),
                (o.damage() > 0 ? o.damage() : p.damage) * g.damageMultiplier(),
                o.attackPace() > 0 ? o.attackPace() : p.attackPace,
                o.gearScaling() >= 0 ? o.gearScaling() : p.gearScaling,
                o.minFightShare() >= 0 ? o.minFightShare() : p.minFightShare,
                g.scalePerPlayer() * p.perPlayerFactor,
                o.referenceGear() > 0 ? o.referenceGear() : 1.0,
                g.showScaling());
    }

    /** A preset with the default global options and no section (tests, the bench). */
    public static BossTuning forPreset(Preset p) {
        return resolve(p, Globals.DEFAULT, Overrides.NONE);
    }

    /** Standard without gear scaling and safety net: the boss as phase 3 left it. For old tests that measure raw numbers. */
    public static BossTuning legacy() {
        return DEFAULT.withGearScaling(0).withMinFightShare(0);
    }

    /**
     * A gap between attacks (an attack's own cooldown, a combo's, the global gap after an attack) at an attack pace:
     * {@code base * pace}, rounded. A faster pace ({@code pace < 1}) never takes it below {@link #MIN_GAP}, and never
     * shortens a gap that is already shorter than that.
     */
    public static int pacedGap(int base, double pace) {
        if (base <= 0) return base;
        int paced = (int) Math.round(base * pace);
        return pace >= 1 ? paced : Math.max(paced, Math.min(base, MIN_GAP));
    }

    public BossTuning withGearScaling(double s) {
        return new BossTuning(preset, health, damage, attackPace, s, minFightShare, perPlayer, referenceGear, showScaling);
    }

    public BossTuning withMinFightShare(double s) {
        return new BossTuning(preset, health, damage, attackPace, gearScaling, s, perPlayer, referenceGear, showScaling);
    }

    public BossTuning withDamage(double d) {
        return new BossTuning(preset, health, d, attackPace, gearScaling, minFightShare, perPlayer, referenceGear, showScaling);
    }

    public BossTuning withShowScaling(boolean show) {
        return new BossTuning(preset, health, damage, attackPace, gearScaling, minFightShare, perPlayer, referenceGear, show);
    }
}
```

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_pure:'`
Expected: `All 6 required tests passed :)`.

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/boss/difficulty/Preset.java src/main/java/com/celestialascent/boss/difficulty/BossTuning.java src/main/java/com/celestialascent/test/TuningTests.java
git commit -F - <<'EOF'
B1: difficulty presets and the BossTuning resolver

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 3: `GearScore`, the pure math

**Files:**
- Create: `boss/difficulty/GearScore.java` (the math part)
- Test: `test/GearScoreTests.java`

- [ ] **Step 1: Write the failing tests**

Create `test/GearScoreTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.GearScore;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The gear score (B1 spec §2): the math against vanilla's, and the offense and defense of players. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GearScoreTests {
    private GearScoreTests() {}

    static final String ITEMS = "b1_items";

    static void near(GameTestHelper h, double expected, double actual, double eps, String what) {
        if (Math.abs(expected - actual) > eps) h.fail(what + ": expected " + expected + " but was " + actual);
    }

    private static AttributeModifier mod(String id, double amount, AttributeModifier.Operation op) {
        return new AttributeModifier(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id), amount, op);
    }

    /** The attribute formula is vanilla's: compared with a real AttributeInstance carrying the same modifiers. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void attributeValueFollowsVanilla(GameTestHelper h) {
        Holder<Attribute> attr = Attributes.ATTACK_DAMAGE;
        List<AttributeModifier> mods = List.of(
                mod("a", 7, AttributeModifier.Operation.ADD_VALUE),
                mod("b", 3, AttributeModifier.Operation.ADD_VALUE),
                mod("c", 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                mod("d", 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        AttributeInstance real = new AttributeInstance(attr, i -> {});
        real.setBaseValue(1);
        for (AttributeModifier m : mods) real.addTransientModifier(m);
        near(h, real.getValue(), GearScore.attributeValue(attr, 1, mods), 1e-9, "against AttributeInstance");
        near(h, 18.15, GearScore.attributeValue(attr, 1, mods), 1e-9, "(1+7+3) +50% of 11, then +10%");
        near(h, 1, GearScore.attributeValue(attr, 1, List.of()), 1e-9, "no modifiers");
        h.succeed();
    }

    /** The armor formula is vanilla's (CombatRules.getDamageAfterAbsorb for a hit without a weapon). */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void afterArmorFollowsVanilla(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        DamageSource src = p.damageSources().generic();
        double[][] cases = {{9, 20, 12}, {9, 0, 0}, {40, 24, 16}, {3, 30, 40}, {100, 20, 12}, {14.5, 26, 20}};
        for (double[] c : cases) {
            float vanilla = CombatRules.getDamageAfterAbsorb(p, (float) c[0], src, (float) c[1], (float) c[2]);
            near(h, vanilla, GearScore.afterArmor(c[0], c[1], c[2]), 1e-4, "hit " + c[0] + ", armor " + c[1] + ", toughness " + c[2]);
        }
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    /** Effective health: max health times hit over damage taken; Protection caps at 20 points as vanilla's. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void effectiveHealthOfTheNetheriteReference(GameTestHelper h) {
        // Netherite with Protection IV against a 9-damage hit: 9 x (1 - 18.2/25) = 2.448, x (1 - 16/25) = 0.88128.
        near(h, 180 / 0.88128, GearScore.effectiveHealth(20, 20, 12, 16, 9), 1e-6, "netherite, Protection IV");
        near(h, 20, GearScore.effectiveHealth(20, 0, 0, 0, 9), 1e-9, "no armor: just the health");
        near(h, GearScore.effectiveHealth(20, 0, 0, 20, 10), GearScore.effectiveHealth(20, 0, 0, 40, 10), 1e-9, "Protection caps at 20");
        near(h, 100, GearScore.effectiveHealth(20, 0, 0, 20, 10), 1e-9, "20 points: 80% less");
        near(h, 2.0 * GearScore.effectiveHealth(20, 20, 12, 16, 9), GearScore.effectiveHealth(40, 20, 12, 16, 9), 1e-9,
                "twice the health, twice the effective health");
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class GearScore`.

- [ ] **Step 3: Implement the math**

Create `boss/difficulty/GearScore.java`:

```java
package com.celestialascent.boss.difficulty;

import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.Collection;

/**
 * The gear score (B1 spec §2), taken per participant: offense, the best melee damage per second on the hotbar against
 * this boss, and defense, the effective health against the boss's typical hit. The mod's weakness and resistance
 * multipliers are left out (a player who brings the right element or tier never makes a boss tougher); ranged and magic
 * damage are not in attributes (the safety net covers them). The world-facing part comes with Task 4.
 */
public final class GearScore {
    private GearScore() {}

    /** Vanilla's attribute value (AttributeInstance.calculateValue): add, then multiply the base, then the total; sanitized. */
    public static double attributeValue(Holder<Attribute> attr, double base, Collection<AttributeModifier> mods) {
        double added = base;
        for (AttributeModifier m : mods) if (m.operation() == AttributeModifier.Operation.ADD_VALUE) added += m.amount();
        double total = added;
        for (AttributeModifier m : mods) if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) total += added * m.amount();
        for (AttributeModifier m : mods) if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) total *= 1 + m.amount();
        return attr.value().sanitizeValue(total);
    }

    /** Vanilla's armor formula (CombatRules.getDamageAfterAbsorb) for a hit without a weapon: the damage left. */
    public static double afterArmor(double damage, double armor, double toughness) {
        double f = 2 + toughness / 4;
        double effective = Mth.clamp(armor - damage / f, armor * 0.2, 20);
        return damage * (1 - effective / 25);
    }

    /**
     * Effective health against one hit: {@code maxHealth * hit / taken}, where {@code taken} is the hit after armor and
     * toughness, then after enchantment protection (vanilla's: capped at 20 points, 4 % each).
     */
    public static double effectiveHealth(double maxHealth, double armor, double toughness, double protection, double hit) {
        double taken = afterArmor(hit, armor, toughness) * (1 - Mth.clamp(protection, 0, 20) / 25);
        return taken <= 0 ? Double.POSITIVE_INFINITY : maxHealth * hit / taken;
    }
}
```

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_pure:'`
Expected: `All 9 required tests passed :)`.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/boss/difficulty/GearScore.java src/main/java/com/celestialascent/test/GearScoreTests.java
git commit -F - <<'EOF'
B1: gear score math (vanilla attribute and armor formulas, effective health)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 4: `GearScore` for players (offense and defense) and the test gear helper

**Files:**
- Modify: `boss/difficulty/GearScore.java` (replace the whole file)
- Create: `test/BenchGear.java`
- Test: `test/GearScoreTests.java` (add five tests)

Why the equipment is computed from the items: a mock player never ticks, so vanilla never applies its held item's and armor's attribute modifiers. `GearScore.withEquipment` takes the player's attribute modifiers, removes those its equipped items provide (by modifier id) and adds them back from the items, so a real player (modifiers applied) and a mock player (not applied) give the same value, and the candidate weapon can replace the main hand.

- [ ] **Step 1: Create the test gear helper**

Create `test/BenchGear.java` (the bench and the 1.1.0 copy use it too, so it uses nothing B1 adds except `BossReference` in Task 5):

```java
package com.celestialascent.test;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

/** Gear for test players and the fight bench: enchanted stacks, and equipment applied as a real player's tick would. */
public final class BenchGear {
    private BenchGear() {}

    /** A stack of an item id ("namespace:path") with one enchantment at a level (level 0: none). */
    public static ItemStack enchanted(ServerLevel level, String itemId, ResourceKey<Enchantment> enchantment, int lvl) {
        ItemStack s = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(itemId)));
        if (lvl > 0) s.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(enchantment), lvl);
        return s;
    }

    /** Applies every equipped item's attribute modifiers to the player's attributes (a mock player never ticks to do it). */
    public static void applyEquipment(ServerPlayer p) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack s = p.getItemBySlot(slot);
            if (s.isEmpty()) continue;
            s.forEachModifier(slot, (attr, mod) -> {
                AttributeInstance inst = p.getAttribute(attr);
                if (inst != null) inst.addOrUpdateTransientModifier(mod);
            });
        }
    }
}
```

- [ ] **Step 2: Write the failing tests**

Add to `test/GearScoreTests.java` (imports: `com.celestialascent.titans.Element`, `com.celestialascent.titans.FrostTitan`, `com.celestialascent.titans.MagmaTitan`, `com.celestialascent.titans.Titans`, `net.minecraft.world.effect.MobEffectInstance`, `net.minecraft.world.effect.MobEffects`, `net.minecraft.world.item.ItemStack`, `net.minecraft.world.item.Items`, `net.minecraft.world.item.enchantment.Enchantments`):

```java
    private static ServerPlayer bare(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.getInventory().clearContent();
        p.removeAllEffects();
        return p;
    }

    private static void done(GameTestHelper h, ServerPlayer p) {
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    /** Offense: the best melee damage per second on the hotbar, whichever slot is selected; the main inventory does not count. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void offenseTakesTheBestHotbarItem(GameTestHelper h) {
        ServerPlayer p = bare(h);
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        p.getInventory().setItem(0, new ItemStack(Items.WOODEN_SWORD));
        p.getInventory().setItem(4, BenchGear.enchanted(h.getLevel(), "minecraft:netherite_sword", Enchantments.SHARPNESS, 4));
        p.getInventory().setItem(9, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                ResourceLocation.parse("celestialascent:ascendant_sword")))); // main inventory, off the hotbar
        p.getInventory().selected = 0;
        near(h, 16.8, GearScore.offense(p, boss), 1e-3, "the netherite sword in slot 5 with Sharpness IV: (8 + 2.5) x 1.6");
        p.getInventory().setItem(4, ItemStack.EMPTY);
        near(h, 6.4, GearScore.offense(p, boss), 1e-3, "the wooden sword: 4 x 1.6");
        p.getInventory().clearContent();
        near(h, 4.0, GearScore.offense(p, boss), 1e-3, "an empty hotbar: the fist, 1 x 4");
        done(h, p);
    }

    /** Effects count (Strength); the mod's weakness and resistance multipliers do not (a titan weapon of either element). */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void offenseCountsEffectsNotTheModsCounters(GameTestHelper h) {
        ServerPlayer p = bare(h);
        FrostTitan frost = Titans.FROST_TITAN.get().create(h.getLevel());
        MagmaTitan magma = Titans.MAGMA_TITAN.get().create(h.getLevel());
        p.getInventory().setItem(0, BenchGear.enchanted(h.getLevel(), "minecraft:netherite_sword", Enchantments.SHARPNESS, 4));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 600, 0));
        near(h, 21.6, GearScore.offense(p, frost), 1e-3, "Strength I: (8 + 3 + 2.5) x 1.6");
        p.removeAllEffects();
        ItemStack frostSword = BenchGear.enchanted(h.getLevel(), "celestialascent:titan_sword", Enchantments.SHARPNESS, 0);
        frostSword.set(Titans.ELEMENT.get(), Element.FROST);
        p.getInventory().setItem(0, frostSword);
        near(h, 14.4, GearScore.offense(p, magma), 1e-3, "a frost titan sword against the Magma Titan (weak to it): 9 x 1.6");
        near(h, GearScore.offense(p, magma), GearScore.offense(p, frost), 1e-9, "the same against the Frost Titan (resists it)");
        done(h, p);
    }

    /** A real player's held item (its modifiers applied to the attribute) counts once, as on a mock player. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void offenseCountsTheHeldItemOnce(GameTestHelper h) {
        ServerPlayer p = bare(h);
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        p.getInventory().setItem(0, BenchGear.enchanted(h.getLevel(), "minecraft:netherite_sword", Enchantments.SHARPNESS, 4));
        p.getInventory().selected = 0;
        near(h, 16.8, GearScore.offense(p, boss), 1e-3, "before the modifiers are applied");
        BenchGear.applyEquipment(p);
        near(h, 8, p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE), 1e-6, "applied: 8 damage");
        near(h, 16.8, GearScore.offense(p, boss), 1e-3, "after: still once");
        done(h, p);
    }

    /** Defense: armor, toughness and Protection from the worn items, counted once also when applied. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void defenseCountsArmorToughnessAndProtection(GameTestHelper h) {
        ServerPlayer p = bare(h);
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(h.getLevel(), "minecraft:netherite_" + piece, Enchantments.PROTECTION, 4);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
        near(h, 20, GearScore.armor(p), 1e-6, "netherite armor points");
        near(h, 12, GearScore.toughness(p), 1e-6, "netherite toughness");
        near(h, 16, GearScore.protection(p, boss), 1e-6, "Protection IV on four pieces");
        near(h, 20, GearScore.maxHealth(p), 1e-6, "max health");
        near(h, 180 / 0.88128, GearScore.defense(p, boss, 9), 1e-3, "effective health against a 9-damage hit");
        BenchGear.applyEquipment(p);
        near(h, 20, GearScore.armor(p), 1e-6, "applied: still once");
        done(h, p);
    }

    /** Without armor the defense is the max health, Health Boost included. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void defenseWithoutArmorIsTheHealth(GameTestHelper h) {
        ServerPlayer p = bare(h);
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        near(h, 20, GearScore.defense(p, boss, 9), 1e-6, "bare");
        p.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, 600, 0));
        near(h, 24, GearScore.defense(p, boss, 9), 1e-6, "Health Boost I: 24");
        done(h, p);
    }
```

- [ ] **Step 3: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method offense(ServerPlayer, FrostTitan)` (and `armor`, `toughness`, `protection`, `maxHealth`, `defense`).

- [ ] **Step 4: Implement the player part**

Replace `boss/difficulty/GearScore.java` with:

```java
package com.celestialascent.boss.difficulty;

import com.celestialascent.boss.CelestialBoss;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The gear score (B1 spec §2), taken per participant: offense, the best melee damage per second on the hotbar against
 * this boss, and defense, the effective health against the boss's typical hit. The mod's weakness and resistance
 * multipliers, Celestial Oil and Starward are left out (a player who brings the right element or tier never makes a boss
 * tougher); ranged and magic damage are not in attributes (the safety net covers them).
 * <p>
 * Equipment is read from the items ({@link #withEquipment}), not from the attribute alone: a mock player never ticks, so
 * its items' modifiers are never applied, and the offense needs each hotbar item as if it were in the main hand.
 */
public final class GearScore {
    private GearScore() {}

    /** Vanilla's attribute value (AttributeInstance.calculateValue): add, then multiply the base, then the total; sanitized. */
    public static double attributeValue(Holder<Attribute> attr, double base, Collection<AttributeModifier> mods) {
        double added = base;
        for (AttributeModifier m : mods) if (m.operation() == AttributeModifier.Operation.ADD_VALUE) added += m.amount();
        double total = added;
        for (AttributeModifier m : mods) if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) total += added * m.amount();
        for (AttributeModifier m : mods) if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) total *= 1 + m.amount();
        return attr.value().sanitizeValue(total);
    }

    /** Vanilla's armor formula (CombatRules.getDamageAfterAbsorb) for a hit without a weapon: the damage left. */
    public static double afterArmor(double damage, double armor, double toughness) {
        double f = 2 + toughness / 4;
        double effective = Mth.clamp(armor - damage / f, armor * 0.2, 20);
        return damage * (1 - effective / 25);
    }

    /**
     * Effective health against one hit: {@code maxHealth * hit / taken}, where {@code taken} is the hit after armor and
     * toughness, then after enchantment protection (vanilla's: capped at 20 points, 4 % each).
     */
    public static double effectiveHealth(double maxHealth, double armor, double toughness, double protection, double hit) {
        double taken = afterArmor(hit, armor, toughness) * (1 - Mth.clamp(protection, 0, 20) / 25);
        return taken <= 0 ? Double.POSITIVE_INFINITY : maxHealth * hit / taken;
    }

    /**
     * An attribute of {@code e} with its current equipment, one slot ({@code replaced}, may be null) holding {@code with}
     * instead: the attribute's own modifiers (effects, other mods) minus those its equipped items provide (by id), plus
     * the items' modifiers for their slots. Equal to the attribute's value for a player whose equipment is applied.
     */
    public static double withEquipment(LivingEntity e, Holder<Attribute> attr, @Nullable EquipmentSlot replaced, ItemStack with) {
        AttributeInstance inst = e.getAttribute(attr);
        if (inst == null) return attr.value().getDefaultValue();
        Map<ResourceLocation, AttributeModifier> mods = new LinkedHashMap<>();
        for (AttributeModifier m : inst.getModifiers()) mods.put(m.id(), m);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            e.getItemBySlot(slot).forEachModifier(slot, (a, m) -> {
                if (a.value() == attr.value()) mods.remove(m.id());
            });
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack s = slot == replaced ? with : e.getItemBySlot(slot);
            s.forEachModifier(slot, (a, m) -> {
                if (a.value() == attr.value()) mods.put(m.id(), m);
            });
        }
        return attributeValue(attr, inst.getBaseValue(), mods.values());
    }

    /**
     * Melee damage per second with {@code weapon} in the main hand against {@code boss}: the attack damage the player would
     * have (effects included), plus the weapon's enchantment damage against this boss (vanilla's
     * EnchantmentHelper.modifyDamage: Sharpness, Smite, Celestial Bane), times the attack speed with it.
     */
    public static double offenseWith(Player p, CelestialBoss boss, ItemStack weapon) {
        double damage = withEquipment(p, Attributes.ATTACK_DAMAGE, EquipmentSlot.MAINHAND, weapon);
        double speed = withEquipment(p, Attributes.ATTACK_SPEED, EquipmentSlot.MAINHAND, weapon);
        if (boss.level() instanceof ServerLevel sl) {
            damage = EnchantmentHelper.modifyDamage(sl, weapon, boss, p.damageSources().playerAttack(p), (float) damage);
        }
        return damage * speed;
    }

    /** Offense: the best {@link #offenseWith} over the hotbar's slots (an empty slot is the fist). */
    public static double offense(Player p, CelestialBoss boss) {
        double best = 0;
        for (int i = 0; i < Inventory.getSelectionSize(); i++) best = Math.max(best, offenseWith(p, boss, p.getInventory().getItem(i)));
        return best;
    }

    public static double maxHealth(LivingEntity e) {
        return withEquipment(e, Attributes.MAX_HEALTH, null, ItemStack.EMPTY);
    }

    public static double armor(LivingEntity e) {
        return withEquipment(e, Attributes.ARMOR, null, ItemStack.EMPTY);
    }

    public static double toughness(LivingEntity e) {
        return withEquipment(e, Attributes.ARMOR_TOUGHNESS, null, ItemStack.EMPTY);
    }

    /** Enchantment protection points against a hit of this boss (vanilla's, Protection and the like; 0 off the server). */
    public static double protection(LivingEntity e, CelestialBoss boss) {
        return boss.level() instanceof ServerLevel sl ? EnchantmentHelper.getDamageProtection(sl, e, boss.damageSources().mobAttack(boss)) : 0;
    }

    /** Defense: the effective health against a hit of {@code hit} damage of this boss. */
    public static double defense(Player p, CelestialBoss boss, double hit) {
        return effectiveHealth(maxHealth(p), armor(p), toughness(p), protection(p, boss), hit);
    }
}
```

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_(pure|items):'`
Expected: `All 14 required tests passed :)`.

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/boss/difficulty/GearScore.java src/main/java/com/celestialascent/test/BenchGear.java src/main/java/com/celestialascent/test/GearScoreTests.java
git commit -F - <<'EOF'
B1: gear score of players (best hotbar melee DPS, effective health), read from the items

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 5: `BossReference`, the reference gear per boss

**Files:**
- Create: `boss/difficulty/BossReference.java`
- Modify: `boss/difficulty/GearScore.java` (add `referenceDefense`), `test/BenchGear.java` (add `equip`)
- Test: `test/BossReferenceTests.java`

The reference is the gear Celestial Ascent gives up to each boss: the weapons and the armor set of the tier before it. Titans: netherite, Sharpness IV, Protection IV. Empire (Sentinel Construct, Ender Colossus): Titan tier, its weapons infused with Frost (an element neither Empire boss is weak to). Stars (Seraph, Leviathan, Herald): Imperial. Void Sovereign: Stellar. From the Empire on Sharpness V; Protection stays IV, the highest level a survival player can get (see "Decisions" in Task 34). Weapons and armor at evolution stage I. `typicalHit` and `targetTicks` start as estimates (the median of each boss's damage constants; base health over the reference DPS after the boss's armor, with its weakness to the reference tier) and Task 21 replaces them with the survey and bench numbers.

- [ ] **Step 1: Write the failing tests**

Create `test/BossReferenceTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.GearScore;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** The reference gear table (B1 spec §2) against the real items: it fails when an item's stats drift from its row. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BossReferenceTests {
    private BossReferenceTests() {}

    static CelestialBoss create(GameTestHelper h, String boss) {
        return (CelestialBoss) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss))
                .create(h.getLevel());
    }

    private static void check(List<String> problems, String what, double row, double computed) {
        if (Math.abs(row - computed) > 1e-3) problems.add(what + ": row " + row + ", items " + computed);
    }

    /** Each row's numbers, computed from its items on a player (the computed value is the truth when they differ). */
    @GameTest(template = CoreTests.FLOOR, batch = GearScoreTests.ITEMS)
    public static void referenceRowsMatchTheRealItems(GameTestHelper h) {
        List<String> problems = new ArrayList<>();
        for (BossReference.Row row : BossReference.ROWS) {
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            BenchGear.equip(p, row);
            CelestialBoss boss = create(h, row.boss());
            check(problems, row.boss() + " offense", row.offense(), GearScore.offense(p, boss));
            check(problems, row.boss() + " armor", row.armorPoints(), GearScore.armor(p));
            check(problems, row.boss() + " toughness", row.toughness(), GearScore.toughness(p));
            check(problems, row.boss() + " protection", row.protectionPoints(), GearScore.protection(p, boss));
            check(problems, row.boss() + " health", BossReference.BASE_HEALTH, GearScore.maxHealth(p));
            h.getLevel().getServer().getPlayerList().remove(p);
        }
        CoreTests.eq(h, List.of(), problems, "reference rows that drifted from their items");
        h.succeed();
    }

    /** One row per boss in ladder order; every item and boss it names exists. */
    @GameTest(template = CoreTests.FLOOR, batch = GearScoreTests.ITEMS)
    public static void referenceCoversTheTenBosses(GameTestHelper h) {
        CoreTests.eq(h, List.of("frost_titan", "tide_titan", "storm_titan", "magma_titan", "sentinel_construct", "ender_colossus",
                "astral_seraph", "nebula_leviathan", "sun_herald", "void_sovereign"), BossReference.BOSSES, "the ladder");
        CoreTests.eq(h, BossReference.BOSSES, BossReference.ROWS.stream().map(BossReference.Row::boss).toList(), "one row each, in order");
        for (BossReference.Row row : BossReference.ROWS) {
            h.assertTrue(BuiltInRegistries.ENTITY_TYPE.containsKey(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, row.boss())),
                    "a boss " + row.boss());
            for (String id : row.weapons()) h.assertTrue(BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(id)), "an item " + id);
            for (String id : row.armor()) h.assertTrue(BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(id)), "an item " + id);
            h.assertTrue(row.typicalHit() > 0 && row.targetTicks() > 0, row.boss() + " has a typical hit and a target length");
        }
        h.assertTrue(BossReference.row("no_such_boss") == null, "no row for an unknown boss");
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class BossReference`.

- [ ] **Step 3: Implement the table**

Create `boss/difficulty/BossReference.java`:

```java
package com.celestialascent.boss.difficulty;

import java.util.List;

/**
 * The gear Celestial Ascent gives up to each boss (B1 spec §2), the reference the gear scaling compares players with:
 * the weapons and the armor set of the tier before the boss, at evolution stage I. Titans: netherite, Sharpness IV,
 * Protection IV. From the Empire on: Sharpness V, Protection IV (the highest a survival player gets). Each row names its
 * items and enchantments, so BossReferenceTests computes the same numbers from the real items and fails when the table
 * drifts. Pure data with no registry access: the 1.1.0 bench copy (plan Task 22) compiles it unchanged.
 */
public final class BossReference {
    private BossReference() {}

    /** The ten bosses in ladder order (the config's per-boss sections follow it). B3's final boss adds its own row. */
    public static final List<String> BOSSES = List.of("frost_titan", "tide_titan", "storm_titan", "magma_titan",
            "sentinel_construct", "ender_colossus", "astral_seraph", "nebula_leviathan", "sun_herald", "void_sovereign");

    /** A player's max health without bonuses: the reference's. */
    public static final double BASE_HEALTH = 20;

    /**
     * @param boss             the boss's id path
     * @param weapons          item ids on the reference hotbar (the best melee DPS of them counts)
     * @param element          the titan element its weapons are infused with ("frost"), or null
     * @param sharpness        Sharpness level of every weapon
     * @param armor            the four armor item ids
     * @param protection       Protection level of every armor piece
     * @param offense          the best melee damage per second of the weapons, enchantments included (GearScore.offense)
     * @param armorPoints      the set's armor attribute
     * @param toughness        the set's armor toughness
     * @param protectionPoints the set's enchantment protection points (4 per Protection IV piece)
     * @param typicalHit       the median of the boss's single hits at damage x1 (the attack survey, plan Task 21)
     * @param targetTicks      its Standard fight length at reference gear, in ticks it can be hurt (the fight bench)
     */
    public record Row(String boss, List<String> weapons, String element, int sharpness, List<String> armor, int protection,
                      double offense, double armorPoints, double toughness, double protectionPoints, double typicalHit,
                      int targetTicks) {}

    private static final List<String> NETHERITE_WEAPONS = List.of("minecraft:netherite_sword", "minecraft:netherite_axe");
    private static final List<String> NETHERITE_ARMOR = List.of("minecraft:netherite_helmet", "minecraft:netherite_chestplate",
            "minecraft:netherite_leggings", "minecraft:netherite_boots");

    private static List<String> weapons(String set) {
        return List.of("celestialascent:" + set + "_sword", "celestialascent:" + set + "_battleaxe");
    }

    private static List<String> armor(String set) {
        return List.of("celestialascent:" + set + "_helmet", "celestialascent:" + set + "_chestplate",
                "celestialascent:" + set + "_leggings", "celestialascent:" + set + "_boots");
    }

    private static Row titan(String boss, double typicalHit, int targetTicks) {
        return new Row(boss, NETHERITE_WEAPONS, null, 4, NETHERITE_ARMOR, 4, 16.8, 20, 12, 16, typicalHit, targetTicks);
    }

    private static Row tier(String boss, String set, String element, double offense, double armor, double toughness,
                            double typicalHit, int targetTicks) {
        return new Row(boss, weapons(set), element, 5, armor(set), 4, offense, armor, toughness, 16, typicalHit, targetTicks);
    }

    /** Typical hits and target lengths: estimates until plan Task 21 measures them (BALANCE.md has the numbers). */
    public static final List<Row> ROWS = List.of(
            titan("frost_titan", 9.0, 860),
            titan("tide_titan", 9.0, 980),
            titan("storm_titan", 12.0, 940),
            titan("magma_titan", 13.0, 1800),
            tier("sentinel_construct", "titan", "frost", 19.2, 24, 16, 10.0, 640),
            tier("ender_colossus", "titan", "frost", 19.2, 24, 16, 12.0, 3080),
            tier("astral_seraph", "imperial", null, 20.8, 26, 20, 12.0, 1700),
            tier("nebula_leviathan", "imperial", null, 20.8, 26, 20, 14.0, 2420),
            tier("sun_herald", "imperial", null, 20.8, 26, 20, 14.5, 3740),
            tier("void_sovereign", "stellar", null, 22.4, 28, 24, 12.0, 8940));

    /** The row of a boss by its id path, or null: a boss without a row gets no gear scaling and no safety net. */
    public static Row row(String boss) {
        for (Row r : ROWS) if (r.boss().equals(boss)) return r;
        return null;
    }
}
```

Add to `boss/difficulty/GearScore.java`, after `defense`:

```java
    /** The reference's defense against a hit of {@code hit}: the row's armor on a player with {@link BossReference#BASE_HEALTH}. */
    public static double referenceDefense(BossReference.Row row, double hit) {
        return effectiveHealth(BossReference.BASE_HEALTH, row.armorPoints(), row.toughness(), row.protectionPoints(), hit);
    }
```

Add to `test/BenchGear.java` (imports: `com.celestialascent.boss.difficulty.BossReference`, `com.celestialascent.titans.Element`, `com.celestialascent.titans.Titans`, `net.minecraft.world.item.enchantment.Enchantments`, `java.util.Locale`):

```java
    /**
     * Gives a player a reference row's gear: its weapons on the hotbar from slot 0 (infused with the row's element, with
     * its Sharpness), slot 0 selected, its armor worn (with its Protection), and applies the equipment.
     */
    public static void equip(ServerPlayer p, BossReference.Row row) {
        ServerLevel level = p.serverLevel();
        p.getInventory().clearContent();
        for (int i = 0; i < row.weapons().size(); i++) {
            ItemStack s = enchanted(level, row.weapons().get(i), Enchantments.SHARPNESS, row.sharpness());
            if (row.element() != null) s.set(Titans.ELEMENT.get(), Element.valueOf(row.element().toUpperCase(Locale.ROOT)));
            p.getInventory().setItem(i, s);
        }
        p.getInventory().selected = 0;
        for (String id : row.armor()) {
            ItemStack s = enchanted(level, id, Enchantments.PROTECTION, row.protection());
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
        applyEquipment(p);
    }
```

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_items:'`
Expected: `All 7 required tests passed :)`. If `referenceRowsMatchTheRealItems` reports a drift, the items are the truth: put the computed value into the row (the hand-computed values above assume the item stats in `SetId`/`WeaponTier` as of `16bd7fd5`) and say so in the commit message.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/boss/difficulty/BossReference.java src/main/java/com/celestialascent/boss/difficulty/GearScore.java src/main/java/com/celestialascent/test/BenchGear.java src/main/java/com/celestialascent/test/BossReferenceTests.java
git commit -F - <<'EOF'
B1: reference gear per boss, checked against the real items

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 6: `GearScaling`, multipliers, clamps and the ratchet

**Files:**
- Create: `boss/difficulty/GearScaling.java`
- Test: `test/GearScalingTests.java`

- [ ] **Step 1: Write the failing tests**

Create `test/GearScalingTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.GearScaling;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Gear scaling (B1 spec §2): the formulas, the clamps, only up, the ratchet and a player leaving. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GearScalingTests {
    private GearScalingTests() {}

    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void multiplierFormulasAndClamps(GameTestHelper h) {
        TuningTests.near(h, 1.31, GearScaling.health(1.62, 0.5), "1 + 0.62 x 0.5");
        TuningTests.near(h, 1.18, GearScaling.damage(1.36, 0.5), "1 + 0.36 x 0.5");
        TuningTests.near(h, 1.0, GearScaling.health(0.4, 1.0), "weaker gear never makes it weaker");
        TuningTests.near(h, 4.0, GearScaling.health(10, 1.0), "health clamps at 4");
        TuningTests.near(h, 2.5, GearScaling.damage(10, 1.0), "damage clamps at 2.5");
        TuningTests.near(h, 1.0, GearScaling.health(3, 0), "strength 0: off");
        TuningTests.near(h, 1.0, GearScaling.health(Double.POSITIVE_INFINITY, 1), "a non-finite ratio counts as 1");
        h.succeed();
    }

    /** Each player counts with the best ratios shown in the fight; the mean is over the players present. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void ratchetKeepsEachPlayersBest(GameTestHelper h) {
        GearScaling g = new GearScaling();
        g.observe(A, new GearScaling.Ratios(1.0, 1.2));
        g.observe(A, new GearScaling.Ratios(1.6, 0.9));
        CoreTests.eq(h, new GearScaling.Ratios(1.6, 1.2), g.best(A), "the best of each");
        g.observe(B, new GearScaling.Ratios(1.2, 1.0));
        GearScaling.Multipliers m = g.multipliers(List.of(A, B), 1.0);
        TuningTests.near(h, 1.4, m.health(), "mean offense 1.4");
        TuningTests.near(h, 1.1, m.damage(), "mean defense 1.1");
        h.succeed();
    }

    /** A player who leaves drops out of the mean; coming back, they count with their best again. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void leaverDropsOutOfTheMean(GameTestHelper h) {
        GearScaling g = new GearScaling();
        g.observe(A, new GearScaling.Ratios(1.6, 1.2));
        g.observe(B, new GearScaling.Ratios(1.2, 1.0));
        GearScaling.Multipliers onlyB = g.multipliers(List.of(B), 1.0);
        TuningTests.near(h, 1.2, onlyB.health(), "B alone");
        TuningTests.near(h, 1.0, onlyB.damage(), "B alone");
        TuningTests.near(h, 1.4, g.multipliers(List.of(A, B), 1.0).health(), "A is back with its best");
        CoreTests.eq(h, GearScaling.Multipliers.NONE, g.multipliers(List.of(), 1.0), "nobody present");
        CoreTests.eq(h, GearScaling.Multipliers.NONE, new GearScaling().multipliers(List.of(A), 1.0), "nobody observed");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void ratchetSavesAndLoads(GameTestHelper h) {
        GearScaling g = new GearScaling();
        g.observe(A, new GearScaling.Ratios(1.6, 1.2));
        g.observe(B, new GearScaling.Ratios(0.8, 1.4));
        GearScaling copy = new GearScaling();
        copy.load(g.save());
        CoreTests.eq(h, g.best(A), copy.best(A), "A");
        CoreTests.eq(h, g.best(B), copy.best(B), "B");
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class GearScaling`.

- [ ] **Step 3: Implement**

Create `boss/difficulty/GearScaling.java`:

```java
package com.celestialascent.boss.difficulty;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Gear scaling (B1 spec §2). The participants' gear ratios to the boss's reference ({@link GearScore},
 * {@link BossReference}) become a health and a damage multiplier:
 * <pre>
 * health = clamp(1 + (mean offense ratio - 1) x strength, 1, 4)
 * damage = clamp(1 + (mean defense ratio - 1) x strength, 1, 2.5)
 * </pre>
 * Only up: gear below the reference never makes a boss weaker than its preset. The ratchet: within one fight (one boss
 * entity, saved with it) each player counts with the highest ratios they have shown, so starting with a weak weapon and
 * switching later doesn't help; a player who leaves drops out of the mean.
 */
public final class GearScaling {
    public static final double MAX_HEALTH = 4.0, MAX_DAMAGE = 2.5;

    /** A player's gear divided by the reference (times the boss's referenceGear). */
    public record Ratios(double offense, double defense) {
        public Ratios max(Ratios o) {
            return new Ratios(Math.max(offense, o.offense), Math.max(defense, o.defense));
        }
    }

    public record Multipliers(double health, double damage) {
        public static final Multipliers NONE = new Multipliers(1, 1);
    }

    private final Map<UUID, Ratios> best = new HashMap<>();

    public static double health(double meanOffense, double strength) {
        return Mth.clamp(1 + (finiteOrOne(meanOffense) - 1) * strength, 1, MAX_HEALTH);
    }

    public static double damage(double meanDefense, double strength) {
        return Mth.clamp(1 + (finiteOrOne(meanDefense) - 1) * strength, 1, MAX_DAMAGE);
    }

    /** Records what a player shows now; returns their best so far (the ratchet). */
    public Ratios observe(UUID player, Ratios now) {
        return best.merge(player, new Ratios(finiteOrOne(now.offense()), finiteOrOne(now.defense())), Ratios::max);
    }

    /** A player's best ratios in this fight, or null if never seen. */
    public Ratios best(UUID player) {
        return best.get(player);
    }

    /** The multipliers for the players present (their best ratios); none for nobody or strength 0. */
    public Multipliers multipliers(Collection<UUID> present, double strength) {
        double off = 0, def = 0;
        int n = 0;
        for (UUID id : present) {
            Ratios r = best.get(id);
            if (r == null) continue;
            off += r.offense();
            def += r.defense();
            n++;
        }
        if (n == 0 || strength <= 0) return Multipliers.NONE;
        return new Multipliers(health(off / n, strength), damage(def / n, strength));
    }

    public CompoundTag save() {
        ListTag list = new ListTag();
        best.forEach((id, r) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("Id", id);
            t.putDouble("Offense", r.offense());
            t.putDouble("Defense", r.defense());
            list.add(t);
        });
        CompoundTag tag = new CompoundTag();
        tag.put("Players", list);
        return tag;
    }

    public void load(CompoundTag tag) {
        best.clear();
        for (Tag t : tag.getList("Players", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (c.hasUUID("Id")) best.put(c.getUUID("Id"), new Ratios(c.getDouble("Offense"), c.getDouble("Defense")));
        }
    }

    private static double finiteOrOne(double v) {
        return Double.isFinite(v) ? v : 1;
    }
}
```

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_pure:'`
Expected: `All 13 required tests passed :)`.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/boss/difficulty/GearScaling.java src/main/java/com/celestialascent/test/GearScalingTests.java
git commit -F - <<'EOF'
B1: gear scaling multipliers, clamps and the per-fight ratchet

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 7: `FightPace`, the safety net's window

**Files:**
- Create: `boss/difficulty/FightPace.java`
- Test: `test/FightPaceTests.java`

- [ ] **Step 1: Write the failing tests**

Create `test/FightPaceTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.FightPace;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The safety net's window (B1 spec §2): a share of health per 100 ticks, sliding. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FightPaceTests {
    private FightPaceTests() {}

    /** The spec's example: a 180 s target at 40 % is 72 s, so about 6.9 % in any 5 s. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void windowShareFromTheMinimumFight(GameTestHelper h) {
        CoreTests.eq(h, 1440, FightPace.minFightTicks(3600, 0.4), "72 s");
        TuningTests.near(h, 100.0 / 1440, FightPace.windowShare(1440), "6.9 % per window");
        CoreTests.eq(h, 0, FightPace.minFightTicks(3600, 0), "no share, no minimum");
        h.assertTrue(Double.isInfinite(FightPace.windowShare(0)), "no minimum, no cap");
        h.assertTrue(new FightPace().allowed(0, Double.POSITIVE_INFINITY) == Float.MAX_VALUE, "no cap allows anything");
        h.succeed();
    }

    /** A turret-like source is held to the share in every window; a short burst gets through whole. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void steadySourceIsCappedButABurstIsNot(GameTestHelper h) {
        FightPace pace = new FightPace();
        double share = 0.10;
        float total = 0, worst = 0;
        for (long t = 0; t <= 300; t += 5) {
            float dealt = Math.min(0.03f, pace.allowed(t, share));
            pace.record(t, dealt);
            total += dealt;
            worst = Math.max(worst, pace.lostIn(t));
        }
        h.assertTrue(worst <= 0.1f + 1e-6f, "never more than the share in a window: " + worst);
        h.assertTrue(total >= 0.3f - 1e-4f && total <= 0.4f, "about 0.1 per 100 ticks over 300 ticks, not 1.83: " + total);
        FightPace burst = new FightPace();
        h.assertTrue(burst.allowed(0, share) >= 0.04f, "the first hit of a burst");
        burst.record(0, 0.04f);
        h.assertTrue(burst.allowed(10, share) >= 0.04f, "the second gets through too");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void oldLossesLeaveTheWindow(GameTestHelper h) {
        FightPace pace = new FightPace();
        pace.record(0, 0.1f);
        pace.record(5, 0.02f);
        pace.record(5, 0.02f);
        TuningTests.near(h, 0.14f, pace.lostIn(5), "losses of one tick add");
        TuningTests.near(h, 0.14f, pace.lostIn(99), "still in the window at 99");
        TuningTests.near(h, 0.04f, pace.lostIn(100), "tick 0 left at 100");
        TuningTests.near(h, 0f, pace.lostIn(105), "all gone at 105");
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class FightPace`.

- [ ] **Step 3: Implement**

Create `boss/difficulty/FightPace.java`:

```java
package com.celestialascent.boss.difficulty;

import java.util.Arrays;

/**
 * The safety net's window (B1 spec §2): a boss can't die faster than its target length times {@code minFightShare}. In
 * any {@link #WINDOW} ticks it loses at most {@code WINDOW / minFightTicks} of its effective max health: short bursts
 * get through, sustained melting doesn't. Shares of max health, so a rescale (players arriving or leaving) changes
 * nothing already recorded. A ring buffer by game time, as the poise's.
 */
public final class FightPace {
    /** The window in ticks (5 s). */
    public static final int WINDOW = 100;
    /** Ticks between two shimmers of a boss that holds damage back. */
    public static final int SHIMMER_EVERY = 10;

    private final float[] lost = new float[WINDOW];
    private final long[] at = new long[WINDOW];

    public FightPace() {
        clear();
    }

    /** The minimum fight length in ticks: target x share, rounded; 0 (no safety net) for no share or no target. */
    public static int minFightTicks(int targetTicks, double minFightShare) {
        return minFightShare <= 0 || targetTicks <= 0 ? 0 : (int) Math.round(targetTicks * minFightShare);
    }

    /** The share of max health a boss may lose per window; infinite (no cap) without a minimum fight length. */
    public static double windowShare(int minFightTicks) {
        return minFightTicks <= 0 ? Double.POSITIVE_INFINITY : (double) WINDOW / minFightTicks;
    }

    /** Records a share of max health lost on game tick {@code now}. */
    public void record(long now, float share) {
        if (share <= 0) return;
        int slot = (int) Math.floorMod(now, (long) WINDOW);
        if (at[slot] != now) {
            at[slot] = now;
            lost[slot] = 0;
        }
        lost[slot] += share;
    }

    /** The share lost in the last {@link #WINDOW} ticks, this one included. */
    public float lostIn(long now) {
        float sum = 0;
        for (int i = 0; i < WINDOW; i++) if (at[i] <= now && now - at[i] < WINDOW) sum += lost[i];
        return sum;
    }

    /** How much more may be lost now; {@link Float#MAX_VALUE} without a cap. */
    public float allowed(long now, double windowShare) {
        if (Double.isInfinite(windowShare)) return Float.MAX_VALUE;
        return (float) Math.max(0, windowShare - lostIn(now));
    }

    public void clear() {
        Arrays.fill(at, Long.MIN_VALUE / 2);
        Arrays.fill(lost, 0);
    }
}
```

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_pure:'`
Expected: `All 16 required tests passed :)`.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/boss/difficulty/FightPace.java src/main/java/com/celestialascent/test/FightPaceTests.java
git commit -F - <<'EOF'
B1: the safety net's sliding 100-tick window

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 8: `ScalingNotice`, when the chat line goes out

**Files:**
- Create: `boss/difficulty/ScalingNotice.java`
- Test: `test/ScalingNoticeTests.java`

- [ ] **Step 1: Write the failing tests**

Create `test/ScalingNoticeTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.ScalingNotice;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The chat line's thresholds (B1 spec §3): first above x1.05, then on a change of more than 0.1. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ScalingNoticeTests {
    private ScalingNoticeTests() {}

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void chatLineThresholds(GameTestHelper h) {
        ScalingNotice n = new ScalingNotice();
        h.assertFalse(n.update(1.0, 1.0), "no scaling: nothing to say");
        h.assertFalse(n.update(1.04, 1.05), "x1.05 is not above x1.05");
        h.assertTrue(n.update(1.06, 1.0), "the scaling first applies");
        h.assertFalse(n.update(1.15, 1.0), "a change of 0.09: quiet");
        h.assertTrue(n.update(1.17, 1.0), "a change of 0.11 since the last line");
        h.assertTrue(n.update(1.17, 1.12), "the damage changed by 0.12");
        h.assertFalse(n.update(1.0, 1.0), "dropping back to x1 says nothing");
        h.assertTrue(n.update(1.3, 1.0), "rising again past the last line by more than 0.1");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void decimalIsTranslatable(GameTestHelper h) {
        CoreTests.eq(h, List.of(1, 6), args(ScalingNotice.decimal(1.649)), "x1.6");
        CoreTests.eq(h, List.of(2, 0), args(ScalingNotice.decimal(2.0)), "x2.0");
        CoreTests.eq(h, List.of(1, 3), args(ScalingNotice.decimal(1.25)), "x1.3 (half up)");
        h.succeed();
    }

    private static List<Object> args(Component c) {
        TranslatableContents t = (TranslatableContents) c.getContents();
        if (!t.getKey().equals("message.celestialascent.decimal")) throw new IllegalStateException(t.getKey());
        return List.of(t.getArgs());
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class ScalingNotice`.

- [ ] **Step 3: Implement**

Create `boss/difficulty/ScalingNotice.java`:

```java
package com.celestialascent.boss.difficulty;

import net.minecraft.network.chat.Component;

/**
 * When the participants hear that a boss adapts to their gear (B1 spec §3): the first time a multiplier is above
 * {@link #SHOW_ABOVE}, then whenever one changed by more than {@link #CHANGE} since the last line, and only while one is
 * above {@link #SHOW_ABOVE}. One per boss (per fight); {@code showScaling = false} turns the line off.
 */
public final class ScalingNotice {
    public static final double SHOW_ABOVE = 1.05, CHANGE = 0.1;

    private boolean shown;
    private double health = 1, damage = 1;

    /** Whether to send the line for these multipliers now; remembers what it said. */
    public boolean update(double h, double d) {
        if (Math.max(h, d) <= SHOW_ABOVE) return false;
        if (shown && Math.abs(h - health) <= CHANGE && Math.abs(d - damage) <= CHANGE) return false;
        shown = true;
        health = h;
        damage = d;
        return true;
    }

    /** A multiplier with one decimal in the reader's language ("1.6", "1,6"): message.celestialascent.decimal. */
    public static Component decimal(double v) {
        long tenths = Math.round(v * 10);
        return Component.translatable("message.celestialascent.decimal", (int) (tenths / 10), (int) (tenths % 10));
    }
}
```

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_pure:'`
Expected: `All 18 required tests passed :)`.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/boss/difficulty/ScalingNotice.java src/main/java/com/celestialascent/test/ScalingNoticeTests.java
git commit -F - <<'EOF'
B1: when the chat line about a boss adapting goes out

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 2: config and tuning

### Task 9: The config sections and `BossTuning.forBoss`

**Files:**
- Modify: `core/ModConfig.java` (the `bosses` section), `boss/difficulty/BossTuning.java` (add `forBoss`)
- Test: `test/TuningTests.java` (three tests)

The config today has EN comments only; the spec asks for EN and DE. New and changed options get both, each DE line starting `DE: ` (one comment block, EN lines first). The other sections keep their comments.

- [ ] **Step 1: Write the failing tests**

Add to `test/TuningTests.java` (imports: `com.celestialascent.boss.difficulty.BossReference`, `com.celestialascent.core.ModConfig`, `com.electronwill.nightconfig.core.CommentedConfig`, `com.electronwill.nightconfig.toml.TomlParser`, `net.minecraft.gametest.framework.AfterBatch`, `net.minecraft.server.level.ServerLevel`, `net.neoforged.neoforge.common.ModConfigSpec`):

```java
    static final String CONFIG = "b1_config";

    /** A config file from before B1 has no preset: it reads as Standard and keeps its own values. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void oldConfigWithoutPresetReadsStandard(GameTestHelper h) {
        CommentedConfig cfg = new TomlParser().parse(
                "[bosses]\nhealthMultiplier = 2.0\ndamageMultiplier = 1.5\nscalePerPlayer = 0.5\nlootShare = 0.05\n");
        h.assertFalse(ModConfig.SPEC.isCorrect(cfg), "the old file lacks the new keys");
        ModConfig.SPEC.correct(cfg);
        CoreTests.eq(h, "standard", cfg.get("bosses.preset"), "no preset reads as standard");
        CoreTests.eq(h, 2.0, cfg.get("bosses.healthMultiplier"), "its own health multiplier stays");
        CoreTests.eq(h, 1.5, cfg.get("bosses.damageMultiplier"), "its own damage multiplier stays");
        CoreTests.eq(h, -1.0, cfg.get("bosses.frost_titan.damageMultiplier"), "a new boss section takes the preset's value");
        CoreTests.eq(h, true, cfg.get("bosses.showScaling"), "the chat line is on");
        h.succeed();
    }

    /** One section per boss, in ladder order. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void configHasASectionPerBoss(GameTestHelper h) {
        CoreTests.eq(h, BossReference.BOSSES, List.copyOf(ModConfig.BOSS_SECTIONS.keySet()), "the sections");
        h.succeed();
    }

    /** Values set in the config reach the resolver: the preset, a boss's own section, the fall-through of the others. */
    @GameTest(template = CoreTests.FLOOR, batch = CONFIG, timeoutTicks = 100)
    public static void configReachesTheResolver(GameTestHelper h) {
        ModConfigSpec.DoubleValue frostDamage = ModConfig.BOSS_SECTIONS.get("frost_titan").damage();
        double global = ModConfig.BOSS_DAMAGE_MULT.get(), globalHealth = ModConfig.BOSS_HEALTH_MULT.get();
        try {
            ModConfig.BOSS_PRESET.set("finale");
            frostDamage.set(2.0);
            BossTuning frost = BossTuning.forBoss("frost_titan"), tide = BossTuning.forBoss("tide_titan");
            CoreTests.eq(h, Preset.FINALE, frost.preset(), "the preset");
            near(h, 2.0 * global, frost.damage(), "the frost titan's own damage");
            near(h, 1.5 * global, tide.damage(), "the tide titan falls through to finale");
            near(h, 1.25 * globalHealth, tide.health(), "finale health");
            near(h, 1.5 * global, BossTuning.forBoss(null).damage(), "no boss: the preset and the global options");
        } finally {
            restoreConfig(h.getLevel());
        }
        CoreTests.eq(h, Preset.STANDARD, BossTuning.forBoss("frost_titan").preset(), "restored");
        h.succeed();
    }

    @AfterBatch(batch = CONFIG)
    public static void restoreConfig(ServerLevel level) {
        ModConfig.BOSS_PRESET.set(Preset.STANDARD.id);
        ModConfig.BOSS_SECTIONS.get("frost_titan").damage().set(-1.0);
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... variable BOSS_SECTIONS` (and `BOSS_PRESET`, `forBoss`).

- [ ] **Step 3: Extend the config**

In `core/ModConfig.java` add the imports `com.celestialascent.boss.difficulty.BossReference`, `com.celestialascent.boss.difficulty.Preset`, `java.util.Collections`, `java.util.LinkedHashMap`, `java.util.Map`, and these fields after `BOSS_LOOT_SHARE`:

```java
    /** relaxed, standard or finale (Preset); read through BossTuning.forBoss. */
    public static final ModConfigSpec.ConfigValue<String> BOSS_PRESET;
    public static final ModConfigSpec.BooleanValue BOSS_SHOW_SCALING;

    /** One boss's own section ([bosses.&lt;id&gt;]); -1 takes the preset's value. */
    public record BossSection(ModConfigSpec.DoubleValue health, ModConfigSpec.DoubleValue damage, ModConfigSpec.DoubleValue attackPace,
                              ModConfigSpec.DoubleValue gearScaling, ModConfigSpec.DoubleValue minFightShare,
                              ModConfigSpec.DoubleValue referenceGear) {}

    /** The per-boss sections by boss id path, in ladder order (BossReference.BOSSES). */
    public static final Map<String, BossSection> BOSS_SECTIONS;
```

Replace the block from `b.push("bosses");` to its `b.pop();` with:

```java
        b.push("bosses");
        BOSS_PRESET = b.comment(
                        "Boss difficulty for the whole server: relaxed, standard or finale (Modpack Finale). Standard is the default.",
                        "Relaxed: 70% health and damage, more time between attacks, no gear scaling, no minimum fight length.",
                        "Finale: 125% health, 150% damage, less time between attacks, full gear scaling, a minimum fight length of 70%.",
                        "DE: Bossschwierigkeit für den ganzen Server: relaxed, standard oder finale (Modpack-Finale). Standard ist voreingestellt.",
                        "DE: Relaxed: 70 % Leben und Schaden, mehr Zeit zwischen den Angriffen, keine Ausrüstungsanpassung, keine Mindestkampfdauer.",
                        "DE: Finale: 125 % Leben, 150 % Schaden, weniger Zeit zwischen den Angriffen, volle Ausrüstungsanpassung, Mindestkampfdauer 70 %.")
                .defineInList("preset", Preset.STANDARD.id, Preset.ids());
        BOSS_HEALTH_MULT = b.comment("Multiplier for every boss's base health, on top of the preset",
                        "DE: Multiplikator für die Grundlebenspunkte aller Bosse, zusätzlich zur Voreinstellung")
                .defineInRange("healthMultiplier", 1.0, 0.1, 20.0);
        BOSS_DAMAGE_MULT = b.comment("Multiplier for every boss's damage (its minions and projectiles too), on top of the preset",
                        "DE: Multiplikator für den Schaden aller Bosse (auch ihrer Schergen und Geschosse), zusätzlich zur Voreinstellung")
                .defineInRange("damageMultiplier", 1.0, 0.1, 20.0);
        BOSS_SCALE_PER_PLAYER = b.comment("Extra max health per additional player within 64 blocks (0.5 = +50% each); the preset multiplies it",
                        "DE: Zusätzliche Lebenspunkte je weiterem Spieler im Umkreis von 64 Blöcken (0,5 = je +50 %); die Voreinstellung multipliziert das")
                .defineInRange("scalePerPlayer", 0.5, 0.0, 5.0);
        BOSS_LOOT_SHARE = b.comment("Fraction of a boss's max health a player must deal to receive loot",
                        "DE: Anteil der maximalen Lebenspunkte eines Bosses, den ein Spieler als Schaden verursachen muss, um Beute zu erhalten")
                .defineInRange("lootShare", 0.05, 0.0, 1.0);
        BOSS_SHOW_SCALING = b.comment("Tell the players in chat when a boss adapts to their gear",
                        "DE: Den Spielern im Chat sagen, wenn sich ein Boss an ihre Ausrüstung anpasst")
                .define("showScaling", true);
        Map<String, BossSection> sections = new LinkedHashMap<>();
        for (String id : BossReference.BOSSES) {
            b.comment("Values for this boss only; -1 takes the preset's value",
                    "DE: Werte nur für diesen Boss; -1 übernimmt den Wert der Voreinstellung").push(id);
            sections.put(id, new BossSection(
                    b.comment("Health multiplier instead of the preset's (the global healthMultiplier still applies)",
                                    "DE: Lebensmultiplikator statt dem der Voreinstellung (der globale healthMultiplier gilt weiter)")
                            .defineInRange("healthMultiplier", -1.0, -1.0, 20.0),
                    b.comment("Damage multiplier instead of the preset's (the global damageMultiplier still applies)",
                                    "DE: Schadensmultiplikator statt dem der Voreinstellung (der globale damageMultiplier gilt weiter)")
                            .defineInRange("damageMultiplier", -1.0, -1.0, 20.0),
                    b.comment("Multiplies the time between its attacks (0.8 = 20% less); windups and warnings never change",
                                    "DE: Multipliziert die Zeit zwischen seinen Angriffen (0,8 = 20 % weniger); Ausholen und Warnungen bleiben gleich")
                            .defineInRange("attackPace", -1.0, -1.0, 4.0),
                    b.comment("How strongly it adapts to the players' gear, 0 (off) to 1",
                                    "DE: Wie stark er sich an die Ausrüstung der Spieler anpasst, 0 (aus) bis 1")
                            .defineInRange("gearScaling", -1.0, -1.0, 1.0),
                    b.comment("Share of its target fight length it lasts at least, 0 to 1 (0 = off)",
                                    "DE: Anteil seiner Ziel-Kampfdauer, den er mindestens hält, 0 bis 1 (0 = aus)")
                            .defineInRange("minFightShare", -1.0, -1.0, 1.0),
                    b.comment("Multiplies the gear it expects (2.0 = expect gear twice as strong)",
                                    "DE: Multipliziert die Ausrüstung, die er erwartet (2,0 = doppelt so starke Ausrüstung)")
                            .defineInRange("referenceGear", -1.0, -1.0, 10.0)));
            b.pop();
        }
        BOSS_SECTIONS = Collections.unmodifiableMap(sections);
        b.pop();
```

- [ ] **Step 4: Add the config reader to `BossTuning`**

In `boss/difficulty/BossTuning.java` add the import `com.celestialascent.core.ModConfig` and, after `legacy()`:

```java
    /**
     * A boss type's effective values from the config: {@code bosses.preset}, the global options, then the boss's own
     * section ({@code bosses.<path>}; none for null or a path without one). Before the config has loaded: {@link #DEFAULT}.
     */
    public static BossTuning forBoss(String bossPath) {
        try {
            Preset p = Preset.byName(ModConfig.BOSS_PRESET.get());
            Globals g = new Globals(ModConfig.BOSS_HEALTH_MULT.get(), ModConfig.BOSS_DAMAGE_MULT.get(),
                    ModConfig.BOSS_SCALE_PER_PLAYER.get(), ModConfig.BOSS_SHOW_SCALING.get());
            ModConfig.BossSection s = bossPath == null ? null : ModConfig.BOSS_SECTIONS.get(bossPath);
            Overrides o = s == null ? Overrides.NONE : new Overrides(s.health().get(), s.damage().get(), s.attackPace().get(),
                    s.gearScaling().get(), s.minFightShare().get(), s.referenceGear().get());
            return resolve(p, g, o);
        } catch (IllegalStateException notLoaded) {
            return DEFAULT;
        }
    }
```

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_(pure|config):'`
Expected: `All 21 required tests passed :)`.

- [ ] **Step 6: Check the written config file**

Run: `sed -n '/^\[bosses\]/,/^\[fights\]/p' run/config/celestialascent-common.toml | head -60`
Expected: `preset = "standard"` with its EN and DE comment lines, the four old keys, `showScaling = true`, and `[bosses.frost_titan]` with its six keys at `-1.0`. (The GameTest run writes the file; `run/` is not committed.)

- [ ] **Step 7: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass.

- [ ] **Step 8: Commit**

```bash
git add src/main/java/com/celestialascent/core/ModConfig.java src/main/java/com/celestialascent/boss/difficulty/BossTuning.java src/main/java/com/celestialascent/test/TuningTests.java
git commit -F - <<'EOF'
B1: boss preset, showScaling and per-boss config sections (EN and DE comments); BossTuning.forBoss

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 3: wiring the boss

### Task 10: The boss reads its tuning (health, per-player health, damage)

**Files:**
- Modify: `boss/CelestialBoss.java`: imports; fields after `scaledOnce`; `customServerAiStep` (the scaling call); `updateScaling` (replace); new `SCALING_EVERY`, `PARTICIPANT_RADIUS`, `tuning()`, `retune`, `rescaleNow`, `participants()`, `damageFactor()`; `strike(LivingEntity, float, boolean)` (the damage line); the javadocs of `effectiveMaxHealth`, `hitTarget`, `strike`
- Test: `test/DifficultyWiringTests.java` (new), `test/TuningTests.java` (`configReachesTheResolver`)

- [ ] **Step 1: Write the failing tests**

Create `test/DifficultyWiringTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * B1 wired into the boss (spec §1, §2): presets applied, gear scaling with its ratchet, a player leaving. Every test that
 * depends on who stands near the boss has a batch of its own: other tests' players would count as its participants.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class DifficultyWiringTests {
    private DifficultyWiringTests() {}

    static final BlockPos AT = new BlockPos(8, 1, 11);

    /** A Frost Titan in the floor without AI or intro; difficulty normal (peaceful cancels damage to players). */
    static FrostTitan frost(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), AT);
        boss.setNoAi(true);
        boss.skipIntro();
        return boss;
    }

    /** Runs {@code r} once, on the first test tick the player can be hurt (after its own 60 ticks). Call while setting up. */
    static void whenHurtable(GameTestHelper h, ServerPlayer p, Runnable r) {
        boolean[] done = {false};
        h.onEachTick(() -> {
            if (!done[0] && p.tickCount > 61) {
                done[0] = true;
                r.run();
            }
        });
    }

    static void near(GameTestHelper h, double expected, double actual, double eps, String what) {
        if (Math.abs(expected - actual) > eps) h.fail(what + ": expected " + expected + " but was " + actual);
    }

    /** Ascendant gear (far above every reference): the sword with Sharpness V on slot 0, and if asked the armor with Protection IV. */
    static void ascendant(GameTestHelper h, ServerPlayer p, boolean armor) {
        p.getInventory().clearContent();
        p.getInventory().setItem(0, BenchGear.enchanted(h.getLevel(), "celestialascent:ascendant_sword", Enchantments.SHARPNESS, 5));
        p.getInventory().selected = 0;
        if (!armor) return;
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(h.getLevel(), "celestialascent:ascendant_" + piece, Enchantments.PROTECTION, 4);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
    }

    /** Each preset sets the health and the damage factor (no players near: one player's health). */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_presets")
    public static void presetScalesHealthAndDamage(GameTestHelper h) {
        FrostTitan boss = frost(h);
        for (Preset p : Preset.values()) {
            boss.retune(BossTuning.forPreset(p).withGearScaling(0));
            near(h, boss.baseMaxHealth() * p.health, boss.effectiveMaxHealth(), 0.05, p.id + " health");
            near(h, p.damage, boss.damageFactor(), 1e-9, p.id + " damage factor");
        }
        boss.discard();
        h.succeed();
    }

    /** The preset's factor multiplies the extra health per added player; above 1024 it goes through the damage scale. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_presets_players")
    public static void presetScalesThePerPlayerHealth(GameTestHelper h) {
        FrostTitan boss = frost(h);
        List<ServerPlayer> players = List.of(Bosses2Tests.survivalPlayer(h, new Vec3(4.5, 2, 4.5)),
                Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5)), Bosses2Tests.survivalPlayer(h, new Vec3(12.5, 2, 4.5)));
        for (Preset p : Preset.values()) {
            boss.retune(BossTuning.forPreset(p).withGearScaling(0));
            near(h, CelestialBoss.scaledHealth(boss.baseMaxHealth() * p.health, 3, 0.5 * p.perPlayerFactor), boss.effectiveMaxHealth(), 0.05,
                    p.id + " with three players");
        }
        h.assertTrue(boss.getMaxHealth() <= CelestialBoss.ATTRIBUTE_CAP, "the attribute stays at or under the cap");
        boss.discard();
        for (ServerPlayer pl : players) h.getLevel().getServer().getPlayerList().remove(pl);
        h.succeed();
    }

    /** The boss's hits use its damage factor. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_strike", timeoutTicks = 200)
    public static void strikeUsesTheDamageFactor(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        boss.retune(BossTuning.forPreset(Preset.FINALE).withGearScaling(0));
        whenHurtable(h, victim, () -> {
            float before = victim.getHealth();
            h.assertTrue(boss.strike(victim, 4), "the hit landed");
            near(h, 6, before - victim.getHealth(), 1e-3, "4 x finale's 1.5");
            CoreTests.cleanUp(h, boss, victim);
            h.succeed();
        });
    }
}
```

In `test/TuningTests.configReachesTheResolver`, right after the line `near(h, 1.5 * global, BossTuning.forBoss(null).damage(), ...);`, add (import `com.celestialascent.titans.FrostTitan`):

```java
            FrostTitan boss = DifficultyWiringTests.frost(h);
            boss.rescaleNow();
            CoreTests.eq(h, Preset.FINALE, boss.tuning().preset(), "a boss picks the config up on its next scaling update");
            near(h, 2.0 * global, boss.damageFactor(), "with its own section's damage");
            boss.discard();
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method retune(BossTuning)` (and `damageFactor`, `rescaleNow`, `tuning`).

- [ ] **Step 3: Wire the tuning into `CelestialBoss`**

Add the imports:

```java
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
```

After the field `private boolean scaledOnce;` add:

```java
    /** The resolved difficulty, read from the config again on every scaling update ({@link #tuning()}). */
    private BossTuning tuning;
    /** A GameTest's or the bench's tuning ({@link #retune}), used instead of the config; never saved. */
    private BossTuning tuningOverride;
```

In `customServerAiStep`, replace `if (!scaledOnce || tickCount % 100 == 0) updateScaling();` with:

```java
        if (!scaledOnce || tickCount % SCALING_EVERY == 0) updateScaling();
```

Replace the method `updateScaling()` (and keep `effectiveMaxHealth()` above it, its javadoc now reading "True maximum health: base x tuning x gear x player scaling (may exceed the 1024 attribute cap).") with:

```java
    /** How often (ticks) a boss rescales to the players around it, their gear and the config. */
    public static final int SCALING_EVERY = 100;
    /** Players within this many blocks of a boss are its participants: they scale its health, and their gear counts. */
    public static final double PARTICIPANT_RADIUS = 64;

    /**
     * The boss's difficulty values (B1 spec §1): a {@link #retune} if one is set, else the config's for this boss type, read
     * again on every scaling update, so a changed config takes effect within {@link #SCALING_EVERY} ticks.
     */
    public BossTuning tuning() {
        if (tuningOverride != null) return tuningOverride;
        if (tuning == null) tuning = BossTuning.forBoss(bossId().getPath());
        return tuning;
    }

    /** GameTest and bench hook: uses {@code t} instead of the config (null: the config again) and rescales at once. */
    public void retune(@org.jetbrains.annotations.Nullable BossTuning t) {
        tuningOverride = t;
        rescaleNow();
    }

    /** GameTest hook: the scaling update now (players, gear, config), as the AI step does every {@link #SCALING_EVERY} ticks. */
    public void rescaleNow() {
        updateScaling();
    }

    /** Players within {@link #PARTICIPANT_RADIUS} blocks, alive and no spectators (creative players count, as in 1.x). */
    public List<Player> participants() {
        return level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(PARTICIPANT_RADIUS), p -> !p.isSpectator() && p.isAlive());
    }

    /**
     * The multiplier on every hit of this boss and its helpers (B1 spec §1): its tuning's damage (preset, global option,
     * its own section). Its minions, the Ender Colossus's bullets, the Sun Herald's sun fire and the Void Sovereign's
     * wraiths use it too: a new damage path of a boss multiplies by it.
     */
    public double damageFactor() {
        return tuning().damage();
    }

    private void updateScaling() {
        scaledOnce = true;
        if (tuningOverride == null) tuning = BossTuning.forBoss(bossId().getPath());
        BossTuning t = tuning();
        int players = Math.max(1, participants().size());
        double effective = scaledHealth(baseMaxHealth() * t.health(), players, t.perPlayer());
        double attribute = Math.min(effective, ATTRIBUTE_CAP);
        AttributeInstance inst = getAttribute(Attributes.MAX_HEALTH);
        damageScale = (float) damageScaleFor(effective);
        if (inst != null && Math.abs(inst.getBaseValue() - attribute) > 0.5) {
            float fraction = getHealth() / getMaxHealth();
            inst.setBaseValue(attribute);
            setHealth((float) (fraction * attribute));
        }
    }
```

In `strike(LivingEntity e, float damage, boolean hazard)` replace

```java
            boolean landed = e.hurt(src, (float) (damage * ModConfig.BOSS_DAMAGE_MULT.get()));
```

with

```java
            boolean landed = e.hurt(src, (float) (damage * damageFactor()));
```

and in the javadocs of `hitTarget` and `strike(LivingEntity, float)` replace "scaled boss damage ({@code bosses.damageMultiplier})" with "scaled boss damage ({@link #damageFactor()})". (`BossReference` is used from Task 11 on; keep the import.)

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_(presets|presets_players|strike|config):'`
Expected: `All 4 required tests passed :)`.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass (Standard keeps every number of the old defaults: health x1, +50 % per player, damage x1).

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/test/DifficultyWiringTests.java src/main/java/com/celestialascent/test/TuningTests.java
git commit -F - <<'EOF'
B1: bosses read their tuning (preset health, per-player health, damage factor)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 11: Gear scaling in the scaling update, with the ratchet

**Files:**
- Modify: `boss/CelestialBoss.java`: imports; fields `gear`, `gearMult`; `updateScaling` (replace); new `scaleToGear`, `gearMultipliers`, `gearBest`; `damageFactor` (gear); `addAdditionalSaveData`/`readAdditionalSaveData` (the ratchet)
- Test: `test/DifficultyWiringTests.java` (six tests)

- [ ] **Step 1: Write the failing tests**

Add to `test/DifficultyWiringTests.java` (imports: `com.celestialascent.boss.difficulty.BossReference`, `com.celestialascent.boss.difficulty.GearScaling`, `com.celestialascent.boss.difficulty.GearScore`, `com.celestialascent.empire.Empire`, `com.celestialascent.empire.EnderColossus`, `net.minecraft.nbt.CompoundTag`, `net.minecraft.world.item.Items`):

```java
    /** Ascendant gear raises the Frost Titan's health and damage as the formulas say (Standard: strength 0.5). */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_apply")
    public static void gearScalingRaisesHealthAndDamage(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ascendant(h, p, true);
        boss.retune(BossTuning.DEFAULT);
        BossReference.Row row = BossReference.row("frost_titan");
        double hit = row.typicalHit() * BossTuning.DEFAULT.damage();
        double off = GearScore.offense(p, boss) / row.offense();
        double def = GearScore.defense(p, boss, hit) / GearScore.referenceDefense(row, hit);
        double hm = GearScaling.health(off, 0.5), dm = GearScaling.damage(def, 0.5);
        near(h, hm, boss.gearMultipliers().health(), 1e-6, "health multiplier");
        near(h, dm, boss.gearMultipliers().damage(), 1e-6, "damage multiplier");
        near(h, boss.baseMaxHealth() * hm, boss.effectiveMaxHealth(), 0.05, "max health");
        near(h, dm, boss.damageFactor(), 1e-6, "damage factor");
        h.assertTrue(hm > 1.25 && dm > 1.1, "Ascendant gear is far above netherite: health x" + hm + ", damage x" + dm);
        near(h, off, boss.gearBest(p.getUUID()).offense(), 1e-9, "the ratchet holds the offense ratio");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /** Rescaling for gear keeps the health fraction, as a rescale for players arriving does. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_fraction")
    public static void gearScalingKeepsTheHealthFraction(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        p.getInventory().clearContent();
        boss.retune(BossTuning.DEFAULT);
        near(h, boss.baseMaxHealth(), boss.effectiveMaxHealth(), 0.05, "a bare player: no gear scaling");
        boss.setHealth(boss.getMaxHealth() * 0.5f);
        ascendant(h, p, false);
        boss.rescaleNow();
        h.assertTrue(boss.effectiveMaxHealth() > 1.1 * boss.baseMaxHealth(), "raised: " + boss.effectiveMaxHealth());
        near(h, 0.5, boss.getHealth() / boss.getMaxHealth(), 1e-3, "the health fraction");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /** Above the 1024 attribute cap the gear scaling works through the damage scale. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_cap")
    public static void gearScalingPassesTheAttributeCap(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus boss = h.spawn(Empire.COLOSSUS.get(), AT);
        boss.setNoAi(true);
        boss.skipIntro();
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ascendant(h, p, false);
        boss.retune(BossTuning.forPreset(Preset.FINALE));
        double off = GearScore.offense(p, boss) / BossReference.row("ender_colossus").offense();
        near(h, boss.baseMaxHealth() * 1.25 * GearScaling.health(off, 1.0), boss.effectiveMaxHealth(), 0.1, "finale x gear");
        near(h, CelestialBoss.ATTRIBUTE_CAP, boss.getMaxHealth(), 1e-3, "the attribute at the cap");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /** The ratchet: a player who switches back to a weak weapon keeps counting with the strong one. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_ratchet")
    public static void ratchetKeepsTheBestWeapon(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        p.getInventory().clearContent();
        p.getInventory().setItem(0, new ItemStack(Items.WOODEN_SWORD));
        boss.retune(BossTuning.DEFAULT);
        near(h, 1, boss.gearMultipliers().health(), 1e-9, "a wooden sword: no scaling");
        ascendant(h, p, false);
        boss.rescaleNow();
        double raised = boss.gearMultipliers().health();
        h.assertTrue(raised > 1.25, "the Ascendant sword raises it: x" + raised);
        p.getInventory().setItem(0, new ItemStack(Items.WOODEN_SWORD));
        boss.rescaleNow();
        near(h, raised, boss.gearMultipliers().health(), 1e-9, "back to the wooden sword: still raised");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    /** A player who leaves drops out of the mean, and the health follows with its fraction. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_leave")
    public static void leavingPlayerDropsOutOfTheMean(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer strong = Bosses2Tests.survivalPlayer(h, new Vec3(6.5, 2, 4.5));
        ServerPlayer medium = Bosses2Tests.survivalPlayer(h, new Vec3(10.5, 2, 4.5));
        ascendant(h, strong, false);
        medium.getInventory().clearContent();
        medium.getInventory().setItem(0, BenchGear.enchanted(h.getLevel(), "minecraft:netherite_sword", Enchantments.SHARPNESS, 4));
        boss.retune(BossTuning.DEFAULT);
        BossReference.Row row = BossReference.row("frost_titan");
        double strongRatio = GearScore.offense(strong, boss) / row.offense(), mediumRatio = GearScore.offense(medium, boss) / row.offense();
        double both = GearScaling.health((strongRatio + mediumRatio) / 2, 0.5);
        near(h, both, boss.gearMultipliers().health(), 1e-6, "the mean of both");
        near(h, CelestialBoss.scaledHealth(boss.baseMaxHealth() * both, 2, 0.5), boss.effectiveMaxHealth(), 0.05, "two players");
        h.getLevel().getServer().getPlayerList().remove(strong);
        boss.rescaleNow();
        near(h, GearScaling.health(mediumRatio, 0.5), boss.gearMultipliers().health(), 1e-6, "only the reference-strong player");
        near(h, boss.baseMaxHealth(), boss.effectiveMaxHealth(), 0.05, "one player at reference gear: x1");
        CoreTests.cleanUp(h, boss, medium);
        h.succeed();
    }

    /** The ratchet is saved with the boss: a reload mid-fight keeps each player's best. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_gear_reload")
    public static void gearRatchetSurvivesAReload(GameTestHelper h) {
        FrostTitan boss = frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        ascendant(h, p, true);
        boss.retune(BossTuning.DEFAULT);
        GearScaling.Ratios best = boss.gearBest(p.getUUID());
        h.assertTrue(best != null, "the player was seen");
        CompoundTag tag = boss.saveWithoutId(new CompoundTag());
        FrostTitan copy = Titans.FROST_TITAN.get().create(h.getLevel());
        copy.load(tag);
        CoreTests.eq(h, best, copy.gearBest(p.getUUID()), "the ratchet after a reload");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method gearMultipliers()` (and `gearBest`).

- [ ] **Step 3: Wire the gear scaling**

Add the imports `com.celestialascent.boss.difficulty.GearScaling` and `com.celestialascent.boss.difficulty.GearScore`. After the field `tuningOverride` add:

```java
    /** The gear scaling's ratchet: each player's best ratios in this fight (B1 spec §2). Saved ("GearBest"). */
    private final GearScaling gear = new GearScaling();
    /** The gear scaling's multipliers since the last scaling update. */
    private GearScaling.Multipliers gearMult = GearScaling.Multipliers.NONE;
```

Replace `damageFactor()` and `updateScaling()` with:

```java
    /**
     * The multiplier on every hit of this boss and its helpers (B1 spec §1, §2): its tuning's damage (preset, global option,
     * its own section) times the gear scaling's damage multiplier. Its minions, the Ender Colossus's bullets, the Sun
     * Herald's sun fire and the Void Sovereign's wraiths use it too: a new damage path of a boss multiplies by it.
     */
    public double damageFactor() {
        return tuning().damage() * gearMult.damage();
    }

    /** The gear scaling's multipliers since the last scaling update (x1 without it). */
    public GearScaling.Multipliers gearMultipliers() {
        return gearMult;
    }

    /** A player's best gear ratios in this fight (the ratchet), or null if never seen. */
    public GearScaling.Ratios gearBest(UUID player) {
        return gear.best(player);
    }

    private void updateScaling() {
        scaledOnce = true;
        if (tuningOverride == null) tuning = BossTuning.forBoss(bossId().getPath());
        BossTuning t = tuning();
        List<Player> around = participants();
        int players = Math.max(1, around.size());
        gearMult = scaleToGear(around, t);
        double effective = scaledHealth(baseMaxHealth() * t.health() * gearMult.health(), players, t.perPlayer());
        double attribute = Math.min(effective, ATTRIBUTE_CAP);
        AttributeInstance inst = getAttribute(Attributes.MAX_HEALTH);
        damageScale = (float) damageScaleFor(effective);
        if (inst != null && Math.abs(inst.getBaseValue() - attribute) > 0.5) {
            float fraction = getHealth() / getMaxHealth();
            inst.setBaseValue(attribute);
            setHealth((float) (fraction * attribute));
        }
    }

    /**
     * Gear scaling (B1 spec §2): each participant's ratios to this boss's reference (its offense and its defense against the
     * boss's typical hit at the current preset, before any gear scaling, each over the reference times referenceGear) go
     * into the ratchet, and the mean of the present players' best becomes the multipliers. None for a boss without a
     * reference row or with gear scaling off.
     */
    private GearScaling.Multipliers scaleToGear(List<Player> around, BossTuning t) {
        BossReference.Row row = BossReference.row(bossId().getPath());
        if (row == null || t.gearScaling() <= 0) return GearScaling.Multipliers.NONE;
        double hit = row.typicalHit() * t.damage();
        double offenseRef = row.offense() * t.referenceGear();
        double defenseRef = GearScore.referenceDefense(row, hit) * t.referenceGear();
        List<UUID> present = new ArrayList<>();
        for (Player p : around) {
            gear.observe(p.getUUID(), new GearScaling.Ratios(GearScore.offense(p, this) / offenseRef, GearScore.defense(p, this, hit) / defenseRef));
            present.add(p.getUUID());
        }
        return gear.multipliers(present, t.gearScaling());
    }
```

In `addAdditionalSaveData`, after `tag.putFloat("DamageScale", damageScale);`, add `tag.put("GearBest", gear.save());`. In `readAdditionalSaveData`, after the `damageScale = ...` line, add `if (tag.contains("GearBest")) gear.load(tag.getCompound("GearBest"));`.

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_'`
Expected: every `b1_` test passes (`All 37 required tests passed :)`).

- [ ] **Step 5: Run the full suite and pin the old tests B1's default changes**

Run: `./gradlew runGameTestServer`
Expected: all pass, or failures in old tests whose players carry strong weapons or armor near a boss (the gear scaling raises that boss's health or damage at Standard). For each such failure, decide by this rule:
- the test measures a number the gear scaling now raises (a boss's health share, a hit's damage) and is about something else: right after the boss is spawned, add `boss.retune(com.celestialascent.boss.difficulty.BossTuning.legacy());` (use the test's own boss variable), and add a line for the test to `BALANCE.md`, "Tests pinned to legacy tuning": `<Class.method>: <what it measures>; gear scaling (Task 11)`;
- the test is about something B1 meant to change: stop and report; do not weaken it.
Rerun the full suite until it passes.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/test/ docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1: bosses scale to the participants' gear (ratchet per fight, saved), through the effective-health path

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 12: The safety net (minimum fight length) in `hurt`

**Files:**
- Create: `boss/difficulty/SafetyNet.java`
- Modify: `boss/CelestialBoss.java`: imports; `ABSORB_EVENT`; fields `pace`, `absorbedThisHit`, `lastShimmerTick`, `absorbShimmers`, `absorbTick`; `hurt` (record the window, poise with what was held back); new `minFightTicks`, `paceWindowShare`, `paceLost`, `paceDamage`, `absorbShimmers`, `shimmer`, `absorbShimmer`; `wardShell` (replace); `handleEntityEvent` (the event)
- Test: `test/SafetyNetTests.java`

The clamp sits on `LivingDamageEvent.Pre` at the lowest priority, so it cuts the final health loss after armor, enchantments and the other listeners (the Seraph's ward, the Magma Titan's shell), whatever their order. Damage that bypasses invulnerability (`/kill`, the void) is never held back. What the net holds back still counts toward the boss's poise, so a stagger stays possible under every preset.

- [ ] **Step 1: Write the failing tests**

Create `test/SafetyNetTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.titans.FrostTitan;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The safety net (B1 spec §2): a turret-like source is held to the window's share, a short burst gets through, damage
 * that bypasses invulnerability is never held back, the poise still counts the whole hit, the shimmer waits 10 ticks.
 * Magic without an attacker hurts past the titan's armor and adds no poise, so the shares are exact; hits 11 ticks apart
 * miss the boss's damage immunity.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SafetyNetTests {
    private SafetyNetTests() {}

    static final String BATCH = "b1_net";

    /** A Frost Titan whose minimum fight is 2000 ticks: it may lose 5 % per 100 ticks. */
    private static FrostTitan netBoss(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        int target = BossReference.row("frost_titan").targetTicks();
        boss.retune(BossTuning.DEFAULT.withGearScaling(0).withMinFightShare(2000.0 / target));
        return boss;
    }

    private static void magicHit(FrostTitan boss, double share) {
        boss.hurt(boss.damageSources().magic(), (float) (share * boss.effectiveMaxHealth()));
    }

    private static float lostShare(FrostTitan boss, float start) {
        return (start - boss.getHealth()) / boss.getMaxHealth();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void safetyNetCapsASteadySource(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        DifficultyWiringTests.near(h, 0.05, boss.paceWindowShare(), 1e-9, "5 % per window");
        float start = boss.getHealth();
        float[] worst = {0};
        for (int k = 0; k < 10; k++) {
            h.runAfterDelay(2 + 11 * k, () -> {
                magicHit(boss, 0.03);
                worst[0] = Math.max(worst[0], boss.paceLost());
            });
        }
        h.runAfterDelay(2 + 11 * 9 + 2, () -> {
            DifficultyWiringTests.near(h, 0.05, lostShare(boss, start), 0.002, "ten 3 % hits within 100 ticks: only 5 % taken");
            h.assertTrue(worst[0] <= 0.0501f, "never more than 5 % in the window: " + worst[0]);
            h.assertTrue(boss.absorbShimmers() >= 1 && boss.absorbShimmers() <= 10, "it shimmered: " + boss.absorbShimmers());
            boss.discard();
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 100)
    public static void safetyNetLetsAShortBurstThrough(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        float start = boss.getHealth();
        h.runAfterDelay(2, () -> magicHit(boss, 0.02));
        h.runAfterDelay(13, () -> magicHit(boss, 0.02));
        h.runAfterDelay(15, () -> {
            DifficultyWiringTests.near(h, 0.04, lostShare(boss, start), 0.001, "both hits whole");
            CoreTests.eq(h, 0, boss.absorbShimmers(), "nothing held back");
            boss.discard();
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 100)
    public static void safetyNetIgnoresBypassDamage(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        h.runAfterDelay(2, () -> magicHit(boss, 0.03));
        h.runAfterDelay(13, () -> magicHit(boss, 0.03));
        h.runAfterDelay(15, () -> boss.hurt(boss.damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(16, () -> {
            h.assertTrue(boss.isDeadOrDying(), "/kill went through a full window");
            boss.discard();
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void safetyNetIsOffWithoutAShare(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.retune(BossTuning.legacy());
        h.assertTrue(Double.isInfinite(boss.paceWindowShare()), "no minimum fight, no cap");
        float start = boss.getHealth();
        for (int k = 0; k < 10; k++) h.runAfterDelay(2 + 11 * k, () -> magicHit(boss, 0.03));
        h.runAfterDelay(2 + 11 * 9 + 2, () -> {
            DifficultyWiringTests.near(h, 0.30, lostShare(boss, start), 0.002, "all ten hits");
            boss.discard();
            h.succeed();
        });
    }

    /** Held back in the same tick twice: one shimmer; ten ticks later another. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 100)
    public static void shimmerWaitsTenTicks(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        h.runAfterDelay(2, () -> {
            magicHit(boss, 0.05);
            boss.invulnerableTime = 0;
            magicHit(boss, 0.02);
            boss.invulnerableTime = 0;
            magicHit(boss, 0.03);
            CoreTests.eq(h, 1, boss.absorbShimmers(), "two held-back hits in one tick: one shimmer");
        });
        h.runAfterDelay(13, () -> {
            magicHit(boss, 0.03);
            CoreTests.eq(h, 2, boss.absorbShimmers(), "11 ticks later: another");
            boss.discard();
            h.succeed();
        });
    }

    /** What the net holds back still counts toward the poise (so a stagger stays possible). */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_net_poise", timeoutTicks = 100)
    public static void absorbedDamageStillCountsForPoise(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        float start = boss.getHealth();
        h.runAfterDelay(2, () -> {
            boss.hurt(boss.damageSources().indirectMagic(p, p), (float) (0.08 * boss.effectiveMaxHealth()));
            DifficultyWiringTests.near(h, 0.05, lostShare(boss, start), 0.002, "the window held 3 % back");
            DifficultyWiringTests.near(h, 0.08, boss.poise(), 0.002, "the poise counts the whole hit");
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method paceWindowShare()` (and `paceLost`, `absorbShimmers`).

- [ ] **Step 3: Implement the listener**

Create `boss/difficulty/SafetyNet.java`:

```java
package com.celestialascent.boss.difficulty;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * The safety net's hook (B1 spec §2): a boss's hit, at its final damage (after armor, enchantments, effects and the other
 * listeners), is cut to what the boss's window allows ({@link CelestialBoss#paceDamage}). Lowest priority; another
 * lowest-priority listener (the Astral Seraph's ward) only ever lowers the damage, so their order never breaks the cap.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class SafetyNet {
    private SafetyNet() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void clamp(LivingDamageEvent.Pre e) {
        if (e.getEntity() instanceof CelestialBoss boss) e.setNewDamage(boss.paceDamage(e.getSource(), e.getNewDamage()));
    }
}
```

- [ ] **Step 4: Implement the window in `CelestialBoss`**

Add the import `com.celestialascent.boss.difficulty.FightPace`. Next to `BLINK_EVENT` add:

```java
    /** Entity event: the safety net held damage back; the client shows a short shimmer of the ward's shell. */
    public static final byte ABSORB_EVENT = 103;
```

After the field `gearMult` add:

```java
    /** The safety net's window (B1 spec §2): shares of max health lost per tick over the last 100 ticks. */
    private final FightPace pace = new FightPace();
    /** Health (attribute units) the safety net held back of the hit being dealt now; its poise counts it ({@link #hurt}). */
    private float absorbedThisHit;
    /** The tick of the last shimmer, and how many there were (a GameTest hook). */
    private int lastShimmerTick = -FightPace.SHIMMER_EVERY, absorbShimmers;
```

In `hurt(DamageSource src, float amount)`, replace everything from `float before = getHealth();` to `return hit;` with:

```java
        float before = getHealth();
        absorbedThisHit = 0;
        boolean hit = super.hurt(src, amount);
        if (hit && !level().isClientSide) {
            float lost = Math.max(0, before - getHealth());
            pace.record(level().getGameTime(), lost / getMaxHealth()); // the safety net's window
            Entity attacker = src.getEntity();
            if (attacker instanceof Player p) {
                damageBy.merge(p.getUUID(), lost, Float::sum);
            }
            // The AI step staggers the boss when its poise breaks; what the safety net held back counts too, so a stagger
            // stays possible under every preset. An ally's damage (its own reflected arrow) adds none.
            if (attacker != null && !isAlly(attacker)) recordPoise(lost + absorbedThisHit);
            ai.recordDamage(src, lost); // the ranged rule
        }
        absorbedThisHit = 0;
        return hit;
```

After `hurt`, add:

```java
    /** The minimum fight length in ticks (B1 spec §2): its reference target times its tuning's share; 0 without one. */
    public int minFightTicks() {
        BossReference.Row row = BossReference.row(bossId().getPath());
        return row == null ? 0 : FightPace.minFightTicks(row.targetTicks(), tuning().minFightShare());
    }

    /** The share of its max health it may lose per {@link FightPace#WINDOW} ticks; infinite without a safety net. */
    public double paceWindowShare() {
        return FightPace.windowShare(minFightTicks());
    }

    /** The share of its max health it lost in the current window (server). */
    public float paceLost() {
        return pace.lostIn(level().getGameTime());
    }

    /**
     * The safety net (B1 spec §2), called by {@link com.celestialascent.boss.difficulty.SafetyNet} with a hit's final
     * damage: cut to what the window still allows. The part held back counts toward the poise ({@link #hurt}) and shows as a
     * shimmer. Never for damage that bypasses invulnerability (/kill, the void), nor without a minimum fight length.
     */
    public float paceDamage(DamageSource src, float damage) {
        if (damage <= 0 || level().isClientSide || src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return damage;
        double share = paceWindowShare();
        if (Double.isInfinite(share)) return damage;
        float allowed = pace.allowed(level().getGameTime(), share) * getMaxHealth();
        if (damage <= allowed) return damage;
        absorbedThisHit += damage - allowed;
        shimmer();
        return Math.max(0, allowed);
    }

    /** GameTest hook: how often the boss shimmered because the safety net held damage back. */
    public int absorbShimmers() {
        return absorbShimmers;
    }

    /** The shimmer: a short flash of the ward's shell on the clients and a soft chime, at most every 10 ticks. */
    private void shimmer() {
        if (tickCount - lastShimmerTick < FightPace.SHIMMER_EVERY) return;
        lastShimmerTick = tickCount;
        absorbShimmers++;
        level().broadcastEntityEvent(this, ABSORB_EVENT);
        playSound(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.6f, 1.4f);
    }
```

In the client part (next to `wardChangedTick`), add:

```java
    /** Client tick the safety net last held damage back ({@link #ABSORB_EVENT}). */
    private int absorbTick = -1000;
    /** Ticks the shimmer takes to fade. */
    private static final float ABSORB_FADE = 10;

    /** The ward's shell as a shimmer when the safety net held damage back (client): 0.55, fading to nothing. */
    public float absorbShimmer(float partialTick) {
        float t = Mth.clamp((tickCount + partialTick - absorbTick) / ABSORB_FADE, 0, 1);
        return 0.55f * (1 - t) * (1 - t);
    }
```

Replace `wardShell(float partialTick)` with:

```java
    /**
     * How much of the ward's shell shows (client): 0 to 1, easing in over {@link #WARD_IN} ticks as it rises and out over
     * {@link #WARD_OUT} ticks after it drops; at least the safety net's shimmer ({@link #absorbShimmer}).
     */
    public float wardShell(float partialTick) {
        float age = tickCount + partialTick - wardChangedTick;
        float ward;
        if (isWarded()) {
            float t = Mth.clamp(age / WARD_IN, 0, 1);
            ward = 1 - (1 - t) * (1 - t) * (1 - t);
        } else {
            float t = Mth.clamp(age / WARD_OUT, 0, 1);
            ward = (1 - t) * (1 - t);
        }
        return Math.max(ward, absorbShimmer(partialTick));
    }
```

In `handleEntityEvent(byte id)`, before `super.handleEntityEvent(id);`, add:

```java
        if (id == ABSORB_EVENT) {
            absorbTick = tickCount;
            return;
        }
```

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_net'`
Expected: `All 6 required tests passed :)`.

- [ ] **Step 6: Run the full suite and pin the old tests B1's default changes**

Run: `./gradlew runGameTestServer`
Expected: all pass, or failures in old tests that deal more than a boss's Standard window (40 % of its target length) allows within 100 ticks without bypassing invulnerability. Apply the rule of Task 11 step 5 (the reason in `BALANCE.md`: "safety net (Task 12)"). Tests that kill with `genericKill` or set the health directly are not affected. Rerun until the suite passes.

- [ ] **Step 7: Commit**

(The shimmer is shot in Task 35, `hud_b1_shimmer`.)

```bash
git add src/main/java/com/celestialascent/boss/difficulty/SafetyNet.java src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/test/ docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1: the safety net (minimum fight length): a 100-tick window on the final damage, poise counts what it holds back, shimmer

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 13: Attack pace scales the gaps between attacks

**Files:**
- Modify: `boss/CelestialBoss.java` (`finishAttack`, `finishCombo`, new `globalCooldownLeft`), `boss/BossAttack.java` (getters), `boss/BossCombo.java` (getter)
- Test: `test/AttackPaceTests.java`

- [ ] **Step 1: Write the failing tests**

Create `test/AttackPaceTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Attack pace (B1 spec §1): it scales an attack's cooldown, a combo's and the global gap after an attack, never below 20
 * ticks, and never the windup.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AttackPaceTests {
    private AttackPaceTests() {}

    static final String BATCH = "b1_pace";

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void attackPaceRelaxed(GameTestHelper h) {
        checkPace(h, Preset.RELAXED);
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void attackPaceStandard(GameTestHelper h) {
        checkPace(h, Preset.STANDARD);
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void attackPaceFinale(GameTestHelper h) {
        checkPace(h, Preset.FINALE);
    }

    private static void checkPace(GameTestHelper h, Preset preset) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FrostTitan boss = h.spawn(Titans.FROST_TITAN.get(), DifficultyWiringTests.AT);
        boss.skipIntro();
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        AiRuleTests.pin(boss, p);
        AiRuleTests.idle(boss);
        boss.retune(BossTuning.forPreset(preset).withGearScaling(0).withMinFightShare(0));
        double pace = boss.tuning().attackPace();
        BossAttack a = BossAttack.of("test_paced_" + preset.id).windup(10).active(2).recovery(3).cooldown(160).noAnimation();
        BossAttack b = BossAttack.of("test_paced_link_" + preset.id).windup(2).active(2).noAnimation();
        boss.addAttack(a);
        boss.addAttack(b);
        boss.setCooldown(b, 100_000); // only the forced combo runs it
        BossCombo combo = BossCombo.ofAttacks("test_paced_combo_" + preset.id, b, a).cooldown(200);
        long[] forcedAt = {-1}, activeAt = {-1}, endedAt = {-1};
        int[] cooldown = {-1}, global = {-1};
        BossClock clock = BossClock.of(h, boss);
        clock.at(5, () -> {
            boss.setTarget(p);
            boss.forceAttack(a, p);
            forcedAt[0] = h.getTick();
        });
        h.onEachTick(() -> {
            if (forcedAt[0] < 0 || endedAt[0] >= 0 || h.getTick() == forcedAt[0]) return;
            if (activeAt[0] < 0 && boss.currentWindow() == BossAttack.Window.ACTIVE) activeAt[0] = h.getTick();
            if (boss.currentAttack() == null) {
                endedAt[0] = h.getTick();
                cooldown[0] = boss.cooldownLeft(a);
                global[0] = boss.globalCooldownLeft();
            }
        });
        clock.at(60, () -> {
            CoreTests.eq(h, (long) a.windupTicks(), activeAt[0] - forcedAt[0], preset.id + ": the windup is the attack's own");
            int want = BossTuning.pacedGap(160, pace);
            h.assertTrue(cooldown[0] == want || cooldown[0] == want - 1, preset.id + ": its cooldown " + cooldown[0] + ", expected " + want);
            int wantGlobal = BossTuning.pacedGap(20, pace);
            h.assertTrue(global[0] == wantGlobal || global[0] == wantGlobal - 1,
                    preset.id + ": the gap after it " + global[0] + ", expected " + wantGlobal);
            boss.forceCombo(combo, p);
        });
        clock.at(60 + b.duration() + a.duration() + 3, () -> {
            int want = BossTuning.pacedGap(200, pace), left = boss.cooldownLeft(combo);
            h.assertTrue(left <= want && left >= want - 4, preset.id + ": the combo's cooldown " + left + ", expected about " + want);
            AiRuleTests.unpin(boss);
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... method globalCooldownLeft()`.

- [ ] **Step 3: Implement the pace and the getters**

In `boss/CelestialBoss.java`, in `finishAttack`, replace `cooldowns.put(ended.baseId(), ended.cooldown);` with:

```java
        cooldowns.put(ended.baseId(), BossTuning.pacedGap(ended.cooldown, tuning().attackPace()));
```

and replace `globalCooldown = phase() >= 2 ? 6 : phase() == 1 ? 12 : 20;` with:

```java
        // The gap after an attack, at the tuning's attack pace (B1): windups, active windows and scenes never change.
        globalCooldown = BossTuning.pacedGap(phase() >= 2 ? 6 : phase() == 1 ? 12 : 20, tuning().attackPace());
```

In `finishCombo`, replace `comboCooldowns.put(combo.id, combo.cooldown);` with:

```java
        comboCooldowns.put(combo.id, BossTuning.pacedGap(combo.cooldown, tuning().attackPace()));
```

After `cooldownLeft(BossCombo c)` add:

```java
    /** Ticks until the boss may pick its next attack (the global gap after an attack). Server only; a GameTest hook. */
    public int globalCooldownLeft() {
        return globalCooldown;
    }
```

In `boss/BossAttack.java`, after `impactTick()`, add:

```java
    /** Its cooldown in ticks at the Standard pace (the boss scales it: BossTuning.pacedGap). */
    public int cooldownTicks() { return cooldown; }
    /** The lowest stage (0 to 2) it runs in. */
    public int minPhase() { return minPhase; }
    public double minRange() { return minRange; }
    public double maxRange() { return maxRange; }
```

In `boss/BossCombo.java`, after `cooldown(int ticks)`, add:

```java
    /** Its cooldown in ticks at the Standard pace (the boss scales it: BossTuning.pacedGap). */
    public int cooldownTicks() { return cooldown; }
```

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_pace:'`
Expected: `All 3 required tests passed :)`. If the windup check is off by exactly one tick in all three presets alike, the off-by-one is the callback order of the test server, not the pace: change the expected value to `a.windupTicks() + 1` for all three and note it in the commit message.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass (Standard's pace 1.0 keeps every gap).

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/boss/BossAttack.java src/main/java/com/celestialascent/boss/BossCombo.java src/main/java/com/celestialascent/test/AttackPaceTests.java
git commit -F - <<'EOF'
B1: attack pace scales the gaps between attacks (cooldowns, combos, the global gap), never windups

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 4: every damage path through the resolver

### Task 14: Minions, the Colossus's bullets, the Herald's sun fire and the Sovereign's wraiths

**Files:**
- Modify: `boss/BossMinion.java` (`damageMultiplier()` → instance `damageFactor()`, its two uses), `empire/EnderColossus.java` (`bulletHit`), `stars/SunHerald.java` (`burn`, now public), `abyss/VoidWraith.java` (`doHurtTarget`, new `bossDamageFactor`)
- Test: `test/DamageRoutingTests.java`

The spec names minions, bullets, sun fire and the boss melee. The Void Sovereign's wraiths fight for it too (`VoidWraith.fightsForBoss`) and today ignore every boss multiplier; they go through their Sovereign's factor as well. A wild wraith of the Abyss stays vanilla. A minion whose boss is not loaded (a ruin's guardian) uses `BossTuning.forBoss(null)` (preset and global options).

- [ ] **Step 1: Write the failing tests**

Create `test/DamageRoutingTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.abyss.Abyss;
import com.celestialascent.abyss.VoidSovereign;
import com.celestialascent.abyss.VoidWraith;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.EnderColossus;
import com.celestialascent.stars.Stars;
import com.celestialascent.stars.SunHerald;
import com.celestialascent.titans.FrostShardling;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Every boss damage path goes through BossTuning (B1 spec §1): with the damage doubled, each hit doubles. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class DamageRoutingTests {
    private DamageRoutingTests() {}

    static final String BATCH = "b1_routing";
    private static final Vec3 VICTIM = new Vec3(8.5, 2, 4.5);

    private static BossTuning doubled() {
        return BossTuning.DEFAULT.withGearScaling(0).withMinFightShare(0).withDamage(2.0);
    }

    private static <T extends CelestialBoss> T boss(GameTestHelper h, EntityType<T> type) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        T boss = h.spawn(type, DifficultyWiringTests.AT);
        boss.setNoAi(true);
        boss.skipIntro();
        boss.retune(doubled());
        return boss;
    }

    /** Once the victim can be hurt: the hit, then the health it lost must be {@code want}. */
    private static void expectLoss(GameTestHelper h, ServerPlayer victim, float want, Runnable hit, Runnable cleanup, String what) {
        DifficultyWiringTests.whenHurtable(h, victim, () -> {
            float before = victim.getHealth();
            hit.run();
            float lost = before - victim.getHealth();
            if (Math.abs(lost - want) > 0.01f) h.fail(what + ": took " + lost + ", expected " + want);
            cleanup.run();
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void bossBlowGoesThroughTheTuning(GameTestHelper h) {
        FrostTitan boss = boss(h, Titans.FROST_TITAN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        expectLoss(h, victim, 6, () -> boss.strike(victim, 3), () -> CoreTests.cleanUp(h, boss, victim), "a blow");
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void bossHazardGoesThroughTheTuning(GameTestHelper h) {
        FrostTitan boss = boss(h, Titans.FROST_TITAN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        expectLoss(h, victim, 6, () -> boss.strikeHazard(victim, 3), () -> CoreTests.cleanUp(h, boss, victim), "a hazard");
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void minionHitsGoThroughTheTuning(GameTestHelper h) {
        FrostTitan boss = boss(h, Titans.FROST_TITAN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        expectLoss(h, victim, 10, () -> {
            h.assertTrue(boss.summonMinions(1) == 1, "a minion appears");
            boss.minions().get(0).hitTarget(victim, 5);
        }, () -> {
            for (BossMinion m : boss.minions()) m.discard();
            CoreTests.cleanUp(h, boss, victim);
        }, "a minion's hit");
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void minionWithoutItsBossUsesTheGlobalTuning(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        FrostShardling m = h.spawn(Titans.FROST_SHARDLING.get(), new net.minecraft.core.BlockPos(8, 2, 8));
        m.setNoAi(true);
        m.setGuardian(true); // a ruin's guardian: a minion of no boss (any other bossless minion leaves on its first check)
        float want = (float) (5 * BossTuning.forBoss(null).damage());
        expectLoss(h, victim, want, () -> m.hitTarget(victim, 5), () -> {
            m.discard();
            h.getLevel().getServer().getPlayerList().remove(victim);
        }, "a minion without a boss");
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void colossusBulletsGoThroughTheTuning(GameTestHelper h) {
        EnderColossus boss = boss(h, Empire.COLOSSUS.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        expectLoss(h, victim, 2 * EnderColossus.BULLET_DAMAGE, () -> {
            ShulkerBullet bullet = EntityType.SHULKER_BULLET.create(h.getLevel());
            bullet.moveTo(victim.getX(), victim.getY() + 1, victim.getZ());
            h.getLevel().addFreshEntity(bullet);
            boss.bulletHit(bullet, victim);
        }, () -> CoreTests.cleanUp(h, boss, victim), "a bullet");
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void heraldSunFireGoesThroughTheTuning(GameTestHelper h) {
        SunHerald boss = boss(h, Stars.HERALD.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        expectLoss(h, victim, 2 * SunHerald.SUN_FIRE_DAMAGE, () -> boss.burn(victim), () -> CoreTests.cleanUp(h, boss, victim), "sun fire");
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void wraithHitsGoThroughTheTuning(GameTestHelper h) {
        VoidSovereign boss = boss(h, Abyss.VOID_SOVEREIGN.get());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, VICTIM);
        VoidWraith w = Abyss.VOID_WRAITH.get().create(h.getLevel());
        w.moveTo(victim.getX() + 1, victim.getY() + 1, victim.getZ());
        w.setSovereign(boss);
        w.setNoAi(true);
        h.getLevel().addFreshEntity(w);
        float base = (float) w.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        expectLoss(h, victim, 2 * base, () -> w.doHurtTarget(victim), () -> {
            w.discard();
            CoreTests.cleanUp(h, boss, victim);
        }, "a Sovereign's wraith");
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `burn(LivingEntity) has private access in SunHerald`.

- [ ] **Step 3: Route every path**

In `boss/BossMinion.java` add the import `com.celestialascent.boss.difficulty.BossTuning`, replace the method `damageMultiplier()` (and its javadoc) with:

```java
    /**
     * Its damage multiplier: its boss's ({@link CelestialBoss#damageFactor}: preset, config, gear scaling), or while its
     * boss is not loaded (a ruin's guardian) the tuning of no boss in particular (the preset and the global options).
     */
    public double damageFactor() {
        CelestialBoss b = boss();
        return b != null ? b.damageFactor() : BossTuning.forBoss(null).damage();
    }
```

and in `doHurtTarget` and `hitTarget` replace `damageMultiplier()` with `damageFactor()`. Fix the class javadoc's mention of `bosses.damageMultiplier` to "its boss's damage factor". Then check no caller is left: `grep -rn "damageMultiplier()" src/main/java` must print nothing.

In `empire/EnderColossus.java`, in `bulletHit`, replace `float damage = (float) (BULLET_DAMAGE * ModConfig.BOSS_DAMAGE_MULT.get());` with:

```java
        float damage = (float) (BULLET_DAMAGE * damageFactor());
```

In `stars/SunHerald.java`, replace the method `burn` with:

```java
    /**
     * One pulse of its sun fire on {@code e}: scaled boss damage ({@link #damageFactor()}) of its own type,
     * {@link SunFireDamage} (the herald's: no knockback, past shields, no fire damage), never to an ally. Not a blow:
     * {@link #strike} would knock the victim away from wherever the herald stands and a raised shield would block it.
     * Public for the B1 routing test.
     *
     * @return whether the burn landed
     */
    public boolean burn(LivingEntity e) {
        if (isAlly(e)) return false;
        return e.hurt(SunFireDamage.of(this), (float) (SUN_FIRE_DAMAGE * damageFactor()));
    }
```

In `abyss/VoidWraith.java`, in `doHurtTarget`, after `float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);` add `damage *= (float) bossDamageFactor();`, and add the method:

```java
    /** A Sovereign's wraith hits with its Sovereign's damage factor (B1: preset, config, gear scaling); a wild one as vanilla. */
    private double bossDamageFactor() {
        if (sovereign != null && level() instanceof ServerLevel sl && sl.getEntity(sovereign) instanceof VoidSovereign s && s.isAlive()) {
            return s.damageFactor();
        }
        return 1.0;
    }
```

Remove the import `com.celestialascent.core.ModConfig` from `EnderColossus.java`, `SunHerald.java` and `BossMinion.java` if the compiler reports it unused (check with `grep -n "ModConfig\." <file>`). Finally confirm the spec's list is complete: `grep -rn "BOSS_DAMAGE_MULT" src/main/java --include=*.java | grep -v "/test/\|core/ModConfig.java\|difficulty/BossTuning.java"` must print nothing.

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_routing:'`
Expected: `All 7 required tests passed :)`.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass. (The old tests that compute an expected hit as `damage * ModConfig.BOSS_DAMAGE_MULT.get()` still hold: at the default config and with unarmored players the factor is that value.)

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/boss/BossMinion.java src/main/java/com/celestialascent/empire/EnderColossus.java src/main/java/com/celestialascent/stars/SunHerald.java src/main/java/com/celestialascent/abyss/VoidWraith.java src/main/java/com/celestialascent/test/DamageRoutingTests.java
git commit -F - <<'EOF'
B1: minions, Colossus bullets, Herald sun fire and Sovereign wraiths hit through the boss's damage factor

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 5: what players see

### Task 15: The chat line when a boss adapts

**Files:**
- Modify: `boss/CelestialBoss.java` (field `notice`; the end of `updateScaling`; new `announceScaling`), `datagen/LangGen.java` and `datagen/LangGenDe.java` (new `difficulty()` methods and their calls)
- Generated: `src/generated/resources/assets/celestialascent/lang/en_us.json`, `de_de.json`
- Test: `test/DifficultyVisibilityTests.java` (new)

The spec's example names the boss with its article ("The Frost Titan ...", "Der Frosttitan ..."), and German articles differ (das Wächterkonstrukt), so each boss gets a name-with-article key `boss.celestialascent.<id>.the`. The multipliers go out as translatable decimals (`message.celestialascent.decimal`: "%s.%s" / "%s,%s"), so each reader sees their own decimal mark.

- [ ] **Step 1: Write the failing tests**

Create `test/DifficultyVisibilityTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.titans.FrostTitan;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** What players see of B1 (spec §3): the chat line, the boss bar's star, the operator command. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class DifficultyVisibilityTests {
    private DifficultyVisibilityTests() {}

    static final String ADAPTS = "message.celestialascent.boss_adapts";

    /** Whether a test player was sent a system message with that key (its connection keeps every packet). */
    static boolean received(ServerPlayer p, String key) {
        if (!(p.connection.getConnection().channel() instanceof EmbeddedChannel channel)) return false;
        for (Object o : channel.outboundMessages()) {
            if (o instanceof ClientboundSystemChatPacket chat && chat.content().getContents() instanceof TranslatableContents t
                    && t.getKey().equals(key)) return true;
        }
        return false;
    }

    @GameTest(template = CoreTests.FLOOR, batch = "b1_chat")
    public static void chatLineReachesTheParticipants(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        DifficultyWiringTests.ascendant(h, p, true);
        boss.retune(BossTuning.DEFAULT);
        h.assertTrue(boss.gearMultipliers().health() > 1.05, "the scaling applies");
        h.assertTrue(received(p, ADAPTS), "the participant got the line");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = "b1_chat_off")
    public static void chatLineOffWithShowScalingFalse(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        DifficultyWiringTests.ascendant(h, p, true);
        boss.retune(BossTuning.DEFAULT.withShowScaling(false));
        h.assertTrue(boss.gearMultipliers().health() > 1.05, "the scaling applies");
        h.assertFalse(received(p, ADAPTS), "showScaling = false: no line");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = "b1_chat_quiet")
    public static void noChatLineWithoutScaling(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        p.getInventory().clearContent();
        boss.retune(BossTuning.DEFAULT);
        h.assertFalse(received(p, ADAPTS), "a bare player: x1, no line");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void chatLineIsTranslated(GameTestHelper h) {
        Map<String, String> en = GuideTests.langFile("en_us"), de = GuideTests.langFile("de_de");
        CoreTests.eq(h, "%s adapts to your gear: health ×%s, damage ×%s", en.get(ADAPTS), "English (run runData?)");
        CoreTests.eq(h, "%s passt sich eurer Ausrüstung an: Leben ×%s, Schaden ×%s", de.get(ADAPTS), "German");
        CoreTests.eq(h, "%s.%s", en.get("message.celestialascent.decimal"), "English decimal point");
        CoreTests.eq(h, "%s,%s", de.get("message.celestialascent.decimal"), "German decimal comma");
        for (String b : BossReference.BOSSES) {
            String key = "boss.celestialascent." + b + ".the";
            h.assertTrue(en.getOrDefault(key, "").startsWith("The "), "English name with its article: " + key);
            String d = de.getOrDefault(key, "");
            h.assertTrue(d.startsWith("Der ") || d.startsWith("Das ") || d.startsWith("Die "), "German name with its article: " + key);
        }
        h.succeed();
    }
}
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_chat|:chatlineistranslated$'`
Expected: FAIL: `chatLineReachesTheParticipants` ("the participant got the line") and `chatLineIsTranslated` (no such keys).

- [ ] **Step 3: Send the line**

In `boss/CelestialBoss.java` add the imports `com.celestialascent.boss.difficulty.ScalingNotice`. After the field `gearMult` add:

```java
    /** When the participants hear that it adapts to their gear (B1 spec §3); per fight, not saved. */
    private final ScalingNotice notice = new ScalingNotice();
```

At the end of `updateScaling()`, after the health rescale `if` block, add:

```java
        if (t.showScaling() && notice.update(gearMult.health(), gearMult.damage())) announceScaling(around);
```

and after `scaleToGear`, add:

```java
    /**
     * The chat line to the participants (B1 spec §3; {@link ScalingNotice} decides when): "The Frost Titan adapts to your
     * gear: health x1.6, damage x1.3", in the boss's colour.
     */
    private void announceScaling(List<Player> around) {
        Component msg = Component.translatable("message.celestialascent.boss_adapts",
                Component.translatable("boss." + bossId().getNamespace() + "." + bossId().getPath() + ".the"),
                ScalingNotice.decimal(gearMult.health()), ScalingNotice.decimal(gearMult.damage())).withColor(stageColor());
        for (Player p : around) if (p instanceof ServerPlayer sp) sp.sendSystemMessage(msg);
    }
```

- [ ] **Step 4: Add the strings**

In `datagen/LangGen.java`, after the call `voidSovereign();` in `addTranslations()`, add `difficulty();`, and add the method:

```java
    // ---- B1: boss difficulty (the chat line when a boss adapts to the players' gear) ----

    private void difficulty() {
        add("message.celestialascent.boss_adapts", "%s adapts to your gear: health ×%s, damage ×%s");
        add("message.celestialascent.decimal", "%s.%s");
        add("boss.celestialascent.frost_titan.the", "The Frost Titan");
        add("boss.celestialascent.tide_titan.the", "The Tide Titan");
        add("boss.celestialascent.storm_titan.the", "The Storm Titan");
        add("boss.celestialascent.magma_titan.the", "The Magma Titan");
        add("boss.celestialascent.sentinel_construct.the", "The Sentinel Construct");
        add("boss.celestialascent.ender_colossus.the", "The Ender Colossus");
        add("boss.celestialascent.astral_seraph.the", "The Astral Seraph");
        add("boss.celestialascent.nebula_leviathan.the", "The Nebula Leviathan");
        add("boss.celestialascent.sun_herald.the", "The Sun Herald");
        add("boss.celestialascent.void_sovereign.the", "The Void Sovereign");
    }
```

In `datagen/LangGenDe.java`, after the call `voidSovereign();` in the static block, add `difficulty();`, and add the method:

```java
    // ---- B1: boss difficulty ----

    private static void difficulty() {
        de("message.celestialascent.boss_adapts", "%s passt sich eurer Ausrüstung an: Leben ×%s, Schaden ×%s");
        de("message.celestialascent.decimal", "%s,%s");
        de("boss.celestialascent.frost_titan.the", "Der Frosttitan");
        de("boss.celestialascent.tide_titan.the", "Der Gezeitentitan");
        de("boss.celestialascent.storm_titan.the", "Der Sturmtitan");
        de("boss.celestialascent.magma_titan.the", "Der Magmatitan");
        de("boss.celestialascent.sentinel_construct.the", "Das Wächterkonstrukt");
        de("boss.celestialascent.ender_colossus.the", "Der Ender-Koloss");
        de("boss.celestialascent.astral_seraph.the", "Der Astralseraph");
        de("boss.celestialascent.nebula_leviathan.the", "Der Nebelleviathan");
        de("boss.celestialascent.sun_herald.the", "Der Sonnenherold");
        de("boss.celestialascent.void_sovereign.the", "Der Leerenherrscher");
    }
```

Run: `./gradlew runData`
Then: `git status --short`
Expected: only `LangGen.java`, `LangGenDe.java`, `CelestialBoss.java`, the new test and the two generated lang files changed.

- [ ] **Step 5: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_chat|:chatlineistranslated$'`
Expected: `All 4 required tests passed :)`.

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/datagen/LangGen.java src/main/java/com/celestialascent/datagen/LangGenDe.java src/main/java/com/celestialascent/test/DifficultyVisibilityTests.java src/generated/resources/assets/celestialascent/lang/
git commit -F - <<'EOF'
B1: the chat line when a boss adapts to the participants' gear (EN, DE)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 16: The boss bar's ✦ under Finale

**Files:**
- Modify: `boss/BossStagePayload.java` (a `finale` flag, a hand-written codec: `StreamCodec.composite` takes at most six fields), `boss/CelestialBoss.java` (`sendStage`, `refreshBarName`, `setCustomName`, the end of `updateScaling`, new `finaleMarked`, `barName`, field `finaleShown`), `client/BossBarOverlay.java` (`Info`, `accept`, the name line)
- Test: `test/DifficultyVisibilityTests.java` (two tests)

- [ ] **Step 1: Write the failing tests**

Add to `test/DifficultyVisibilityTests.java` (imports: `com.celestialascent.boss.BossStagePayload`, `com.celestialascent.boss.difficulty.Preset`, `io.netty.buffer.ByteBuf`, `io.netty.buffer.Unpooled`, `net.minecraft.resources.ResourceLocation`, `java.util.UUID`):

```java
    /** The payload carries the finale flag with the other two, in every combination. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void stagePayloadCarriesTheFinaleFlag(GameTestHelper h) {
        ResourceLocation frost = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "frost_titan");
        for (int flags = 0; flags < 8; flags++) {
            BossStagePayload m = new BossStagePayload(UUID.randomUUID(), frost, 2, 0x7FE6F5, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0);
            ByteBuf buf = Unpooled.buffer();
            BossStagePayload.STREAM_CODEC.encode(buf, m);
            CoreTests.eq(h, m, BossStagePayload.STREAM_CODEC.decode(buf), "round trip, flags " + flags);
        }
        h.succeed();
    }

    /** Under Finale the boss bar names the boss with a star; under every other preset it is unchanged. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_bar")
    public static void finaleMarksTheBossBar(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.retune(BossTuning.forPreset(Preset.FINALE));
        h.assertTrue(boss.finaleMarked(), "finale marks the bar");
        h.assertTrue(boss.barName().getString().contains("\u2726"), "the bar's name has the star: " + boss.barName().getString());
        boss.retune(BossTuning.forPreset(Preset.RELAXED));
        h.assertFalse(boss.finaleMarked(), "relaxed does not");
        h.assertFalse(boss.barName().getString().contains("\u2726"), "nor its name");
        boss.discard();
        h.succeed();
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `constructor BossStagePayload ... cannot be applied` (7 arguments) and `cannot find symbol ... finaleMarked()`.

- [ ] **Step 3: Carry the flag**

Replace the record header, codec and imports of `boss/BossStagePayload.java` with (keep `type()` and `handle` as they are):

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
 * Server to client: which boss a boss bar belongs to, its stage, whether it is exhausted (staggered) and whether the
 * server plays Modpack Finale (B1: a star after the name), for the custom boss bar; {@code announce} plays the stage
 * banner because the boss has just evolved. Sent when the player starts seeing the boss, when it evolves, when a stagger
 * begins or ends and when the preset changes. The three flags travel in one byte.
 */
public record BossStagePayload(UUID bar, ResourceLocation boss, int stage, int color, boolean announce, boolean staggered,
                               boolean finale) implements CustomPacketPayload {
    public static final Type<BossStagePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "boss_stage"));
    public static final StreamCodec<ByteBuf, BossStagePayload> STREAM_CODEC = StreamCodec.of(BossStagePayload::write, BossStagePayload::read);

    private static void write(ByteBuf buf, BossStagePayload m) {
        UUIDUtil.STREAM_CODEC.encode(buf, m.bar);
        ResourceLocation.STREAM_CODEC.encode(buf, m.boss);
        ByteBufCodecs.VAR_INT.encode(buf, m.stage);
        ByteBufCodecs.INT.encode(buf, m.color);
        buf.writeByte((m.announce ? 1 : 0) | (m.staggered ? 2 : 0) | (m.finale ? 4 : 0));
    }

    private static BossStagePayload read(ByteBuf buf) {
        UUID bar = UUIDUtil.STREAM_CODEC.decode(buf);
        ResourceLocation boss = ResourceLocation.STREAM_CODEC.decode(buf);
        int stage = ByteBufCodecs.VAR_INT.decode(buf);
        int color = ByteBufCodecs.INT.decode(buf);
        int flags = buf.readByte();
        return new BossStagePayload(bar, boss, stage, color, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0);
    }
```

In `boss/CelestialBoss.java` add the imports `com.celestialascent.boss.difficulty.Preset` and `net.minecraft.network.chat.MutableComponent`. After the field `notice` add:

```java
    /** Whether the boss bar shows the Finale star now (to notice a preset change on a scaling update). */
    private boolean finaleShown;
```

Add after `announceScaling`:

```java
    /** Whether its boss bar shows the Modpack Finale star (B1 spec §3). */
    public boolean finaleMarked() {
        return tuning().preset() == Preset.FINALE;
    }

    /** The vanilla boss bar's name (GameTest hook). */
    public Component barName() {
        return bossEvent.getName();
    }
```

At the end of `updateScaling()`, before the chat-line line, add:

```java
        boolean finale = finaleMarked();
        if (finale != finaleShown) {
            finaleShown = finale;
            refreshBarName();
            syncBar();
        }
```

Replace `refreshBarName()` with:

```java
    private void refreshBarName() {
        Component stage = stageName();
        MutableComponent name = Component.empty().append(getDisplayName());
        if (finaleMarked()) name.append(Component.literal(" \u2726").withColor(stageColor())); // Modpack Finale (B1)
        if (stage != null) name.append(Component.literal(" \u00B7 ").withColor(0xAAAAAA)).append(stage.copy().withColor(stageColor()));
        bossEvent.setName(name);
    }
```

In `setCustomName(Component name)`, replace `bossEvent.setName(getDisplayName());` with `refreshBarName();`. In `sendStage`, replace the payload with:

```java
                new BossStagePayload(bossEvent.getId(), bossId(), phase(), stageColor(), announce, isStaggered(), finaleMarked()));
```

In `client/BossBarOverlay.java` make the record `private record Info(ResourceLocation boss, int stage, int color, long changedAt, boolean staggered, boolean finale) {}`, pass `m.finale()` as the last argument in `accept`'s `new Info(...)`, and replace the name line in `bossBar` with:

```java
        net.minecraft.network.chat.MutableComponent name = Component.translatable("entity." + info.boss().getNamespace() + "."
                + info.boss().getPath()).withStyle(ChatFormatting.BOLD);
        if (info.finale()) name.append(" \u2726"); // Modpack Finale (B1)
```

Check that no other code builds a `BossStagePayload`: `grep -rn "new BossStagePayload" src/main/java` must show only `CelestialBoss.sendStage` and the test.

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_bar:|:stagepayloadcarriesthefinaleflag$'`
Expected: `All 2 required tests passed :)`.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/boss/BossStagePayload.java src/main/java/com/celestialascent/boss/CelestialBoss.java src/main/java/com/celestialascent/client/BossBarOverlay.java src/main/java/com/celestialascent/test/DifficultyVisibilityTests.java
git commit -F - <<'EOF'
B1: a star after the boss's name on its bar under Modpack Finale

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 17: The Codex page "Difficulty" / "Schwierigkeit"

**Files:**
- Modify: `guide/GuideChapters.java` (a new chapter right after `boss_fights`)
- Generated: the two lang files
- Test: `test/GuideTests.java` (`difficultyChapter`)

- [ ] **Step 1: Write the failing test**

Add to `test/GuideTests.java` (imports: `com.celestialascent.boss.difficulty.FightPace`, `com.celestialascent.boss.difficulty.GearScaling`, `com.celestialascent.boss.difficulty.Preset`):

```java
    /**
     * The Difficulty chapter (B1 spec §3): right after Boss Fights, every string in both generated language files, and its
     * numbers the ones the code uses (Preset, GearScaling, FightPace, CelestialBoss.SCALING_EVERY), in German with German
     * numbers.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void difficultyChapter(GameTestHelper h) {
        GuideBook.Chapter c = GuideChapters.byId("difficulty");
        h.assertTrue(c != null, "the codex has a difficulty chapter");
        List<String> order = GuideChapters.ALL.stream().map(GuideBook.Chapter::id).toList();
        h.assertTrue(order.indexOf("difficulty") == order.indexOf("boss_fights") + 1, "right after Boss Fights: " + order);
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
        }
        String p = GuideBook.PREFIX + "difficulty.";
        String presets = en.get(p + "presets.list");
        for (String part : List.of(pct(Preset.RELAXED.health) + "%% health", pct(Preset.RELAXED.damage) + "%% damage",
                pct(Preset.RELAXED.attackPace - 1) + "%% more time between attacks", pct(Preset.FINALE.health) + "%% health",
                pct(Preset.FINALE.damage) + "%% damage", pct(1 - Preset.FINALE.attackPace) + "%% less time between attacks", "\u2726")) {
            h.assertTrue(presets.contains(part), "presets text says \"" + part + "\": " + presets);
        }
        String gear = en.get(p + "gear.text");
        for (String part : List.of("every " + seconds(CelestialBoss.SCALING_EVERY) + " seconds",
                num(GearScaling.MAX_HEALTH) + " times its health", num(GearScaling.MAX_DAMAGE) + " times its damage")) {
            h.assertTrue(gear.contains(part), "gear text says \"" + part + "\": " + gear);
        }
        String net = en.get(p + "net.text");
        for (String part : List.of(pct(Preset.STANDARD.minFightShare) + "%%", pct(Preset.FINALE.minFightShare) + "%%",
                "in any " + seconds(FightPace.WINDOW) + " seconds")) {
            h.assertTrue(net.contains(part), "safety net text says \"" + part + "\": " + net);
        }
        String dePresets = de.get(p + "presets.list"), deGear = de.get(p + "gear.text"), deNet = de.get(p + "net.text");
        for (String part : List.of(pct(Preset.RELAXED.health) + " %% Lebenspunkte", pct(Preset.RELAXED.damage) + " %% Schaden",
                pct(Preset.RELAXED.attackPace - 1) + " %% mehr Zeit", pct(Preset.FINALE.health) + " %% Lebenspunkte",
                pct(Preset.FINALE.damage) + " %% Schaden", pct(1 - Preset.FINALE.attackPace) + " %% weniger Zeit")) {
            h.assertTrue(dePresets.contains(part), "German presets text says \"" + part + "\": " + dePresets);
        }
        for (String part : List.of("alle " + secondsDe(CelestialBoss.SCALING_EVERY) + " Sekunden",
                "das " + numDe(GearScaling.MAX_HEALTH) + "-Fache seiner Lebenspunkte", "das " + numDe(GearScaling.MAX_DAMAGE) + "-Fache seines Schadens")) {
            h.assertTrue(deGear.contains(part), "German gear text says \"" + part + "\": " + deGear);
        }
        for (String part : List.of(pct(Preset.STANDARD.minFightShare) + " %%", pct(Preset.FINALE.minFightShare) + " %%",
                "In " + secondsDe(FightPace.WINDOW) + " Sekunden")) {
            h.assertTrue(deNet.contains(part), "German safety net text says \"" + part + "\": " + deNet);
        }
        for (String text : List.of(dePresets, deGear, deNet)) {
            h.assertFalse(text.matches("(?s).*\\d\\.\\d.*"), "no decimal point in German: " + text);
            h.assertFalse(text.matches("(?s).*\\d%.*"), "a space before the percent sign in German: " + text);
        }
        h.succeed();
    }

    /** A share as a whole percent ("70"). */
    private static int pct(double share) {
        return (int) Math.round(share * 100);
    }

    /** A number as the texts write it: "4", "2.5". */
    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((int) v) : String.valueOf(v);
    }

    private static String numDe(double v) {
        return num(v).replace('.', ',');
    }
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew runGameTestServer -PtestOnly=':difficultychapter$'`
Expected: FAIL, "the codex has a difficulty chapter".

- [ ] **Step 3: Write the chapter**

In `guide/GuideChapters.java`, right after the `boss_fights` chapter's `.build(),`, insert:

```java
            // ------------------------------------------------------------------ difficulty (B1)
            // The numbers mirror Preset, GearScaling, FightPace and CelestialBoss.SCALING_EVERY; GuideTests checks them.
            chapter("difficulty", com.celestialascent.weapons.Weapons.get(com.celestialascent.armor.SetId.ASCENDANT, com.celestialascent.weapons.WeaponKind.SWORD), "Difficulty", "Schwierigkeit")
                    .p("intro",
                            "How hard the bosses are is the server owner's choice: one setting in the config, the difficulty preset, applies to every boss. Standard is the default, and it is how this book describes every boss.",
                            "Wie schwer die Bosse sind, entscheidet der Serverbetreiber: Eine Einstellung in der Konfiguration, die Schwierigkeitsstufe, gilt für alle Bosse. Standard ist voreingestellt, und so beschreibt dieses Buch jeden Boss.")
                    .h("presets", "Three presets", "Drei Stufen")
                    .p("presets.list",
                            "Relaxed: 70%% health, 70%% damage, 25%% more time between attacks. Bosses ignore your gear and have no minimum fight length.\n\nStandard: the bosses as this book describes them.\n\nModpack Finale: 125%% health, 150%% damage, 20%% less time between attacks. Bosses size up your gear in full. Their boss bars show a ✦ after the name.",
                            "Entspannt: 70 %% Lebenspunkte, 70 %% Schaden, 25 %% mehr Zeit zwischen den Angriffen. Bosse achten nicht auf deine Ausrüstung und haben keine Mindestkampfdauer.\n\nStandard: die Bosse, wie dieses Buch sie beschreibt.\n\nModpack-Finale: 125 %% Lebenspunkte, 150 %% Schaden, 20 %% weniger Zeit zwischen den Angriffen. Bosse schätzen deine Ausrüstung voll ein. Ihre Lebensleisten zeigen ein ✦ hinter dem Namen.")
                    .tip("presets.config",
                            "Server owners: bosses.preset = relaxed, standard or finale. Each boss also has a section of its own (bosses.frost_titan and so on) to change just its values.",
                            "Für Serverbetreiber: bosses.preset = relaxed, standard oder finale. Jeder Boss hat außerdem einen eigenen Abschnitt (bosses.frost_titan und so weiter), um nur seine Werte zu ändern.")
                    .h("gear", "Your gear", "Deine Ausrüstung")
                    .p("gear.text",
                            "Bosses size up the gear of everyone fighting them when the fight starts and every 5 seconds after: the best melee weapon on your hotbar (its damage with enchantments, times its attack speed) and your armor (health, armor, toughness and Protection). Gear stronger than what this mod gives you before that boss makes it tougher, at most 4 times its health and 2.5 times its damage. Weaker gear never makes a boss weaker.",
                            "Bosse schätzen die Ausrüstung aller ein, die gegen sie kämpfen, zu Beginn des Kampfes und danach alle 5 Sekunden: die beste Nahkampfwaffe in deiner Schnellleiste (ihr Schaden mit Verzauberungen mal ihre Angriffsgeschwindigkeit) und deine Rüstung (Lebenspunkte, Rüstung, Härte und Schutz). Ausrüstung, die stärker ist als das, was dir diese Mod vor diesem Boss gibt, macht ihn zäher, höchstens das 4-Fache seiner Lebenspunkte und das 2,5-Fache seines Schadens. Schwächere Ausrüstung macht einen Boss nie schwächer.")
                    .tip("gear.ratchet",
                            "Bringing out your best weapon later doesn't help: in each fight a player counts with the best gear they have shown. A chat line tells you when a boss adapts to your gear.",
                            "Die beste Waffe erst später hervorzuholen, hilft nicht: In jedem Kampf zählt ein Spieler mit der besten Ausrüstung, die er gezeigt hat. Eine Chatzeile sagt dir, wenn sich ein Boss an eure Ausrüstung anpasst.")
                    .tip("gear.counters",
                            "A weapon a boss is weak to doesn't count extra: bringing the right weapon never makes a boss tougher.",
                            "Eine Waffe, gegen die ein Boss schwach ist, zählt nicht extra: Die richtige Waffe macht einen Boss nie zäher.")
                    .h("net", "No melting", "Kein Wegschmelzen")
                    .p("net.text",
                            "Every boss has a fight length it is meant to last. Under Standard it can't die faster than in 40%% of it, under Modpack Finale 70%%: in any 5 seconds a boss loses at most its share of health. A short burst gets through; sustained damage from turrets, pets, magic or damage over time doesn't. When it holds damage back, the boss shimmers.",
                            "Jeder Boss hat eine Kampfdauer, die er halten soll. Unter Standard kann er nicht schneller sterben als in 40 %% davon, unter Modpack-Finale 70 %%: In 5 Sekunden verliert ein Boss höchstens seinen Anteil an Lebenspunkten. Ein kurzer Ausbruch kommt durch, anhaltender Schaden von Geschütztürmen, Haustieren, Magie oder Schaden über Zeit nicht. Hält er Schaden zurück, schimmert der Boss.")
                    .tip("net.relaxed",
                            "Under Relaxed there is no such limit.",
                            "Unter Entspannt gibt es diese Grenze nicht.")
                    .build(),
```

Run: `./gradlew runData`, then `git status --short` (only `GuideChapters.java`, `GuideTests.java` and the two lang files).

- [ ] **Step 4: Run the guide tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly=':(difficultychapter|bossfightschapter|codextextiscomplete|codexheadingskeeptheirtext|nextstepfollowstheladder)$'`
Expected: `All 5 required tests passed :)`. If `codexHeadingsKeepTheirText` fails on a new heading, shorten that heading's text in both languages (it checks that a heading fits its line) and rerun `runData`.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/guide/GuideChapters.java src/main/java/com/celestialascent/test/GuideTests.java src/generated/resources/assets/celestialascent/lang/
git commit -F - <<'EOF'
B1: Codex chapter Difficulty / Schwierigkeit (presets, gear scaling, safety net)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 18: `/celestialascent boss info`

**Files:**
- Create: `boss/difficulty/BossInfo.java`, `boss/difficulty/BossCommands.java`
- Test: `test/DifficultyVisibilityTests.java` (one test)

`core/DebugCommands` registers only in development (`FMLEnvironment.production` returns early), but server owners of modpacks need this command, so it registers in production too, in its own class (as `RetrogenCommands` does; Brigadier merges the `celestialascent` roots). Operators only (permission 2). The text is plain English, as the other operator commands.

- [ ] **Step 1: Write the failing test**

Add to `test/DifficultyVisibilityTests.java` (imports: `com.celestialascent.boss.difficulty.BossInfo`, `net.minecraft.commands.CommandSource`, `net.minecraft.commands.CommandSourceStack`, `net.minecraft.network.chat.Component`, `net.minecraft.world.phys.Vec2`, `java.util.ArrayList`, `java.util.List`):

```java
    /** The operator command names the preset, the values, each participant's scores and ratios, and the safety net. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_info")
    public static void bossInfoNamesPresetGearAndNet(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        DifficultyWiringTests.ascendant(h, p, false);
        boss.retune(BossTuning.DEFAULT);
        List<String> lines = BossInfo.lines(boss);
        String all = String.join("\n", lines);
        for (String part : List.of("celestialascent:frost_titan", "preset: standard", "gear scaling 0.50", "min fight 40%",
                "player " + p.getScoreboardName() + ": offense", "safety net: lost")) {
            h.assertTrue(all.contains(part), "info shows \"" + part + "\":\n" + all);
        }
        List<String> said = new ArrayList<>();
        CommandSource sink = new CommandSource() {
            @Override public void sendSystemMessage(Component c) { said.add(c.getString()); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        CommandSourceStack src = new CommandSourceStack(sink, boss.position(), Vec2.ZERO, h.getLevel(), 4, "b1", Component.literal("b1"),
                h.getLevel().getServer(), null);
        h.getLevel().getServer().getCommands().performPrefixedCommand(src, "celestialascent boss info");
        CoreTests.eq(h, lines, said, "the command says the same lines");
        CoreTests.cleanUp(h, boss, p);
        h.succeed();
    }
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... class BossInfo`.

- [ ] **Step 3: Implement the lines and the command**

Create `boss/difficulty/BossInfo.java`:

```java
package com.celestialascent.boss.difficulty;

import com.celestialascent.boss.CelestialBoss;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The text of {@code /celestialascent boss info} (B1 spec §3): plain English for operators. */
public final class BossInfo {
    private BossInfo() {}

    public static List<String> lines(CelestialBoss boss) {
        List<String> out = new ArrayList<>();
        BossTuning t = boss.tuning();
        out.add(String.format(Locale.ROOT, "%s at %d %d %d", boss.bossId(), boss.getBlockX(), boss.getBlockY(), boss.getBlockZ()));
        out.add(String.format(Locale.ROOT,
                "preset: %s | health x%.2f, damage x%.2f, attack pace x%.2f, gear scaling %.2f, min fight %.0f%%, reference gear x%.2f, +%.0f%% health per added player",
                t.preset().id, t.health(), t.damage(), t.attackPace(), t.gearScaling(), t.minFightShare() * 100, t.referenceGear(), t.perPlayer() * 100));
        GearScaling.Multipliers m = boss.gearMultipliers();
        out.add(String.format(Locale.ROOT, "max health %.1f (effective %.1f), damage factor x%.2f | gear: health x%.2f, damage x%.2f",
                boss.getMaxHealth(), boss.effectiveMaxHealth(), boss.damageFactor(), m.health(), m.damage()));
        BossReference.Row row = BossReference.row(boss.bossId().getPath());
        if (row != null) {
            double hit = row.typicalHit() * t.damage();
            double offenseRef = row.offense() * t.referenceGear(), defenseRef = GearScore.referenceDefense(row, hit) * t.referenceGear();
            for (Player p : boss.participants()) {
                double off = GearScore.offense(p, boss), def = GearScore.defense(p, boss, hit);
                GearScaling.Ratios best = boss.gearBest(p.getUUID());
                out.add(String.format(Locale.ROOT, "player %s: offense %.1f (x%.2f), defense %.1f (x%.2f), best this fight x%.2f / x%.2f",
                        p.getScoreboardName(), off, off / offenseRef, def, def / defenseRef,
                        best == null ? 0 : best.offense(), best == null ? 0 : best.defense()));
            }
        }
        double share = boss.paceWindowShare();
        out.add(Double.isInfinite(share) ? "safety net: off"
                : String.format(Locale.ROOT, "safety net: lost %.1f%% of %.1f%% in the last %d ticks (min fight %d of target %d ticks)",
                        boss.paceLost() * 100, share * 100, FightPace.WINDOW, boss.minFightTicks(), row == null ? 0 : row.targetTicks()));
        return out;
    }
}
```

Create `boss/difficulty/BossCommands.java`:

```java
package com.celestialascent.boss.difficulty;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /celestialascent boss info} (operators, also in production): for the nearest boss within {@link #RANGE} blocks,
 * the preset, its effective values, each participant's scores and ratios, the multipliers and the safety net's window.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class BossCommands {
    private BossCommands() {}

    /** How far the command looks for a boss (blocks). */
    public static final double RANGE = 128;

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("celestialascent").requires(s -> s.hasPermission(2))
                .then(Commands.literal("boss").then(Commands.literal("info").executes(ctx -> info(ctx.getSource())))));
    }

    public static int info(CommandSourceStack src) {
        CelestialBoss boss = nearest(src.getLevel(), src.getPosition());
        if (boss == null) {
            src.sendFailure(Component.literal("No Celestial Ascent boss within " + (int) RANGE + " blocks"));
            return 0;
        }
        for (String line : BossInfo.lines(boss)) src.sendSuccess(() -> Component.literal(line), false);
        return 1;
    }

    private static CelestialBoss nearest(ServerLevel level, Vec3 at) {
        CelestialBoss best = null;
        double bestDistance = Double.MAX_VALUE;
        for (CelestialBoss b : level.getEntitiesOfClass(CelestialBoss.class, new AABB(at, at).inflate(RANGE), CelestialBoss::isAlive)) {
            double d = b.distanceToSqr(at);
            if (d < bestDistance) {
                bestDistance = d;
                best = b;
            }
        }
        return best;
    }
}
```

- [ ] **Step 4: Run the test to see it pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_info:'`
Expected: `All 1 required tests passed :)`.

- [ ] **Step 5: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/boss/difficulty/BossInfo.java src/main/java/com/celestialascent/boss/difficulty/BossCommands.java src/main/java/com/celestialascent/test/DifficultyVisibilityTests.java
git commit -F - <<'EOF'
B1: /celestialascent boss info for operators (preset, values, participants' scores, safety net)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 6: the bench

### Task 19: The fight bench harness

**Files:**
- Create: `test/BossBench.java`, `test/BenchCompat.java`, `test/BenchTests.java`
- Test: `test/TestFilterTests.java` (one line)

The bench (spec §4) must run unchanged on 1.1.0 in Task 22: `BossBench`, `BenchGear`, `BenchTests` and `BossReference` use only what 1.1.0 also has (`CelestialBoss.hurt`, `isDeadOrDying`, `bossId`, `CoreTests.FLOOR`/`clearWeather`, the weapons and armor, `Titans.ELEMENT`). Everything else is in `BenchCompat`, which Task 22 replaces in the old code. One fight per batch: every other test's players would count as the boss's participants. Batches start with `bench_`, so a normal run leaves them out; `-Pbench` runs them.

- [ ] **Step 1: Write the failing check**

In `test/TestFilterTests.filterKeepsByBatchOrName`, before `h.succeed();`, add:

```java
        CoreTests.eq(h, TestFilter.BENCH_PREFIX, BossBench.BATCH_PREFIX, "one bench prefix for the filter and the bench");
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... BossBench`.

- [ ] **Step 3: Write the harness**

Create `test/BossBench.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The fight bench (B1 spec §4): one boss fight measured the same way every time, on 2.0 and (copied into a temporary
 * worktree, plan Task 22) on 1.1.0. What differs between the versions is in {@link BenchCompat}; this file uses only what
 * both have.
 * <ul>
 *   <li>Attackers: survival test players with the boss's reference gear ({@link BossReference}), kept at fixed spots round
 *       the boss and healed every tick (the boss's attacks still go through their real path onto them). Each hits through
 *       the real damage path, {@code boss.hurt} with a player attack for its attack damage plus its enchantment damage, every
 *       {@code ceil(20 / attack speed)} ticks whenever the boss can be hurt (ideal uptime), their swings spread evenly.</li>
 *   <li>Chores ({@link BenchCompat#chores}): what a group breaks or kills in a real fight, done by a helper
 *       {@link #REACTION} ticks after it appears, without costing the attackers time.</li>
 *   <li>Recorded: the fight length in ticks the boss could be hurt (scenes and transitions left out: the safety net's
 *       target length is in these ticks), the total ticks, the most adds alive at once, whether it ended.</li>
 * </ul>
 */
public final class BossBench {
    private BossBench() {}

    /** Every bench batch starts with this; TestFilter runs them only with -Pbench. */
    public static final String BATCH_PREFIX = "bench_";
    public static final String LOG = "[Bench]";
    /** Ticks a chore waits for its helper (an add to kill, a crystal to break). */
    public static final int REACTION = 100;
    /** The longest fight the bench waits for. */
    public static final int MAX_TICKS = 36_000;
    /** Where the boss stands, and how far from its feet the attackers stand. */
    static final BlockPos AT = new BlockPos(8, 2, 8);
    static final double RING = 3.5;

    /**
     * The 1.1.0 baseline (plan Task 22): fight ticks at reference gear by "boss_players". A Standard fight of the 2.0 bench
     * with an entry must land within ±20 % of it (spec §4, BenchTests.check).
     */
    public static final Map<String, Integer> BASELINE_110 = Map.of();

    public record Result(String boss, String preset, int players, int fightTicks, int totalTicks, int maxAdds, boolean finished) {
        public String line() {
            return LOG + " version=" + BenchCompat.VERSION + " boss=" + boss + " preset=" + preset + " players=" + players
                    + " fightTicks=" + fightTicks + " totalTicks=" + totalTicks + " maxAdds=" + maxAdds + " finished=" + finished;
        }
    }

    /** One fight, set up on this tick; {@code done} gets the result once the boss dies or MAX_TICKS have passed. */
    public static void fight(GameTestHelper h, String bossId, String preset, int players, Consumer<Result> done) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        BossReference.Row row = BossReference.row(bossId);
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, bossId));
        CelestialBoss boss = (CelestialBoss) h.spawn(type, AT);
        BenchCompat.prepare(boss, preset);
        List<ServerPlayer> attackers = new ArrayList<>();
        List<Vec3> offsets = new ArrayList<>();
        for (int i = 0; i < players; i++) {
            double a = Math.PI * 2 * i / players;
            Vec3 off = new Vec3(Math.cos(a) * RING, 0, Math.sin(a) * RING);
            ServerPlayer p = player(h, boss.position().add(off));
            p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024);
            BenchGear.equip(p, row);
            p.setHealth(p.getMaxHealth());
            attackers.add(p);
            offsets.add(off);
        }
        int interval = (int) Math.ceil(20 / attackers.get(0).getAttributeValue(Attributes.ATTACK_SPEED));
        int[] ticks = {0, 0, 0}; // total, fight, most adds
        boolean[] over = {false};
        h.onEachTick(() -> {
            if (over[0]) return;
            if (!boss.isAlive() || boss.isDeadOrDying() || ticks[0] >= MAX_TICKS) {
                over[0] = true;
                Result r = new Result(bossId, preset, players, ticks[1], ticks[0], ticks[2], boss.isDeadOrDying());
                boss.discard();
                for (ServerPlayer p : attackers) h.getLevel().getServer().getPlayerList().remove(p);
                CoreTests.clearWeather(h.getLevel());
                done.accept(r);
                return;
            }
            ticks[0]++;
            for (int i = 0; i < attackers.size(); i++) {
                ServerPlayer p = attackers.get(i);
                Vec3 to = boss.position().add(offsets.get(i));
                p.teleportTo(to.x, to.y, to.z);
                p.setDeltaMovement(Vec3.ZERO);
                p.setHealth(p.getMaxHealth());
                p.clearFire();
                p.setTicksFrozen(0);
            }
            BenchCompat.chores(boss, ticks[0]);
            ticks[2] = Math.max(ticks[2], BenchCompat.adds(boss));
            if (!BenchCompat.canBeHurt(boss)) return;
            ticks[1]++;
            for (int i = 0; i < attackers.size(); i++) {
                if ((ticks[1] + i * interval / attackers.size()) % interval == 0) hit(boss, attackers.get(i));
            }
        });
    }

    /** One melee hit through the real damage path: the attack damage plus the enchantment damage, as Player.attack. */
    static void hit(CelestialBoss boss, ServerPlayer p) {
        DamageSource src = p.damageSources().playerAttack(p);
        float damage = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE);
        damage = EnchantmentHelper.modifyDamage(p.serverLevel(), p.getMainHandItem(), boss, src, damage);
        boss.hurt(src, damage);
    }

    /** A survival test player at an absolute position, built the same way in both versions. */
    static ServerPlayer player(GameTestHelper h, Vec3 at) {
        var server = h.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "bench"), false);
        ServerPlayer p = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(at.x, at.y, at.z);
        return p;
    }
}
```

Create `test/BenchCompat.java` (the 2.0 side):

```java
package com.celestialascent.test;

import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.empire.HealingCrystal;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.stars.AstralSeraph;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The 2.0 side of the fight bench: the intro skipped, a preset through {@code retune}, scenes as the time the boss can't be
 * hurt, and the chores a group does in a real fight. Task 22 swaps this file for the 1.1.0 one in the old code.
 */
final class BenchCompat {
    private BenchCompat() {}

    static final String VERSION = "2.0";

    static List<String> presets() {
        return List.of("relaxed", "standard", "finale");
    }

    static void prepare(CelestialBoss boss, String preset) {
        boss.skipIntro();
        boss.retune(BossTuning.forPreset(Preset.byName(preset)));
    }

    static boolean canBeHurt(CelestialBoss boss) {
        return !boss.inScene() && !boss.isDeadOrDying();
    }

    /** The Seraph's pillar crystals by "boss uuid/pillar": the bench tick each was first seen standing. */
    private static final Map<String, Integer> PILLAR_SEEN = new HashMap<>();

    /**
     * What a group deals with in a real fight, {@link BossBench#REACTION} ticks after it appears: the boss's minions die
     * (the Sentinel's shield drones among them), the Ender Colossus's healing crystals shatter, the Astral Seraph's pillar
     * crystals break.
     */
    static void chores(CelestialBoss boss, int tick) {
        ServerLevel level = (ServerLevel) boss.level();
        for (BossMinion m : boss.minions()) if (m.tickCount >= BossBench.REACTION) m.kill();
        for (HealingCrystal c : level.getEntitiesOfClass(HealingCrystal.class, boss.getBoundingBox().inflate(48))) {
            if (c.tickCount >= BossBench.REACTION) c.shatter();
        }
        if (boss instanceof AstralSeraph s) {
            for (int k = 0; k < AstralSeraph.PILLARS; k++) {
                String key = s.getStringUUID() + "/" + k;
                BlockPos crystal = s.pillarCrystal(k);
                if (crystal == null) {
                    PILLAR_SEEN.remove(key);
                    continue;
                }
                int seen = PILLAR_SEEN.computeIfAbsent(key, x -> tick);
                if (tick - seen >= BossBench.REACTION) level.destroyBlock(crystal, false);
            }
        }
    }

    /** Adds alive now: its minions and, for the Ender Colossus, its guards. */
    static int adds(CelestialBoss boss) {
        AABB around = boss.getBoundingBox().inflate(64);
        int guards = boss.level().getEntitiesOfClass(SentinelConstruct.class, around, g -> g != boss && g.minorBoss() && g.isAlive()).size();
        return boss.minionCount() + guards;
    }
}
```

Create `test/BenchTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.BossReference;
import com.mojang.logging.LogUtils;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** The fight bench's runs (B1 spec §4): every boss, every preset BenchCompat knows, 1 and 4 players, one fight per batch. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BenchTests {
    private BenchTests() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    @GameTestGenerator
    public static Collection<TestFunction> fights() {
        List<TestFunction> out = new ArrayList<>();
        for (String boss : BossReference.BOSSES) {
            for (String preset : BenchCompat.presets()) {
                for (int players : new int[]{1, 4}) {
                    String name = BossBench.BATCH_PREFIX + "fight_" + boss + "_" + preset + "_" + players;
                    out.add(new TestFunction(name, name, CelestialAscent.MODID + ":" + CoreTests.FLOOR, BossBench.MAX_TICKS + 400, 0, true,
                            h -> BossBench.fight(h, boss, preset, players, r -> check(h, r))));
                }
            }
        }
        return out;
    }

    /** Logs the result; a Standard fight with a 1.1.0 baseline must land within ±20 % of it (spec §4). */
    static void check(GameTestHelper h, BossBench.Result r) {
        LOGGER.info(r.line());
        if (!r.finished()) {
            h.fail("the fight did not end within " + BossBench.MAX_TICKS + " ticks: " + r.line());
            return;
        }
        Integer base = BossBench.BASELINE_110.get(r.boss() + "_" + r.players());
        if (BenchCompat.VERSION.equals("2.0") && r.preset().equals("standard") && base != null) {
            double ratio = (double) r.fightTicks() / base;
            if (ratio < 0.8 || ratio > 1.2) {
                h.fail(String.format(java.util.Locale.ROOT, "%s: %d fight ticks, 1.1.0 had %d (x%.2f, outside ±20 %%)", r.boss(),
                        r.fightTicks(), base, ratio));
                return;
            }
        }
        h.succeed();
    }
}
```

- [ ] **Step 4: Run one fight to see the bench work**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_frost_titan_standard_1:'`
Expected: `All 1 required tests passed :)`, and `grep -o "\[Bench\].*" run/logs/latest.log` prints one line `[Bench] version=2.0 boss=frost_titan preset=standard players=1 fightTicks=<n> totalTicks=<m> maxAdds=<k> finished=true`, with `<n>` within a factor of 2 of the row's estimate (860). If the fight does not end, look at the log for the boss getting stuck invulnerable (a chore the bench lacks) and add it to `BenchCompat.chores`.

- [ ] **Step 5: Run the subset filter tests and the full suite**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_pure:'` (expected: all pass), then `./gradlew runGameTestServer` (expected: all pass; the log's `[TestFilter]` line shows the 60 bench tests left out).

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/test/BossBench.java src/main/java/com/celestialascent/test/BenchCompat.java src/main/java/com/celestialascent/test/BenchTests.java src/main/java/com/celestialascent/test/TestFilterTests.java
git commit -F - <<'EOF'
B1: the fight bench (reference-gear attackers, ideal uptime, chores, one fight per batch, -Pbench)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 20: The attack survey (damage per attack, damage over time, the capped hit)

**Files:**
- Create: `test/AttackSurvey.java`

Per boss (one test per batch, `bench_survey_<boss>`), on 2.0 only: the boss is loaded into each stage in turn (as `FrostTitanTests.titan` does), every attack is forced once in the lowest stage it runs in on a survival victim standing in range in front of it (healed every tick, kept on its spot, 1024 max health so nothing kills it), and the victim's health lost per tick is recorded over the attack and `TAIL` ticks after. Per attack: the largest single hit, the total to a player who stands still, and the most damage in any 20 ticks (stacked hazards included). Per boss: the typical hit (the median of the attacks' largest hits, rounded to 0.5) and the capped hit's poise share (one player hit far above the 8 % cap, through the boss's armor). Effects' own damage (Wither, poison) is not measured: test players never tick their effects. Legacy tuning (no gear scaling, no safety net): the raw moveset at damage ×1.

- [ ] **Step 1: Write the survey**

Create `test/AttackSurvey.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** The attack survey (B1 spec §4, "the damage each attack deals"): see plan Task 20. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AttackSurvey {
    private AttackSurvey() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String LOG = "[Survey]";
    /** Ticks recorded after an attack ends (lingering hazards), and between two attacks. */
    static final int TAIL = 100, GAP = 20;
    /** The boss stands in the floor (it cannot walk off), facing the victim to its north. */
    static final BlockPos BOSS_AT = new BlockPos(8, 1, 13);

    @GameTestGenerator
    public static Collection<TestFunction> surveys() {
        List<TestFunction> out = new ArrayList<>();
        for (String boss : BossReference.BOSSES) {
            String name = BossBench.BATCH_PREFIX + "survey_" + boss;
            out.add(new TestFunction(name, name, CelestialAscent.MODID + ":" + CoreTests.FLOOR, 20_000, 0, true, h -> run(h, boss)));
        }
        return out;
    }

    /** What one attack dealt to a player standing in it. */
    record Row(String attack, int stage, float maxHit, float total, float maxDps) {}

    /** The median of the attacks' largest single hits (those that hit at all), rounded to 0.5: the boss's typical hit. */
    static double typicalHit(List<Row> rows) {
        List<Float> hits = rows.stream().map(Row::maxHit).filter(v -> v > 0.01f).sorted().toList();
        if (hits.isEmpty()) return 0;
        int n = hits.size();
        double median = n % 2 == 1 ? hits.get(n / 2) : (hits.get(n / 2 - 1) + hits.get(n / 2)) / 2.0;
        return Math.round(median * 2) / 2.0;
    }

    private static final class Survey {
        final String bossId;
        final EntityType<?> type;
        final ServerPlayer victim;
        final double floorY;
        final List<BossAttack> todo = new ArrayList<>();
        final List<Row> rows = new ArrayList<>();
        final List<Float> losses = new ArrayList<>();
        CelestialBoss boss;
        BossAttack current;
        Vec3 spot;
        int stage = -1, ticksLeft, wait;
        boolean done;

        Survey(String bossId, EntityType<?> type, ServerPlayer victim, double floorY) {
            this.bossId = bossId;
            this.type = type;
            this.victim = victim;
            this.floorY = floorY;
        }
    }

    static void run(GameTestHelper h, String bossId) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, bossId));
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024);
        victim.setHealth(victim.getMaxHealth());
        Survey s = new Survey(bossId, type, victim, h.absoluteVec(new Vec3(0, 2, 0)).y);
        // The capped hit: one player hit far above the 8 % cap on a fresh boss, through its armor.
        CelestialBoss first = spawnInStage(h, type, 0);
        first.retune(BossTuning.legacy());
        first.invulnerableTime = 0;
        float before = first.getHealth();
        first.hurt(victim.damageSources().playerAttack(victim), 1e6f);
        LOGGER.info("{} boss={} cappedShare={}", LOG, bossId, String.format(Locale.ROOT, "%.4f", (before - first.getHealth()) / first.getMaxHealth()));
        first.discard();
        h.onEachTick(() -> step(h, s));
    }

    /** A boss loaded straight into a stage (no stage change, no intro), in the floor at BOSS_AT, facing north. */
    static CelestialBoss spawnInStage(GameTestHelper h, EntityType<?> type, int stage) {
        CelestialBoss b = (CelestialBoss) type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", stage);
        tag.putBoolean("IntroDone", true);
        b.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(BOSS_AT));
        b.moveTo(pos.x, pos.y, pos.z, 180, 0);
        h.getLevel().addFreshEntity(b);
        return b;
    }

    private static void heal(ServerPlayer p) {
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        p.setTicksFrozen(0);
    }

    private static void step(GameTestHelper h, Survey s) {
        if (s.done) return;
        if (s.wait > 0) {
            s.wait--;
            return;
        }
        if (s.current == null) {
            if (s.todo.isEmpty()) {
                if (s.boss != null) {
                    for (BossMinion m : s.boss.minions()) m.discard();
                    AiRuleTests.unpin(s.boss);
                    s.boss.discard();
                    s.boss = null;
                }
                if (++s.stage > 2) {
                    finish(h, s);
                    return;
                }
                s.boss = spawnInStage(h, s.type, s.stage);
                s.boss.retune(BossTuning.legacy());
                AiRuleTests.idle(s.boss);
                AiRuleTests.pin(s.boss, s.victim);
                for (BossAttack a : s.boss.moveset()) if (a.minPhase() == s.stage) s.todo.add(a); // each attack once, in its lowest stage
                s.wait = GAP;
                return;
            }
            if (s.victim.tickCount <= 61) return; // the victim's own spawn protection
            s.current = s.todo.remove(0);
            double d = Mth.clamp(Math.max(s.current.minRange() + 1, 3), 3, Math.min(s.current.maxRange() - 0.5, 10));
            s.spot = new Vec3(s.boss.getX(), s.floorY, s.boss.getZ() - d);
            heal(s.victim);
            s.victim.removeAllEffects();
            s.victim.teleportTo(s.spot.x, s.spot.y, s.spot.z);
            s.boss.setTarget(s.victim);
            s.boss.forceAttack(s.current, s.victim);
            s.losses.clear();
            s.ticksLeft = s.current.duration() + TAIL;
            return;
        }
        s.losses.add(Math.max(0, s.victim.getMaxHealth() - s.victim.getHealth()));
        heal(s.victim);
        s.victim.teleportTo(s.spot.x, s.spot.y, s.spot.z);
        s.victim.setDeltaMovement(Vec3.ZERO);
        if (s.boss.isAlive()) s.boss.setTarget(s.victim);
        if (--s.ticksLeft <= 0) {
            float max = 0, total = 0, dps = 0;
            for (int i = 0; i < s.losses.size(); i++) {
                max = Math.max(max, s.losses.get(i));
                total += s.losses.get(i);
                float window = 0;
                for (int k = i; k < Math.min(s.losses.size(), i + 20); k++) window += s.losses.get(k);
                dps = Math.max(dps, window);
            }
            Row r = new Row(s.current.id, s.stage, max, total, dps);
            s.rows.add(r);
            LOGGER.info("{} boss={} stage={} attack={} maxHit={} total={} dps={}", LOG, s.bossId, r.stage(), r.attack(),
                    String.format(Locale.ROOT, "%.2f", r.maxHit()), String.format(Locale.ROOT, "%.2f", r.total()),
                    String.format(Locale.ROOT, "%.2f", r.maxDps()));
            for (BossMinion m : s.boss.minions()) m.discard();
            s.current = null;
            s.wait = GAP;
        }
    }

    private static void finish(GameTestHelper h, Survey s) {
        s.done = true;
        double typical = typicalHit(s.rows);
        LOGGER.info("{} boss={} typicalHit={}", LOG, s.bossId, typical);
        h.getLevel().getServer().getPlayerList().remove(s.victim);
        h.succeed();
    }
}
```

- [ ] **Step 2: Run it for one boss**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_survey_frost_titan:'`
Expected: `All 1 required tests passed :)`; `grep -o "\[Survey\].*" run/logs/latest.log` prints `cappedShare=`, one line per Frost Titan attack (`slam`, `ice_spikes`, ...) and `typicalHit=`. Most attacks show `maxHit > 0`; an attack with `maxHit=0.00` that should hit means the victim stood outside its zone: widen its spot rule only if more than a third of a boss's attacks read 0 (the median ignores zeros).

- [ ] **Step 3: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass (the survey is a bench batch: left out).

- [ ] **Step 4: Commit**

```bash
git add src/main/java/com/celestialascent/test/AttackSurvey.java
git commit -F - <<'EOF'
B1: attack survey (largest hit, total to a standing player, damage per 20 ticks, capped-hit share)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 21: Measure 2.0, set the reference's typical hits and target lengths, pin them

**Files:**
- Modify: `boss/difficulty/BossReference.java` (the ten rows' `typicalHit` and `targetTicks`), `test/BenchTests.java` (`check`), `test/AttackSurvey.java` (`finish`), `docs/bosses2/BALANCE.md`

- [ ] **Step 1: Run every bench batch**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'`
Expected: `All 70 required tests passed :)` (60 fights, 10 surveys; 20 to 60 minutes). A fight that does not end fails with its line: fix the cause (usually a chore) and rerun that batch only (`-PtestOnly='^bench_fight_<boss>_<preset>_<n>:'`).

- [ ] **Step 2: Write the numbers into `BALANCE.md`**

```bash
grep -o "\[Survey\].*" run/logs/latest.log
grep -o "\[Bench\].*" run/logs/latest.log
```
Under "Attack survey (2.0)" write one table per boss (`attack | stage | largest hit | total to a standing player | most in 20 ticks`) and a summary table (`boss | typical hit | capped-hit share`). Under "Fight bench (2.0)" write `boss | preset | players | fight ticks | total ticks | most adds`, plus a column Finale / Standard per boss and player count: the spec says Finale runs "about 25 % longer" (its health ×1.25 at reference gear); a ratio outside 1.15 to 1.35 goes into the report of this task with the boss's name (a chore or a phase-dependent mechanic the pace changes). Note the base commit.

- [ ] **Step 3: Set the reference rows by rule**

For each boss, in `BossReference.ROWS`:
- `typicalHit` := the survey's `typicalHit` for that boss (already the median rounded to 0.5);
- `targetTicks` := the bench's Standard 1-player `fightTicks` for that boss, rounded to the nearest 20.

Replace the comment over `ROWS` with `/** Typical hits from the attack survey, target lengths from the fight bench (Standard, 1 player): BALANCE.md. */`.

- [ ] **Step 4: Pin them**

In `test/BenchTests.check`, after the `!r.finished()` block, add:

```java
        BossReference.Row row = BossReference.row(r.boss());
        if (BenchCompat.VERSION.equals("2.0") && r.preset().equals("standard") && r.players() == 1
                && Math.abs(r.fightTicks() - row.targetTicks()) > 0.1 * row.targetTicks()) {
            h.fail(r.boss() + ": " + r.fightTicks() + " fight ticks, its target length is " + row.targetTicks()
                    + " (more than 10 % off: measure again and update BossReference, plan Task 21)");
            return;
        }
```

In `test/AttackSurvey.finish`, replace `h.succeed();` with:

```java
        double pinned = BossReference.row(s.bossId).typicalHit();
        if (Math.abs(typical - pinned) > 0.5) {
            h.fail(s.bossId + ": typical hit " + typical + ", BossReference says " + pinned + " (plan Task 21)");
            return;
        }
        h.succeed();
```

- [ ] **Step 5: Run the pinned batches again**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_(fight_[a-z_]+_standard_1|survey_[a-z_]+):'`
Expected: `All 20 required tests passed :)`.

- [ ] **Step 6: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass (the new targets change every boss's Standard safety net; tests that depend on it either compute it from the row, as `SafetyNetTests` does, or were pinned to legacy tuning in Task 12). An old test that fails now because a target got shorter (a tighter window) gets the rule of Task 11 step 5, reason "safety net (Task 21)".

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/boss/difficulty/BossReference.java src/main/java/com/celestialascent/test/BenchTests.java src/main/java/com/celestialascent/test/AttackSurvey.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1: measured typical hits and target fight lengths (survey, bench) in BossReference, pinned

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 7: the 1.1.0 baseline

### Task 22: Measure 1.1.0 with the same bench in a temporary worktree

**Files:**
- Modify (B1 branch): `test/BossBench.java` (`BASELINE_110`), `docs/bosses2/BALANCE.md`
- Temporary, never committed: `C:\modwork\ca_feature\bench110` (detached at `56f46e07`, the 1.1.0 release commit on develop)

1.1.0 has no intro, no presets, no scenes (a stage change is `transitionTicks`, `inTransition()`), no minions and no healing crystals; it has the bosses, the weapons, the armor, `Titans.ELEMENT`, `CoreTests.FLOOR`, `cleanUp` and `clearWeather`. Its BenchCompat is a stub.

- [ ] **Step 1: Create the worktree, detached**

```bash
git -C /c/modwork/ca_feature/bosses2 worktree add --detach /c/modwork/ca_feature/bench110 56f46e07
git -C /c/modwork/ca_feature/bench110 log --oneline -1 | cat
```
Expected: `56f46e07 release: automatic CurseForge upload config ...`.

- [ ] **Step 2: Drop the bench into the old code**

```bash
B=/c/modwork/ca_feature/bosses2/src/main/java/com/celestialascent
O=/c/modwork/ca_feature/bench110/src/main/java/com/celestialascent
mkdir -p $O/boss/difficulty
cp $B/boss/difficulty/BossReference.java $O/boss/difficulty/
cp $B/test/BossBench.java $B/test/BenchGear.java $B/test/BenchTests.java $O/test/
```

Write `$O/test/BenchCompat.java` (the 1.1.0 side):

```java
package com.celestialascent.test;

import com.celestialascent.boss.CelestialBoss;

import java.util.List;

/** The 1.1.0 side of the fight bench (B1 plan Task 22): no intro, no presets, transitions instead of scenes, no chores. */
final class BenchCompat {
    private BenchCompat() {}

    static final String VERSION = "1.1.0";

    static List<String> presets() {
        return List.of("standard");
    }

    static void prepare(CelestialBoss boss, String preset) {}

    static boolean canBeHurt(CelestialBoss boss) {
        return !boss.inTransition() && !boss.isDeadOrDying();
    }

    static void chores(CelestialBoss boss, int tick) {}

    static int adds(CelestialBoss boss) {
        return 0;
    }
}
```

The old run has no `TestFilter`: it runs 1.1.0's own tests and the 20 bench fights. Its server needs the EULA file:

```bash
mkdir -p /c/modwork/ca_feature/bench110/run
cp /c/modwork/ca_feature/bosses2/run/eula.txt /c/modwork/ca_feature/bench110/run/ 2>/dev/null || echo "eula=true" > /c/modwork/ca_feature/bench110/run/eula.txt
```

- [ ] **Step 3: Build and run it**

```bash
cd /c/modwork/ca_feature/bench110
./gradlew compileJava
./gradlew runGameTestServer
grep -o "\[Bench\].*" run/logs/latest.log
cd /c/modwork/ca_feature/bosses2
```
Expected: compile passes (if it fails on an API 1.1.0 lacks, the failing line belongs in `BenchCompat`, not in the shared files: move it there in both versions, recommit the 2.0 side in the B1 branch, and repeat step 2). Twenty `[Bench] version=1.1.0 ...` lines, `finished=true` each. Whether 1.1.0's own tests pass does not matter here (Gradle may report `BUILD FAILED` for them); a bench line with `finished=false` does: rerun once, and if it stays, record the boss as "1.1.0 fight did not end" and leave it out of the ±20 % check.

- [ ] **Step 4: Record the baseline in the B1 branch**

In `docs/bosses2/BALANCE.md` under "1.1.0 baseline": the base (`56f46e07`), the command, and the table `boss | players | fight ticks | total ticks`, plus a column with the 2.0 Standard numbers of Task 21 and the ratio 2.0 / 1.1.0.

In `test/BossBench.java` replace `BASELINE_110 = Map.of();` with the twenty measured values, keyed `"<boss>_<players>"`:

```java
    public static final Map<String, Integer> BASELINE_110 = Map.ofEntries(
            Map.entry("frost_titan_1", <ticks>), Map.entry("frost_titan_4", <ticks>),
            Map.entry("tide_titan_1", <ticks>), Map.entry("tide_titan_4", <ticks>),
            Map.entry("storm_titan_1", <ticks>), Map.entry("storm_titan_4", <ticks>),
            Map.entry("magma_titan_1", <ticks>), Map.entry("magma_titan_4", <ticks>),
            Map.entry("sentinel_construct_1", <ticks>), Map.entry("sentinel_construct_4", <ticks>),
            Map.entry("ender_colossus_1", <ticks>), Map.entry("ender_colossus_4", <ticks>),
            Map.entry("astral_seraph_1", <ticks>), Map.entry("astral_seraph_4", <ticks>),
            Map.entry("nebula_leviathan_1", <ticks>), Map.entry("nebula_leviathan_4", <ticks>),
            Map.entry("sun_herald_1", <ticks>), Map.entry("sun_herald_4", <ticks>),
            Map.entry("void_sovereign_1", <ticks>), Map.entry("void_sovereign_4", <ticks>));
```

where each `<ticks>` is the `fightTicks` of the matching `[Bench] version=1.1.0` line (a boss whose 1.1.0 fight did not end is left out of the map).

- [ ] **Step 5: Remove the worktree**

```bash
git -C /c/modwork/ca_feature/bosses2 worktree remove --force /c/modwork/ca_feature/bench110
git -C /c/modwork/ca_feature/bosses2 worktree prune
git -C /c/modwork/ca_feature/bosses2 worktree list
```
Expected: `bench110` is gone. Nothing of it was committed anywhere; develop is untouched.

- [ ] **Step 6: See which bosses are outside ±20 %**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_[a-z_]+_standard_[14]:'`
Expected: the fights within ±20 % pass; those outside fail with `x<ratio>, outside ±20 %`. Write the list into `BALANCE.md` ("Outside ±20 % before the balance pass"). Failing here is expected: Tasks 23 to 33 fix it.

- [ ] **Step 7: Commit**

```bash
git add src/main/java/com/celestialascent/test/BossBench.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1: the 1.1.0 fight bench baseline (measured at 56f46e07 in a temporary worktree, not committed there)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 8: the balance items, one by one

Each item is decided with bench numbers by a fixed rule, and a test pins the result. The rules use `m`, the boss's typical hit (`BossReference.row(boss).typicalHit()`, the survey's median single hit since Task 21), and `floorTo(x, 0.5)`, x rounded down to a multiple of 0.5:

- **R1, single hits:** every single hit of a boss lies in `[ceilTo(0.5 m, 0.5), floorTo(2 m, 0.5)]`.
- **R2, one attack's total to a player who stands still:** at most `2.5 m` (an ultimate: `3.5 m`).
- **R3, damage over time:** everything a boss deals over time to one player together, at most `0.5 m` per second.

Write each decision into `BALANCE.md` under "Balance decisions": the item, the numbers read, the rule, the value chosen, the test that pins it. All balance pins live in a new `test/BalanceTests.java` (pure ones in `b1_pure`, the rest in batches of their own).

### Task 23: Poise against the 8 % cap

**Files:**
- Modify: `boss/CelestialBoss.java` (`POISE_SHARE` and its javadoc; new `addPoise`), `guide/GuideChapters.java` (`boss_fights`, `exhaustion.text`), `datagen/LangGen.java` and `datagen/LangGenDe.java` (`jei.celestialascent.exhaustion`), `client/Showcase.java` (the stagger shots), and the stagger-dependent tests listed in step 5
- Create: `test/BalanceTests.java`
- Generated: the two lang files

Why a bench number decides it: the 8 % cap applies before the boss's armor, so the poise one capped hit takes (the health actually lost) differs per boss. The survey's `cappedShare` per boss is that number.

- [ ] **Step 1: Decide the share by rule**

From `BALANCE.md` (survey summary) take `c_b`, the capped-hit share of every boss, and `w = AstralSeraph.PILLAR_WARD` (0.7). Compute
- `low = max over bosses of c_b` (one capped hit must not exceed the share: poise must exceed it to stagger),
- `high = min(min over bosses of 2 c_b, 2 w c_astral_seraph)` (two capped hits must exceed it, the shielded Seraph's too).

`POISE_SHARE` := the largest multiple of 0.01 with `low <= P < high` and `P <= 0.10` (whole percents: the Codex and JEI texts print it). With the armor-formula estimates (Storm Titan `c` 0.072, Void Sovereign `2c` 0.093, shielded Seraph 0.096) that is 0.09. If no such value exists, `P` := the smallest multiple of 0.01 that is `>= low` (one capped hit never staggering comes first in the spec), and list in `BALANCE.md` every boss with `2 c_b <= P` (it needs three capped hits); put the same ids into `BalanceTests.THREE_HITS` below (`"astral_seraph_shielded"` for the shielded Seraph).

- [ ] **Step 2: Write the failing test**

Create `test/BalanceTests.java`:

```java
package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.stars.AstralSeraph;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Pins every balance decision of B1 (plan Phase 8, BALANCE.md "Balance decisions"). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class BalanceTests {
    private BalanceTests() {}

    static final String PURE = TuningTests.PURE;

    /** x rounded down to a multiple of step. */
    static double floorTo(double x, double step) {
        return Math.floor(x / step + 1e-9) * step;
    }

    /** x rounded up to a multiple of step. */
    static double ceilTo(double x, double step) {
        return Math.ceil(x / step - 1e-9) * step;
    }

    /** The boss's typical hit m (the survey's median single hit, pinned in BossReference). */
    static double typicalHit(String boss) {
        return BossReference.row(boss).typicalHit();
    }

    /** Bosses whose two capped hits stay under the poise share (only when the rule of Task 23 fell back); else empty. */
    static final List<String> THREE_HITS = List.of();

    /** Poise (spec §4): one capped hit never staggers a boss on its own; two do, the shielded Seraph's too. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_poise", timeoutTicks = 100)
    public static void oneCappedHitNoLongerStaggers(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 2.5));
        List<String> problems = new ArrayList<>();
        for (String id : BossReference.BOSSES) {
            CelestialBoss b = (CelestialBoss) h.spawn(BuiltInRegistries.ENTITY_TYPE.get(
                    ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)), DifficultyWiringTests.AT);
            b.setNoAi(true);
            b.skipIntro();
            b.retune(BossTuning.legacy());
            b.invulnerableTime = 0;
            b.hurt(p.damageSources().playerAttack(p), 1e6f);
            float one = b.poise();
            b.invulnerableTime = 0;
            b.hurt(p.damageSources().playerAttack(p), 1e6f);
            float two = b.poise();
            if (one > CelestialBoss.POISE_SHARE) problems.add(id + ": one capped hit breaks the poise (" + one + ")");
            if (two <= CelestialBoss.POISE_SHARE && !THREE_HITS.contains(id)) problems.add(id + ": two capped hits do not (" + two + ")");
            if (id.equals("astral_seraph") && 2 * one * AstralSeraph.PILLAR_WARD <= CelestialBoss.POISE_SHARE
                    && !THREE_HITS.contains("astral_seraph_shielded")) {
                problems.add("the shielded Seraph: two capped hits do not (" + 2 * one * AstralSeraph.PILLAR_WARD + ")");
            }
            b.discard();
        }
        CoreTests.eq(h, List.of(), problems, "poise against the 8 % cap (POISE_SHARE " + CelestialBoss.POISE_SHARE + ")");
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }
}
```

- [ ] **Step 3: Run it to see it fail**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_balance_poise:'`
Expected: FAIL, "one capped hit breaks the poise" for most bosses (the share is still 0.06).

- [ ] **Step 4: Set the share and add the poise hook**

In `boss/CelestialBoss.java` replace the `POISE_SHARE` declaration and its javadoc with (the value from step 1):

```java
    /**
     * Share of max health that, lost within {@link #POISE_WINDOW}, staggers the boss (it must be exceeded). Decided in B1
     * (docs/bosses2/BALANCE.md): above what one capped hit takes from any boss through its armor, below what two take,
     * the shielded Astral Seraph's included. One hit alone never exhausts a boss.
     */
    public static final float POISE_SHARE = 0.09f;
```

After `poise()`, add:

```java
    /**
     * GameTest and showcase hook: adds {@code share} of its max health to the poise on this tick, as health lost to an
     * attacker would; the boss staggers on its next AI tick if that breaks the poise (and the lockout allows).
     */
    public void addPoise(float share) {
        recordPoise(share * getMaxHealth());
    }
```

- [ ] **Step 5: Update everything that relied on one hit staggering**

These tests and showcase steps broke the poise with one hit of 7 to 9 % of max health (or a capped 1000-damage hit). Find them:

```bash
grep -n "0\.0[789] \* .*effectiveMaxHealth()\|1000f); // breaks its poise\|hit(h, boss, 0\.07)\|hitShare(boss, .*0\.08f)" src/main/java/com/celestialascent/test/*.java src/main/java/com/celestialascent/client/Showcase.java
```

As of `16bd7fd5` they are: `AiRuleTests` (the `staggered.hurt(..., 0.09 * ...)` line), `AnimationTests` (two `boss.hurt(... 0.07 ...)` lines), `BossLifecycleTests` (two `b.hurt(... 0.09 ...)` lines), `EnderColossusTests` (`boss.hurt(..., 1000f); // breaks its poise`), `FrostTitanTests` (`b.hurt(... 0.09 ...)`), `MagmaTitanTests` (`boss.hurt(... 0.07 ...)`), `SentinelConstructTests.repairBreaksAndStaggers` (the first `hit(h, boss, 0.07)`), `SentinelFxTests` (`boss.hurt(... 0.07 ...)`), `StormTitanTests` (`boss.hurt(... 0.07 ...)`), `Bosses2Tests` (the `hitShare(..., 0.08f)` in the attack-callbacks test) and 22 lines in `Showcase` (`b.hurt(b.damageSources().indirectMagic(p, p), (float) (0.07 * b.effectiveMaxHealth()));`).

- Right after each such hit (not in `Bosses2Tests`' exhaustion section), add a line topping up the poise on the same boss variable, so the next AI tick staggers as before: `<boss>.addPoise(CelestialBoss.POISE_SHARE);`. A hit inside an expression lambda becomes a block: `clock.at(2, () -> { boss.hurt(...); boss.addPoise(CelestialBoss.POISE_SHARE); });`. For `Showcase`:

```bash
sed -i -E 's/^(\s*)(b\.hurt\(b\.damageSources\(\)\.indirectMagic\(p, p\), \(float\) \(0\.07 \* b\.effectiveMaxHealth\(\)\)\);.*)$/\1\2\n\1b.addPoise(CelestialBoss.POISE_SHARE);/' src/main/java/com/celestialascent/client/Showcase.java
grep -c "b.addPoise(CelestialBoss.POISE_SHARE);" src/main/java/com/celestialascent/client/Showcase.java
```
(expected: as many as the 0.07 hits found above).

- `Bosses2Tests`' exhaustion section tests poise itself, so it gets real hits worth just over the share. In `staggerOnPoise` replace the hit at tick 80, `hitShare(boss, p[0], 0.025f)`, with `hitShare(boss, p[0], CelestialBoss.POISE_SHARE - 0.04f)` (with the 0.02 and 0.025 before it: the share plus 0.005), and its messages "7% within 15 ticks" / "7% within 3 s staggers" with "just over the poise share within 15 ticks" / "just over the poise share within 3 s staggers". In `staggerLockout` and `stageChangeEndsStagger` replace the third hit of each burst, `hitShare(boss, p[0], 0.02f)`, with `hitShare(boss, p[0], CelestialBoss.POISE_SHARE - 0.045f)`, and "7%" in their messages with "just over the poise share". In `poiseOnlyFromAttackers` replace `hitShare(boss, p[0], 0.02f);` (after the golem's blow) with `hitShare(boss, p[0], CelestialBoss.POISE_SHARE - 0.05f);` and its message "7% with an attacker" with "just over the poise share with an attacker". In the attack-callbacks test replace `hitShare(boss, boss.damageSources().mobAttack(target[0]), 0.08f)` with two hits, `hitShare(boss, boss.damageSources().mobAttack(target[0]), 0.05f); hitShare(boss, boss.damageSources().mobAttack(target[0]), CelestialBoss.POISE_SHARE - 0.045f);` in one lambda block, and "8% within 3 s staggered it" with "just over the poise share within 3 s staggered it". The assertions that a smaller burst does not stagger stay as they are (they hold more easily now).

- [ ] **Step 6: Update the texts**

In `guide/GuideChapters.java`, `boss_fights` chapter, `exhaustion.text`: replace "losing 6%% of its health within 3 seconds" with "losing <P>%% of its health within 3 seconds" (e.g. "9%%"), and add a last sentence "One hit alone is never enough: it takes two hard hits in a row, or several quick ones."; in the German text replace "Verliert er 6 %% seiner Lebenspunkte" with "Verliert er <P> %% seiner Lebenspunkte" and add "Ein einzelner Treffer reicht nie: Es braucht zwei harte Treffer kurz nacheinander oder mehrere schnelle.". In `LangGen` the JEI line becomes "Exhaustion: <P>%% of its health in 3 s or an ultimate → reels 2.5 s, +25%% damage", in `LangGenDe` "Erschöpfung: <P> %% Leben in 3 s oder Ultimate → taumelt 2,5 s, +25 %% Schaden". Run `./gradlew runData`; `git status --short` shows only the intended files.

- [ ] **Step 7: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^(b1_balance_poise|boss_stagger|boss_lifecycle|boss_persist|boss_ai_rules|boss_animation|warning_zones):|:bossfightschapter$'`
Expected: all pass. (`GuideTests.bossFightsChapter` reads the share from the code and checks both texts; the per-boss tests that got a top-up run in step 8's full suite.)

- [ ] **Step 8: Run the full suite**

Run: `./gradlew runGameTestServer`
Expected: all pass. A remaining failure that expects a stagger after a hit the grep did not find gets the same top-up line.

- [ ] **Step 9: Record and commit**

Write the decision into `BALANCE.md` (the ten `c_b`, `low`, `high`, `P`, any `THREE_HITS`).

```bash
git add src/main/java/com/celestialascent/ src/generated/resources/assets/celestialascent/lang/ docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1 balance: poise share above one capped hit, below two (shielded Seraph included); tests and shots top up the poise

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 24: Magma Titan, one cap for all its damage over time

**Files:**
- Modify: `titans/MagmaTitan.java` (`BURN_CAP`, `cappedBurn`, `burnTick`), `test/MagmaTitanTests.java` (expected burn values)
- Test: `test/BalanceTests.java` (one test)

Today a player in a stream, a pool, the heat and a crack hazard takes 4 + 5 + 1 + 1 = 11 a second. Rule R3: the burn clock's one summed hit per pulse is cut to `BURN_CAP = floorTo(0.5 m × BURN_EVERY / 20, 0.5)` (with the estimate `m` = 13: 6.5).

- [ ] **Step 1: Write the failing test**

Add to `test/BalanceTests.java` (import `com.celestialascent.titans.MagmaTitan`):

```java
    /** Magma (spec §4): all its damage over time together stays under one cap, R3: half its typical hit per second. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void magmaBurnsStayUnderOneCap(GameTestHelper h) {
        double perPulse = 0.5 * typicalHit("magma_titan") * MagmaTitan.BURN_EVERY / 20.0;
        TuningTests.near(h, floorTo(perPulse, 0.5), MagmaTitan.BURN_CAP, "the cap is the rule's value");
        float all = MagmaTitan.STREAM_DAMAGE + MagmaTitan.AURA_DAMAGE + MagmaTitan.POOL_DAMAGE + MagmaTitan.CRACK_FALLBACK_DAMAGE;
        TuningTests.near(h, Math.min(all, MagmaTitan.BURN_CAP), MagmaTitan.cappedBurn(all), "every burn at once is cut to the cap");
        TuningTests.near(h, Math.min(MagmaTitan.POOL_DAMAGE, MagmaTitan.BURN_CAP), MagmaTitan.cappedBurn(MagmaTitan.POOL_DAMAGE), "a pool alone");
        h.succeed();
    }
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... BURN_CAP`.

- [ ] **Step 3: Cap the burn clock**

In `titans/MagmaTitan.java`, after `BURN_EVERY`, add (the value from the rule, with `m` from `BossReference`):

```java
    /**
     * The most the burn clock deals one victim per pulse, every burn it stands in together (B1 balance, rule R3: half the
     * titan's typical hit per second; docs/bosses2/BALANCE.md).
     */
    public static final float BURN_CAP = 6.5f;

    /** A pulse's summed burns, cut to {@link #BURN_CAP}. */
    public static float cappedBurn(float sum) {
        return Math.min(sum, BURN_CAP);
    }
```

In `burnTick()`, replace the `burn.forEach(...)` block with:

```java
        burn.forEach((e, damage) -> {
            float dealt = cappedBurn(damage); // B1: every burn together stays under one cap
            List<Pool> in = poolsOf.getOrDefault(e, List.of());
            stoodIn.addAll(in);
            if (burnOnce(e, dealt)) landed.addAll(in);
            else pendingBurns.put(e.getUUID(), new PendingBurn(e, dealt, in, now));
        });
```

In `test/MagmaTitanTests.java`, every expected value of a burn-clock hit (the expressions naming `STREAM_DAMAGE`, `POOL_DAMAGE`, `AURA_DAMAGE` or `CRACK_FALLBACK_DAMAGE`, alone or summed, inside `scaled(...)`; find them with `grep -n "STREAM_DAMAGE\|POOL_DAMAGE\|AURA_DAMAGE\|CRACK_FALLBACK_DAMAGE" src/main/java/com/celestialascent/test/MagmaTitanTests.java`) becomes `scaled(MagmaTitan.cappedBurn(<that expression>))`; javadocs that name the sum say "the sum, cut to BURN_CAP".

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly=':magmaburnsstayunderonecap$|^magma_'`
Expected: all pass (the Magma Titan's own batches are `magma_attacks`, `magma_mechanics` and a few `magma_*` ones).

- [ ] **Step 5: Run the full suite, record, commit**

Run: `./gradlew runGameTestServer` (all pass). Write the decision into `BALANCE.md`.

```bash
git add src/main/java/com/celestialascent/titans/MagmaTitan.java src/main/java/com/celestialascent/test/MagmaTitanTests.java src/main/java/com/celestialascent/test/BalanceTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1 balance: the Magma Titan's burns share one cap per pulse

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 25: Magma Titan, molten rain and lava pool

**Files:**
- Modify: `titans/MagmaTitan.java` (`GLOB_DAMAGE`, and `POOL_DAMAGE` if the rule says so)
- Test: `test/BalanceTests.java` (one test)

The molten rain deals `RAIN_VOLLEYS × GLOB_DAMAGE` = 7 × 7 = 49 to a player who stands still; a lava pool `POOL_PULSES × POOL_DAMAGE` = 5 × 5 = 25. Rule R2 (neither is an ultimate): each at most `2.5 m`.
- `GLOB_DAMAGE` := `min(7, floorTo(2.5 m / RAIN_VOLLEYS, 0.5))` (with `m` = 13: 4.5, so 31.5 in all);
- `POOL_DAMAGE` := unchanged if `POOL_PULSES × POOL_DAMAGE <= 2.5 m`, else `floorTo(2.5 m / POOL_PULSES, 0.5)` (with `m` = 13: unchanged, 25 ≤ 32.5; the burn cap of Task 24 already stops pools stacking with the other burns).

Check the survey too: in `BALANCE.md`, the Magma Titan's `molten_rain` and `lava_pool` rows ("total to a standing player") should match the products above; if the survey's total is higher (overlapping globs hitting twice), use the survey's total in place of the product and lower the constant until it fits.

- [ ] **Step 1: Write the failing test**

Add to `test/BalanceTests.java`:

```java
    /** Magma (spec §4): the molten rain and a lava pool deal at most 2.5 typical hits to a player who stands still (R2). */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void magmaRainAndPoolStayInTheirBudget(GameTestHelper h) {
        double budget = 2.5 * typicalHit("magma_titan");
        h.assertTrue(MagmaTitan.RAIN_VOLLEYS * MagmaTitan.GLOB_DAMAGE <= budget + 1e-6,
                "the rain on a player standing still: " + MagmaTitan.RAIN_VOLLEYS * MagmaTitan.GLOB_DAMAGE + " of " + budget);
        h.assertTrue(MagmaTitan.POOL_PULSES * MagmaTitan.POOL_DAMAGE <= budget + 1e-6,
                "a pool on a player standing still: " + MagmaTitan.POOL_PULSES * MagmaTitan.POOL_DAMAGE + " of " + budget);
        TuningTests.near(h, Math.min(7, floorTo(budget / MagmaTitan.RAIN_VOLLEYS, 0.5)), MagmaTitan.GLOB_DAMAGE, "the glob is the rule's value");
        h.succeed();
    }
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew runGameTestServer -PtestOnly=':magmarainandpoolstayintheirbudget$'`
Expected: FAIL, "the rain on a player standing still: 49.0 of ...".

- [ ] **Step 3: Set the values**

In `titans/MagmaTitan.java` set `GLOB_DAMAGE` to the rule's value (javadoc: "B1 balance, rule R2: the rain's seven volleys deal at most 2.5 typical hits to a player who stands still") and, only if the rule says so, `POOL_DAMAGE`.

- [ ] **Step 4: Run the Magma tests and the pin**

Run: `./gradlew runGameTestServer -PtestOnly=':magmarainandpoolstayintheirbudget$|^magma_'`
Expected: all pass (the existing tests read the constants).

- [ ] **Step 5: Run the full suite, record, commit**

Run: `./gradlew runGameTestServer` (all pass). Record in `BALANCE.md`.

```bash
git add src/main/java/com/celestialascent/titans/MagmaTitan.java src/main/java/com/celestialascent/test/BalanceTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1 balance: the Magma Titan's molten rain and lava pool within 2.5 typical hits

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 26: Tide Titan, the tsunami as escapable by jumping as by swimming up

**Files:**
- Modify: `titans/TideTitan.java` (`tsunami()`: a per-run `cleared` set; `TSUNAMI_JUMP`; `clearsTheWave` public)
- Test: `test/BalanceTests.java` (one test)

Swimming up clears whenever the swimmer is off the floor and rising or surfaced: holding the swim key always works. A jump clears only while the feet are `TSUNAMI_JUMP` (0.8) over the ground, 6 of the 12 ticks of a held jump, and the crest passes a player in 1 to 3 ticks, so a player holding jump is caught at a third of the crest's phases. Two changes make jumping as reliable:
1. A player off the ground (clearing) on any tick the crest is over them is spared for the rest of that tsunami (a per-run set, rule 4.16).
2. `TSUNAMI_JUMP` := the largest value in steps of 0.1 from 0.8 down (not below 0.3) at which a player holding jump (vanilla's arc: up 0.42, gravity 0.08, drag 0.98, a new jump on landing) clears at every one of the 12 phases of a crest passing in 3 ticks. The test below computes it from the real `clearsTheWave`; with the arc's heights (0.42, 0.75, 1.00, 1.17, 1.25, 1.25, 1.18, 1.02, 0.80, 0.50, 0.12, landing) it is 0.4.

- [ ] **Step 1: Write the failing test**

Add to `test/BalanceTests.java` (imports: `com.celestialascent.titans.TideTitan`):

```java
    /** One held jump's feet heights per tick, vanilla's arc, the landing tick (0) last. */
    static List<Double> jumpArc() {
        List<Double> out = new ArrayList<>();
        double y = 0, vy = 0.42;
        do {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            out.add(Math.max(0, y));
        } while (y > 0);
        return out;
    }

    /** Tide (spec §4): a player holding jump clears the tsunami's crest at every phase, as a swimmer holding swim does. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_tide")
    public static void tsunamiCanBeJumpedAtAnyPhase(GameTestHelper h) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 8.5));
        double floor = p.getY();
        List<Double> arc = jumpArc();
        int period = arc.size(), pass = 3; // the crest passes a standing player in 1 to 3 ticks
        boolean[] clears = new boolean[period];
        for (int t = 0; t < period; t++) {
            p.setPos(p.getX(), floor + arc.get(t), p.getZ());
            p.setOnGround(arc.get(t) <= 0);
            clears[t] = TideTitan.clearsTheWave(p);
        }
        List<Integer> caught = new ArrayList<>();
        for (int o = 0; o < period; o++) {
            boolean any = false;
            for (int k = 0; k < pass; k++) any |= clears[(o + k) % period];
            if (!any) caught.add(o);
        }
        CoreTests.eq(h, List.of(), caught, "phases of a held jump at which the crest catches the player (TSUNAMI_JUMP " + TideTitan.TSUNAMI_JUMP + ")");
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew compileJava`
Expected: FAIL, `clearsTheWave(LivingEntity) is not public in TideTitan`.

- [ ] **Step 3: Implement both changes**

In `titans/TideTitan.java`:
- make `static boolean clearsTheWave(LivingEntity e)` `public static`;
- set `public static final double TSUNAMI_JUMP = 0.4;` (javadoc: "Feet this high over the ground (or the floor, under water) clear the tsunami: a jump, or swimming up. B1 balance: the largest value at which a held jump clears at every phase of the crest's pass (BalanceTests.tsunamiCanBeJumpedAtAnyPhase)");
- in `tsunami()`, next to `Set<UUID> hit = new HashSet<>();`, add `Set<UUID> cleared = new HashSet<>(); // off the ground on any tick the crest was over them: spared for this run (B1)`, and inside the roll, replace

```java
                        boolean reached = Fx2Hits.waveHits(wave, t0, t1, e.position()) && !clearsTheWave(e);
```

with

```java
                        boolean over = Fx2Hits.waveHits(wave, t0, t1, e.position());
                        if (over && clearsTheWave(e)) cleared.add(id);
                        if (cleared.contains(id)) continue;
                        boolean reached = over;
```

Run the test (step 4); if it still reports caught phases at 0.4, lower `TSUNAMI_JUMP` by 0.1 and rerun, down to 0.3; if 0.3 still fails, stop and report the phases (the crest's pass would need to be longer).

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^b1_balance_tide:|:tsunami'`
Expected: all pass (`tsunamiRuns`, `tsunamiOnlyAJumpClears`, the swim test, the immune-victim test keep working: a player on the ground is still hit, a flier and a swimmer at the surface are not).

- [ ] **Step 5: Run the full suite, record, commit**

Run: `./gradlew runGameTestServer` (all pass). Record in `BALANCE.md` (the clearing ticks of the arc at each tried threshold, the value chosen).

```bash
git add src/main/java/com/celestialascent/titans/TideTitan.java src/main/java/com/celestialascent/test/BalanceTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1 balance: the tsunami can be jumped at every phase of its crest, as it can be swum

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 27: Sun Herald, single hits in a tighter range

**Files:**
- Modify: `stars/SunHerald.java` (the single-hit constants outside the band)
- Test: `test/BalanceTests.java` (one test)

The Herald's single hits run from 7 (`FLARE_DAMAGE`) to 38 (`NOVA_DAMAGE`). Rule R1: every single hit in `[ceilTo(0.5 m, 0.5), floorTo(2 m, 0.5)]`; a constant outside is set to the band's nearest end. With the estimate `m` = 14.5 the band is [7.5, 29]: `FLARE_DAMAGE` 7 → 7.5, `NOVA_DAMAGE` 38 → 29, the others stay. The single hits are `FLARE_DAMAGE`, `SUNBURST_DAMAGE`, `CORONA_DAMAGE`, `SKY_DAMAGE`, `ECLIPSE_DAMAGE`, `SPEAR_DAMAGE`, `NOVA_DAMAGE`, `RAIN_DAMAGE`, `LAND_DAMAGE` (`SUN_FIRE_DAMAGE` is damage over time, not a single hit).

- [ ] **Step 1: Write the failing test**

Add to `test/BalanceTests.java` (import `com.celestialascent.stars.SunHerald`):

```java
    /** Herald (spec §4): its single hits lie within half and twice its typical hit (R1). */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void heraldSingleHitsInTheirBand(GameTestHelper h) {
        double m = typicalHit("sun_herald"), low = ceilTo(0.5 * m, 0.5), high = floorTo(2 * m, 0.5);
        float[] hits = {SunHerald.FLARE_DAMAGE, SunHerald.SUNBURST_DAMAGE, SunHerald.CORONA_DAMAGE, SunHerald.SKY_DAMAGE,
                SunHerald.ECLIPSE_DAMAGE, SunHerald.SPEAR_DAMAGE, SunHerald.NOVA_DAMAGE, SunHerald.RAIN_DAMAGE, SunHerald.LAND_DAMAGE};
        List<Float> outside = new ArrayList<>();
        for (float v : hits) if (v < low - 1e-6 || v > high + 1e-6) outside.add(v);
        CoreTests.eq(h, List.of(), outside, "single hits outside [" + low + ", " + high + "]");
        h.succeed();
    }
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew runGameTestServer -PtestOnly=':heraldsinglehitsintheirband$'`
Expected: FAIL, outside `[7.0, 38.0]`.

- [ ] **Step 3: Set the values**

In `stars/SunHerald.java` set each constant outside the band to its nearest end (javadoc of each changed one: "B1 balance, rule R1: within half and twice the herald's typical hit").

- [ ] **Step 4: Run the Herald's tests and the pin**

Run: `./gradlew runGameTestServer -PtestOnly='^herald_|:heraldsinglehitsintheirband$'`
Expected: all pass.

- [ ] **Step 5: Run the full suite, record, commit**

Run: `./gradlew runGameTestServer` (all pass). Record in `BALANCE.md`.

```bash
git add src/main/java/com/celestialascent/stars/SunHerald.java src/main/java/com/celestialascent/test/BalanceTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1 balance: the Sun Herald's single hits within half and twice its typical hit

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 28: Ender Colossus, the healing crystals

**Files:**
- Modify: `empire/EnderColossus.java` (`CRYSTAL_HEAL`; the `healing_crystals` attack's cooldown)
- Test: `test/BalanceTests.java` (one test)

Today the three crystals mend 1 % each per second, up to 90 % of the Colossus's health over their 600-tick life, and the attack's cooldown (500) is shorter than that life, so crystals can come back to back.
- The cooldown becomes `CRYSTAL_LIFE` (the next crystals can only rise after the last ones are gone, the windup on top).
- `CRYSTAL_HEAL` := the largest multiple of 0.0005 with `PILLAR_COUNT × CRYSTAL_HEAL × (CRYSTAL_LIFE / CRYSTAL_HEAL_EVERY) <= 0.25` (all crystals, never broken, mend at most a quarter of its health): 0.0025. Task 33 checks it against the bench (the Colossus within ±20 % of 1.1.0) and steps it down by 0.0005 if needed.

- [ ] **Step 1: Write the failing test**

Add to `test/BalanceTests.java` (imports: `com.celestialascent.empire.Empire`, `com.celestialascent.empire.EnderColossus`):

```java
    /** Colossus (spec §4): unbroken crystals mend at most a quarter of its health, and never come back to back. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void colossusCrystalsHealAtMostAQuarter(GameTestHelper h) {
        double unbroken = EnderColossus.PILLAR_COUNT * EnderColossus.CRYSTAL_HEAL * (EnderColossus.CRYSTAL_LIFE / (double) EnderColossus.CRYSTAL_HEAL_EVERY);
        h.assertTrue(unbroken <= 0.25 + 1e-6, "all its crystals, never broken, mend " + unbroken + " of its health");
        EnderColossus c = Empire.COLOSSUS.get().create(h.getLevel());
        h.assertTrue(c.attack("healing_crystals").cooldownTicks() >= EnderColossus.CRYSTAL_LIFE,
                "the crystals' cooldown " + c.attack("healing_crystals").cooldownTicks() + " is no shorter than their life");
        h.succeed();
    }
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew runGameTestServer -PtestOnly=':colossuscrystalshealatmostaquarter$'`
Expected: FAIL, "mend 0.9".

- [ ] **Step 3: Set the values**

In `empire/EnderColossus.java` set `public static final float CRYSTAL_HEAL = 0.0025f;` (javadoc: "B1 balance: all crystals, never broken, mend at most a quarter of its health over their life (BALANCE.md)") and in the `healing_crystals` attack replace `.cooldown(500)` with `.cooldown(CRYSTAL_LIFE)`. Then `grep -n "0.01f\|CRYSTAL_HEAL\|3 %" src/main/java/com/celestialascent/test/EnderColossusTests.java`: a test that hard-codes the old 1 % heal reads `EnderColossus.CRYSTAL_HEAL` instead.

- [ ] **Step 4: Run the Colossus's tests and the pin**

Run: `./gradlew runGameTestServer -PtestOnly='^colossus_|:colossuscrystalshealatmostaquarter$'`
Expected: all pass.

- [ ] **Step 5: Run the full suite, record, commit**

Run: `./gradlew runGameTestServer` (all pass). Record in `BALANCE.md`.

```bash
git add src/main/java/com/celestialascent/empire/EnderColossus.java src/main/java/com/celestialascent/test/ docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1 balance: the Colossus's healing crystals mend at most a quarter and wait out their life

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 29: Ender Colossus, no levitation chain in rift_storm

**Files:**
- Modify: `empire/EnderColossus.java` (`LEVITATION_REST`, `liftsAgain`, a `lifted` map, `bulletHit`)
- Test: `test/BalanceTests.java` (two tests)

Overlapping bullets (one every 12 ticks per creature, 30 ticks of levitation each) can keep a player levitating through the whole 160-tick storm. Test players never tick their effects, so the survey cannot time a levitation; the rule bounds the chain by construction: a creature a bullet lifted is not lifted again until it has been down `LEVITATION_REST` = `2 × BULLET_GAP` = 24 ticks after the lift ends (the bullet still hurts). The longest lift is then 30 ticks, and a 160-tick storm lifts a player at most three times.

- [ ] **Step 1: Write the failing tests**

Add to `test/BalanceTests.java` (imports: `net.minecraft.world.effect.MobEffects`, `net.minecraft.world.entity.EntityType`, `net.minecraft.world.entity.projectile.ShulkerBullet`):

```java
    /** Colossus (spec §4): a lifted creature rests on the ground before a bullet lifts it again. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void colossusLiftsAgainOnlyAfterARest(GameTestHelper h) {
        int again = EnderColossus.BULLET_LEVITATION + EnderColossus.LEVITATION_REST;
        h.assertTrue(EnderColossus.liftsAgain(null, 100), "never lifted");
        h.assertFalse(EnderColossus.liftsAgain(100L, 100 + EnderColossus.BULLET_GAP), "the next bullet does not lift");
        h.assertFalse(EnderColossus.liftsAgain(100L, 100 + again - 1), "not before its rest");
        h.assertTrue(EnderColossus.liftsAgain(100L, 100 + again), "after its rest");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_levitation", timeoutTicks = 220)
    public static void colossusBulletsDoNotChainLevitation(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus c = h.spawn(Empire.COLOSSUS.get(), DifficultyWiringTests.AT);
        c.setNoAi(true);
        c.skipIntro();
        c.retune(BossTuning.legacy());
        ServerPlayer victim = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        Runnable shoot = () -> {
            ShulkerBullet bullet = EntityType.SHULKER_BULLET.create(h.getLevel());
            bullet.moveTo(victim.getX(), victim.getY() + 1, victim.getZ());
            h.getLevel().addFreshEntity(bullet);
            c.bulletHit(bullet, victim);
        };
        int t0 = 80;
        h.runAfterDelay(t0, () -> {
            float before = victim.getHealth();
            shoot.run();
            h.assertTrue(victim.getHealth() < before, "the first bullet hurts (the victim can be hurt by now)");
            h.assertTrue(victim.hasEffect(MobEffects.LEVITATION), "and lifts");
            victim.removeEffect(MobEffects.LEVITATION);
        });
        h.runAfterDelay(t0 + EnderColossus.BULLET_GAP, () -> {
            float before = victim.getHealth();
            shoot.run();
            h.assertTrue(victim.getHealth() < before, "the second bullet still hurts");
            h.assertFalse(victim.hasEffect(MobEffects.LEVITATION), "but lifts no more");
        });
        h.runAfterDelay(t0 + EnderColossus.BULLET_LEVITATION + EnderColossus.LEVITATION_REST, () -> {
            victim.setHealth(victim.getMaxHealth());
            shoot.run();
            h.assertTrue(victim.hasEffect(MobEffects.LEVITATION), "after its rest a bullet lifts again");
            CoreTests.cleanUp(h, c, victim);
            h.succeed();
        });
    }
```

- [ ] **Step 2: Run them to see them fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... LEVITATION_REST`.

- [ ] **Step 3: Implement the rest**

In `empire/EnderColossus.java`, after `BULLET_LEVITATION, BULLET_GAP`, add:

```java
    /**
     * Ticks a creature a bullet lifted stays down after its lift before a bullet lifts it again (B1 balance: no levitation
     * chains in rift_storm; the bullet still hurts). Two bullet gaps.
     */
    public static final int LEVITATION_REST = 2 * BULLET_GAP;

    /** Whether a bullet landing at {@code now} may lift a creature last lifted at {@code lastLift} (null: never). */
    public static boolean liftsAgain(Long lastLift, long now) {
        return lastLift == null || now - lastLift >= BULLET_LEVITATION + LEVITATION_REST;
    }

    /** Per creature: the game time a bullet of the Colossus last lifted it ({@link #liftsAgain}). */
    private final Map<UUID, Long> lifted = new HashMap<>();
```

(use the same `Map`/`HashMap`/`UUID` imports as `bulletLanded`). In `bulletHit`, next to `bulletLanded.values().removeIf(t -> now - t > 200);` add `lifted.values().removeIf(t -> now - t > 400);`, and replace

```java
        e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, BULLET_LEVITATION, 0), this);
```

with

```java
        if (liftsAgain(lifted.get(e.getUUID()), now)) {
            lifted.put(e.getUUID(), now);
            e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, BULLET_LEVITATION, 0), this);
        }
```

Update the javadoc of `bulletHit` ("Only a hit that landed lifts it ... unless it was lifted within the last BULLET_LEVITATION + LEVITATION_REST ticks").

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^(b1_balance_levitation|colossus_)|:colossusliftsagainonlyafterarest$'`
Expected: all pass.

- [ ] **Step 5: Run the full suite, record, commit**

Run: `./gradlew runGameTestServer` (all pass). Record in `BALANCE.md` (why no bench number: effects of test players do not tick; the bound by construction).

```bash
git add src/main/java/com/celestialascent/empire/EnderColossus.java src/main/java/com/celestialascent/test/BalanceTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1 balance: Colossus bullets lift a creature again only after a rest (no levitation chains)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 30: Ender Colossus, the stage-3 crowd

**Files:**
- Modify: `empire/EnderColossus.java` (`ADD_CAP`, an override of `summonMinions`)
- Test: `test/BalanceTests.java` (one test)

At stage 3 the Colossus can have five guards (two from stage 2, three from stage 3) and up to four Riftlings. The bench's `maxAdds` for the Colossus (4 players, Standard) shows how many stood at once (`BALANCE.md`). Rule: at most `ADD_CAP` = 6 adds at once (the framework's 4 minions plus 2), so Riftlings fill only what the guards leave; the guards keep coming (they are the 1.x stage change). Record the bench's `maxAdds` before and after (Task 33 reruns it).

- [ ] **Step 1: Write the failing test**

Add to `test/BalanceTests.java` (imports: `com.celestialascent.empire.SentinelConstruct`, `net.minecraft.core.BlockPos`):

```java
    /** Colossus (spec §4): with its guards, never more than ADD_CAP adds; Riftlings fill only what is left. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_crowd", timeoutTicks = 100)
    public static void colossusCrowdStaysUnderItsCap(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        EnderColossus c = h.spawn(Empire.COLOSSUS.get(), DifficultyWiringTests.AT);
        c.setNoAi(true);
        c.skipIntro();
        List<SentinelConstruct> guards = new ArrayList<>();
        for (int k = 0; k < 4; k++) {
            SentinelConstruct g = h.spawn(Empire.SENTINEL.get(), new BlockPos(2 + 4 * k, 2, 2));
            g.setNoAi(true);
            g.setMinorBoss(true);
            g.setGuardOf(c);
            guards.add(g);
        }
        int made = c.summonMinions(4);
        h.assertTrue(made <= EnderColossus.ADD_CAP - guards.size(), "with four guards at most " + (EnderColossus.ADD_CAP - guards.size())
                + " Riftlings, made " + made);
        h.assertTrue(c.minionCount() + guards.size() <= EnderColossus.ADD_CAP, "adds alive: " + (c.minionCount() + guards.size()));
        for (var m : c.minions()) m.discard();
        for (SentinelConstruct g : guards) g.discard();
        c.discard();
        h.succeed();
    }
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... ADD_CAP`.

- [ ] **Step 3: Cap the crowd**

In `empire/EnderColossus.java` add:

```java
    /** The most adds (its guards and Riftlings) alive at once (B1 balance: the stage-3 crowd; BALANCE.md). */
    public static final int ADD_CAP = 6;

    /** Its Riftlings fill only what its guards leave of {@link #ADD_CAP} (the framework's cap of four minions stays). */
    @Override
    public int summonMinions(int n) {
        return super.summonMinions(Math.min(n, Math.max(0, ADD_CAP - guards().size() - minionCount())));
    }
```

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^(b1_balance_crowd|colossus_|boss_minions)'`
Expected: all pass.

- [ ] **Step 5: Run the full suite, record, commit**

Run: `./gradlew runGameTestServer` (all pass). Record in `BALANCE.md`.

```bash
git add src/main/java/com/celestialascent/empire/EnderColossus.java src/main/java/com/celestialascent/test/BalanceTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1 balance: the Colossus's guards and Riftlings together stay under six

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 31: Void Sovereign, the throne band and the Unmaking

**Files:**
- Modify: `abyss/VoidSovereign.java` (`THRONE_DAMAGE`; `UNMAKING_PLAYER_CAP`, an `unmade` map, the Unmaking's `onStart`, `unmakingBlink`)
- Test: `test/BalanceTests.java` (one test)

- The throne band hurts 8 every `THRONE_PULSE` (20) ticks where the floor is gone. Rule R3: `THRONE_DAMAGE` := `min(8, floorTo(0.5 m × THRONE_PULSE / 20, 0.5))` (with the estimate `m` = 12: 6).
- The Unmaking blinks four times; with one player all four circles come to them, 4 × 22 = 88. Rule R2 for an ultimate: at most `3.5 m` to one player per cast, `UNMAKING_PLAYER_CAP` := `floorTo(3.5 m, 0.5)` (42 at `m` = 12). Each blast still deals `UNMAKING_DAMAGE` to a player who has room under the cap; a group, one circle each, is unchanged.

- [ ] **Step 1: Write the failing test**

Add to `test/BalanceTests.java` (import `com.celestialascent.abyss.VoidSovereign`):

```java
    /** Void Sovereign (spec §4): the throne band within R3, the Unmaking's total to one player within the ultimate's R2. */
    @GameTest(template = CoreTests.FLOOR, batch = PURE)
    public static void sovereignThroneAndUnmakingInBudget(GameTestHelper h) {
        double m = typicalHit("void_sovereign");
        TuningTests.near(h, Math.min(8, floorTo(0.5 * m * VoidSovereign.THRONE_PULSE / 20.0, 0.5)), VoidSovereign.THRONE_DAMAGE, "the band");
        TuningTests.near(h, floorTo(3.5 * m, 0.5), VoidSovereign.UNMAKING_PLAYER_CAP, "the Unmaking's cap per player");
        h.assertTrue(VoidSovereign.UNMAKING_PLAYER_CAP >= VoidSovereign.UNMAKING_DAMAGE, "one blast always lands whole");
        h.succeed();
    }
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... UNMAKING_PLAYER_CAP`.

- [ ] **Step 3: Implement**

In `abyss/VoidSovereign.java`:
- set `THRONE_DAMAGE` to the rule's value (javadoc: "B1 balance, rule R3");
- after `UNMAKING_DAMAGE` add:

```java
    /** The most one Unmaking deals one player in all its blasts (B1 balance, rule R2 for an ultimate: 3.5 typical hits). */
    public static final float UNMAKING_PLAYER_CAP = 42f;
    /** What the running Unmaking dealt each player so far (base damage), made anew as it starts. */
    private Map<UUID, Float> unmade = new HashMap<>();
```

(`UNMAKING_PLAYER_CAP` set to the rule's value);
- in the `unmaking` attack's `onStart`, add `unmade = new HashMap<>();` before `hint("unmaking");`;
- in `unmakingBlink`, before `later(UNMAKING_BLAST, ...)`, add `Map<UUID, Float> run = unmade; // this cast's tally (rule 4.16)`, and replace inside the blast

```java
                strike(e, UNMAKING_DAMAGE);
```

with

```java
                float dealt = run.getOrDefault(e.getUUID(), 0f), dmg = Math.min(UNMAKING_DAMAGE, UNMAKING_PLAYER_CAP - dealt);
                if (dmg > 0 && strike(e, dmg)) run.put(e.getUUID(), dealt + dmg);
```

(keep the push that follows: a player at the cap is still thrown out of the circle).

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^sovereign_|:sovereignthroneandunmakinginbudget$'`
Expected: all pass (the Sovereign's tests read the constants; an Unmaking test with one player who stands in every circle now sees at most the cap: if one asserts 4 × `UNMAKING_DAMAGE`, it asserts `Math.min(4 * UNMAKING_DAMAGE, UNMAKING_PLAYER_CAP)` instead).

- [ ] **Step 5: Run the full suite, record, commit**

Run: `./gradlew runGameTestServer` (all pass). Record in `BALANCE.md`.

```bash
git add src/main/java/com/celestialascent/abyss/VoidSovereign.java src/main/java/com/celestialascent/test/ docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1 balance: the Sovereign's throne band within R3, the Unmaking capped per player

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 32: Void Sovereign, no fifth wraith after an unload

**Files:**
- Modify: `abyss/VoidSovereign.java` (`WRAITH_GRACE`, `wraithsMissing`, `wraiths()`, new `wraithCount()`, `wraith_call`)
- Test: `test/BalanceTests.java` (one test)

`wraiths()` forgets a wraith whose chunk is not loaded at once, so for up to `VoidWraith.CHECK_TICKS` (20) ticks after an unload the cap counts one too few and `wraith_call` can bring a fifth. A missing wraith now still counts for `WRAITH_GRACE` = 2 × `CHECK_TICKS` ticks (it reports back within `CHECK_TICKS` when it loads again); `wraiths()` itself still lists only the loaded ones.

- [ ] **Step 1: Write the failing test**

Add to `test/BalanceTests.java` (imports: `com.celestialascent.abyss.Abyss`, `com.celestialascent.abyss.VoidWraith`, `net.minecraft.world.entity.Entity`):

```java
    /** Void Sovereign (spec §4): a wraith just unloaded still counts toward the cap for a while, so no fifth one comes. */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_balance_wraith", timeoutTicks = 100)
    public static void sovereignCountsAnUnloadedWraith(GameTestHelper h) {
        VoidSovereign boss = h.spawn(Abyss.VOID_SOVEREIGN.get(), DifficultyWiringTests.AT);
        boss.setNoAi(true);
        boss.skipIntro();
        List<VoidWraith> ws = new ArrayList<>();
        for (int k = 0; k < VoidSovereign.WRAITH_CAP; k++) {
            VoidWraith w = Abyss.VOID_WRAITH.get().create(h.getLevel());
            w.moveTo(h.absoluteVec(new Vec3(2.5 + 3 * k, 4, 3.5)));
            w.setNoAi(true);
            h.getLevel().addFreshEntity(w);
            w.setSovereign(boss);
            ws.add(w);
        }
        h.runAfterDelay(2, () -> {
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP, boss.wraithCount(), "four wraiths");
            ws.get(0).setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // its chunk unloaded: no longer in the level's lookup
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP - 1, boss.wraiths().size(), "three loaded");
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP, boss.wraithCount(), "but four toward the cap");
        });
        h.runAfterDelay(4 + VoidSovereign.WRAITH_GRACE, () -> {
            CoreTests.eq(h, VoidSovereign.WRAITH_CAP - 1, boss.wraithCount(), "after the grace it is gone from the count");
            for (VoidWraith w : ws) if (!w.isRemoved()) w.discard();
            boss.discard();
            h.succeed();
        });
    }
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew compileJava`
Expected: FAIL, `cannot find symbol ... wraithCount()`.

- [ ] **Step 3: Implement**

In `abyss/VoidSovereign.java`, after `WRAITH_CAP` add:

```java
    /** Ticks a wraith of its own that is not loaded still counts toward the cap (it reports back within CHECK_TICKS). */
    public static final int WRAITH_GRACE = 2 * VoidWraith.CHECK_TICKS;
```

after the field `wraithIds` add:

```java
    /** Its wraiths that are not loaded now, with the game time they were first missed ({@link #wraithCount}). */
    private final Map<UUID, Long> wraithsMissing = new HashMap<>();
```

replace `wraiths()` with:

```java
    /**
     * Its own Void Wraiths alive and loaded now, wherever they roam (server): it keeps their UUIDs ({@link #trackWraith},
     * saved), so the cap counts one that flew off after a player too. One not loaded is kept for {@link #WRAITH_GRACE}
     * ticks ({@link #wraithCount} counts it meanwhile), then forgotten; it counts again once its own check reports it.
     */
    public List<VoidWraith> wraiths() {
        List<VoidWraith> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel s)) return out;
        long now = s.getGameTime();
        for (java.util.Iterator<UUID> it = wraithIds.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            Entity e = s.getEntity(id);
            if (e instanceof VoidWraith w && w.isAlive() && getUUID().equals(w.sovereignId())) {
                out.add(w);
                wraithsMissing.remove(id);
            } else if (e == null && now - wraithsMissing.computeIfAbsent(id, k -> now) < WRAITH_GRACE) {
                continue; // not loaded (an unload): still counted by wraithCount for a while
            } else {
                it.remove();
                wraithsMissing.remove(id);
            }
        }
        return out;
    }

    /** Its wraiths toward the cap: those alive and loaded, plus those missing for less than {@link #WRAITH_GRACE} ticks. */
    public int wraithCount() {
        int loaded = wraiths().size();
        int missing = 0;
        for (UUID id : wraithsMissing.keySet()) if (wraithIds.contains(id)) missing++;
        return loaded + missing;
    }
```

(import `net.minecraft.world.entity.Entity` if needed), and in `wraith_call` replace both `wraiths().size()` with `wraithCount()`.

- [ ] **Step 4: Run the tests to see them pass**

Run: `./gradlew runGameTestServer -PtestOnly='^(b1_balance_wraith|sovereign_)'`
Expected: all pass (`wraiths()` still lists only loaded wraiths, as the existing tests expect).

- [ ] **Step 5: Run the full suite, record, commit**

Run: `./gradlew runGameTestServer` (all pass). Record in `BALANCE.md`.

```bash
git add src/main/java/com/celestialascent/abyss/VoidSovereign.java src/main/java/com/celestialascent/test/BalanceTests.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1 balance: an unloaded Void Wraith still counts toward the cap for a while (no fifth wraith)

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

### Task 33: Bench again, fit every boss within ±20 % of 1.1.0, re-pin

**Files:**
- Modify (by rule): `empire/EnderColossus.java` (`CRYSTAL_HEAL`), the `baseMaxHealth()` of a boss still outside, `guide/GuideChapters.java` (health numbers it quotes), `boss/difficulty/BossReference.java` (`typicalHit`, `targetTicks`), `docs/bosses2/BALANCE.md`
- Generated: the lang files if the Codex changed

- [ ] **Step 1: Run every bench batch**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'`
Then `grep -o "\[Bench\].*\|\[Survey\].*" run/logs/latest.log`. Write the new tables into `BALANCE.md` ("after the balance pass").

- [ ] **Step 2: Re-pin the reference by the rule of Task 21**

Set each row's `typicalHit` (survey) and `targetTicks` (Standard, 1 player, rounded to 20) again; the balance pins of Tasks 24, 25, 27 and 31 read `typicalHit`, so rerun `./gradlew runGameTestServer -PtestOnly='^b1_pure:'` and, if a pin fails because `m` moved, set that constant to the rule's new value.

- [ ] **Step 3: Fit the bosses outside ±20 %**

For each boss whose Standard fight (1 or 4 players) is outside ±20 % of `BossBench.BASELINE_110`, in this order, rerunning only that boss's fights after each change (`-Pbench -PtestOnly='^bench_fight_<boss>_standard_[14]:'`):
1. the Ender Colossus, if it is too long: lower `CRYSTAL_HEAL` by 0.0005 (not below 0.0005) and rerun;
2. any boss still outside: multiply its `baseMaxHealth()` by `1.1.0 fight ticks / 2.0 fight ticks` (1-player numbers), rounded to the nearest 50, and rerun. If the Codex quotes that boss's health (`grep -n "900 health\|1,200 health\|1,400 health\|1,600 health\|3,000 health" src/main/java/com/celestialascent/guide/GuideChapters.java` and the German "Lebenspunkte" lines next to them), change the number in both languages and run `./gradlew runData`. Then repeat step 2 for that boss's `targetTicks`.

Stop when every Standard fight with a baseline passes. Record each change and its before/after numbers in `BALANCE.md`.

- [ ] **Step 4: Run every bench batch once more**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'`
Expected: `All 70 required tests passed :)` (every fight ends, Standard within ±20 % of 1.1.0 and within 10 % of its target, every survey within 0.5 of its typical hit).

- [ ] **Step 5: Run the full suite and commit**

Run: `./gradlew runGameTestServer` (all pass; an old test broken by a changed target or base health gets the rule of Task 11 step 5, reason "Task 33"; a test that hard-codes a changed boss's health, as `400` for the Frost Titan, reads `boss.baseMaxHealth()` instead: find them with `grep -rn "<old health>" src/main/java/com/celestialascent/test/`).

```bash
git add src/main/java/com/celestialascent/ src/generated/resources/assets/celestialascent/lang/ docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1 balance: every boss's Standard fight within ±20 % of 1.1.0; reference re-measured

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 9: docs

### Task 34: The lane guide, PHASE3's balance items, BALANCE.md's decisions

**Files:**
- Modify: `docs/bosses2/LANE-GUIDE.md` (new §3.11; §6 and §8 one bullet each; the contents list), `docs/bosses2/PHASE3.md` ("Balance (with sub-project B's presets)"), `docs/bosses2/BALANCE.md` (two sections)

- [ ] **Step 1: Add the B1 API to the lane guide**

In `docs/bosses2/LANE-GUIDE.md`, after the end of §3.10 (before `## 4. Hard rules`), add:

```markdown
### 3.11 Difficulty (B1: `boss/difficulty/`)

Spec: `docs/superpowers/specs/2026-12-02-endgame-b1-difficulty-design.md`; numbers: `docs/bosses2/BALANCE.md`.

| Call | Meaning |
|---|---|
| `tuning()` | the boss's `BossTuning`: the preset, then `[bosses]`, then its own `[bosses.<id>]`; read again every `SCALING_EVERY` (100) ticks |
| `damageFactor()` | the multiplier on every hit of the boss and its helpers: tuning damage x gear damage. `strike`, `strikeHazard`, `hitTarget` and `hitArea` apply it; **a new damage path that does not go through them (a projectile's own hit, a helper that is no `BossMinion`) multiplies by it** |
| `BossMinion.damageFactor()` | its boss's, or `BossTuning.forBoss(null)` while its boss is not loaded |
| `participants()` | players within 64 blocks: they scale the health per player, and their gear counts |
| `gearMultipliers()`, `gearBest(uuid)` | the gear scaling now; a player's best ratios this fight (the ratchet, saved) |
| `minFightTicks()`, `paceWindowShare()`, `paceLost()` | the safety net: the reference target x `minFightShare`; the share it may lose per 100 ticks; what it lost in the window |
| `retune(t)`, `rescaleNow()` | tests and the bench: a tuning instead of the config (null: the config); the scaling update now |
| `BossTuning.legacy()` | Standard without gear scaling and safety net: for a test that measures raw damage or health shares |
| `addPoise(share)` | tests and showcase: top the poise up (one hit no longer staggers, BALANCE.md) |
| `BossReference.row(id)` | the reference gear, typical hit and target length. A new boss (B3) adds a row (its id in `BOSSES` also gives it a config section) and is measured with the bench |

The attack pace (`BossTuning.pacedGap`) scales cooldowns, combo cooldowns and the global gap, never windows or scenes.
The safety net (`SafetyNet`) cuts a hit's final damage on `LivingDamageEvent.Pre` at the lowest priority; what it holds
back still counts toward the poise; damage that bypasses invulnerability is never held back.
The bench: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'` (60 fights, 10 surveys; BALANCE.md says how to read
them).
```

(The contents list names only the top-level sections; it needs no change.) In §6, "Rules for writing them", add the bullet:

```markdown
- **B1:** a test that depends on who stands near a boss (the health per player, the gear scaling, the chat line) gets a
  batch of its own: test players of the same batch count as participants of every boss within 64 blocks. A test that
  measures raw damage or health shares pins `boss.retune(BossTuning.legacy())`. Run a subset with
  `./gradlew runGameTestServer -PtestOnly='<regex on batch:name>'`.
```

In §8, under **Tests**, add:

```markdown
- Test players count as participants of every boss within 64 blocks, other tests' bosses too (B1): its health per player,
  its gear scaling and its chat line see them.
```

- [ ] **Step 2: Tick PHASE3's balance items**

In `docs/bosses2/PHASE3.md`, "### Balance (with sub-project B's presets)", turn every `- [ ]` into `- [x]` and append to each item one sentence with the commit and the outcome, from `BALANCE.md`. The wording, filled with the real values:

```markdown
  Done in B1 (<commit>): POISE_SHARE <P>, between one capped hit (at most <low>) and two (at least <high>, the shielded
  Seraph's included); tests and showcase shots top the poise up (`addPoise`).
```

and likewise: fight lengths ("every Standard fight within ±20 % of 1.1.0, BALANCE.md; changes: <list>"), Magma ("BURN_CAP <v>; GLOB_DAMAGE <v>; POOL_DAMAGE <v or unchanged>"), Tide ("cleared on any tick of the crest's pass; TSUNAMI_JUMP <v>"), Herald ("single hits within [<low>, <high>]: FLARE_DAMAGE <v>, NOVA_DAMAGE <v>"), Colossus ("CRYSTAL_HEAL <v>, cooldown CRYSTAL_LIFE; LEVITATION_REST <v>; ADD_CAP 6"), Void Sovereign ("THRONE_DAMAGE <v>; UNMAKING_PLAYER_CAP <v>; WRAITH_GRACE <v>").

- [ ] **Step 3: Write the decisions into `BALANCE.md`**

Add a section "Decisions taken where the spec was silent or the code differed":

```markdown
## Decisions taken where the spec was silent or the code differed

1. **Protection V** does not exist for a survival player (Protection's maximum is IV): the reference uses Protection IV
   everywhere, Sharpness IV for the Titans and V from the Empire on.
2. **Config comments** were English only: the new and changed `bosses` options carry an English and a German block (`DE:`
   lines); the other sections keep theirs.
3. **The operator command** registers in production (`boss/difficulty/BossCommands`); `core/DebugCommands` is
   development-only.
4. **"The gap after an attack never drops below 20 ticks"**: a faster pace never takes a gap below 20 ticks and never
   shortens one that is already shorter (the stage-2 and stage-3 global gaps of 12 and 6 ticks stay). Combo cooldowns
   are paced too.
5. **Poise counts what the safety net holds back**, so a stagger stays possible under Finale's tight window.
6. **The safety net never holds back damage that bypasses invulnerability** (/kill, the void).
7. **Target lengths count the ticks a boss can be hurt** (scenes and transitions left out), so scenes don't count against
   the minimum fight length.
8. **The ratchet keeps ratios** (not raw scores), saved with the boss; a config change mid-fight applies to what players
   show from then on.
9. **A Sovereign's Void Wraiths** hit through its damage factor (the spec lists minions, bullets, sun fire and the melee;
   the wraiths fight for it too). A minion whose boss is not loaded uses the preset and the global options.
10. **The bench and the survey run only with `-Pbench`** (a normal suite run stays about 5 minutes), one fight per batch.
    Per-attack damage comes from the survey's standing victim; the fight bench's attackers take the boss's attacks.
11. **The chat line** names the boss with its article from a per-boss key (German articles differ); decimals are
    translatable ("1.6", "1,6").
12. **The star** is also put into the vanilla boss bar's name.
13. **Balance rules R1 to R3** (single hits, totals to a standing player, damage over time) turn the survey's numbers into
    values; the levitation chain is bounded by construction (test players never tick their effects).
```

- [ ] **Step 4: Commit**

```bash
git add docs/bosses2/LANE-GUIDE.md docs/bosses2/PHASE3.md docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1 docs: lane guide §3.11 (difficulty API), PHASE3 balance items done, BALANCE.md decisions

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Phase 10: final verification

### Task 35: Suite three times, runData clean, the bench, a showcase of the chat line, the boss bar and the shimmer

**Files:**
- Modify: `client/Showcase.java` (new `b1Shots()` and its call), `docs/bosses2/BALANCE.md` (the closing counts)

- [ ] **Step 1: Add the showcase steps**

In `client/Showcase.java` add the method:

```java
    /**
     * B1: a boss adapting to strong gear (the chat line) with the Modpack Finale star on its bar, in English and in German,
     * and the safety net's shimmer. The showcase player counts as a participant (creative players do, as in 1.x).
     */
    private static void b1Shots() {
        for (String suffix : new String[]{"", "_de"}) {
            STEPS.add(new Step(40, p -> {
                cmd(p, "kill @e[type=!minecraft:player]");
                cmd(p, "fill -24 200 -12 24 212 24 minecraft:air");
                cmd(p, "time set 6000");
                p.getInventory().clearContent();
                p.getInventory().setItem(0, com.celestialascent.test.BenchGear.enchanted(p.serverLevel(), "celestialascent:ascendant_sword",
                        net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 5));
                p.getInventory().selected = 0;
                for (String piece : new String[]{"helmet", "chestplate", "leggings", "boots"}) {
                    net.minecraft.world.item.ItemStack s = com.celestialascent.test.BenchGear.enchanted(p.serverLevel(),
                            "celestialascent:ascendant_" + piece, net.minecraft.world.item.enchantment.Enchantments.PROTECTION, 4);
                    p.setItemSlot(p.getEquipmentSlotForItem(s), s);
                }
                cmd(p, "tp @s 0 202 -3 0 5");
                if (suffix.equals("_de")) client(() -> {
                    if (languageBefore == null) languageBefore = Minecraft.getInstance().options.languageCode;
                    language("de_de");
                });
            }, "hud_b1_setup" + suffix, 0, 5, CameraType.FIRST_PERSON));
            step(60, "hud_b1_finale_chat" + suffix, 0, 5, CameraType.FIRST_PERSON, p -> {
                cmd(p, "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,NoAI:1b}");
                for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                    b.retune(com.celestialascent.boss.difficulty.BossTuning.forPreset(com.celestialascent.boss.difficulty.Preset.FINALE));
                }
            });
        }
        STEPS.add(new Step(10, p -> client(() -> {
            if (languageBefore != null) language(languageBefore);
            languageBefore = null;
        }), null, 0, 0, CameraType.FIRST_PERSON));
        // The safety net's shimmer: a Frost Titan whose window a first hit filled takes a second one 3 ticks before the shot.
        step(40, "hud_b1_shimmer_setup", 0, 5, "kill @e[type=!minecraft:player]",
                "summon celestialascent:frost_titan 0 200 10 {Rotation:[180f,0f],PersistenceRequired:1b,IntroDone:1b,NoAI:1b}",
                "tp @s 0 202 -3 0 5");
        step(3, "hud_b1_shimmer", 0, 5, CameraType.FIRST_PERSON, p -> {
            for (CelestialBoss b : p.serverLevel().getEntitiesOfClass(CelestialBoss.class, p.getBoundingBox().inflate(32))) {
                int target = com.celestialascent.boss.difficulty.BossReference.row(b.bossId().getPath()).targetTicks();
                b.retune(com.celestialascent.boss.difficulty.BossTuning.DEFAULT.withGearScaling(0).withMinFightShare(2000.0 / target));
                b.hurt(b.damageSources().magic(), (float) (0.05 * b.effectiveMaxHealth()));
                b.invulnerableTime = 0;
                b.hurt(b.damageSources().magic(), (float) (0.03 * b.effectiveMaxHealth()));
            }
        });
    }
```

and in `build()`, after `motionShots();`, add `b1Shots();`.

- [ ] **Step 2: Build and check runData leaves the tree clean**

```bash
./gradlew build
./gradlew runData
git status --short
```
Expected: `BUILD SUCCESSFUL` twice; `git status --short` shows only `client/Showcase.java` (step 1, not yet committed). Anything else means a generated file was not committed in its task: commit it with that task's message prefix.

- [ ] **Step 3: The full suite three times in a row**

Run `./gradlew runGameTestServer` three times. Expected: `All <n> required tests passed :)` each time. A failure: read the FIRST failure in the log, fix, and start the three runs again. Write the three counts into `BALANCE.md` ("Closing runs").

- [ ] **Step 4: The bench once**

Run: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'`
Expected: `All 70 required tests passed :)`.

- [ ] **Step 5: The showcase**

Copy `run/devworld` to `run/saves/devworld`, then run `./gradlew runClient -Pshowcase -PshowcaseOnly='hud_b1_.*'`. The shots land in `run/screenshots/ca_hud_b1_finale_chat.png`, `ca_hud_b1_finale_chat_de.png` and `ca_hud_b1_shimmer.png` (check the file times: the folder keeps old shots). Look at each with the Read tool:
- the chat line "The Frost Titan adapts to your gear: health ×<h>, damage ×<d>" (German: "Der Frosttitan passt sich eurer Ausrüstung an: Leben ×<h>, Schaden ×<d>", decimal comma), in the boss's colour;
- the boss bar "Frost Titan ✦" (German "Frosttitan ✦");
- a faint accent-coloured shell around the titan in the shimmer shot.
Fix what looks wrong (a missing star: `BossStagePayload` not resent after `retune`, `syncBar()` in `updateScaling`; a key instead of text: `runData`) and shoot again. Back up the three shots next to `BALANCE.md`'s closing note by naming them in it.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/com/celestialascent/client/Showcase.java docs/bosses2/BALANCE.md
git commit -F - <<'EOF'
B1: showcase of the chat line, the Finale star and the shimmer; closing runs

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
EOF
```

---

## Self-review

### Spec coverage

| Spec section | Tasks |
|---|---|
| Decisions: gear score + safety net; three presets, Standard default; per-boss values in the config; Finale more dangerous, ~25 % longer; the reference kept in step by a test | 2, 4, 5, 9, 11, 12, 21, 33 |
| §1 Presets: the table (health, damage, attack pace, gear scaling, minimum fight share, per-player factor) | 2 (table, tests), 10 (applied), 13 (pace) |
| §1 Attack pace only on gaps (cooldown, global gap), never windups; never below 20 ticks | 2 (`pacedGap`), 13 |
| §1 Health and damage multiply the global multipliers, which stay | 2, 9, 10 |
| §1 Config layout: `preset`, the four old keys, `showScaling`, ten sections in ladder order with six keys, `-1` | 9 |
| §1 Comments in English and German | 9 (decision 2 in Task 34) |
| §1 Existing installs: no `preset` reads as `standard` | 2 (`byName`), 9 (`oldConfigWithoutPresetReadsStandard`) |
| §1 Changes take effect at the next scaling update | 10 (`tuning` re-read in `updateScaling`; `configReachesTheResolver`) |
| §1 One resolver; all boss damage through it (minions, bullets, sun fire, melee) | 2, 9, 10, 14 |
| §2 Score per participant (64 blocks, same set as player count) | 10 (`participants`), 11 |
| §2 Offense: best hotbar melee DPS, effects and enchantments, no mod counters | 4 |
| §2 Defense: effective health against the median hit at the preset; health, armor, toughness, protection | 4, 5, 11, 20/21 (median) |
| §2 Ratios against the reference × `referenceGear` | 11 |
| §2 The reference: tier before, Sharpness/Protection, table with items, test against real items | 5 (decision 1) |
| §2 Multiplier formulas, clamps 4 and 2.5, only up, strength from the preset or `gearScaling` | 6, 11 |
| §2 Ratchet per fight; a leaver drops out | 6, 11 |
| §2 In the 100-tick update, keeping the fraction, through `damageScale` above 1024 | 11 |
| §2 The 8 % cap stays | 10, 11 (unchanged `hurt` cap), 23 |
| §2 Safety net: rule, target length from the bench, 100-tick window, all damage through `hurt`, scenes don't count, shimmer + sound at most every 10 ticks, the example | 7, 12, 21, 35 |
| §3 Chat line: first apply and changes > 0.1, only above ×1.05, `showScaling` | 8, 15 |
| §3 Boss bar ✦ under Finale | 16, 35 |
| §3 Codex page Difficulty / Schwierigkeit, both languages | 17 |
| §3 `/celestialascent boss info` | 18 |
| §4 The fight bench: reference-gear attackers, ideal uptime, real damage path, victim in every area, fight length, damage per attack, DoT per second, each preset, 1 and 4 players | 19, 20, 21 |
| §4 Standard within ±20 % of 1.1.0; 1.1.0 measured in a temporary worktree at `56f46e07`, never committed to develop; table in BALANCE.md; target lengths from there | 21, 22, 33 |
| §4 Balance: poise vs the 8 % cap, Seraph ×0.7 | 23 |
| §4 Balance: Magma rain, pool, DoT stacking cap from the bench | 24, 25 |
| §4 Balance: Tide tsunami jump vs swim | 26 |
| §4 Balance: Herald single hits narrowed | 27 |
| §4 Balance: Colossus crystals (heal, cooldown ≥ life), levitation chain, stage-3 crowd | 28, 29, 30 |
| §4 Balance: Void throne band, Unmaking, fifth wraith | 31, 32 |
| §4 Unit tests: gear score and ratios; formulas, clamps, ratchet; safety-net window; BossReference vs items | 3, 4, 5, 6, 7 |
| §4 GameTests: each preset; overrides and `-1`; old config; ratchet across a swap; a player leaving; turret-like source vs burst; pace on gaps not windups; every damage path; chat thresholds | 9, 10, 11, 12, 13, 14, 8/15 |
| §4 Bench numbers as a test with a tolerance, own batch | 19 (`BenchTests.check`), 21, 22, 33 |
| Out of scope (B2, B3, per-world preset, datapacks, ranged scaling) | nothing planned |

### Placeholder scan

Searched the plan for "TBD", "TODO", "implement later", "fill in", "similar to Task", "add error handling", "write tests for the above": none. Values that depend on measurements are given as rules with the formula, the estimate it yields today and the test that pins the measured value (Tasks 21 to 33); `<ticks>`, `<P>`, `<commit>` and the like in Tasks 22, 23 and 34 stand for numbers the step's own command prints.

### Names used across tasks

| Defined in | Names |
|---|---|
| Task 1 | `TestFilter.BENCH_PREFIX`, `pattern`, `keep`; `-PtestOnly`, `-Pbench` |
| Task 2 | `Preset` (`id`, `health`, `damage`, `attackPace`, `gearScaling`, `minFightShare`, `perPlayerFactor`, `byName`, `ids`); `BossTuning` (record fields, `Globals.DEFAULT`, `Overrides.NONE`, `MIN_GAP`, `DEFAULT`, `resolve`, `forPreset`, `legacy`, `pacedGap`, `withGearScaling`, `withMinFightShare`, `withDamage`, `withShowScaling`); `TuningTests.PURE`, `TuningTests.near` |
| Tasks 3-5 | `GearScore` (`attributeValue`, `afterArmor`, `effectiveHealth`, `withEquipment`, `offenseWith`, `offense`, `maxHealth`, `armor`, `toughness`, `protection`, `defense`, `referenceDefense`); `BenchGear` (`enchanted`, `applyEquipment`, `equip`); `BossReference` (`BOSSES`, `BASE_HEALTH`, `Row`, `ROWS`, `row`); `GearScoreTests.ITEMS` |
| Tasks 6-8 | `GearScaling` (`MAX_HEALTH`, `MAX_DAMAGE`, `Ratios`, `Multipliers.NONE`, `health`, `damage`, `observe`, `best`, `multipliers`, `save`, `load`); `FightPace` (`WINDOW`, `SHIMMER_EVERY`, `minFightTicks`, `windowShare`, `record`, `lostIn`, `allowed`, `clear`); `ScalingNotice` (`SHOW_ABOVE`, `CHANGE`, `update`, `decimal`) |
| Task 9 | `ModConfig.BOSS_PRESET`, `BOSS_SHOW_SCALING`, `BossSection`, `BOSS_SECTIONS`; `BossTuning.forBoss`; `TuningTests.CONFIG`, `restoreConfig` |
| Tasks 10-16 | `CelestialBoss` `SCALING_EVERY`, `PARTICIPANT_RADIUS`, `tuning`, `retune`, `rescaleNow`, `participants`, `damageFactor`, `gearMultipliers`, `gearBest`, `ABSORB_EVENT`, `minFightTicks`, `paceWindowShare`, `paceLost`, `paceDamage`, `absorbShimmers`, `absorbShimmer`, `globalCooldownLeft`, `finaleMarked`, `barName`; `BossAttack` `cooldownTicks`, `minPhase`, `minRange`, `maxRange`; `BossCombo.cooldownTicks`; `BossMinion.damageFactor`; `SunHerald.burn` (public); `SafetyNet`; `BossStagePayload.finale`; `DifficultyWiringTests` `AT`, `frost`, `whenHurtable`, `near`, `ascendant`; `DifficultyVisibilityTests.received`, `ADAPTS` |
| Tasks 17-18 | chapter id `difficulty`; `BossInfo.lines`; `BossCommands.RANGE`, `info` |
| Tasks 19-22 | `BossBench` (`BATCH_PREFIX`, `LOG`, `REACTION`, `MAX_TICKS`, `AT`, `RING`, `BASELINE_110`, `Result`, `fight`, `hit`, `player`); `BenchCompat` (`VERSION`, `presets`, `prepare`, `canBeHurt`, `chores`, `adds`); `BenchTests` (`fights`, `check`); `AttackSurvey` (`LOG`, `TAIL`, `GAP`, `BOSS_AT`, `Row`, `typicalHit`, `spawnInStage`) |
| Tasks 23-32 | `CelestialBoss.addPoise`; `BalanceTests` (`floorTo`, `ceilTo`, `typicalHit`, `THREE_HITS`, `jumpArc`); `MagmaTitan.BURN_CAP`, `cappedBurn`; `TideTitan.clearsTheWave` (public), `TSUNAMI_JUMP`; `EnderColossus.LEVITATION_REST`, `liftsAgain`, `ADD_CAP`; `VoidSovereign.UNMAKING_PLAYER_CAP`, `WRAITH_GRACE`, `wraithCount` |
| Task 35 | `Showcase.b1Shots`; shots `hud_b1_finale_chat`, `hud_b1_finale_chat_de`, `hud_b1_shimmer` |
