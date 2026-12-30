# Boss balance (B1)

The numbers behind B1, the difficulty sub-project of 2.0: the anchors it was built on, the attack survey and the fight
bench, the 1.1.0 baseline and every balance decision with the rule that made it.
Spec: `docs/superpowers/specs/2026-12-02-endgame-b1-difficulty-design.md`.
Plan: `docs/superpowers/plans/2026-12-02-endgame-b1-difficulty.md`.

## Anchors at the start of B1

Base commit: `01c8745f`. Full suite: `1231` tests.

All symbols the plan names were found on the merged base; none was renamed. Paths are under
`src/main/java/com/celestialascent/`.

| Symbol | File:line |
|---|---|
| `CelestialBoss.updateScaling` | `boss/CelestialBoss.java:2302` |
| `CelestialBoss.scaledHealth` | `boss/CelestialBoss.java:797` |
| `CelestialBoss.effectiveMaxHealth` | `boss/CelestialBoss.java:2298` |
| `CelestialBoss.damageScaleFor` | `boss/CelestialBoss.java:2293` |
| `CelestialBoss.POISE_WINDOW` | `boss/CelestialBoss.java:145` |
| `CelestialBoss.POISE_SHARE` | `boss/CelestialBoss.java:147` |
| `CelestialBoss.cooldowns` | `boss/CelestialBoss.java:161` |
| `CelestialBoss.comboCooldowns` | `boss/CelestialBoss.java:163` |
| `CelestialBoss.globalCooldown` (field) | `boss/CelestialBoss.java:240` |
| `globalCooldown = phase() >= 2 ? 6 : ...` (in `finishAttack`) | `boss/CelestialBoss.java:1500` |
| `% 100 == 0) updateScaling()` (in `aiStep`) | `boss/CelestialBoss.java:1197` |
| `CelestialBoss.BLINK_EVENT` | `boss/CelestialBoss.java:1095` |
| `CelestialBoss.finishAttack` | `boss/CelestialBoss.java:1456` |
| `CelestialBoss.finishCombo` | `boss/CelestialBoss.java:1504` |
| `CelestialBoss.recordPoise` | `boss/CelestialBoss.java:1513` |
| `CelestialBoss.refreshBarName` | `boss/CelestialBoss.java:1985` |
| `CelestialBoss.sendStage` | `boss/CelestialBoss.java:2001` |
| `CelestialBoss.wardShell` | `boss/CelestialBoss.java:2023` |
| `CelestialBoss.handleEntityEvent` | `boss/CelestialBoss.java:2045` |
| `CelestialBoss.hurt` | `boss/CelestialBoss.java:2437` |
| the cap `0.08f * damageScale` (in `hurt`) | `boss/CelestialBoss.java:2448` |
| `CelestialBoss.strike` | `boss/CelestialBoss.java:2545` |
| `BOSS_DAMAGE_MULT` read in `strike` | `boss/CelestialBoss.java:2553` |
| `BOSS_HEALTH_MULT`, `BOSS_SCALE_PER_PLAYER` read in `updateScaling` | `boss/CelestialBoss.java:2306` |
| `CelestialBoss.addAdditionalSaveData` | `boss/CelestialBoss.java:3052` |
| `CelestialBoss.readAdditionalSaveData` | `boss/CelestialBoss.java:3081` |
| `BossMinion.damageMultiplier` (`BOSS_DAMAGE_MULT` read at 388, default at 390) | `boss/BossMinion.java:386` |
| `EnderColossus.bulletHit` (`BULLET_DAMAGE * BOSS_DAMAGE_MULT` read) | `empire/EnderColossus.java:1191` (read 1201) |
| `SunHerald.burn` (`SUN_FIRE_DAMAGE * BOSS_DAMAGE_MULT` read) | `stars/SunHerald.java:1565` (read 1567) |
| `VoidWraith` hit from `ATTACK_DAMAGE` | `abyss/VoidWraith.java:75` |
| `ModConfig.BOSS_HEALTH_MULT`, `BOSS_DAMAGE_MULT`, `BOSS_SCALE_PER_PLAYER` | `core/ModConfig.java:9-11` (defined 32-34) |
| `MagmaTitan.burnTick` | `titans/MagmaTitan.java:1839` |
| `MagmaTitan.GLOB_DAMAGE` | `titans/MagmaTitan.java:167` |
| `MagmaTitan.POOL_DAMAGE` | `titans/MagmaTitan.java:143` |
| `MagmaTitan.POOL_PULSES` | `titans/MagmaTitan.java:142` |
| `TideTitan.clearsTheWave` | `titans/TideTitan.java:979` |
| `TideTitan.TSUNAMI_JUMP` | `titans/TideTitan.java:169` |
| `TideTitan.tsunami` | `titans/TideTitan.java:897` |
| `SunHerald.FLARE_DAMAGE` | `stars/SunHerald.java:123` |
| `SunHerald.NOVA_DAMAGE` | `stars/SunHerald.java:179` |
| `SunHerald.SUNBURST_DAMAGE` | `stars/SunHerald.java:128` |
| `EnderColossus.CRYSTAL_HEAL` | `empire/EnderColossus.java:174` |
| `EnderColossus.BULLET_LEVITATION` | `empire/EnderColossus.java:158` |
| `EnderColossus` `healing_crystals` attack | `empire/EnderColossus.java:575` |
| `EnderColossus.onPhaseChange` | `empire/EnderColossus.java:1366` |
| `VoidSovereign.THRONE_DAMAGE` | `abyss/VoidSovereign.java:216` |
| `VoidSovereign.UNMAKING_DAMAGE` | `abyss/VoidSovereign.java:201` |
| `VoidSovereign.unmakingBlink` | `abyss/VoidSovereign.java:1196` |
| `VoidSovereign.wraiths` | `abyss/VoidSovereign.java:1470` |

## Tests pinned to legacy tuning

Old tests that got `boss.retune(BossTuning.legacy())` because B1's defaults (gear scaling, safety net) changed what they
measure, with the reason. (Filled by Tasks 11 and 12.)

- **Task 10** (bosses read their tuning: preset health, per-player health, damage factor): none. Standard with the
  default global options gives every old number exactly (health ×1, +50 % per added player, damage ×1); the full suite
  (1278) passed unchanged.
- **Task 11** (gear scaling at Standard 0.5, with the ratchet): none. The mock players of old tests report creative,
  and a creative player's gear doesn't count; their survival players are bare, hold a single item below a boss's
  reference, or wear strong armor only in checks without a boss's hit. No multiplier rises, and the full suite (1288 with
  the world-difficulty hit) passed unchanged. Boss tests run on Normal, where the difficulty changes nothing. The review
  fixes (reference gear live, loot share as shares of max health, gear below the reference counting as reference gear,
  the killing blow's share) pinned none either (1293).
- **Task 12** (the safety net at Standard, 40 % of each boss's target length, a 100-tick window on the final damage):
  one, the only old test that failed in the full suite (run at Standard, every boss with its net). The other Magma
  shell tests pass unchanged: the boss's own cut (the shell, the Seraph's ward) runs before the window in one step
  (`CelestialBoss.finalDamage`), so the shell still takes every whole hit and breaks on schedule
  (`MagmaTitanTests.safetyNetCutsAfterTheShell`, `shellBreaksAndStaggersUnderAFullWindow`,
  `AstralSeraphTests.safetyNetCutsAfterTheWard`). Minor bosses (the Colossus's guards) skip the net and the gear
  scaling (`SafetyNetTests.minorBossSkipsTheSafetyNetAndTheGearScaling`). Suite after Task 12: 1307.
  - `MagmaTitanTests.shellBreakingHitPassesTheRestInFull`: what the shell-breaking hit costs the titan (2.5 + 43 of a
    48 hit). Within one window the titan loses the bare 8 % hit 24 ticks earlier and about 7.1 % while the shell is
    worn down (half of the 85 the shell takes), 15.1 % against the Magma Titan's 13.9 % per 100 ticks, so the net held
    the breaking hit back whole; even without the bare hit, the wear and the breaking hit (7.6 %) would pass the
    window; safety net (Task 12). (At Task 21's measured target, 1740 ticks, the window is 14.4 %: still exceeded.)
    Since Task 33 the target is 1840 ticks: the window is 13.6 % (100 / 736), still exceeded by 15.1 % and 14.7 %.
- **Task 21** (measured typical hits and target lengths: every boss's Standard safety net and reference defense
  moved): none. The tests that depend on a target length compute it from the row (`SafetyNetTests`, the Magma shell
  and Seraph ward tests set their window through `withMinFightShare(... / target)`), the gear-scaling tests compute
  the defense from the row's typical hit (`DifficultyWiringTests`, `BossReferenceTests`), and the full suite
  (1339) passed unchanged.
- **Task 33** (the targets re-measured, the Astral Seraph's health 1200 → 1550): none. The tests that read a target or
  the Seraph's health read them from the row or from `baseMaxHealth()`, and the full suite (1382) passed unchanged.

## Attack survey (2.0)

`test/AttackSurvey.java` (Task 20), measured by Task 21:
`./gradlew runGameTestServer -Pbench -PtestOnly='^bench_survey_'`. The survey is not seeded (the fight bench is). All
14 runs (two in Task 20, 12 in Task 21) gave the same typical hits and capped-hit shares. Each cell
below is the most common value of Task 21's 12 runs; a row whose runs differed (an attack aimed or placed at
random) says how in its note. Since Task 21 a survey fails when its typical hit is more than 0.5 off
`BossReference`'s.

**How it measures.** The victim is a survival test player in no armor (a row reads an attack's raw damage, as the
typical hit is meant), with 1024 max health, healed every tick and kept on its spot 3 to 10 blocks north of the boss
(flying for an anti-air attack). Vanilla's 10-tick hurt immunity stays, so overlapping hits are swallowed or cut as
for a real player standing there. Each boss is loaded straight into each stage (no stage change, no intro), cannot
walk, and runs at legacy tuning: damage ×1, no gear scaling, no safety net; world difficulty Normal. Each attack is
forced 5 times, each on a fresh boss, and up to 15 times while none of its runs landed.

**Columns.** *Largest hit*: the largest single hit of all runs, before the victim's immunity. *Total, standing*: the
health a player who stands still loses to the whole attack, what it leaves behind included, in the median run (the
columns after *Worst run* are that run's too). *Worst run*: the largest total of the runs. *Most in 20 ticks*: the
most of the total in any second. *After it*: the part of the total after the attack ended (pools, fields, rain still
falling), and *DoT/s* the most of it in any second. *Landed*: runs that took health. *Cut*: a run's window closed
before its hazards were done (at most 400 ticks after the attack). Stages count from 1. An *ambient* row is the boss
idle for 1200 ticks with the victim 3 blocks away (auras, the sky's strikes); its *DoT/s* is its mean per second.
Health points: one heart is 2.

**The typical hit** is the median of the attacks' largest hits (attacks that never hit left out), rounded to 0.5.
**The capped-hit share** is what one player hit far above the 8 % cap takes from a fresh boss through its real `hurt`
path (its armor and its own cuts), as a share of its effective max health, at Standard's health with one player (no
gear scaling, no safety net, no ward). Task 23 sets the poise share from it.

### Summary

| Boss | Typical hit | Capped-hit share | Attacks (hitting) | Most in 20 ticks | Most DoT/s after an attack | Ambient most in 20 ticks |
|---|---|---|---|---|---|---|
| Frost Titan | 10 | 0.0645 | 11 (9) | 20 | 0 | 0 |
| Tide Titan | 8 | 0.0681 | 10 (8) | 12 | 2 | 0 |
| Storm Titan | 12 | 0.0723 | 10 (9) | 15 | 3 | 9 |
| Magma Titan | 13 | 0.0663 | 10 (9) | 26 | 5 | 1 |
| Sentinel Construct | 10 | 0.0507 | 9 (7) | 20 | 0 | 0 |
| Ender Colossus | 10 | 0.0672 | 10 (9) | 20 | 4 | 0 |
| Astral Seraph | 12 | 0.0685 | 9 (7) | 32 | 0 | 0 |
| Nebula Leviathan | 14 | 0.0672 | 9 (7) | 28 | 0 | 0 |
| Sun Herald | 15 | 0.0620 | 10 (9) | 38 | 2 | 0 |
| Void Sovereign | 19 | 0.0456 | 11 (8) | 44 | 0 | 0 |

### What the survey does not measure

A row that reads 0 does not make an attack harmless. Its `note` says why the survey's victim (alone, standing still
near the boss's middle, without what the fight left) took nothing:

| Note | Attack(s) | What really happens |
|---|---|---|
| `pull` | Tide Titan undertow, Leviathan gravity_tide | pulls players in, then hurts who got close (the Tide Titan's water crashes round it, the Leviathan's maw crushes); the victim never moves |
| `chains` | Void Sovereign void_chains | chains up to three players to it for 4 s; one farther than 8 blocks is yanked back and hurt (10) |
| `throw` | Sun Herald solar_wind | throws everyone near it about 8 blocks away; no damage of its own (a gap breaker), but it sets up the next hit |
| `far_band` | Void Sovereign abyssal_throne | the throne band hurts 6 to 18 blocks out (8 every 20 ticks); the victim stands at 3. Task 31 sets it from its constants |
| `calm_eye` | Storm Titan eye_of_storm | the eye is calm where the victim stands; the storm round it is not |
| `needs_frost` | Frost Titan shatter | bursts the frost the fight left; a fresh boss has none |
| `summons` | Seraph crystal_wardens, Leviathan starspawn, Sovereign wraith_call | the damage is the adds' (the row's note gives what they took from the victim; the fight bench kills them after 100 ticks) |
| `heal`, `shield`, `shell`, `wall`, `water` | Colossus healing_crystals, Sentinel self_repair and shield_drones, Magma obsidian_shell, Frost glacier_wall, Tide rising_tide | they heal or shield the boss or change the arena; what they do to a fight is not a hit on a standing player |
| `heal,late_burst` | Seraph crystal_choir | the choir crystals left standing burst for 12 within 4 blocks 300 ticks after the choir, warned only 40 ticks before: after the survey's window closed |

**What a stage change sets up** is missing too: each boss is loaded straight into its stage. The ambient row of a
stage names what it lacks: the Tide Titan's risen tide (`no_risen_tide`, stages 2 and 3), the Storm Titan's lightning
rods (`no_rods`, 2 and 3), the Magma Titan's cracks (`no_cracks`, 2) and cracks and streams (`no_cracks_streams`,
3), the Sentinel's pylons (`no_pylons`), the Colossus's pillars and guards (`no_pillars_guards`), the Seraph's pillars
(`no_pillars`), the Leviathan's broken rim and rifts (`no_rim_rifts`, 3), the Herald's patches of sun fire
(`no_sun_fire_patches`). The Frost Titan's frost field only slows; the Void Sovereign's stage changes set nothing up.

**Also not measured:**
- **The Magma Titan's hot floor.** Its stage-2 cracks, its stage-3 stream ground and the crack line of magma_fist are
  vanilla magma blocks: vanilla's `HOT_FLOOR` damage (1 a hit) to whoever stands on them, outside the titan's burn
  clock (`MagmaTitan.burnTick`), so also outside any cap on it. The survey has no cracks (no stage change) and its
  victim's spot is never cracked (a crack is never placed under a creature), so the Magma rows do not show the stacked
  damage over time a real fight has. Task 24 decides the burn cap with this in mind. *Since Task 24* the titan's own
  magma burns on its clock instead, under the cap ("Balance decisions" below); the survey still does not see it.
- **Effects' own damage** (Wither, poison): a test player never ticks an effect; the hit that applies one is measured.
- **Cross-attack stacking:** one attack at a time; overlapping hazards of two attacks are not added up.
- **Combos:** only single attacks are forced; a combo's links are attacks surveyed on their own.
- **Armor:** the victim wears none. The typical hit is raw; the gear score puts it through the armor formula.

### Per attack

#### Frost Titan

| Stage | Attack | Largest hit | Total, standing | Worst run | Most in 20 ticks | After it | DoT/s | Landed | Cut | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 1 | slam | 14 | 14 | 14 | 14 | 0 | 0 | 5/5 |  |  |
| 1 | ice_spikes | 11 | 11 | 11 | 11 | 0 | 0 | 5/5 |  |  |
| 1 | frost_breath | 2.5 | 7.5 | 7.5 | 5 | 0 | 0 | 5/5 |  |  |
| 1 | frozen_grasp | 8 | 8 | 8 | 8 | 0 | 0 | 5/5 |  |  |
| 1 | icicle_volley | 8 | 8 | 8 | 8 | 0 | 0 | 5/5 |  |  |
| 2 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 2 | blizzard | 10 | 36 | 36 | 20 | 0 | 0 | 5/5 |  | varies: total 20 to 36, 36 in 6 of 12 runs; worst run 28 to 44, 36 in 7 of 12 runs; most in 20 ticks 12 to 20, 20 in 8 of 12 runs |
| 2 | glacier_wall | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | wall |
| 2 | avalanche | 10 | 10 | 10 | 10 | 0 | 0 | 5/5 |  |  |
| 3 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 3 | slam_triple | 12 | 23 | 23 | 12 | 0 | 0 | 5/5 |  |  |
| 3 | absolute_zero | 7 | 28 | 28 | 7 | 0 | 0 | 5/5 |  |  |
| 3 | shatter | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | needs_frost |

#### Tide Titan

| Stage | Attack | Largest hit | Total, standing | Worst run | Most in 20 ticks | After it | DoT/s | Landed | Cut | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 1 | trident_throw | 8 | 8 | 8 | 8 | 0 | 0 | 5/5 |  |  |
| 1 | tidal_wave | 9 | 9 | 9 | 9 | 0 | 0 | 5/5 |  |  |
| 1 | whirlpool | 4 | 16 | 16 | 8 | 0 | 0 | 5/5 |  |  |
| 1 | riptide_lunge | 10 | 10 | 10 | 10 | 0 | 0 | 5/5 |  |  |
| 1 | trident_volley | 8 | 8 | 8 | 8 | 0 | 0 | 5/5 |  |  |
| 2 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_risen_tide |
| 2 | water_jet | 3.5 | 10.5 | 10.5 | 7 | 0 | 0 | 5/5 |  |  |
| 2 | bubble_prison | 2 | 4 | 4 | 2 | 4 | 2 | 5/5 |  |  |
| 2 | rising_tide | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | water |
| 3 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_risen_tide |
| 3 | tsunami | 12 | 12 | 12 | 12 | 0 | 0 | 5/5 |  |  |
| 3 | undertow | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | pull |

#### Storm Titan

| Stage | Attack | Largest hit | Total, standing | Worst run | Most in 20 ticks | After it | DoT/s | Landed | Cut | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 1 | lightning_call | 15 | 15 | 15 | 15 | 0 | 0 | 5/5 |  |  |
| 1 | wind_gust | 6 | 6 | 6 | 6 | 0 | 0 | 5/5 |  |  |
| 1 | thunder_clap | 14 | 14 | 14 | 14 | 0 | 0 | 5/5 |  |  |
| 1 | thunder_spear | 12 | 12 | 12 | 12 | 0 | 0 | 5/5 |  |  |
| 1 | sky_bolt | 12 | 12 | 12 | 12 | 0 | 0 | 5/5 |  |  |
| 2 | *ambient (1200 ticks)* | 9 | 9 | | 9 | | 0.15 | | | no_rods; varies: largest hit 0 to 9, 9 in 9 of 12 runs; total 0 to 27, 9 in 5 of 12 runs; most in 20 ticks 0 to 9, 9 in 9 of 12 runs; mean per second 0 to 0.45, 0.15 in 5 of 12 runs |
| 2 | storm_dash | 13 | 13 | 13 | 13 | 0 | 0 | 5/5 |  |  |
| 2 | chain_lightning | 10 | 10 | 10 | 10 | 0 | 0 | 5/5 |  |  |
| 2 | static_field | 3 | 27 | 27 | 3 | 27 | 3 | 5/5 |  |  |
| 3 | *ambient (1200 ticks)* | 9 | 18 | | 9 | | 0.3 | | | no_rods; varies: total 9 to 36, 18 in 6 of 12 runs; mean per second 0.15 to 0.6, 0.3 in 6 of 12 runs |
| 3 | tempest | 11 | 11 | 11 | 11 | 0 | 0 | 4/5 |  | varies: landed 3/5 to 5/5, 4/5 in 7 of 12 runs |
| 3 | eye_of_storm | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | calm_eye |

#### Magma Titan

| Stage | Attack | Largest hit | Total, standing | Worst run | Most in 20 ticks | After it | DoT/s | Landed | Cut | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 1 | meteor | 13 | 39 | 39 | 26 | 0 | 0 | 5/5 |  |  |
| 1 | eruption | 16 | 16 | 16 | 16 | 0 | 0 | 5/5 |  |  |
| 1 | flame_breath | 4 | 12 | 12 | 8 | 0 | 0 | 5/5 |  |  |
| 1 | magma_fist | 15 | 15 | 15 | 15 | 0 | 0 | 5/5 |  |  |
| 1 | fire_geyser | 13 | 13 | 13 | 13 | 0 | 0 | 5/5 |  |  |
| 2 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_cracks |
| 2 | lava_pool | 5 | 25 | 25 | 5 | 20 | 5 | 5/5 |  |  |
| 2 | obsidian_shell | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | shell |
| 2 | lava_geysers | 14 | 14 | 14 | 14 | 0 | 0 | 5/5 |  |  |
| 3 | *ambient (1200 ticks)* | 1 | 60 | | 1 | | 1 | | | no_cracks_streams |
| 3 | cataclysm | 14 | 14 | 28 | 14 | 0 | 0 | 5/5 |  | varies: total 14 to 28, 14 in 11 of 12 runs; worst run 14 to 28, 28 in 11 of 12 runs |
| 3 | molten_rain | 7 | 49 | 49 | 14 | 0 | 0 | 5/5 |  | since Task 25 ("Balance decisions"): largest hit 6.5, total 32.5, worst 32.5, most in 20 ticks 13 |

#### Sentinel Construct

| Stage | Attack | Largest hit | Total, standing | Worst run | Most in 20 ticks | After it | DoT/s | Landed | Cut | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 1 | laser | 5 | 15 | 15 | 10 | 0 | 0 | 5/5 |  |  |
| 1 | stomp | 12 | 12 | 12 | 12 | 0 | 0 | 5/5 |  |  |
| 1 | sweep_laser | 10 | 10 | 10 | 10 | 0 | 0 | 5/5 |  |  |
| 1 | mortar_salvo | 10 | 20 | 20 | 20 | 0 | 0 | 5/5 |  | varies: most in 20 ticks 10 to 20, 20 in 11 of 12 runs |
| 1 | tracking_laser | 9 | 9 | 9 | 9 | 0 | 0 | 5/5 |  |  |
| 2 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_pylons |
| 2 | charge | 12 | 12 | 12 | 12 | 0 | 0 | 5/5 |  |  |
| 2 | shield_drones | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | shield |
| 3 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_pylons |
| 3 | overload | 9 | 9 | 9 | 9 | 0 | 0 | 5/5 |  |  |
| 3 | self_repair | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | heal |

#### Ender Colossus

| Stage | Attack | Largest hit | Total, standing | Worst run | Most in 20 ticks | After it | DoT/s | Landed | Cut | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 1 | void_slam | 18 | 18 | 18 | 18 | 0 | 0 | 5/5 |  |  |
| 1 | ender_beam | 10 | 10 | 10 | 10 | 0 | 0 | 5/5 |  |  |
| 1 | rift_blink | 15 | 15 | 15 | 15 | 0 | 0 | 5/5 |  |  |
| 1 | portal_ambush | 12 | 12 | 12 | 12 | 0 | 0 | 5/5 |  |  |
| 1 | sky_inversion | 9 | 9 | 9 | 9 | 0 | 0 | 5/5 |  |  |
| 2 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_pillars_guards |
| 2 | shulker_barrage | 4 | 8 | 8 | 4 | 8 | 4 | 5/5 |  | varies: total 4 to 8, 8 in 8 of 12 runs; worst run 8 to 12, 8 in 8 of 12 runs; most in 20 ticks 4 to 8, 4 in 10 of 12 runs; after it 4 to 8, 8 in 8 of 12 runs; DoT/s 4 to 8, 4 in 10 of 12 runs; landed 4/5 to 5/5, 5/5 in 11 of 12 runs |
| 2 | healing_crystals | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | heal |
| 2 | inversion | 10 | 10 | 10 | 10 | 0 | 0 | 5/5 |  |  |
| 3 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_pillars_guards |
| 3 | gravity_well | 20 | 20 | 20 | 20 | 0 | 0 | 5/5 |  |  |
| 3 | rift_storm | 4 | 12 | 16 | 4 | 12 | 4 | 5/5 |  | varies: total 8 to 16, 12 in 6 of 12 runs; worst run 12 to 20, 16 in 7 of 12 runs; most in 20 ticks 4 to 8, 4 in 10 of 12 runs; after it 8 to 16, 12 in 6 of 12 runs; DoT/s 4 to 8, 4 in 10 of 12 runs; landed 4/5 to 5/5, 5/5 in 11 of 12 runs |

#### Astral Seraph

| Stage | Attack | Largest hit | Total, standing | Worst run | Most in 20 ticks | After it | DoT/s | Landed | Cut | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 1 | light_lances | 16 | 48 | 48 | 32 | 0 | 0 | 5/5 |  |  |
| 1 | wing_gust | 9 | 9 | 9 | 9 | 0 | 0 | 5/5 |  |  |
| 1 | dive | 18 | 18 | 18 | 18 | 0 | 0 | 5/5 |  |  |
| 1 | halo_disc | 11 | 22 | 22 | 22 | 0 | 0 | 5/5 |  |  |
| 2 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_pillars |
| 2 | radiant_nova | 14 | 14 | 14 | 14 | 0 | 0 | 5/5 |  |  |
| 2 | feather_storm | 9 | 27 | 27 | 18 | 0 | 0 | 5/5 |  |  |
| 2 | crystal_wardens | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | summons; its adds took 12, largest hit 6 |
| 3 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_pillars |
| 3 | crystal_choir | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | heal,late_burst |
| 3 | judgement_beam | 12 | 48 | 48 | 24 | 0 | 0 | 5/5 |  |  |

#### Nebula Leviathan

| Stage | Attack | Largest hit | Total, standing | Worst run | Most in 20 ticks | After it | DoT/s | Landed | Cut | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 1 | void_bite | 20 | 20 | 20 | 20 | 0 | 0 | 5/5 |  |  |
| 1 | nebula_breath | 8 | 24 | 24 | 16 | 0 | 0 | 5/5 |  |  |
| 1 | coil | 6 | 24 | 24 | 12 | 0 | 0 | 5/5 |  |  |
| 1 | tail_whip | 14 | 14 | 14 | 14 | 0 | 0 | 5/5 |  |  |
| 2 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 2 | star_rain | 14 | 42 | 42 | 28 | 0 | 0 | 5/5 |  |  |
| 2 | burrow_dive | 18 | 18 | 18 | 18 | 0 | 0 | 5/5 |  |  |
| 2 | starspawn | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | summons; its adds took 10, largest hit 5 |
| 3 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_rim_rifts |
| 3 | devour | 24 | 24 | 24 | 24 | 0 | 0 | 5/5 |  |  |
| 3 | gravity_tide | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | pull |

#### Sun Herald

| Stage | Attack | Largest hit | Total, standing | Worst run | Most in 20 ticks | After it | DoT/s | Landed | Cut | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 1 | solar_flare | 7 | 21 | 21 | 14 | 0 | 0 | 5/5 |  |  |
| 1 | sunburst | 23 | 23 | 23 | 23 | 0 | 0 | 5/5 |  |  |
| 1 | corona_ring | 14.5 | 14.5 | 14.5 | 14.5 | 0 | 0 | 5/5 |  |  |
| 1 | dawn_blade | 15 | 37 | 37 | 26 | 0 | 0 | 5/5 |  |  |
| 1 | skyward_spears | 10 | 10 | 10 | 10 | 0 | 0 | 5/5 |  |  |
| 2 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_sun_fire_patches |
| 2 | eclipse | 15 | 60 | 60 | 30 | 0 | 0 | 5/5 |  |  |
| 2 | sunspear_volley | 14 | 14 | 14 | 14 | 0 | 0 | 5/5 |  |  |
| 2 | solar_wind | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | throw |
| 3 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_sun_fire_patches |
| 3 | supernova | 38 | 38 | 38 | 38 | 0 | 0 | 5/5 |  |  |
| 3 | heliacal_rise | 16 | 65 | 65 | 25 | 2 | 2 | 5/5 |  | varies: worst run 65 to 69, 65 in 7 of 12 runs |

#### Void Sovereign

| Stage | Attack | Largest hit | Total, standing | Worst run | Most in 20 ticks | After it | DoT/s | Landed | Cut | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 1 | void_cleave | 26 | 26 | 26 | 26 | 0 | 0 | 5/5 |  |  |
| 1 | void_meteors | 18 | 72 | 72 | 36 | 0 | 0 | 5/5 |  | varies: total 54 to 72, 72 in 11 of 12 runs |
| 1 | black_hole | 8 | 40 | 40 | 16 | 0 | 0 | 5/5 |  |  |
| 1 | abyssal_rend | 20 | 20 | 20 | 20 | 0 | 0 | 5/5 |  |  |
| 1 | shadow_step | 20 | 20 | 20 | 20 | 0 | 0 | 5/5 |  |  |
| 1 | void_snare | 12 | 12 | 12 | 12 | 0 | 0 | 5/5 |  |  |
| 2 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 2 | wraith_call | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | summons; its adds took 8, largest hit 8 |
| 2 | collapse | 12 | 12 | 12 | 12 | 0 | 0 | 5/5 |  |  |
| 2 | void_chains | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | chains |
| 3 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 3 | unmaking | 22 | 88 | 88 | 44 | 0 | 0 | 5/5 |  |  |
| 3 | abyssal_throne | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 | yes | far_band |

## Fight bench (2.0)

Measured by Task 21, one run, the reference for the targets: with the seeded bench of `3ff583c7` (uncommitted then,
on `3f9ffcae`) and the targets before it, Magma 1720, Colossus 6860, Herald 4780. Only the Colossus's net binds, so
only its *netHeld* figures here depend on that target; the reference below gives its net at the new one.

```
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_'
```

A rerun gives the same Standard solo numbers for six bosses, nearly the same for the Astral Seraph, the Sun Herald, the
Void Sovereign and the Ender Colossus (medians within 0.55 %; other presets vary too, "Bench model"). The whole matrix
and the ten surveys take about 10 minutes. Reference gear, world difficulty Normal. The safety net held damage back only
in the Ender Colossus's fights (see "Did not finish" and the reference below).

**Columns.** *Fight ticks*: the median of the fights' lengths, in ticks the boss could be hurt (scenes, the intro and
stage changes left out: the safety net's target length is in these ticks). *Min–max*: the shortest and the longest
fight. *Total ticks*, *most adds* (alive at once), *netHeld* (what the safety net held back, as a share of max health),
*staggers* and *healed* (what the boss healed, as a share of max health) are the median fight's (the first fight by run
order whose length is the median, when several are). *maxDrift*: the farthest the boss got from its spawn in any fight,
in blocks. *Finale / Standard*: the ratio of the two medians.

### Medians

| Boss | Preset | Players | Fight ticks (median) | Min–max | Total ticks | Most adds | netHeld | Staggers | Healed | maxDrift | Finale / Standard |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Frost Titan | relaxed | 1 | 575 | 549–575 | 715 | 3 | 0.0000 | 2 | 0.0000 | 1.0 |  |
| Frost Titan | standard | 1 | 809 | 809–809 | 949 | 3 | 0.0000 | 3 | 0.0000 | 1.0 |  |
| Frost Titan | finale | 1 | 1082 | 1056–1082 | 1222 | 3 | 0.0000 | 0 | 0.0000 | 1.0 | 1.34 |
| Frost Titan | relaxed | 4 | 903 | 903–903 | 1043 | 3 | 0.0000 | 3 | 0.0000 | 1.0 |  |
| Frost Titan | standard | 4 | 1663 | 1663–1663 | 1803 | 3 | 0.0000 | 1 | 0.0000 | 1.0 |  |
| Frost Titan | finale | 4 | 2493 | 2473–2493 | 2633 | 3 | 0.0000 | 1 | 0.0000 | 1.0 | 1.50 |
| Tide Titan | relaxed | 1 | 627 | 627–627 | 767 | 3 | 0.0000 | 3 | 0.0000 | 0.0 |  |
| Tide Titan | standard | 1 | 926 | 926–926 | 1066 | 3 | 0.0000 | 3 | 0.0000 | 0.0 |  |
| Tide Titan | finale | 1 | 1199 | 1199–1199 | 1339 | 3 | 0.0000 | 1 | 0.0000 | 0.0 | 1.29 |
| Tide Titan | relaxed | 4 | 1063 | 1063–1063 | 1203 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  |
| Tide Titan | standard | 4 | 1913 | 1893–1913 | 2053 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  |
| Tide Titan | finale | 4 | 2843 | 2843–2843 | 2983 | 3 | 0.0000 | 2 | 0.0000 | 0.0 | 1.49 |
| Storm Titan | relaxed | 1 | 562 | 549–562 | 702 | 3 | 0.0000 | 2 | 0.0000 | 0.0 |  |
| Storm Titan | standard | 1 | 796 | 796–796 | 936 | 3 | 0.0000 | 3 | 0.0000 | 0.0 |  |
| Storm Titan | finale | 1 | 1056 | 1043–1056 | 1196 | 3 | 0.0000 | 0 | 0.0000 | 0.0 | 1.33 |
| Storm Titan | relaxed | 4 | 893 | 893–893 | 1033 | 3 | 0.0000 | 3 | 0.0000 | 0.0 |  |
| Storm Titan | standard | 4 | 1693 | 1693–1693 | 1833 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  |
| Storm Titan | finale | 4 | 2513 | 2503–2523 | 2653 | 3 | 0.0000 | 1 | 0.0000 | 0.0 | 1.48 |
| Magma Titan | relaxed | 1 | 1199 | 1121–1199 | 1339 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  |
| Magma Titan | standard | 1 | 1732 | 1706–1836 | 1872 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  |
| Magma Titan | finale | 1 | 2265 | 2031–2317 | 2405 | 3 | 0.0000 | 2 | 0.0000 | 0.0 | 1.31 |
| Magma Titan | relaxed | 4 | 2013 | 1903–2033 | 2153 | 3 | 0.0000 | 4 | 0.0000 | 0.0 |  |
| Magma Titan | standard | 4 | 4053 | 4003–4073 | 4193 | 3 | 0.0000 | 3 | 0.0000 | 0.0 |  |
| Magma Titan | finale | 4 | 6333 | 6043–6583 | 6473 | 3 | 0.0000 | 1 | 0.0000 | 0.0 | 1.56 |
| Sentinel Construct | relaxed | 1 | 510 | 497–536 | 650 | 3 | 0.0000 | 2 | 0.0100 | 0.0 |  |
| Sentinel Construct | standard | 1 | 744 | 666–757 | 884 | 4 | 0.0000 | 3 | 0.1000 | 0.0 |  |
| Sentinel Construct | finale | 1 | 926 | 830–1040 | 1066 | 4 | 0.0000 | 3 | 0.1000 | 0.0 | 1.24 |
| Sentinel Construct | relaxed | 4 | 815 | 745–847 | 955 | 4 | 0.0000 | 3 | 0.1000 | 0.0 |  |
| Sentinel Construct | standard | 4 | 1541 | 1419–1593 | 1681 | 4 | 0.0000 | 2 | 0.1000 | 0.0 |  |
| Sentinel Construct | finale | 4 | 2225 | 1985–2470 | 2365 | 4 | 0.0000 | 2 | 0.1000 | 0.0 | 1.44 |
| Ender Colossus | relaxed | 1 | 3149 | 2811–3500 | 3289 | 8 | 0.0000 | 3 | 0.4500 | 4.9 |  |
| Ender Colossus | standard | 1 | 6888 | 5032–9224 | 7028 | 8 | 0.0149 | 7 | 1.2000 | 4.9 |  |
| Ender Colossus | finale | 1 | **did not finish** (run 1 of 49: 35930 ticks) | | 36000 | 4 | 1.5600 | 0 | hpLeft 0.9855, healed 7.1827 | 4.9 | |
| Ender Colossus | relaxed | 4 | 8743 | 7043–10963 | 8883 | 8 | 0.0000 | 7 | 1.3500 | 29.3 |  |
| Ender Colossus | standard | 4 | **did not finish** (run 1 of 49: 35930 ticks) | | 36000 | 4 | 0.0000 | 0 | hpLeft 0.9881, healed 4.7521 | 14.9 | |
| Ender Colossus | finale | 4 | **did not finish** (run 1 of 49: 35930 ticks) | | 36000 | 4 | 0.0000 | 0 | hpLeft 0.9848, healed 3.1979 | 13.6 | |
| Astral Seraph | relaxed | 1 | 1485 | 1225–1485 | 1625 | 4 | 0.0000 | 1 | 0.2250 | 7.6 |  |
| Astral Seraph | standard | 1 | 2252 | 1862–2668 | 2392 | 3 | 0.0000 | 1 | 0.2250 | 7.6 |  |
| Astral Seraph | finale | 1 | 4137 | 2499–7972 | 4277 | 3 | 0.0000 | 3 | 0.6750 | 7.6 | 1.84 |
| Astral Seraph | relaxed | 4 | 3303 | 2293–3303 | 3443 | 3 | 0.0000 | 2 | 0.4500 | 7.6 |  |
| Astral Seraph | standard | 4 | **did not finish** (run 1 of 49: 35860 ticks) | | 36000 | 3 | 0.0000 | 36 | hpLeft 0.6288, healed 7.6570 | 7.5 | |
| Astral Seraph | finale | 4 | **did not finish** (run 1 of 49: 35860 ticks) | | 36000 | 3 | 0.0000 | 36 | hpLeft 1.0000, healed 5.4449 | 7.6 | |
| Nebula Leviathan | relaxed | 1 | 1719 | 1706–1719 | 1859 | 0 | 0.0000 | 0 | 0.0000 | 9.8 |  |
| Nebula Leviathan | standard | 1 | 2811 | 2798–2811 | 2951 | 0 | 0.0000 | 1 | 0.0000 | 9.8 |  |
| Nebula Leviathan | finale | 1 | 3799 | 3786–3825 | 3939 | 0 | 0.0000 | 2 | 0.0000 | 9.5 | 1.35 |
| Nebula Leviathan | relaxed | 4 | 3513 | 3513–3533 | 3653 | 0 | 0.0000 | 2 | 0.0000 | 9.7 |  |
| Nebula Leviathan | standard | 4 | 7103 | 7073–7103 | 7243 | 0 | 0.0000 | 2 | 0.0000 | 9.7 |  |
| Nebula Leviathan | finale | 4 | 10553 | 10543–10573 | 10693 | 0 | 0.0000 | 4 | 0.0000 | 10.2 | 1.49 |
| Sun Herald | relaxed | 1 | 2798 | 2798–2811 | 2938 | 3 | 0.0000 | 1 | 0.0000 | 1.8 |  |
| Sun Herald | standard | 1 | 4800 | 4761–4826 | 4940 | 3 | 0.0000 | 1 | 0.0000 | 1.8 |  |
| Sun Herald | finale | 1 | 6607 | 6581–6620 | 6747 | 3 | 0.0000 | 2 | 0.0000 | 1.8 | 1.38 |
| Sun Herald | relaxed | 4 | 5833 | 5833–5853 | 5973 | 3 | 0.0000 | 2 | 0.0000 | 1.8 |  |
| Sun Herald | standard | 4 | 10193 | 10173–10213 | 10333 | 3 | 0.0000 | 3 | 0.0000 | 1.8 |  |
| Sun Herald | finale | 4 | 14263 | 14223–14303 | 14403 | 3 | 0.0000 | 6 | 0.0000 | 1.8 | 1.40 |
| Void Sovereign | relaxed | 1 | 6438 | 6425–6438 | 6578 | 4 | 0.0000 | 3 | 0.0000 | 5.5 |  |
| Void Sovereign | standard | 1 | 9207 | 9194–9233 | 9347 | 4 | 0.0000 | 4 | 0.0000 | 5.0 |  |
| Void Sovereign | finale | 1 | 11495 | 11469–11521 | 11635 | 4 | 0.0000 | 7 | 0.0000 | 6.0 | 1.25 |
| Void Sovereign | relaxed | 4 | 10163 | 10163–10193 | 10303 | 4 | 0.0000 | 5 | 0.0000 | 23.9 |  |
| Void Sovereign | standard | 4 | 17713 | 17713–17723 | 17853 | 4 | 0.0000 | 10 | 0.0000 | 36.4 |  |
| Void Sovereign | finale | 4 | 24813 | 24803–24843 | 24953 | 4 | 0.0000 | 13 | 0.0000 | 32.0 | 1.40 |

### Did not finish

Five tests fail because a fight did not end within 36000 ticks (a test stops at its first such fight; the table shows
that fight). None is a harness failure: in each the boss heals about as fast as the attackers wear it down, or faster.

| Test | Fight ticks | Health left | Healed (shares of max health) | Staggers | Why |
|---|---|---|---|---|---|
| `bench_fight_ender_colossus_finale_1` | 35930 | 0.9855 | 7.1827 | 0 | crystals (Task 28) |
| `bench_fight_ender_colossus_standard_4` | 35930 | 0.9881 | 4.7521 | 0 | crystals (Task 28) |
| `bench_fight_ender_colossus_finale_4` | 35930 | 0.9848 | 3.1979 | 0 | crystals (Task 28) |
| `bench_fight_astral_seraph_standard_4` | 35860 | 0.6288 | 7.6570 | 36 | choir (spec 3f9ffcae, Task 28) |
| `bench_fight_astral_seraph_finale_4` | 35860 | 1.0000 | 5.4449 | 36 | choir (spec 3f9ffcae, Task 28) |

- **Ender Colossus** (Standard and Finale at 4 players, Finale solo): its healing crystals. Each set heals about 15 % of
  its health in the 100 ticks before the bench breaks it (3 crystals, 1 % each every 20 ticks), and a new set can come
  every 500 ticks (the attack's cooldown, shorter than the crystals' 600-tick life). Solo under Standard they mend about
  1.2 times its health over a fight. This is the crystal balance item of Task 28. Its provisional target length counts
  the heals, so its safety net binds at reference gear: under Finale (70 % of the target) it lets through 2.1 % per 100
  ticks, less than a reference player deals, and it held back 1.56 times its max health in the Finale solo fight; under
  Standard see the reference below.
- **Astral Seraph** (Standard and Finale at 4 players): its crystal choir. The choir is a stage-3 ultimate (cooldown 600
  ticks, 480 under Finale's pace): 3 crystals each heal 1.5 % of its max health a second until broken, 22.5 % in the
  bench's 100 ticks. Every completed ultimate staggers the boss, so *staggers* counts the choirs (at 4 players no hit
  staggers it on its own). In this run's Standard test fight 1 stalled: 36 choirs healed 7.7 times its max health while
  the attackers dealt 8.0, and 63 % of its health was left after 35860 fight ticks. Once stage 3 comes, a 4-player group
  only just outdamages the choir, so a fight either ends before many choirs or stalls. The Finale test's first fight
  stalled with 36 choirs (100 % of its health left). Under Finale (health ×3.5, a choir every 480 ticks) the choir
  outheals the group. Solo each choir costs a fight about 400 fight ticks under Standard (1862, 2252, 2655 for 0, 1, 2
  choirs) and about 550 under Finale, and the fight ends.

Both are one cause: a heal that is a share of max health grows with the player count (health ×2.5 at 4 players under
Standard, ×3.5 under Finale, at the health per player of the time; ×1.6 and ×1.75 since 2026-12-04, "Group health"),
while a group's damage grows ×1.2 at most (the boss's 10-tick hurt immunity takes at most
2 full hits a second from any group, against a solo sword's 1 every 12 ticks). The spec now has a balance item for it
(amended after Task 21, `3f9ffcae`): the Seraph's choir follows the Colossus's crystal rule (all of them, never broken,
mend at most a quarter of its health; unbroken, a choir mends 67.5 % today), and self-heals given as a share of max
health (the choir, the Colossus's crystals, the Sentinel's self-repair) count the boss's health without the per-player
bonus. Plan Task 28 implements both, with the Colossus's crystals. 1.1.0 has the same choir (1.5 % per crystal a second,
cooldown 600) and its bench breaks the choir's crystals the same way, so the 1.1.0 baseline (Task 22) is likely to stall
there too.

### Finale against Standard

The spec says a Finale fight runs "about 25 % longer" (health ×1.25 at reference gear). That holds solo. At 4 players
the expected ratio is 1.40, because Finale also adds 60 % health per extra player instead of 50 %: 1.25 × 2.8 / 2.5.
(Since the user's decision of 2026-12-04 it is 25 % instead of 20 %: 1.25 × 1.75 / 1.6 = 1.37, "Group health".)
*Model* is what health and vanilla's armor formula alone give (the reference sword, the boss's armor and toughness from
the survey, its tier weakness; no staggers, no heals).

| Boss | Solo | Model, solo | 4 players | Model, 4 players |
|---|---|---|---|---|
| Frost Titan | 1.34 | 1.25 | 1.50 | 1.49 |
| Tide Titan | 1.29 | 1.25 | 1.49 | 1.48 |
| Storm Titan | 1.33 | 1.25 | 1.48 | 1.47 |
| Magma Titan | 1.31 | 1.25 | 1.56 | 1.50 |
| Sentinel Construct | 1.24 | 1.25 | 1.44 | 1.41 |
| Ender Colossus | – | 1.29 | – | 1.48 |
| Astral Seraph | 1.84 | 1.34 | – | 1.47 |
| Nebula Leviathan | 1.35 | 1.36 | 1.49 | 1.49 |
| Sun Herald | 1.38 | 1.37 | 1.40 | 1.40 |
| Void Sovereign | 1.25 | 1.25 | 1.40 | 1.40 |

Two effects make Finale longer than its health alone, both in the boss code as it is:
- **The boss's armor takes more of a smaller hit.** Above the 1024 attribute cap the damage scale divides every hit
  before the armor (`CelestialBoss.hurt`), and vanilla's armor formula takes a bigger share of a smaller hit, up to its
  80 % top. Finale's larger scale therefore costs a few per cent more of each hit: the Sun Herald and the Nebula
  Leviathan solo (over 1024 already), and at 4 players every boss whose Finale health is over 1024 with its armor below
  the top. Where the armor sits at the top under both presets (the Void Sovereign; the Herald at 4 players) the ratio is
  the health's, 1.25 or 1.40. The bench matches the model within 0.03 where nothing else is at work (the Magma Titan's
  1.56 at 4 players has its shell and cracks in it).
- **Fewer staggers.** A hit is a smaller share of a Finale boss's health, so poise breaks less often and fewer stagger
  windows (×1.25 damage) come: the Frost, Tide and Storm Titans stagger 3/3/3 times solo under Standard, 0/1/0 under
  Finale, and run ×1.29 to ×1.34 where the model says 1.25.

The bosses with random heals move with how many heals their fights met: the Sentinel Construct ×1.24 solo and ×1.44 at 4
players (its self-repair), the Astral Seraph ×1.84 solo (its choir: a longer stage 3 gets more of them, under Finale
every 480 ticks of cooldown instead of 600, and each costs a solo fight about 550 fight ticks there, 400 under
Standard; since the final review the choir keeps 600 under Finale, decision 25).

**Solo ratios outside 1.15 to 1.35** (the plan's band): Ender Colossus (no Finale solo median: did not finish), Astral
Seraph (1.837), Nebula Leviathan (1.351), Sun Herald (1.376). The Leviathan and the Herald are the armor effect above,
the Seraph its choir.

### The reference, set from these numbers (Task 21)

`BossReference.ROWS`: each typical hit is the survey's; each target length is the bench's own Standard solo median of
the seeded run above, rounded to the nearest 20 ticks, the plan's rule (a rerun may round the Herald's, the Void
Sovereign's or the Colossus's one step apart). The bench and the survey pin them (`BenchTests.check`: the Standard solo
median within 10 % of the target; `AttackSurvey.finish`: the typical hit within 0.5). A new typical hit moves the row's
reference defense, so the defense ratio of a player in other gear moves with it (the Void Sovereign's most: 12 to 19); a
reference-geared player still rates 1 (`BossReferenceTests.referenceRowsMatchTheRealItems`). A new target length moves
the boss's safety net: the minimum fight is 40 % of the target under Standard and 70 % under Finale, and *per window* is
what the boss may lose in any 100 ticks.

| Boss | Typical hit (estimate → survey) | Target ticks (estimate → bench) | Seeded median | Target | Standard minimum, per window | Finale minimum, per window |
|---|---|---|---|---|---|---|
| Frost Titan | 9 → 10 | 860 → 800 | 809 | 40 s | 320 (31.2 %) | 560 (17.9 %) |
| Tide Titan | 9 → 8 | 980 → 920 | 926 | 46 s | 368 (27.2 %) | 644 (15.5 %) |
| Storm Titan | 12 → 12 | 940 → 800 | 796 | 40 s | 320 (31.2 %) | 560 (17.9 %) |
| Magma Titan | 13 → 13 | 1800 → 1740 | 1732 | 87 s | 696 (14.4 %) | 1218 (8.2 %) |
| Sentinel Construct | 10 → 10 | 640 → 740 | 744 | 37 s | 296 (33.8 %) | 518 (19.3 %) |
| Ender Colossus | 12 → 10 | 3080 → 6880 | 6888 | 344 s | 2752 (3.6 %) | 4816 (2.1 %) |
| Astral Seraph | 12 → 12 | 1700 → 2260 | 2252 | 113 s | 904 (11.1 %) | 1582 (6.3 %) |
| Nebula Leviathan | 14 → 14 | 2420 → 2820 | 2811 | 141 s | 1128 (8.9 %) | 1974 (5.1 %) |
| Sun Herald | 14.5 → 15 | 3740 → 4800 | 4800 | 240 s | 1920 (5.2 %) | 3360 (3.0 %) |
| Void Sovereign | 12 → 19 | 8940 → 9200 | 9207 | 460 s | 3680 (2.7 %) | 6440 (1.6 %) |

Task 33 measured every row again after the balance pass ("After the balance pass"). The **Ender Colossus**'s target
here is provisional: it counts what the healing crystals mend (about 1.2 times its health in
a solo fight) and is more than twice the estimate, so its safety net is more than twice as tight (a minimum of 2752
ticks under Standard, 3.6 % per window) and binds at reference gear. Under Standard solo it held damage back in 49 of 49
fights (median 1.1 %, at most 2.2 % of its max health, 98 % of it in stagger windows, in the pinned run at this target:
the window lets 3.6 % through, and a reference player deals about 3.2 % in 100 ticks, 4 % while it is staggered); under
Finale see "Did not finish". Tasks 28 and 33 re-pin it.

The **Sentinel Construct**'s solo fights fall into two clusters: 666 to 679 ticks without a self-repair, 731 to 757 with
one. Both lie within ±10 % of its target (740).

**Watch item, the Magma Titan:** its solo fights (Standard) have a second cluster at 1810 to 1849 ticks, about 30 % of
the 75 fights Task 21 measured unseeded (the rest 1602 to 1784). The seeded median (1732) lies in the low one (2 fights
in the high one). A later task that changes the Magma Titan should look at which cluster its seeded median lands in: one
fight more or less in the high cluster moves the median 5 to 6 % (1810 to 1836 against 1732).

### Bench model

`test/BossBench.java` (Task 19). The same harness runs on 1.1.0 (Task 22); only `BenchCompat` differs.

- **Attackers:** survival test players in the boss's reference gear (`BossReference`), in a ring `bbWidth / 2 + 2`
  blocks round the boss (inside the distance at which its chase stops, `2.5 + bbWidth / 2`), attacker 0 between the
  boss and its spawn. They are made whole every tick (health, absorption, no effects); their max health stays a
  player's, so the gear score rates them as the reference (gear x1).
- **Hits:** full strength only, through the real damage path (`boss.hurt` with a player attack), at ideal uptime: only
  while the boss can be hurt, no walking, no dodging. Critical hits and sweeps are skipped.
- **Solo** is bound by the weapon: vanilla's shortest full-strength gap, 12 ticks at attack speed 1.6.
- **A group** is bound by the boss's hurt immunity: a full hit lands when its `invulnerableTime` is 10 or less, so one
  every 10 ticks (2 a second, the gear score's cap), the ready attackers taking turns.
- **Chores** a helper does 100 ticks after the thing appears: minions and the Void Sovereign's wraiths die, the Ender
  Colossus's healing crystals and the Astral Seraph's pillar and choir crystals break. The Colossus's guards are left
  alone.
- **Runs:** 5 fights per test, 49 for the Sentinel Construct, the Astral Seraph and the Ender Colossus. Their heals
  come at random, so their fights fall into clusters by how many came, and 49 fights make a sample representative
  enough that the median is the game's and steady for the ±20 % comparison with 1.1.0. The median fight length counts
  (min and max are logged). A 49-fight test takes one or two minutes.
- **Seeded** (Task 21), so a run fights (nearly) the same fights as the last:
  - each fight's seed is `Objects.hash(boss, preset, players, fight)` mixed by SplitMix64 (`BossBench.seed`; for
    neighbouring seeds vanilla's legacy random gives nearly the same first draws);
  - the boss's own random gets it (`Entity.getRandom()`: it picks the attacks and places what they place), and every
    other entity made in the level during the fight (adds, guards, wraiths, projectiles, the attackers, the effects'
    displays) gets one derived from it in the order they are made, at the end of its constructor
    (`EntityEvent.EntityConstructing`): guards, adds and projectiles draw on their own randoms;
  - every fight starts when the game time is a multiple of 40 (`BossBench.PHASE`): a pylon zaps every 40 ticks of the
    game clock, the Herald's sun fire and the Magma Titan's cracks burn every 20;
  - the sun stands still at noon (`BossBench.DAY_TIME`, set every tick): mobs that stroll at random weigh where they go
    by the light (`Monster.getWalkTargetValue`);
  - the seeding listener acts only while a bench fight runs, on the server thread: a fight is registered from its start
    to its clean-up (also when its test fails or times out), is skipped once it is over or its test is done, and is
    dropped when it has not stepped for 400 ticks (a test dropped without its listener); a bench batch holds one test,
    so no other test makes entities meanwhile.

  **How far it holds.** With the boss alone seeded, two runs of the ten Standard solo tests on the same server differed
  in every one of the Colossus's 49 fights, every Magma Titan fight and one Void Sovereign fight. Fully seeded:
  - **A rerun after the same tests** repeats nearly every fight to the tick: the Standard solo tests run again (Task
    21's review, twice) gave the Colossus's and the Seraph's 49 fights each the same; only the Sun Herald's and the
    Void Sovereign's moved, by up to 26 and 39 ticks.
  - **After other tests** (the pinned run against the matrix), the Standard solo fights of six bosses repeat to the tick
    (Frost, Tide, Storm and Magma Titans, Sentinel, Leviathan) and the Seraph's all but one (one choir more: 2252 to
    2668 ticks). The Sun Herald's, the Void Sovereign's and the Ender Colossus's vary by up to 26, 39 and 2869 ticks a
    fight (16 of the Colossus's 49 took another course in the pinned run), their medians by 0.55 % at most (the
    Colossus's: 6888, 6903 and, in the run before the noon hold, 6926).
  - **Other presets** vary too. Against the run before the noon hold: the Storm Titan at 4 players by up to 10 ticks (4
    of 5 Finale fights), the Nebula Leviathan's Finale at 4 players by 30, the Void Sovereign's Finale at 4 players by
    up to 60, and the Colossus's Relaxed at 4 players in 47 of 49 fights, by up to 3390 ticks.
  - What still varies was not found; candidates: the GameTest grid's random start (it orders hashed sets of block
    positions), identity-hash order, and what the test before left behind (the entities a fight makes were the same in
    both courses of a Colossus fight). So a target's rounding to 20 ticks can land one step apart on a rerun, harmless
    against the ±10 % pin and the ±20 % comparison. Unseeded, the Seraph's Standard solo median left ±10 % of its target
    in about one run in eleven (whenever 25 of its 49 fights had two choirs or more).
  - **Task 33** probed further: seeding the entities' UUIDs is not enough, and the order dependence is real ("After the
    balance pass", *Repeatability*). The numbers that count therefore come from one full run
    (`-PtestOnly='^bench_'`), whose test order is the same in every run.
- **Bias:** the same in both versions (the same vanilla immunity and attack timing, the same harness), except for heals
  over time that only 2.0 has: the Colossus's healing crystals and the Sentinel's self-repair. How much of them lands
  depends on the chores' 100-tick reaction, so they lengthen 2.0's fights against 1.1.0's. (The Seraph's choir heals
  in both.)
- **Left out:** critical hits (a real jump hit does ×1.5) and sweeps; walking, dodging and missed swings (the
  attackers hit whenever the boss can be hurt); ranged and magic damage. A real fight is longer by its downtime and
  shorter by its crits. The target lengths are bench ticks, so the safety net is set in the same model it is measured
  in.
- **Chores take 100 ticks whatever the group:** four players break the Seraph's choir crystals or the Colossus's
  healing crystals no sooner than one. A heal that is a share of max health therefore grows with the player count
  (health ×2.5 at 4 players), while the group's damage does not (×1.2, the boss's hurt immunity): see "Did not finish".
  (×2.5 was the +50 % per extra player of the time; since the user's decision of 2026-12-04 it is ×1.6 under Standard,
  "Group health" below, and the self-heals count health without the bonus since Task 28b.)

## 1.1.0 baseline

(Since the user's decision of 2026-12-04 the bench checks only the solo entries against 2.0's Standard fights; the
4-player entries stay for information, since 2.0's group health changed on purpose: "Group health" at the end.)

Measured by Task 22 at `56f46e07` (the 1.1.0 release commit on develop), in a temporary worktree detached there
(`C:\modwork\ca_feature\bench110`), removed afterwards; nothing of it was committed. `BossBench`, `BenchGear`,
`BenchTests` and `BossReference` went in unchanged (as of `d69eb670`); 1.1.0 compiled them as they are (its `Element`,
`Titans.ELEMENT`, `CoreTests.FLOOR`, `clearWeather` and `eq` are the same, and it finds GameTests and
`@EventBusSubscriber` classes by their annotations, as 2.0 does). Only `BenchCompat` is 1.1.0's own. The command, in the
worktree:

```
./gradlew runGameTestServer
```

1.1.0 has no `TestFilter`, so a run holds 1.1.0's own tests and the 20 Standard bench fights (10 bosses, 1 and 4
players). All of 1.1.0's own tests passed; the run's one failure is the Astral Seraph at 4 players ("Did not end",
below). A run takes about 3.5 minutes.

**The 1.1.0 `BenchCompat`:**
- no intro and no presets (Standard only); the boss can be hurt whenever it is not in a stage change
  (`inTransition()`; 1.1.0's `hurt` refuses hits then);
- its home is where it spawned (1.1.0 leashes a boss to its home only if it has one; 2.0 sets it on the first tick);
- a full armor set's bonuses through 1.1.0's package-private `ArmorSets.syncBonuses(p, set)`, called by reflection;
- the chores 2.0 does where 1.1.0 has the same thing, 100 ticks after it appears: the Seraph's choir crystals break,
  the Void Sovereign's wraiths and the Tide Titan's Drowned die. The Colossus's guards (plain Sentinel Constructs in
  1.1.0) are adds nobody kills, as in 2.0. 1.1.0 has no healing crystals, no shield drones and no Sentinel self-repair;
- nothing of B1: no staggers, no safety net, no gear scaling (their columns read 0 and x1);
- **leftover players removed.** 1.1.0's own tests leave their mock players on the server (its `CoreTests.cleanUp`
  says so), and every player within 64 blocks counts for a 1.1.0 boss's health. So before a test's fights, its
  `holdGround` removes every player still on the server (a bench batch holds one test, the attackers come after). A
  first run without this was discarded: leftovers counted in several fights (solo medians: the Seraph's 13601, the
  Leviathan's 7062, the Herald's 7972, the Sentinel's 952, the Magma Titan's 2447; without leftovers 2538 or 2681,
  2824, 4826, 627 and 1615). With it, a temporary log line per fight showed every boss counting exactly its 1 or 4
  attackers; leftovers stood on the server before two tests (1 before the Seraph's solo test, 20 before the Herald's
  4-player test, 2 of them near its arena).

**Columns.** *1.1.0 fight ticks*: the median fight length, in ticks the boss could be hurt (the stage changes left out),
from run A below. *Total ticks*: the median fight's, stage changes included (78 ticks in every 1.1.0 fight: its two
stage changes). *2.0 Standard (Task 21)*: the median of the seeded matrix above (`matrix6`). *Ratio*: 2.0 / 1.1.0.

| Boss | Players | 1.1.0 fight ticks | Total ticks | 2.0 Standard (Task 21) | Ratio 2.0 / 1.1.0 |
|---|---|---|---|---|---|
| Frost Titan | 1 | 861 | 939 | 809 | 0.94 |
| Frost Titan | 4 | 1683 | 1761 | 1663 | 0.99 |
| Tide Titan | 1 | 965 | 1043 | 926 | 0.96 |
| Tide Titan | 4 | 1933 | 2011 | 1913 | 0.99 |
| Storm Titan | 1 | 835 | 913 | 796 | 0.95 |
| Storm Titan | 4 | 1713 | 1791 | 1693 | 0.99 |
| Magma Titan | 1 | 1615 | 1693 | 1732 | 1.07 |
| Magma Titan | 4 | 3503 | 3581 | 4053 | 1.16 |
| Sentinel Construct | 1 | 627 | 705 | 744 | 1.19 |
| Sentinel Construct | 4 | 1233 | 1311 | 1541 | 1.25 |
| Ender Colossus | 1 | 3158 | 3236 | 6888 | 2.18 |
| Ender Colossus | 4 | 7543 | 7621 | did not finish | – |
| Astral Seraph | 1 | 2610 (mean of 2538 and 2681) | 2688 | 2252 | 0.86 |
| Astral Seraph | 4 | **did not end** | 36000 | did not finish | – |
| Nebula Leviathan | 1 | 2824 | 2902 | 2811 | 1.00 |
| Nebula Leviathan | 4 | 7133 | 7211 | 7103 | 1.00 |
| Sun Herald | 1 | 4826 | 4904 | 4800 | 0.99 |
| Sun Herald | 4 | 10233 | 10311 | 10193 | 1.00 |
| Void Sovereign | 1 | 9259 | 9337 | 9207 | 0.99 |
| Void Sovereign | 4 | 17833 | 17911 | 17713 | 0.99 |

`BossBench.BASELINE_110` holds the 19 fight-tick values (the Seraph at 4 players is left out). Nine 2.0 fights lie
within 1.2 % of 1.1.0's (the Frost, Tide and Storm Titans at 4 players, the Leviathan, the Herald and the Void
Sovereign); the Frost, Tide and Storm Titans' solo fights are 4 to 6 % shorter in 2.0 (they stagger 3 times each). The
heals 2.0 added lengthen its fights: the Ender Colossus's healing crystals, the Sentinel's self-repair. In 1.1.0 neither
of them heals (*healed* 0 in every Colossus and Sentinel fight; its 49 Sentinel fights are all 627 or all 1233 ticks long).

### Repeatability

Two runs of the whole 1.1.0 suite with the same code, one after the other (A and B, after the discarded first run).
*Same fights*: how many fights of the test had the same length in both:

| Boss | Players | Run A | Run B | Difference | Same fights |
|---|---|---|---|---|---|
| Frost, Tide, Storm and Magma Titans | 1, 4 | as the table | the same | 0 | 5 of 5 each |
| Sentinel Construct | 1, 4 | 627, 1233 | the same | 0 | 49 of 49 each |
| Ender Colossus | 1 | 3158 | 3157 | −1 (−0.03 %) | 34 of 49 |
| Ender Colossus | 4 | 7543 | 7523 | −20 (−0.27 %) | 20 of 49 |
| Astral Seraph | 1 | 2538 | 2681 | +143 (+5.63 %) | 34 of 49 |
| Astral Seraph | 4 | did not end | did not end | – | the same fight |
| Nebula Leviathan, Sun Herald | 1, 4 | as the table | the same | 0 | 5 of 5 each |
| Void Sovereign | 1, 4 | 9259, 17833 | the same | 0 | 3 of 5 each |

Every median but the Seraph's solo one moved by 0.27 % at most, so the table takes run A's. The **Astral Seraph's
solo** fights fall into clusters by how many choir crystals healed it before they broke (each 7.5 % of its health and
143 fight ticks): 2538 ticks for 5 crystals, 2681 for 6. Its median sits on the edge of the two (27 of the 49 fights
took 2538 ticks or less in run A, 23 in run B), so it moved by 5.6 %, more than 1 %: the baseline takes the mean of
the two, 2610.

### Did not end in 1.1.0

| Test | Fight ticks | Health left | Healed (shares of max health) |
|---|---|---|---|
| `bench_fight_astral_seraph_standard_4` | 35922 (fight 1 of 49; total 36000) | 0.9890 | 7.9123 |

The same fight in runs A and B (the discarded first run: health left 0.8964, healed 7.8197). Its choir, as in 2.0 (see
"Did not finish" above): 3 crystals heal 1.5 % of its max health a second each until broken, 22.5 % in the bench's 100
ticks, and a new choir can come every 600 ticks. At 4 players its health is ×2.5 (3000), a group's damage ×1.2. It has
no entry in `BASELINE_110`, so its 2.0 test fails on not finishing alone. 1.1.0's Ender Colossus has no healing
crystals, and every one of its fights ended.

### Outside ±20 % before the balance pass

`./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_[a-z_]+_standard_[14]:'` with the baseline in place
(Task 22, on `d69eb670`): 16 of the 20 Standard tests pass, 4 fail. The run's medians match the matrix above except
the Ender Colossus solo (6900), the Magma Titan at 4 players (4003) and the Sun Herald solo (4787).

Outside ±20 % of 1.1.0:

| Test | 2.0 median | 1.1.0 | Ratio |
|---|---|---|---|
| `bench_fight_ender_colossus_standard_1` | 6900 | 3158 | ×2.18 |
| `bench_fight_sentinel_construct_standard_4` | 1541 | 1233 | ×1.25 |

Did not finish in 2.0 (they fail on that; the Colossus at 4 players has a baseline, 7543, the Seraph at 4 players none):

| Test | Fight ticks | Health left | Healed |
|---|---|---|---|
| `bench_fight_ender_colossus_standard_4` | 35930 (fight 1 of 49) | 0.9788 | 4.7428 |
| `bench_fight_astral_seraph_standard_4` | 35860 (fight 1 of 49) | 0.6288 | 7.6570 |

Inside, but near the edge: the Sentinel Construct solo (×1.19, 744 against 627), the Magma Titan at 4 players (×1.14
in this run, ×1.16 in the matrix), the Astral Seraph solo (×0.86). Tasks 23 to 33 fix what fails here; after them
every Standard fight with a baseline lies inside ("After the balance pass", Task 33).

## Balance decisions

- **Attack pace under Relaxed lengthens the short gaps too** (Task 2, `BossTuning.pacedGap`). The spec only forbids a
  faster pace from shortening a gap below 20 ticks or shortening the 12/6-tick gaps of stages 2 and 3. A slower pace
  scales every gap, so under Relaxed (×1.25) the 12- and 6-tick gaps become 15 and 8. This is deliberate: "gaps ×1.25"
  holds for every gap, and stage 3 stays a little calmer on Relaxed. `TuningTests.pacedGapScalesTheGaps` pins it.

### Poise against the 8 % cap (Task 23)

`CelestialBoss.POISE_SHARE`: 0.06 → **0.09**. The spec (§4): a single capped hit must no longer stagger a boss on its
own; two capped hits within 3 s must, the shielded Astral Seraph's (×0.7) included.

- **Numbers read:** each boss's capped-hit share `c_b`, from the survey's summary above (what one player hit far above
  the 8 % cap takes from a fresh boss through its armor and its own cuts, as a share of its max health: Standard, one
  player, no gear scaling, no safety net, no ward). The pillar ward `w = AstralSeraph.PILLAR_WARD` = 0.7.
- **Rule** (plan Task 23):
  - `low = max c_b`: one capped hit must not exceed the share (the poise has to exceed it to stagger);
  - `high = min(min 2 c_b, 2 w c_seraph)`: two capped hits must exceed it, the shielded Seraph's too;
  - `P` = the largest multiple of 0.01 with `low <= P < high` and `P <= 0.10` (whole percents: the Codex and JEI print
    it).

*Real path*: the poise (`CelestialBoss.poise()`) after one and after two capped hits in one tick, read by
`BalanceTests.oneCappedHitNoLongerStaggers` (its `[Balance] poise` log lines).

| Boss | `c_b` (survey) | `2 c_b` | Real path: one capped hit | Real path: two capped hits |
|---|---|---|---|---|
| Frost Titan | 0.0645 | 0.1290 | 0.0645 | 0.1289 |
| Tide Titan | 0.0681 | 0.1362 | 0.0681 | 0.1362 |
| Storm Titan | **0.0723** | 0.1446 | 0.0723 | 0.1446 |
| Magma Titan | 0.0663 | 0.1326 | 0.0663 | 0.1326 |
| Sentinel Construct | 0.0507 | 0.1014 | 0.0507 | 0.1015 |
| Ender Colossus | 0.0672 | 0.1344 | 0.0672 | 0.1344 |
| Astral Seraph | 0.0685 | 0.1370 | 0.0685 | 0.1370 |
| Astral Seraph, shielded (× 0.7) | 0.0480 | 0.0959 | 0.0479 | 0.0959 (2 × 0.7 × one) |
| Nebula Leviathan | 0.0672 | 0.1344 | 0.0672 | 0.1344 |
| Sun Herald | 0.0620 | 0.1240 | 0.0620 | 0.1241 |
| Void Sovereign | 0.0456 | **0.0912** | 0.0456 | 0.0912 |

- **Computed:**
  - `low` = 0.0723 (the Storm Titan);
  - `min 2 c_b` = 2 × 0.0456 = 0.0912 (the Void Sovereign); `2 w c_seraph` = 2 × 0.7 × 0.0685 = 0.0959;
    `high` = min(0.0912, 0.0959) = 0.0912 (the Void Sovereign);
  - the multiples of 0.01 in [0.0723, 0.0912) are 0.08 and 0.09: **`P` = 0.09**. The rule did not fall back, so no
    boss needs three capped hits and `BalanceTests.THREE_HITS` stays empty.
- **The real damage path agrees** with the survey to four places for every boss: one capped hit stays at or under
  0.09, two go over it. `BalanceTests.oneCappedHitNoLongerStaggers` (batch `b1_balance_poise`) pins it: each boss at
  legacy tuning, two capped player hits (1e6) in one tick, `poise()` read after each, and the shielded Seraph as
  `2 × one × PILLAR_WARD`.
- **Margins:** one capped hit stays at least 0.0177 under the share (the Storm Titan). Two clear it by 0.0012 on the
  Void Sovereign, 0.0059 on the shielded Seraph, at least 0.0115 elsewhere. Anything that lowers the Void Sovereign's
  capped-hit share (more armor or toughness, or less max health: the armor formula takes a bigger share of a smaller
  hit) can make it a three-hit boss; `BalanceTests` fails then, and the rule is applied again.
- **Decided at Standard (health ×1), solo.** Less health lowers `c_b` wherever the boss's armor is not already at its
  floor (the armor formula takes a bigger share of a smaller hit). Estimated with vanilla's armor formula on each boss's
  base health, armor and toughness (at Standard it gives the survey's `c_b` for all ten):
  - Under Relaxed (health ×0.7) the solo Sentinel's `c_b` is 0.0442, so two capped hits give 0.0883, not over 0.09.
  - With the global `healthMultiplier` at 0.5 (Standard), two capped hits also fall short on the Magma Titan (0.0887),
    the Sentinel (0.0795), the Ender Colossus (0.0832) and the shielded Seraph (2 × 0.7 × 0.0565 = 0.0791).
  - Finale, more players and gear scaling only raise `c_b` (or keep it, where the armor is at its floor or the health
    attribute at 1024).
  - One capped hit never staggers at any health: the 8 % cap applies before the armor, so `c_b` ≤ 0.08.
  - The real impact is small: where two capped hits fall short, normal hits still add up; five normal hits at reference
    gear take 14 % from the Relaxed Sentinel.
- **What a real solo player deals in one poise window** (60 ticks): five full hits at the sword's 12-tick cadence, at
  reference gear, as shares of the boss's Standard solo health through its armor. A critical hit multiplies the
  attribute damage by 1.5; Sharpness is added after it. Estimates with the same formula.

  | Boss | Normal hit | Crit | 5 normal hits | Crits needed of 5 | Strength I, 5 hits |
  |---|---|---|---|---|---|
  | Frost Titan | 1.47 % | 2.20 % | 7.35 % | 3 | 10.0 % |
  | Tide Titan | 1.31 % | 1.95 % | 6.53 % | 4 | 8.9 % (Strength II 11.5 %) |
  | Storm Titan | 1.50 % | 2.25 % | 7.49 % | 3 | 9.9 % |
  | Magma Titan | 0.79 % | 1.23 % | 3.9 % | never (all crits 6.2 %) | below 6 % already before |
  | Sentinel Construct | 1.99 % | 3.02 % | 9.94 % | 0 | – |

  The bench's attackers never crit, so its "3 → 0 staggers" for the Frost and Storm Titans (below) holds for a player
  who never crits. More counts toward the poise in a real fight: a weapon of the boss's weak element, Celestial Oil, and
  a pet or a bow alongside (any attacker counts).
- **0.09, not 0.08.** 0.08 also fits the rule (0.0723 ≤ 0.08 < 0.0912), and with it one crit in five hits would
  stagger the Frost and Storm Titans. But at 0.08 a capped hit that ignores armor takes exactly 0.08, right on the
  threshold (the poise must exceed it). 0.09 keeps a margin, so the plan's "largest multiple" stands. Task 33 or the
  user may revisit it. **Confirmed by the user on 2026-12-04:** 0.09 stays, not 0.08, after being shown the trade-off
  (decision 27).
- **Unchanged:** what the safety net holds back still counts toward the poise (`CelestialBoss.hurt`), so staggers stay
  possible under Finale. The 3 s window, the 20 s lockout and the ultimate's stagger stay as they were.
- **Texts:** the Codex's exhaustion paragraph and the JEI line say 9 % ("9 %" in German) and the Codex adds that one hit
  alone is never enough (two hard hits in quick succession, or several quick ones). `GuideTests.bossFightsChapter`
  reads the share from the code.
- **Tests and shots:** every test and showcase step that staggered a boss with one hit of 7 to 9 % of its health (or
  a capped one) now tops the poise up right after it with `addPoise(POISE_SHARE)`, a new test hook that adds a share
  to the poise as health lost to an attacker would. The 22 stagger shots in `client/Showcase.java` do the same. The
  poise tests in `Bosses2Tests` hit with just over the share instead (0.095 in all); in `poiseOnlyFromAttackers` the
  damage without an attacker comes to 0.105, over the share, so it would stagger if it counted. `staggerLockout` makes
  its boss whole before each of its four bursts: four bursts of 9.5 % would cross the Frost Titan's first stage
  threshold (66 %), and the stage change would end the last stagger.

**What it does to the Standard bench** (for information; Task 33 re-pins the targets). The same command as "Outside ±20
% before the balance pass", `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_[a-z_]+_standard_[14]:'`,
run after the change. *Before* is Task 22's run of it (on `d69eb670`, the same fight code with the share at 0.06; its
medians are the matrix's but for the three that section names); *staggers* are the median fight's in both runs, read
from their `[Bench]` lines (ultimates count). *Ratio* is after / 1.1.0.

| Boss | Players | Before: fight ticks | Before: staggers | After: fight ticks | After: staggers | Ratio to 1.1.0 after |
|---|---|---|---|---|---|---|
| Frost Titan | 1 | 809 | 3 | 861 | 0 | 1.00 |
| Frost Titan | 4 | 1663 | 1 | 1663 | 1 | 0.99 |
| Tide Titan | 1 | 926 | 3 | 952 | 1 | 0.99 |
| Tide Titan | 4 | 1913 | 1 | 1913 | 1 | 0.99 |
| Storm Titan | 1 | 796 | 3 | 835 | 0 | 1.00 |
| Storm Titan | 4 | 1693 | 1 | 1693 | 1 | 0.99 |
| Magma Titan | 1 | 1732 | 1 | 1732 | 1 | 1.07 |
| Magma Titan | 4 | 4003 | 1 | 4003 | 1 | 1.14 |
| Sentinel Construct | 1 | 744 | 3 | 731 | 3 | 1.17 |
| Sentinel Construct | 4 | 1541 | 2 | 1541 | 2 | 1.25 |
| Ender Colossus | 1 | 6900 | 7 | 6903 | 6 | 2.19 |
| Ender Colossus | 4 | did not finish (35930) | 0 | did not finish (35930) | 0 | – |
| Astral Seraph | 1 | 2252 | 1 | 2252 | 1 | 0.86 |
| Astral Seraph | 4 | did not finish (35860) | 36 | did not finish (35860) | 37 | – |
| Nebula Leviathan | 1 | 2811 | 1 | 2811 | 1 | 1.00 |
| Nebula Leviathan | 4 | 7103 | 2 | 7103 | 2 | 1.00 |
| Sun Herald | 1 | 4787 | 2 | 4787 | 2 | 0.99 |
| Sun Herald | 4 | 10193 | 3 | 10183 | 4 | 1.00 |
| Void Sovereign | 1 | 9207 | 4 | 9207 | 4 | 0.99 |
| Void Sovereign | 4 | 17713 | 10 | 17693 | 11 | 0.99 |

- **The first three titans' solo fights lose their poise staggers** (Frost and Storm 3 → 0, Tide 3 → 1): a reference
  player's sword (a full hit every 12 ticks) no longer takes 9 % of their health within 3 s. They run 3 to 6 % longer
  and land on 1.1.0's length, which has no staggers (Frost 861 against 861, Storm 835 against 835, Tide 952 against
  965). Their targets still hold within 10 % (Frost +7.6 % of 800, Storm +4.4 % of 800, Tide +3.5 % of 920).
- **Everything else barely moves.** At 4 players a single hit was already too small a share to break the poise (the
  staggers there are the ultimates'). The Sentinel's solo median moves inside its self-repair cluster (744 → 731), the
  Colossus's by 3 ticks, the Herald's and the Void Sovereign's 4-player medians by 10 and 20 ticks.
- **Failing, the same 4 tests as before the change, for the same reasons** (none new, no target pin newly missed):
  - `bench_fight_sentinel_construct_standard_4`: ×1.25 (1541 against 1233), outside ±20 %: its self-repair;
  - `bench_fight_ender_colossus_standard_1`: ×2.19 (6903 against 3158), outside ±20 %: its healing crystals;
  - `bench_fight_ender_colossus_standard_4`: did not finish (its crystals);
  - `bench_fight_astral_seraph_standard_4`: did not finish (its choir).

### Magma Titan: one cap for all its damage over time (Task 24)

`MagmaTitan.BURN_CAP` = **6.5** (new), applied by `MagmaTitan.cappedBurn` to the burn clock's one summed hit per victim
per pulse (`burnTick`). Spec §4: "the stacking of damage over time (up to 11 a second): one cap for all its damage over
time together, with the value taken from the bench."

- **Numbers read:**
  - `m` = 13, the Magma Titan's typical hit (`BossReference`, the survey's median single hit since Task 21);
  - `BURN_EVERY` = 20: the clock pulses once a second;
  - the four burns on the clock, each once a pulse: a stream 4 (`STREAM_DAMAGE`), the heat 1 (`AURA_DAMAGE`, stage 3),
    a lava pool 5 (`POOL_DAMAGE`), a crack hazard 1 (`CRACK_FALLBACK_DAMAGE`, only where its magma was refused).
    All at once: 4 + 5 + 1 + 1 = 11 a second;
  - plus its magma's vanilla hot floor (`MagmaBlock.stepOn`: 1 a hit, about 2 a second through the hurt immunity) on
    the cracks, the stream ground and magma_fist's line. That came outside the clock and outside any cap, so the worst
    case was about 13 a second. The survey's own "Most DoT/s" for Magma is 5 (a pool alone) and its stage-3 ambient 1
    (the heat): it never stacks burns.
- **Rule R3:** everything a boss deals over time to one player together, at most `0.5 m` a second. Per pulse:
  `BURN_CAP = floorTo(0.5 m × BURN_EVERY / 20, 0.5)` = floorTo(0.5 × 13 × 20 / 20, 0.5) = floorTo(6.5, 0.5) = **6.5**,
  the plan's estimate.
- **Its magma burns on the clock now (the hot floor).** A review of Task 20 found the hot floor; without this change
  the cap would not hold for everything over time:
  - `titans/MagmaHotFloor` (its own class since the review; an `EntityInvulnerabilityCheckEvent` listener, as the
    armor sets refuse damage: a cancelled `LivingIncomingDamageEvent` leaves the damage on NeoForge 21.1's damage
    stack) refuses vanilla's `hot_floor` to any living creature whose block underfoot (`getOnPosLegacy`, the one
    `stepOn` is given) is one of a Magma Titan's magma edits, and keeps that step (the block and the game time; weak
    keys, server thread, nothing saved). The arena record decides (`ArenaEditData.standingTag` is `magma_cracks`,
    `magma_streams` or `magma_fist_cracks`), as the Storm Titan's `RodGuard` tells its rods. Natural magma, a
    player's, and magma that was there before the titan cracked the ground (never recorded) keep vanilla's hot floor.
  - `burnTick` adds `CRACK_FALLBACK_DAMAGE` (1, as a crack hazard) to the pulse of every enemy its magma burns
    (`MagmaTitan.burnedByItsMagma`, *this* titan's edits only: `ArenaEdits.standingTag`, new), once a pulse with a
    crack hazard. That is whoever stands on its magma at the pulse (on the ground, not sneaking), and, since the
    review, whoever stepped on it since the last pulse: the clock samples the pulse tick only, so a sprinter crossing a
    crack line (3 to 4 ticks) or a jumper touching down (1 to 2 ticks in 12) would nearly always have crossed free,
    where vanilla's `stepOn` hit them on each touch. A kept step counts when its game time is the last pulse's or
    later (a player's movement is handled after the level's tick, so a step on a pulse's own tick comes after that
    pulse's burn) and is used up once burned, so it never counts twice; once a pulse however many steps. The search
    covers the whole build height within the arena's reach of home (edits are bounded only horizontally). The floor
    is vanilla's hazard moved onto the clock, so vanilla's ways across stay (fixed after `b4b1d336`, which kept only
    the first three and let Fire Resistance through): not while sneaking (as `stepOn` asks; a sneaking step is never
    kept), and not when vanilla would refuse the creature a hot floor's hit (`MagmaHotFloor.vanillaRefuses`: its
    `isInvulnerableTo(hot_floor)`, asked with the titan's own refusal switched off, covers a fire-immune type, Frost
    Walker or any enchantment immune to `hot_floor`, a player's `doFireDamage` game rule and the Ascendant set's
    refusal of fire; Fire Resistance, which vanilla's `hurt` checks apart, is asked explicitly). The clock's other burns
    ignore all of these as before (`boss_hazard` is no fire damage: 2.0 folded the old fire into hits so that Fire
    Resistance no longer erases them), and so does a crack hazard (the titan's own hazard, not the floor): a player
    with Fire Resistance in a crack hazard still takes its 1.
  - **The magma shrine's rings stay vanilla.** The magma shrine's floor has 1-block magma rings at 4, 8, 12 and 16
    blocks from the altar (`tools/make_shrines.py`, `magma()`). They are structure blocks, never recorded, and a crack
    or a stream over them records nothing either (`ArenaEdits.set` returns at once where the block is already the one
    asked for), so a cell where a crack or a stream meets a ring stays natural magma: vanilla's hot floor, outside the
    cap, with vanilla's escapes. Decided by the coordinator: the spec's cap is on the titan's own damage over time,
    and the rings are the arena's, visible, avoidable and the same as in 1.1.0.
- **Value: 6.5 a pulse, so 6.5 a second**, on the burn before the boss's damage factor (the preset's damage and gear
  scaling multiply it, as every other hit of the boss): 4.55 under Relaxed (×0.7), 9.75 under Finale (×1.5).
- **The figures below hold at Standard without gear scaling.** The clock's burns are multiplied by the preset's damage
  and the gear factor; vanilla's hot floor never was (no attacker: no scaling). So under Finale its magma alone burns
  1.5 a second, times the gear factor, where vanilla's hot floor was about 2 at every preset; under Relaxed 0.7.

| A player stands in | Before (a second) | After (a second) |
|---|---|---|
| its magma alone | about 2 (vanilla hot floor) | 1 (0 with Fire Resistance, fire immunity, Frost Walker or sneaking, as before) |
| a pool alone | 5 | 5 |
| a stream and the heat | 5 | 5 |
| a stream, the heat and its magma (the stream ground) | 5 + about 2 | 6 |
| a stream, the heat and a pool | 10 | 6.5 |
| everything at once | 11 + about 2 | 6.5 |

- **What changes for a player:** the worst case drops from about 13 a second to 6.5 (at Standard; on a shrine ring
  cell 6.5 from the clock plus vanilla's about 2, as the rings are natural magma). Its magma alone burns 1 a second
  instead of about 2, also for whoever only crosses it between two pulses, and the hint "sneak across it" still holds
  (Frost Walker too). Fire Resistance (a potion, the Magma Titan armor's) and the Ascendant set still keep its magma
  from burning, as they kept vanilla's hot floor off; its other burns ignore them as before. Its magma does not burn
  during its scenes (a stage change, the death) or while the titan is unloaded: the clock runs outside scenes only.
  Single burns and pairs below the cap are as before.
- **Tests that pin it:**
  - `BalanceTests.magmaBurnsStayUnderOneCap` (`b1_pure`): the cap is the rule's value, computed from the row, and
    `cappedBurn` cuts all four burns at once to it and leaves a pool alone;
  - `MagmaTitanTests.itsMagmaBurnsOnTheClockNotAsAHotFloor` (`magma_hot_floor`): on its crack edit, vanilla's
    `stepOn` hurts nothing and `isInvulnerableTo(hot_floor)` is true; on natural magma `stepOn` takes 1 and the clock
    burns nothing; on its crack the clock burns 1 every pulse; a sneaking player, one with Frost Walker, one with Fire
    Resistance, one in the Ascendant set and one not on the ground take nothing (gear scaling off: the Ascendant set
    would raise the titan's damage);
  - `MagmaTitanTests.fireResistanceEscapesItsMagmaNotItsStream` (`magma_fire_escape`): on its crack in a stream, out of
    the heat, a player with Fire Resistance takes the stream's 4 alone on every pulse, a player without it 4 + 1;
  - `MagmaTitanTests.aStepBetweenPulsesBurnsOnTheNextPulseOnly` (`magma_steps`): vanilla's `stepOn` on its crack,
    5 ticks after a pulse for one player and on a pulse's own game time (after the level's tick) for another, both off
    the magma at the next pulse: each takes one crack burn on that pulse and nothing on the one after, the step used
    up; a sneaking player's `stepOn` keeps no step and it is not burned;
  - `MagmaTitanTests.eachTitansMagmaBurnsOnItsOwnClockMobsToo` (`magma_floor_owner`): a pig (physics, no goals) on
    titan A's stream ground (`magma_streams`) has its own steps refused the hot floor and takes A's crack burn alone; a
    player on titan B's crack is refused the hot floor and burned by B, never by A;
  - `MagmaTitanTests.everyBurnAtOnceStaysUnderTheCap` (`magma_burn_cap`): a player on its crack, in a stream, in the
    heat and in a pool takes 6.5 a pulse in the pool (11 cut), 6 before and after it, none over the cap, one hit a pulse;
  - every burn-clock expectation in `MagmaTitanTests` (12) is now `scaled(MagmaTitan.cappedBurn(...))`; only the
    pool's pulses in `burnsShareOneClock` reach the cap (10 → 6.5).
  - Each new test was checked to fail without its part: without the cap, without the refusal, without the clock's burn
    on its magma, and without each way across (sneaking, Frost Walker, on the ground; Fire Resistance; the Ascendant
    set, with only the enchantment check of `b4b1d336`; the titan's refusal left on while asking). The fire-immune type
    and the game rule are read from the 21.1.219 sources (`Entity.isInvulnerableTo`, `Player.isInvulnerableTo`), not
    tested: a game rule is global to the test server. Review round: the step test fails without the step burn, with a
    strict window (a step on a pulse's own tick is lost), and without using the step up; the owner test fails when the
    titan burns any Magma Titan's magma. The full-height search is not tested (it needs edits more than 33 blocks above
    or below home).
- **What it does to the bench** (for information; Task 33 re-pins the targets). Run before and after the change on
  the same code base (`b8f9c14c` and this change):
  `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_magma_titan_standard_[14]:|^bench_survey_magma_titan:'`.

  | Measured | Before | After |
  |---|---|---|
  | Standard, 1 player: median fight ticks (min–max of 5) | 1719 (1641–1732) | 1719 (1641–1732) |
  | Standard, 4 players: median fight ticks (min–max of 5) | 4053 (4003–4073) | 4053 (4003–4073) |
  | Survey: Most DoT/s after an attack | 5 (lava_pool) | 5 (lava_pool) |
  | Survey: stage-3 ambient DoT/s | 1 (the heat) | 1 |
  | Survey: typical hit, capped-hit share | 13, 0.0663 | 13, 0.0663 |

  Every `[Bench]` line is the same, and every `[Survey]` line but cataclysm's `last` (the survey is not seeded). The
  cap cuts only stacked burns, which neither the bench nor the survey stacks, and a fight's length does not depend on
  what the victim takes. The solo median sits in the low cluster of the watch item above (no fight at 1810 to 1849;
  this subset run's median is 1719, the full matrix's 1732).

### Magma Titan: molten rain and lava pool (Task 25)

`MagmaTitan.GLOB_DAMAGE`: 7 → **6.5**; new `MagmaTitan.RAIN_HITS` = **5** (one rain hits a creature at most that
often); `RAIN_VOLLEYS` stays 7; `POOL_DAMAGE` stays **5**. Spec §4: "the molten rain (49 to a player standing still);
the lava pool (25)".

- **Numbers read:**
  - `m` = 13, the Magma Titan's typical hit (`BossReference`);
  - the rain: `RAIN_VOLLEYS` × `GLOB_DAMAGE` = 7 × 7 = 49 to a player who stands still; the survey's row (Task 21)
    reads the same: largest hit 7, total 49, worst run 49 (a creature is hit once a volley, however many globs it
    stands in, so overlapping globs never hit twice);
  - a lava pool: `POOL_PULSES` × `POOL_DAMAGE` = 5 × 5 = 25; the survey: largest hit 5, total 25.
- **Rules:**
  - R1, single hits: every single hit in `[ceilTo(0.5 m, 0.5), floorTo(2 m, 0.5)]` = [6.5, 26];
  - R2, one attack's total to a player who stands still (neither is an ultimate): at most `2.5 m` = 32.5.
- **The plan's rule broke R1.** It set `GLOB_DAMAGE` := `min(7, floorTo(2.5 m / RAIN_VOLLEYS, 0.5))` =
  floorTo(32.5 / 7, 0.5) = 4.5, under R1's floor of 6.5. A glob is a single hit: the survey's typical hit is the median
  of the attacks' largest hits, the rain's glob among them, and Task 31 counts the Herald's `RAIN_DAMAGE` under R1 the
  same way.
- **Why not fewer volleys.** Five volleys of 6.5 would also fit both rules, but `RAIN_VOLLEYS` sets the attack's length
  (its active window is `(RAIN_VOLLEYS − 1) × RAIN_EVERY + RAIN_FALL + 2` = 102 ticks; with 5 volleys 74) and the
  beats `exportTimings` hands the animation (`attack.molten_rain`: `volleys`, `rain_end`), which the P3-C animation
  round tuned to the clip.
- **Decision (coordinator's amendment): R1 sets the glob, a per-cast budget keeps R2.**
  - `GLOB_DAMAGE` := `max(ceilTo(0.5 m, 0.5), min(7, floorTo(2.5 m / RAIN_VOLLEYS, 0.5)))` = max(6.5, 4.5) = **6.5**;
  - `RAIN_HITS` := `floor(2.5 m / GLOB_DAMAGE)` = floor(32.5 / 6.5) = **5** (computed with an epsilon, so 5.0 does not
    round down to 4);
  - one molten rain lands on each creature at most `RAIN_HITS` times: `MagmaTitan.rainVolley` counts the hits that
    landed (`strikeHazard` true) per creature (by UUID) over all the volleys of one cast, in a count made new at the
    cast's start (`onStart`, `MagmaTitan.RainCount`); a glob still falling from an earlier cast counts against its own
    cast;
  - **no warning circle that cannot hurt** (review round): a player gets no more aimed globs once the hits that landed
    on it and its own aimed globs still falling come to `RAIN_HITS`. The falling ones count because a glob falls 16 ticks
    (`RAIN_FALL`) and the volleys come 14 apart (`RAIN_EVERY`): the sixth volley is aimed 2 ticks before the fifth
    lands, so counting the landed hits alone would still drop a sixth circle at a standing player's feet that could not
    hurt them (measured: 6 circles). A player who dodges one of their falling globs is aimed at again once the dodged
    glob has landed (with four hits in, from the volley after next): a glob counts as falling until it lands, hit or
    miss;
  - a glob that lands on a creature at the budget anyway (a stray, or another player's glob it stands in) passes over
    it entirely: no damage and nothing else of `strike`. `hurt` is never called (the titan's `strike` clears one of its
    burns' damage cooldown for a designed hit and uses up the burn's mark; a creature passed over keeps both, as if it
    stood outside the glob);
  - **the area denial** is unchanged for anyone under their budget. A player at it gets no more aimed globs, and the
    strays pass over them for the rest of the cast. Every volley still falls (its strays, and a glob at every player
    under their budget), so the attack's length and its animation are unchanged;
  - with a larger `m` the R1 floor can reach `floorTo(2.5 m / RAIN_VOLLEYS, 0.5)`; then `RAIN_HITS` ≥ `RAIN_VOLLEYS`
    and the budget never binds (a creature is hit at most once a volley).
  - R2 check: `min(RAIN_VOLLEYS, RAIN_HITS)` × `GLOB_DAMAGE` = 5 × 6.5 = 32.5 ≤ 32.5.
- **The lava pool is unchanged:** 5 × 5 = 25 ≤ 32.5. Its pulses are damage over time (R3, under `BURN_CAP` since Task
  24), not R1 single hits, so R1's floor does not apply to them.
- **The typical hit stays 13:** the median of the attacks' largest hits (4, 5, 6.5, 13, 13, 14, 14, 15, 16) is still
  13; the glob was under the median before.
- **What changes for a player:** standing still in one rain they lose 32.5 instead of 49 (at Standard; × 1.5 under
  Finale: 48.75; × 0.7 under Relaxed: 22.75), from the first five volleys; the sixth and seventh volleys aim no glob
  at them (their strays still fall round them, and pass over them). A player who moves and is caught by fewer globs
  takes 6.5 a glob instead of 7, and is aimed at until five have landed. The count is per creature, so each player of
  a group (and a pet in a glob) has their own five. A player who dies and respawns during the same rain keeps their
  count (same UUID), which can only spare them.
- **Tests that pin it:**
  - `BalanceTests.magmaRainAndPoolStayInTheirBudget` (`b1_pure`), replacing the plan's test: `GLOB_DAMAGE` within the
    R1 band and the rule's value, `RAIN_HITS` the rule's value, `min(RAIN_VOLLEYS, RAIN_HITS) × GLOB_DAMAGE` and
    `POOL_PULSES × POOL_DAMAGE` each within `2.5 m`;
  - `MagmaTitanTests.moltenRainHitsEachPlayerAtMostItsBudget` (`magma_rain_budget`, a batch of its own): a titan in
    stage 2 (phase 1, the rain forced: no heat round it) casts a full rain on two players who stand still 2 blocks
    either side of it. A stray lands at least `RAIN_STRAY_MIN` (3) from there, so every circle within 0.81 of their
    feet (`RAIN_AIM_SPREAD`, 0.8, and a margin) is their own aimed glob. The test asserts that margin before anything
    else, so lowering `RAIN_STRAY_MIN` fails it at once rather than now and then. Each player:
    - takes exactly `RAIN_HITS` hits of `scaled(GLOB_DAMAGE)`, a volley apart from the first volley's landing, and none
      after;
    - sees exactly `RAIN_HITS` aimed circles at their feet, a volley apart, then none.

    Cast again right after, the rain does the same again (a new count). In that second rain a third player, half a
    block from the second and creative until then, turns survival once the second has been hit five times; the third's
    aimed glob lands over both, and the second takes no hit and `hurt` never runs on it. Vanilla's `Player.hurt` zeroes
    `noActionTime` right after the invulnerability checks and nothing counts it up for a player, so a value set after
    the second's last hit must survive. This pins "passed over means nothing happens" more widely than a burn mark or a damage
    cooldown would: every effect of `strike` needs `hurt`;
  - `MagmaTitanTests.moltenRainEveryVolleyLands` (`magma_rain_volleys`) now expects `min(RAIN_VOLLEYS, RAIN_HITS)` = 5
    full hits, a volley apart (was 7);
  - `MagmaTitanTests.moltenRainAimsAgainOnceADodgedGlobLands` (`magma_rain_dodge`, a batch of its own): one player
    stands still until four globs have hit. By then the fifth volley has been aimed at them, and they step out of its
    circle before it lands. Then:
    - the sixth volley aims no glob at them (four hits and that glob still falling);
    - the dodged glob lands, a miss, and the seventh volley aims at them again;
    - five aimed circles a volley apart, then one two volleys later; five hits, the last three volleys after the fourth.

    Both spots lie 1.4 from where the titan stood, where no stray reaches (`RAIN_STRAY_MIN` − `GLOB_RADIUS` = 1.5), so
    no stray can use up the budget or show a circle at their feet. The margins and the timing it needs (a glob lands
    between the next two volleys) are asserted first.
  - Checked to fail without its part:

    | Taken out | Fails with |
    |---|---|
    | the budget (first round) | both rain tests: 7 hits |
    | the count per creature (one count shared by all) | the two-player test: 2 hits for one of them |
    | the new count at the cast's start | the second cast hits nobody |
    | the aim check (review) | 7 aimed circles at a player's feet |
    | the falling globs in the aim check (landed hits alone) | 6 aimed circles |
    | the pass-over (a glob lands on a player at the budget) | the second player: 6 hits in the second rain |
    | "nothing at all" (`strikeHazard(e, 0)` for a player at the budget instead of nothing) | `noActionTime` 0, not the probe |
    | a landed glob no longer falling, hit or miss (`falling` lowered only for players it hit) | the dodge test: 5 aimed circles, not 6 |
    | the margins (`RAIN_STRAY_MIN` lowered to 2) | both tests at their first assertion, naming the margin |
- **Texts:** no Codex or lang text gives the rain's numbers (only the hint "Molten rain! Keep moving."), so nothing to
  regenerate. The showcase's rain shots aim at an armor stand; only a player hit five times in one cast sees a
  difference.
- **What it does to the survey and the bench** (for information; Task 33 re-pins the targets). Run before (on
  `df01a965`) and after the change:
  `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_survey_magma_titan:|^bench_fight_magma_titan_standard_[14]:'`.

  | Measured | Before | After (first round) | After (review round) |
  |---|---|---|---|
  | Survey, molten_rain: largest hit, total standing, worst run | 7, 49, 49 | 6.5, 32.5, 32.5 | 6.5, 32.5, 32.5 |
  | Survey, molten_rain: most in 20 ticks, hits, last hit (ticks after the start) | 14, 7, 117 | 13, 5, 89 | 13, 5, 89 |
  | Survey, lava_pool: largest hit, total standing | 5, 25 | 5, 25 | 5, 25 |
  | Survey: typical hit, capped-hit share | 13, 0.0663 | 13, 0.0663 | 13, 0.0663 |
  | Standard, 1 player: median fight ticks (min–max of 5) | 1719 (1641–1732) | 1719 (1641–1732) | 1706 (1628–1823) |
  | Standard, 4 players: median fight ticks (min–max of 5) | 4053 (4003–4073) | 4053 (4003–4073) | 3923 (3733–4303) |
  | Ratio to 1.1.0 (1615 solo, 3503 at 4 players) | 1.06, 1.16 | 1.06, 1.16 | 1.06, 1.12 |

  After the first round every `[Bench]` line was the same: a fight's length does not depend on what the victim takes.
  After the review round the bench fights are re-sampled, not changed by the rain's damage. A glob no longer aimed
  leaves out its random draws (its spot, and its lava bomb's slant and seed), so every later random choice of the
  titan's differs (its attacks, its aims), as notes since Task 21 warn for any change to the order of draws. The
  bench's victim stands in the rain and reaches its budget, so the seeded fights draw differently from the first volley
  that no longer aims at it. Two of the five solo fights now fall in the second cluster noted above (1823, inside
  1810 to 1849), and the medians move 13 and 130 ticks, both inside ±20 % of 1.1.0. Every other `[Survey]` line is
  the same in all three runs but cataclysm's, which varies from run to run (the survey is not seeded; see its row).

### Tide Titan: the tsunami's jump (Task 26)

`TideTitan.TSUNAMI_JUMP`: 0.8 → **0.4**. The crest's whole pass over a creature now decides, where before its first
tick did. New `TideTitan.TSUNAMI_SETTLE` = **1** (a roll step after the front has arrived); new `Fx2Hits.waveOver` and
`Fx2Hits.wavePassed`. Spec §4: "the tsunami must be as escapable by jumping as by swimming up".

- **Why jumping was harder.** Swimming up clears whenever the swimmer is off the floor and rising or surfaced, so holding
  the swim key always works. A jump cleared only while the feet were `TSUNAMI_JUMP` (0.8) over the ground, 6 of the 12
  ticks of a held jump, and a creature was struck on the first tick the crest was over it without clearing.
- **Numbers read:**
  - vanilla's held jump (up 0.42, gravity 0.08, drag 0.98, a new jump on landing), feet heights per tick: 0.420,
    0.753, 1.001, 1.166, 1.249, 1.252, 1.177, 1.024, 0.797, 0.495, 0.121, landing (`BalanceTests.jumpArc`);
  - **the crest's pass, measured** on the real tsunami (`pre` = `tsunamiFx.age()` = 36, wave length 46.2 in 84 ticks,
    zone 26.4 long): the roll steps on which `waveHits` holds for a standing player, at 22,747 points of the zone
    (0.05 along by 0.5 across), logged from inside `tsunami()` by a probe (not committed) in each tsunami of the tests
    run (before: 2; after: 9, those of `-PtestOnly='^b1_balance_tide|tsunami|tideultimate'`), the same in every run aimed along
    an axis. It is one unbroken run of steps everywhere.

    | Pass (steps) | Before (no settle step) | After (`TSUNAMI_SETTLE` 1) |
    |---|---|---|
    | 2 | 172 points: ahead 26.25 to 26.40 (the zone's last 0.2 blocks), all across, steps 47–48 | none |
    | 3 | 731: ahead 0 to 0.25 (steps 0–2) and 25.65 to 26.2 | 387: ahead 0 to 0.25 and 26.25 to 26.4 (steps 47–49) |
    | 4 | 16,039 (typical) | 16,469 (typical) |
    | 5 | 5,805 (max) | 5,891 (max) |

    With an aim that is not along an axis, a point exactly on the zone's side edge (±10.5) can lie a rounding error
    outside the wave's lanes, so the wave never sweeps it (a pass of 0, hit by neither the old code nor the new). Leaving
    those out, the minimum is 3 in every run.
- **Rule (plan):** `TSUNAMI_JUMP` := the largest value in steps of 0.1 from 0.8 down (not below 0.3) at which a held
  jump clears in every window of `pass` consecutive ticks, `pass` = 3, the measured minimum. The arc's clearing ticks
  and the phases (of 12) a held jump is caught at:

  | `TSUNAMI_JUMP` | Clearing ticks | Caught, pass 2 | pass 3 | pass 4 | pass 5 |
  |---|---|---|---|---|---|
  | 0.8 | 6 (1.001 to 1.024) | 5 | 4 | 3 | 2 |
  | 0.7, 0.6, 0.5 | 8 (from 0.753, down to 0.797) | 3 | 2 | 1 | 0 |
  | **0.4** | 10 (all but 0.121 and the landing) | 1 | **0** | 0 | 0 |

  So **0.4**. `BalanceTests.tsunamiCanBeJumpedAtAnyPhase` computes it from the real `clearsTheWave`; at 0.5 it reports
  phases [9, 10]. Below 0.3 nothing changes before 0.121, so no threshold helps a pass of 2.
- **Under water** the value is also how far over the floor a swimmer's feet clear (0.8 → 0.4). Off the floor and
  surfaced or rising still clears as before; standing or wading on the floor never does.
- **The deferral (coordinator's amendment).** The plan's code spared a creature only after a clearing tick: the first
  tick the crest was over it low still struck it. At 0.4 that caught a held jump at 2 of 12 phases, the ones whose first
  tick of the pass falls on the 0.121 tick or the landing, whatever the pass length, while the plan's test assumed any
  clearing tick in the pass spares. Now the whole pass decides (`TideTitan.crestPass`):
  - **the crest is over a creature** when the wave's sweep lies over it, whatever its height (`Fx2Hits.waveOver`: the
    lane and the along window of `waveHits`; `waveHits` is that and the crest's height, so it is unchanged for every
    caller: the tidal wave, the tsunami, the Magma Titan's crack surge, the Fx2 and Magma tests);
  - **a tick in the sweep on which the wave does not reach it clears:** `clearsTheWave` (a jump, or swimming up), or
    standing above the crest (or far below its ground). It is spared for the rest of that tsunami (a per-run set);
  - **in the sweep and reached, it is under the crest.** The pass ends without a clearing tick once the front has gone
    `WAVE_SWEEP_DEPTH` past it (`Fx2Hits.wavePassed`), or on the roll's last step: then it is struck, on that tick,
    and from there the retries (`owed`, `RETRY_TICKS`) work as before, past the roll's last step too (review, below);
  - knocked ahead of the front, it is not struck then: when the sweep comes back its pass goes on. Out of the zone
    sideways it is not struck either, and if it was away from the zone on the step before its pass ends, it got out
    from under the crest and is not struck later;
  - unchanged: each creature is hit at most once; a creature reached and owed a retry is not spared by a later jump.

  The hit now lands when the front has rolled 0.9 to 1.45 past the creature (it landed up to 0.9 before it): as many
  ticks later as the pass is long, 4 or 5 in most of the zone.
- **The settle step (coordinator's decision).** The roll ended on the tick the front reached the zone's end, so the
  zone's last 0.2 blocks had a pass of 2 steps: a held jump was caught there at 1 of 12 phases. `TSUNAMI_SETTLE` = 1
  more roll step, the fewest that make every pass at least 3. The front stays at the zone's end (`waveFront` clamps), so
  those points get steps 47 to 49. The step runs through `later()`, which runs a call past the attack's normal end:
  the attack's windup, active and recovery (16, 49, 14), `tools/art/timings/tide_titan.json` and the zone's warning
  (48 ticks, timed to the front) are unchanged. The step lands in the attack's RECOVERY (the roll's last ACTIVE step
  already runs there, at the end of its tick), a tick after the zone's warning ends, while the wave is still drawn there
  and breaking. Its break has only begun (1/20 of `WAVE_BREAK`), the reach takes the higher crest of the step's start
  (unbroken) and end, and a player on the ground is within `WAVE_HIT_MARGIN` of any crest, so the break cannot spare
  one: the far-end test strikes the player on the ground there exactly once.
- **The sides (coordinator's decision).** The wave tapers in its outer blocks. Its crest's drawn top, per side offset
  over every step of the pass: 6 to 7 near the path, 4.5 to 5.3 at ±7, 1.03 to 1.34 at ±8.5, 0.44 to 0.57 at ±9,
  0.13 to 0.16 at ±9.5, 0 at ±10.5. There a held jump stands above the crest on most ticks and is under it only on its
  low ones. Were "over" the crest reaching it (`waveHits`) rather than the sweep (`waveOver`), its high ticks would
  count for nothing and it would be struck at the end of most passes; over the sweep they clear (by `clearsTheWave` as
  well). Above the crest also counts as clearing it for a creature that is not jumping: one standing on a block over
  the low crest is not under it, and is spared.
- **What changes for a player:** holding jump through the wave always clears it, as holding swim does; a single jump
  clears if the feet are 0.4 up on any tick of the crest's pass (a jump is that high for 10 ticks); standing on the
  ground, or wading, is hit once (12, ultimate) as before, 3 to 5 ticks later. At the wave's low sides a jumper is
  spared.
- **Tests that pin it:**
  - `BalanceTests.tsunamiCanBeJumpedAtAnyPhase` (`b1_balance_tide`): the plan's pure test, `pass` = 3;
  - `BalanceTests.tsunamiSparesAHeldJumpAtEveryPhase` (`b1_balance_tide_wave`, a batch of its own): one real tsunami
    over 12 players 8.1 blocks ahead (a pass of 4), moved every tick through the held jump at phases 0 to 11, side by
    side 1.2 apart either side of a player on the ground on the path (x 1.3 to 15.7; 1.2, not 1.25, so the player on the
    ground stands on the path's line and the aim runs due north); and 12 more jumpers and one on the ground at one spot
    9.5 to the side, where the crest is 0.15 high. Every jumper is spared; each player on the ground is hit exactly
    once (review:) and two more on the ground take no hit:
    - one standing on a block 9.5 to the other side (feet 1 over the wave's ground, above the crest, not clearing it);
    - one 10 to the side who steps out of the zone sideways (to 11) on roll steps 16 to 20, while the crest is over it
      (it is under the crest from step 14), and back once the front has passed: it got out from under the crest;
  - `BalanceTests.tsunamiSettlesOverTheZonesEnd` (`b1_balance_tide_end`, a batch of its own): the same row 26.3 ahead,
    in the zone's last 0.2 blocks, on stone put down past the floor (chunks forced, both undone after it and in
    `@AfterBatch`; review: the area held as the test's ground, `FailedTestCleanup.holdGround`). Every jumper is spared;
    the player on the ground is hit exactly once (on the settle step). A second player on the ground there takes a
    stronger hit 2 steps before its pass ends, so the wave's hit is swallowed: it lands once on a retry after the roll's
    last step (roll step 57);
  - `TideTitanTests.tsunamiOutlivesItsTarget` (`tide_tsunami_persists`, review): the tsunami's target, a pig 3 blocks
    ahead, is killed 2 ticks after the impact; the attack runs on, and a player on the ground 8 blocks ahead is hit
    once;
  - `Fx2Tests.waveOverIsWaveHitsWithoutTheHeight` (`fx2`, review): on 12 random waves (some with gap lanes), every
    `waveHits` lies under a `waveOver`, the two agree on the front's ground, and once `wavePassed` at t no sweep from
    t on is over the position;
  - `TideTitanTests.immuneVictimTakesTheTsunamiLater` (`tide_tsunami_immune`): the stronger hit moves from 11 to 16
    ticks after the impact. The player 8 blocks ahead is under the crest from step 13 to 17 and now reached on step 18
    (it was step 13), so the stronger hit still comes 2 ticks before the wave's and the retry ends 12 ticks after it, as
    before. No other tsunami test needed a change: `tsunamiRuns`, `tsunamiOnlyAJumpClears`,
    `surfacedSwimmerClearsTheTsunami` and `tsunamiHitsOnlyInsideItsZone` (its player 0.3 short of the end, now reached on
    the settle step) pass as they were.
  - Checked to fail without its part:

    | Taken out | Fails with |
    |---|---|
    | the deferral (the plan's first-tick decision, settle step kept) | mid-zone: path phases 10 and 11 and five phases at the tapered side caught; far end: two phases caught |
    | the settle step (`TSUNAMI_SETTLE` 0) | far end: one phase caught |
    | "over" read as `waveHits`, not `waveOver` (above the crest neither clears nor ends the pass) | mid-zone: five phases at the tapered side caught |
    | above the crest as clearing (the `!waveHits \|\|` clause dropped: only `clearsTheWave` clears; review) | mid-zone: the player on a block at the tapered side hit once |
    | getting out from under the crest (the rule for a creature away from the zone on the step before; review) | mid-zone: the player who stepped out sideways hit once |
    | the retries past the roll's end (the roll stops at its last step; review) | far end: the player whose hit was swallowed takes none |
    | `.persists()` on the tsunami (review) | `tsunamiOutlivesItsTarget`: the tsunami ends with its target |
    | `TSUNAMI_JUMP` 0.5 | the pure test: phases [9, 10]; mid-zone: one phase; far end: two phases |
- **Retries past the roll's end (review).** With the deferral a creature is struck later in the roll, so the zone's
  last 2.5 blocks or so lost most of their `RETRY_TICKS` (at 26.3 ahead, struck on the roll's last step, all of them).
  `RETRY_TICKS` retry steps now follow the roll's last step, for creatures owed a hit only (`crestPass` runs only up to
  the last step); the steps end 59 ticks after the impact, inside the attack's recovery (63). The splash and its sound
  stay on the roll's steps. Like any `later()`, the settle step and the retries are dropped once the attack ends early
  (`endedEarly`), also by a stagger in its recovery, where they run.
- **The tsunami persists (review).** It was not `.persists()`, so its target dying (in a group, the first death) ended
  the run and dropped every hit still to come, and with the deferral also those of creatures partway through their
  pass. LANE-GUIDE rule 20 names it among the channelled area moves that must persist ("a whirlpool or tsunami"): it is
  aimed in `onStart` (`aimFrom`, `aimDir`, `aimZone`), its `onTick` only holds the facing it captured and `onImpact`
  hits through its zone, so neither needs the live target. `.persists()` changes nothing else: the attack's windows,
  its timings file and the AI's choice of attacks are the same; a lost target only no longer ends it (the boss then
  turns toward no one, as for the Storm Titan's tempest). The whirlpool, which rule 20 names too, is still not
  `.persists()` (outside this task; since Task 35's follow-up it is, `TideTitanTests.whirlpoolOutlivesItsTarget`).
- **The survey** (`-Pbench -PtestOnly='^bench_survey_tide_titan:'`): the tsunami's row is unchanged (largest hit 12,
  total 12, worst run 12, most in 20 ticks 12, landed 5/5); its hit lands 5 ticks later (`last` 22 → 27 ticks after the
  start). The fight bench is not re-run: its victim stands still and takes the same single hit, later, and nothing of
  the tsunami draws a random number.

### Sun Herald: single hits in a tighter range (Task 27)

- **The band (R1).** The herald's typical hit `m` is 15 (`BossReference`, Task 21), so a single hit lies in
  `[ceilTo(7.5, 0.5), floorTo(30, 0.5)]` = [7.5, 30]. (The plan's estimate 14.5 gave [7.5, 29]; the reference's 15
  gives 30.) The pin `heraldSingleHitsInTheirBand` computes the band from `BossReference` and checks every single hit.
- **Single hits checked** (every damage site of `SunHerald.java`: `strike`, `strikeHazard`, `strikeOnce`; no direct
  `hurt` besides the sun fire's burn):

  | Constant | Site | Value | In band |
  |---|---|---|---|
  | `FLARE_DAMAGE` | solar_flare pulses, `strike` | 7 → **7.5** | below: raised to the low end |
  | `SUNBURST_DAMAGE` | sunburst, `strikeOnce` | 23 | yes |
  | `CORONA_DAMAGE` | corona_ring, `strikeHazard` | 14.5 | yes |
  | `DAWN_DAMAGE` | dawn_blade sweeps, `strikeOnce` (`damage` of `strikeOnce`'s `strike(e, damage, hazard)` comes from here, from the sunburst, the spear volley, the nova and the landing) | {11, 11, 15} | yes (all three; the plan's list missed it) |
  | `SKY_DAMAGE` | skyward_spears, `strike` | 10 | yes |
  | `ECLIPSE_DAMAGE` | eclipse strikes, `strikeHazard` | 15 | yes |
  | `SPEAR_DAMAGE` | sunspear_volley, `strikeOnce` | 14 | yes |
  | `NOVA_DAMAGE` | supernova, `strikeOnce(..., hazard)` | 38 → **30** | above: lowered to the high end |
  | `RAIN_DAMAGE` | heliacal_rise's globs, `strikeHazard` | 9 | yes |
  | `LAND_DAMAGE` | heliacal_rise's landing, `strikeOnce` | 16 | yes |

  `SUN_FIRE_DAMAGE` (2 a pulse, `burn`) is damage over time (R3) and stays out.
- **Survey** (`-Pbench -PtestOnly='^bench_survey_sun_herald:'`), before and after. "Largest hit" of every row was
  inside [7.5, 30] after the change; no measured hit combines a constant with a burn (the heliacal_rise's 65 total is
  the sum of its hits and its sun fire's 2 a second; its largest single hit is the landing's 16).

  | Attack | Largest hit before | after | Total before | after | Most in 20 ticks before | after |
  |---|---|---|---|---|---|---|
  | solar_flare | 7 | 7.5 | 21 | 22.5 | 14 | 15 |
  | supernova | 38 | 30 | 38 | 30 | 38 | 30 |

  Every other row is unchanged. The summary's "most in 20 ticks" for the herald drops from 38 to 30 (the eclipse's 30
  and the nova's 30).
- **Bench** (`^bench_fight_sun_herald_standard_[14]:`, Standard, one fight median of five), before and after:

  | Players | Before | After | Range before | Range after |
  |---|---|---|---|---|
  | 1 | 4787 | 4800 | 4761–4800 | 4761–4826 |
  | 4 | 10193 | 10193 | 10173–10213 | 10173–10213 |

  The 1-player difference is the herald's known run-to-run variance (a 26-tick spread); a victim takes more or less
  from the herald, never changes how fast it dies. Task 33 re-pins.
- **Player-facing text.** The Codex and lang sources name neither value (a grep for the nova and flare in `guide/` and
  `datagen/` finds only attack names and hints), so no text changed and `runData` was not needed.

### Ender Colossus: the healing crystals (Task 28)

- **The rule.** All crystals, never broken, mend at most a quarter of the Colossus's health over their life:
  `PILLAR_COUNT × CRYSTAL_HEAL × (CRYSTAL_LIFE / CRYSTAL_HEAL_EVERY) <= 0.25`. `CRYSTAL_HEAL` is the largest multiple of
  0.0005 that holds: 3 × 0.0025 × 30 = 0.225 (0.003 would give 0.27). 0.01 → **0.0025** (was 0.9 of its health).
  Pinned by `colossusCrystalsHealAtMostAQuarter`.
- **The cooldown.** `healing_crystals` `.cooldown(500)` → **`.cooldown(CRYSTAL_LIFE)`** (600), with
  `BossAttack.cooldownNeverShortened()`. What it changes now:
  - `CelestialBoss.finishAttack` stores `BossAttack.cooldownAt(attackPace)`: `pacedGap`, but never below the attack's own
    cooldown. A faster pace (Finale 0.8 would give 480, a boss section's lower pace less) does not shorten it; a slower
    pace still lengthens it (Relaxed 1.25 → 750), as spec §1 promises.
  - The gap counts from the moment the **last crystal is gone**, broken or expired (`EnderColossus.crystalsGone`, called
    from `crystalTick`): the attack's cooldown becomes at least `cooldownAt(pace)` from then. The attack's end is only
    18 ticks after the rise, so without this rule unbroken crystals (gone at rise + 600) were renewed 34 ticks after they
    shattered (the `when(crystals.isEmpty())` gate alone only stops overlap). Now: broken at rise + 100 → the next cast
    at rise + 700 or later (its crystals rise 16 ticks after, at 716 or later); ignored → they mend their 0.225 once
    and the next cast comes at rise + 1200 or later.
  - Not saved: attack cooldowns are not written to NBT (for every attack, as before this task), so a reload while no
    crystal stands forgets the gap and the next set may come sooner. Crystals standing at the unload are restored and
    still start the gap as they go. Only the boss gains (one earlier heal, after a reload); accepted.
  - Pins: `colossusCrystalsHealAtMostAQuarter` (the flag, `cooldownAt` of 0.5, 0.8, 1.0, 1.25, 2.0 and every preset at least
    `CRYSTAL_LIFE`, Relaxed exactly 750), `cooldownFloorHoldsAtAnyPace` (`finishAttack` at 0.5 keeps 600, a normal attack
    is paced, 1.25 gives 750), `brokenCrystalsStartTheGap` and `expiredCrystalsStartTheGap` (mutation-checked: without
    `crystalsGone` they see 496 and 1 ticks).
- **Tests that read the old heal.** `healingCrystalsRuns` and `arenaChangesOffFallsBack` expected more than 2 % mended in
  30 ticks; they now expect more than half a heal pulse (`0.5 × PILLAR_COUNT × CRYSTAL_HEAL`). `crystalsMendUntilBroken`
  read the constant for its expected heal; its tolerance now reads it too (half a pulse, so it pins exactly two pulses).
  Showcase: no number.
- **Bench** (`^bench_fight_ender_colossus_standard_1:`, Standard, 1 player, 49 fights, about 1 minute each run):

  | | Median | Min | Max |
  |---|---|---|---|
  | Before (`83c3d3c4`) | 6899 | 5009 | 9237 |
  | After | 3485 | 3351 | 3621 |

  1.1.0 had 3158 (after: +10 %). The spread shrinks because the crystals no longer decide the fight. Task 33 re-pins
  (target length 6880 in `BossReference` is now 49 % off the measure).
- **Player-facing text.** The Codex and lang sources name no crystal heal number (only the hints "Break the crystals
  before they heal it!"), so no text changed and `runData` was not needed.
- **Bench after the "from gone" rule** (`^bench_fight_ender_colossus_`, 49 fights each, 6 minutes for all six; every
  fight finished, also the 4-player ones that did not finish before: with the crystals at a quarter the Colossus can be
  killed. Task 28b still changes its heal base, Task 33 re-pins):

  | Preset | Players | Median | Min | Max |
  |---|---|---|---|---|
  | relaxed | 1 | 2330 | 2239 | 2352 |
  | standard | 1 | 3475 | 3351 | 3601 |
  | finale | 1 | 5740 | 5552 | 6083 |
  | relaxed | 4 | 4123 | 3973 | 4133 |
  | standard | 4 | 9633 | 9063 | 9943 |
  | finale | 4 | 16783 | 15573 | 18023 |

  Standard, 1 player: 3485 before the rule (first commit), 3475 after; 6899 on `83c3d3c4`. Against 1.1.0: Standard
  1 player ×1.10 (3475 / 3158), Standard 4 players **×1.28** (9633 / 7543), outside ±20 %: at 4 players the heal is
  still a share of the ×2.5 max health until Task 28b's `healBase()`. Input for Tasks 28b and 33.

### Self-heals without the per-player bonus; the Seraph's choir (Task 28b)

- **The rule (spec §4, amendment `3f9ffcae`).** A heal given as a share of max health counts the boss's health without
  the per-player bonus: `CelestialBoss.healBase()` = max health / `(1 + perPlayer × (players − 1))`, with the players
  its last scaling update counted (`scaledPlayers`, set in `updateScaling`, at least 1). The gear multiplier and the
  preset's health stay in it. The player factor at 4 players: 2.5 under Standard (perPlayer 0.5), 2.8 under Finale
  (0.6), 2.05 under Relaxed (0.35); with one player `healBase()` is the max health. The pure
  `CelestialBoss.healBase(max, players, perPlayer)` is pinned by `selfHealsCountHealthWithoutThePerPlayerBonus` (2500
  at 4 players and +50 % heals as 1000; no player counts as one).
- **The three heals** read `healBase()`:
  - the Astral Seraph's choir (`passiveTick`): `healBase() × CHOIR_HEAL` per standing crystal a second;
  - the Ender Colossus's crystals (`crystalTick`): `healBase() × CRYSTAL_HEAL × live` every 20 ticks (the rest of
    Task 28 unchanged);
  - the Sentinel Construct's self-repair: `healBase() × REPAIR_SHARE / activeTicks` a tick. Its `when` (below 90 % of
    max health) stays on max health; the damage that breaks it counts the same health as the repair (the counterplay
    rule below).

  A new boss self-heal given as a share of max health uses `healBase()` too (its javadoc says so). It is in attribute
  health points, as `heal` and `getMaxHealth()` are: above the 1024 cap the hurt divisor (`damageScale`) shrinks every
  hit by the same factor, so a share of the attribute is the same share of the effective health.

  `grep -rn "heal(getMaxHealth()\|heal(this.getMaxHealth()" src/main/java/com/celestialascent --include=*.java | grep -v /test/`
  finds nothing. The only other `heal(` in the mod's code is the Void weapons' lifesteal (`WeaponAbilities`: a player
  heals a share of the damage dealt), not a boss's self-heal, so out of scope. No boss heals through `setHealth`.
- **When the count is set.** `scaledPlayers` is not saved: a new or reloaded boss has 1 until its first scaling update.
  That update runs at the start of its first AI step (`customServerAiStep` while `!scaledOnce`), before `passiveTick`
  and its attacks. The Colossus's crystal upkeep runs in its `tick` after `super.tick()`, so it comes after the update
  too. No heal sees the 1 while the AI runs, so nothing had to move; the javadoc of `healBase()` says so. A boss with
  NoAI does not scale on its own (only `rescaleNow`/`retune`); in the mod's code only the showcase and tests set NoAI
  (operators can too); a reloaded NoAI Colossus's crystals count 1 player until it is rescaled.
- **The Seraph's choir (the Colossus's crystal rule).** All its crystals, never broken, mend at most a quarter of its
  health: `CHOIR_CRYSTALS × CHOIR_HEAL × (CHOIR_TICKS / 20) <= 0.25`. `CHOIR_HEAL` is the largest multiple of 0.0005
  that holds: 3 × 0.0055 × 15 = 0.2475 (0.006 would give 0.27). 0.015 → **0.0055** (an unbroken choir mended 0.675).
  Pinned by `seraphChoirHealsAtMostAQuarter`.
- **The choir's cooldown stays paced** (no floor as in Task 28): its `when` already holds a new choir back while
  crystals or wells stand, and its paced cooldown of 600 stays at least `CHOIR_TICKS` (300) down to pace 0.5
  (`pacedGap(600, 0.5)` = 300; the presets' fastest pace is 0.8). Changed after the final review (decision 25): the
  choir and the self-repair have the floor too, since their cooldowns limit how often they heal.
- **The repair's counterplay (coordinator's decision, Task 28b review).** The damage that breaks self_repair off counts
  the same health as the repair: `SentinelConstruct.repairBreakShare()` = `REPAIR_BREAK × healBase() / max health`,
  compared with `repairTaken()` (a share of max health lost since the repair began, what it healed meanwhile counted
  back, so the heal itself never moves it). On max health the break had the asymmetry the spec fixes for heals: at 4
  players a group had to deal 2.5 times the solo damage within the channel (2.8 times under Finale), while its damage
  grows only about ×1.2. Now: solo 0.15 of max health as before; at 4 players 0.06 under Standard (0.15 / 2.5), 0.0536
  under Finale (/ 2.8), 0.0732 under Relaxed (/ 2.05), each 15 % of its health without the per-player bonus.
  (Since decision 27 the health per extra player is +20 %, +25 % and +15 %, so at 4 players the break is 0.15 / 1.6 =
  0.094 under Standard, 0.15 / 1.75 = 0.086 under Finale and 0.15 / 1.45 = 0.103 under Relaxed: all above the 8 %
  per-hit cap, as solo's 0.15 already was, so it always takes more than one hit; the 4-player break test
  `repairBreaksAtItsHealthWithoutThePerPlayerBonus` deals it in hits under the cap.)
- **Tests.**
  - `BalanceTests.seraphChoirHealsWithoutThePerPlayerBonus` (batch `b1_balance_heal`, its own, because its players
    count): a Seraph with 4 players round it, legacy tuning with perPlayer 0.5. The scaling counts 4 (effective health
    3000 = 1200 × 2.5; the attribute sits at its 1024 cap) and `healBase()` is max health / 2.5. Then two seconds of
    three choir crystals heal `2 × 3 × CHOIR_HEAL × healBase()` (13.52) within 1. Checked to fail: with the choir's heal
    on `getMaxHealth()` it reports "33.79, expected 13.52"; with `CHOIR_HEAL` 0.015 the pure test reports "mends
    0.675". Since Task 33 the Seraph's base is 1550 and the test reads `baseMaxHealth()`, so it follows: effective
    health 3875 = 1550 × 2.5, the attribute still at its 1024 cap, so `healBase()` (409.6) and both numbers stay.
  - 4-player pins for the other two sites and the break (review), each in a batch of its own with three extra survival
    players, `rescaleNow()`, and `healBase() / max health` checked against `1 / (1 + perPlayer × 3)` at the tuning in use
    (the default config: 0.4):
    - `EnderColossusTests.crystalsMendWithoutThePerPlayerBonus` (`colossus_crystals_4p`): two seconds of three crystals
      mend `2 × 3 × CRYSTAL_HEAL × healBase() / max` (0.006 of max health) within half a pulse. With the crystals' heal
      on `getMaxHealth()` it reports "mended in 2 s: 0.014999986 of its max health (about 0.006 ...)";
    - `SentinelConstructTests.selfRepairHealsWithoutThePerPlayerBonus` (`sentinel_repair_4p`): the undisturbed repair
      heals `REPAIR_SHARE × healBase() / max` (0.04) within 0.01. With the repair's heal on `getMaxHealth()` it reports
      "it healed 0.100000024 of its max health, expected 0.040000003";
    - `SentinelConstructTests.repairBreaksAtItsHealthWithoutThePerPlayerBonus` (`sentinel_repair_break_4p`): with the
      poise locked out, damage half a point under `repairBreakShare()` (0.06) leaves the repair going, a point more breaks
      it off and it staggers. With the break compared with `REPAIR_BREAK` again it reports "half a point over its break
      (0.06 of its max health; REPAIR_BREAK 0.15 of its max health would not be reached): the repair is broken off".
  - `AstralSeraphTests.choirHealsUntilBrokenThenBursts` and `EnderColossusTests.crystalsMendUntilBroken` read
    `healBase()` for their expected heal (one player: the same number).
  - `SentinelConstructTests.selfRepairRuns` moved from `sentinel_attacks` to a batch of its own (`sentinel_repair`) and
    expects `REPAIR_SHARE × healBase() / max health`. In the shared batch the other tests' players count for the
    Construct's health and leave while it mends: the flat 0.1 failed there ("healed 0.0319"), and a scaling update
    during the channel could change the count. `repairBreaksAndStaggers` (14 % goes on, 15 % breaks) moved from
    `sentinel_mechanics` to `sentinel_repair_break` for the same reason, and checks that one player's break is
    `REPAIR_BREAK`.
- **Bench** (`-Pbench -PtestOnly='^bench_fight_astral_seraph_|^bench_fight_ender_colossus_standard_4:|^bench_fight_sentinel_construct_standard_[14]:'`,
  49 fights each, 4 minutes). Before is a run on `5a39f949`. It matches the earlier runs: the Seraph's six as Task 21
  measured them, the Sentinel's as Task 23 did (731, 1541), and the Colossus at 4 players 10 ticks off Task 28's 9633.
  *Healed* is the median fight's, as a share of max health.

  | Boss | Preset | Players | Before (min–max) | Healed | After (min–max) | Healed | 1.1.0 | After / 1.1.0 |
  |---|---|---|---|---|---|---|---|---|
  | Astral Seraph | relaxed | 1 | 1485 (1225–1485) | 0.2250 | 1303 (1225–1303) | 0.0825 | | |
  | Astral Seraph | standard | 1 | 2252 (1862–2668) | 0.2250 | 1992 (1862–2135) | 0.0825 | 2610 | 0.76 |
  | Astral Seraph | finale | 1 | 4137 (2499–7972) | 0.6750 | 2876 (2499–3071) | 0.1650 | | |
  | Astral Seraph | relaxed | 4 | 3303 (2293–3303) | 0.4500 | 2373 (2293–2373) | 0.0402 | | |
  | Astral Seraph | standard | 4 | **did not finish** (fight 1: 35860, hpLeft 0.6288, healed 7.6570) | | 4793 (4663–4933) | 0.0660 | did not end | – |
  | Astral Seraph | finale | 4 | **did not finish** (fight 1: 35860, hpLeft 1.0000, healed 5.4449) | | 7403 (7043–7583) | 0.1179 | | |
  | Sentinel Construct | standard | 1 | 731 (666–757) | 0.1000 | 731 (666–757) | 0.1000 | 627 | 1.17 |
  | Sentinel Construct | standard | 4 | 1541 (1419–1593) | 0.1000 | 1471 (1354–1490) | 0.0400 | 1233 | 1.19 |
  | Ender Colossus | standard | 4 | 9643 (9083–10193) | 0.3000 | 8093 (7963–8223) | 0.0900 | 7543 | 1.07 |

  - **Every Seraph fight ends now**, the 4-player ones under Standard and Finale too. A choir the bench breaks after 100
    ticks mends 0.0825 of its max health solo (3 × 0.0055 × 5 s), 0.033 at 4 players under Standard and 0.029 under
    Finale. Its solo Finale / Standard ratio drops from 1.84 to 1.44 (2876 / 1992).
  - **Fails:** `bench_fight_astral_seraph_standard_1`: 1992 against its target 2260 (−11.9 %, outside the ±10 % pin)
    and ×0.76 against 1.1.0's 2610 (outside ±20 %; ×0.86 before). The plan foresaw that this pin may fail and leaves
    the re-pin to Task 33. 1.1.0's choir still mends 1.5 % per crystal a second, which likely makes its solo fight
    longer than 2.0's now (not measured here). Task 33 has to settle the ±20 % for the Seraph.
  - **The Sentinel at 4 players** ×1.25 → **×1.19** against 1.1.0: inside ±20 %, near the edge. Solo it is unchanged
    (one player: `healBase()` is the max health).
  - **The Colossus at Standard, 4 players** ×1.28 → **×1.07** against 1.1.0.
- **Bench after the counterplay rule** (`-Pbench -PtestOnly='^bench_fight_sentinel_construct_standard_[14]:'`, 49
  fights each; the 4-player test runs first):

  | Players | `bb707ac3` (heal only) | Healed | After the break rule | Healed | 1.1.0 | After / 1.1.0 |
  |---|---|---|---|---|---|---|
  | 1 | 731 (666–757) | 0.1000 | 744 (666–770) | 0.1000 | 627 | 1.19 |
  | 4 | 1471 (1354–1490) | 0.0400 | **1439** (1334–1525) | 0.0320 | 1233 | **1.17** |

  At 4 players the group now breaks some repairs off (the median fight mended 0.032 of its max health, the full
  repair 0.04). The solo change is not the rule's: run alone, the solo test gives 744 on `bb707ac3` too, with the same
  fights. Its first fights (1, 3 and 4) differ by whether a repair comes, and that depends on the test run before it in
  the same server (after `bb707ac3`'s 4-player test 731, after the new one or alone 744). Both medians lie in its
  repair cluster and within ±10 % of its target 740. Task 33 re-pins.

### Ender Colossus: no levitation chain (Task 29)

- **Rule.** A creature a Colossus bullet lifted is not lifted again until it has been down `LEVITATION_REST` = 24 ticks
  (`2 × BULLET_GAP`) after the lift ends, that is until `BULLET_LEVITATION + LEVITATION_REST` = 54 ticks after the lift
  (`EnderColossus.liftsAgain`). The bullet still hurts and still starts the 12-tick gap; only the levitation is held back.
- **Which attacks.** Every bullet of the Colossus goes through `bulletHit`, and two attacks fire them: `rift_storm`
  (the chain this fixes) and `shulker_barrage`. The rest holds for both.
- **State.** A `lifted` map keyed by UUID, not saved. A respawned player keeps their rest, which can only spare them;
  a restart forgets it.
- **No bench number.** Test players' effects do not tick, so the survey cannot time a levitation. The rule bounds the
  chain by construction: the longest lift is 30 ticks, and a 160-tick storm lifts a player at most three times (at 0,
  54 and 108 ticks).
- **Pins.** `colossusLiftsAgainOnlyAfterARest` (the rule) and `colossusBulletsDoNotChainLevitation` (real bullets: the
  second, 12 ticks later, hurts but does not lift; one after the rest lifts again). The second bullet really hurts at
  `t0 + BULLET_GAP` (the test checks it). Without the `liftsAgain` guard the real-bullet test fails on "but lifts no more".
- **No lock from other sources.** `inversion` (40 ticks, amplifier 1) and `gravity_well` (10 ticks) levitate too and can
  run inside the 160-tick storm. A bullet never lifts a creature that is already levitating, from any source: such a hit
  adds nothing (the other effect keeps its duration and amplifier), still hurts, and counts as a lift for the rest
  (`liftedAt` is set to now). Otherwise a bullet could extend or replace their lift. Pin:
  `colossusBulletsNeverExtendALevitation`.
- **Bound, exactly.** "At most three lifts (at 0, 54, 108 ticks)" counts from the first lift of the storm. A bullet still
  in flight when the storm ends can add one lift after it.

### Ender Colossus: the stage-3 crowd (Task 30)

- **Rule.** Its guards and its Riftlings together stay at or under `EnderColossus.ADD_CAP` = 6 (the framework's 4 minions
  plus 2). The guards keep coming (they are the 1.x stage change, never cut); the Riftlings fill only what is left.
  With five guards at most one Riftling is called.
- **How.** `EnderColossus.summonMinions(n)` (n = how many *more*; the framework adds up to `min(n, MAX_MINIONS - alive)`)
  now passes `min(n, max(0, ADD_CAP - guards - alive Riftlings))`. Guards count alive ones plus `guardsPending`: the
  stage change calls its Riftlings in `beginPhase` right after `onPhaseChange`, but its guards step out 10, 20, 30 ticks
  later, so the guards still on their way count against the cap. The only path that calls Riftlings is the stage change
  (`beginPhase` to `summonMinions`); nothing spawns them directly.
- **Bench** (Standard, 4 players, 49 fights, `bench_fight_ender_colossus_standard_4`, all finished):

  | | Most adds | Fight ticks (median) | Min-max |
  |---|---|---|---|
  | HEAD before (`04fe2ba1`) | 8 | 8173 | 7983-8333 |
  | With the cap | 6 | 8103 | 7863-8323 |

  The earlier matrix (Medians above) shows 4 for this row because those fights did not finish (they never reached
  stage 3). Task 33 re-runs it.
- **Leftovers are dismissed (strict cap).** Stage 2 leaves up to two guards and two Riftlings alive, and stage 3 adds
  three guards: seven. The guards are never cut, so when a guard steps out and guards plus Riftlings alive stand over
  `ADD_CAP`, `dismissSurplusRiftlings` sends Riftlings back until it fits. **The youngest goes first** (lowest
  `tickCount`): it is the one least invested in the fight (the older one has been fighting and targeting longer, and
  the Riftlings a player already damaged are usually the older ones). It leaves by `discard()` (no drops, no XP), with a
  small rift (`EmpireFx.riftSheet`) and the Colossus's rift sound where it stood. At no moment are more than 6 adds alive.
- **After a reload** `tickCount` is not saved, so "youngest" falls back to the list order. Harmless: the cap still holds.
  Guards count only within `GUARD_REACH` (64), a guard's own leash and death range, so a far guard holds no slot.
- **Bench after the dismissal** (same 49 fights): most adds 6, median 8103, min-max 7963-8223.
- **Pins.** `colossusCrowdStaysUnderItsCap` (direct `summonMinions` with four guards: at most two) and
  `colossusStageChangeCrowdStaysUnderItsCap` (the real stage change with two old guards: never more than 6 alive at any
  of 18 checks). Without the cap both fail (made 4; 4 guards + 3 Riftlings).
  `colossusDismissesTheYoungestRiftlingForAGuardOverTheCap` (two old guards and two Riftlings of different age, then stage 3:
  never over 6 at 48 checks, five guards, the older Riftling stays). Without the dismissal it fails on "5 guards + 2
  Riftlings".
  `stageChangesBringPillarsGuardsAndRiftlings` now expects one Riftling at stage 3 (no new one; one of stage 2's went).

### Void Sovereign: the throne band and the Unmaking (Task 31)

`VoidSovereign.THRONE_DAMAGE` and `HOLE_DAMAGE` stay **8**, `HOLE_EVERY` **12**; new `DOT_GATE` = **20** (review round:
its damage over time hurts a victim at most once a second, the throne band and the black hole's core together).
`UNMAKING_DAMAGE` stays **22** and `UNMAKING_BLINKS` **4**; new `UNMAKING_PLAYER_BUDGET` = **66.5** and
`UNMAKING_HITS` = **3** (one Unmaking hurts a creature at most that often, and aims no blink at one it has hurt that
often). Spec §4: "the throne band (8 every 20 ticks); the Unmaking (up to 88 to
one player)".

- **Numbers read:**
  - `m` = 19, the Void Sovereign's typical hit (`BossReference` since Task 21; the plan's estimate was 12);
  - the band: `THRONE_DAMAGE` 8 every `THRONE_PULSE` (20) ticks to whoever stands where the floor is gone, from the
    outermost ring's crumbling until the last ring is back (500 ticks: 40 to 540 after the throne's impact). The survey
    cannot see it (`far_band`), so it is set from its constants;
  - the Unmaking: four blinks 18 ticks apart (`UNMAKING_EVERY`), a blast of 22 each, every blink aimed at the next
    creature in reach in turn, its target first. With one player all four circles come to them: 4 × 22 = 88. The
    survey's row (Task 21) reads the same: largest hit 22, total 88, worst run 88.
- **Rules:**
  - R1, single hits: `[ceilTo(0.5 m, 0.5), floorTo(2 m, 0.5)]` = [9.5, 38];
  - R2 for an ultimate, one attack's total to a player who stands still: at most `3.5 m` = 66.5;
  - R3, damage over time: everything the boss deals over time to one player together, at most `0.5 m` = 9.5 a second.
- **The throne band stays 8.** First round, the plan's rule: `THRONE_DAMAGE` := `min(8, floorTo(0.5 m × THRONE_PULSE /
  20, 0.5))` = min(8, 9.5) = **8** (with the plan's estimate of 12 it would have been 6). Since the review round the
  rule covers a pulse of any of its damage over time, with room left for Wither (below): `min(8, floorTo(0.5 m − 1,
  0.5))` = min(8, 8.5) = **8**.
- **The damage over time stacking check, first round (before the gate)** (all at Standard before the damage factor;
  the band and the black hole are the boss's hits and scale with it, Wither keeps vanilla's strength). Its sources that
  can reach one player together:

  | Source | When | Damage |
  |---|---|---|
  | the throne band (`strikeHazard`) | stage 3, 500 ticks of each throne | 8 every 20 ticks |
  | Wither II (void_meteors 80 ticks, void_cleave 100 ticks); Wither I (shadow_step, 60 ticks) | after those hits | 1 every 20 ticks (Wither I every 40; one effect at a time) |
  | black_hole's core (`strikeHazard`; PHASE3's hazard table calls it damage over time) | its 60 active ticks | 8 every 12 ticks (`HOLE_EVERY`): 5 pulses, 40 |
  | Darkness (abyssal_rend, the Void Wraiths, the stage-3 aura) | | none |

  None of them bypasses vanilla's 10-tick hurt immunity (`boss_hazard` is tagged only `bypasses_shield` and
  `no_knockback`): a hit within 10 ticks of the last full one lands only for what it has above that one. Worked through
  with vanilla's rule for every phase of the three clocks against each other:

  | A player stands in | Most in 20 ticks | Most in the black hole's 60 ticks |
  |---|---|---|
  | the band | 8 | 24 |
  | the band, withered | 9 | 27 |
  | the black hole's core | 16 | 40 |
  | the band and the core | 16 | 40 (48)¹ |
  | the band and the core, withered | 23 | 48 |

  ¹ The rows take the band as pulsing all along. Its first pulse comes 20 ticks after the outermost ring crumbles (at
  I + 60, I the throne's impact), so a hole whose first pulse lands just after the crumbling (I + 41 or 42) has two of
  its pulses in before the band's first, and the band's later pulses land between its own: then the band and the core
  reach 48 over the hole's 60 ticks even without Wither.

  - **Without the black hole R3 holds:** the band and Wither together deal at most 9 a second, under 9.5.
  - **The black hole's core alone is over 9.5 a second:** two of its pulses fall in one second (16, the survey's "most
    in 20 ticks" for black_hole), 40 over its 48 ticks of pulses, about 13 a second. It can open in the band (it opens
    on the ground under its target, a trench's floor too, and nothing holds it back while a throne runs). The band adds
    nothing to its worst second (vanilla's immunity swallows an 8 within 10 ticks of the last), and over the hole's 60
    ticks only at the band's start (¹); a Wither tick reopens the immunity: then up to 23 in a second and 48 over the
    hole's 60 ticks. The survey counts the black hole as an attack under R2 (40 ≤ `2.5 m` = 47.5). The first round
    changed nothing here (the amendment: report, invent no fix) and left the question to the coordinator.
- **Decision (coordinator, review round): the black hole's core is damage over time, and all of it together hurts a
  victim at most once a second.**
  - **Why the core counts.** It is the shape of the Magma Titan's lava pool (Task 25): a zone that pulses on whoever
    stands in it, not an aimed single hit (R1 does not apply to the pool's pulses; they are R3, under `BURN_CAP` since
    Task 24), and PHASE3.md's hazard table calls the core damage over time. So R3 caps the band, the core and Wither
    together at `0.5 m` = 9.5 a second.
  - **The rule: one pulse a victim a second.** A pulse of its damage over time (the band or the core) passes over
    anyone its damage over time hurt in the last `DOT_GATE` = 20 ticks, whichever source (`VoidSovereign.dotStrike`,
    which both call instead of `strikeHazard`). Passed over means nothing of `strike` at all. Only a pulse that landed
    counts: one swallowed by the victim's damage immunity (say, within 10 ticks after an Unmaking blast) or refused
    leaves the gate open for the next. The gate is a UUID → game time map on the Sovereign: server side, pruned at every
    pulse (entries older than the gate go), not saved (after a reload one pulse may come a little early). It lives in
    `VoidSovereign`; `strikeHazard` is the framework's and also carries the meteors, the collapse and every other
    boss's hazards.
  - **Why a gate and not slower sources.** Vanilla's immunity swallows only hits less than 10 ticks after the last full
    one, so any two clocks of 8 land two pulses a second wherever their phases lie 10 or more apart, and the core's own
    12-tick clock does it alone. Slowing every source to one pulse a second would still let the band and the core land
    16 in a second at a 10-tick offset. One gate per victim across the sources bounds the sum whatever the clocks.
  - **The values.** A pulse := `min(8, floorTo(0.5 m − w, 0.5))` with `w` = 1, Wither II's 1 a second (its meteors and
    cleave; vanilla: 1 every `40 >> amplifier` = 20 ticks; Wither I is every 40): min(8, 8.5) = **8** for the band and
    the core. Worst second: 8 + 1 = 9 ≤ 9.5. `DOT_GATE` is one second because the rule counts a second.
  - **`HOLE_EVERY` stays 12.** It is free: no timings export, no clip beat (the black_hole clip holds the pull steady
    from 14 to 72), no pulsing effect, no `TimingsTests` pin. Kept, because a player who steps into the core is hurt
    within 12 ticks while the gate alone sets the rate; standing in it, the core's pulses 0, 24 and 48 land (24 a cast,
    was 40). At 20 the gate would bind only where another source falls exactly 10 ticks off (vanilla's immunity
    swallows the rest), and the core would answer a step into it up to 20 ticks late.
  - **After the gate**, worked through the same way (every phase, a band pulsing all along or starting at any tick):

    | A player stands in | Most in 20 ticks | Most in the black hole's 60 ticks |
    |---|---|---|
    | the band | 8 | 24 |
    | the band, withered | 9 | 27 |
    | the black hole's core | 8 | 24 |
    | the band and the core | 8 | 24 |
    | the band and the core, withered | 9 | 27 |

  - **What changes for a player:** standing in the core they take 24 instead of 40 a black hole (a pulse at most once
    a second); in the band and the core together one pulse a second instead of up to two (16 in a second, 48 over the
    hole's 60 ticks before); the band alone is unchanged, 8 every 20 ticks. At Standard; the preset's damage and the
    gear scaling multiply the pulses as before (Finale ×1.5: 12 a pulse; Wither keeps its 1).
  - **Tests that pin it:**
    - `BalanceTests.sovereignDamageOverTimeInBudget` (`b1_pure`): `DOT_GATE` 20, `THRONE_DAMAGE` and `HOLE_DAMAGE` the
      rule's value, and a pulse a gate plus Wither's 1 a second within `0.5 m`;
    - `VoidSovereignTests.blackHoleCoreHurtsOnceAGate` (`sovereign_dot_core`, a batch of its own): a player standing in
      the core takes three whole pulses, 24 ticks apart (the gate lets in 0, 24, 48 of the core's 12-tick clock);
    - `VoidSovereignTests.throneBandAndCoreHurtOnceAGate` (`sovereign_dot_both`): a player in the band (ring 3, the
      floor's corner) and in the core at once takes whole pulses, each at least a gate after the last, and keeps
      taking them; the test asks that the player stood in both (the band and the core are both 8);
    - `VoidSovereignTests.throneBandAloneHurtsEveryPulse` (`sovereign_dot_band`): the band alone, five whole pulses in
      100 ticks, `THRONE_PULSE` apart.
    - The two band tests load a throne begun on the load with rings 0 to 3 marked crumbled (a throne begun before game
      time 0, as an older start would be early in a test run, counts as none), so the band stands over the corner
      from the Sovereign's first tick. The floor is one block thick over air: no ring crumbles a block.
    - Checked to fail without its part:

      | Taken out | Fails with |
      |---|---|
      | the gate (`dotStrike` = `strikeHazard`) | the core: 5 pulses, not 3; the band and the core: hits 12 apart |
      | the gate on the core (the band's still gated) | the same two |
      | the gate on the band (the core's still gated) | the band and the core: hits 12 and 24 apart |
      | the gate one tick too long (a pulse at exactly 20 ticks held back) | the band alone: 2 pulses in 100 ticks, not 5 |

      The band-alone test guards the band against the gate; no gate leaves it as it was, so it passes without one.
- **The Unmaking: the plan's partial hit broke R1.** The plan capped one cast at `floorTo(3.5 m, 0.5)` per player and
  dealt each blast `min(UNMAKING_DAMAGE, cap − dealt)`. With 66.5 that gives a lone player 22 + 22 + 22 + **0.5**, and a
  0.5 blast is far outside R1's [9.5, 38].
- **Why not fewer blinks.** Three blinks would fit too, but `UNMAKING_BLINKS` sets the attack's length (its active
  window is `UNMAKING_EVERY × (UNMAKING_BLINKS − 1) + UNMAKING_BLAST + 2` = 70 ticks) and the beats `exportTimings`
  hands the animation (`attack.unmaking`: `appear`, `blast`, four each), which the P3-C round tuned to the clip; and a
  group of four would lose its fourth circle.
- **Decision (coordinator's amendment): whole blasts, a per-cast budget keeps R2.** As Task 25 did for the molten rain:
  - `UNMAKING_PLAYER_BUDGET` := `floorTo(3.5 m, 0.5)` = **66.5**; `UNMAKING_HITS` := `floor(UNMAKING_PLAYER_BUDGET /
    UNMAKING_DAMAGE)` = floor(66.5 / 22) = **3** (computed with an epsilon, derived from the budget in code);
  - one Unmaking lands on each creature at most `UNMAKING_HITS` times: `unmakingBlink` counts the blasts that landed
    (`strike` true; a shield-blocked blast counts, as `strike` reports it) per creature (by UUID) in a count made new at
    the cast's start (the attack's `onStart`, the field `unmade`), captured by each blink before its `later()`s (a cast
    cut short drops its blasts still to come with it, so none lands in the next cast's count);
  - **no circle at a creature it cannot hurt:** each blink takes `meteorAims(target)` (its target, other players by
    distance, mobs after it, tamed animals), drops every creature whose count has reached `UNMAKING_HITS`, and picks
    `n % size` of the rest, as before. With none left there is no blink this time, the existing precedent of its
    javadoc ("no spot with ground and room by that one: no blink this time"): no circle, no step, no blast. A blast
    lands 14 ticks after its circle (`UNMAKING_BLAST`) and the next blink comes 18 after (`UNMAKING_EVERY`), so the hits
    that landed are all the aim needs to count (Task 25 had to count globs still falling; nothing is in flight here).
    `BalanceTests` pins `UNMAKING_BLAST < UNMAKING_EVERY`;
  - a creature at its budget inside another's circle is passed over: no `strike`, so nothing of `hurt` happens to it,
    but the blast's push still throws it out of the circle;
  - the attack's windows, its beats and the timings export are unchanged; only blinks that would aim at nobody it can
    hurt are left out.
  - R2 check: `min(UNMAKING_BLINKS, UNMAKING_HITS)` × `UNMAKING_DAMAGE` = 3 × 22 = 66 ≤ 66.5.
- **What changes for a player:** standing still alone they lose 66 instead of 88 (at Standard; × 1.5 under Finale: 99;
  × 0.7 under Relaxed: 46.2), from the first three blinks. For a lone player, or a group standing so close that every
  circle takes in all of them, the fourth blink does not come (no circle, no step), but the attack's clip still plays
  its fourth beat in place: the warp out at about 79 to 80 and the blast pose at 88, where it stands after the third
  blast (PHASE3.md "Confirm in a real client"). A player who leaves a circle in time is aimed at again: a dodged blast
  is no hit. Two players share the four blinks, two each; three or four players get one or two each as before. A pet or
  a mob in reach has its own count. The count goes by UUID, so a player who dies and respawns during the cast keeps it,
  which can only spare them.
- **Tests that pin it:**
  - `BalanceTests.sovereignUnmakingInBudget` (`b1_pure`), replacing the plan's test (named
    `sovereignThroneAndUnmakingInBudget` until the review round moved the band into `sovereignDamageOverTimeInBudget`):
    `UNMAKING_DAMAGE` within R1, `UNMAKING_PLAYER_BUDGET` and `UNMAKING_HITS` the rule's values, `min(UNMAKING_BLINKS,
    UNMAKING_HITS) × UNMAKING_DAMAGE` ≤ `3.5 m`, and a blast landing before the next blink;
  - `VoidSovereignTests.unmakingHurtsALonePlayerAtMostItsBudget` (`sovereign_unmaking_budget`, a batch of its own): a
    stage-3 Sovereign (legacy tuning, so 1000-health test players do not raise its damage through the gear scaling)
    casts on a lone player who stands still: exactly `UNMAKING_HITS` whole blasts a blink apart, and exactly that many
    circles, each within 3 of the player. Cast again right after, it does the same (a new count). In that second cast a
    second player, half a block away and creative until then, turns survival once the first has taken its budget: the
    fourth blink comes, aimed at the second, and its circle takes in the first, who takes no hit, on whom `hurt` never
    runs (a `noActionTime` probe, as in Task 25) and who is still thrown (the push's lift on the blast's tick); the
    second takes one whole blast;
  - `VoidSovereignTests.unmakingCountsEachCreaturesLandedBlasts` (`sovereign_unmaking_pair`, a batch of its own): two
    players 10 blocks apart (no circle takes in both: a spot lies at most 3 from its player, the circle reaches 5) each
    take two whole blasts two blinks apart, its target first, and all four circles show. Cast again with the second
    creative and the first invulnerable through the first blast: four circles at the first, three blasts from the last
    three (a refused blast is no hit);
  - the Sovereign's other Unmaking tests (`unmakingRuns`, `unmakingOutlivesItsTarget`, `sovereignUltimate`, the
    four-player `sovereignStageThreeHolds`) asserted no blast count and pass unchanged.
  - Checked to fail without its part:

    | Taken out | Fails with |
    |---|---|
    | the budget (no aim filter, no check at the blast) | the lone player: 4 blasts in the first cast |
    | the aim filter alone | the lone player: 4 circles in the first cast (3 blasts) |
    | the pass-over (a creature at the budget struck anyway) | the lone player: 4 blasts in the second cast |
    | the new count at the cast's start | the second cast hits nobody; the pair: 2 circles |
    | the count per creature (one count shared by all) | the second player: 0 blasts; the pair: 1 for the second |
    | the push for a creature passed over (`continue` before it) | "still threw the first player out" |
    | landed hits only (a refused blast counted) | the pair's second cast: 3 circles, not 4 |
- **Texts:** no Codex or lang text gives the Unmaking's numbers (only the hint "leave each circle before it strikes!"),
  so nothing to regenerate. The showcase's Unmaking shots aim at an armor stand, which a boss's `mob_attack` never
  hurts (so it never counts), and frame the first two blinks only.
- **What it does to the survey and the bench** (for information; Task 33 re-pins the targets). Run before (on
  `44db6e99`) and after the change:
  `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_survey_void_sovereign:|^bench_fight_void_sovereign_standard_1:'`
  (20 s each).

  | Measured | Before | After |
  |---|---|---|
  | Survey, unmaking: largest hit, total standing, worst run | 22, 88, 88 | 22, 66, 66 |
  | Survey, unmaking: most in 20 ticks, hits, last hit (ticks after the start) | 44, 4, 90 | 44, 3, 72 |
  | Survey: typical hit, capped-hit share | 19, 0.0456 | 19, 0.0456 |
  | Standard, 1 player: median fight ticks (min–max of 5) | 9220 (9207–9220) | 9207 (9194–9220) |

  Every other `[Survey]` line is the same but wraith_call's `adds` (16, then 8: what its wraiths took from the victim
  varies from run to run; the survey is not seeded). The bench fights are re-sampled, not changed by the Unmaking's
  damage: its bench victim stands in every circle, so the fourth blink no longer comes, and it no longer draws its spot
  (up to 8 random tries) or steps, which moves every later random choice of the Sovereign's, as notes since Task 21
  warn. Both medians lie within the full matrix's 9207 (9194–9233) above.

  **The review round's gate**, run before (the run above, on `ab9d3f7d`'s code; `b073c0aa` changed no game code) and
  after it, with the same command:

  | Measured | Before | After |
  |---|---|---|
  | Survey, black_hole: largest hit, total standing, worst run | 8, 40, 40 | 8, 24, 24 |
  | Survey, black_hole: most in 20 ticks, hits, last hit (ticks after the start) | 16, 5, 63 | 8, 3, 63 |
  | Survey: typical hit, capped-hit share | 19, 0.0456 | 19, 0.0456 |
  | Standard, 1 player: median fight ticks (min–max of 5) | 9207 (9194–9220) | 9194 (9181–9220) |

  Every other `[Survey]` line is the same. The gate draws nothing at random; the bench's medians move within the
  Sovereign's known spread between runs (up to 39 ticks, "Bench model" above), and a fight's length does not depend on
  what its victim takes.

### Void Sovereign: never a fifth Void Wraith (Task 32)

Spec section 4 names "the possible fifth Void Wraith after an unload". The cap (`WRAITH_CAP` = 4) counted only the
wraiths loaded now, so for up to `VoidWraith.CHECK_TICKS` (20) ticks after an unload it counted one too few, and a
wraith back from a long unload could stand beside its replacement. Three rules close that:

1. **An unload gets a grace.** A tracked wraith whose chunk is not loaded (`e == null` in the level's lookup) still
   counts toward the cap for `VoidSovereign.WRAITH_GRACE` = 2 x `CHECK_TICKS` = 40 ticks (`VoidSovereign.wraithCount`);
   it reports back within 20 when it loads again. `wraiths()` still lists only the loaded ones. `wraith_call` uses
   `wraithCount()` for both its condition and its number.
2. **A wraith removed for good frees its slot at once.** `VoidWraith.remove(reason)` untracks it from its Sovereign when
   `reason.shouldDestroy()` (KILLED, DISCARDED). `UNLOADED_TO_CHUNK`, `UNLOADED_WITH_PLAYER` and `CHANGED_DIMENSION` do
   not destroy and keep the grace. A killed wraith is not alive for its 20 death ticks, so `wraiths()` already dropped
   it then; the hook is what frees a discarded one (otherwise it would sit in the grace). Why: a player who kills a
   wraith must not find `wraith_call` blocked for up to 2 s on a dead slot. If the Sovereign is not loaded at that
   moment, `wraiths()` forgets the id later (past the grace).
3. **A returning wraith over the cap leaves.** At its check a wraith calls `VoidSovereign.reportWraith`: one the
   Sovereign tracks is counted again; one it forgot (a long unload, replaced by a new call) is taken back only while
   `wraithCount() < WRAITH_CAP`, else it is discarded (no loot, no XP) with a puff of sculk souls. `trackWraith` stays
   the unconditional entry of the call itself, whose number is already capped.

Pinned by `sovereignCountsAnUnloadedWraith`, `sovereignFreesTheSlotOfAKilledWraith` and
`sovereignSendsAwayAReturningFifthWraith` (each in its own batch `b1_balance_wraith*`); each fails when its rule is
removed (the grace: 3 not 4 toward the cap; the untrack: 3 not 2; the cap on return: the fifth stays).

Grace caveat: the grace clock starts at the first `wraiths()` call that misses the wraith, not at the unload, so a missing
wraith can count longer than 40 ticks; that errs toward the cap. A wraith sent away on its return also makes a quiet
`VEX_DEATH` sound with its particles. The kill-then-removal check (`sovereignFreesTheSlotOfAWraithAfterItsDeath`) reads
the count only after the death ticks, because reading it earlier already drops a dying wraith.

Test note: a Void Wraith has `removeWhenFarAway` = true, so with the nearest player over 128 blocks off it despawns at once.
In the full suite the grid puts other tests' players that far away; the three tests therefore stand a player of their own by the
Sovereign (without one they passed alone and failed in the full run with "expected 4 but was 0"). Full suite: 1381 tests.

## After the balance pass (Task 33)

Every boss benched again after Tasks 23 to 32, the one boss outside ±20 % of 1.1.0 fitted (the Astral Seraph, its
health), the reference re-pinned. On `f07d3901` with this task's changes. Three full runs of every bench batch (the 60
fights and the 10 surveys), one after another, each about 14 minutes:

```
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'
```

- **Run 1**, before any change: Task 21's targets, the Seraph at 1200. 68 of 70 passed: the Colossus missed its target
  (3475 against 6880, provisional since Task 21) and the Seraph its target and the ±20 % (1992 against 2260 and against
  1.1.0's 2610, ×0.76).
- **Run 2**, after the fit (the Seraph at 1550) with every target set from run 1 (the Seraph's from its own Standard
  tests): all 70 passed. Its Standard solo medians set the final targets (run 3 repeats them but the Herald's, "The
  reference, re-pinned").
- **Run 3**, the final code (targets from run 2): all 70 passed. Every Standard solo median rounds to the target set
  from run 2 but the Sun Herald's (4800, against 4787 in runs 1 and 2: its known spread), so its row keeps Task 21's
  4800. The safety net held back nothing in any of run 3's 1092 fights, so no target changes a bench fight (the
  Herald's row set after the run included), and run 3 decides: the tables below are run 3's.

### Repeatability

**Seeded UUIDs, tried and left out.** The coordinator's amendment asked to try full determinism before the first matrix:
every entity a bench fight makes got a UUID from its seed in `BossBench.constructed` (Entity draws it in a field
initializer, before `EntityConstructing`), and the attackers seed-derived profile UUIDs (the Colossus and the Herald
keep UUID-keyed hash collections). Kept only if the Sun Herald, the Void Sovereign and the Ender Colossus then repeated
to the tick. Two runs of their six Standard tests, the same tests in the same order at two random starts. A fight is
*the same* when its `[Bench]` line's fight ticks, total ticks, staggers, healed and netHeld are all equal in both runs
(the key of Task 33's comparison script, not committed):

| Test | Same fights in both runs |
|---|---|
| Sun Herald, 1 and 4 players | 5 of 5, 5 of 5 |
| Ender Colossus, 1 player | 49 of 49 |
| Void Sovereign, 1 and 4 players | 3 of 5, 3 of 5 |
| Ender Colossus, 4 players | 4 of 49 |

Outside that key the solo Colossus differs too: its `shimmers` (how often the safety net's shimmer showed) differ in
31 of its 49 fights.

So it was reverted; nothing of it is committed. (Those UUID-keyed collections are only looked up, never iterated, so
their order could not matter.) A seeded profile has a trap of its own: the test world keeps every player's saved data
(`run/world/playerdata`), so a profile with the same UUID in every run comes back with the last run's position
elsewhere in the world and its inventory; the second run crashed on it (a GeckoLib packet to a mock player) until the
bench deleted the saved files before placing a player.

**What still varies** (probes, not committed; the first and the third with the seeded UUIDs):
- *Same seeds, same server.* Two copies of a test with the same seeds in one run differ too: the Void Sovereign solo 2
  of 5 fights the same, at 4 players 1 of 5, the Colossus at 4 players 2 of 49; with the second copy fighting on the
  first one's spot (the same absolute position), 0 of 5, 0 of 5 and 35 of 49.
- *Same history, another start.* The Void Sovereign's Standard solo test alone, in two runs whose random starts lay far
  apart ((979101, −49518) and (−11210967, −8275888)): all 5 fights the same.
- *A trace.* Per tick, the boss's position (to 10⁻⁹), health, attack and its random's state, for two same-seed Void
  Sovereign fights in one run: identical for 7893 ticks; then 7 draws from the boss's random land one tick later in the
  second (the state is equal again a tick later); 200 ticks later the boss picks another attack (unmaking against
  void_meteors) from the same random state, so the attacks it could start differed. In another pair the first attack
  came a tick later (tick 42 against 43). The randoms are the same; the timing of some event differs. "Identical for
  7893 ticks" holds for the traced boss fields only: the trace's entity count (`ents`) diverges much earlier, at tick
  3347, as the adds die (6 entities against 5; unverified what the extra one is).
- *The level's random.* Seeded per fight as well (from the fight's seed, at its start): the two copies still differ (the
  Void Sovereign solo 1 of 5 the same, the Colossus at 4 players 4 of 49). Left out too.

**Order dependence: real.** A fight's numbers depend on what ran before it in the same server. The Sentinel Construct's
solo median is 731 after the 4-player test of `bb707ac3` (three runs) and 744 alone or after the later 4-player test
(four runs, Task 28b; 744 in this task's full runs, after its 4-player test): repeatable for one history, different
between histories. What leaks was not found. Not the arena's entities (swept before and after each fight), not the
attackers (made new for each fight, removed after it), not the randoms of the boss and of what it makes (seeded; equal
in the trace up to the event), not the level's random (above). Left as candidates, none of which `holdGround` or the
clean-up resets: the blocks and the block light round the arena (the grid puts each test about 21 blocks from the
last, inside the last arena's 9 × 9 chunks), the entity id counter, the absolute game time (fights start on a multiple
of 40 ticks, not of longer periods), and static state in the mod's classes. Three leads from Task 33's review of its
logs, none verified:
- *The entity count, above:* the two copies already hold different entities 3347 ticks into the trace, when the adds
  die, long before the boss's own fields part.
- *XP orbs (a hypothesis for the entity id counter):* vanilla merges XP orbs by their entity ids modulo 40
  (`ExperienceOrb.canMerge`), and the two copies' entity ids differ (the boss's: 24 against 2862), so the adds' orbs
  can merge differently in the two copies.
- *The batch order:* the runner orders batches by the `HashMap` of `Collectors.groupingBy(TestFunction::batchName)` in
  `GameTestBatchFactory.fromTestFunction`. It is stable only while the set of batch names stays the same: a new or
  renamed batch can change a fight's predecessor. In run 3 the Magma Titan's solo test runs right after the Seraph's
  Finale 4-player test.

`holdGround` only keeps a failed neighbour's clean-up off the arena; the bench's sweep removes entities. Catching any of
these would take a fight-local world (the arena's blocks and light put back, a fresh server per test, ...), not a small
test-side fix, so it is not fixed. The rule instead: every target and every pin comes from one full run
(`-PtestOnly='^bench_'`); the runner orders the bench's batches the same way in every run, as long as the set of batch
names stays the same (the third lead).

### Attack survey

The survey reads the same in all three runs and as Task 21 did: every typical hit and every capped-hit share is
unchanged (the summary table under "Attack survey (2.0)" holds). The per-attack rows are Task 21's but for the balance
tasks' changes, each in its entry below (molten_rain, Task 25; solar_flare and supernova, Task 27; black_hole and
unmaking, Task 31), and for rows the survey's own randomness moves, all within the spread their notes give (blizzard,
the Storm Titan's ambient rows and tempest, shulker_barrage, heliacal_rise, void_meteors, mortar_salvo's most in 20
ticks, what the adds of crystal_wardens, starspawn and wraith_call took). So no typical hit moved.

### The fit: the Astral Seraph's health

Run 1 against `BossBench.BASELINE_110`: every Standard fight with a baseline inside ±20 % but the Seraph's solo one
(1992 against 2610, ×0.76: Task 28b cut its choir). Nearest the edge: the Sentinel Construct solo (×1.19, 744 against
627). The plan's order:
1. *The Ender Colossus, if it is too long:* it is not (×1.10 solo, ×1.07 at 4 players), so `CRYSTAL_HEAL` stays 0.0025.
2. *Any boss still outside:* `baseMaxHealth()` × 1.1.0 fight ticks / 2.0 fight ticks (1-player numbers), to the nearest
   50: 1200 × 2610 / 1992 = 1572.3 → **1550**. Its `MAX_HEALTH` attribute default goes along (1200 → 1550), as the Sun
   Herald and the Void Sovereign name theirs; the scaling sets the attribute, capped at 1024. Under Standard and Finale
   both values lie above the cap; under Relaxed (health ×0.7) the solo Seraph was under it (840) and is now over it
   (1085 effective: the attribute 1024, damage scale 1.06).

Above the attribute cap the health is carried by the damage scale (`CelestialBoss.ATTRIBUTE_CAP`): 1550 is the
attribute's 1024 × 1.51 (1200 was × 1.17), so the effective health really rises ×1.29. The fight rises more, ×1.40
(1992 → 2798): the damage scale divides every hit before the armor, and vanilla's armor formula takes a bigger share of
a smaller hit ("Finale against Standard" above). One step was enough:

| Preset | Players | Before (run 1) | After (run 3) | 1.1.0 | After / 1.1.0 |
|---|---|---|---|---|---|
| relaxed | 1 | 1303 | 1732 | | |
| standard | 1 | 1992 | 2798 | 2610 | 1.07 (was 0.76) |
| finale | 1 | 2876 | 4007 | | |
| relaxed | 4 | 2373 | 3383 | | |
| standard | 4 | 4793 | 6653 | did not end | – |
| finale | 4 | 7403 | 10123 | | |

- **Its capped-hit share is unchanged** (0.0685 in the survey, `[Balance] poise` one 0.0685, two 0.1370): above 1024 a
  capped hit is the same share of any health. The poise rule (Task 23) reads the same numbers.
- **Its place on the ladder.** With 1550 the Seraph has more health than the Nebula Leviathan after it (1400). Its
  fight stays the shorter of the two, barely (2798 against 2811 fight ticks; in 1.1.0 2610 against 2824): its armor
  is lower (18 against 20, toughness 10 both), and its health above 1024 goes through the damage scale as well.
  **Confirmed by the user on 2026-12-04:** the Seraph keeps 1550, not 1400 to sit below the Leviathan, after being
  shown the trade-off (decision 27).
- **Resonance.** `ArmorStages.worth` pays a boss kill half its effective health, so a Standard solo Seraph kill pays
  775 instead of 600; the kills a piece needs for stage II (600) and then stage III (1800) stay 1 and 3
  (`ArmorStages.REQUIRED`, without the Resonance enchantment).
- **Texts.** The Codex's Celestials page names its health: "1,200 health" → "1,550 health", German "1.200
  Lebenspunkte" → "1.550 Lebenspunkte" (`guide/GuideChapters.java`; `runData` regenerated `en_us.json` and
  `de_de.json`).
  No test hard-codes it (`grep -rn "1200" src/main/java/com/celestialascent/test/` finds other numbers only; the choir's
  4-player test reads `baseMaxHealth()`). `docs/bosses2/LANE-GUIDE.md`'s boss table said 1,200 until Task 34.

### The reference, re-pinned

`BossReference.ROWS` by Task 21's rule: each typical hit is the survey's, each target length a Standard solo median
rounded to the nearest 20. Which run: the targets were set from run 2's medians, and run 3's give the same rows, its
Standard solo medians coinciding with run 2's except the Herald's (4800 against 4787), which keeps 4800 (Task 21's
target, and what run 3's median rounds to); the safety net held nothing back in all 1092 fights of run 3, so a target
cannot change a bench fight.

| Boss | Typical hit | Target ticks (Task 21 → Task 33) | Standard solo median (run 3) | Standard minimum, per window | Finale minimum, per window |
|---|---|---|---|---|---|
| Frost Titan | 10 | 800 → 860 | 861 | 344 (29.1 %) | 602 (16.6 %) |
| Tide Titan | 8 | 920 → 960 | 952 | 384 (26.0 %) | 672 (14.9 %) |
| Storm Titan | 12 | 800 → 820 | 822 | 328 (30.5 %) | 574 (17.4 %) |
| Magma Titan | 13 | 1740 → 1840 | 1836 | 736 (13.6 %) | 1288 (7.8 %) |
| Sentinel Construct | 10 | 740 | 744 | 296 (33.8 %) | 518 (19.3 %) |
| Ender Colossus | 10 | 6880 → 3460 | 3457 | 1384 (7.2 %) | 2422 (4.1 %) |
| Astral Seraph | 12 | 2260 → 2800 | 2798 | 1120 (8.9 %) | 1960 (5.1 %) |
| Nebula Leviathan | 14 | 2820 | 2811 | 1128 (8.9 %) | 1974 (5.1 %) |
| Sun Herald | 15 | 4800 | 4800 | 1920 (5.2 %) | 3360 (3.0 %) |
| Void Sovereign | 19 | 9200 | 9207 | 3680 (2.7 %) | 6440 (1.6 %) |

- **The typical hits did not move**, so no rule that reads them moved. `-PtestOnly='^(b1_pure|b1_balance_poise):'`
  after the re-pin: all 49 passed. The rules and their values with `m` unchanged:
  - Task 23, `CelestialBoss.POISE_SHARE` **0.09**: low = max `c_b` 0.0723 (the Storm Titan), high = min(2 × 0.0456, 2 ×
    0.7 × 0.0685) = 0.0912; one capped hit stays at or under 0.09 on every boss, two go over it, the shielded Seraph's
    too (2 × 0.7 × 0.0685 = 0.0959);
  - Task 24, `MagmaTitan.BURN_CAP` **6.5** (floorTo(0.5 × 13, 0.5));
  - Task 25, `MagmaTitan.GLOB_DAMAGE` **6.5**, `RAIN_HITS` **5**;
  - Task 27, the Herald's band **[7.5, 30]** (m 15), every single-hit constant inside;
  - Task 31, `VoidSovereign.THRONE_DAMAGE` and `HOLE_DAMAGE` **8** (min(8, floorTo(0.5 × 19 − 1, 0.5))), `DOT_GATE`
    **20**, `UNMAKING_PLAYER_BUDGET` **66.5**, `UNMAKING_HITS` **3**;
  - Task 28b, `AstralSeraph.CHOIR_HEAL` **0.0055** (reads no `m`): its pin passes.
- **The Ender Colossus's target loses the crystals' heals** (6880, provisional since Task 21, counted what the old
  crystals mended): 3460. Its safety net no longer binds at reference gear: it held back 0.0090 of its max health in
  the median Standard solo fight of run 1 and 0.2702 in the Finale one, none since. Its Finale solo median drops from
  5885 to 4596 (Finale / Standard 1.69 → 1.33), the Standard solo one from 3475 to 3457.
- **The Magma Titan's solo median changed cluster between the runs**, with no change to the Magma Titan: 1706 in run 1
  (the low cluster), 1836 in run 2 (the 1810 to 1849 cluster of the watch item), 1836 again in run 3. Both clusters
  lie within 10 % of either target (1700 or 1840) and within ±20 % of 1.1.0 (×1.06, ×1.14). The tests just before it
  in the run order are the Void Sovereign's and the Seraph's Finale tests at 4 players, and the fit changed the
  Seraph's: the order dependence above.
- The Frost, Tide and Storm Titans' targets rise (800 → 860, 920 → 960, 800 → 820): since Task 23 their solo fights
  stagger at most once (run 3, Standard: the Tide Titan once in 5 of 5 fights, the Storm Titan in 4 of 5, the Frost
  Titan in 2 of 5), where Task 21 measured them at the poise share 0.06 with 3 staggers each in the median fight. The
  Herald's stays 4800 (4787 in runs 1 and 2, 4800 in run 3: its known spread).

### Fight bench after the balance pass

Run 3, every bench line (medians of 5 fights, 49 for the Sentinel, the Colossus and the Seraph; the columns as
under "Fight bench (2.0)", with the 1.1.0 baseline and the ratio for the Standard rows):

| Boss | Preset | Players | Fight ticks (median) | Min–max | Total ticks | Most adds | netHeld | Staggers | Healed | maxDrift | Finale / Standard | 1.1.0 | Ratio to 1.1.0 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Frost Titan | relaxed | 1 | 562 | 562–562 | 702 | 3 | 0.0000 | 2 | 0.0000 | 0.7 |  |  |  |
| Frost Titan | standard | 1 | 861 | 835–861 | 1001 | 3 | 0.0000 | 0 | 0.0000 | 1.0 |  | 861 | 1.00 |
| Frost Titan | finale | 1 | 1082 | 1056–1082 | 1222 | 3 | 0.0000 | 0 | 0.0000 | 1.0 | 1.26 |  |  |
| Frost Titan | relaxed | 4 | 953 | 943–953 | 1093 | 3 | 0.0000 | 0 | 0.0000 | 1.0 |  |  |  |
| Frost Titan | standard | 4 | 1663 | 1663–1663 | 1803 | 3 | 0.0000 | 1 | 0.0000 | 1.0 |  | 1683 | 0.99 |
| Frost Titan | finale | 4 | 2493 | 2473–2493 | 2633 | 3 | 0.0000 | 1 | 0.0000 | 1.0 | 1.50 |  |  |
| Tide Titan | relaxed | 1 | 627 | 627–640 | 767 | 3 | 0.0000 | 3 | 0.0000 | 0.0 |  |  |  |
| Tide Titan | standard | 1 | 952 | 952–952 | 1092 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  | 965 | 0.99 |
| Tide Titan | finale | 1 | 1199 | 1199–1199 | 1339 | 3 | 0.0000 | 1 | 0.0000 | 0.0 | 1.26 |  |  |
| Tide Titan | relaxed | 4 | 1063 | 1063–1063 | 1203 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  |  |  |
| Tide Titan | standard | 4 | 1913 | 1913–1913 | 2053 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  | 1933 | 0.99 |
| Tide Titan | finale | 4 | 2843 | 2843–2843 | 2983 | 3 | 0.0000 | 2 | 0.0000 | 0.0 | 1.49 |  |  |
| Storm Titan | relaxed | 1 | 549 | 549–549 | 689 | 3 | 0.0000 | 2 | 0.0000 | 0.0 |  |  |  |
| Storm Titan | standard | 1 | 822 | 822–835 | 962 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  | 835 | 0.98 |
| Storm Titan | finale | 1 | 1056 | 1043–1056 | 1196 | 3 | 0.0000 | 0 | 0.0000 | 0.0 | 1.28 |  |  |
| Storm Titan | relaxed | 4 | 923 | 923–933 | 1063 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  |  |  |
| Storm Titan | standard | 4 | 1693 | 1693–1703 | 1833 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  | 1713 | 0.99 |
| Storm Titan | finale | 4 | 2513 | 2503–2523 | 2653 | 3 | 0.0000 | 1 | 0.0000 | 0.0 | 1.48 |  |  |
| Magma Titan | relaxed | 1 | 1199 | 1121–1199 | 1339 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  |  |  |
| Magma Titan | standard | 1 | 1836 | 1706–1849 | 1976 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  | 1615 | 1.14 |
| Magma Titan | finale | 1 | 2265 | 2148–2317 | 2405 | 3 | 0.0000 | 2 | 0.0000 | 0.0 | 1.23 |  |  |
| Magma Titan | relaxed | 4 | 2023 | 1913–2033 | 2163 | 3 | 0.0000 | 3 | 0.0000 | 0.0 |  |  |  |
| Magma Titan | standard | 4 | 4073 | 3733–4303 | 4213 | 3 | 0.0000 | 2 | 0.0000 | 0.0 |  | 3503 | 1.16 |
| Magma Titan | finale | 4 | 6243 | 5983–6383 | 6383 | 3 | 0.0000 | 4 | 0.0000 | 0.0 | 1.53 |  |  |
| Sentinel Construct | relaxed | 1 | 510 | 406–536 | 650 | 3 | 0.0000 | 3 | 0.0000 | 0.0 |  |  |  |
| Sentinel Construct | standard | 1 | 744 | 666–770 | 884 | 4 | 0.0000 | 3 | 0.1000 | 0.0 |  | 627 | 1.19 |
| Sentinel Construct | finale | 1 | 946 | 868–1063 | 1086 | 4 | 0.0000 | 1 | 0.1000 | 0.0 | 1.27 |  |  |
| Sentinel Construct | relaxed | 4 | 787 | 775–807 | 927 | 4 | 0.0000 | 1 | 0.0000 | 0.0 |  |  |  |
| Sentinel Construct | standard | 4 | 1439 | 1334–1525 | 1579 | 4 | 0.0000 | 2 | 0.0320 | 0.0 |  | 1233 | 1.17 |
| Sentinel Construct | finale | 4 | 2061 | 1875–2185 | 2201 | 3 | 0.0000 | 2 | 0.0357 | 0.0 | 1.43 |  |  |
| Ender Colossus | relaxed | 1 | 2330 | 2239–2360 | 2470 | 6 | 0.0000 | 2 | 0.0750 | 4.3 |  |  |  |
| Ender Colossus | standard | 1 | 3457 | 3248–3568 | 3597 | 6 | 0.0000 | 3 | 0.1125 | 4.9 |  | 3158 | 1.09 |
| Ender Colossus | finale | 1 | 4596 | 4319–4801 | 4736 | 6 | 0.0000 | 6 | 0.1500 | 4.9 | 1.33 |  |  |
| Ender Colossus | relaxed | 4 | 3913 | 3773–3933 | 4053 | 6 | 0.0000 | 3 | 0.0549 | 43.8 |  |  |  |
| Ender Colossus | standard | 4 | 8093 | 7943–8303 | 8233 | 6 | 0.0000 | 7 | 0.0900 | 39.3 |  | 7543 | 1.07 |
| Ender Colossus | finale | 4 | 12353 | 12003–12653 | 12493 | 6 | 0.0000 | 11 | 0.1205 | 13.6 | 1.53 |  |  |
| Astral Seraph | relaxed | 1 | 1732 | 1615–1732 | 1872 | 3 | 0.0000 | 1 | 0.0825 | 7.6 |  |  |  |
| Astral Seraph | standard | 1 | 2798 | 2603–3006 | 2938 | 4 | 0.0000 | 1 | 0.0825 | 7.6 |  | 2610 | 1.07 |
| Astral Seraph | finale | 1 | 4007 | 3461–4280 | 4147 | 3 | 0.0000 | 2 | 0.1650 | 7.6 | 1.43 |  |  |
| Astral Seraph | relaxed | 4 | 3383 | 3273–3383 | 3523 | 3 | 0.0000 | 2 | 0.0805 | 7.6 |  |  |  |
| Astral Seraph | standard | 4 | 6653 | 6463–6833 | 6793 | 3 | 0.0000 | 3 | 0.0990 | 7.6 |  | did not end | – |
| Astral Seraph | finale | 4 | 10123 | 9383–10873 | 10263 | 3 | 0.0000 | 5 | 0.1473 | 7.6 | 1.52 |  |  |
| Nebula Leviathan | relaxed | 1 | 1719 | 1706–1719 | 1859 | 0 | 0.0000 | 0 | 0.0000 | 9.8 |  |  |  |
| Nebula Leviathan | standard | 1 | 2811 | 2798–2811 | 2951 | 0 | 0.0000 | 1 | 0.0000 | 9.8 |  | 2824 | 1.00 |
| Nebula Leviathan | finale | 1 | 3799 | 3786–3825 | 3939 | 0 | 0.0000 | 2 | 0.0000 | 9.5 | 1.35 |  |  |
| Nebula Leviathan | relaxed | 4 | 3513 | 3513–3533 | 3653 | 0 | 0.0000 | 2 | 0.0000 | 10.2 |  |  |  |
| Nebula Leviathan | standard | 4 | 7103 | 7073–7103 | 7243 | 0 | 0.0000 | 2 | 0.0000 | 9.7 |  | 7133 | 1.00 |
| Nebula Leviathan | finale | 4 | 10553 | 10543–10573 | 10693 | 0 | 0.0000 | 4 | 0.0000 | 10.2 | 1.49 |  |  |
| Sun Herald | relaxed | 1 | 2798 | 2798–2811 | 2938 | 3 | 0.0000 | 1 | 0.0000 | 1.8 |  |  |  |
| Sun Herald | standard | 1 | 4800 | 4761–4826 | 4940 | 3 | 0.0000 | 1 | 0.0000 | 1.8 |  | 4826 | 0.99 |
| Sun Herald | finale | 1 | 6607 | 6581–6620 | 6747 | 3 | 0.0000 | 2 | 0.0000 | 1.8 | 1.38 |  |  |
| Sun Herald | relaxed | 4 | 5833 | 5833–5853 | 5973 | 3 | 0.0000 | 2 | 0.0000 | 1.8 |  |  |  |
| Sun Herald | standard | 4 | 10193 | 10173–10213 | 10333 | 3 | 0.0000 | 3 | 0.0000 | 1.8 |  | 10233 | 1.00 |
| Sun Herald | finale | 4 | 14263 | 14223–14303 | 14403 | 3 | 0.0000 | 6 | 0.0000 | 1.8 | 1.40 |  |  |
| Void Sovereign | relaxed | 1 | 6438 | 6412–6438 | 6578 | 4 | 0.0000 | 3 | 0.0000 | 5.5 |  |  |  |
| Void Sovereign | standard | 1 | 9207 | 9194–9220 | 9347 | 4 | 0.0000 | 5 | 0.0000 | 5.0 |  | 9259 | 0.99 |
| Void Sovereign | finale | 1 | 11495 | 11482–11534 | 11635 | 4 | 0.0000 | 7 | 0.0000 | 6.9 | 1.25 |  |  |
| Void Sovereign | relaxed | 4 | 10163 | 10143–10183 | 10303 | 4 | 0.0000 | 5 | 0.0000 | 13.6 |  |  |  |
| Void Sovereign | standard | 4 | 17713 | 17693–17763 | 17853 | 4 | 0.0000 | 10 | 0.0000 | 15.6 |  | 17833 | 0.99 |
| Void Sovereign | finale | 4 | 24803 | 24763–24843 | 24943 | 4 | 0.0000 | 14 | 0.0000 | 11.3 | 1.40 |  |  |

- **Every Standard fight with a 1.1.0 baseline lies within ±20 %** (×0.98 to ×1.19); the Seraph at 4 players has none
  (it did not end in 1.1.0). Nearest the edges: the Sentinel Construct solo, ×1.19 (744 against 627, 1.187), and at 4
  players ×1.17 (1439 against 1233); the Magma Titan at 4 players, ×1.16 (4073 against 3503).
- **Every fight ends**, the Seraph's and the Colossus's at 4 players under Finale too.
- **Finale / Standard** solo outside the plan's band of 1.15 to 1.35: the Astral Seraph (1.43), the Sun Herald (1.38)
  and the Nebula Leviathan (1.351). All three have the armor effect of "Finale against Standard" above; the Seraph's
  1.43 is not its choir alone: Task 21's model (health and the armor formula alone) gives it about 1.33 at 1550 (1.34
  at 1200, the table there), and its choir, which a longer stage 3 meets more often, adds the rest. The Colossus's 1.69
  of run 1 was its safety net (above); now 1.33.
- **Pins:** `BenchTests.check` (the Standard solo median within 10 % of the target; every Standard median with a
  baseline within ±20 %) and `AttackSurvey.finish` (the typical hit within 0.5 of the row's) all pass in run 3: "All 70
  required tests passed" (60 fights, 10 surveys).

## Decisions taken where the spec was silent or the code differed

The plan's thirteen (Task 34), corrected where later tasks changed the code, then the decisions taken during the
balance pass and after the final review, and the user's decision of 2026-12-04 (item 27); the numbers and tests of each
are in its entry above or in the item itself.

1. **Protection V** does not exist for a survival player (Protection's maximum is IV): the reference uses Protection IV
   everywhere, Sharpness IV for the Titans and V from the Empire on.
2. **Config comments** were English only: the new and changed `bosses` options carry an English and a German block (`DE:`
   lines); the other sections keep theirs.
3. **The operator command** registers in production (`boss/difficulty/BossCommands`); `core/DebugCommands` is
   development-only.
4. **"The gap after an attack never drops below 20 ticks"**: a faster pace never takes a gap below 20 ticks and never
   shortens one that is already shorter (the stage-2 and stage-3 global gaps of 12 and 6 ticks stay). Combo cooldowns
   are paced too. A slower pace lengthens every gap, the short ones too (Relaxed: 15 and 8, "Balance decisions"). Since
   Task 28 a cooldown that limits what its attack does keeps its own value as a floor
   (`BossAttack.cooldownNeverShortened`: the Colossus's crystals, and since the final review every cooldown that caps a
   defensive effect, the Seraph's choir, the Sentinel's self-repair and shield drones and the Magma Titan's obsidian
   shell, item 25); hazards on their own clocks and a boss's immediate
   answers stay unpaced (spec §1, `ba47331b`).
5. **Poise counts what the safety net holds back**, so a stagger stays possible under Finale's tight window.
6. **The safety net never holds back damage that bypasses invulnerability** (/kill, the void). A minor boss (the
   Colossus's guards) has no safety net and no gear scaling (Task 12, spec `1185dd67`).
7. **Target lengths count the ticks a boss can be hurt** (scenes and transitions left out), so scenes don't count against
   the minimum fight length.
8. **The ratchet keeps ratios** (not raw scores), saved with the boss. It holds them before the boss's reference gear,
   which divides them when the mean is taken (`GearScaling.multipliers`), so a config change mid-fight (the gear
   scaling's strength, the reference gear) applies at the next scaling update to every player already seen.
9. **A Sovereign's Void Wraiths** hit through its damage factor (the spec lists minions, bullets, sun fire and the melee;
   the wraiths fight for it too), and so do the Tide Titan's thrown tridents (Task 14, spec `a8ab8ec5`). A minion or
   wraith whose boss is not loaded uses its boss type's tuning without gear scaling (the preset, the global options and
   that boss's section: `BossMinion.damageFactor`); a ruin-guardian minion, which has no boss, the preset and the global
   options (spec `d9e40ab4`); a wild wraith hits as vanilla. The effects a hit leaves keep their vanilla level and length.
10. **The bench and the survey run only with `-Pbench`** (a normal suite run stays short: 1382 tests in about 6 minutes
    at Task 33), one bench test per batch (5 fights, 49 for the Sentinel, the Colossus and the Seraph). Per-attack
    damage comes from the survey's standing victim; the fight bench's attackers take the boss's attacks.
11. **The chat line** names the boss with its article from a per-boss key (German articles differ); decimals are
    translatable ("1.6", "1,6").
12. **The star** is also put into the vanilla boss bar's name.
13. **Balance rules R1 to R3** (single hits, totals to a standing player, damage over time) turn the survey's numbers into
    values; the levitation chain is bounded by construction (test players never tick their effects). Where a rule and
    the code clashed the coordinator decided, each in its entry: R1 over the plan's partial hits with per-cast budgets
    keeping R2 (Tasks 25 and 31), the shrine's rings left vanilla (Task 24), the deferral and the settle step (Task 26),
    the cooldown floor (Task 28), the repair's break on `healBase()` (Task 28b), the strict cap (Task 30), the black
    hole's core as damage over time under one gate (Task 31). Items 14 to 23 list them.
14. **Task 24, the Magma Titan's hot floor:** its own magma burns on its burn clock (under `BURN_CAP`) instead of as
    vanilla's hot floor. Vanilla's escapes stay (sneaking, off the ground, and whatever vanilla refuses a hot floor:
    fire immunity, Frost Walker, the fire damage game rule, the Ascendant set, Fire Resistance;
    `MagmaHotFloor.vanillaRefuses`), and a step between two pulses burns on the next (the step record). The magma
    shrine's rings stay natural magma: vanilla's hot floor, outside the cap.
15. **Task 25, the molten rain:** R1 wins over R2 for a glob (6.5, not the plan's 4.5), and a per-cast budget
    (`RAIN_HITS` 5) keeps R2. No lying telegraphs: no aimed glob at a player at the budget, and a glob landing on one
    passes over it.
16. **Task 26, the tsunami:** the crest's whole pass decides, not its first tick (`TideTitan.crestPass`); one settle step
    (`TSUNAMI_SETTLE` 1) gives every pass at least 3 steps; standing above the crest counts as clearing it.
17. **Task 28, the crystals' cooldown:** a floor (`cooldownNeverShortened`) instead of an unpaced cooldown, so a slower
    pace still lengthens it; the gap counts from the last crystal gone, broken or expired (`EnderColossus.crystalsGone`).
18. **Task 28b, the repair's counterplay:** the damage that breaks the Sentinel's self-repair off counts the same health
    as the repair, `healBase()` (`SentinelConstruct.repairBreakShare()`). Since the final review it also counts what the
    safety net held back during the repair, as the poise does (item 5), so a tight net never makes the repair
    unbreakable (`SentinelConstructTests.repairBreaksOnWhatTheNetHoldsBack`).
19. **Task 29, levitation:** a bullet never lifts a creature that is already levitating, from any source; the hit still
    hurts and counts as a lift for the rest.
20. **Task 30, the stage-3 crowd:** a strict cap (`ADD_CAP` 6, the guards still on their way counted); a guard stepping
    out over it sends the youngest Riftling away.
21. **Task 31, the Sovereign:** a whole-blast budget for the Unmaking (`UNMAKING_HITS` 3, no circle at a creature at its
    budget); the black hole's core counts as damage over time, under one gate with the throne band (`DOT_GATE` 20).
22. **Task 32, the wraiths:** a wraith removed for good (killed, discarded) is untracked at once; an unloaded one keeps
    its slot for a grace; a returning one over the cap leaves.
23. **Task 33, the fit:** the Astral Seraph's health by the plan's step for a boss still outside ±20 %
    (`baseMaxHealth()` × 1.1.0 fight ticks / 2.0 fight ticks, to the nearest 50: 1200 → 1550; confirmed by the user on
    2026-12-04, decision 27); seeding the entities' UUIDs was tried and reverted (the fights still did not repeat); one
    full bench run decides every target and pin.
24. **The final review, evolution stages:** the gear score counts every item at stage I (`ArmorStages.asFirstStage`, a
    copy without the stage), so a stage's damage, armor and toughness never raise it. A stage is earned by kills
    (resonance, bosses above all), like the constellations, and spec §2 (line 86) leaves out what climbing the ladder
    earns; the Codex says so too. What is intrinsic to the gear still counts: its base stats, its enchantments and a full
    set's bonuses (fixed per set). The reference rows and the bench gear are at stage I, so no bench number moves
    (`GearScoreTests.scoreLeavesTheStagesOut`). A swap the player's own tick has not applied yet leaks nothing of the old
    item: the ids only items give (the base attack damage and speed, `ArmorStages.isStageModifier`) are dropped from the
    player's own modifiers (`aSwapNotYetAppliedNeverLeaksTheOldItem`).
25. **The final review, the defensive limits:** a cooldown that caps a defensive effect (a heal, a shield, an immunity)
    keeps its value under a faster pace; threats get faster. Spec §1 (line 39) keeps a cooldown that limits what its
    attack does at its own value, and these cooldowns cap the attack's uptime. The floor of item 17
    (`cooldownNeverShortened`) covers the three heals, the Colossus's `healing_crystals`, the Astral Seraph's
    `crystal_choir` and the Sentinel's `self_repair` (600 each), and the two shields, the Sentinel's `shield_drones`
    (700; immune while a drone lives, at most `SHIELD_MAX` 600 ticks) and the Magma Titan's `obsidian_shell` (600).
    Finale's 0.8 had let the choir, the repair and the shell come every 480 ticks and the drones every 560, sooner than
    a full-length shield of 600 ticks ends, so a shield could follow a shield with no opening. Relaxed still lengthens
    them (750, the drones 875); Standard is unchanged. No other attack gives a boss defensive uptime: the Seraph's
    pillar ward rises in its stage change (a scene, no cooldown); the Nebula Leviathan can be hurt while it burrows; a
    boss is untouchable only in a scene or while dying; the summons (`crystal_wardens`, `starspawn`, `wraith_call`) are
    held by their caps (`MAX_MINIONS`, `WRAITH_CAP`). `AttackPaceTests.cooldownFloorHoldsAtAnyPace` (`b1_pace_floor`)
    checks all five at every preset.
26. **Accepted after the final review, saves from before B1** (both transient, not changed):
    - a minion saved without a `BossType` uses the preset and the global options until it next sees its boss;
    - a Tide Titan trident still in flight in such a save hits as vanilla (it carries no mark).
27. **The user's decision of 2026-12-04, group health:** +20 % health per extra player under Standard, +15 % under
    Relaxed, +25 % under Finale (`scalePerPlayer` 0.5 → 0.2; `Preset.perPlayerFactor` Relaxed 0.7 → 0.75, Finale 1.2 →
    1.25, Standard 1.0), so 4 players give health ×1.45, ×1.6 and ×1.75 instead of ×2.05, ×2.5 and ×2.8. Asked with the
    bench's finding (a group's damage grows only about ×1.2, so 4-player fights lasted 1.9 to 2.5 times solo, 1.1.0
    alike); the user chose the recommended option, the coordinator set the Relaxed and Finale rows.
    - **Migration** (`ModConfig.migratePerPlayer`, a `ModConfigEvent.Loading`/`Reloading` handler registered in the
      mod's constructor): a stored `scalePerPlayer` equal to the old default 0.5 exactly moves to 0.2, once, and logs
      one INFO line; the marker `bosses.perPlayerMigrated` (set by the mod, false in every older file through FML's
      correction) records the check, so 0.5 set again later stays; any other value stays. The handler runs under FML's
      config lock and saves through the loaded config (`ILoadedConfig.save`). Renaming the key was rejected (it would
      drop deliberate values). `PerPlayerMigrationTests`: the rule, a 1.1.0 file, a preview file, other values, a new
      file, 0.5 set again, and the wiring on the live config.
    - **The bench rule:** a Standard 4-player median must lie within ×1.10 to ×1.50 of the Standard solo median of the
      same run (`BenchTests.check`, `GROUP_LOW`/`GROUP_HIGH`), instead of ±20 % of 1.1.0's 4-player length; the solo
      ±10 % target and ±20 % to 1.1.0 stay; `BASELINE_110`'s 4-player entries stay for information.
    - **Confirmed unchanged** at the same time, after the user saw the trade-offs: `POISE_SHARE` 0.09, not 0.08 (Task
      23), and the Astral Seraph's 1550 health, not 1400 to sit below the Nebula Leviathan (Task 33, item 23).
    - Numbers: "Group health (user decision, 2026-12-04)" at the end.

## Closing runs (Task 35)

At `9481db28` with the showcase steps. Four follow-ups came first, each green on its own:

- **The Tide Titan's whirlpool persists** (`000eb4dc`, LANE-GUIDE rule 20). Centred in `onStart`, it pulls and stings
  through its zone, so nothing reads the live target; the timings export has no persists field. It is the last link of
  `riptide_rush`, so no link waits on a target after it (the Sun Herald's `high_noon` already chains persisting links).
  `TideTitanTests.whirlpoolOutlivesItsTarget` (`tide_whirlpool_persists`): its target, a pig, is killed 2 ticks after
  the impact; the whirlpool runs on and draws in a player 8 blocks out on 37 ticks after that. Without `.persists()` it
  fails on the run ending, and, that check left out, on the pull (1 tick, at least 30 wanted).
- **Throne test fixtures** (`8b151afc`). The four tests that build a throne begun before the load
  (`throneSurvivesAReload` 333 ticks, `throneWithoutArenaChanges` 325, `ringsDueAfterALoadComeOneAtATime` 189,
  `throneLeavesAnOpenPitOneDeep` 350) failed when run alone: the first test of a narrow run begins at game time 59, so
  the start was negative, which the Sovereign reads as no throne. Each now has `setupTicks` of its `ago`, and
  `throneTag` refuses a start before game time 0 with a message naming `setupTicks`. Each passes alone; without its
  `setupTicks` the reload test fails on that message. (A throne started on the load would have dropped what these tests
  check: rings that came due while the Sovereign was away.)
- **`AttackSurvey.TAIL`**: no match in `docs/bosses2/` or `src/`.
- **The Unmaking's old total** (`9481db28`): the balance list in LANE-NOTES-empire.md points to the new 66.

Then:

- **`./gradlew build` and `./gradlew runData`**: both successful; `runData` changed nothing.
- **Strict UTF-8**: the 80 text files (`.java`, `.md`, `.json`, `.toml`, `.py`, `.txt`, `.mcmeta`) changed since
  `01c8745f` all decode; no byte order mark, no U+FFFD.
- **The full suite three times in a row**: "All 1383 required tests passed" each time (1382 at Task 33, plus the
  whirlpool test).
- **The bench once** (`-Pbench -PtestOnly='^bench_'`): "All 70 required tests passed" (60 fights, 10 surveys). 52 of
  the 60 medians equal run 3 of Task 33; eight differ by at most 1.2 %: Frost Finale solo 1082 → 1069, Storm Relaxed
  4p 923 → 933, Colossus Standard 4p 8093 → 8103 and Finale 4p 12353 → 12363, Herald Finale solo 6607 → 6594,
  Sovereign Standard solo 9207 → 9194, Standard 4p 17713 → 17723 and Finale 4p 24803 → 24813. Every Tide median is
  unchanged (the bench never loses a target during a whirlpool). No pin moved.
- **The showcase** (`-PshowcaseOnly='hud_b1_.*'`, `Showcase.b1Shots`), in `run/screenshots/`:
  - `ca_hud_b1_finale_chat.png`: "The Frost Titan adapts to your gear: health ×2.7, damage ×2.5" in the titan's cyan,
    the bar "Frost Titan ✦";
  - `ca_hud_b1_finale_chat_de.png`: "Der Frosttitan passt sich eurer Ausrüstung an: Lebenspunkte ×2,7, Schaden ×2,5",
    the bar "Frosttitan ✦";
  - `ca_hud_b1_shimmer.png`: the faint light-blue shell round the titan (red with its hurt flash), the bar without the
    star (Standard).

  A creative player's gear is not scored (Task 11), so the chat shots play in survival (resistance, the Ascendant set,
  the titan without AI) and the step after them gives creative mode back; they show the chat, which every other step
  hides. The Ascendant set's extra row of hearts overlaps the chat: the middle of the line in the English shot; in the
  German shot, where the line wraps, the second line, with the armor row over the first.
- **Left for a real client**: PHASE3.md's two "Confirm in a real client" items (walking out of the black hole and the
  gravity well; the solo Unmaking's empty fourth beat) and the Colossus's Riftling sent away over the cap (Task 30: a
  small rift and the rift sound where it stood). The tour's Unmaking shots aim at an armor stand, which a mob's hit
  never hurts, so its budget never fills and all four blinks come: a solo shot needs a target it can hurt that outlives
  three blasts.

## After the final review

At `208af43e`, with decisions 24 to 26 (`f396a436` the stages, `a40df5fd` the heal floors, `b84666f7` the repair's
break) and the review's minors:

- **The full suite twice**: "All 1385 required tests passed" both times (1383 plus
  `GearScoreTests.scoreLeavesTheStagesOut` and `SentinelConstructTests.repairBreaksOnWhatTheNetHoldsBack`); `runData`
  changed nothing.
- **The bench once** (`-Pbench -PtestOnly='^bench_'`): "All 70 required tests passed", every fight ends, no pin moved
  and no target was re-pinned. The heal floors (decision 25) act only where a choir or a repair would have come back
  sooner than 600 ticks: they move two medians, both under Finale at 4 players (fewer heals, shorter fights); the solo
  fights' medians, minima and maxima are unchanged:

  | Boss | Players | Standard | Finale before → after | Finale / Standard before → after |
  |---|---|---|---|---|
  | Astral Seraph | 1 | 2798, unchanged | 4007 → 4007 | 1.43 → 1.43 |
  | Astral Seraph | 4 | 6653, unchanged | 10123 → 9883 (−2.4 %; max 10873 → 10373) | 1.52 → 1.49 |
  | Sentinel Construct | 1 | 744, unchanged | 946 → 946 | 1.27 → 1.27 |
  | Sentinel Construct | 4 | 1439, unchanged | 2061 → 2001 (−2.9 %; max 2185 → 2150) | 1.43 → 1.39 |

- **No other row moved by more than 1.2 %.** Six moved by at most 1.1 %, within Task 35's noise: Storm Relaxed 4p
  933 → 923, Herald Standard solo 4800 → 4787, Sovereign Standard solo 9194 → 9207, Colossus Finale 4p 12363 → 12353,
  Leviathan Finale 4p 10553 → 10543, Sovereign Finale 4p 24813 → 24853. Every Standard ratio to 1.1.0 is unchanged at
  two decimals; the Sentinel's solo 744 (×1.19) stays under its limit of 752.4 (LANE-GUIDE §8).
- **The stages and the repair's break move nothing on the bench**, as expected: the bench gear is at stage I
  (decision 24), and the Sentinel's safety net holds nothing back at reference gear (netHeld 0.0000 in every row), so
  its repair's break counts the same as before (decision 18).

### Second round: the shields

At `40b39e05`, with the shields' floors (`6804c604`, decision 25), a swap not yet applied (`ffa5e6e0`, decision 24),
the stage contract for sub-project C (`1a4e5b4e`, LANE-GUIDE §3.12) and the Codex tip naming the gear's evolution
stages (`40b39e05`):

- **The full suite twice**: "All 1386 required tests passed" both times (1385 plus
  `GearScoreTests.aSwapNotYetAppliedNeverLeaksTheOldItem`); `runData` afterwards changed nothing.
- **The bench once**: "All 70 required tests passed", every fight ends, no pin moved and no target was re-pinned. The
  shields' floors move the Finale rows of the two bosses with a shield; their Standard rows are unchanged. Before is
  the first round's run above; the model is "Finale against Standard" (health and the armor formula alone):

  | Boss | Players | Standard | Finale before → after | Finale / Standard before → after | Model |
  |---|---|---|---|---|---|
  | Magma Titan | 1 | 1836, unchanged | 2265 → 2187 (−3.4 %) | 1.23 → 1.19 | 1.25 |
  | Magma Titan | 4 | 4073, unchanged | 6243 → 6023 (−3.5 %) | 1.53 → 1.48 | 1.50 |
  | Sentinel Construct | 1 | 744, unchanged | 946 → 946 (max 1063 → 975) | 1.27 → 1.27 | 1.25 |
  | Sentinel Construct | 4 | 1439, unchanged | 2001 → 1991 (−0.5 %) | 1.39 → 1.38 | 1.41 |

  The plan's band of 1.15 to 1.35 is for solo ratios: both solo ratios lie in it. At 4 players the health alone gives
  about 1.40 (1.25 × 2.8 / 2.5, Finale's 60 % per extra player against Standard's 50 %), and both 4-player ratios now
  sit at their models. The floor acts in the Magma Titan's solo Finale fights too, which run long enough for a shell to
  come back; the Sentinel's solo median did not move, only its longest fights.
- **Other rows.** The Frost Titan's Finale solo moved 1069 → 1056 (−1.2 %), a value it has had before (Task 33's run
  3): run order, it has no shield. Eight more moved by at most 1.1 %; the Standard ones are the Colossus at 4 players,
  8103 → 8143 (+0.5 %; its ratio to 1.1.0 1.07 → 1.08), and the Sovereign solo, 9207 → 9194. Every Standard ratio to
  1.1.0 stays within ±20 %; the Sentinel's solo 744 is unchanged.

## Group health (user decision, 2026-12-04)

Decision 27: +15 %, +20 % and +25 % health per extra player (Relaxed, Standard, Finale) instead of +35 %, +50 % and
+60 %, so 4 players give health ×1.45, ×1.6 and ×1.75 instead of ×2.05, ×2.5 and ×2.8. The bench once, at `8c6eb4d3`
(the code, the texts and the new 4-player rule):

```
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'
```

"All 70 required tests passed" (60 fights, 10 surveys): every fight ends, and the safety net held back nothing in any
of the 1092 fights. The full suite twice at `8c6eb4d3`: "All 1393 required tests passed" both times (1386 plus
`PerPlayerMigrationTests`' six and `TuningTests.perPlayerHealthByPreset`); `runData` afterwards changed nothing. The
migration itself ran on the test server's own `run/config/celestialascent-common.toml` (a file from before 2.0's
marker, holding 0.5): one INFO line, 0.5 → 0.2, the marker set.

*Before* is the second round's run above (`40b39e05`), the same bench with the old health per player. *Model* is the
health at 4 players over a group's damage, ×1.2 (the boss's hurt immunity: a hit every 10 ticks against a solo
sword's every 12).

### The 4-player fights

| Boss | Preset | 4 players before | After | Change | Min–max after | 4p / solo before | 4p / solo after | Model |
|---|---|---|---|---|---|---|---|---|
| Frost Titan | relaxed | 953 | 673 | −29.4 % | 663–673 | 1.70 | 1.20 | 1.21 |
| Frost Titan | standard | 1663 | 1063 | −36.1 % | 1053–1063 | 1.93 | 1.23 | 1.33 |
| Frost Titan | finale | 2493 | 1453 | −41.7 % | 1453–1463 | 2.36 | 1.34 | 1.46 |
| Tide Titan | relaxed | 1063 | 743 | −30.1 % | 743–743 | 1.70 | 1.19 | 1.21 |
| Tide Titan | standard | 1913 | 1183 | −38.2 % | 1183–1183 | 2.01 | 1.24 | 1.33 |
| Tide Titan | finale | 2843 | 1633 | −42.6 % | 1633–1643 | 2.37 | 1.36 | 1.46 |
| Storm Titan | relaxed | 933 | 643 | −31.1 % | 643–653 | 1.70 | 1.17 | 1.21 |
| Storm Titan | standard | 1693 | 1043 | −38.4 % | 1033–1043 | 2.06 | 1.27 | 1.33 |
| Storm Titan | finale | 2513 | 1453 | −42.2 % | 1443–1453 | 2.38 | 1.38 | 1.46 |
| Magma Titan | relaxed | 2023 | 1323 | −34.6 % | 1243–1393 | 1.69 | 1.10 | 1.21 |
| Magma Titan | standard | 4073 | 2203 | −45.9 % | 2103–2273 | 2.22 | 1.20 | 1.33 |
| Magma Titan | finale | 6023 | 3333 | −44.7 % | 3133–3533 | 2.75 | 1.52 | 1.46 |
| Sentinel Construct | relaxed | 787 | 555 | −29.5 % | 535–567 | 1.54 | 1.09 | 1.21 |
| Sentinel Construct | standard | 1439 | 897 | −37.7 % | 867–917 | 1.93 | 1.21 | 1.33 |
| Sentinel Construct | finale | 1991 | 1331 | −33.1 % | 1227–1415 | 2.10 | 1.41 | 1.46 |
| Ender Colossus | relaxed | 3913 | 2553 | −34.8 % | 2493–2573 | 1.68 | 1.10 | 1.21 |
| Ender Colossus | standard | 8143 | 4653 | −42.9 % | 4463–4783 | 2.36 | 1.35 | 1.33 |
| Ender Colossus | finale | 12363 | 7013 | −43.3 % | 6733–7283 | 2.69 | 1.53 | 1.46 |
| Astral Seraph | relaxed | 3383 | 2143 | −36.7 % | 2043–2143 | 1.95 | 1.24 | 1.21 |
| Astral Seraph | standard | 6653 | 3953 | −40.6 % | 3783–4123 | 2.38 | 1.41 | 1.33 |
| Astral Seraph | finale | 9883 | 5913 | −40.2 % | 5453–6153 | 2.47 | 1.48 | 1.46 |
| Nebula Leviathan | relaxed | 3513 | 2203 | −37.3 % | 2203–2203 | 2.04 | 1.28 | 1.21 |
| Nebula Leviathan | standard | 7103 | 4053 | −42.9 % | 4053–4073 | 2.53 | 1.44 | 1.33 |
| Nebula Leviathan | finale | 10553 | 6033 | −42.8 % | 6023–6053 | 2.78 | 1.59 | 1.46 |
| Sun Herald | relaxed | 5833 | 3753 | −35.7 % | 3753–3773 | 2.08 | 1.34 | 1.21 |
| Sun Herald | standard | 10193 | 6503 | −36.2 % | 6493–6533 | 2.13 | 1.36 | 1.33 |
| Sun Herald | finale | 14263 | 8913 | −37.5 % | 8903–8953 | 2.16 | 1.35 | 1.46 |
| Void Sovereign | relaxed | 10183 | 7173 | −29.6 % | 7163–7203 | 1.58 | 1.12 | 1.21 |
| Void Sovereign | standard | 17723 | 11333 | −36.1 % | 11323–11333 | 1.93 | 1.23 | 1.33 |
| Void Sovereign | finale | 24813 | 15493 | −37.6 % | 15483–15523 | 2.16 | 1.35 | 1.46 |

- **The check: every Standard 4p / solo lies in ×1.10 to ×1.50**, from 1.200 to 1.442: the Magma Titan 1.200, the
  Sentinel Construct 1.206, the Void Sovereign 1.231, the Frost Titan 1.235, the Tide Titan 1.243, the Storm Titan
  1.269, the Ender Colossus 1.346, the Sun Herald 1.358, the Astral Seraph 1.413, the Nebula Leviathan 1.442 (the
  `[BenchGroup]` lines). Nearest the edge: the Leviathan, 0.058 under ×1.50.
- **Under the model** (×1.33): the titans, the Sentinel and the Sovereign, by about the same factor as at +50 % (the
  Frost Titan 1.93 against the model's 2.08 then, 1.23 against 1.33 now: ×0.93), so part of a fight's length does not
  grow with the health. More staggers at 4 players help too (the Magma Titan 2 against 1, the Sovereign 6 against 4 in
  the median fights), and the Sentinel's repair heals a share of its health without the bonus (`healBase()`: 0.054 of
  its max health at 4 players against 0.100 solo).
- **Over it:** the bosses above the attribute cap with heavy armor, the Nebula Leviathan (1400), the Astral Seraph
  (1550, its choir too) and the Sun Herald (1600): more health is a bigger damage scale, which divides each hit before
  the armor, and vanilla's armor formula takes a larger share of a smaller hit ("Finale against Standard"). The Ender
  Colossus (1.35) adds its crystals and its adds, whose chores take 100 ticks for any group.
- **Relaxed and Finale are reported, not pinned** (they had no pin, so none was adapted). Relaxed 1.09 to 1.34 (the
  Sentinel 1.088 and the Colossus 1.096 under 1.10), Finale 1.34 to 1.59 (the Leviathan 1.59, the Colossus 1.53, the
  Magma Titan 1.52 over 1.50). **Finale / Standard at 4 players** against the model 1.37 (1.25 × 1.75 / 1.6): the
  Frost, Tide, Storm Titans, the Herald and the Sovereign 1.37 to 1.39; the Sentinel 1.48, the Leviathan 1.49, the
  Seraph 1.50, the Magma Titan and the Colossus 1.51 (the armor effect, the Magma Titan's shell and the heals, as solo).

### Standard at 4 players against 1.1.0 (information only now)

| Boss | 4 players after | 1.1.0 | Ratio after | Ratio before |
|---|---|---|---|---|
| Frost Titan | 1063 | 1683 | 0.63 | 0.99 |
| Tide Titan | 1183 | 1933 | 0.61 | 0.99 |
| Storm Titan | 1043 | 1713 | 0.61 | 0.99 |
| Magma Titan | 2203 | 3503 | 0.63 | 1.16 |
| Sentinel Construct | 897 | 1233 | 0.73 | 1.17 |
| Ender Colossus | 4653 | 7543 | 0.62 | 1.08 |
| Astral Seraph | 3953 | did not end | – | – |
| Nebula Leviathan | 4053 | 7133 | 0.57 | 1.00 |
| Sun Herald | 6503 | 10233 | 0.64 | 1.00 |
| Void Sovereign | 11333 | 17833 | 0.64 | 0.99 |

### The solo fights

25 of the 30 solo medians are unchanged; the solo fights have one player, so the health per player never applies.
Four moved by at most 0.2 % (the Sun Herald's Finale 6607 → 6594, the Void Sovereign's Relaxed 6438 → 6425, Standard
9194 → 9207 and Finale 11495 → 11508: their known spread). The Frost Titan's Finale moved 1056 → 1082 (+2.5 %): its
five fights fall into two clusters, 1056 with one stagger and 1082 with none, and the median has taken both before
(1082 in Task 33's run 3, 1069 in Task 35 and the first round, 1056 in the second round) with no change to the Frost
Titan: run order, the 4-player fights before it now being shorter ("After the balance pass", *Order dependence*). Every
Standard solo pin passes as before: the ten targets within 10 %, and every ratio to 1.1.0 unchanged at two decimals
(the Sentinel's 744 against its limit of 752.4).

## B2a: Ascension tiers

Plan: `docs/superpowers/plans/2026-12-04-endgame-b2a-ascension.md`. Spec: `docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md`, Part B2a.

### Anchors at the start of B2a

Base commit: `dd729e52` (the plan, on top of the spec `72a74324`; no code commit after `cd969a5c`). Full suite: `1395` tests.

All anchors match the plan's hints exactly (paths under `src/main/java/com/celestialascent/`).

| Symbol | File:line |
|---|---|
| `CelestialBoss.tuning()` | boss/CelestialBoss.java:2464 |
| `CelestialBoss.retune(` | boss/CelestialBoss.java:2477 |
| `CelestialBoss.updateScaling()` | boss/CelestialBoss.java:2522 |
| `CelestialBoss.damageFactor()` | boss/CelestialBoss.java:2508 |
| `canStart(BossAttack a, ...)` | boss/CelestialBoss.java:1110 |
| `canStart(BossCombo c, ...)` | boss/CelestialBoss.java:1119 |
| `cooldowns.put(ended.baseId()` | boss/CelestialBoss.java:1592 |
| `globalCooldown = BossTuning.pacedGap` | boss/CelestialBoss.java:1615 |
| `comboCooldowns.put(combo.id` | boss/CelestialBoss.java:1621 |
| `summonMinions`, `int room = Math.min(n, MAX_MINIONS ...` | boss/CelestialBoss.java:476, 480 |
| `MAX_MINIONS = 4`, `minionsEnabled()`, `minionCount()` | boss/CelestialBoss.java:422, 458, 541 |
| `refreshBarName()` | boss/CelestialBoss.java:2108 |
| `sendStage(ServerPlayer p, ...)`, `new BossStagePayload(` | boss/CelestialBoss.java:2130, 2133 |
| `new BossScenePayload(getId()` | boss/CelestialBoss.java:2079 |
| `die(DamageSource)` | boss/CelestialBoss.java:3116 |
| `dropFromLootTable` | boss/CelestialBoss.java:3200 |
| `addAdditionalSaveData` / `readAdditionalSaveData` | boss/CelestialBoss.java:3496 / 3526 |
| `customServerAiStep` | boss/CelestialBoss.java:1309 |
| `actuallyHurt` | boss/CelestialBoss.java:2779 |
| `int phase = boss.phase();` | boss/BossAi.java:306 |
| `registrar("7")` | core/Net.java:24 |
| `WALL_TICKS`, `WALL_FALLBACK_TICKS`, `SPIKE_LINGER`, `FREEZE_FALLBACK_TICKS` | titans/FrostTitan.java:89, 91, 98, 87 |
| `TIDE_TICKS`, `TIDE_FALLBACK_TICKS` | titans/TideTitan.java:120, 122 |
| `STATIC_TICKS` | titans/StormTitan.java:139 |
| `FIST_CRACK_TICKS`, `POOL_TICKS`/`POOL_PULSES`, `CRACK_FALLBACK_TICKS`, `int left = POOL_PULSES` | titans/MagmaTitan.java:123, 156, 213, 288 |
| `ADD_CAP`, `RIFT_TICKS` | empire/EnderColossus.java:234, 174 |
| `minionCount() < MAX_MINIONS` (gate) | empire/SentinelConstruct.java:508 |
| `minionCount() < MAX_MINIONS - 1` (gate) | stars/AstralSeraph.java:446, stars/NebulaLeviathan.java:486 |
| `WELL_TICKS` | stars/AstralSeraph.java:114 |
| `RIFT_TICKS` | stars/NebulaLeviathan.java:252 |
| `PATCH_TICKS`, `RAIN_FIRE_TICKS` | stars/SunHerald.java:110, 191 |
| `WRAITH_CAP`, `COLLAPSE_HOLD`, `THRONE_HOLD` | abyss/VoidSovereign.java:181, 194, 242 |
| `useItemOn` | titans/AltarBlock.java:62, boss/SummonAltarBlock.java:85, empire/ThroneBlock.java:37 |
| `useWithoutItem` (Pylon has no `useItemOn`); `serverTick` | empire/PylonBlock.java:131; 206 |
| `use(Level, Player, InteractionHand)` (two items) | abyss/AbyssItems.java:33, 76 |

Not in the plan's grep, but found for later tasks: `BossTuning`, `BossReference`, `GearScore` (with `afterArmor`, line 67) live in `boss/difficulty/`, not `boss/`; `Progress` is in `progress/Progress.java` (attachment `TYPE`, line 23). `AscendantAbilities` already uses `LivingIncomingDamageEvent`.

### Per-boss reinforcements

#### Tier III: earlier moves

**The mechanism.** Attacks are gated by stage through `BossAttack.phase(min)` / `phases(min, max)` (`allowedIn`, `usable`: `boss/BossAttack.java:80`, `:305`) and combos through `BossCombo.phase(min)` plus each link's window (`BossCombo.usable`, `boss/BossCombo.java:142`). The boss picks from what `canStart(a, target)` and `canStart(c, target)` allow (`CelestialBoss.java:1173`, `:1183`), and so do the AI's rules (`BossAi.checkRanged` and `antiAirAttack` through `canStart`; `antiAirAttack` also checks `a.allowedIn(...)` itself, `BossAi.java:309`). (Lines as of the B2a final fix.) So one method, `attackPhase()` (the stage the lists come from: from tier III on the next one, never past the last), passed instead of `phase()` in those three places gives the spec's rule exactly: in stage n the boss draws from the lists it would have in stage n + 1, an attack that ends with stage n (`phases(0, 1)`, a base its stage-3 variant replaces) is dropped with them, and the last stage is unchanged. Only the lists change: an attack's own behaviour, the stage's auras and ambient hazards, the stage-change minions and arena changes, and the global gap after an attack (12 or 6 ticks by stage) all follow the real stage. The bosses' own `canStart` paths (the Sovereign's shadow step, the Colossus's rift blink, the Seraph's gust, the Leviathan's burrow, the Herald's dawn blade) go through `canStart` too.

**Threats only: defences keep their real stage** (coordinator decision after the tier bench, 2026-12-06, the Task 21 fix).
- The rule: from tier III, earlier moves bring forward only attacks without a cooldown floor. A defence with a floor (`BossAttack.hasCooldownFloor`, `cooldownNeverShortened`: a heal, a shield, an immunity) keeps its real stage at every tier. This is the rage's rule ("threats get faster, defences don't", B1 decision 25) applied to stages.
- The five floored defences: the Magma Titan's obsidian_shell, the Sentinel Construct's shield_drones and self_repair, the Ender Colossus's healing_crystals, the Astral Seraph's crystal_choir.
- The code: `CelestialBoss.phaseFor(BossAttack)` is `phase()` for a floored attack and `attackPhase()` for any other. Both `canStart` methods go through it. A combo is gated as one unit (`phaseFor(BossCombo)`): by the real stage if any link is floored (`BossCombo.hasFlooredLink`), else by `attackPhase()`, and its first link is checked in the combo's stage. No combo of the ten has a floored link, so this is for future bosses and is tested on the test boss. The flying rule (`BossAi.antiAirAttack`) uses `phaseFor` too. No anti-air move is floored, so every anti-air move keeps `attackPhase()`. The fallback (`stageGated`) counts only threats: a boss gated only by a floored defence has no earlier moves to gain, so it gets the combo cooldown x0.8.
- The reason: Task 21's tier bench (below, "Tier bench"). The Seraph's crystal_choir, a floored self-heal, came into its stage 2 at tier III. The longer fights then met its 600-tick cooldown more often: a median of 1, 2, 4, 5 and 5 choirs a fight at tiers I to V, and a healed share of 0.120, 0.143, 0.304, 0.372 and 0.419 of its max health. Its tier IV fight stretched 1.225 and its tier V fight 1.259, over `STRETCH`'s 1.15. The Colossus's healing_crystals, gained in stage 1, showed the same pattern within the limit (1.057 at tier V).

**Each boss's case** (verified against each `registerAttacks` at `82d19ad0`; no boss overrides `phaseThresholds()`, all ten have three stages; every boss is gated by stage, so the spec's fallback, a combo cooldown x0.8 for a boss without stage gating (`comboPace`, `stageGated`), applies to none of the ten: it is implemented for future bosses and tested on the test boss):

Real stage index i gets, at tier III, the attacks and combos whose `minPhase` is i + 1, except the floored defences: those are marked "not gained early" below and keep their own stage.

| Boss | Gained in stage 1 (index 0) at tier III | Gained in stage 2 (index 1) at tier III | Notes |
|---|---|---|---|
| Frost Titan | blizzard, glacier_wall, avalanche | slam_triple (replaces slam: `slam` is `phases(0,1)`), absolute_zero (ultimate), shatter, combo glacial_shatter | `tripleSlam`'s last wave and ice_spikes leave frost spikes only in its real stage 3 (`phase() >= 2`); shatter on its own still needs frost (`hasFrost`); as glacial_shatter's last link in the real stage 2 it bursts only the frost of glacier walls (or their frost lines) standing then, else it hits nothing |
| Tide Titan | water_jet, bubble_prison, rising_tide, combo riptide_rush | tsunami (ultimate), undertow | rising_tide's height and trident_throw's count follow the real stage; `rising_tide` waits while a tide stands |
| Storm Titan | storm_dash (gap closer: the ranged rule then dashes instead of raising the ward in stage 1), chain_lightning, static_field, combo storm_surge | tempest (ultimate), eye_of_storm | sky strikes, rods and rain stay from the real stage 2 (`auraTick`, `onPhaseChange`) |
| Magma Titan | lava_pool, lava_geysers, combo magma_surge; not gained early: obsidian_shell (floored, keeps stage 2) | cataclysm (ultimate), molten_rain | the heat aura, cracks, streams and enrage follow the real stage |
| Sentinel Construct | charge (gap closer), combo siege_protocol; not gained early: shield_drones (floored, keeps stage 2) | overload (ultimate); not gained early: self_repair (floored, keeps stage 3) | pylons from the real stage 2; a minor-boss guard still raises no drones (`!minorBoss()`) |
| Ender Colossus | shulker_barrage, inversion, combo rift_ambush; not gained early: healing_crystals (floored, keeps stage 2) | gravity_well (ultimate), rift_storm | pillars and guards from the real stage changes |
| Astral Seraph | radiant_nova, feather_storm, crystal_wardens, combo falling_light | judgement_beam; not gained early: crystal_choir (ultimate, floored, keeps stage 3) | its pillars rise at the real stage 2 |
| Nebula Leviathan | star_rain, burrow_dive (gap closer; its hiding answer burrows in stage 1 too, `onTargetHidden` through `canStart`), starspawn, combo constrict | devour (ultimate), gravity_tide | the rim and rifts at the real stage 3 |
| Sun Herald | eclipse, sunspear_volley, solar_wind, combo high_noon | supernova (ultimate), heliacal_rise (gap closer: the ranged rule has it in stage 2) | the kindling (`auraTick`) by the real stage |
| Void Sovereign | wraith_call, collapse, void_chains, combo shadow_rend | unmaking (ultimate), abyssal_throne | wraith_call's count `2 + phase()` and the darkness aura follow the real stage |

No attack gained early needs state that only a stage change sets up: the Sentinel's pylons only zap, the Seraph's pillars only shield it, the Leviathan's rim and rifts and the Storm Titan's rods belong to no attack. None brings stage setup forward. Before the Task 21 fix one did: the Colossus's healing_crystals plans and raises its pillars itself when no stage change has (as for a Colossus loaded straight into stage 2), so at tier III its pillars could stand in stage 1. As a floored heal it now keeps its stage 2, where the stage change has raised them. Tests: `EarlierMovesTests` (`b2a_moves`, `b2a_moves_ai`); the defences' rule in `defencesKeepTheirStageWhileThreatsComeEarly` (per boss), `everyFlooredAttackKeepsItsRealStage` (all ten), `comboWithADefenceKeepsItsRealStage` and `bossGatedOnlyByADefenceGetsTheComboFallback` (the test boss).

#### Tier IV: more adds

**The mechanism.** Every strict add cap takes its number from `CelestialBoss.scaledCap(base)` = `activeTier().cap(base)`: x1.5 from tier IV on, rounded down (`AscensionTier.cap`; with `ascension.enabled = false` the active tier is I). Every gate derived from a cap scales with it. The strict-cap logic of B1 Tasks 30 and 32 stays exactly as it is, on the larger number: the pending guards count against the Colossus's cap, a guard arriving over it sends the youngest Riftling away, an unloaded wraith keeps its slot for its grace, and a returning wraith over the cap leaves. The spec's "pending-summon counts" are read as the counts the caps count (`guardsPending`, the wraiths missing within `WRAITH_GRACE`): they keep counting against the larger cap. The per-call wave sizes stay (coordinator decision 4).

| Cap | Where | Tiers I to III | Tiers IV and V | Used by |
|---|---|---|---|---|
| `CelestialBoss.MAX_MINIONS` | `summonMinions`'s room, through `maxMinions()` | 4 | 6 | every boss with a minion type: the four titans' minions, the Sentinel's drones, the Colossus's Riftlings (also under `ADD_CAP`), the Seraph's wardens, the Leviathan's starlings, the Herald's acolytes |
| `crystal_wardens` gate | `AstralSeraph`: `minionCount() < maxMinions() - 1` | 3 | 5 | at IV it calls with up to 4 alive (two more make 6) |
| `starspawn` gate | `NebulaLeviathan`: the same | 3 | 5 | as the wardens |
| `shield_drones` gate | `SentinelConstruct`: `minionCount() < maxMinions()` | 4 | 6 | a minor-boss guard still raises none |
| `EnderColossus.ADD_CAP` | its `summonMinions` override and `dismissSurplusRiftlings`, through `addCap()` | 6 | 9 | guards and Riftlings, `guardsPending` counted; the Riftlings alone still stop at `maxMinions()` |
| `VoidSovereign.WRAITH_CAP` | `wraith_call`'s check and count, `reportWraith`, through `wraithCap()` | 4 | 6 | wraiths, the missing ones within `WRAITH_GRACE` counted |

Unchanged on purpose: the per-call counts (`STAGE_MINIONS` {0, 2, 3}, `SHIELD_DRONES` 2, `WARDENS_SUMMONED` 2, `STARLINGS_SUMMONED` 2, the guards' `phase + 1`, the wraiths' `2 + phase()`), and what is no add: the Storm's static fields and chain links, the Leviathan's rift spots, the Colossus's rifts (a hazard, Task 10), its healing crystals and the Seraph's choir crystals (heals: defensive, B1 decision 25), the Tide's bubbles and tridents.

If a boss's tier drops mid-fight, which only the `ascension.enabled` toggle or a test can cause, new adds are refused (every cap reads `activeTier()` when it counts) and the extras stay until they die. Nothing culls them for the drop: B1's strict-cap rules go on as at any tier, on the smaller number (a guard that steps out over the Colossus's cap still sends the youngest Riftling away, and a forgotten wraith that comes back over the Sovereign's cap leaves).

**The Colossus's guards hit at its tier** (Task 23 fix, decision 5 below). A guard is a Sentinel Construct, a boss of its own type that keeps tier I as its own tier, and takes the Colossus's tier's damage only (`SentinelConstruct.damageFactor`, read at each hit), never its health or a reinforcement. At a tier IV Colossus under Standard a guard's charge of 12 hits for 21 (x1.75), and the guard keeps tier I's 300 health. A guard whose Colossus is not loaded hits at tier I. Pinned by `AscensionWiringTests` (`b2a_tier_guards`: the guards a tier IV and a tier I Colossus call in a real stage change, and a guard whose Colossus is not loaded).

Tests: `MoreAddsTests` (`b2a_adds`: the minion cap on every boss, the three summon gates, the Colossus's crowd, the Sovereign's wraith call and a returning wraith; `b2a_adds_dismiss`: the youngest Riftlings sent away over nine). B1's strict-cap tests (`BalanceTests.colossus*`, `sovereign*`, `MinionTests.minionCapHolds`, the Sentinel's, Seraph's and Leviathan's cap tests) run at tier I and pass unchanged.

#### Tier IV: longer hazards

Arena hazards and lingering zones last x1.5 (spec §1); the damage per pulse stays, so rule R3 (damage over time per second) is unchanged. There is no single place every duration goes through: `Hazard.start` takes its ticks from its caller, and most lingering things are hand-rolled (timed arena edits, entity sets with an expiry, the Magma pool's burn count). So the central place is one method, `CelestialBoss.hazardTicks(int)` = `activeTier().longer(ticks)` (x1.5 from tier IV on, rounded down; with `ascension.enabled = false` the active tier is I), and each boss routes its own lingering durations through it, each behind a small accessor (`wallTicks()`, `staticTicks()`, ...) that both the site and the test read. Excluded on purpose (they are no arena hazard or lingering zone): an attack's own windows and channels, the drawn effects of an attack, the warnings before a hit, the effects a hit leaves on a player (Wither, Darkness, Slowness, a Tide bubble's air drain: B1 keeps effects at their vanilla length), the defensive states (the Magma shell's `SHELL_TICKS`, the Sentinel's `SHIELD_MAX`, the Colossus's crystals' `CRYSTAL_LIFE`, the Seraph's choir's `CHOIR_TICKS`: heals and shields, B1 decision 25; the choir also sits at BalanceTests' quarter limit), the hazards on their own clocks that have no duration (the Storm's sky strikes and rods, the Sentinel's pylon zaps, the Herald's sun-fire burn clock), and what stands for the whole fight (frozen ground, rods, cracks, streams, pillars, the rim). The Magma Titan's burn clock (`BURN_CAP`) and the Void Sovereign's `DOT_GATE` stay as they are. Only the durations listed here scale (coordinator decision 5).

The four titans' lingering durations (a hazard's drawn effect and its pulse loop take the same scaled ticks; every pulse interval and every damage per pulse stays):

| Titan | Hazard | Constant | Accessor | Where it is consumed | Tier IV |
|---|---|---|---|---|---|
| Frost | glacier walls (timed edits, tag `FROST`) and their crystals | `WALL_TICKS` 600 | `wallTicks()` | `raiseWalls`: `arena().group(FROST, now + wallTicks())`, the crystals' `Fx2.wall` | 900 |
| Frost | frost line (a refused wall) | `WALL_FALLBACK_TICKS` 300 | `wallFallbackTicks()` | `frostLine`: its `Hazard.start` (pulse every 20), its ridge | 450 |
| Frost | stage-3 frost spikes (shatter's targets) | `SPIKE_LINGER` 120 | `spikeLinger()` | `spikeRing`, `spikeWave`: their spikes' expiry and walls | 180 |
| Frost | frost field (a refused freeze) | `FREEZE_FALLBACK_TICKS` 100 | `freezeFallbackTicks()` | `onPhaseChange`: its `Hazard.start` (pulse every 20) | 150 |
| Tide | the tide (timed edits, `tideUntil`) | `TIDE_TICKS` 600 | `tideTicks()` | `raiseTide`: `long until = now + tideTicks()` (both layers, the saved record and the orphan drain read that `until`) | 900 |
| Tide | tide field (a refused tide) | `TIDE_FALLBACK_TICKS` 200 | `tideFallbackTicks()` | `tideField`: both `Hazard.start` (pulse every 20) | 300 |
| Storm | static fields | `STATIC_TICKS` 200 | `staticTicks()` | `staticField`: `Hazard.start` (pulse every `STATIC_EVERY` 20, `STATIC_DAMAGE` 3), its disc, arcs and pulse loop | 300 |
| Magma | lava pool (burns on the burn clock) | `POOL_PULSES` 5 (and its backstop `POOL_TICKS + BURN_EVERY + 1` = 121) | `poolPulses()` | `lavaPool`: `Pool.left`, the backstop `Hazard.start(..., life, life, ...)` with `life = pulses x POOL_EVERY + BURN_EVERY + 1` | 7 burns (backstop 161) |
| Magma | magma_fist's crack (timed magma, tag `FIST_CRACKS`) | `FIST_CRACK_TICKS` 200 | `fistCrackTicks()` | the crack's `until`, its embers, its refused-line hazard | 300 |
| Magma | stage-2 crack fallback (a refused line) | `CRACK_FALLBACK_TICKS` 600 | `crackFallbackTicks()` | `runCracks`: `Hazard.start(this, line, fallback, fallback, ...)` | 900 |

R3 and the escapes: every titan hazard above keeps its pulse interval and its damage per pulse, so its damage per second is that of tier I (times the tier's damage factor, as every hit). The Magma Titan's pool, crack hazards and its magma underfoot still burn only on the one burn clock (`BURN_EVERY`, one summed hit per victim per pulse, `BURN_CAP` 6.5 unchanged); its magma keeps vanilla's escapes and the step record (`MagmaHotFloor.vanillaRefuses`, `lastStep`), which do not depend on how long the magma stands. A pool still goes after its last burn (now the seventh) or at its backstop; every scaled `Hazard` ends at its `until`, and timed arena edits end by themselves, also for attacks that persist.

The pool's total: at tier IV a pool lands 7 burns against 5 at tier I, so a player who stands in it all the time takes 7 x `POOL_DAMAGE` 5 = 35 instead of 25, before the damage factor. That is past the Magma Titan's R2 budget for one attack (`2.5 m` = 32.5), and stays so: R3 per second is unchanged (one burn per `BURN_EVERY`), R2's per-attack budget is a tier I rule, and the tiers scale every hit (spec §1: R1 to R3 hold at tier I).

Not lengthened (see above): the Tide's bubble (`BUBBLE_TICKS`, a trap on a player), its tridents' 80-tick cleanup, its sea storm, its whirlpool and tsunami (an attack's own channel and wave); the Storm's chain-link hops (the attack's own hop sequence), the rods (fight-long), the sky strikes (own clock); the Magma shell; the stage-2 cracks and stage-3 streams (fight-long), the heat aura (no duration). Note for the Storm Titan: tempest and eye_of_storm wait while a static field stands (`staticFieldStands`); at tier IV a field stands 300 ticks against static_field's 240-tick cooldown, so the ultimates wait somewhat more often (a field is picked about once every 770 ticks at its weight, so they still come: about 39 % of the time blocked against 26 %). Recorded as a risk, not changed.

The Frost Titan's walls don't stack from tier IV (Task 9 review, coordinator decision). At tier IV the walls stand `wallTicks()` = 900 ticks against glacier_wall's 500 cooldown, and a new spoke crossing a standing wall rises on its top (`LineWall.base` takes `ZoneGround.groundY` from the old wall's top): a stack 6 high that no one can cross. So from tier IV glacier_wall starts only while none of the titan's walls stand: `.when(!activeTier().longerHazards() || !wallsStand())`, where `wallsStand()` asks the arena for edits under the walls' tag `FROST` (the saved record, so after a reload too), as the Tide Titan's rising_tide waits while a tide stands (`!hasTide()`). Tiers I to III are unchanged: their walls stand 600 against the same cooldown, a 100-tick window in which a stack can still happen, left as it was. Shatter bursting the walls opens the gate too (the cooldown still applies).

The Empire, the Stars and the Void (Task 10; the same pattern: an accessor per duration, read once into a local where the zone, its drawn effect and its arena edits share it, or the same accessor at every spot, as the Herald's patches do):

| Boss | Hazard | Constant | Accessor | Where it is consumed | Tier IV |
|---|---|---|---|---|---|
| Sentinel Construct | none with a duration: its pylons stand all fight and zap on their own clock (`ZAP_EVERY`); `SHIELD_MAX` is a defence | – | – | – | – |
| Ender Colossus | rift_storm's rifts (they fire bullets until they close) | `RIFT_TICKS` 160 | `riftTicks()` | `openRifts`: `riftsUntil = now + riftTicks()` (saved; `riftTick` closes them at it, `showRifts` draws them for what is left) | 240 (about 15 bullets instead of 10) |
| Astral Seraph | radiant well (a refused pillar's stand-in) | `WELL_TICKS` 400 | `wellTicks()` | `radiantWell`: `Hazard.start(..., ticks, WELL_EVERY, ...)` and `wellSpec(at, ticks)` | 600 |
| Nebula Leviathan | nebula rifts (a refused rim's stand-in, renewed while all are gone) | `RIFT_TICKS` 600 | `riftTicks()` | `startRifts`: `Hazard.start(..., ticks, RIFT_EVERY, ...)` and `riftSpec(at, ticks)` | 900 |
| Sun Herald | stage sun-fire patches (kindled every `PATCH_EVERY` 600) | `PATCH_TICKS` 500 | `patchTicks()` | `kindle`: both `ignitePatch(..., patchTicks(), ...)` (not one local: each spot's `ignitePatch` call reads the same accessor as it ignites; within a patch, its timed edits' `until`, its fallback patch and its glow share that call's `ticks`) | 750 (they now overlap the next kindling) |
| Sun Herald | heliacal_rise's rain patches | `RAIN_FIRE_TICKS` 160 | `rainFireTicks()` | `glob`: `ignitePatch(at, RAIN_FIRE_RADIUS, rainFireTicks(), ...)` | 240 |
| Void Sovereign | collapse pits (timed edits, tag `collapse`) | `COLLAPSE_HOLD` 200 | `collapseHold()` | `caveIn`: `until = now + collapseHold()`, `collapseFx`'s pit | 300 |
| Void Sovereign | abyssal_throne (rings crumble and come back; `THRONE_SPAN` 541 ticks from impact to the tick after the last ring is back) | `THRONE_HOLD` 40 within `THRONE_SPAN` 541 | `throneHold()` | `ringRestoreAt`: the hold with every ring down (`throneEnd`, the reschedule after a load and the trenches' drawing all read `ringRestoreAt`) | hold 310, the throne 811 |

The throne keeps every beat a player reads (each ring's warning, crumble and return): only the hold with all rings down grows, by what makes the whole throne last x1.5 (`throneHold()` = `THRONE_HOLD + hazardTicks(THRONE_SPAN) - THRONE_SPAN` = 40 + 811 - 541 = 310). The tier is read before the throne's record on a load (`CelestialBoss.readAdditionalSaveData` runs first), so a saved throne resumes on its own tier's schedule. Its respite after a throne is kept at tier I's from tier IV on (below). Its band's damage (8 per pulse through `dotStrike`, `DOT_GATE` 20) is unchanged, so R3 holds per second; the black hole (24 a cast) is the attack's own channel and unchanged. While the throne runs, a collapse caves nothing in and void_chains waits off the safe disk (`chainsLeaveAnAnswer`): both a little more often at tier IV. The collapse's cooldown (180, paced 144 under Finale) was already shorter than its pits (200), and `crumble` refuses the floor of an open pit, so longer pits only mean more open ground at once. The Colossus's rift_storm keeps its cooldown (400) longer than its rifts (240) and `.when(rifts.isEmpty())`; every bullet still goes through `bulletHit`, so `LEVITATION_REST` holds per creature, and gravity_well (an attack's own channel) is unchanged. The Herald's stage patches overlap the next kindling by 150 ticks; `patchSpots` keeps new patches off burning cells, and its burn clock still burns a victim once a pulse however many cells it touches. The Leviathan's rifts are renewed all stage 3 long anyway: at tier IV they are renewed every 900 ticks instead of 600.

The throne's respite (Task 10 fix, coordinator decision; made exact and rage-aware in Task 11): **from tier IV on, the respite after a throne (from its end to the earliest start of the next) is tier I's at the same pace; tiers I to III are unchanged.** The throne starts on the attack's impact (attack tick 30 of a 50-tick attack); the attack ends after its last tick (49), `duration - impactTick - 1` = 19 game ticks later, where `finishAttack` writes its cooldown, which runs down while the throne runs, so the respite was `cooldownAt(pace) + 19 - span`. At tier IV the span is 811, not 541: 270 ticks less respite, and under Finale none at all.

| Tier | Preset | Rage | Respite before (`cooldownAt(pace) + 19 - span`) | Respite now |
|---|---|---|---|---|
| I | Standard | – | 378 | 378 (unchanged) |
| I | Finale | – | 198 | 198 (unchanged) |
| IV | Standard | – | 108 | 378 |
| IV | Finale | – | about 0 (only `.when(!throneRunning())` held the next throne back) | 198 |
| V | Finale | – | about 0 | 198 |
| V | Finale | rage | about 0 | 54 (the rage's pace: `cooldownAt(0.8 x 0.8)` = 576, less 522) |

How: on the tick the throne ends, `throneTick`'s end branch (from `passiveTick`, before the AI picks an attack that tick; not the attack's `onEnd`, whose cooldown `finishAttack` writes right after it) calls `keepThroneRespite`, gated on `activeTier().longerHazards()`. It raises the throne's cooldown to `throneRespite()` = `throneCooldownAt() - (THRONE_SPAN - (duration - impactTick - 1))` = `cooldownAt(pace) - 522`, less the ticks that tick came late (`now - throneEnd()`: a scene or a reload held the throne's tick past its end), and never lowers it. `throneCooldownAt()` is `CelestialBoss.cooldownAfter(attack)`, the one helper `finishAttack` stores every attack's cooldown with (Task 11): the tuning's pace, in tier V's rage x0.8 (the throne is a threat, no floor), so the respite follows the rage. The cooldowns are not saved: after a reload the throne's is 0 until its end, so a throne that ends after a reload still gets its respite.

Measured (`LongerHazardsTests`): a real tier I throne's cooldown is 900 as its attack ends and has exactly 378 left when the throne ends 522 ticks later, so tier I's real respite is 378 under Standard (by the same count 198 under Finale), and from tier IV the respite is exactly that. (The Task 10 fix counted `duration - impactTick` = 20, the impact's own tick included, and gave 379 and 199 from tier IV; Task 11 made the offset exact.) The gate keeps tiers I to III as they were: without it, a throne that ends after a reload (its cooldown 0) would get a respite there too.

Not lengthened: the Colossus's healing crystals (`CRYSTAL_LIFE`, a heal, and its floored cooldown), its pillars (fight-long); the Seraph's pillars (fight-long), its choir (a heal: `CHOIR_TICKS`, BalanceTests' quarter limit); the Leviathan's rim (fight-long); the Herald's burn clock (`SUN_FIRE_EVERY`, R3) and its arena heat (`heatSpec`, drawn until the next kindling, no hazard); the Sovereign's black hole (the attack's own channel) and its throne band's gate; every ring's warning (`THRONE_WARN`), beat (`THRONE_STEP`) and return (`THRONE_RESTORE_EVERY`).

Tests: `LongerHazardsTests` (`b2a_hazards`: every titan duration at tiers III and IV through its accessor; the Magma Titan's lava pool at tier IV, seven burns left as it wells up, its backstop 161; `frostWallsWaitForTheirWallsFromTierFour`: the walls' arena group, read from the saved arena record, ends 900 ticks after they rise, and glacier_wall cannot start at tier IV while they stand, can once they are gone, and can at tier I with them standing; `b2a_hazards_storm`, a batch of its own: the Storm Titan's static field as it plays at tier IV, 300 ticks, still standing and drawn past tier I's 200, gone with its drawn effects after 300; `empireStarsAndVoidDurationsAtTierFour`: every Task 10 duration at tiers III and IV, the throne's span 541 and 811, its hold 40 and 310, the rings' beat unchanged; `colossusRiftsLastLongerAtTierFour`: rift_storm's rifts at tier IV still open 200 ticks on, closed by 250; the throne's respite, each with a Sovereign loaded with a throne that ends 10 ticks on (setupTicks 811 or 541, no ring crumbled: nothing breaks or hurts): `throneRespiteAtTierFourIsTierOnes` 108 raised to 378 under Standard, `throneRespiteAtTierFourUnderFinale` 0 raised to 198, `throneRespiteInRageFollowsTheRagePace` at tier V in rage (loaded with it) under Finale 0 raised to 54, `throneRespiteBelowTierFourIsLeftAlone` at tier III after a reload 0 left at 0, `throneRespiteAtTierOneIsWhatItsCooldownLeaves` a real tier I throne's cooldown, 900 as its attack ends, has exactly 378 left at the throne's end, and a tier I end leaves that unchanged). Every titan, Colossus, Star and Sovereign test runs at tier I, where each accessor returns its constant.

#### Tier V: the rage

The rage (spec §1): the first time health drops below 25 % at tier V, once (it never ends), a sound and particles, the boss bar red (the vanilla bar's colour here; the custom bar's fill in Task 12), and from then on threats come 20 % faster. Where the pace is applied: `finishAttack` stores each attack's cooldown, the gap after an attack is `BossTuning.pacedGap(base, pace)`, and a combo's cooldown is written in `finishCombo` (`comboPace`, Task 7). In rage the threats take `tuning().attackPace() x 0.8` (`AscensionTier.threatPace`); an attack with a floored cooldown (`BossAttack.hasCooldownFloor`: the heals and shields of B1 decision 25) keeps `cooldownAt(tuning().attackPace())`, so under Relaxed it stays at 750 rather than dropping to 600 (`AscensionTier.cooldownAfter`). `BossTuning.pacedGap` keeps its floor: never below 20 ticks, never a shorter gap shortened, so the 12- and 6-tick gaps of stages 2 and 3 stay. The Colossus's `crystalsGone` re-arms its floored crystals with `cooldownAt(tuning().attackPace())`: unchanged, as it should be. Health can drop below a quarter in `actuallyHurt` (a hit) or otherwise (a command): both call sites check.

How (`CelestialBoss`):

- `rage` (saved as "Rage") is set once by `updateRage()`, from `actuallyHurt` after the health is taken and from every AI step after the stage check: at tier V (`ascensionTier`, then the config's switch through `activeTier()`, read last, so a boss below tier V never reads it there), alive, health below `AscensionTier.RAGE_SHARE` of its max. It plays `Rage.start` (a ravager's roar, a ring of red dust at its feet, angry sparks above it), turns the vanilla bar red and resends the bar's state (`syncBar`; the payload's rage flag comes in Task 12). Once begun the first check returns: a heal above a quarter, a retune and a reload all keep it.
- `rage()` = begun and the active tier still V: with `ascension.enabled = false`, or a tier set below V afterwards (tests, the bench), a begun rage does nothing, and `refreshBarColor()` (on `setAscensionTier` and on a load) gives the bar its own colour back.
- `cooldownAfter(attack)` = `AscensionTier.cooldownAfter(a, tuning().attackPace(), rage())`: the one expression `finishAttack` stores every attack's cooldown with, and the Void Sovereign's throne respite reads (`throneCooldownAt()`, so the respite follows the rage: 54 under Finale in rage, see the throne's respite above). `threatPace()` = `AscensionTier.threatPace(tuning().attackPace(), rage())` paces the gap after an attack and `comboPace()` (which multiplies the tier III fallback, `FALLBACK_COMBO_PACE`, on top for a boss no stage gates: none of the ten).
- If the rage begins while a throne runs, the Void Sovereign's respite at the throne's end is worked out at the rage's pace (`throneCooldownAt()` reads `cooldownAfter` as the throne ends), and as the respite never lowers a cooldown, a longer one carried over from the throne's attack (stored at the pace before the rage as the attack ended) is kept.
- No health or damage list is read per hit or tick: the paces come from the cached `tuning()` (Task 5) and the flag; `updateRage` reaches the config's switch (`ascension.enabled`, a boolean) only at tier V below a quarter of its health. With `ascension.enabled = false` a tier V boss below 25 % reads that switch on each AI step and each hit; that is cheap.

| Preset (pace) | A threat (meteor, 110) | A defence (obsidian_shell, 600, floored) | Gap after an attack, stage 1 (20) | Stages 2 and 3 (12, 6) | A combo (200) |
|---|---|---|---|---|---|
| Relaxed (1.25) | 138, in rage 110 | 750, in rage 750 | 25, in rage 20 | 15 and 8, in rage 12 and 6 | 250, in rage 200 |
| Standard (1.0) | 110, in rage 88 | 600, in rage 600 | 20, in rage 20 (the floor) | 12 and 6 (never shortened) | 200, in rage 160 |
| Finale (0.8) | 88, in rage 70 | 600, in rage 600 | 20, in rage 20 | 12 and 6 | 160, in rage 128 |

Tests: `RageTests` (`b2a_rage`: every boss at tier IV below a quarter has no rage, at tier V the next hit starts it and turns the bar red; it stays when healed, is saved and loaded with its red bar; the AI step starts it after health set without a hit; the Magma Titan's meteor 88 and gap 20 in rage at Standard, 110 and 20 under Relaxed, its floored shell 600 and 750; the test boss's combo 200, in rage 160). `LongerHazardsTests.throneRespiteInRageFollowsTheRagePace` (the throne's respite at the rage's pace). B1's `AttackPaceTests` run at tier I, without rage: unchanged.

### The one-shot cap

The cap is the largest hit before armor (after the world's difficulty) that a player in the boss's reference gear takes
down to 16 (80 % of 20): `OneShotCap.preArmorCap`, through `GearScore.afterArmorAndProtection` (vanilla's armor
formula `afterArmor`, then Protection IV x4: 16 points).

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

### Tier bench

The tables and notes up to "After the Task 21 fix" are Task 21's run, before the fix that keeps floored defences in
their real stage ("Tier III: earlier moves"). "After the Task 21 fix" re-measures with it. "After the Task 23 fix"
re-measures the Ender Colossus with its guards hitting at its tier (decision 5).

Run on `84e3c4ad` with Task 21's changes (committed with this section in `5d2e6bcd`). Following the coordinator's
amendment, the 40 tier tests and B1's ten Standard solo tests share one Gradle run, so tier I is also measured in
the same run. The tier V survey ran after it:

```
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_(tier_|fight_[a-z_]+_standard_1:)'
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_survey_tier5_'
```

The first run took 7 minutes 24 seconds for its 50 tests, and the survey 30 seconds for 10 tests. Both are far under
the plan's guess (15 to 30 and 15 minutes): the test server sprints.

**Setup.**
- Standard, solo.
- The boss's reference gear at the stage a player realistically has (`AscensionBenchTests.gearStage`): stage II at
  tier II, stage III at tiers III to V until sub-project C adds stages IV and V.
- The stage is set through each evolving item's real `STAGE` component (`BenchCompat.stageGear`). Weapons and
  ArmorStages add its bonuses as item modifiers: +1 / +2 weapon damage, and per armor piece +1 / +2 armor and
  +0.5 / +1 toughness. `AscensionBenchTests.tierPresetStagesTheGear` pins this.

**Reading the tables.**
- Medians are in ticks the boss can be hurt: 5 fights per test, 49 for the Sentinel, the Colossus and the Seraph.
- *I (target)* is each boss's target length (`BossReference`), the tier I the check compares against.
- *I (run)* is the Standard solo median of this same run. B1's pins on it all passed: within 10 % of the target and
  within ±20 % of 1.1.0.
- *V/I* is the spec's goal, at most x1.5 with realistic gear. It is recorded, not checked, until a stage V exists
  (`AscensionBenchTests.goalChecked`); C re-measures.
- Every tier must stay within x1.15 of its health factor (`STRETCH`).

| Boss | I (target) | I (run) | II | III | IV | V | V/I | V/I (run) | Goal |
|---|---|---|---|---|---|---|---|---|---|
| Frost Titan | 860 | 861 | 1030 | 1186 | 1368 | 1550 | 1.80 | 1.80 | missed (recorded) |
| Tide Titan | 960 | 952 | 1147 | 1329 | 1524 | 1732 | 1.80 | 1.82 | missed (recorded) |
| Storm Titan | 820 | 835 | 913 | 965 | 1095 | 1238 | 1.51 | 1.48 | missed (recorded) |
| Magma Titan | 1840 | 1706 | 1862 | 1979 | 2356 | 2850 | 1.55 | 1.67 | missed (recorded) |
| Sentinel Construct | 740 | 744 | 830 | 967 | 1169 | 1323 | 1.79 | 1.78 | missed (recorded) |
| Ender Colossus | 3460 | 3457 | 3800 | 4443 | 5489 | 6585 | 1.90 | 1.90 | missed (recorded) |
| Astral Seraph | 2800 | 2798 | 3461 | 4371 | 5489 | 6347 | 2.27 | 2.27 | missed (recorded) |
| Nebula Leviathan | 2820 | 2811 | 3266 | 3643 | 4358 | 5099 | 1.81 | 1.81 | missed (recorded) |
| Sun Herald | 4800 | 4787 | 5606 | 6295 | 7309 | 8219 | 1.71 | 1.72 | missed (recorded) |
| Void Sovereign | 9200 | 9207 | 10299 | 11196 | 12821 | 14459 | 1.57 | 1.57 | missed (recorded) |

The stretch, the number `STRETCH` checks, at most 1.15: each tier's median over the target, divided by its health
factor (the `stretch=` of the `[BenchTier]` lines). Bold: over the limit.

| Boss | II (x1.2) | III (x1.4) | IV (x1.6) | V (x1.8) |
|---|---|---|---|---|
| Frost Titan | 0.998 | 0.985 | 0.994 | 1.001 |
| Tide Titan | 0.996 | 0.989 | 0.992 | 1.002 |
| Storm Titan | 0.928 | 0.841 | 0.835 | 0.839 |
| Magma Titan | 0.843 | 0.768 | 0.800 | 0.861 |
| Sentinel Construct | 0.935 | 0.933 | 0.987 | 0.993 |
| Ender Colossus | 0.915 | 0.917 | 0.992 | 1.057 |
| Astral Seraph | 1.030 | 1.115 | **1.225** | **1.259** |
| Nebula Leviathan | 0.965 | 0.923 | 0.966 | 1.005 |
| Sun Herald | 0.973 | 0.937 | 0.952 | 0.951 |
| Void Sovereign | 0.933 | 0.869 | 0.871 | 0.873 |

- **48 of 50 passed.**
  - `STRETCH` fails for the Astral Seraph at tier IV: x1.96 of tier I, against the x1.84 its x1.6 health allows.
  - It fails at tier V too: x2.27 against x2.07.
  - Its tier III passes narrowly (1.115).
  - Nothing was tuned (coordinator decision 13 and the amendment): the coordinator and the user decide.
- **The Seraph's cause is its choir, a heal.**
  - Each choir crystal heals `CHOIR_HEAL` (0.0055 of the tiered max health, `healBase()`) a second, until the
    bench's chore breaks it 100 ticks after it rose: 3 x 0.0055 x 5 = 0.0825 a choir.
  - That heal is a share of max health, so it grows with the tier's health and costs no stretch by itself. What adds
    stretch is the number of choirs:
    - from tier III the choir comes a stage early (earlier moves: stage 2 gains crystal_choir);
    - a longer fight meets its 600-tick floored cooldown (B1 decision 25) more often.
  - Its adds stay flat. The wardens' cap of 6 from tier IV is hardly reached, since the chores kill them after 100 ticks.
  - The heals alone account for the stretch: its health factor x (1 + healed), over tier I's 1 + 0.120, gives the
    model column below.
  - The stage III gear's extra damage (+2 on the Imperial sword, about x1.15) is taken back by the armor effect of a
    larger damage scale ("Finale against Standard"). The Nebula Leviathan shows this: the same reference armor, no
    heals, and 1.005 of its health at tier V.

  | Seraph | Median | Choirs (median, range) | Healed (mean share) | Most adds at once (mean) | (1 + healed) over tier I | Model | Measured |
  |---|---|---|---|---|---|---|---|
  | I | 2798 | 1 (0–2) | 0.120 | 3.37 | 1 | 1 | 1 |
  | II | 3461 | 2 (0–3) | 0.143 | 3.45 | 1.021 | 1.225 | 1.236 |
  | III | 4371 | 4 (1–5) | 0.304 | 3.24 | 1.165 | 1.630 | 1.561 |
  | IV | 5489 | 5 (2–6) | 0.372 | 3.41 | 1.226 | 1.961 | 1.960 |
  | V | 6347 | 5 (2–8) | 0.419 | 3.43 | 1.267 | 2.281 | 2.267 |

- **The Ender Colossus at tier V** stretches 1.057, next after the Seraph and inside the limit. The same mechanisms
  act, more weakly:
  - its healing crystals (a floored heal, gained in stage 1 from tier III) heal a mean of 0.105, 0.113, 0.176, 0.219
    and 0.251 of its max health at tiers I to V;
  - from tier IV it has 8 adds at once instead of 6.
- **The gear check.** In each of the run's 910 fights the gear scaling ended at x1.00 for health and damage, the
  safety net held back nothing, and the fight ended. The stages raise the players' damage and armor, never the gear
  score.
- **The Frost and Tide Titans** have netherite reference gear: no item evolves, so their tiers are fought with stage I
  gear and their fights grow exactly with their health (x1.20 to x1.80). For the Storm Titan only its Titan sword
  evolves.
- **The tier V goal is missed (recorded) by all ten**: from x1.51 (the Storm Titan) to x2.27 (the Seraph); x1.48 to
  x2.27 against this run's tier I. With stage III gear no boss meets it. Nearest come the Storm Titan (1.51), the
  Magma Titan (1.55) and the Void Sovereign (1.57).
- **The Magma Titan's tier I** came out at 1706 in this run, against its target of 1840: −7.3 %, inside B1's 10 % pin.
  Its five fights spread from 1628 to 1823, and its target came from a run whose median was 1836: order dependence
  ("After the balance pass"). So its ratios to the target are lower than its ratios to this run's tier I: at tier V,
  1.55 against 1.67.
- **Changes since the plan, in these numbers** (amendment 2):
  - from tier IV the Frost Titan raises no new glacier wall while its walls stand;
  - the Void Sovereign's throne respite equals tier I's at the same pace;
  - shields and heals keep their floored cooldowns (B1 decision 25);
  - the one-shot cap.

  None reads as a regression: at tier V the Frost Titan's stretch is 1.001 and the Void Sovereign's 0.873.
- **Order.** The 50 new bench batch names (`bench_tier_*`, `bench_survey_tier5_*`) change the runner's order of a full
  `-PtestOnly='^bench_'` run ("Order dependence", the third lead). A later full run may therefore move B1's medians
  within their known spread.

**After the Task 21 fix (defences keep their stage).** The coordinator decided that from tier III, earlier moves bring
forward only threats: floored defences keep their real stage ("Tier III: earlier moves"). The first run above again
(the 40 tier tests and B1's ten Standard solo tests), on `5d2e6bcd` plus the fix (committed as `20c3a068`):

```
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_(tier_|fight_[a-z_]+_standard_1:)'
```

- **All 50 passed** in 7 minutes 4 seconds. The tier V survey was not run again: nothing about the cap changed.
- **The Astral Seraph is inside `STRETCH` at every tier**: 1.030, 0.982, 1.086 and 1.117. Its tier V fight is x2.01 of
  tier I, down from x2.27.
- **The Ender Colossus** is lower from tier III: 0.991 at tier V, down from 1.057.
- **The Sentinel Construct and the Magma Titan** also lost defences that came a stage early (shield_drones and
  self_repair, obsidian_shell). The Sentinel is lower at tiers III to V, the Magma Titan at III and V (IV the same).
- **The check on every fight** held, as before: in all 910 fights the gear scaling ended at x1.00 for health and
  damage, the safety net held back nothing, and every fight ended. B1's tier I pins passed.

The stretch (a tier's median over the target, divided by its health factor; at most 1.15), as before / after, for
every boss with a changed row. Bold: over the limit.

| Boss | II (x1.2) | III (x1.4) | IV (x1.6) | V (x1.8) | V/I |
|---|---|---|---|---|---|
| Astral Seraph | 1.030 / 1.030 | 1.115 / 0.982 | **1.225** / 1.086 | **1.259** / 1.117 | 2.27 / 2.01 |
| Ender Colossus | 0.915 / 0.915 | 0.917 / 0.859 | 0.992 / 0.929 | 1.057 / 0.991 | 1.90 / 1.78 |
| Sentinel Construct | 0.935 / 0.935 | 0.933 / 0.920 | 0.987 / 0.904 | 0.993 / 0.926 | 1.79 / 1.67 |
| Magma Titan | 0.843 / 0.849 | 0.768 / 0.753 | 0.800 / 0.800 | 0.861 / 0.794 | 1.55 / 1.43 |
| Frost Titan | 0.998 / 0.985 | 0.985 / 0.996 | 0.994 / 0.994 | 1.001 / 1.001 | 1.80 / 1.80 |
| Void Sovereign | 0.933 / 0.933 | 0.869 / 0.870 | 0.871 / 0.873 | 0.873 / 0.871 | 1.57 / 1.57 |

The medians in ticks, before / after:

| Boss | I (run) | II | III | IV | V |
|---|---|---|---|---|---|
| Astral Seraph | 2798 / 2798 | 3461 / 3461 | 4371 / 3851 | 5489 / 4865 | 6347 / 5632 |
| Ender Colossus | 3457 / 3457 | 3800 / 3800 | 4443 / 4163 | 5489 / 5142 | 6585 / 6174 |
| Sentinel Construct | 744 / 731 | 830 / 830 | 967 / 953 | 1169 / 1070 | 1323 / 1234 |
| Magma Titan | 1706 / 1706 | 1862 / 1875 | 1979 / 1940 | 2356 / 2356 | 2850 / 2629 |
| Frost Titan | 861 / 861 | 1030 / 1017 | 1186 / 1199 | 1368 / 1368 | 1550 / 1550 |
| Void Sovereign | 9207 / 9194 | 10299 / 10299 | 11196 / 11209 | 12821 / 12847 | 14459 / 14420 |

The other four bosses (Tide, Storm, Nebula Leviathan, Sun Herald) came out tick for tick the same.

- **What the fix moved.** Only tiers III to V of the four bosses with floored defences, the Seraph, the Colossus, the
  Sentinel and the Magma Titan, can change through it.
- **Run noise.** The other changes are run noise, of the size B1 knows ("Order dependence"):
  - tier I and tier II have no earlier moves;
  - the Frost Titan and the Void Sovereign have no floored attack.

  They move by 13 to 39 ticks, under 2 %. So does the Seraph's tier II healed share (0.143 / 0.138, one fight's choir).
- **The Seraph's choirs.** Its crystal_choir now comes only in its real stage 3. The median count a fight drops from
  4 / 5 / 5 to 2 / 3 / 3 at tiers III to V:

  | Seraph | Median | Choirs (median, range) | Healed (mean share) |
  |---|---|---|---|
  | I | 2798 / 2798 | 1 (0–2) / 1 (0–2) | 0.120 / 0.120 |
  | II | 3461 / 3461 | 2 (0–3) / 2 (0–3) | 0.143 / 0.138 |
  | III | 4371 / 3851 | 4 (1–5) / 2 (0–3) | 0.304 / 0.163 |
  | IV | 5489 / 4865 | 5 (2–6) / 3 (1–4) | 0.372 / 0.202 |
  | V | 6347 / 5632 | 5 (2–8) / 3 (2–4) | 0.419 / 0.231 |

  - Choirs are counted from the healed share, at 0.0825 a choir.
  - What stretch is left at tiers IV and V (1.086, 1.117) is the choir in its own stage, met more often by the longer
    fight: 3 choirs against tier I's 1.
  - The model of Task 21 still fits. At tier V: x1.8 x (1 + 0.231) / (1 + 0.120) = 1.98, measured 2.01.
- **The Colossus's healing crystals** now come only from its real stage 2. They heal a mean of 0.107, 0.141 and 0.174 of
  its max health at tiers III to V, down from 0.176, 0.219 and 0.251. Its 8 adds at once from tier IV stay.
- **The Sentinel** raises no shield drones in its stage 1 and makes no self_repair in its stage 2 any more. Its healed
  share stays at about 0.1 (0.100, 0.100, 0.098).
- **The Magma Titan** raises no obsidian shell in its stage 1 any more.
- **The tier V goal** is still missed (recorded) by nine of ten. The Magma Titan now meets it against its target:
  x1.43, met (recorded). Against this run's tier I (1706, see above) that is x1.54. The Seraph is the farthest at
  x2.01.

**After the Task 23 fix (the guards hit at the tier).** The Colossus's guards now take its tier's damage (decision 5).
The Colossus's four tier tests and its Standard solo test ran again on `fefb4561` with the fix, then once more with
the fix's hook taken out (the control):

```
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_(tier_ender_colossus_[2-5]|fight_ender_colossus_standard_1):'
```

- **All 5 passed** (the Gradle run took 2 minutes 53 seconds). The Ender Colossus stays inside `STRETCH` at every
  tier: 0.917, 0.860, 0.926 and 0.966. Its tier V fight is x1.74 of tier I, down from x1.78. The tier V goal stays
  missed (recorded).
- **The control** matches the run "After the Task 21 fix" tick for tick at tiers II to V (3800, 4163, 5142, 6174).
  So every change at those tiers comes from the guards' larger hits, not from the five tests running on their own.
- **Tier I** is the same fight with or without the fix (its guards take x1): 3453 with the fix, 3455 in the control,
  3457 before. That is run noise of at most 4 ticks.

| Ender Colossus | I (run) | II (x1.2) | III (x1.4) | IV (x1.6) | V (x1.8) | V/I |
|---|---|---|---|---|---|---|
| Median, before / after | 3457 / 3453 | 3800 / 3807 | 4163 / 4165 | 5142 / 5125 | 6174 / 6016 | 1.78 / 1.74 |
| Stretch, before / after | | 0.915 / 0.917 | 0.859 / 0.860 | 0.929 / 0.926 | 0.991 / 0.966 | |
| Healed (mean share), before / after | 0.105 / 0.103 | 0.113 / 0.113 | 0.107 / 0.109 | 0.141 / 0.133 | 0.174 / 0.158 | |

- **Why a fight can get shorter.** The bench's attackers leave the guards alone and never die (their absorption comes
  back every tick), so a guard's larger hit changes no attacker's swing. It changes how the seeded fights play out.
  The mechanism is not isolated. What the logs show is that the Colossus healed less from its crystals at tiers IV
  and V (0.133 and 0.158 of its max health, against 0.141 and 0.174), and its tier V median dropped by 158 ticks
  (2.6 %). Tiers II and III moved by 7 and 2 ticks.

**Tier V survey.** Finale x1.5 x gear x2.5 x tier V x2 = x7.5 on every hit before the cap. The numbers come from the
`[SurveyCap]` lines.

**What the check compares.** It compares the quantity the code caps:
- `OneShotCap.cap` (priority HIGH) and its backstop (LOWEST) set the incoming amount of `LivingIncomingDamageEvent`,
  the hit before armor, to at most `OneShotCap.capOf(row)`.
- The survey's recorder reads that same incoming amount at LOWEST. Its order against the backstop does not matter,
  since nothing raises a hit after HIGH.
- So each row's largest hit and largest add hit, before armor, are held to `capOf(row)`, plus 0.001 for the float the
  cap is set as.
- They are not held to `limit(row)` = 16. That is what such a hit takes after the reference armor, and
  `OneShotCapTests` checks it.
- The victim wears no armor and has no defence, so nothing cuts the capped hit before the recorder.

| Boss | Cap | Largest hit | Largest add hit |
|---|---|---|---|
| Frost Titan | 63.08 | 63.08 | none landed |
| Tide Titan | 63.08 | 63.08 | none landed |
| Storm Titan | 63.08 | 63.08 | none landed |
| Magma Titan | 66.59 | 66.59 | none landed |
| Sentinel Construct | 78.70 | 78.70 | none landed |
| Ender Colossus | 78.70 | 78.70 | none landed |
| Astral Seraph | 91.76 | 91.76 | 45.00 |
| Nebula Leviathan | 91.76 | 91.76 | 37.50 |
| Sun Herald | 91.76 | 91.76 | none landed |
| Void Sovereign | 99.31 | 99.31 | 60.00 |

**All 10 passed.**
- Every boss's largest hit is exactly its cap: at x7.5 the cap bites on every boss.
- No hit passes it, neither the boss's own nor an add's.
- The adds that hit stay well under it: the Seraph's wardens (45.00), the Leviathan's starlings (37.50) and the
  Sovereign's wraiths (60.00).
- No add of the other seven bosses hit the survey's victim (B1's survey: Not measured). Their add paths are covered by
  `OneShotCapTests` (`b2a_cap`) instead: every boss's minion is a `BossMinion`, whose hit and swing take one path for
  all (`minionHitIsCapped`, `minionSwingIsCapped`, and `minionOfAGoneBossIsCapped` with its boss unloaded); the
  Colossus's guards are Sentinel Constructs, capped by the Sentinel's row (`sentinelChargeIsCapped`). The Colossus's
  bullets and the Herald's sun fire have their own tests (`colossusBulletIsCapped`, `heraldSunFireIsCapped`).
- The survey never meets the Colossus's guards: it runs no stage change (`no_pillars_guards`). Since the Task 23 fix
  they hit at the Colossus's tier (decision 5), still without gear scaling, so their largest hit (12) at tier V under
  Finale is 12 x 1.5 x 2 = 36 before armor, 54 on Hard: under the Sentinel row's cap of 78.70, which takes a guard's
  hit (`AscensionWiringTests.guardsHitAtTheirColossusTier` pins the row).

### Decisions taken where the spec was silent

The plan's thirteen, corrected where the execution changed them, with the decisions taken during it in their items,
each with its task and its reason: the tier paid at a death (2), the one-shot cap at HIGH with a LOWEST backstop (3),
earlier moves for threats only (4), the Colossus's guards at its tier (5), the Frost walls and the throne's respite
(6), the rage's floored defences (7), the pylon's chooser (9), the hands, the paid summon's confirmation and the switch
keeping a choice (10), the trophy's look (11) and the tier bench's result (13). The numbers and tests are in the
sections above.

1. **The group rule in tiers won.** The spec's `min(own + 1, N + 1)` counts unlocked tiers; the attachment stores the
   highest tier won, so a win at tier N gives each participant `max(won, min(won + 1, N))` (`AscensionProgress.afterWin`)
   and the unlocked tier is `won + 1`, at most V. It never lowers a tier: a player repeating a lower tier keeps theirs.
2. **Who goes up, who is paid.** Progress: every participant (B1's `participants()`) and every loot recipient online
   (one who fought and died or stepped away still fought). Splitters and trophies: the loot recipients (the owned-loot
   path and its share), as the spec's rewards line says; a recipient offline at the death gets the splitters at the drop
   spot and no trophy, as no kill record. A minor boss (the Colossus's guards) and a boss dying with its parent give
   nothing. The trophies are decided as the boss dies and saved with its death, as the first kills are. **The tier paid
   is the tier the boss died at** (Task 16 fix): `recordAscension` fixes it as `deathTier` with the win, saved with the
   death, and the drop at the end of the death scene pays it. The reason: the drop read the tier again, so tiers turned
   off during the scene lost the claimed trophy for good (and the splitters), and tiers turned on paid splitters for a
   win the progress counted as tier I. A death saved before the field reads the tier the boss has then.
3. **The cap's mechanics.** Victim side, on `LivingIncomingDamageEvent` (after the world's difficulty, before armor), for
   any living victim but a boss (a pet is spared a one-shot too; the cap never touches a boss's health); damage that
   bypasses invulnerability (the void, /kill) is never capped. **Priority HIGH, with a LOWEST backstop** (Task 6 fix,
   coordinator decision; the plan had LOW). The order: the Tide Titan's trident factor (HIGHEST) scales the hit first, so
   it is capped too; then the cap (`OneShotCap.cap`, HIGH); then the player's defences (NORMAL: Steadfast's cut of an
   ultimate, Starward, the armor abilities) cut the capped hit; last the backstop (`capBackstop`, LOWEST) caps it again,
   which with this mod alone changes nothing and bites only when another mod raised the hit after the cap. The reason:
   at LOW the cap came after the defences and wiped them out wherever it bites. A Void Sovereign's cleave in its
   Unmaking at tier V under Finale (26 x 7.5 = 195) on a victim in its reference gear under Steadfast reaches the armor
   at 0.6 x the cap, 59.6; with the cap after Steadfast it would be 195 x 0.6 = 117, capped to 99.3
   (`OneShotCapTests.steadfastCutsTheCappedHit`). The row is the boss the source belongs to; the Colossus's guards use
   the Sentinel's, which caps the same. The cap is `0.8 x row.maxHealth()` after the row's armor, toughness and
   Protection IV (16 for every row: each has 20 health).
4. **Earlier moves change only the lists, and only for threats.** `attackPhase()` feeds `canStart` and the anti-air
   check (both through `phaseFor`); an attack's own behaviour, the stage's auras and ambient hazards, the stage-change
   minions and arena edits and the gap after an attack follow the real stage (an attack whose effect needs its stage's
   setup, such as the Frost Titan's shatter without frost, is weaker a stage early). **A floored defence keeps its real
   stage** (Task 21 fix, coordinator decision of 2026-12-06): a heal, shield or immunity (`hasCooldownFloor`: the Magma
   Titan's obsidian_shell, the Sentinel's shield_drones and self_repair, the Colossus's healing_crystals, the Seraph's
   crystal_choir) is gated by `phase()` at every tier, and a combo with a floored link by its real stage as a whole.
   Earlier moves bring threats forward, never heals or shields, as the rage quickens threats and not defences. The
   reason: in the tier bench the Seraph's choir, a stage early, met its 600-tick cooldown more often in the longer fights
   and stretched its tier IV and V fights to 1.225 and 1.259 of their health factor, over `STRETCH`'s 1.15; with the fix
   1.086 and 1.117. All ten bosses gate their threats by stage; the fallback (combo cooldowns x0.8 for a boss whose
   threats no stage gates) is built for future bosses and tested on the test boss.
5. **More adds: caps, not waves.** Every add cap and every gate derived from one scales; the per-call summon counts
   (`STAGE_MINIONS`, `SHIELD_DRONES`, `WARDENS_SUMMONED`, `STARLINGS_SUMMONED`, the guards' `phase + 1`, the wraiths'
   `2 + phase()`) stay. The pending-summon counts the spec names are those the caps count (`guardsPending`, the missing
   wraiths within their grace): they count against the larger cap. Heals, shields and hazards are no adds. The caps
   read the active tier as they count: a tier dropped mid-fight (only the switch or a test can) refuses new adds and
   leaves the extras until they die. **The Colossus's guards hit at its tier** (Task 23 fix, coordinator decision of
   2026-12-06). They are bosses of their own type (minor bosses) with the sentinel_construct section's tuning, as in
   B1, and like every add they take the tier's damage only: `SentinelConstruct.damageFactor` multiplies their own by the
   Colossus's `activeTier().damage()`, read at each hit, as a minion hits through its boss's `damageFactor`. They take
   neither the tier's health nor a reinforcement, and their own tier stays I: a guard saves no tier, shows no numeral
   on its bar and records no win or reward (minor bosses pay nothing, item 2). A guard whose Colossus is not loaded
   hits at tier I (B1 decision 9's rule for an orphaned minion), and the Sentinel's row caps a guard's hit (item 3).
   The tier also reaches them through the Colossus's larger cap. The reason: the plan's file table had the guards
   inherit the tier, but no task built it, so they hit at tier I at every tier. Full tier health would lengthen a fight
   the tier bench shows inside `STRETCH`, so they take the damage alone, as the minions do. Re-measured with it, the
   Colossus stays inside `STRETCH` at every tier (0.966 at tier V; "Tier bench", "After the Task 23 fix").
6. **Longer hazards: an explicit list.** Arena hazards and lingering zones only (Tasks 9 and 10 list each with its
   constant); not windows, warnings, the effects a hit leaves, defensive states (B1 decision 25: the Magma shell, the
   Sentinel's shield, the Colossus's crystals, the Seraph's choir), hazards on their own clocks or what stands all fight.
   The Abyssal Throne keeps every beat a player reads: only its hold with every ring down grows (40 to 310 ticks), so
   the whole throne lasts x1.5 (541 to 811). Two gates keep a longer hazard from piling up, both from tier IV only
   (tiers I to III are unchanged):
   - **The Frost Titan's walls don't stack** (Task 9 fix, coordinator decision): glacier_wall waits while its walls
     stand (`wallsStand()`, read from the arena's saved record). The reason: walls standing 900 ticks against its
     500-tick cooldown raised a new wall on an old one's top, a stack 6 high that no one could cross.
   - **The throne's respite equals tier I's at the same pace, exact to the tick** (Task 10 fix, made exact and
     rage-aware in Task 11): 378 ticks under Standard, 198 under Finale, 54 in rage under Finale. The reason: the
     longer throne ate the respite (108 under Standard at tier IV; under Finale none, only `.when(!throneRunning())`
     held the next throne back).
7. **The rage.** Never ends once begun (healed above a quarter too), saved; at tier V only, so turning tiers off ends
   its effect and its red bar while it stays begun. It quickens attack cooldowns without a floor, combo cooldowns and
   the gap after an attack (never below 20 ticks, a shorter gap never shortened), never windups, scenes or hazards on
   their own clocks. **Floored defences keep their pace** (coordinator decision 7, after B1 decision 25): a heal's or a
   shield's cooldown is stored at the tuning's pace in rage too (`AscensionTier.cooldownAfter`), so the Magma Titan's
   obsidian_shell stays 600 under Standard and 750 under Relaxed. The reason is B1's: threats get faster, defences don't.
   The throne's respite follows the rage's pace (item 6).
8. **What players see.** The numeral follows the name and the Finale star; tier I shows none; the vanilla bar gets the
   same name (vanilla clients). The client knows a tier only from the payloads; the intro card's tier line shows in the
   full and the veterans' intro alike. In rage the vanilla bar and the custom bar's fill are red (the stage payload's
   flag).
9. **Choosing at the blocks that are no altar.** The Imperial Pylon calls its Sentinel by itself: it comes at the tier
   of **the nearest chooser**, the nearest player within 14 blocks who selected a tier above I there, not the nearest
   player (Task 18, coordinator decision 9), so a bystander who chose nothing takes no one's choice away. The tier is
   paid from that player's inventory and confirmed on their action bar; one who cannot pay sees the refusal and the
   Sentinel comes at tier I (the pylon calls whatever happens, as before). Creative players and spectators near it are
   left out, as its call always left them out: they neither call it nor choose its tier. The Empty Throne gets a block
   entity for its selections; a throne placed before B2a gets one on first use (one that somehow has none summons at
   tier I). The Abyssal Beacon is an item: its selection lives on the stack (its tooltip names the tier from II),
   sneak + use cycles it anywhere, and it goes with the beacon.
10. **Selections, the hands and the switch.** **Sneak + right-click cycles unless a block is in the main hand, or the
    main hand is empty and the off-hand holds a block** (coordinator decision 15; the off-hand case is the Task 17 fix):
    then vanilla's sneak-place runs, so players can still build against a summoning block (with an empty main hand
    vanilla places from the off-hand). Spectators only look. A selection is clamped to what the player has unlocked when
    they summon; creative players pay nothing (as for the summoning item). **A paid summon is confirmed** (Task 17 fix):
    from tier II, at every summon path (`payFor`), the action bar says what was taken ("Tier III · Unbound paid: 1 seal,
    1 splitter", in the boss's accent colour), so no charge is silent, the pylon's included; not in creative. With
    `ascension.enabled = false` every block offers tier I (sneak + right-click says the tiers are off) and **keeps each
    stored choice** (Task 17 fix: on the blocks and on the beacon, for when the tiers come back); a boss keeps its saved
    tier but fights at I, and wins still count as tier I won, without the unlock line.
11. **Items.** The splitter has a fixed EMC (`Emc.set`, 10,000,000: a dropped item gets a fixed value, as the cores do,
    the Colossus Core 15,000,000); the seal takes its EMC from its recipe; the trophy has none (`NO_EMC`, a unique
    reward). The trophy faces the player who placed it; its tier is its block state (the frame's tint), its boss its
    block entity; pick-block keeps both (Task 14 fix). **Its look** (the trophy polish, after the coordinator viewed the
    first shots): a stepped starstone pedestal (a base with its rim, a fluted column, a cap with its band; rim and band
    in the tier's colour, bronze, silver, gold or starlight) with the boss's real model in miniature on the cap, 0.85
    blocks tall (0.7 before); a long model (at least 1.5 times as long as it is wide: the Nebula Leviathan) is set
    diagonally, where the cap has more room. A miniature is drawn within 32 blocks.
12. **Texts.** The Codex chapter is "Ascension Tiers" / "Aufstiegsstufen" (`ascension_tiers`), as "Ascension" / "Der
    Aufstieg" is the Ascendant armor's chapter. The texts quote the shipped table, never the server's config. German:
    a boss's stages are "Kampfphasen" in the tier texts ("Stufe" is the tier); the items are always "Aufstiegssiegel" and
    "Aufstiegssplitter" ("Siegel" is a titan's sigil, "Splitter" the Titan Shard). A rising tier is announced
    ("Frost Titan: Tier II · Empowered unlocked"), also after the first kill: that is how players learn tiers exist.
13. **The tier bench.** Tier n is fought with gear at stage min(n, III) (`AscensionBenchTests.gearStage`: the highest
    stage there is, III until sub-project C), against each boss's tier I target (`BossReference`). Every tier is held to
    x1.15 of its health factor (`STRETCH`: the plan's reading of "more dangerous, not much longer"). It compares with the
    target, which B1's bench holds within 10 % of the tier I median, so a boss whose tier I runs short of its target
    looks less stretched (the Magma Titan, 1706 against 1840). The spec's goal (tier V at most x1.5 of tier I) is
    recorded until a stage V exists, then checked (`goalChecked`). The tier V survey's victim wears no armor: the cap is
    a pre-armor number. **The result** (Task 21 and its fix):
    - every tier of every boss is within `STRETCH` after the fix (the Seraph's tiers IV and V failed before it: item 4),
      and the Colossus stays within it with its guards at its tier (Task 23 fix, item 5: 0.966 at tier V, x1.74);
    - the tier V goal is missed, recorded and not checked: by all ten in Task 21's run (x1.51 to x2.27), by nine of ten
      after the fix. The Magma Titan then meets it against its target (x1.43), not against that run's tier I (x1.54);
      the Seraph is the farthest (x2.01). Nothing is tuned for it (coordinator decision 13) until Evolution 2.0 adds
      stages IV and V;
    - the tier V survey found every boss's largest hit exactly at its cap and none over it.

### Closing runs

On `3c6cfc1b`: Tasks 1 to 23 with their fixes, then Task 24's two commits, the last stale comments and bench notes
(`d43a0ed5`) and the storm arena tests' fix (`3c6cfc1b`, below). 40 commits since the plan (`dd729e52`) before this
note: one per task, plus the review fixes, the art and trophy polish and Task 24's two.

- **The full suite three times in a row** (`./gradlew runGameTestServer`): "All 1522 required tests passed" each time,
  in 3.1, 3.1 and 3.0 minutes.
- **`./gradlew build` and `./gradlew runData`**: both successful; `runData` left the tree clean.
- **Encodings.** Every file B2a added or changed since `72a74324` (110: 85 `.java`, 13 `.json`, 5 `.md`, 1 `.py`, 6
  `.png`) decodes as strict UTF-8, with no byte order mark and no U+FFFD. No working copy mixes line endings (49 CRLF,
  55 LF), and no committed text file has a CR (`core.autocrlf` stores every blob with LF).
- **The gallery**: Task 22's 21 shots, `run/screenshots/ca_hud_b2a_*.png` (the coordinator's amendment: no new client
  run), in English and German: the intro card and the bar with the tier, the rage's red bar, the altar's action bar
  (chosen, paid, refused), the beacon's tooltip and the trophies. The two trophy shots were taken after the trophy
  polish (`14a6b30f`) and show its stepped pedestal. The plan's tier I comparison shots were not taken again:
  `ca_hud_b1_finale_chat` is B1's (2026-12-03), and `ca_hud_boss2_scene_intro` and `_transition` are not in this
  worktree's `run/screenshots`. That tier I shows no numeral is pinned by `AscensionBarTests.barNameCarriesTheTier`.
- **The preview jar**: `./gradlew jar -Pmod_version=2.0.0-preview8` built
  `build/libs/celestialascent-2.0.0-preview8.jar` (its `neoforge.mods.toml` says version 2.0.0-preview8), copied next
  to the earlier previews. The coordinator makes the preview's gallery from it (spec §4, build order).

**The storm arena flake.** `stormCompactArenaRestoresOnTheRuin` failed once in the Task 2 fix suite and once in
the Task 21 fix suite, each time with "the boss changed its arena on the ruin: 8 edits", and passed on rerun
(amendment item 4).
- **The cause: the test's two thresholds disagreed.**
  - Its rod check accepted 4 of the 6 rods (`6c18d3d5`, before B2a).
  - The round trip still wanted 10 arena edits, that is 5 rods: a rod is two edits, and they are the titan's only
    ones (`raiseRod`). 4 rods are exactly the 8 edits of both failures.
- **Why a rod goes missing.** It is not the ruin, as the old comment said (the dais and an old pillar taking an angle
  of the ring).
  - A probe of `growRods`' planning (its private `rodSpot`, by reflection; not committed) found a spot for all 6 rods
    at each of 720 start angles. That holds on both cores, with the titan where it spawns and up to 4 blocks toward
    its target.
  - The stage change calls its two Storm Wisps right after the ring is planned, 3 to 6 blocks round the titan.
  - `raiseRod` never grows a rod into a creature: a storm point strikes there instead.
  - So a wisp in a rod's place as that rod rises takes it.
- **The runs.** 60 runs of the batch alone (120 rings) did not reproduce it: six rings grew 5 rods, none grew 4.
  - Each refused rod had a wisp in its box, both its blocks air and the titan clear.
  - Both wisps in the way is rare, as the two failures among B2a's many suites show.
  - A mutation that refuses the first two rods reproduced the suites' line exactly on both storm arena tests: 8 edits,
    stage 2, the titan at 44000, −59, 12604.
- **The fix is test-side** (`3c6cfc1b`): both checks read `StormRuinTests.MIN_RODS` = 4, the round trip's minimum
  2 × `MIN_RODS`. With the mutation both tests pass; without it all 14 `ruins_storm` tests pass too
  (16 with these two of `ruins_storm_arena`: `StormRuinTests`' total). The refusal itself is
  designed (never a rod into a creature) and stays.

**The bench once: B2a's closing bench.**

```
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'
```

- "All 120 required tests passed" in 15.9 minutes: 9.9 for B1's 70 batches, 6.0 for B2a's 50.
- Every one of the 1820 fights ended. The gear scaling ended at x1.00 for health and damage, and the safety net held
  nothing back.
- It is the first full run with B2a's 50 new batch names, which reorder B1's fights (amendment item 1, "Order
  dependence").

*B1's pins* (`BenchTests.check`, the Standard rows): all passed.

| Boss | Solo | Target | Off target | Solo / 1.1.0 (limit) | 4 players | 4p / solo |
|---|---|---|---|---|---|---|
| Frost Titan | 861 | 860 | +0.1 % | 1.000 (1033.2) | 1063 | 1.235 |
| Tide Titan | 952 | 960 | −0.8 % | 0.987 (1158.0) | 1183 | 1.243 |
| Storm Titan | 822 | 820 | +0.2 % | 0.984 (1002.0) | 1043 | 1.269 |
| Magma Titan | 1706 | 1840 | −7.3 % | 1.056 (1938.0) | 2203 | 1.291 |
| Sentinel Construct | 744 | 740 | +0.5 % | 1.187 (752.4) | 897 | 1.206 |
| Ender Colossus | 3457 | 3460 | −0.1 % | 1.095 (3789.6) | 4653 | 1.346 |
| Astral Seraph | 2798 | 2800 | −0.1 % | 1.072 (3132.0) | 3953 | 1.413 |
| Nebula Leviathan | 2811 | 2820 | −0.3 % | 0.995 (3388.8) | 4053 | 1.442 |
| Sun Herald | 4787 | 4800 | −0.3 % | 0.992 (5791.2) | 6503 | 1.358 |
| Void Sovereign | 9207 | 9200 | +0.1 % | 0.994 (11110.8) | 11333 | 1.231 |

- **Nearest an edge.**
  - The Sentinel Construct's solo: 744 against its limit of 752.4 (x1.187), unchanged.
  - The Magma Titan's solo: 1706, −7.3 % off its target of 1840; the pin allows down to 1656.
  - The Nebula Leviathan's 4p / solo: 1.442 against x1.50.
- **No pin flipped**, so nothing is re-pinned. A flip from the order alone would have gone to the coordinator first.
- **What the order moved.** 54 of the 60 medians equal the group-health run (`8c6eb4d3`). Six moved:
  - **The Magma Titan's Standard solo**, 1836 → 1706 (−7.1 %). That is its low cluster ("After the balance pass":
    1706 in run 1, 1836 in runs 2 and 3; Task 21's tier bench met 1706 as well).
    - It now runs 46th, after the Tide Titan's survey and the Frost Titan's Relaxed solo. Before, it ran 55th, after
      the Void Sovereign's and the Astral Seraph's Finale 4-player fights.
    - Its 4p / solo rises with it, from 1.200 to 1.291.
  - **Five more**, by at most 2.4 %:
    - the Frost Titan's Finale solo, 1082 → 1056 (its other cluster, "The solo fights");
    - the Storm Titan's Relaxed 4p, 643 → 653;
    - the Ender Colossus's Finale 4p, 7013 → 7003;
    - the Void Sovereign's Relaxed solo, 6425 → 6438, and its Finale 4p, 15493 → 15513.
- **The attack survey** reads as before: every typical hit equals its row's (`AttackSurvey.finish`).

*The tier fights*: all 40 passed `STRETCH`. 35 medians equal the latest runs ("After the Task 21 fix", the Colossus
"After the Task 23 fix"); five moved within their fights' spread:

| Boss | Tier | Median before → now | Stretch before → now |
|---|---|---|---|
| Ender Colossus | IV | 5125 → 5138 | 0.926 → 0.928 |
| Sentinel Construct | III | 953 → 946 | 0.920 → 0.913 |
| Sentinel Construct | V | 1234 → 1240 | 0.926 → 0.931 |
| Magma Titan | V | 2629 → 2733 | 0.794 → 0.825 |
| Void Sovereign | IV | 12847 → 12808 | 0.873 → 0.870 |

- **The largest stretch** is still the Astral Seraph's at tier V, 1.117 (the limit is 1.15).
- **The Colossus with its guards at its tier** (Task 23 fix) stays inside: 0.917, 0.860, 0.928 and 0.966.
- **The Magma Titan's tier V** moved most, +4.0 %, within its five fights' spread (2538 to 2902; the minimum as
  before). Its tier V goal stays met (recorded) against its target, x1.485; against this run's tier I (1706) it is
  x1.60.
- **The tier V goal** is met (recorded) by the Magma Titan alone and missed (recorded) by nine, from x1.51 (the Storm
  Titan) to x2.01 (the Seraph), as before.

*The tier V survey*: all 10 passed.
- Every boss's largest hit is exactly its cap (63.08 to 99.31), and none passes it.
- The adds that hit are as before: the Seraph's wardens 45.00, the Leviathan's starlings 37.50 and the Sovereign's
  wraiths 60.00.

### Final fix

On `af29cb30`, after the final integration review (nothing Critical or Important; these are its minor findings, with
the coordinator's decisions):

- **A trophy is never lost to timing.** The claim stays at the death (`recordAscension`): two kills of one boss at one
  tier at once still pay one trophy.
  - A trophy item never expires on the ground: `CelestialBoss.dropOwned` gives it `ItemEntity.setUnlimitedLifetime()`,
    at a recipient's feet (a full inventory leaves it there) and at the boss alike. That keeps its age at -32768, so the
    owned lifespan at the boss (`OWNED_AT_BOSS_LIFESPAN`, set after it) never ends it. NeoForge's `lifespan` at
    `Integer.MAX_VALUE` was not used: the age keeps counting and is saved as a short. Splitters keep their lifespans.
  - A boss destroyed during its death scene before the payout (discarded, killed by a command, an entity clearer:
    `remove` with a reason that `shouldDestroy`) gives the claims back: each claimed recipient online has that tier's
    trophy unclaimed again (`releaseUnpaidTrophies`, `AscensionProgress.releaseTrophy`), so their next win at that tier
    pays it. A chunk unload or a change of dimension does not: the boss resumes its scene and pays then (rule 17).
  - Tests: `AscensionWinTests.trophyOnTheGroundNeverExpires` (`b2a_win_full`),
    `bossRemovedBeforeItsPayoutGivesTheTrophyBack` (`b2a_win_removed`); each fails with its half of the fix taken out.
- **The refusal names what is missing**, as the Codex says: `AscensionAltar.refuse(player, tier, boss)` shows the
  missing seals and that boss's missing splitters only ("Tier IV · Besieging – missing: 2 splitters", "%s – fehlt: %s"),
  through `AscensionTier.costText(seals, splitters)`, which `costText()` now uses too (a new key `cost.seals` for more
  than one seal, which no tier costs yet). Test: `AscensionAltarTests.refusalNamesWhatIsMissing`.
- **The trophy survives explosions**: its loot table drops it unconditionally and its blast resistance is 1200 (its
  strength stays 1.5).
- **Summon tests can't leak a live boss.** The summon tests of `AscensionAltarTests` check everything after the boss came
  and was discarded (`afterTheBoss`: the click's results are kept and checked then, a tick after the discard, when what
  the summon's tick sent is flushed); the refused summon checks after its 80 ticks, any titan discarded first.
- **No fixed ticks against a boss's own clock**: `AscensionWinTests.trophyOncePerTier` runs on the first boss's
  `BossClock` and waits for the second death scene to end; `MoreAddsTests` waits until every wraith has made its check
  (`sovereignTakesBackOneReturningWraithAtTierFour`) and times the Colossus's dismissal test by its `BossClock`. They pass
  with every boss starting 20 ticks late (`-Dcelestialascent.test.lateBoss=20`).
- **Test gaps**: a summon with tiers off is tier I and takes nothing (`summonWithTiersOffIsTierOne`, its own batch
  `b2a_altar_summon_off`, the config restored right after the click and in `@AfterBatch`); `OneShotCapTests` reads
  `FrostTitan.SLAM_DAMAGE` and `TideTitan.TSUNAMI_DAMAGE`, the constants the bosses hit with; its LOWEST listener leaves
  the bus after use.
- **Texts**: a Codex tip says the Ascension Altar is the Ascendant armor's station, not a summoning block
  (`ascension_tiers.choose.altar`); the German seal info says "ein Aufstiegssiegel" (decision 12).
- **Runs**: the full suite three times in a row, "All 1526 required tests passed" each time (1522 and the four new
  tests), in 3.1, 3.0 and 3.4 minutes; `runData` changed only the trophy's loot table and the two lang files.

**Final fix 2** (the quality review of `b0c25c42`):
- **A payout that drops no trophy gives the claim back.** With `doMobLoot` off vanilla skips the loot table, and the
  trophy with it, while the claim stayed set for good. The payout now records which claims it dropped a trophy for
  (`trophiesPaid`) and gives back every other one at the end of `finishDeath` (`releaseUnpaidTrophies`, which now runs
  only while the claims are open: in the death scene, or at its payout). Test:
  `AscensionWinTests.noMobLootGivesTheClaimBack` (`b2a_win_noloot`, the gamerule restored after it and in
  `@AfterBatch`); without the release it fails, and without the record `trophyOncePerTier` pays a second trophy.
- **The trophy item is fire resistant**: lava and fire spare it on the ground, the void does not
  (`AscensionItemsTests.trophyItemIsFireResistant`).
- `afterTheBoss` discards every boss it finds, then checks there was exactly one; `refuse` notes that it runs only after
  `canPay` refused.
- **Runs**: the full suite three times in a row, "All 1528 required tests passed" each time (the two new tests), in
  3.0, 3.1 and 3.1 minutes; `runData` left the tree clean.

**Known limits.**
- A recipient offline when a boss is destroyed before its payout keeps that trophy claimed, though it never came.
- The ritual payment: a summon takes its seal and splitters (and its offering, as before B2a) at the click, and the boss
  comes from an in-memory `Scheduler` task 60 to 80 ticks later, so a server stop or crash in between loses them. B2b's
  refund store will cover it.

## B2b: the boss rush (the Trial)

Plan: `docs/superpowers/plans/2026-12-06-endgame-b2b-trial.md`. Spec: `docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md`, Part B2b.

### Anchors at the start of B2b

Base commit: `1244edfc` (the plan commit on top of `957ea80c`; it adds only the plan and decisions files). Full suite: 1528 tests.

| Symbol | File:line |
|---|---|
| CelestialBoss.diesWithParent (field) | `src/main/java/com/celestialascent/boss/CelestialBoss.java:264` |
| CelestialBoss.sceneLength() | `src/main/java/com/celestialascent/boss/CelestialBoss.java:1018` |
| CelestialBoss.setHome(BlockPos) | `src/main/java/com/celestialascent/boss/CelestialBoss.java:1229` |
| CelestialBoss.beginIntro() | `src/main/java/com/celestialascent/boss/CelestialBoss.java:2165` |
| CelestialBoss.beginIntro: introTicks(scenesOn(), Progress.allDefeated...) | `src/main/java/com/celestialascent/boss/CelestialBoss.java:2169` |
| CelestialBoss.diesWithParent() | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3288` |
| CelestialBoss: lootRecipients = diesWithParent ... | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3374` |
| CelestialBoss.recordAscension() | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3397` |
| CelestialBoss.recordAscension: if (minorBoss \ | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3401` |
| CelestialBoss.dropAllDeathLoot | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3430` |
| CelestialBoss.dropAllDeathLoot: if (diesWithParent) return; | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3431` |
| CelestialBoss.finishDeath: if (minorBoss \ | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3474` |
| CelestialBoss.giveOwned | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3634` |
| CelestialBoss NBT write: DiesWithParent | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3810` |
| CelestialBoss NBT read: DiesWithParent | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3840` |
| NebulaLeviathan.RIFT_RADIUS | `src/main/java/com/celestialascent/stars/NebulaLeviathan.java:251` |
| NebulaLeviathan.RIFT_TICKS, RIFT_EVERY, RIFTS_MAX | `src/main/java/com/celestialascent/stars/NebulaLeviathan.java:252` |
| NebulaLeviathan.breakRim() | `src/main/java/com/celestialascent/stars/NebulaLeviathan.java:1207` |
| NebulaLeviathan.breakRim: cols = rimColumns() | `src/main/java/com/celestialascent/stars/NebulaLeviathan.java:1208` |
| NebulaLeviathan.solid(BlockPos) | `src/main/java/com/celestialascent/stars/NebulaLeviathan.java:1362` |
| NebulaLeviathan.topAt(int, int, int) | `src/main/java/com/celestialascent/stars/NebulaLeviathan.java:1368` |
| NebulaLeviathan.rimColumns() | `src/main/java/com/celestialascent/stars/NebulaLeviathan.java:1387` |
| NebulaLeviathan.setRifts(List) | `src/main/java/com/celestialascent/stars/NebulaLeviathan.java:1430` |
| AscensionAltar.seals(Player) | `src/main/java/com/celestialascent/boss/ascension/AscensionAltar.java:81` |
| AscensionAltar.splitters(Player, ResourceLocation) | `src/main/java/com/celestialascent/boss/ascension/AscensionAltar.java:86` |
| AscensionAltar.refuse(Player, AscensionTier, ResourceLocation) | `src/main/java/com/celestialascent/boss/ascension/AscensionAltar.java:106` |
| AscensionAltar.count (private) | `src/main/java/com/celestialascent/boss/ascension/AscensionAltar.java:146` |
| AscensionAltar.take (private, void) | `src/main/java/com/celestialascent/boss/ascension/AscensionAltar.java:156` |
| AscensionTier.costText() | `src/main/java/com/celestialascent/boss/ascension/AscensionTier.java:219` |
| AscensionTier.costText(int, int) | `src/main/java/com/celestialascent/boss/ascension/AscensionTier.java:227` |
| AscensionProgress.unlocked(Player, ResourceLocation) | `src/main/java/com/celestialascent/boss/ascension/AscensionProgress.java:65` |
| AscensionProgress.recordWin | `src/main/java/com/celestialascent/boss/ascension/AscensionProgress.java:81` |
| AscensionProgress.releaseTrophy | `src/main/java/com/celestialascent/boss/ascension/AscensionProgress.java:110` |
| AscensionProgress.set(ServerPlayer, ResourceLocation, int) | `src/main/java/com/celestialascent/boss/ascension/AscensionProgress.java:126` |
| AscensionRewards.forWin | `src/main/java/com/celestialascent/boss/ascension/AscensionRewards.java:25` |
| AscensionRewards.recordWin | `src/main/java/com/celestialascent/boss/ascension/AscensionRewards.java:46` |
| ModConfig.ASCENSION_DAMAGE | `src/main/java/com/celestialascent/core/ModConfig.java:43` |
| ModConfig damagePerTier | `src/main/java/com/celestialascent/core/ModConfig.java:144` |
| ModConfig b.push("fights") | `src/main/java/com/celestialascent/core/ModConfig.java:146` |
| Travel.ABYSS | `src/main/java/com/celestialascent/core/Travel.java:25` |
| StellarAbilities (dimension == Travel.FALLEN_STARS) | `src/main/java/com/celestialascent/stars/StellarAbilities.java:19` |
| WeaponAbilities.nightSky line (FALLEN_STARS \ | `src/main/java/com/celestialascent/weapons/WeaponAbilities.java:217` |
| CelestialAscent: AscensionItems.init() | `src/main/java/com/celestialascent/CelestialAscent.java:32` |
| BlockTagGen: AscensionItems.TROPHY.get() (pickaxe tag) | `src/main/java/com/celestialascent/datagen/BlockTagGen.java:38` |
| BlockTagGen: SummonAltarBlock.ALL.forEach(arena) | `src/main/java/com/celestialascent/datagen/BlockTagGen.java:72` |
| BlockTagGen: ArenaEdits.NATURAL_GROUND | `src/main/java/com/celestialascent/datagen/BlockTagGen.java:92` |
| RecipeGen: "B2a: the Ascension Seal" | `src/main/java/com/celestialascent/datagen/RecipeGen.java:117` |
| BlockLootGen: else dropSelf(b); | `src/main/java/com/celestialascent/datagen/BlockLootGen.java:50` |
| BlockStateGen: block instanceof FacingBlock | `src/main/java/com/celestialascent/datagen/BlockStateGen.java:106` |
| ItemModelGen: for (var block : Content.BLOCKS) | `src/main/java/com/celestialascent/datagen/ItemModelGen.java:28` |
| LangGen: ascension(); call | `src/main/java/com/celestialascent/datagen/LangGen.java:301` |
| LangGen: private void ascension() | `src/main/java/com/celestialascent/datagen/LangGen.java:594` |
| LangGenDe: ascension(); call | `src/main/java/com/celestialascent/datagen/LangGenDe.java:345` |
| LangGenDe: private static void ascension() | `src/main/java/com/celestialascent/datagen/LangGenDe.java:627` |
| GuideChapters: chapter("titans", ...) | `src/main/java/com/celestialascent/guide/GuideChapters.java:334` |
| CelestialJeiPlugin: info(..., "ascension_trophy") | `src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java:140` |
| CelestialJeiPlugin: registerSubtypeInterpreter(TROPHY_ITEM, byBoss) | `src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java:190` |
| ClientSetup: QUEST_MENU screen | `src/main/java/com/celestialascent/client/ClientSetup.java:48` |
| EmcTests: "lore_tablet", "ascension_trophy" | `src/main/java/com/celestialascent/test/EmcTests.java:123` |
| titans/AltarBlock: payFor(...) | `src/main/java/com/celestialascent/titans/AltarBlock.java:94` |
| titans/AltarBlock.startRitual( | `src/main/java/com/celestialascent/titans/AltarBlock.java:106` |
| titans/AltarBlock: be.ritualActive = false; | `src/main/java/com/celestialascent/titans/AltarBlock.java:123` |
| SummonAltarBlock: payFor(...) | `src/main/java/com/celestialascent/boss/SummonAltarBlock.java:120` |
| SummonAltarBlock: be.ritual = false; | `src/main/java/com/celestialascent/boss/SummonAltarBlock.java:142` |
| ThroneBlock: stack.shrink(1) | `src/main/java/com/celestialascent/empire/ThroneBlock.java:75` |
| ThroneBlock: Empire.COLOSSUS.get().create(sl) | `src/main/java/com/celestialascent/empire/ThroneBlock.java:83` |
| AbyssItems: stack.shrink(1) | `src/main/java/com/celestialascent/abyss/AbyssItems.java:76` |
| AbyssItems: Abyss.VOID_SOVEREIGN.get().create(sl) | `src/main/java/com/celestialascent/abyss/AbyssItems.java:85` |
| Showcase: b2aShots(); | `src/main/java/com/celestialascent/client/Showcase.java:215` |

### The arena and the bosses

- **The Nebula Leviathan's ring of rifts (decision A2).** Its stage-3 rim needs a void edge within 26 blocks of home;
  on wider ground (the Trial's 81-block floor) nothing used to happen. Now its rifts open there on a ring of the
  ground: 12 spots (one per stretch of the rim), 17 blocks out (14 to 20 where the ground asks), each reached over
  level ground from home (a gap, a step or a wall on the way stops its ray). Its own hint: "Nebula rifts tear open in
  the floor: keep out of them!". The rifts are the refused rim's: radius 2.5, 6 damage every 20 ticks outside scenes,
  600 ticks renewed while stage 3 lasts (x1.5 from tier IV). On its sanctum, on the bench (its barrier wall stops the
  rays) and on the GameTest grid (the gap to the next test's floor stops them), nothing changes.

- **The colosseum (decision C).** A floor of radius 42.5, 3 thick (top Trial Stone, natural ground; two layers of
  Trial Bricks), the fight floor to 40.5; a wall from 40.5 to 42.5, 8 high, with barriers on its outer ring to C + 56;
  8 cover pillars (3 x 3, 7 high) at radius 24; the Return Beacon at C + (0, 0, 36), the arrival pad (3 x 3 bricks in
  the floor's top) at C + (0, -1, 30), the first player standing on it at C + (0, 0, 30) (further arrivals on arcs
  south of C at radius 30, 33 and 27: 151 spots 1.5 apart, none nearer C than 27; Task 10 fix). Each placement first clears every block and fluid over the floor within 40.5 of C up to C + 12 (coordinator
  answer 11).
  Every boss's home is C. Edits reach 32 from home, the leash is 48: the wall at 40.5 to 42.5 keeps both. Slots on a
  2048-block grid (participants look 64 blocks round a boss: instances never see each other).

- **The titans in the colosseum (Task 11, `b2b_arena_*`).** Frost: the stage freeze turns the trial stone within 8 to
  packed ice (197 tops: every column within 8; the test asks at least 150), its three walls stand (129 blocks; at least
  90, so one wall alone fails: Task 11 fix). Tide: the tide stands (409 edits: 349 water, 60 reef; more than 100), a
  water source 5 out; in the test overworld's plains, the trial's warm biome being checked by its JSON.
  Storm: 6 rods of 6 (at least 4; the minions taken away as they come; a wisp in a spot takes a rod, decision of
  3c6cfc1b), two lightning rods each. Magma: the trial stone cracks; 90 cracks at stage 2 (the test's own crack among
  them; at least 21 besides it: Task 11 fix), magma with air over it. Every edit restored after the boss's removal (no
  edit left, the floor's top and the 5 blocks over it within 32 of C as before, no water left: the arena tests' snapshot
  reaches one block over the tallest structure a boss raises, 4 high). Every arena test first
  checks that the floor's top is Trial Stone under C and 8 and 16 out on the axes (Task 11 fix). The counts are one
  run's: the rods' and the cracks' angles are random.

- **The Empire & Abyss in the colosseum (Task 12).** Sentinel: 4 pylons round C (16 blocks, 9 out on the diagonals
  round where it stood). Colossus: 3 pillars round C (9 blocks), 2 guards on the floor at stage 2 (7 to 9 blocks out,
  away from its target), gone with it. Void Sovereign: a collapse pit one deep (13 columns under the target; the floor
  is 3 thick: its crumble wants a full block under the top), back after 200 ticks; the throne's outer ring crumbles
  (16 to 18 out: 212 columns), the floor within 6 stands. Every edit restored after the boss's removal. The counts
  are one run's.

- **The Stars in the colosseum (Task 13).** Seraph: 3 pillars round it (12 blocks, on the floor's top 8 out).
  Leviathan: no rim (the floor's edge is 40 out, past its 26-block scan), 12 rifts on the ring of the floor instead
  (Task 7; 16.5 to 17 out, on the trial stone), with the ring's own hint; one struck a player standing in it after the
  stage change (6 damage); no block changed. Herald: its patches burn on the floor's top, 5 to 11 out (36 cells at stage 2);
  its rise climbs the full 8 (56 clear); a cover pillar blocks its core's line to a player behind it (the clip its
  supernova burns by; the line stops on the pillar's face), the open floor does not. Every edit restored after the
  boss's removal. The counts are one run's.

### Decisions taken where the spec was silent

The plan's twenty-three (1 to 23), corrected where the execution changed them, then the coordinator's later decisions
from the reviews (24 to 36) and from the final integration review (37 to 42), each with its task and its reason. Decisions A to M and the coordinator's answers are in
`docs/superpowers/plans/2026-12-06-endgame-b2b-trial-decisions.md`; the arena's numbers per boss are in "The arena and
the bosses" above. The limits accepted on the way follow the list ("Known limits").

1. **The arena premise.** The spec's "every boss mechanic works on it, because they all work on the bench's flat floor"
   did not hold: the bench fights on a 16 x 16 stone floor, 1 thick, in a barrier box. So the colosseum is built for
   the mechanics and a test proves each boss there (`b2b_arena_<boss>`, Tasks 11 to 13): its floor's top is Trial
   Stone, in `arena_natural_ground` (freeze, cracks); 3 thick (the Void throne's pit); the Nebula Leviathan opens its
   rifts on a ring of floor where no void edge is in reach (above, "The arena and the bosses"); 8 cover pillars (the
   Sun Herald's supernova: a player behind one takes nothing from it, one in the open does, `b2b_arena_herald_nova`,
   Task 13 fix); a warm, dry biome (the Tide Titan's water); a fixed night (the Storm Titan's weather does nothing
   there).
2. **The dimension.** A void (the flat generator with no layers, features, lakes or structures), `fixed_time` 18000,
   the Fallen Stars' sky, `ambient_light` 0.4, no beds or anchors, no spawners; it counts as a starry night sky for
   the Stellar set and the Falling Star ability (`Travel.starryNight`).
3. **The arena's blocks.** Trial Stone, Trial Bricks, Trial Lamp and the Return Beacon have hardness 2 and blast
   resistance 1200, not unbreakable: arena edits refuse unbreakable blocks, and the bosses must edit the floor. No
   player but a creative one breaks them in the trial (the no-building rule); outside it they are creative-only blocks
   with no EMC. Trial
   Stone shows in four random rotations, so the floor does not repeat visibly; the Return Beacon, the arena's way out,
   is not moved by pistons (Task 9 fix).
4. **The geometry.** Floor radius 40.5 (81 across), wall 40.5 to 42.5 and 8 high, barriers one block thick on the
   wall's outer ring up to C + 56 (56 blocks clear; a per-degree gap check, coordinator answer 5), pillars 3 x 3 and 7
   high at radius 24 and 22.5 degrees off the axes, the pad at C + (0, -1, 30) (an inlay in the floor's top: the first
   player stands at C + (0, 0, 30)) and the beacon at C + (0, 0, 36); inlays
   (a ring of bricks at radius 20, sixteen lamps at radius 34, the pad) only outside radius 18. Before each placement
   the slot's stale arena-edit records are forgotten (item 25), then a clear pass sets every non-air block and every
   fluid within radius 40.5 of C, from the floor's top + 1 up to C + 12, to air without drops (coordinator answer 11;
   a block entity's contents cleared first, so a chest spills nothing: Task 10 fix); the template then puts the
   pillars and the beacon back.
5. **The grid.** Slots 2048 apart, 32 to a row, 1024 slots, the lowest free first, C at y 101; a run forces its
   arena's chunks until it ends.
6. **One run per altar; who goes.** Runs are keyed by the altar's position (`TrialRuns.add` never overwrites one,
   item 26). The starter and every player within 8 of the altar in the altar's level (read from its position), alive,
   no spectator, in no run. A starter who is dead, dying or a spectator (who can reach the menu), or stands in another
   level than the altar's, is refused (Task 14 fix, Task 20 amendment). Players arrive on arcs south of C, each facing
   C (item 24): never in the beacon, the wall or a pillar, never nearer C than 27. Each player's teleport is guarded
   (Task 14 fix): one that throws stops neither the others nor the run, whose payment stays for a refund; a start that
   left nobody of its roster in the arena is called off at once with its refund (item 41).
7. **The cost and its refund.** The starter pays at the start (a seal per boss, from III the splitters); what was
   taken is kept on the run (`AscensionAltar.take` returns the taken stacks) and owed back at a stop or after a crash,
   unless the run was already won. The arena is placed before anything is taken: a missing template refuses the start
   with nothing paid (that refusal comes from the start itself, after the altar's menu has closed: the menu's own checks
   cannot see the template). A failed run's costs are spent. Creative starters pay nothing.
8. **The flow's times.** Arrival 100 ticks, pause 300 counted from the dead boss's removal (after its death scene),
   return 600, the beacon's confirmation window 100. A boss gone without a death (discarded) comes again after 40
   ticks; a boss no longer registered counts as beaten; both log a warning (coordinator answer 7). A corpse still there
   200 ticks after its death (`DEATH_WAIT`: the death scene's 140 and 60 more) is taken away; a boss whose spawn is
   refused (another mod cancels its join) is tried again after 40 ticks, and the fifth refusal in a row aborts the run
   with its refund (`MAX_SPAWN_REFUSALS`, Task 17 amendment): no run waits for good. The time runs from the first
   boss's spawn (the first that went through, item 30) to the last boss's death, pauses included.
9. **The bar.** The run's own vanilla boss bar: "First: <boss> · n s", "Next: <boss> · n s", "Return in n s",
   hidden while a boss fights (the boss shows its own). No custom payload, so the protocol stays.
10. **Who is in the run.** An active player is out when they die, log out, change level by any means, become a
    spectator or leave the arena's box (radius 48 round C, from 8 under the floor's bottom to C + 72, 16 over the
    barriers' top: item 42); one who leaves the box but stays in the level (flown over the barriers, fallen through the
    floor) is told why ("You left the arena: you are out of the Trial.") and brought back to the altar at once. One who logged out is owed a return to the altar at their next login; anyone who logs in inside the trial
    dimension without a run goes to their respawn point. A run's changes mark its saved data by themselves (item 26).
11. **Death keeps everything.** At `LivingDeathEvent` (lowest priority, not cancelled) every slot by index and the XP
    go into the stash, so nothing drops whatever `keepInventory` says; the respawn is next to the altar while it is a
    Trial Altar (never into a fluid: Task 9 fix), else the normal one; the stash comes back in the same slots where
    free. The stack on the cursor and the 2 x 2 crafting grid are stashed too (a death with the inventory open), and so
    are the drops other mods add (item 28). A charge vanilla's respawn lookup took from the player's anchor goes back
    when the altar's spot replaced the anchor's. A death another listener undid after this mod took the stash is caught
    at the next tick: the stash goes back, and the player, still in the arena, to the altar. A return without a
    standing altar (a login, the beacon) goes to the player's respawn point, a bed or anchor without using a charge.
    How the stash merges and restores: item 27.
12. **No building.** No player but a creative one places a block or uses a bucket item (`BucketItem`: water, lava, a
    fish bucket, the empty one; its right-click is cancelled, as NeoForge 21.1 has no bucket event; a powder snow bucket
    is refused as a block placement, and milk can be drunk) in the trial dimension and in any running arena's box (for
    the tests; coordinator answer 4), nor breaks a block there, but for the blocks the bosses raise (their arena edits:
    the Seraph's crystals, the Storm Titan's rods, the Sentinel's pylon end rods, the Tide Titan's reef), which break as
    in any fight (item 37). Boss edits are no player actions.
13. **Stop and crash.** A stop aborts every run (the boss discarded, the refund unless won, pending returns for those
    in the arena); runs found at a start are aborted the same way; the summoning rituals' stakes are owed back first
    (item 19). An aborted run is gone from the saved runs, so no second stop or start refunds it again. Items owed are
    delivered at the next login (added, the rest dropped at the feet), or at the respawn for a player who logs in dead,
    and only out of every arena (item 35).
14. **Rewards.** Paid to the players active as the last boss died (held at its death, checked to be in the arena then,
    item 32; paid at its removal after the death scene; a winner who logs out meanwhile is not paid, and with no winner
    online the run fails, item 33): per boss of the rush its win at the tier (`AscensionRewards` `recordWin`, then the
    kill), the rush's own progress, splitters x1.5 rounded down, coins x1.5 of the mean coin loot (fixed, exact in the
    menu: today Titans 15 900, Empire & Abyss 2 956 500, Stars 585 000, Great Rush 3 557 400); first win per rush and
    tier: a rush trophy and a Trial Star. No boss trophies and no single-fight splitters. What does not fit, or
    everything for a winner dead at the payout, is owed (`PendingItems`) and handed over at the return to the altar or
    the respawn, or at once to a winner already out of the arena (item 35): nothing is ever dropped in the arena. The
    order of the payment and the first win's claim: item 34.
15. **The rush trophy.** A block with `TIER` and `RUSH` properties, its item carrying both in the vanilla block-state
    component (no block entity); B2a's stepped starstone pedestal with the rush's emblem on a medallion (one model per
    rush), its rim, band and bezel in the tier's colour: plain starstone I, bronze II, silver III, gold IV, starlight V;
    blast resistance 1200, always dropped (its loot table copies rush and tier back), no piston moves it, its item
    fire-resistant and named "Stars Rush Trophy · Tier IV", pick-block keeping rush and tier, no EMC; all twenty in
    the creative tab (Task 18 fix). The item model picks the emblem by `Rush.ordinal()`: reordering the enum needs
    `runData`.
16. **The Trial Star.** Rarity epic, fire-resistant (as the Void Heart), EMC 500 000 000, twice the Void Heart's
    250 000 000 (coordinator answer 1), a flat sprite. What it crafts into is sub-project C's.
17. **Best times.** The server's best five per rush and tier, with the winners' names, in the altar's menu; written
    "6:12.6" (German "6:12,6"); a win's line says when it entered the list.
18. **The altar.** Obsidian's strength, a diamond pickaxe, protected from boss edits, no piston moves it, no block
    entity (runs are keyed by its position). Its menu's state goes as extra data at the opening (a snapshot; its counts
    checked when read, Task 20 fix); Start is the vanilla menu button `rush x 8 + tier`, checked again on the server
    (the starter still within 8 of the standing altar in its level, then every refusal of the start); a refusal is an
    action-bar line and keeps the menu open (a missing template's refusal and a start nobody reached come after the menu
    has closed: items 7 and 41).
19. **The rituals' stakes (decision H).** The titan altars, the celestial altars, the throne and the Abyssal Beacon
    record what a summon took (the offering copied before it is used up) and clear it once the boss is in the level (a
    spawn that fails stays refundable); leftovers at a stop or a start are owed to the payer, refunded before the runs'
    aborts. The pylon pays and spawns in the same tick and needs none. A creative payer records nothing. The stake is
    built from the tier's cost (`PendingItems.ritualCost`): a refund gives plain seals and splitters of the boss, as
    many as were taken, and the offering as a real copy. A refunded summon leaves its altar on its saved cooldown (the
    titan altars' `lastSummon`, the celestial altars' `last`): accepted (Task 22 amendment).
20. **Texts.** The Codex chapter is "The Trial" / "Die Prüfung" (`trial`, after "Ascension Tiers"); German rush names
    "Titanen", "Imperium & Abgrund", "Sterne", "Großer Ansturm", the trophies "Trophäe des Titanen-Ansturms" (and so
    on), the star "Prüfungsstern", the beacon "Rückkehrfeuer", the altar "Prüfungsaltar". The chapter states the Trial
    as built, its numbers checked against the code (`GuideTests.trialChapter`, the unlocks and the cap on a player too:
    Task 23 fix 2).
21. **The switch.** `ascension.trialEnabled = false` refuses new runs and shows the Trial as off in the menu; runs
    already going finish.
22. **The Leviathan's ring and its hint.** Each ring spot is reached over level ground from home (a gap, a step or a
    wall on the way stops its ray: no rift on another GameTest's floor or on the bench; Task 7 fix: a test with a step
    and a gap), and the ring has its own hint, "Nebula rifts tear open in the floor: keep out of them!" / "Nebelrisse
    reißen im Boden auf: bleib ihnen fern!" (`message.celestialascent.hint.nebula_rifts`, coordinator answer 2); the rim
    keeps its own line. The ring opens with arena changes off, mob griefing off or under a claim as well: its rifts are
    hazards, not arena edits.
23. **The menu's German lines.** The first win's rewards take up to four small lines (German); the best times'
    heading names the tier by its numeral only ("Bestzeiten (Stufe IV)"); the running line goes across the screen. A
    GameTest checks every line the screen draws, in both languages; a line that would overflow (a modded language pack,
    long names in a best time) ends with "…", a best time's full names in its tooltip (Task 21 fix).
24. **The arrival arcs** (Task 10 fix, coordinator decision). Players arrive on arcs south of C: the pad's (radius 30),
    then radius 33, then 27, a spot every 1.5 blocks along the arc, alternately east and west of the axis, up to 75
    degrees either side; spots within 1.5 of the beacon or a pillar are left out (computed, not listed): 151 spots of
    their own, and a larger roster shares the two outer arcs' 110. Each faces C (`TrialArena.arrivalYaw`, Task 12 fix
    2). The reason: the plan's column, three abreast from the pad inward, put the 19th player and those after 5 to 10
    blocks from C, where the first boss spawns 100 ticks later; facing north would turn the players at the arcs' ends
    away from the centre.
25. **Stale arena-edit records forgotten as a slot is placed** (Task 12 fix, coordinator decision).
    `TrialArena.place` calls `ArenaEditData.forgetIn` for the template's footprint before the clear pass: every
    record in it is dropped, no block touched. The reason: a crash mid-fight saves the records but not always the boss,
    and a new rush boss in that slot was refused every edit on those positions (another boss owns them) until the
    30-minute safety sweep, so it fought with its fallbacks. A slot being placed belongs to no live run, and the clear
    pass and the template rewrite every block those records cover. Never on a box where a fight runs (Task 13 fix).
26. **A run marks its saved data by itself** (Task 5 fix). Every mutator of `TrialRun` calls an `onChange` hook that
    `TrialRuns` sets as it adds or loads the run (and unsets as it removes it); `add` returns false and adds nothing
    at an altar a run already holds (the start then pays back in the same tick); `load` drops a run with its slot off
    the grid or no level, keeps only rostered players active, and keeps the first of two runs saved at one altar. The
    reason: one forgotten `setDirty()` in the flow would make a stop or a crash restore a stale phase, boss index or
    active set (a wrong refund, a boss fought twice, a player lost).
27. **The stash merges and restores safely** (Task 3 fix, Task 16 fix, Task 18 fix). A second `stash` while one is
    held (a death handler firing twice, a second death before the respawn) never overwrites it: the held slots and
    altar stay, what the second call finds goes into its extra stacks, and the XP is summed in points. The restore
    takes the stash first (its data removed) and places; should anything throw midway, what was not placed goes back
    into the attachment, so nothing is lost and nothing given twice, and the next tick's rescue tries again after 100
    ticks (a countdown, cleared at a stop, a start and a logout, so a world loaded anew waits for nothing). One stack
    that no longer parses (a removed mod's item) costs only itself. The reason: the plan's stash lost everything on a
    second call, and its restore either lost the rest or doubled it when a listener threw.
28. **Accessory drops and open menus** (Task 16 fix, Task 18 fix). The drops other mods add at `LivingDropsEvent` (the
    slots of Curios and other accessory mods) for a player whose death in a run took a stash this tick go into the
    stash's extra stacks, and the drops are cancelled (LOWEST, only if not cancelled). At a logout in a run the cursor's
    stack, the 2 x 2 grid and another open menu's temporary grid (a crafting table's, an anvil's: the close's tosses
    caught) go into the inventory before the save, what finds no room into the stash. The reason: in the arena all of
    it would drop where the run's end sweeps, and the logout's own close drops it after the save.
29. **The beacon's real second use** (Task 17 fix). The second use confirms only from `MIN_GAP` (10 ticks) after the
    latest use and within the window (100) from the first; a use inside `MIN_GAP` changes nothing (no message), a use
    after the window asks again. The reason: the client repeats a block's use every 4 ticks while the key is held, so a
    press of a fifth of a second counted as both uses and the player was out before reading "use again" (the last one
    out fails the run): the spec's confirmation was defeated.
30. **The clock starts at the first spawn that goes through** (Task 17 fix): `startTick` is set when the first boss's
    join succeeds (`TrialRun.spawned`), not before it. The reason: every refused first spawn added about 41 ticks to
    the time.
31. **Crash leftovers cleared on arrival** (Task 17 fix, Task 19 fix). At the arrival's end, before the first boss,
    the arena is swept and its items and XP orbs discarded, sparing what belongs to the run's players (the stacks they
    threw, their projectiles, their tamed animals; since item 38 also what any sweep given the roster spares); a run's
    end discards items and XP too (Task 17 amendment). The
    reason: after a crash the runs are aborted at the start, before the arena's entities have loaded, so that end swept
    nothing and the items, orbs and minions came back in the next run at the slot; by the arrival's end the forced
    chunks' entities are in.
32. **Winners checked as they are held** (Task 19 amendment). At the last boss's death only the active players who are
    in the arena then (`TrialFlow.inArena`: online, in the run's level, alive, no spectator, in the box) are held as
    winners. The reason: the active set is cleaned only at the flow's next step, so a player killed or gone in the
    very tick the last boss died would have been paid.
33. **A win without a winner fails** (Task 19 amendment). If no held winner is online when the last boss is removed,
    the run fails: no best time without names, no rewards, its costs spent.
34. **The payment's order and the claim** (Task 19 fix, Task 21 fix, Task 23 fix 2). `TrialRewards.pay` gives the
    items in turn, each held or owed (`give` owes what the inventory did not take, also if it throws); the first win's
    claim is spent as soon as its items (the trophy and the Trial Star, counted from the list) are held or owed; a
    stack that throws makes every later stack owed and spends the claim if it is not yet spent (a claim that throws
    too is added to the stack's exception as suppressed); the progress (the rush's, then each boss's win and kill) is
    recorded in any case, then the exception goes on, and the flow logs it and pays the others. The reason: a payment
    cut short by another mod's inventory must neither pay the once-only trophy and star a second time at the next win
    nor lose them or the win's progress.
35. **Deliveries only outside the arena** (Task 19 fix, Task 4 fix). Every delivery of owed items goes through
    `TrialFlow.deliverOwed`, which keeps them owed while the player is in the trial dimension or a running arena's box;
    `PendingItems.deliver` gives nothing to a dead player (the respawn does). A winner already out of the arena at the
    payout (given up during the death scene, or died and respawned at the altar) gets what did not fit at once. The
    reason: the rest of a delivery drops at the player's feet, which in an arena the run's end sweeps away (the
    once-only trophy and star with it), and a dead player's inventory is not the one they respawn with.
36. **The Void set's rescue keeps to its level** (Task 8 fix, a bug from before B2b). The rescue from the void
    remembers each wearer's last footing with its level and puts them back only on a footing of the level they fall
    in (the overworld's spawn as the fallback only in the overworld); in another level with no footing there is no
    rescue. The reason: a fall into the trial's void could put the wearer on a footing of another level, void there,
    and loop until void damage killed them.
37. **The bosses' own blocks break in the Trial** (final fix, the review's Critical). In the trial and a running arena
    a non-creative player may break a block that is a boss's arena edit (`TrialEvents.onBreak`,
    `ArenaEditData.isBossPlaced(pos, state)`): the Astral Seraph's pillar crystals (its ward: a hit takes 70 % while
    one stands) and choir crystals (its heal), the Storm Titan's lightning rods, the Sentinel Construct's pylon end
    rods, the Tide Titan's reef. Everything else stays refused, and placing too. Such a block drops nothing
    (`ArenaLoot`), and the edits are restored after the fight. The reason: decision D9 refused every break, so the
    fights' "break it" counterplay was gone in the Trial (the Seraph kept its ward for good). Test
    `b2b_build_boss_blocks`: a survival player breaks the three crystals (the ward is gone), a rod and an end rod (that
    pylon zaps no more), while a Trial Stone floor block and a cover pillar's Trial Bricks stay refused; with the
    exemption taken out it fails.
38. **The sweeps spare the players' things** (final fix). The pause's and the win's sweeps get the roster, as the
    arrival's clearing did: the roster's projectiles and tamed animals stay, and so does every trident a player may
    pick up (pickup not `DISALLOWED`: a player's, whoever owns it now, its thrower logged out or dead, or a warded boss
    that reflected it), every vehicle (boats, minecarts with what they carry), armor stand and hanging entity (item
    frames, paintings). Bosses, minions, the bosses' projectiles (a Tide Titan's trident, which no player may pick up),
    warning zones and effects go; a run's end still sweeps everything. The coordinator's "tridents, whoever owns them"
    is keyed on the pickup so the Tide Titan's own tridents still go. The reason: a thrown trident, a boat or a
    minecart with its load, an armor stand, an item frame or a painting were destroyed at every pause and at the win.
    Test `b2b_pause_spares` (fails with the new exemptions taken out: the roster alone spares no frame).
39. **A full logout keeps the XP** (final fix). `TrialStash.restore` sets the XP only from a stash that holds some
    (level, total or progress not 0); a merge keeps the summed XP as before. The reason: a logout's open inventory with
    no room goes into a stash with no XP (`keepOpenInventory`), and its restore after the login set the player's XP to
    0. Test `b2b_leave_full_xp` (36 full main slots and a stack on the cursor, a real logout and login).
40. **A rush's guards and wraiths drop nothing** (final fix). The guards a rush Colossus calls share its rush
    (`EnderColossus.callGuard` sets their `rushRun`): killed on their own they drop no loot and no XP and record no
    kill. `TrialEvents.onJoin`'s stale check skips minor bosses (a guard is never its run's current boss, and leaves by
    its own checks once its Colossus is gone); `TrialFlow.onBossDeath` already ignored anything but the run's current
    boss. A rush Sovereign's Void Wraiths drop nothing either (`VoidWraith.inRush`, saved, taken from the Sovereign as
    the wraith is called). The reason: the guards' full loot table rolled per player and the wraiths dropped void
    essence and XP, in a rush whose bosses drop nothing. Tests `b2b_boss_guard_rush` (also fails with the stale check
    not skipping minor bosses: the guards are discarded as they join), `b2b_boss_guard_plain` (a plain Colossus's
    guard still drops its loot), `b2b_boss_wraith_rush`, `b2b_boss_wraith_plain`, and the run `b2b_win_empire`.
41. **A start nobody reached is called off** (final fix). Should no player of the roster be in the arena after the
    start's teleports (every one failed or was cancelled), `TrialStart.tryStart` aborts the run at once
    (`TrialFlow.abortNow`: the refund handed to the starter, the "called off" line to the roster) and returns null. The
    reason: the next step found nobody and failed the run with its costs spent, for teleports nobody chose to miss.
    Test `b2b_start_nobody` (every player on a pig whose dismount throws).
42. **Leaving the arena says why; the box's top** (final fix). A player the flow drops for leaving the arena's box gets
    "You left the arena: you are out of the Trial." / "Du hast die Arena verlassen: Du bist aus der Prüfung
    ausgeschieden." before the return to the altar (`b2b_flow_failure` checks it). The box reaches C + 72
    (`TrialArena.TOP`: 16 over the barriers' top at C + 56; it was C + 64), for `inside` and the sweep's `box` alike.
    The reason: a player dropped from the run was not told why, and one thrown or carried over the barriers inside
    the ring was out at 8 blocks over their top.

### Known limits

Accepted, each with its reason:

- **A grave mod above LOWEST.** A grave or corpse mod that takes a dying player's things before this mod's LOWEST
  listeners (at the death, or by cancelling the drops) keeps them: its grave stays in the arena, out of reach after
  the respawn at the altar, and the run's end or the next placement at that slot clears it. The stash is taken last
  on purpose, only for a death no listener cancelled (another mod's revive), so a mod that acts earlier comes first.
- **A later LOWEST drops listener.** A mod that registers its own LOWEST `LivingDropsEvent` listener after this mod's
  can still add drops after the stash took the others: those drop in the arena as usual.
- **A hard kill without any save can pay a refund twice.** The player's file and the world's saved data are written
  at different moments; killed with neither a stop nor an autosave after a refund was handed over and the player's
  file written (a logout), the next start still finds the refund owed (or the run saved) and pays it again. Vanilla
  has the same limit for anything moved between a player and the world.
- **A stop during the last boss's death scene refunds instead of paying the win.** The run is still in its fight (the
  win comes at the boss's removal), and the winners held at its death are not saved: the stop aborts it with its
  refund, and nobody is paid the win or enters a best time.
- **A refunded ritual gives plain seals and splitters and keeps the altar's cooldown** (item 19): a seal or splitter
  that carried a custom name comes back plain, and the titan or celestial altar waits out its saved cooldown before
  the payer can summon again.
- **An offline winner at the payout is not paid.** A winner who logs out during the last boss's death scene gets
  nothing: the rewards go to the held winners online at its removal (item 14).
- **A crashed run's placed things stay until the next run's end.** The arrival's clearing spares what any sweep given
  the roster spares (item 38): a boat, an armor stand, an item frame or a trident a player may pick up that a crashed
  run left at the slot stays through the next run there, and goes at its end.
- **Over the box is out.** A player above C + 72 (or below 8 under the floor's bottom, or 48 out) is out of the run and
  brought back to the altar (item 42), whatever carried them there.

### Closing runs

On `40f31e66`: Tasks 1 to 25 with their fixes, 48 commits since the base (`1244edfc`): one per task and 23 review
fixes (Tasks 2 to 5 and 7 to 23, and second fixes for Tasks 12 and 23).

- **The full suite three times in a row** (`./gradlew runGameTestServer`): "All 1663 required tests passed" each time,
  in 8.9, 8.6 and 8.6 minutes. That is 1528 at the base plus the 135 tests B2b's tasks and review fixes added (the
  plan's 73 counted no fixes). No run failed, so there is no flake to record.
  - Slower than B2a's 3.1 minutes, but not because of B2b. The `b2b_` batches take 96 of the third run's 501 seconds
    (from the batch start times).
  - The rest slowed down overnight with no server-side change. The same 1662 tests ran in 230 seconds on `298a92b0`
    (2026-12-07) and in 493 seconds on `046f283e` (2026-12-08), whose only change is the client's `Showcase`.
    `ruins_magma` alone went from 5 or 6 seconds to 26.
  - Two earlier slow spells (2026-12-05 evening, 2026-12-06 22:41) ended without a code change.
- **`./gradlew build` and `./gradlew runData`**: both successful; `runData` left the tree clean.
- **Encodings.**
  - Every file B2b added or changed since `957ea80c` (131: 63 `.java`, 44 `.json`, 6 `.md`, 3 `.py`, 14 `.png`,
    1 `.nbt`) decodes as strict UTF-8, with no byte order mark and no U+FFFD. All 116 text files were checked.
  - No working copy mixes line endings (32 CRLF, 84 LF), and no committed text file has a CR.
- **The Leviathan's bench rows** (`-Pbench -PtestOnly='^bench_.*nebula_leviathan'`): 12 of 12 passed in 55 seconds.
  Every median equals B2a's closing bench tick for tick, so the ring of rifts (Task 7) finds no ring on the bench:

| Fight | B2a | Now |
|---|---|---|
| Relaxed solo | 1719 | 1719 |
| Standard solo | 2811 | 2811 |
| Finale solo | 3799 | 3799 |
| Relaxed 4 players | 2203 | 2203 |
| Standard 4 players (4p / solo) | 4053 (1.442) | 4053 (1.442) |
| Finale 4 players | 6033 | 6033 |
| Tier II, III, IV, V | 3266, 3643, 4358, 5099 | 3266, 3643, 4358, 5099 |
| Stretch II to V | 0.965, 0.923, 0.966, 1.005 | 0.965, 0.923, 0.966, 1.005 |
| Tier V survey: cap, largest hit, largest add hit | 91.76, 91.76, 37.50 | 91.76, 91.76, 37.50 |

- **The attack survey** (`bench_survey_nebula_leviathan`) passed too.
  - Its typical hit, 14.0, is its `BossReference` pin.
  - Its stage-3 ambient row notes `no_rim_rifts`, as recorded under "Attack survey (2.0)".
- **The gallery**: Task 24's shots, `run/screenshots/ca_hud_b2b_*.png`, in English and German.
  - They show the altar's menu (also with a locked rush's tooltip), the arrival with the run's bar, the colosseum
    from above, and the first boss's intro card with its tier and its bar.
  - Then the pause's bar, the Return Beacon, the Trial's blocks and items, and the rush trophies.
  - The same run retook B2a's altar refusal (`ca_hud_b2a_altar_refused*.png`, in the gallery as `_v2`).
  - There was no new client run: the coordinator builds the gallery from these shots.
- **The preview jar**: `./gradlew jar -Pmod_version=2.0.0-preview10` built
  `build/libs/celestialascent-2.0.0-preview10.jar`. Its `neoforge.mods.toml` says version 2.0.0-preview10.
  - It was copied to `C:\modwork\ca_feature\preview\`, next to the earlier previews (`gradle.properties` unchanged).
  - The coordinator makes the preview's gallery from it (spec §4, build order).

### Final fix

On `f568d5da`, after the final integration review (not ready: one Critical, three Important, six minor findings), with
the coordinator's decisions. The behaviour changes are decisions 37 to 42 above; the rest:

- **Docs slips** (BALANCE B2b, the Codex): the arena tests check the floor's top and the 5 blocks over it (decision
  "The titans in the colosseum"); the no-building rule names bucket items (`BucketItem`; a powder snow bucket is
  refused as a placement, milk can be drunk); the beacon's `MIN_GAP` counts from the last click (the Codex said "after
  the first"); the missing template's refusal comes after the altar's menu closed (decisions 7 and 18); the arrival pad
  is at C + (0, -1, 30), the first player standing on it at C + (0, 0, 30) (decision 4, "The arena and the bosses").
- **Test hygiene.**
  - The four winning tests (`b2b_flow_sequence`, `b2b_flow_won_empty`, `b2b_beacon_won`, `b2b_stop_won`) clear the best
    times they add (`TrialTestKit.clearBestTimes`: now and when the test ends), as the new run tests do.
  - The ritual tests hand the payer's pending stakes and owed items to the test's end, passed or failed
    (`TrialRitualTests.stakesGoWithTheTest`).
  - `refusalsTakeNothing` starts every run through the kit (a `start` overload with the arena's level), so a start
    that went through after all is ended with the test.
  - The switches' restores (`TrialPureTests.restoreConfig`, `TrialPlayerTests.restoreTiers`) put back the value from
    before the test, not `true`.
  - `b2b_saves` stays shared by `TrialPlayerTests` and `TrialSaveTests`: none of their tests reads a server-wide store
    (each makes its own `TrialRuns`, `PendingItems` or `TrialRecords`, or works on its own player's attachments).
  - The test grids are a whole row of slots apart (`TrialTestKit.GRID_SPACING`, 32 x 2048), so a test's slot 4 is no
    longer the next test's slot 0.
- **Test robustness.**
  - `b2b_flow_sequence` reads the first boss's spawn tick from a join listener of its own, not from the boss's
    `tickCount`: with `-Dcelestialascent.test.lateBoss=5` it passes, where the old derivation fails (66 against 61).
  - `b2b_ritual_join` waits until the throne's spawn was tried and refused (it passed before the attempt).
  - `b2b_arena_colossus` checks the two guards captured at stage 2, before the Colossus's discard.
- **Coverage**: a Titans run (`b2b_win_titans`: the four titans in ladder order) and an Empire & Abyss run
  (`b2b_win_empire`: the Colossus's stage change calls its guards, which share the run's rush and stay; one killed by a
  player drops nothing), each to a win paid once (trophy, star, coins, no splitters at tier I, one best time, one line).
- **Runs**: the full suite three times in a row, "All 1673 required tests passed" each time (1663 and the ten new
  tests), in 8.8, 8.8 and 8.9 minutes.
  - A run before them failed one test, `afailedtestcleansupafteritself` ("its boss thrown off the floor is removed
    (null)"): the flake B1 and the Stars lane recorded with the same message, unrelated to the Trial. The three runs
    after it passed.
  - `./gradlew runData` left the tree clean.
  - Every file the final fix changed (26: 22 `.java`, 2 `.json`, 2 `.md`) decodes as strict UTF-8, with no byte order
    mark and no U+FFFD; no working copy mixes line endings, and no committed blob has a CR.
  - The preview jar: `./gradlew jar -Pmod_version=2.0.0-preview11` built `build/libs/celestialascent-2.0.0-preview11.jar`
    (its `neoforge.mods.toml` says version 2.0.0-preview11), copied to `C:\modwork\ca_feature\preview\`
    (`gradle.properties` unchanged).

## B3a: the Zenith and the knight

Plan: `docs/superpowers/plans/2026-12-09-endgame-b3a-zenith-knight.md`. Decisions: `docs/superpowers/plans/2026-12-09-endgame-b3a-decisions.md`. Spec: `docs/superpowers/specs/2026-12-09-endgame-b3-final-boss-design.md` (B3a parts, §4.5).

### Anchors at the start of B3a

Base commit: `1120fb8d` (the decisions commit; only docs since b4b5f353; the plan commit `704b70a4` sits on top and changes only docs). Full suite: 1673 tests.

| Symbol | File:line |
|---|---|
| TrialRun fields level/slot/centre | `src/main/java/com/celestialascent/trial/TrialRun.java:70` |
| TrialRun constructor | `src/main/java/com/celestialascent/trial/TrialRun.java:103` |
| TrialRun.lastBoss | `src/main/java/com/celestialascent/trial/TrialRun.java:149` |
| TrialRun.save | `src/main/java/com/celestialascent/trial/TrialRun.java:306` |
| TrialRun.load | `src/main/java/com/celestialascent/trial/TrialRun.java:335` |
| TrialRuns.freeSlot | `src/main/java/com/celestialascent/trial/TrialRuns.java:91` |
| TrialRuns.arenaAt | `src/main/java/com/celestialascent/trial/TrialRuns.java:99` |
| TrialStart.refusal | `src/main/java/com/celestialascent/trial/TrialStart.java:40` |
| TrialStart.whoGoes | `src/main/java/com/celestialascent/trial/TrialStart.java:59` |
| TrialStart.tryStart | `src/main/java/com/celestialascent/trial/TrialStart.java:88` |
| TrialFlow.inArena | `src/main/java/com/celestialascent/trial/TrialFlow.java:143` |
| TrialFlow.spawnBoss | `src/main/java/com/celestialascent/trial/TrialFlow.java:204` |
| TrialFlow.win | `src/main/java/com/celestialascent/trial/TrialFlow.java:254` |
| TrialFlow.fail | `src/main/java/com/celestialascent/trial/TrialFlow.java:300` |
| TrialFlow.end | `src/main/java/com/celestialascent/trial/TrialFlow.java:311` |
| TrialFlow.returnToAltar | `src/main/java/com/celestialascent/trial/TrialFlow.java:339` |
| TrialFlow.deliverOwed | `src/main/java/com/celestialascent/trial/TrialFlow.java:383` |
| TrialFlow.onBossDeath | `src/main/java/com/celestialascent/trial/TrialFlow.java:389` |
| TrialFlow.abort | `src/main/java/com/celestialascent/trial/TrialFlow.java:447` |
| TrialFlow.beacon | `src/main/java/com/celestialascent/trial/TrialFlow.java:480` |
| TrialFlow.syncBar | `src/main/java/com/celestialascent/trial/TrialFlow.java:499` |
| TrialEvents.onJoin | `src/main/java/com/celestialascent/trial/TrialEvents.java:145` |
| TrialEvents.onDeath | `src/main/java/com/celestialascent/trial/TrialEvents.java:160` |
| TrialEvents.onRespawnPosition | `src/main/java/com/celestialascent/trial/TrialEvents.java:241` |
| TrialEvents.welcome | `src/main/java/com/celestialascent/trial/TrialEvents.java:349` |
| TrialEvents.buildingRefused | `src/main/java/com/celestialascent/trial/TrialEvents.java:377` |
| TrialArena.sweep(level, centre, spare) | `src/main/java/com/celestialascent/trial/TrialArena.java:260` |
| TrialArena.discardDrops(level, centre, spare) | `src/main/java/com/celestialascent/trial/TrialArena.java:293` |
| Rush constructor (bosses filter) | `src/main/java/com/celestialascent/trial/Rush.java:55` |
| Travel.starryNight | `src/main/java/com/celestialascent/core/Travel.java:32` |
| Abyss.ASCENSION_ALTAR | `src/main/java/com/celestialascent/abyss/Abyss.java:95` |
| StationBlockEntity.saveAdditional | `src/main/java/com/celestialascent/core/station/StationBlockEntity.java:176` |
| CelestialBoss.STAGES | `src/main/java/com/celestialascent/boss/CelestialBoss.java:392` |
| CelestialBoss.ACCENT | `src/main/java/com/celestialascent/boss/CelestialBoss.java:399` |
| CelestialBoss.customServerAiStep: phaseFor | `src/main/java/com/celestialascent/boss/CelestialBoss.java:1428` |
| CelestialBoss.beginPhase | `src/main/java/com/celestialascent/boss/CelestialBoss.java:2105` |
| CelestialBoss.finalDamage | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3059` |
| CelestialBoss.dropFromLootTable: giveOwned per recipient | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3548` |
| CelestialBoss.phaseVariant | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3974` |
| CelestialBoss.registerControllers | `src/main/java/com/celestialascent/boss/CelestialBoss.java:4032` |
| BossBarOverlay notches | `src/main/java/com/celestialascent/client/BossBarOverlay.java:137` |
| BossRenderer stage textures | `src/main/java/com/celestialascent/client/BossRenderer.java:33` |
| VoidSovereign.dotStrike | `src/main/java/com/celestialascent/abyss/VoidSovereign.java:1523` |
| VoidWraith.setSovereign | `src/main/java/com/celestialascent/abyss/VoidWraith.java:134` |
| OneShotCap.bossPath | `src/main/java/com/celestialascent/boss/ascension/OneShotCap.java:132` |
| GroundedEffect.tick | `src/main/java/com/celestialascent/effects/GroundedEffect.java:131` |
| BossReference.BOSSES | `src/main/java/com/celestialascent/boss/difficulty/BossReference.java:53` |
| AttackSurvey stage loop | `src/main/java/com/celestialascent/test/AttackSurvey.java:643` |
| animkit STAGE_IDLE | `tools/art/animkit/contract.py:18` |
| animkit HEAD_FREE | `tools/art/animkit/clip.py:130` |

### The damage table

The First Ascendant's typical hit is 24, measured by B3b's bench ("Bench (B3b Task 25)"; B3a's provisional row had 22, decision E12), and the rows below are the code's at 24: R1 = every hit in [12, 48], R2 = an attack's total on one player ≤ 60 (84 for an ultimate, none in B3a), R3 = damage over time ≤ 12 a second. The constants are `ascendant/AscendantDamage.java`; `AscendantDamageTests.everyNumberKeepsR1R2R3` checks every row. In phase 4 every attack leaves a shadow that repeats its last hit pattern 40 ticks later (decision E5); its damage is that hit's, and it counts toward the attack's R2.

| Attack / source | Phases | Hits on one player (phases 1–3) | Phase 4 hits | Shadow | Worst total | Rule |
|---|---|---|---|---|---|---|
| `crown_combo` | 1–4 | 14, 14, 18 (each strike once) | 12, 12, 16 | 16 | 46; phase 4: 40 + 16 = 56 | R1, R2 |
| `ascendant_lunge` | 1–4 | 24 once | 24 | 24 | 24; phase 4: 48 | R1, R2 |
| `verdict` | 1–4 | slam 30 (r ≤ 3) or ring 22 (3 < r ≤ 9), once | same | ring 22 | 30; phase 4: 52 | R1, R2 |
| `riposte_stance` counter | 1–4 | 36, once per hitter | 36 | none (no area) | 36 | R1, R2 |
| Elemental Blade storm jump | 1 | half the hit to 0.5 down, never under 12; once per attack, never to a player that attack already hit | — | — | crown: 12 + 14 + 18 = 44 | R1, R2 |
| magma patch (blade rider) | 1 | 8 per pulse, every 20 ticks (DotGate) | — | — | 8/s | R3 |
| `elemental_cascade` | 1 | 24 once (four circles) | — | — | 24 | R1, R2 |
| `elemental_wave` | 1 | 26 once | — | — | 26 | R1, R2 |
| pylon beam (signature) | 2 | 20 once per beam | — | — | 20 + afterglow 2 × 8 = 36 | R1, R2 |
| beam afterglow | 2 | 8 per pulse, every 20 ticks (DotGate), 40 ticks (tier IV 60) | — | — | 8/s | R3 |
| `blink_chain` | 2 | 18 per line, each line once | — | — | 54 | R1, R2 |
| `imperial_lance` | 2 | 16 per ring pulse, three pulses, each once | — | — | 48 | R1, R2 |
| constellation (signature) | 3 | 22 once per drawing | — | — | 22 | R1, R2 |
| `starfall` | 3 | 17 per wave, three waves, each once | — | — | 51 | R1, R2 |
| `star_crescent` | 3 | 20 out, 20 back, each once | — | — | 40 | R1, R2 |
| `void_grasp` | 4 | ring slash 26 once | 26 | 26 | 52 | R1, R2 |
| `void_rift` | 4 | 20 once (the line opening) | 20 | 20 | 40 | R1, R2 |
| void hole edge (signature) | 4 | 6 per pulse, every 20 ticks (DotGate), while open | — | — | 6/s | R3 |

### Decisions taken where the spec was silent

1. The run's arena is saved flat in the run's tag: B2b's top-level `Level`, `Slot` and `Centre` stay, `Arena` (the template id) and `Kind` are new; a tag without them is a B2b colosseum rush. (`TrialSaveTests.loadDropsInvalidRuns` edits the top-level keys, so they cannot move into a sub-tag.)
2. `ArenaKind.ZENITH` and the Zenith's pure geometry (`zenith/ZenithArena`: box, arrival, boss spawn) come with the run refactor (Task 2), so per-kind slots can be tested there; the template and its blocks come in Task 5.
3. The places that check "the run's altar still stands" accept either altar block (a Trial Altar or the Ascension Altar): the death stash and the pending returns store only the altar's position, not the run's kind.
4. His idle and walk loops per realm follow the code's naming, `idle`, `idle_p2`, `idle_p3`, `idle_p4` (and the same for `walk`), plus `phase4`: the 2.0 contract's names are final in `CelestialBoss.fullAnimationNames`, so `idle_p1` cannot replace `idle`.
5. "Shallow water" in the Elements realm is prismarine, not a fluid: a water source on the open islands would flow over the quarters and off the rim.
6. A player in the Zenith outside any run (a stale chunk, a command) goes to their respawn point: at a login, and, unless creative, below the rescue's line (the floor − 12) instead of the fall rescue (planner's open question 8). A run's player outside the run's box is not that: the run's own step drops them with the "left the arena" line, back to the Ascension Altar (Task 9 fix).
7. The temporary end has two hooks: `FirstAscendant.finalDamage` turns the blow that reaches 40 % into his death (its dealer's kill, DEATH scene and loot), and `customServerAiStep` ends him the same way when anything else sets his health below the break (`genericKill`, which passes a scene's invulnerability); `ENDS_AT_BREAK` switches both (open question 10). The blow's dealer gets a loot share even under 5 % of the damage dealt, accepted for B3a only (Task 6 review). *Done in B3b: the temporary end and its loot share are gone (B3b decision 1).*
8. The Stars realm turns the floor to star glass and darkens the sky. The client reads his synced phase (`CelestialBoss.PHASE`), so there is no payload. `ascendant/StarsSky` holds the rule: `approach` fades the stars and nebulae to 15 % over 40 ticks and back, and `takesTheStars` is true for a living knight in the Stars realm. `client/ZenithSky` steps it each client tick, in the Zenith, while such a knight is within 96 blocks. `SkyRenderer.FallenStarsEffects` scales its stars, nebulae and fog by it (the fog to half). Outside the Zenith nothing changes (coordinator's answer 11, overruling open question 11).
9. The Zenith's refusals come in B2b's order and speak of the ascent, under keys of their own (`zenith.celestialascent.*`, through `RunTerms.textPrefix`): the shared checks up to "already in a run", then the Zenith's own (the Void Sovereign beaten, the tier unlocked, a sigil, the tier's cost), then a free arena, and at the start the template (open questions 12, 13).
10. The constellation chapter's list names The Crown in B3a, because the constellation ships (open question 16).
11. A Zenith run's returns and deliveries use the Trial's login and delivery lines (`trial.celestialascent.returned`, `trial.celestialascent.delivered`) (open question 17).
12. His bar and TRANSITION card read `stage2` to `stage5`: the realms' names, then "Ascended" (decision E2, open question 18). The realm cards `realm.<key>` that decision E2 names are in both lang files, but no code reads them in B3a: stage 1 has no card, and `stage2` to `stage4` carry the same text. `AscendantTextTests` keeps them on its list, marked reserved; B3b wires them or drops them (Task 22 review). **B3b dropped them** (its Task 20): the card reads `stage2` to `stage5` with his line under it, and `AscendantTextTests` pins that no `realm.<key>` is left.
13. `OneShotCap.limit` reads the share of `BossReference.BASE_HEALTH` for every row, so his provisional row keeps the 16-after-armor rule; Task 6 checked first that every earlier row's health is `BASE_HEALTH`, so the ten bosses' caps do not move (open question 19, coordinator's answer 19).
14. A participant who dies during his DEATH scene gets nothing at the payout: decision H pays those alive and in the arena then (open question 20).
15. His arena changes happen only on a Zenith throne (`throne()`: the floor under his home is Zenith Stone, read at each realm's setup). Summoned anywhere else he fights with his kit and signatures and changes no block. The Ender realm's pylons stand in as marked spots on the ground, and the Void realm's holes as void zones; decision 26 has both (open question 21).
16. The lit gate shows the realm (one lamp per realm phase); the blade's colour shows the element (open question 22). A synced byte (`BLADE_ELEMENT`, set each AI step, and to none at his death) drives `CelestialBoss.boneTint(bone)`, which is no tint by default; `BossRenderer` multiplies the tint into a bone and its children, on the model's pass and the glow's (Task 23). His tinted bone is `blade` (`FirstAscendant.BLADE`): the blade and its burning fuller, a child of `sword` with no turn and the sword's pivot, so every pose and every seam check is unchanged; the hilt (grip, pommel, guard and its star, ricasso) stays on `sword`, in gold (Task 23 fix). The element's dust is sparse and runs along his blade, two motes every 5 ticks at random points between its root and its point, placed from his rest grip in his body's frame (`ElementsRealm.BLADE_ROOT`, `BLADE_POINT`, `bladeAt`), which his Elements idle holds to within 0.1 of a block and his walk to within 0.25; none while an attack of his runs or he reels from a stagger, as the server cannot follow their clips (`ElementsRealmTests.theDustFliesOnlyWhileHeIsFree` reads it from the particles a player near receives; the carry-overs before the closing). Until the Task 23 fix it puffed 0.8 before his chest and hid his chest star.
17. The echoes' look (`client/EchoLook`): translucent and tinted, the GeckoLib minions through their renderer's colour and render type, the Void Wraith through a small `VexModel` subclass (open question 23).
18. The shadow's line ("dodge twice", decision J) comes to each player with the first of his shadows they are near (within 48 blocks on each axis: `playersNear(48)` grows his box by 48, a box, not a radius). An unsaved set holds the players shown, so a player far off at his first shadow, or one who comes later, still sees it once, and nobody sees it twice (Task 22; per player since Task 24), but for one case: the set is not saved, so a knight summoned outside a run and reloaded in his Void realm shows it once more. A Zenith fight never goes on across a reload. Only a shadow in the Void phase brings it.
19. JEI's summoning blocks come from one list, `BossSummons.summoningBlocks()` (the Ascension Altar the eleventh); the Zenith Sigil has an info page like the Ascension Seal's. His summon page names his echoes, his nine kinds in turn (`CelestialBoss.shownMinions()`, by default the one `shownMinion()`).
20. His crown carries four realm gems (`gem_elements_lit`, `gem_ender_lit`, `gem_stars_lit`, `gem_void_lit`) in the realm colours of `Realm`, and only the active realm's gem shows lit. Decision K's list (frost blue, tide teal, storm yellow, magma orange) named the blade's element colours by mistake. The blade's colour shows the current element in the Elements realm. The crown fits his epithet, "Fallen Crown of the Four Realms" (coordinator's answer 6 to open question 6).
21. The showcase's shots come from the real Zenith (Task 23, `Showcase.b3aShots()`); the coordinator builds the gallery's section B3a from them, outside the plan (decision M15, coordinator's answer 9). Hints skip creative players, so one shot shows a hint line on a survival camera's HUD: in the German ascent, right after his card, the blade's first hint (`hud_b3a_hint_de`, Task 23 fix).

The coordinator's later decisions, from the reviews (22 to 31):

22. **Hazards and blows** (Task 13 fix; PHASE3.md's rule). Each hit carries its class (`hit` and `land(e, damage, pattern, hazard)`, through `CelestialBoss.strike(e, damage, hazard)`). His hazards (`boss_hazard`: past shields, no knockback, no blade rider) are Starfall, the constellations, Imperial Lance's rings, Fourfold Cascade's circles (each with its own element), the pylon beam and its afterglow, the magma patch, the rift's line and the void holes' edges. Every other hit is a blow: the kit, the Verdict's ring, the wave, the storm jump, the blink cuts, the crescent, Void Grasp's ring slash, the echoes. A blade rider and the counter's push come only with a blow that lands, not with one a shield blocks (Task 11 fix). A shadow repeats its hit's class. PHASE3.md's table has his row.
23. **The warning is the contract** (Task 10 fix 2, Task 13 and 14 fixes): no hit lands outside a warning that stands on its tick. A Verdict whose landing no longer fits at the impact fizzles: gold dust and a hiss of its own, no hit, no shadow. A lunge needs room to start (`KnightMotion.canWalk`). A warning drawn as an attack starts stands until its hit (`untilHit`). The later waves' warnings (Starfall's, the crescent's way back, Crown Strike's later cones) are drawn in their own colour and stand to their hit. The rift opens holes only within its warning, 2 to 15 blocks out.
24. **The realm spreads in rings** (Task 11 fix). A realm's floor change (the quarters, the star glass, the cracked ring) spreads from its inner edge to its outer one over 12 ticks (`FirstAscendant.spreadOverFloor`, `REALM_SPREAD_TICKS`): some 2000 edits over 12 ticks, not in one. The teardown is instant, and a ring still to come checks the realm's epoch.
25. **Fixed tags, only the rods to break** (Task 11 fix, Task 12). His realm floors, the lit lamps and the Ender cover (the pillars and the pylons' bodies) are fixed (`ArenaEdits.fixed`, the tag prefix `fixed/`): only a creative player breaks them. Only the pylons' end rods (break both to silence a pylon) and the holes keep plain tags. None of his blocks changes in place: a tool's change or wax on a boss's edit is refused (`TrialEvents.onToolModify`, `onWax`), and the storm quarter is chiseled tuff bricks.
26. **Marked spots and void zones** (Task 12 fixes, Task 14). Where the arena refuses a pylon, or off a throne, a marked spot on the ground stands in: a column of light, the pylon's clock and warned beam, nothing to silence, its own hint (`ender_marked`). The Ender realm's upkeep (every 20 ticks) raises a pillar column or a pylon a creature kept down, and arms it; a pylon not yet armed fires as a stand-in. Where the arena refuses a hole, or off a throne, a void zone stands in: the hole's warning, then the fall it stands for (`FallRescue.pay`: a fifth of the maximum health, never the last point), its own hint (`void_marked`). The gate's lamp lights even where the arena refuses (mob griefing off, `fights.arenaChanges` off, a claim mod): it is the throne's own signal of his realm, not its ground, so it goes through `ArenaEdits.signal`, which asks no switch and no claim and only changes how a block looks: the same block, the same fluid and the same collision shape (`ArenaEdits.sameGround`), so it refuses a block waterlogged, a trapdoor opened or a slab made double (`ZenithRunTests.aSignalChangesOnlyHowABlockLooks`; the carry-overs before the closing). It is recorded as every edit of his, so it goes dark as they are restored: at the teardown (its tag expires), at the end of his DEATH scene, at his removal (the run's end), after a reload (his setup expires it before it lights it again), and, for a knight who never comes back after a crash, by the safety sweep or the slot's next placement (`ZenithRunTests`, batch `b3a_lamps_refused`; Task 23 fix). Until then no lamp lit with mob griefing off.
27. **The realm save** (Task 12 fix). The standing realm is saved with him (`Realm`: its phase, its clock, and each realm's own state: the Ender realm's rods and marked spots, the Void realm's holes in flight). After a reload it carries on from there (`pendingRealm`), and no new echoes come.
28. **The rift and the shadow in the Void phase only** (Task 16). The rift's holes and the shadow come only in the Void phase (`VoidRealm.inOwnPhase`). A rift borrowed at tier III in the Stars realm still hits as a move, but opens no floor and leaves no shadow, nor its line.
29. **Tier III's union** (Task 16). In a realm phase below the Void, he draws his realm's moves, the base kit and the next realm's two moves (`FirstAscendant.phaseFor`, its rule `drawPhase`). The Void phase gets nothing extra, a move with a cooldown floor keeps his phase, and his combos keep his phase. The standing realm's signature, arena and floor rules stay its own. His timings export where each attack clip runs at tier III (`tierThreeStages`), which the art script reads (Task 24).
30. **Echoes** (Task 15 and its fix). With each realm, 2 or 3 of its own minions arrive (`Echoes.arrive`): not while the realm is held, not after a reload, and none while `fights.bossMinions` is off. At most 3 are alive (tier IV 4), each for 400 ticks, at half health, with no loot and no XP. They vanish with their realm, at his death and at his removal. A Void echo serves him past its first owner check, and echoes are looked for over the whole throne (`Echoes.reach`). No echo despawns far from players: a minion echo never does (`BossMinion`), and a Void echo not while it is one (`VoidWraith.removeWhenFarAway`; the Void Sovereign's wraiths and the wild ones despawn as before), so an echo leaves only by its life, its realm, his death or removal, or its owner's checks (before the closing: a test of the suite found the despawn taking one). Their hits are blows.
31. **His animation seams** (Tasks 18, 19 and their fixes). GeckoLib blends each Euler angle on its own, so his two-block blade, cut mid-swing, would sweep through the floor or through him. The art script checks every seam as GeckoLib plays the file: the loops into every clip that can start from them, every frame of each attack, of the stagger and of his grounding pulse's clip into each scene that can cut them, the attacks' ends into the loops. Where no first frame clears a cut, the Java side pops instead of blending (`CelestialBoss.cutBlendTicks`, his `CUT_POPS`: 41 seams in B3a; with B3b's clips 58 of the 95 cut seams pop and 37 blend, B3b decision 19; exported to his timings with `cutMargin`). It always pops into a loop after an attack that ended early, and at the pulse's end. `BossRenderer` and the armour renderer set stage scales on the model's pass only (`!isReRender`), so the glow pass keeps the gem's kindle and the titan armour's core pulse. What stays unchecked is listed with its numbers in `tools/art/bosses/first_ascendant_anims.py`'s module doc: scenes cut by a scene (a command only), the loops into a skipped realm's scenes, and the bake's seam windows (at most 0.4 ms; 0.1 ms where they show more than 20 degrees).
32. **The pylon beam's reading of the spec** (the final review's M4). Spec §2.2 says a pylon "sweeps a beam across the platform"; the pylons fire a straight ray from the pylon at a player, warned as a line, then a hazard that the pillars block (`EnderRealm.beam`; Task 12). The plan read "sweeps" as "fires across", and PHASE3.md and this file describe it as built. The finale's `four_realm_beam` (B3b) is a real sweep across the islands, not a copy of it.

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
  - the realms in classes of their own (`ascendant/realm/`: `RealmHost`, `KnightRealm` and one class per realm; `ascendant/KnightMotion`), a refactor after Task 14 that changed no behaviour;
  - the echoes;
  - tier III's union and tier IV's longer hazards.
- **His look (Tasks 17 to 19, 23):**
  - the model and its HD texture, with the plates B3b breaks off, and B3b's wings and halo built and hidden;
  - his realm shown as the lit gem, the element as the blade's colour;
  - his loops per realm, the scenes and his twelve attack clips;
  - every seam checked as GeckoLib plays the file, the cuts that fail popped;
  - the toolkit's fourth stage, proven byte-identical on every other boss, minion and titan.
- **Proofs and runs (Tasks 20, 21):** one arena proof per realm on the placed throne, a player answering; five end-to-end runs with his AI on.
- **Texts and JEI (Task 22), and the showcase in the real Zenith (Task 23).**

### His numbers

| What | Value | Where |
|---|---|---|
| Thresholds | 0.85, 0.70, 0.55, 0.40 (the last ends him in B3a) | `CelestialBoss.stagesOf("first_ascendant")` |
| Realm changes | TRANSITION 70 ticks (30 with scenes off), the card naming the realm | the framework |
| A realm's floor | spreads from its inner edge to its outer one in 12 ticks; restored at once at the teardown | `FirstAscendant.REALM_SPREAD_TICKS` |
| Elemental Blade | an element every 240 ticks, frost first: frost (Slowness II, 3 s), tide (thrown back 1.8), storm (half to the nearest other player within 6, never under 12), magma (a 3 × 3 patch, 6 s (tier IV 9 s), 8 a pulse); only on a blow that lands | `ElementsRealm` (`ELEMENT_TICKS`), `AscendantDamage` |
| Pylon beams | first at 40 ticks, every 160, the two pylons 80 apart; warned 30; 56 long from the pylon; 20 a hit; afterglow 40 ticks (tier IV 60), 8 a pulse | `EnderRealm` (`BEAM_*`), `AscendantDamage` |
| Constellations | first at 60 ticks, every 300; 6, 7, then 8 stars on the ring 6 to 22, 6 + n lines; warned 60, 5 less each time, never under 40; 22 once | `StarsRealm` (`CONSTELLATION_*`) |
| The Stars realm's sky | stars and nebulae to 15 % over 40 ticks, the fog to half; back over 40 ticks | `StarsSky`, `client/ZenithSky` |
| Void holes | first at 40 ticks, every 120; four 3 × 3 holes in the ring 23 to 27; warned 40, open 120 (tier IV 180); their edge 6 a pulse | `VoidRealm` (`HOLES_*`, `HOLE_*`) |
| Shadow | in the Void phase only; 40 ticks after the hit, the hit's damage and class, part of the attack (R2) | `VoidRealm.SHADOW_DELAY` |
| Echoes | 2 or 3 a realm, at most 3 alive (tier IV 4), 400 ticks, half health, no loot and no XP | `Echoes`, `echoCap()` |
| Fall rescue | below the floor − 12; `min(maxHealth / 5, health − 1)` of `zenith_fall`; never twice within 10 ticks | `FallRescue` (`GUARD`) |
| Loot | the Spark of the First 1, Void Asters 2 to 3, the book chance (0.35); the tier rewards as every boss's | `BossDrops` |
| The Crown | +4 maximum health | `Constellations` |
| Spark of the First EMC | 600 000 000 (the sigil's from its recipe) | `Ascendant.init` |

### Tests

159 new GameTests, 1673 → 1832: the plan's 99, and 60 more from the review fixes and from tasks that found more to pin (Task 24 adds none; the Task 23 fix 5; the carry-overs before the closing 2; the wraith echo's despawn fix 1).

| Batch | Tests | Tasks |
|---|---|---|
| `b3a_run_save` | 6 | 2 and its fix |
| `b3a_run_start` | 3 | 3 |
| `b3a_run_links` | 5 | 4 |
| `b3a_zenith_world` | 5 | 5 |
| `b3a_skeleton` | 5 | 6 |
| `b3a_start` | 9 | 7 and its fix |
| `b3a_flow` | 7 | 8 and its fix |
| `b3a_flow_crash` | 1 | 8 (the crash test alone: it aborts every run on the server) |
| `b3a_sky` | 7 | 9 and its fix |
| `b3a_kit` | 19 | 10 and its two fixes, 14 |
| `b3a_elements` | 16 | 11 and its fix, 12, 23 fix, the carry-overs before the closing |
| `b3a_ender` | 14 | 12 and its two fixes, 15 |
| `b3a_ender_refused` | 2 | 12 fix, 14 fix (arena changes off: a batch of its own) |
| `b3a_stars` | 6 | 13 and its fix |
| `b3a_void` | 11 | 14 and its fix, 15 |
| `b3a_void_refused` | 1 | 14 (arena changes off) |
| `b3a_echoes` | 10 | 15 and its fix, the wraith echo's despawn fix |
| `b3a_echoes_off` | 1 | 15 (boss minions off) |
| `b3a_tiers` | 7 | 16, 18 |
| `b3a_art` | 7 | 17 to 19, 19 fix, 23 and its fix |
| `b3a_proofs` | 5 | 20 |
| `b3a_e2e` | 5 | 21 |
| `b3a_lamps_refused` | 4 | 23 fix, the carry-overs before the closing (mob griefing off: a batch of its own) |
| `b3a_texts` | 3 | 22 |

The art toolkit's unit tests (`cd tools/art && python -m unittest animkit.test_attacks animkit.test_euler animkit.test_played animkit.test_rig`): 68.

### Notes for B3b

- **The temporary end:** `FirstAscendant.ENDS_AT_BREAK`, its `finalDamage` override and the `pastTheBreak` branch of `customServerAiStep` go; the override itself stays, as it ends every AI step with `syncBlade()` (the blade's element for the clients). `FirstAscendantTests.theBreakEndsTheFight` and `aHealthSetBelowTheBreakEndsHimToo` become the break's tests. The break's killing blow gets a loot share even under 5 % of the damage (decision 7): B3b's real death pays by the usual rule. *Done in B3b (B3b decision 1).*
- **The TRANSITION's length is fixed in a private method of `CelestialBoss`** (decision E4g, G2): the break's 140 ticks need a small hook.
- **`FlyingBoss` is a separate base class** (G6): the ascended form flies on a boss that does not extend it.
- **No hitbox growth** (G5): the synced scale and `refreshDimensions` are B3b's. His model already carries the plates B3b breaks off (shown, `PLATES` in `first_ascendant.py`) and the wings and the halo (hidden, `FirstAscendant.B3B_BONES`; `AscendantLookTests.gemsShowOnlyTheirRealm`).
- **The scene payload has no free field** (G10): his lines need a new payload or codec field and a protocol bump.
- **Stage 5's look:** `lookStages()` is 4 for him (`stageLoop` caps there). B3b raises it to 5 and adds the ascended form's loops and `phase5` to the clip set and the toolkit (`animkit` `contract.py`, `clip.py` `HEAD_FREE`, `validate.py` SPEC), as B3a added the fourth stage. His new scenes add seams the art script does not check yet: a scene cut by a scene (decision 31), which Java never pops (it pops a cut into a scene only from an attack, the stagger or the pulse). *Done in B3b: five looks in his timings (B3b decision 17) and his stage-5 clips checked as a flier's (B3b decisions 19 and 35); a scene cut by a scene stays unchecked (B3b's known limits).*
- **The bound sky ends at stage 5** (`SkyBinding` checks `FirstAscendant.ASCENDED`; `SkyTests` pins it).
- **The realm cards:** the `realm.<key>` lang lines are never read (decision 12): wire them into the TRANSITION card or drop them. *B3b dropped them (B3a decision 12 above; B3b decision 36).*
- **His texts:** `AscendantTextTests.everyLineOfHisIsInBothLanguages` requires every key `LangGen.firstAscendant()` writes on its list, so a hint or line B3b adds there goes on the list too.
- **The Great Rush:**
  - It leaves him out through one filter in `Rush` (`NotYet.IN_GREAT`); `TrialPureTests.rushesAndTheirBosses` pins ten bosses. B3b removes the filter and changes the unlock. *Done in B3b: the filter is gone, the unlock takes his kill, and only his slayers go along (decision K; B3b decision 38).*
  - It builds the run's arena list (one `RunArena` per stage).
  - The Trial's best times have no version field, so dropping the old Great Rush times once needs a small mechanism.
- **`RageTests`** skips him, because rage below 25 % lies past the temporary end. B3b restores his case. *Done in B3b: his case restored, tier V's rage in his finale (decision L; "What B3b built": his tiers and rewards).*
- **His `BossReference` row is provisional** (a typical hit of 22, a target of 12 000 ticks for the whole fight): B3b's bench measures it with the finale in.
- **An unpaid participant's trophy claim** (coordinator's answer 20): a participant who dies during his DEATH scene gets nothing at the payout (decision H, decision 14 above), but the B2a trophy claim taken at the kill is spent for them. B3b releases the claim of every participant who is not paid, so that it is not spent for nothing.
- **The realms' own state** survives their teardown (the Ender realm's rods to place and marked pylons, the Void realm's holes, the Stars realm's last drawn constellation, which `lastConstellation` hides behind its phase check). It is harmless now, because each realm is set up once in a knight's life and its beats check the epoch. If B3b asks whether a realm stands, add an optional `KnightRealm.tearDown()` and reset them there. `RealmHost` exposes `boss()`; consider splitting it if it grows past some 60 methods (some 50 now).
- **A borrowed move that changes the arena needs the realm phase gate** (decision 28), as the rift's holes have.
- **The shadow and the lowered phase-4 numbers drift at stage 5:** `crownDamage` lowers from `VOID` up (`>=`), while the shadow's gate is the Void phase alone (`==`). *Harmless in B3b: his base kit is not drawn in stage 5 (B3b decision 7).*
- **`untilHit` is right only from an attack's `onStart`:** a helper on the base class, keyed to the attack's game time, would work from any callback.
- **`raisedByBoss` reads the bottom of a block's edit stack:** it matters only if B3b stacks blocks on edits.
- **A creative participant below the rescue's line** is brought back onto the throne by the run's branch of the fall rescue, and pays nothing (a creative player takes no damage): decide whether B3b keeps that.
- **Balance:** Void Grasp's escape margin is thin (a sprinter outruns it, a walker is drawn in); the Light Crescent borrowed at tier III flies through the Ender pillars and pylons (only the beam respects cover).
- **Polish:** his 11 sub-frame seam windows (phase4's shows the blade 174 degrees off) could go, for him alone, with two keys at the same time through an export hook (`animkit.clip.tkey` cannot write two strings for one time yet).

### Known limits

Accepted in the reviews, each with its reason:

- **The gap closer's room is checked up to 10 ticks before the lunge.** The AI's rules ask every 10 ticks (`BossAi.CHECK_EVERY`) and check his lunge's room then (`KnightMotion.canWalk`, 2 blocks); the lunge they ask for starts at his next free step (`CelestialBoss.startAttackInternal`), which does not ask again. A lunge with less room by then is drawn as far as he can go, short or empty: at most one whiff per 120-tick cooldown, and rare on the open disc (Task 10 fixes). The test hook `forceAttack` skips the room check too.
- **A rift's refused column leaves no void zone.** Where the arena refuses a column of the rift's holes (mob griefing off, arena changes off, a claim), that column stays whole with no void zone of its own: the ground caving in is the rift's own hit, which lands on its line either way (`VoidRealm.riftHoles`; Task 14). The hole patterns' refused holes do get void zones (decision 26).
- **Holes spare blocked columns and his home.** A hole, a pattern's or the rift's, leaves a floor column whole where something stands on the floor (the dais, the Return Beacon, a gate's pillar, a block put down), within 2 blocks of a pending Verdict's landing, and within 1.5 of his home, where a fall of his ends (`VoidRealm.keepsFloor`, `LANDING_KEEP`, `HOME_KEEP`; Task 14). So a hole can have a gap.
- **A reload warns the holes in flight again.** His setup after a reload takes their floor back, and each hole in flight is warned again for at least the 12 ticks the cracks take to rise (`REALM_SPREAD_TICKS`), then opens until it would have closed; one with under 20 ticks of that left (`RESUMED_MIN_OPEN`) stays shut (`VoidRealm.resumeHoles`; Task 14 and its fix). A hole open at the save so closes for at least 12 ticks. Only a knight summoned outside a run meets it: a Zenith fight never goes on across a reload.
- **A far player can take one pass of the Light Crescent.** Each pass hits each player once, and a hit the victim's damage immunity swallowed is tried again while they stay in the stretch swept so far. From some 7 to 13.5 blocks out both passes still land; beyond 13.5 blocks the way back passes within the immunity the way out left, which swallows its equal hit: 20, not 40 (`StarsRealm.crescentPass`; Task 13 fix).
- **The constellations' gap bound.** Under 35 % of the star glass (within 26) lies under a line or a star for the sampled constellations: 6 to 15 % for the first seven, some 30 % for the 23rd, whose 28 lines join all 8 stars (`StarsRealmTests.constellationsGrowAndShortenTheirWarning`). All 8 stars joined on an unlucky seed can reach some 38 %. Beyond 23 blocks (the stars' ring of 22 and a star's circle of 1) to the glass's edge no line ever reaches (Task 13 fix).
- **A pillar column a creature keeps.** The Ender realm's pillars rise into free space only: a creature standing in a pillar's column holds that column back, an armor stand for good, and the upkeep raises it once the space is free (every 20 ticks, `EnderRealm.enderUpkeep`). Meanwhile the cover has a gap there, with no stand-in; a pylon held back fires from its spot instead (decision 26; Task 12 and its fixes).
- **His realm guards hold the blade rolled about its own length.** The sword turns of his realm postures are the ones whose blends keep the blade above the floor and out of him (decision 31), with the blade rolled about its length to find them, not as a swordsman would hold it: Ender's flats face his right and up, its edges up and down; Stars' flats face his sides; Void's face back and up (`POSE` in `tools/art/bosses/first_ascendant_anims.py`). Task 19 rolled Ender's 35°; its fix rolled Ender's 180°, Stars' 90° and Void's 80°. The blade is symmetric, so only Void's reads differently: it shows its edge where the flat was.
- **The stagger's pop and the 0-tick pop.** A scene that cuts his stagger short pops where his `CUT_POPS` say, as from a cut attack (the stagger into `phase4`): the stagger keeps its rest first frame, as no raised first frame cleared more seams. A pop is no blend at all (`CUT_BLEND` 0), so the scene's clip then runs up to 5 ticks (`clipLag() − 1`) ahead of the effects the server times to it. A normal end that arrives a tick early under lag counts as a cut and pops too: safe, as nothing blends from an unchecked frame (Task 19 fixes).
- **The bake's seam windows.** At 11 places GeckoLib lerps across a switch of Euler triple between two keys, each window 0.1 to 0.4 ms of clip time; a frame that lands inside one shows a bone off its path, phase4's blade up to 174 degrees for that one frame: some 1 frame a fight at 60 fps, 2.4 at 144. `window_check` holds each to the width the bake makes (`window_wide`); removing them is a polish note for B3b (decision 31; Task 19 fix 2, Task 24).
- **A framework note, not B3b's: the Sentinel's `rebuildPylon` has the same parked-blocker gap.** As its stage 3 begins, the Sentinel Construct raises again the pylons whose end rods were broken, into free space only (`SentinelConstruct.rebuildPylon`). A creature in a pylon's column, an armor stand among them, or a player's block keeps that pylon down for the rest of the fight, with no marked spot standing in. His pylons fire from their spot meanwhile (decision 26, Task 12 fix 2); a later framework pass can give the Sentinel's the same stand-in.

### Runs

- **The full suite:** three times in a row, "All 1832 required tests passed" each time (1673 and the 159 new tests), in 5.3, 5.4 and 5.4 minutes.
- **Two rounds before them:** the first, on `c5c76274`, stopped after its first run (1829 passed) for the second carry-over commit. The second, on `e4f46710`, passed twice (1831) and failed in its third run: `EchoTests.aVoidEchoServesHimPastItsChecks`, "it left at its next check, its tick 40 (a removed entity ticks no more): expected 40 but was 34". Vanilla's despawn (`Mob.checkDespawn`) had taken a Void echo whose nearest player was more than 128 blocks off. `da16c75a` keeps an echo from despawning far from players (decision 30), and the three runs above ran on it.
- **runData** left the tree clean.
- **Encodings:** every text file B3a changed (195 files) decodes as strict UTF-8, with no byte order mark and no U+FFFD. No working copy mixes line endings, and no committed blob has a CR.
- **The preview jar:** `./gradlew jar -Pmod_version=2.0.0-preview12` built `build/libs/celestialascent-2.0.0-preview12.jar` (its `neoforge.mods.toml` says version 2.0.0-preview12), copied to `C:\modwork\ca_feature\preview\` (`gradle.properties` unchanged).

## B3b: the break and the ascended form

Plan: `docs/superpowers/plans/2026-12-14-endgame-b3b-ascended-form.md`. Decisions: `docs/superpowers/plans/2026-12-14-endgame-b3b-decisions.md`. Spec: `docs/superpowers/specs/2026-12-09-endgame-b3-final-boss-design.md` (B3b parts, §4.5).

### Anchors at the start of B3b

Base commit: `99a9f86d` (B3a closed, preview12). Full suite: 1832 tests.

| Symbol | File:line |
|---|---|
| FirstAscendant.ENDS_AT_BREAK | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:98` (gone in B3b: B3b decision 1) |
| FirstAscendant.registerAttacks | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:139` |
| FirstAscendant.stageSize/stageScale | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:153` |
| FirstAscendant.boneShown | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:189` |
| FirstAscendant.lookStages | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:246` |
| FirstAscendant.CUT_POPS | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:260` |
| FirstAscendant.riposte dust | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:731` |
| FirstAscendant.passiveTick | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:889` |
| FirstAscendant.onPhaseChange | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:900` |
| FirstAscendant.giveLoot | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:1329` |
| FirstAscendant.pastTheBreak | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:1345` (gone in B3b: B3b decision 1) |
| FirstAscendant.finalDamage | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:1356` (gone in B3b: B3b decision 1) |
| FirstAscendant.customServerAiStep | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:1395` |
| FirstAscendant.readAdditionalSaveData | `src/main/java/com/celestialascent/ascendant/FirstAscendant.java:1431` |
| CelestialBoss.TRANSITION_TICKS | `src/main/java/com/celestialascent/boss/CelestialBoss.java:136` |
| CelestialBoss.sceneLengthFor | `src/main/java/com/celestialascent/boss/CelestialBoss.java:1087` |
| CelestialBoss.canFlyToTarget | `src/main/java/com/celestialascent/boss/CelestialBoss.java:941` |
| CelestialBoss.registerGoals | `src/main/java/com/celestialascent/boss/CelestialBoss.java:1051` |
| CelestialBoss.finishAttack: ultimate stagger | `src/main/java/com/celestialascent/boss/CelestialBoss.java:1763` |
| CelestialBoss.poiseBroken | `src/main/java/com/celestialascent/boss/CelestialBoss.java:1872` |
| CelestialBoss.beginPhase | `src/main/java/com/celestialascent/boss/CelestialBoss.java:2158` |
| CelestialBoss.onSyncedDataUpdated | `src/main/java/com/celestialascent/boss/CelestialBoss.java:2564` |
| CelestialBoss.stageScale | `src/main/java/com/celestialascent/boss/CelestialBoss.java:2647` |
| CelestialBoss.dropFromLootTable: trophiesPaid | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3620` |
| CelestialBoss.giveLoot | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3632` |
| CelestialBoss.readAdditionalSaveData: scene clamp | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3964` |
| CelestialBoss.cutBlendTicks | `src/main/java/com/celestialascent/boss/CelestialBoss.java:833` |
| BossTimings: the transition pair | `src/main/java/com/celestialascent/boss/BossTimings.java:162` |
| BossRenderer.scaleModelForRender | `src/main/java/com/celestialascent/client/BossRenderer.java:93` |
| SceneOverlay.card | `src/main/java/com/celestialascent/client/SceneOverlay.java:167` |
| VoidRealm.inOwnPhase | `src/main/java/com/celestialascent/ascendant/realm/VoidRealm.java:372` |
| VoidRealm.leaveShadow | `src/main/java/com/celestialascent/ascendant/realm/VoidRealm.java:386` |
| SkyBinding.bound: his stage | `src/main/java/com/celestialascent/ascendant/SkyBinding.java:64` |
| ZenithArena.BOX_RADIUS | `src/main/java/com/celestialascent/zenith/ZenithArena.java:54` (40 at the base; 46 since Task 7, now line 59) |
| ZenithArena.island | `src/main/java/com/celestialascent/zenith/ZenithArena.java:90` |
| ZenithArena.safeFloor | `src/main/java/com/celestialascent/zenith/ZenithArena.java:247` |
| FallRescue.tick: the run's branch | `src/main/java/com/celestialascent/zenith/FallRescue.java:54` |
| TrialRun.arena | `src/main/java/com/celestialascent/trial/TrialRun.java:82` |
| TrialRun.save | `src/main/java/com/celestialascent/trial/TrialRun.java:339` |
| TrialRuns.freeSlot | `src/main/java/com/celestialascent/trial/TrialRuns.java:110` |
| TrialRuns.arenaAt | `src/main/java/com/celestialascent/trial/TrialRuns.java:118` |
| TrialStart.tryStart | `src/main/java/com/celestialascent/trial/TrialStart.java:90` |
| TrialFlow PAUSE branch | `src/main/java/com/celestialascent/trial/TrialFlow.java:120` |
| TrialFlow.end | `src/main/java/com/celestialascent/trial/TrialFlow.java:344` |
| TrialFlow.syncBar | `src/main/java/com/celestialascent/trial/TrialFlow.java:540` |
| Rush.NotYet | `src/main/java/com/celestialascent/trial/Rush.java:53` |
| Rush.unlocked | `src/main/java/com/celestialascent/trial/Rush.java:144` |
| TrialRecords.load | `src/main/java/com/celestialascent/trial/TrialRecords.java:106` |
| GuideChapters: the ascendant chapter | `src/main/java/com/celestialascent/guide/GuideChapters.java:667` |
| NextStep.of | `src/main/java/com/celestialascent/guide/NextStep.java:73` |
| ZenithTestKit.defeat | `src/main/java/com/celestialascent/test/ZenithTestKit.java:125` |
| AttackSurvey.lastStage | `src/main/java/com/celestialascent/test/AttackSurvey.java:658` |
| RageTests: his skip | `src/main/java/com/celestialascent/test/RageTests.java:47` (gone in B3b: decision L) |
| BenchCompat.chores | `src/main/java/com/celestialascent/test/BenchCompat.java:127` |
| TrialTestKit: last grid id | `src/main/java/com/celestialascent/test/TrialTestKit.java:359` |
| Showcase.b3aDeath | `src/main/java/com/celestialascent/client/Showcase.java:8801` |
| animkit STAGE_IDLE | `tools/art/animkit/contract.py:22` |
| animkit expected_lengths: phases | `tools/art/animkit/contract.py:42` |
| animkit HEAD_FREE | `tools/art/animkit/clip.py:130` |
| validate SPEC first_ascendant | `tools/art/bosses/validate.py:58` |

### The finale's damage table

m = 24 (his row, measured by the bench: "Bench (B3b Task 25)"; B3a left 22): R1 = every hit in [12, 48], R2 = an attack's total on one player ≤ 60, 84 for an ultimate (3.5 m), R3 = damage over time ≤ 12 a second. The constants are `ascendant/AscendantDamage.java`, the stage-5 rows in its list `FINALE`; `AscendantDamageTests.theFinaleKeepsR1R2R3` checks every row. "Once" = each player at most once per hit pattern of an attack run. Shadow Echo charges his next three attacks: each leaves a shadow that repeats its last hit pattern 40 ticks later, part of the attack (R2), with that hit's class; an attack that leaves one deals its "shadowed" numbers, lowered where attack plus shadow would pass R2, as phase 4's are. The columns: *Hits on one player*, what a run deals; *Shadowed hits*, what a run that took a charge deals instead; *Shadow*, that run's shadow, its last hit pattern again 40 ticks later (`FinaleAttack.shadow`), which `theFinaleKeepsR1R2R3` holds with the shadowed hits to R2; *Worst total*, the most one player takes from one run, its shadow and a storm jump included.

| Attack / source | Class | Hits on one player | Shadowed hits | Shadow | Worst total | Rule |
|---|---|---|---|---|---|---|
| `wing_gale` | blow (and a push) | 24 once | 24 | 24 | 48 | R1, R2 |
| `crown_dive` | blow | 30 once | 26 | 26 | 52 | R1, R2 |
| `four_realm_beam` | hazard (a sweep aimed at no player) | 22 once | 22 | 22 | 44 | R1, R2 |
| `shadow_echo` | none (his next three attacks leave shadows) | none | none | none | 0 | none |
| `elemental_cascade_giant` | hazard, each circle's element riding on it (the storm's jump a blow, as in the realm) | 24 once (four circles) | 20 | 20 | 40 (shadowed 20 + 20); a storm jump's player 36 (12 + 24), shadowed 52 (12 + 20 + 20), the jump never under R1's 12 | R1, R2 |
| `blink_chain_giant` | blow | 18 per line, each line once | 13 per line | 13 | 54; shadowed 39 + 13 = 52 | R1, R2 |
| `starfall_giant` | hazard | 17 per wave, three waves, each once | 13 per wave | 13 | 51; shadowed 39 + 13 = 52 | R1, R2 |
| `void_grasp_giant` | blow (the pull deals nothing) | 28 once | 26 | 26 | 52 | R1, R2 |
| `final_ascension` (ultimate) | hazard (aimed at no one), ultimate damage | two waves 12 ticks apart, each 42 × intact seals / 4 (the full wave half of 3.5 m: `BLAST` = 3.5 × `TYPICAL` / 2), rounded to a tenth: 42, 31.5, 21, 10.5, none | none (no shadow) | none | 84 | R1 (the full wave), R2 for an ultimate |
| magma patch (the cascade giant's magma circle) | hazard | 8 a pulse, every 20 ticks (DotGate) | — | — | 8/s | R3 |

The Last Ascension's waves below 12 (one seal left: 10.5) are the reward for breaking seals, not an attack's hit: R1's floor holds for the full wave. A seal deals no damage. The magma patch is the Elements realm's (6 s, 9 s from tier IV).

### Decisions taken where the spec was silent

The plan's (the coordinator's decisions file holds the rest; Task 29 completes this list with the reviews' decisions):

1. **The temporary end goes** (decision A): `ENDS_AT_BREAK`, the `finalDamage` override and the `pastTheBreak` branch of `customServerAiStep` (the override stays: `syncBlade()`). His real death pays by the usual rule; B3a decision 7's loot share for the blow at the break goes.
2. **The three framework hooks are public** (decision B1, B5, C): `CelestialBoss.transitionTicks(newPhase, cinematic)`, `poiseLocked()` and `shadowScale(partialTick)` are public, as `cutBlendTicks` is, so the tests in their own package pin the ten other bosses' answers (70/30, false, 1) without a subclass. Their defaults are the framework's constants.
3. **A stage-5 knight outside the break's scene is the ascended form** (decision D): his flight, his scale and the free sky are set up lazily by his AI step (as the realms are), so a knight loaded straight into stage 5 (the tests, the survey, the bench, a summon with `Phase: 4`) is the giant at once, and on a throne his seams break at once. The break's own scene builds the same state beat by beat.
4. **The break's beats run from his AI step, keyed to the scene's start** (decision D's table), each once and in order, instead of a `laterUnlessDead` per beat: a scene resumed after a reload finds its start in the synced `SCENE_START` and finishes what is left at once.
5. **The lift** (decision D, tick 0): 2 blocks above his spot only where his grown box (2.7 × 9) fits there, inside his flight's bounds, and (on a throne) with no seam under him or within 3 (`Finale.SEAM_NEAR`); otherwise to the lowest open sky above C: C + 3, or where something stands there, the lowest spot up to his flight's ceiling (C + 24) where the grown box fits (`Finale.liftTarget`, `openSky`). At the growth's beat (tick 40) `clearForGrowth` checks again where the lift left him (decision 10). The planner found the throne's back and crown (C + 1 to C + 4 at z −24) inside the grown box over the dais, which the seam rule alone did not exclude.
6. **His stage-5 attacks are registered without a clip** (`BossAttack.noAnimation()`) until Tasks 18 and 19 give each its own: his set is converted (`fullAnimationSet()`), and the strict animation check (`AnimationTests.animationSetsComplete`) refuses an attack that names a clip the file lacks or plays another's.
7. **Shadow Echo's charges** (decision G): a charge is taken as a stage-5 attack starts (the ultimate and Shadow Echo take none), and that run deals its shadowed numbers and leaves its shadow; `VoidRealm.leaveShadow`'s gate becomes "the Void realm's phase, or a run that took a charge". The charges are saved (`ShadowCharges`). Decision G's note: `crownDamage` lowers Crown Strike's numbers from the Void phase up (`>=`), while the shadow's own gate is the Void phase alone (`==`) or a stage-5 run's charge; the drift is harmless in stage 5, where his base kit, Crown Strike (`crown_combo`) with it, is never drawn (`FirstAscendant.BASE_KIT` stays out of stage 5, `AscendantKitTests.baseKitInEveryRealmAndTheCombo`).
8. **The finale's services** come through `ascendant/finale/FinaleHost`, which extends `RealmHost` (53 methods then; 54 with Shadow Echo's `shadowedRun`, Task 9; 55 with the deep column `enemiesInColumn(zone, down, up)`, the final fix) with what the finale adds, so `RealmHost` itself stays under 60.
9. **No ultimate of the ten waits for a weakened player**: decision G's fairness rule (no Last Ascension while a participant is below 25 %) is not one of theirs, so he has none either (the planner's note 12).

**An amendment to decision M and to spec §3.3's flat band: his group band is that band ×1.2** (the coordinator's decision on the Task 25 review, the Task 25 fix). His Standard 4-player ratio, x1.541 in Task 25's run, missed the flat band of x1.10 to x1.50, and not by a fault of his numbers. The band models a solo attacker swinging a sword (attack speed 1.6) and a group held to vanilla's cap on the boss, one full hit per 10 ticks (its hurt immunity): the group gains x1.2 to x1.3 in hits against x1.6 in health, about x1.33. His reference set, the full Ascendant set, adds +25 % attack speed (1.6 to 2.0), which puts one attacker at that cap already. **A melee group in the full Ascendant set gains no hit rate against him, so group fights against him take relatively longer than against the other ten:** his model's centre is x1.6. `BenchTests.GROUP_SCALE` holds his ratio to the flat band scaled by 1.2, a player's 12 ticks over the cap's 10 (x1.32 to x1.80); every other boss keeps exactly x1.10 to x1.50 (`BenchTests.benchArithmetic` pins both). The premise is pinned in `BossReferenceTests.referenceRowsMatchTheRealItems`: each row's cadence on the bench and a scaled band exactly for a row at the cap; if the set or the weapons change, it fails. The cadence there is 13 ticks for the ten, not 12: a sword's attack speed modifier is the float −2.4F, which leaves the attribute just under 1.6, and the bench counts a full-strength swing strictly (`BossBench.fullStrengthTicks`), so the sword's 12.5-tick cooldown ends after 13 ticks on the bench (a player's swing at 12 deals 0.9999999 of a full one). On the bench's own count the ten gain x1.3, so his scale of 1.2 errs narrow; his runs (x1.541, x1.556) lie inside either. B1's group health rule (+20 % per extra player) is unchanged. Should group fights against him be shorter, the levers are the set's attack speed bonus or his group health, both outside B3b.

### Bench (B3b Task 25)

Run on `68b13e85` (the Task 23 fix) with this task's numbers, one full `^bench_` run (`./gradlew runGameTestServer
-Pbench -PtestOnly='^bench_'`); the survey and the tier V survey as their own runs.

**Survey.** Typical hit 24.0 (B3a's provisional 22): his row and `AscendantDamage.TYPICAL` follow it (decision M), so
R1 is [12, 48], R2 60 an attack (84 for an ultimate) and R3 12 a second from here on. The plan expected a higher m to
change no row, as every limit grows with it; R1's floor grows too, and two of the knight's numbers fell under it. Each
was scaled by m / 22 (24 / 22), as the plan scales a row for a lower m, and lands on 12.0:
- `CROWN_1_P4` and `CROWN_2_P4`, the Crown Combo's first two hits in the Void realm: 11 → 12 (its third, 16, and the
  shadow stay; 12 + 12 + 16 and its shadow of 16 make 56, within 60).
- `STORM_MIN`, the storm blade's jump floor ("never under R1's floor"): 11 → 12.

No row of the finale's table changed, and no total passed R2. Per attack and stage (stage 1 to 5: the four realms and
his ascended form; max hit, hits, max DPS and DoT as the survey's row gives them, `t25/survey.log`):

| Attack | Stage | Max hit | Hits | Max DPS | DoT |
|---|---|---|---|---|---|
| ambient (no attack) | 1 | 0.0 | 0 | 0.0 | 0.0 |
| `crown_combo` | 1 | 18.0 | 3 | 32.0 | 0.0 |
| `ascendant_lunge` | 1 | 24.0 | 1 | 19.0 | 0.0 |
| `verdict` | 1 | 30.0 | 1 | 30.0 | 0.0 |
| `riposte_stance` | 1 | 0.0 | 0 | 0.0 | 0.0 |
| `elemental_cascade` | 1 | 24.0 | 1 | 24.0 | 0.0 |
| `elemental_wave` | 1 | 26.0 | 1 | 26.0 | 0.0 |
| ambient (no attack) | 2 | 0.0 | 0 | 0.0 | 0.0 |
| `blink_chain` | 2 | 18.0 | 2 | 36.0 | 0.0 |
| `imperial_lance` | 2 | 16.0 | 1 | 12.0 | 0.0 |
| ambient (no attack) | 3 | 0.0 | 0 | 0.0 | 0.0 |
| `starfall` | 3 | 17.0 | 3 | 34.0 | 0.0 |
| `star_crescent` | 3 | 20.0 | 2 | 35.0 | 0.0 |
| ambient (no attack) | 4 | 0.0 | 0 | 0.0 | 0.0 |
| `void_grasp` | 4 | 26.0 | 2 | 26.0 | 26.0 |
| `void_rift` | 4 | 20.0 | 2 | 20.0 | 20.0 |
| ambient (no attack) | 5 | 0.0 | 0 | 0.0 | 0.0 |
| `wing_gale` | 5 | 24.0 | 1 | 24.0 | 0.0 |
| `crown_dive` | 5 | 30.0 | 1 | 30.0 | 0.0 |
| `shadow_echo` | 5 | 0.0 | 0 | 0.0 | 0.0 |
| `four_realm_beam` | 5 | 22.0 | 1 | 22.0 | 0.0 |
| `elemental_cascade_giant` | 5 | 24.0 | 1 | 24.0 | 0.0 |
| `starfall_giant` | 5 | 17.0 | 3 | 34.0 | 0.0 |
| `blink_chain_giant` | 5 | 18.0 | 2 | 36.0 | 0.0 |
| `void_grasp_giant` | 5 | 28.0 | 1 | 28.0 | 0.0 |
| `final_ascension` | 5 | 42.0 | 2 | 84.0 | 0.0 |

- Every stage-5 attack lands but `shadow_echo` (it deals none); `final_ascension`'s victim stood in both waves with
  every seal intact (the survey breaks none): 42 twice since the Task 25 fix (38.5 twice in Task 25's run; that row
  is the fix's rerun, `t27/fix25_survey_gradle.log`, which gave the same typical hit, 24.0).
- *DoT* is the survey's `dot`, what lands after the attack's own hits: the Void realm's shadow, 40 ticks later, part of
  the attack (R2), not a damage over time. *Ambient* rows are a realm's own hazards with no attack running.
- No row passes R1 to R3 at m = 24. A second survey run (`t25/survey_b.log`, Step 2's) passed the pin at 24.0 with the
  same stage-5 rows. The knight's rows differed by what his realms' hazards landed meanwhile: there the Stars realm's
  constellation (22) struck inside the starfall's window, so that row read 22 and a worst total of 68 (starfall and
  constellation together, not one attack).

**Health.** 4200 (4000 before): at 4000 the Standard solo median was 11329 hurtable ticks (`t25/standard_1_a.log`), so
H = round(4000 × 12000 / 11329 / 100) × 100 = 4200; at 4200 it was 12042 (`t25/standard_1_b.log`, within 600 of 12000,
so no third run), and the target is set to 12040 (`round(12042 / 20) × 20`). In the full run his Standard solo median
is 11888, −1.3 % off the target (B1's pin: 10 %). The finale's 40 % (after the break) took a share of the fight's
hurtable ticks that is not split by the bench (its `[Bench]` line counts the whole fight).

**Fights.**

| Preset | Players | Fight ticks (median) | Min–max | Total ticks | Most adds | netHeld | Staggers | Healed | 4p / solo |
|---|---|---|---|---|---|---|---|---|---|
| Relaxed | 1 | 8240 | 8067–8527 | 8590 | 3 | 0.0000 | 2 | 0.0000 |  |
| Relaxed | 4 | 11634 | 11348–11719 | 11984 | 3 | 0.0000 | 3 | 0.0000 | x1.412 |
| Standard | 1 | 11888 | 11706–12042 | 12238 | 3 | 0.0000 | 4 | 0.0000 |  |
| Standard | 4 | 18317 | 18102–19208 | 18667 | 3 | 0.0000 | 5 | 0.0000 | x1.541 |
| Finale | 1 | 15390 | 14837–15483 | 15740 | 3 | 0.0000 | 5 | 0.0000 |  |
| Finale | 4 | 25300 | 25022–25745 | 25650 | 3 | 0.0000 | 8 | 0.0000 | x1.644 |

- **The 4-player band is missed at Standard: x1.541 against x1.10 to x1.50.** Reported, not fixed (planner's note
  19): his health was not changed, and group health is B1's preset rule, the same for every boss. The cause is his
  reference set: its x1.25 attack speed (1.6 to 2.0) gives a solo attacker a full-strength hit every 10 ticks, which is
  already the boss's hurt-immunity cap. A group therefore lands no more hits a second than one player, while its boss
  has x1.6 the health (+20 % per extra player). The band's model (BenchTests.GROUP_LOW to GROUP_HIGH: about x1.33)
  assumes a solo attacker swinging a sword (12 ticks for a player, 13 on the bench's strict count), whose group gains
  x1.2 to x1.3 from the cap. The group's seals cost it less (below), which
  brings the ratio under x1.6. The test `bench_fight_first_ascendant_standard_1` (the second of the pair to end in this
  run) fails on it; every other bench test passed. Relaxed (x1.412) and Finale (x1.644) are reported, not pinned.
  The Task 25 fix scales his band by 1.2 (x1.32 to x1.80; the amendment to decision M above), and the pair passes
  ("After the Task 25 fix", below).

**The seals on the bench** (`BenchSeals`, from the fights' `[BenchSeals]` lines). While his Last Ascension's seals stand
(until its last wave), the attackers' swings go to them, not to him: one full-strength hit through the real damage path
as soon as the weapon allows (10 ticks with his reference set) and the seal's hurt immunity lets a full hit land, each
attacker on a seal of its own (the nearest no other is on), flying straight to the next at creative flight's steady
speed (0.544 blocks a tick, no sprint) and swinging once its eyes are within 5 blocks of the seal's box (a player's 3
and the Ascendant set's 2). Those ticks are fight ticks. *Seal health* is `RealmSeal.healthFor` (26 × group × tier ×
preset). *Broken* is of those raised;
*last break* the ticks from the seals' raise (the attack's start: 20 of rise, then the 160 of the charge; the first
wave at 180) to the fourth break, mean and most; *travel* the ticks the fliers spent out of reach, summed over them;
*on the seals* the fight ticks whose swings went to the seals; *blast* what the attackers took of the waves (after
armor, before absorption), summed over the preset's five fights. This table is Task 25's run, where the flier also
climbed at 0.544; the Task 25 fix caps its climb at creative flight's 0.375, and its rerun is under "After the Task 25
fix" (his preset fights; the tier rows were not rerun).

| Fights | Players | Seal health | Charges | Broken | Hits a charge | Last break (mean, most) | Travel a charge | On the seals a charge | Blast |
|---|---|---|---|---|---|---|---|---|---|
| Relaxed | 1 | 18.2 | 10 | 40 of 40 | 4 | 51, 53 | 36 | 52 | 0.0 |
| Relaxed | 4 | 26.4 | 15 | 60 of 60 | 8 | 35, 42 | 108 | 36 | 0.0 |
| Standard | 1 | 26.0 | 17 | 68 of 68 | 8 | 90, 100 | 31 | 91 | 0.0 |
| Standard | 4 | 41.6 | 24 | 96 of 96 | 12 | 46, 56 | 111 | 47 | 0.0 |
| Finale | 1 | 32.5 | 23 | 92 of 92 | 8 | 90, 98 | 30 | 91 | 0.0 |
| Finale | 4 | 56.9 | 40 | 160 of 160 | 12 | 46, 56 | 114 | 47 | 0.0 |
| Standard, tier II | 1 | 31.2 | 19 | 76 of 76 | 8 | 90, 101 | 30 | 91 | 0.0 |
| Standard, tier III | 1 | 36.4 | 20 | 80 of 80 | 8 | 89, 91 | 31 | 90 | 0.0 |
| Standard, tier IV | 1 | 41.6 | 22 | 88 of 88 | 8 | 90, 101 | 31 | 91 | 0.0 |
| Standard, tier V | 1 | 46.8 | 27 | 108 of 108 | 12 | 130, 140 | 30 | 131 | 0.0 |

- **Every seal of every Last Ascension broke before its first wave**, at every preset, solo and at 4 players: the blast
  never found one intact and only threw back. The bench player took no blast damage.
- **The hardest case** (one player, tier V, Finale, the reference gear; the coordinator's amendment): 58.5 a seal (26
  × 1.8 × 1.25), three of the gear's 20s each, 12 hits. Measured by `FinaleBenchTests.theBenchSwingsAtTheSeals` (the
  attacker on the bench's ring round him, then BenchSeals):
  - *hits:* 12, three a seal (60 against 58.5);
  - *swing ticks:* the weapon's cadence alone puts the 12 hits 110 ticks apart, first to last (120 with the last
    swing's own cooldown);
  - *travel ticks:* 25, out of reach while he rose (the seals rise with him, faster than a flier climbs) and between
    seals; 15 of them delay a hit beyond the cadence, the rest fall inside a cooldown;
  - *total:* the first hit at once (tick 0 of the attack), the fourth seal broken at tick 125: inside the 160-tick
    charge with 35 to spare, 55 ticks before the first wave (tick 180). The seal factors are unchanged. With the climb
    capped (the Task 25 fix): tick 132, 28 to spare.
- **Their share of the fight.** The seals took 91 of a charge's fight ticks solo at Standard (8 hits, 31 travel
  ticks), 47 at 4 players (12 hits on seals of 41.6, four fliers): 2.6 % of the solo fight's hurtable ticks (3.4
  charges a fight) and 1.2 % of the group's (4.8).

**Tiers.** Standard, solo, `[BenchTier]` (B2a's `STRETCH`: a tier's fight may grow no more than x1.15 its health):

| Tier | Gear stage | Median | x tier I | Health | Stretch | Goal (x1.5 at V) |
|---|---|---|---|---|---|---|
| II | 2 | 13745 | 1.142 | x1.20 | 0.951 | – |
| III | 3 | 15300 | 1.271 | x1.40 | 0.908 | – |
| IV | 3 | 17287 | 1.436 | x1.60 | 0.897 | – |
| V | 3 | 19955 | 1.657 | x1.80 | 0.921 | missed, recorded |

- All four pass `STRETCH`; the largest stretch is tier II's, 0.951. Tier I is his target, 12040; this run's own
  Standard solo is 11888.
- Tier V's goal (x1.5 with realistic gear) is missed and recorded, x1.657, as it is for nine of the ten in B2a's runs:
  it is checked only once a stage V exists (sub-project C).
- His seals grow with the tier (46.8 at tier V; stage III gear hits for 22, so three hits a seal there): their last
  break came at 140 ticks from the raise at most, inside the charge.

**Tier V survey.** cap 107.41, max hit 107.41, over: none (`t25/survey_tier5.log`; the full run's agrees).

**Bias.** Two biases of his bench, both toward a shorter fight than a real group's, and both from his Last Ascension:
its charge of 160 ticks and active part of 14 come once every 900-tick cooldown, the first at 400 ascended ticks, so
about 19 % of his ascended time.
- *Reach.* The bench hits without a reach check, and its ring stands at his height (`BossBench`'s `place` puts the
  attackers at `boss.getY()`): through the charge, 20 blocks above the central island, it lands what its ring swings,
  as fliers would (`BenchCompat.canBeHurt`). A group on the islands reaches him there only with bows.
- *Seals.* The swings go to the seals at the reference cadence, with the flight between them, as above: the bench no
  longer breaks them for free after its reaction time (Task 24's chore), so the charge costs the bench what it costs a
  group of perfect fliers. A real group misses, turns and climbs slower than it flies, so it takes longer.
- Off a throne (the bench floor) the finale has no islands and no seams (decision F), so the crown dive and the giants
  pick spots by position.

**The other ten bosses.** Their bench is built and fought as before, by construction:
- `FinaleBenchTests.theRingFollowsTheGiant` pins every other boss's `TestFunction` (fights, tier fights, surveys) equal
  to the old construction (no sky access, the same rotation, attempts and the rest);
- the seal path runs only behind `boss instanceof FirstAscendant` (`BenchCompat.side` is null for every other boss, and
  `BossBench.Fight.swing` then swings as before), and the chores lost only his branch.

Their medians in this run are not the proof: a deterministic boss (the Frost Titan) repeats to the tick, which says
nothing of the bosses with chores and random heals, whose fights vary with the run's order ("Bench model",
"Repeatability").
Against B2a's closing bench, the last full run ("Closing runs"), all ten Standard solo medians are the same, and
eight of the ten at 4 players; the Storm Titan's 4-player 1043 → 1033 and the Void Sovereign's 11333 → 11343 moved by
a step of their fights, as their 4-player fights have moved before. Every other bench test passed: B1's pins (the
Standard solo targets, ±20 % of 1.1.0, the 4-player band), the 44 tier fights' `STRETCH`, the 11 surveys' typical
hits and the 11 tier V surveys' caps (131 of the 132 tests; 20 minutes).

**After the Task 25 fix** (the coordinator's fix to the Task 25 review). His six preset fights, the survey and the tier
V survey, each as its own `-Pbench` run on `d7dbfcae` with the fix (`t27/fix25_fights_gradle.log`,
`t27/fix25_survey_gradle.log`, `t27/fix25_survey5_gradle.log`); all eight passed.
- **The blast reaches 3.5 × his typical hit in its two waves** (spec §2.4, §3.2): `AscendantDamage.BLAST` is
  3.5 × `TYPICAL` / 2, 42 a wave (38.5 before, decision G's number for m = 22): 42, 31.5, 21, 10.5 and none by the
  seals left. Both full waves make 84, R2's limit for an ultimate; a wave stays in R1 (at most 48). It is a hazard
  (the Task 14 fix): no shield answers it, Steadfast takes 40 % off it (x0.6, 50.4 for both full waves), and the
  one-shot cap takes it as his other hits (107.41 before armor for his row). The survey's row is 42.0, 2 hits, 84.0;
  his typical hit stays 24.0, as the blast lies above the median. The tier V survey: cap 107.41, max hit 107.41, over
  none, as before.
- **The bench flier climbs as a player flies.** `BenchSeals` caps each step's vertical part at creative flight's
  steady climb, 0.375 blocks a tick (flying speed × 3 each tick against a vertical drag of 0.6: `LocalPlayer.aiStep`,
  `Player.travel`); across it keeps 0.544, and its reach stays 5. `theBenchSwingsAtTheSeals` pins both speeds as the
  flier's largest steps. The hardest case: 12 hits, 35 travel ticks (25 before), the first hit at tick 0, the fourth
  seal broken at tick 132 (125 before): 28 to spare in the 160-tick charge.
- **A real player's margin is thinner than the bench's** (the reviewer's estimate). The bench's flier starts on the
  ring at his height and swings at a perfect cadence. A real player in the hardest case needs about 135 ticks from
  the bench's start, close to 160 when taking off from the island under him (he hovers 5 above his target's floor).
  Two early swings on one seal can force a fourth hit, 10 ticks more. A seal missed costs only a quarter of the blast
  (10.5 a wave at tier I). The seal factors stay as they are.
- **His group band passes:** Standard x1.556, inside x1.32 to x1.80. Relaxed (x1.418) and Finale (x1.685) are
  reported, not pinned.

| Preset | Players | Fight ticks (median) | Min–max | Total ticks | Most adds | netHeld | Staggers | Healed | 4p / solo |
|---|---|---|---|---|---|---|---|---|---|
| Relaxed | 1 | 8277 | 8041–8479 | 8627 | 3 | 0.0000 | 1 | 0.0000 |  |
| Relaxed | 4 | 11733 | 11384–12070 | 12083 | 3 | 0.0000 | 3 | 0.0000 | x1.418 |
| Standard | 1 | 11893 | 11746–11951 | 12243 | 3 | 0.0000 | 2 | 0.0000 |  |
| Standard | 4 | 18511 | 18120–18972 | 18861 | 3 | 0.0000 | 5 | 0.0000 | x1.556 |
| Finale | 1 | 14958 | 14681–15414 | 15308 | 3 | 0.0000 | 5 | 0.0000 |  |
| Finale | 4 | 25209 | 25178–25549 | 25559 | 3 | 0.0000 | 8 | 0.0000 | x1.685 |

- **The effect on his medians** is below the fights' own spread. Against Task 25's run of the same six fights
  (`t25/fights.log`): Standard solo 11888 → 11893 (+0.04 %; −1.2 % off the target, 12040, which stays), at 4 players
  18317 → 18511 (+1.1 %); Relaxed +0.4 % and +0.9 %; Finale −0.6 % and −0.4 %. The reviewer expected about +0.3 % for
  the climb (some 10 ticks a charge); the fights' seeded runs diverge with any change of timing, so these moves mix
  the climb's few ticks with run noise of the same size.

| Fights | Players | Seal health | Charges | Broken | Hits a charge | Last break (mean, most) | Travel a charge | On the seals a charge | Blast |
|---|---|---|---|---|---|---|---|---|---|
| Relaxed | 1 | 18.2 | 9 | 36 of 36 | 4 | 60, 67 | 43 | 61 | 0.0 |
| Relaxed | 4 | 26.4 | 14 | 56 of 56 | 8 | 42, 50 | 135 | 43 | 0.0 |
| Standard | 1 | 26.0 | 15 | 60 of 60 | 8 | 98, 107 | 41 | 99 | 0.0 |
| Standard | 4 | 41.6 | 26 | 104 of 104 | 12 | 49, 60 | 127 | 50 | 0.0 |
| Finale | 1 | 32.5 | 23 | 92 of 92 | 8 | 100, 110 | 41 | 101 | 0.0 |
| Finale | 4 | 56.9 | 34 | 136 of 136 | 12 | 49, 60 | 127 | 50 | 0.0 |

- Every seal still broke before the first wave; the bench took no blast damage. The seals took 99 of a charge's fight
  ticks solo at Standard (91 before the cap; its travel 41 a charge, 31 before), 2.5 % of the solo fight's hurtable ticks
  (3 charges a fight), and 50 at 4 players, 1.4 % of the group's (5.2).

### Decisions taken where the spec was silent (continued)

10. **His growth keeps him clear** (decision D; Task 5 and its fix). His box grows about its feet from tick 40 to 100: `FirstAscendant.fudgePositionAfterSizeChange` answers false, as vanilla re-centres a box of at most 4 × 4 after each size change, which in open air would sink his feet by half of each step's growth; the fit checks replace that nudge. At the growth's beat (tick 40) `clearForGrowth` checks where the lift left him: where his grown body (`Finale.grownFits`) would not fit, or outside his flight's bounds, he goes to the nearest spot inside them if it fits there (he rises in place), else to open sky over the centre (`openSky`). A break resumed after a reload does this at once, and so does a knight set up straight into stage 5. His flight's guard waits while the lift moves him (`Finale.lifting`), so the lift only rises; through the rest of the scene he holds.
11. **The seams break in rings from the centre out, ticks 70 to 100** (decision E; Task 6 and its fix): 1406 columns, three layers each, 4218 edits on a whole template, under the plain tag `finale/seams`, which never expires (no realm teardown touches it; his removal restores them). Only the throne's Seam Stone breaks, a ring at a time with a deepslate's crack. Players on a seam at tick 68 go to the nearest free island edge (`SeamBreak.movePlayers`, `ZenithArena.edgesNearest`), at rest, their fall forgotten, for no cost; spectators and creative fliers stay. The break is idempotent per column: a reload mid-break, or a knight loaded past it, moves the players and breaks what is left at once (`movePlayersOnce`, `breakAll`). A refusing arena keeps the platform whole ("Known limits").
12. **The box is 46, the soft edge 40, the hold 42** (decision E, A1; Task 7, its fix and the Task 9 fix). Once his sky is free on a throne, on each of his server ticks (after his AI step, and through his DEATH scene too, where no AI step runs: `FinaleEdge.tick` from `FirstAscendant.tick`), every player of the arena flying or gliding (`FinaleMotion.aloft`) more than 40 (flat) from C is pushed back: the outward part of their speed becomes 0.8 inward (`EDGE_PUSH`), its tangential and vertical parts kept, and `hurtMarked` sends it to their client. Past 42 (`EDGE_HOLD`) they are held on that circle, on their own radial line: a teleport the server keeps until their client takes it, their look and gliding kept, made only where their box fits there, with the edge's speed sent right after it (the teleport resets their client's speed). Above C + 30 (`ASCENDED_CEILING_HOLD`, his flight's ceiling + 6, 3 under his crown there: decision 45) the same, the upward part of their speed a push down; C + 66, 6 under the box's top, was the hold until the final fix. The edge holds only in his ascended form, so there is no other ceiling's hold: final fix 2 removed `CEILING_HOLD` and `FinaleEdge.ceilingHold`, whose C + 66 for a knight not yet ascended was never applied (final review m2). A rocket's boost or a client's latency would otherwise carry a flier to the box's 46, where the run drops a player at the tick's end. The line "The Zenith ends here" comes at most once every 40 ticks (`EDGE_GAP`). The arena's players are those in its box and, of his run, those up to 16 past it (`RUN_REACH`: a burst of a fast flier's move packets between two of his ticks). Spectators, players outside the box and not of his run, and players on the ground are left alone: a grounded player past 40 stands on no island, and the fall rescue has them. The fall rescue lands on the nearest safe floor to the fall (`ZenithArena.safeFloorNear`): square rings walked outward from the fall's column, nearest by flat distance, never where a player would touch his body grown by 1.5, never on a gate's pillar (a ruin out of the islands' reach once the seams are gone) and, while his seams have not settled, never on a seam.
13. **The giant grasp's pull is its own** (decision G, A9; Task 12 and its fix): `SafePush.sprintablePull(victim, 0.0937)` a tick (LANE-GUIDE trap 10), which settles at about 0.1127 on land, between a walk's push (0.098) and a sprint's (0.127), so a sprinter outruns it and a walker is drawn in (each by nearly a block over its 60 ticks); a flier within 20 of his body is pulled toward it, up or down, settling at 0.9 of its own sprinting flight; a glider is not pulled. On the floor it takes every player within 20 (flat) of its centre, the drawn ring (decision 44 below). The centre lies on an island, the floor nearest the point under him (`FinaleMoves.islandAt`), never over a seam or the void, and each tick keeps a grounded victim's whole speed on its ground (`SafePush.keptOnGround`), so a lagging client never slides into a seam (proven up to a round trip of 150 ms: "Known limits").
14. **The cascade giant's riders are the Elements realm's own** (`ElementsRealm.elementOn`), so frost, tide, storm and magma act as in the realm; the storm's jump, a blow as in the realm, reaches only a player inside one of the cascade's warned circles (the Task 11 fix: no hit outside a warning). On the central island the cascade takes the outer islands nearest its target (`GiantMoves.islandsBeside`, ties by the target's spot; it replaced the plan's `nearestIslands` in the Task 13 fix). The giant starfall follows every player of the arena over its islands and marks no circle for a flier more than 24 over the floor (`STARFALL_HEIGHT`), whom no star could reach.
15. **A realm seal is a lit realm lamp** (`client/RealmSealRenderer`: the gate's lamp of its realm, full bright and turning; a struck one flashes red, a broken one shrinks away over 20 ticks; drawn up to 128 times the client's entity distance), no model of its own: `RealmSeal.SEAL_BASE` 26 at tier I solo Standard, scaled by his group, his tier and his preset only (`RealmSeal.healthFor`, where the plan's `FirstAscendant.sealHealth` went; decision 31 below).
16. **The renderer's shadow follows his scale** through one framework hook (`CelestialBoss.shadowScale`, 1 for every other boss).
17. **His timings carry his looks** (`lookStages`, written only where a boss has other than three), so the toolkit counts his five stages from his timings, not from his attacks.
18. **The riposte's tell is a glow bone** (final review M2, A2): a tint multiplies the texture and cannot make the blade brighter, so a sheath of white light (`blade_glow`, every one of the 836 texels its two cubes show in his texture glow-masked: their box-UV faces in the 256 × 256 texture, twice the 128 atlas, each texel with any alpha, as the build counts and prints them, `riposte glow: 836 visible texels`; a count of the texture's texels, not of what a pose shows; full-bright through `BossRenderer`'s existing `AutoGlowingGeoLayer`: no new render path; pinned at the build and by `AscendedLookTests.theRiposteLightsHisBlade`) shows only in the riposte's tell, while a reserved `BLADE_ELEMENT` value says the window is open; `boneTint` gives it no element. Hidden everywhere else (stages 1 to 4 outside the tell, the break, stage 5). The chest dust goes.
19. **His stage-5 clips are a flier's** (decision H; decision 35 below): no model floor in the air but an island at least `FLIGHT_FLOOR` (2 blocks) under his feet, blade depth and blend sweep checked as everywhere; the break's clip is floor-checked to its tick 10 (`GROUND_UNTIL`), and the death is a flier's, his feet hanging from its first frame. Cut seams the check refuses pop (`FirstAscendant.CUT_POPS`, B3a's rule): ten cuts into `phase5` and seven of his ascended moves' cuts into the stagger or the death, 58 popped seams in all, while 37 of the 95 cut seams blend. The body check still counts his plates (`plate_chest`, the pauldrons, the tassets) as his body in stage-5 clips, where they are hidden: conservative, so some poses keep clear of a breastplate nobody sees.
20. **His lines are italics under the card, without quotation marks** (decision I): six of them, the intro's only in the full intro (decision 43 below), the other five whatever their scene's length. The German condition line of the Great Rush drops "auf beliebiger Stufe" to fit the altar's three lines, and the English drops "at any tier" with it (A6; the Codex keeps the whole rule).
21. **The next step after the Ascendant armour is him** (A5): `NextStep.FINALE` after `ASCEND` (a player with his kill but no Ascendant armour is still sent to forge it), then `DONE`, whose "every constellation shines" needs his kill. The Codex's front page keeps its six rungs and counts ten bosses: the seventh does not fit, and the ascendant rung is complete by wearing the set.
22. **The Great Rush's Zenith waits placed, not forced, until the move** (decision K): only the current arena's chunks stay forced.
23. **The optional seam-window polish is not done** (decision H): its hook would sit in the shared export every boss's byte-identical proof rests on. The bake's seam windows stay at B3a's 11 (his new clips add none), each held by `window_check`.

### Decisions the reviews took

The coordinator's decisions on the task reviews, the fixes and the amendments, where they changed what the plan wrote (24 to 44), and on the final integration review (45 to 47, the final fix). The decisions file's "Corrections after planning" carries the binding ones too.

24. **His guard never sets him in blocks** (Task 4 review I1, the Task 4 fix). Out of his flight's bounds, the guard teleports him back only to a clear spot: the nearest spot inside, then a block at a time toward C + 3, the first where his body is clear. With none (a roof too low for the giant) he stays where he is, at rest, and an AI step searches again only after 20 ticks (`FinaleMotion.SCENE_GUARD_EVERY`), so a giant under a roof does not test dozens of big boxes every step. The hiding rule's answer (a blink beside a hidden target) runs his guard at once (`FirstAscendant.onTargetHidden`), so no stage-5 move starts from the target's feet. In scenes he holds (no drift; the guard looks once a second, never while the break's lift moves him), and with no AI he stays still, as vanilla keeps every mob it does not control (`FirstAscendant.travel`).
25. **The sky is free only where it was bound** (Task 5 review M1 and M5, the Task 5 fix). In stage 5 his sky is free from the break's beat on, and at once for a stage-5 knight outside the break's scene (a load, a summon: `FirstAscendant.skyFree()`, the invariant his setup keeps), and the line "The sky is free" goes out only on a throne: off one nothing was bound, so nothing is told. A knight set up straight into stage 5 checks his grown body's fit before he grows (`clearForGrowth`). A break resumed or a knight loaded past it moves the players on seams before every seam goes at once (`SeamBreak.movePlayersOnce`, then `breakAll`).
26. **The seams take only Seam Stone** (the Task 6 fix): a block a player put on a seam stays, and `movePlayers` skips a column whose Seam Stone is gone. `SeamBreak.settled()` says when no seam is left to break (the fall rescue's `skipSeams` reads it).
27. **A Shadow Echo charge is spent as its attack starts** (Task 9 review M8, the Task 9 fix). It is lost when that attack is staggered, aborted or fizzles (a clamped dive); a combo spends one per link, as each link is an attack that starts; the ultimate and Shadow Echo itself take none. The run's flag (`Finale.shadowedRun`) is let go on each of his AI steps with no attack running, so an attack that takes no charge never inherits the last one's.
28. **The beam is warned for 14 ticks and drawn as it hits** (Task 10 review I1, the Task 10 fix; Task 18 fix; Task 28 and its fix). Each tick's warning line is drawn `BEAM_LEAD` 14 ticks ahead, the path's opening (its first 15 lines) as the move starts, so every spot is warned at least 14 ticks; the drawn beam's core and half its glow (`BEAM_GLOW` 1.5) make the hit radius, 1.0, so what is drawn is what hits. It sweeps from his right to his left, with his blade (the Task 18 fix swapped its ends). A foot within 0.5 (`BEAM_LINE_MIN`, flat) of his column (the beam straight down: a dive leaves him over the player it struck) would give a line of no length, which a warning zone refuses: that tick's warning is a line along the path through the foot instead (`AscendedMoves.beamLine`; Task 28, found by the showcase), facing south should the path have no length (the Task 28 fix, coordinator's item M1).
29. **The dive fizzles where his bounds stop it** (Task 10 fix). A dive whose landing his bounds keep from its goal (flat more than `DIVE_LAND` 1.5 from it, his flight's floor holding his feet more than `DIVE_UP` 6 over the spot, or his ceiling holding them more than 1.5 under the goal) draws no circle and hits no one, and his rule refuses such a spot (`when`). Only off a throne can it happen: none of the 1008 throne spots is clamped (`FinaleProofTests.aDiveIsDodgedByLeapingToAnotherIsland`).
30. **The giant blink chain plans what fits and breaks off like B3a's** (Task 12 review I2 and M5, the Task 12 fix; the Task 28 fix). The chain runs only to the points his body fits at as it is planned, and only the cuts to them are warned; a point taken after its warning breaks the chain off there, with no blink and no cut from it on, the warnings of the cuts that will not come taken away. A chain whose first point he cannot fit at is refused by its rule and ends at once when forced (the Task 14 fix). A cut from a point to itself (the chain begun over its first point) would have no length: within 0.5 (`BLINK_LINE_MIN`) it is a short line along the chain's next leg through the point, warned and struck alike (`GiantMoves.blinkCut`; the coordinator's Task 28 fix, its test written first).
31. **The seals' health** (Task 13 review, then the Task 15 review and the coordinator's rule in the Task 15 fix). `RealmSeal.healthFor` is `SEAL_BASE` 26 × his group's factor × his tier's health × his preset's health, nothing else. Gear scaling stays out: Celestial Bane counts in it, but a seal is no boss, so Bane adds nothing to a hit on a seal, and a Bane player's seals would outgrow what they can deal within the charge. The config's health multipliers stay out too: an admin's "bosses ×3" would make the four unbreakable within the 160-tick window. The hardest case (one player, tier V at the default config's ×1.8, Finale at ×1.25) is 58.5, three hits of his reference gear (20) a seal, twelve for the four; the bench breaks the fourth at tick 132 of the charge. A seal is never saved, never summoned and refuses portals (the Task 13 fix), and it flashes red when struck.
32. **The blast is a hazard at 3.5 m** (Task 14 review I1, the Task 14 fix; Task 25 review M4, the Task 25 fix). The Last Ascension's waves are aimed at no one: no shield answers them, the seals do (dealt as a blow, a raised shield cancelled them). They stay ultimate damage (Steadfast takes 40 % off, the one-shot cap applies). A full wave is `BLAST` = 3.5 × `TYPICAL` / 2, 42 at m = 24: 42, 31.5, 21, 10.5 and none by the seals left, 84 for both full waves, R2's limit for an ultimate (decision G's 38.5 and 77 were for m = 22).
33. **The poise lock covers the whole Last Ascension** (Task 14 review M1, the Task 14 fix): `FirstAscendant.poiseLocked` is true while it is his current attack, its rise, charge, waves and recovery. The framework staggers him once as it completes, and that stagger's lockout (400 ticks) outlasts the poise's window (60), so the poise the attack took cannot stagger him a second time.
34. **The wings are proposal (b)** (Task 16 review I3, the coordinator's choice; the Task 16 fix). Two planes a wing on the same bones and pivots (the primaries raised 45° and swept back 24°, the secondaries nearly level and swept back 34°), a V silhouette with the tips at the crown's height, and a halo set higher, framing the crown (y 36 to 58). 111 cubes of the 140 budget; the atlas stays 128 × 128 and his trophy keeps its size. Where the planes met his body the wing values were lowered (the gale, the beam, the Last Ascension; Task 18), and his own wing check (`wing_check` in his `played_check`, the Task 18 fix) holds them per texel off his head, arms, legs, tabard and trunk.
35. **His stage-5 clips are checked over an island** (Task 17 review I1 and I2, the Task 17 fix). The floor under a flier is an island's, at least `FLIGHT_FLOOR` (2 blocks) under his feet (`FLOOR_AIR`, −10.67 px at the giant's scale, his timings' `flight_floor`), so the dive's plunge cannot take the blade into an island; the break's feet start to hang with the lift. His feet hang toes down (`HOVER_FEET`, +30° and +22°): the plan's dry run had the signs the wrong way, toes up. The wing keys' signs were corrected too (Task 16 review I2).
36. **The hint after his break** (Task 20 review, the Task 20 fix). `hint.ascended` comes only on a throne (off one there are no islands to leap between), to every player of the arena (`Finale.playersInArena`), at least 40 ticks after the line "The sky is free" (`Finale.HINT_AFTER_SKY`: the cinematic break's end; in the plain run tick 83 of the scene's clock, past the plain break's end at 60). The realm cards are dropped (B3a decision 12).
37. **His chapter keeps to what the Zenith allows** (Task 21 review I1, the Task 21 fix): the riptide advice went (no water and no rain in the Zenith); every number is the code's and tested (`FinaleCodexTests`), the German says "Zenitsiegel".
38. **Nobody meets him first in a rush** (Task 22 review I1, the coordinator's decision (a), the Task 22 fix). In the Great Rush only players who have defeated him go along (`Rush.mayGo`, spec §3.6); the others are told why (`trial.celestialascent.refuse.left_out`). The other rushes keep B2b's rule.
39. **A move that fails** (Task 23 review I1 to I3, the Task 23 fix). Nobody reaching the Zenith at the move (every player's move failed, or the Zenith gone) aborts the run with its refund: a technical failure, not a lost run. The players' own things in the colosseum (the stacks they threw, their tridents) are owed to them at the move, before the teleports, not swept away with the colosseum (an amendment to decision K, step 4). A player whose own move fails goes back to the altar with a line of its own (`trial.celestialascent.move_failed`).
40. **The bench at the seals** (Task 24 review I1, Task 25, Task 25 review I2, the Task 25 fix). The bench's attackers swing at the seals as players would, at the reference cadence, flying between them at creative flight's speeds (0.544 across, 0.375 up: its steady climb), reach 5 (`BenchSeals`), instead of breaking them for free after the reaction time; those ticks count as fight ticks.
41. **His group band is the flat band ×1.2** (Task 25 review I1, the coordinator's decision (a); the amendment to decision M above; the Task 27 fix). The scale is the real-play cadence's: a player's sword swings at full strength every 12 ticks against the ten bosses, his set at the cap's 10 against him. On the bench's strict count of full strength the sword takes 13 ticks (its float modifier, −2.4F, leaves the attribute at 1.5999999), which would make it 1.3; the band models real play, so 1.2 stays. (1.3 would also put his Relaxed ratio, ×1.418, under its scaled band's ×1.43, but Relaxed is logged, not pinned, so that did not decide it.) The band's edges are exact since the Task 27 fix: the flat band's edges times the scale as the decimals they are written as (1.5 × 1.2 is 1.80, where the doubles' product is 1.7999999999999998), the medians held to them without a division.
42. **The run through his real break is at tier II** (Task 27): tier I claims no trophy, so tier II is the lowest tier at which his death's trophy claim, its owed delivery and its records are all exercised. The Task 27 fix closed its gaps: the cinematic scene's 140 ticks, and in the plain run the move off a seam (at 29 of 60) and the bound sky (bound at 42, free at 43).
43. **No line on a short intro** (the coordinator's decision after the showcase, the Task 28 fix): his intro line shows only in the full cinematic intro (`SceneLines.key(boss, scene, stage, length)`, the overlay passing the scene's synced length): the veterans' and a rush's 40-tick intro would show a line of a dozen words at a readable strength for under a second. His other five lines show whatever their scene's length.
44. **The giant grasp's ring is its reach** (Task 12 review M1, the Task 12 fix). Task 12 measured the pull's reach from his body in 3D for every victim, so on the floor it took players only within about 18 of the ring of 20 it drew: lenient, but not what the ring said. Since its fix a grounded player is taken by the flat distance from the grasp's centre, so the drawn ring of 20 is the exact reach on the floor; a flier keeps the 3D distance from his body.
45. **No flier over his crown** (final review I1, the coordinator's decision; the final fix). His feet stop at his flight's ceiling, C + 24, so his crown is at C + 33, and every stage-5 move stops at or below it: a flier perched just over it could strike his crown or shoot him, out of reach of all but the Last Ascension, though spec §2.4 says fliers are hit as well. In his ascended form the edge's ceiling hold is C + 30 (`FinaleEdge.ASCENDED_CEILING_HOLD`, his flight's ceiling + 6), 3 under his crown at his ceiling, instead of C + 66; its line and its gating are the hold's as before (decision 12). He hovers 5 over a flying target, up to his ceiling, and at his ceiling his crown (C + 33) is over a flier held at C + 30: a flier he targets is inside the height of the gale's column (to his head) and the slash's (up his body) wherever it flies (`EdgeTests.noFlierHidesOverHisCrownOrUnderTheIslands`). On a throne both columns reach at least C + 32 (`FinaleMoves.COLUMN_TOP`: the hold and a flier's height; `columnUp`), not only his head, so a flier he does not target cannot perch over his crown while he hovers low over a grounded target either (final fix 2, final review m1; `EdgeTests.noFlierPerchesOverALowGiant`); off a throne they stop at his head as before. Before his ascended form the edge holds nobody, so there is no other hold (final fix 2 removed the unused C + 66 answer: decision 12).
46. **No flier under the islands** (final review I1, the coordinator's decision; the final fix). Every column of his moves reached 3 under C.y, the height a player stands at on the floor (`Telegraph.HEIGHT_RANGE`), and the rescue's line lies at C.y − 13 (`ZenithArena.RESCUE_BELOW`), so a flier between them, in the gaps under the islands, was out of reach. On a throne the columns of his anti-air moves, the gale's and the giant grasp's slash, and their shadows', reach down to the rescue's line (`FinaleMoves.columnDepth`, through `CelestialBoss.enemiesInColumn(zone, down, up)` and `VoidRealm.leaveShadow(zones, damage, hazard, down, up)`; the old calls keep the usual 3); off a throne the ground under a zone is solid and they keep the usual 3. Their warnings are the same outlines on the floor, drawn over the gaps too since final fix 2 (final review I1, the coordinator's choice (b)): on a throne `FinaleMoves.column` sets a synced flag on their zones and their shadows' (`Telegraph.throughGaps`, `WarningZone.isThroughGaps`, false for every other zone), and the client lays such a zone on the islands' tops, which hide it from under them, and flat at the floor's height over every column without ground within 3 (`WarningZoneRenderer`: a seam's gap, an island's edge; both faces drawn), so a flier in a seam's gap or under an island's edge sees from below the warning of the hit that reaches them. Every zone without the flag, every other boss's and every B3a one, is drawn as before. The Codex tells it: "Hiding under the islands does not escape his gale or his grasp." Pinned: `EdgeTests.theFlagOverTheGapsIsSynced`, `noFlierHidesOverHisCrownOrUnderTheIslands` (the four flagged zones, no other), `onlyHisDeepColumnsAreDrawnOverTheGaps` (none of his five other moves' zones), `LastAscensionTests.theBlastScalesWithTheSealsLeft` (none of its), and off a throne `AscendedMoveTests.wingGaleStrikesAndPushes`, `GiantMoveTests.theGiantGraspSlashesUpHisBody` (not flagged). The draw itself is client-only and not tested on the server. No proof needed adapting.
47. **Pets follow their owners into the Zenith** (final review M5, the coordinator's rule; the final fix). B2b's sweeps spare the roster's tamed animals while a run goes on (the arrival's clearing, the pauses, the win: `TrialArena.sweep` given the roster), and a pet can be in an arena: no teleport into one takes a pet along, but a parrot on a player's shoulder travels with them and comes down there. So at the Great Rush's move each tamed animal in the colosseum whose owner reached the Zenith follows them to their arrival spot, before the colosseum is swept (`TrialFlow.moveOn`, `petsIn`, `follow`; `GreatRushMoveTests.aPetFollowsItsOwnerIntoTheZenith`); the pets of a player whose move failed go with the sweep, as every pet in an arena does at a run's end. Two notes (final fix 2, final review m3 and m4): the pets' path across dimensions is untested, since the GameTest server has one level of each vanilla kind and no Trial or Zenith level, so the test moves them within one level; that path (`changeDimension`: the pet's owner, sitting and leash copied with its data, its chunk forced and its owner there) was traced by hand in vanilla's source instead. And a player whose own move failed while riding another mover's tamed horse is carried along with the horse (vanilla's `changeDimension` takes its passengers), and the failed-move check then finds them in the Zenith and keeps them in the run: harmless, and it needs a horse in an arena (creative or commands).

### What B3b built

- **The framework (Tasks 2, 3, 15):** `CelestialBoss.transitionTicks(newPhase, cinematic)`, `poiseLocked()`, `shadowScale(pt)`, `giveLoot` answering whether it paid (an unpaid participant's trophy claim released); the timings' `transitionByStage` and `lookStages`; every other boss as before (`AscendedHookTests`, `AscendedFormTests.theTenCastTheirShadowsAsBefore`).
- **His form (Tasks 3 to 7):** a synced scale (1 to 3, saved as `Scale`), his box, eyes and shadow following it, growing about its feet; flight without `FlyingBoss` (`ascendant/finale/FinaleMotion`: bounds, hover, guard); the break's 140 ticks (60 plain) beat by beat from his AI step (`Finale`); the islands and the seams (`ZenithArena` helpers, `SeamBreak`); the soft edge and its holds (`FinaleEdge`); the sky freed at the break (`SkyBinding`); the fall rescue near the fall.
- **His moves (Tasks 8 to 14):** Wing Gale, Crown Dive, Shadow Echo, Four Realm Beam, the four giant variants and the Last Ascension with its four realm seals (`AscendedMoves`, `GiantMoves`, `LastAscension`, `RealmSeal` and its lamp renderer), each with its own clip; the combo `ascended_onslaught` (Wing Gale into Crown Dive); his damage table `AscendantDamage.FINALE`.
- **His tiers and rewards (Task 15):** tiers III to V in the finale as every boss's (tier IV's longer hazards, tier V's rage); an unpaid trophy claim released.
- **His look and clips (Tasks 16 to 19):** plates that shatter, wings (proposal (b)) and a halo that grow and turn, the riposte's glow; `idle_p5`, `walk_p5`, `phase5`, the death in the air, nine attack clips (21 in his set); the toolkit's fifth stage, every other boss's, minion's and titan's assets byte-identical after each art task.
- **His voice and the Codex (Tasks 20, 21):** six lines under the scene card (`SceneLines`, a fourth row of the overlay's card), the ascended hint, his chapter "The First Ascendant", the next step.
- **The Great Rush (Tasks 22, 23):** eleven bosses, his kill in its unlock and in everyone's who goes along, its old times dropped once (`TrialRecords` version 2), its last act in a Zenith arena reserved at the start (`TrialRun.next`, `TrialFlow.moveOn`), its bar naming "The Zenith" (the bar survives the change of dimension on a real client: the Task 28 showcase).
- **The bench (Tasks 24, 25):** the seals' swings (`BenchSeals`), the ring following his width, his health (4200), typical hit (24) and target (12040), his group band ×1.2.
- **Proofs and runs (Tasks 26, 27):** four arena proofs on the placed throne (the seals to blows and arrows, the gale on a flier and on the ground with the grasp, the dodged dive) and two whole Zenith runs through his real break (cinematic at tier II, plain at tier I).
- **The showcase (Task 28):** his finale in the real Zenith, in both languages (the coordinator builds the gallery's section from its shots); it found the zero-length beam warning, fixed there.
- **The final fix (after the final integration review):** no flier out of his reach, held under his crown (decision 45) or under the islands (decision 46); the players' pets after them into the Zenith (decision 47); the Great Rush through his real break, tested end to end (`GreatRushRunTests.theGreatRushCrossesHisBreak`, its own batch `b3b_rush_break`).
- **Final fix 2 (after the final fix's review and the closing's first round):** the deep columns' warning drawn over the gaps (decision 46); on a throne the gale's and the grasp's columns up to at least C + 32, so no flier perches over a low giant (decision 45); and the Trial tests' arena cleanup, which missed an arena its batch's end had let go (`TrialTestKit.clearArena`, `FailedTestCleanup`: a test-kit fix, no gameplay change).

### Tests

80 new tests (the plan's 64, and 16 more from the reviews' fixes, the showcase and the two final fixes), the suite 1832 → 1912. The new batches hold 78 of them:

| Batch | Tests | Tasks |
|---|---|---|
| `b3b_hooks` | 1 | 2 |
| `b3b_scale` | 2 | 3 |
| `b3b_flight` | 4 | 4 and its fix |
| `b3b_break` | 4 | 5 |
| `b3b_break_plain` | 1 | 5 (scenes off: a batch of its own) |
| `b3b_islands` | 4 | 6 |
| `b3b_break_refused` | 1 | 6 (arena changes refused) |
| `b3b_edge` | 6 | 7, the final fix, final fix 2 |
| `b3b_moves` | 6 | 8 |
| `b3b_shadow` | 3 | 9 |
| `b3b_beam` | 3 | 10, 28 |
| `b3b_giants` | 7 | 11, 12 and its fix, the Task 28 fix |
| `b3b_seals` | 3 | 13 |
| `b3b_ultimate` | 4 | 14 |
| `b3b_tiers` | 2 | 15 |
| `b3b_art` | 4 | 16 |
| `b3b_texts` | 3 | 20 |
| `b3b_codex` | 1 | 21 |
| `b3b_rush` | 3 | 22, 23 |
| `b3b_rush_roster` | 1 | the Task 22 fix |
| `b3b_rush_run` | 2 | 23 |
| `b3b_rush_break` | 1 | the final fix |
| `b3b_rush_move` | 4 | the Task 23 fix, the final fix |
| `b3b_bench` | 2 | 24, 25 |
| `b3b_proofs` | 4 | 26 |
| `b3b_e2e` | 1 | 27 |
| `b3b_e2e_plain` | 1 | 27 (scenes off) |

The table's 78 and two tests of final fix 2's test-kit fix in older batches make the 80: `TrialRunTests.theCleanupSweepsAnArenaItsBatchLetGo` in `b2b_cleanup_untracked` (a batch of its own) and `FailedTestCleanupTests.staleThingsDropInsideATestsGround` in `test_cleanup`, its class's batch. Three of B3a's tests were rewritten for the break, not added: `FirstAscendantTests.theBreakEndsTheFight` and `aHealthSetBelowTheBreakEndsHimToo` became `theBreakBeginsHisAscendedForm` and `aHealthSetBelowTheBreakBeginsItToo`, and `ZenithRunTests.aWholeAscentToTheBreak` became `aWholeAscentAndHisDeath`.

The 16 beyond the plan: the low roof (the Task 4 fix), the blink's break-off (the Task 12 fix), nobody meeting him first in a rush (the Task 22 fix), the move's three failures (the Task 23 fix), the beam straight down (Task 28), the blink from its first point (the Task 28 fix), from the final fix his reach over his crown and under the islands, the Great Rush through his real break and the pets at the move, and from final fix 2 the flag over the gaps synced, only his deep columns drawn over the gaps, no perch over a low giant, the cleanup of an arena its batch let go, and an earlier run's things dropped in a test's ground. Far-origin grids 132 to 180 (163 to 180 by the fixes). The art toolkit's unit tests (`cd tools/art && python -m unittest animkit.test_attacks animkit.test_euler animkit.test_played animkit.test_rig`): 70.

### Notes for C, D and E

- **Armour stage V** (Evolution 2.0) takes the Spark of the First; the tier bench's V/I goal (×1.5) is checked once a stage V exists (B2a).
- **The port pass:**
  - `SkyBinding` holds the bound sky's mechanism in one place, to swap on targets without it: it relies on NeoForge's creative-flight attribute (`NeoForgeMod.CREATIVE_FLIGHT`, a transient modifier), which the Forge targets lack, so they need another mechanism.
  - His scale is a synced float with `refreshDimensions`, not the vanilla scale attribute the 1.20.x targets lack; his feet stay put through `fudgePositionAfterSizeChange`, which a target without that hook needs another way to keep.
  - His scale uses 1.20.5+ API: `getDefaultDimensions(Pose)`, `EntityDimensions.scale` with the eye height carried in `EntityDimensions`, and `fudgePositionAfterSizeChange`. The 1.20.1 targets need another route: `getDimensions(Pose)` with `getStandingEyeHeight` for the eyes, and another way to keep his feet put.
  - The Zenith's dimension JSON and its throne template are the files a target needs; `BossScenePayload` did not change (his lines read the boss's synced scene length).
- **The realms' own state** still survives their teardown (B3a's note); nothing in B3b asks whether a realm stands.
- **`RealmHost`** is at 55 methods (`shadowedRun` and the deep column `enemiesInColumn(zone, down, up)` added); `FinaleHost` holds the finale's own.
- **Balance:** the knight's Void Grasp margin and the borrowed crescent stay as B3a measured them: the bench showed no need (Task 25). His group band rests on his reference set's attack speed: change the set or the weapons, and `BossReferenceTests.referenceRowsMatchTheRealItems` fails until the band is looked at again. Should group fights against him be shorter, the levers are the set's attack speed bonus or his group health, both outside B3b.
- **The economy:** `Coins.format` formats with the system's locale (`String.format("%,d")`), so a Swiss system shows 15'900 in English (seen in the Task 28 showcase). It predates B3b and is left for a later economy pass ("Known limits").
- **A new finale move:** take a Shadow Echo charge through `FinaleMoves.begin(i)`, give it a row in `AscendantDamage.FINALE`, lay its zones on `Finale.finaleGround`, and keep its warnings to their hit with `untilHitAt(hit)` (LANE-GUIDE §3.16).

### Known limits

- **The death is a flier's.** A command's kill in his four realms plays it on the ground: the blade and his feet (by up to about 3 px) go through the floor for its 140 ticks.
- **The stagger keeps its ground clip** in stage 5: one stagger clip for every look (the framework's), so he staggers in the air with his feet as if standing.
- **A scene cut by a scene** (the break by a command's kill, `phase4` into `phase5`) is neither checked nor popped (B3a's limit, now with `phase5`).
- **A refusing arena keeps the platform whole.** With `mobGriefing` off (or `fights.arenaChanges` off, or a claim mod refusing his changes) the seams never break and the islands never form: the platform stays whole for his whole life (decision D), and his moves pick their spots by position.
- **Off a throne, a knight with no room grows into blocks.** Summoned underground with no spot in his home's column up to C.y + 24 where his grown body fits, he grows at home + 3 anyway (`Finale.openSky`'s last answer). An admin's edge (Task 5 review M2): a Zenith fight never meets it.
- **Fliers below the rescue line are rescued and pay** (decision E); a creative participant is rescued for free (kept from B3a).
- **The Last Ascension's waves under R1's floor** (10.5 with one seal left) are a reward, not an attack's hit.
- **A reload restarts the Last Ascension's clock.** His ascended form's time (`Finale.ascendedTicks`, from its setup) is not saved, so a knight loaded into stage 5 waits its 400 ticks (`LastAscension.NOT_BEFORE`) again. Only a knight summoned outside a run meets it: a Zenith fight never goes on across a reload.
- **The bench reaches him through the charge** without a reach check (its bias, above).
- **The plain break's clip lags its beats.** The 140-tick clip plays at speed 2 at most (`CelestialBoss.MAX_SCENE_SPEED`) while the beats run 140 / 60 as fast, so the sky frees (the scene's tick 43) with the clip at its tick 86, where the cinematic break has that beat at 100, and the scene ends with the clip at 120 of its 140; his look (the plates, the wings, the halo) follows the beats.
- **His lines need cinematic scenes**: with them off there is no card, so no line; and none in a short intro (decision 43).
- **The scene's card at a large GUI scale.** At 1080p with GUI scale 4 the scene card (the shared overlay's layout, every boss's) covers the boss's middle (Task 28).
- **The wave's burst reads like the dive's windup.** The Last Ascension's burst pose resembles Crown Dive's raised blade; the context tells them apart: the seals, the arena-wide circle, his height at the zenith (Task 28).
- **The Codex's front page counts ten bosses**: his kill shows in the next step and the tiers' tooltip.
- **The bake's seam windows** stay (B3a's 11; his new clips add none), each held by `window_check`.
- **No ultimate waits for a weakened player** (none of the ten does).
- **An offline participant's trophy claim.** A participant offline at his payout keeps their trophy claim spent, though nothing came (B2a's known limit, extended): the release of unpaid claims (`CelestialBoss.releaseUnpaidTrophies`) reaches only players online.
- **For preview testers:** a kill at B3a's temporary end (preview 12, at 40 %) counts as his kill, so the Great Rush may open for a player who has not seen the finale; and `TrialProgress` claims from 10-boss Great Rush wins survive the best times' version-2 migration (Task 22 review M1).
- **Coins in the system's locale** (outside B3b): `Coins.format` uses `String.format("%,d")`, so a Swiss system shows 15'900 in English; a later economy pass.
- **The grasp's ground hold is proven up to a round trip of 150 ms.** Each tick of the giant grasp keeps a grounded victim's whole speed on its ground (`SafePush.keptOnGround`), and `FinaleProofTests` proves it for a client 3 ticks behind (150 ms). At a higher latency, or on a server under 20 ticks a second (the client runs more ticks of its own per server tick), a player at an island's edge toward another can slide a few tenths of a block past what the server allows, drop into the gap and be rescued for a fifth of their health (final review M2).
- **Flight from other mods is not "aloft".** `FinaleMotion.aloft` counts gliding and the abilities' flight (creative, the Ascendant set's) only: a jetpack-style flier of another mod gets no edge push or hold, and past the box's 46 the run drops them ("left the arena", back to the altar). The edge's counterpart of B3a's limits of the bound sky (final review M3).
- **A Great Rush's start places two arenas in one tick.** The colosseum and the Zenith's throne (in another dimension) are both loaded and placed at the altar's click, so that a refusal (no Zenith, no free throne, a throne that will not build) costs nothing: one heavier lag spike per Great Rush than any other start (final review M6).

### Runs

- **The full suite:** three times in a row on `dbf494a6`, "All 1912 required tests passed" each time (1832 and the 80 new tests), in 5.7, 5.8 and 5.6 minutes (5 m 39 s, 5 m 49 s and 5 m 33 s).
- **A round before them:** three runs on `b8b98e20` (1907 tests) each failed one, `TrialRunTests.pauseSparesThePlayersThings`, "the frame hangs on the pillar": an earlier run's item frame hung there, saved with its chunk when the batch's end let the colosseum's chunks go before the kit's cleanup swept them. Final fix 2 found and fixed the cause (`eaf8fc4e`: `TrialTestKit.clearArena`, `FailedTestCleanup`); the three runs above include it.
- **After them:** `9896cf27`, the final review's last text and doc fixes (one German word in the Codex, "Windstoß" for "Sturm", and docs), came after the three runs. On it the subset `-PtestOnly='^b3b_(codex|texts):'` passed (4 tests), and runData left the tree clean.
- **runData** left the tree clean.
- **Encodings:** every text file B3b changed (149 files) decodes as strict UTF-8, with no byte order mark and no U+FFFD. No working copy mixes line endings, and no committed blob has a CR.
- **The preview jar:** `./gradlew jar -Pmod_version=2.0.0-preview13` built `build/libs/celestialascent-2.0.0-preview13.jar` from `9896cf27` (its `neoforge.mods.toml` says version 2.0.0-preview13), copied to `C:\modwork\ca_feature\preview\` (`gradle.properties` unchanged).

## C1: Stages IV–V (Evolution 2.0, part one)

Plan: `docs/superpowers/plans/2026-12-20-evolution-c1-stages.md`. Decisions: `docs/superpowers/plans/2026-12-20-evolution-c1-decisions.md`. Spec: `docs/superpowers/specs/2026-12-20-evolution-2-design.md` (§1, §2; §6.2–6.4 and §6.6 for C1).

### Anchors at the start of C1

Base commit: `fb8621d0` (B3b closed, preview13, the Evolution 2.0 spec). Full suite: 1912 tests.

| Symbol | File:line |
|---|---|
| ArmorStages.MAX_STAGE | `src/main/java/com/celestialascent/armor/ArmorStages.java:64` |
| ArmorStages.REQUIRED | `src/main/java/com/celestialascent/armor/ArmorStages.java:66` |
| ArmorStages.STAGE | `src/main/java/com/celestialascent/armor/ArmorStages.java:69` |
| ArmorStages.Evolution | `src/main/java/com/celestialascent/armor/ArmorStages.java:149` |
| ArmorStages.titanMats | `src/main/java/com/celestialascent/armor/ArmorStages.java:179` |
| ArmorStages.recipes | `src/main/java/com/celestialascent/armor/ArmorStages.java:190` |
| ArmorStages.onKill | `src/main/java/com/celestialascent/armor/ArmorStages.java:290` |
| ArmorStages.attributes | `src/main/java/com/celestialascent/armor/ArmorStages.java:316` |
| ArmorStages.tooltip: the numeral | `src/main/java/com/celestialascent/armor/ArmorStages.java:351` |
| CelestialArmorItem: the set_stage loop | `src/main/java/com/celestialascent/armor/CelestialArmorItem.java:64` |
| StationBlockEntity: the evolved message | `src/main/java/com/celestialascent/core/station/StationBlockEntity.java:169` |
| StationRecipe.Example | `src/main/java/com/celestialascent/core/station/StationRecipe.java:28` |
| StationCategory.setRecipe | `src/main/java/com/celestialascent/compat/jei/StationCategory.java:83` |
| CelestialJeiPlugin.registerRecipes | `src/main/java/com/celestialascent/compat/jei/CelestialJeiPlugin.java:98` |
| StationScreen.renderLabels | `src/main/java/com/celestialascent/client/StationScreen.java:30` |
| WeaponAbilities rows | `src/main/java/com/celestialascent/weapons/WeaponAbilities.java:73` |
| WeaponAbilities.i | `src/main/java/com/celestialascent/weapons/WeaponAbilities.java:91` |
| WeaponAbilities.starfall filter | `src/main/java/com/celestialascent/weapons/WeaponAbilities.java:226` |
| WeaponAbilities.lookTarget filter | `src/main/java/com/celestialascent/weapons/WeaponAbilities.java:273` |
| Weapons.attributes | `src/main/java/com/celestialascent/weapons/Weapons.java:203` |
| BossCounters.bossHit | `src/main/java/com/celestialascent/weapons/BossCounters.java:100` |
| ImperialAbilities.cooldown | `src/main/java/com/celestialascent/empire/ImperialAbilities.java:30` |
| VoidAbilities: the dash cooldown | `src/main/java/com/celestialascent/abyss/VoidAbilities.java:70` |
| StellarAbilities.onHurt: the night gate | `src/main/java/com/celestialascent/stars/StellarAbilities.java:55` |
| TitanAbilities.levels | `src/main/java/com/celestialascent/titans/TitanAbilities.java:42` |
| AscendantAbilities.onKey | `src/main/java/com/celestialascent/abyss/AscendantAbilities.java:84` |
| ArmorSets.syncBonuses | `src/main/java/com/celestialascent/armor/ArmorSets.java:80` |
| ArmorSets.onTick | `src/main/java/com/celestialascent/armor/ArmorSets.java:92` |
| Abyss: the set bonuses | `src/main/java/com/celestialascent/abyss/Abyss.java:177` |
| Empire: the set bonuses | `src/main/java/com/celestialascent/empire/Empire.java:207` |
| CelestialBoss.registerGoals | `src/main/java/com/celestialascent/boss/CelestialBoss.java:1061` |
| CelestialBoss.hurt: the 8 % cap | `src/main/java/com/celestialascent/boss/CelestialBoss.java:3085` |
| OneShotCap.cap | `src/main/java/com/celestialascent/boss/ascension/OneShotCap.java:91` |
| TrialEvents.onDeath | `src/main/java/com/celestialascent/trial/TrialEvents.java:169` |
| AscensionTier.roman | `src/main/java/com/celestialascent/boss/ascension/AscensionTier.java:66` |
| BossReference: the first_ascendant row | `src/main/java/com/celestialascent/boss/difficulty/BossReference.java:157` |
| StageBones.visit | `src/main/java/com/celestialascent/client/StageBones.java:21` |
| ItemModelGen.weapons: the stage loop | `src/main/java/com/celestialascent/datagen/ItemModelGen.java:51` |
| LangGen: set_stage | `src/main/java/com/celestialascent/datagen/LangGen.java:344` |
| LangGen: the Spark's tooltip | `src/main/java/com/celestialascent/datagen/LangGen.java:614` |
| GuideChapters: the evolution chapter | `src/main/java/com/celestialascent/guide/GuideChapters.java:766` |
| GuideChapters: weapons evolution.text | `src/main/java/com/celestialascent/guide/GuideChapters.java:833` |
| AscensionBenchTests.tierProblem | `src/main/java/com/celestialascent/test/AscensionBenchTests.java:119` |
| BenchCompat.prepare | `src/main/java/com/celestialascent/test/BenchCompat.java:80` |
| BossReferenceTests: Ascendant 20 + 20 | `src/main/java/com/celestialascent/test/BossReferenceTests.java:255` |
| AscendantTextTests: the list's length | `src/main/java/com/celestialascent/test/AscendantTextTests.java:143` |
| ArmorStageTests: nothing after stage III | `src/main/java/com/celestialascent/test/ArmorStageTests.java:73` |
| TrialTestKit: last grid id | `src/main/java/com/celestialascent/test/TrialTestKit.java:419` |
| Showcase: armor_stages | `src/main/java/com/celestialascent/client/Showcase.java:150` |
| gen_weapons: the stage loop | `tools/art/gen_weapons.py:495` |
| armorlib.Model.pack | `tools/art/armor/armorlib.py:224` |
| stage_preview.STAGE_LABEL | `tools/art/armor/stage_preview.py:23` |
| validate.MARGIN | `tools/art/armor/validate.py:39` |

### Changed for existing gear

- **Set stage II and III cooldowns** (spec §2.3, the coordinator's answer Q3): the Imperial blink 75 → 80 and 50 → 64 ticks (3.75 → 4 s, 2.5 → 3.2 s), the Void dash 60 → 64 and 40 → 51 ticks (3 → 3.2 s, 2 → 2.55 s), and so the Ascendant set's blink and dash at its set stage; stage V still ends shorter than today's stage III (blink 41, dash 33 ticks).
- **The ability keys** (H, G): a spectator's or a dead player's key press does nothing (`ArmorSets.onKey`; a death screen can still send one). Before C1 it reached the worn set's abilities.
- **Health over a relog and out of the End** (the coordinator's decision R10): health above the max health's base value is kept at logout and when leaving the End (`PlayerEvent.Clone`, not after a death) under `PlayerPersisted` (`celestialascent.health_on_logout`), and given back on the first tick once the set bonuses are on again, up to the max health and never lowering it. Before, a login or the End's exit set the health before the transient set bonuses were back, so an Ascendant wearer (+10 hearts) came back with at most 20. The bug is older than C1.
- **Set bonuses after a respawn** with the armour kept on (keepInventory, leaving the End): `ArmorSets.onRespawn` forgets what the player wore, so its next tick puts every full-set and 2-piece bonus on again. Before, the new player entity had none of the transient modifiers until a piece changed (since 1.x).
- **The per-player cooldowns** (R13): the Imperial blink's, the Void dash's (and its 12 invulnerable ticks), the Stellar set's falling star's and the Stellar weapons' falling star's stamps are `armor/PlayerStamps`, cleared at logout (a relog starts them ready) and ignored when they come from a later clock. Before, a world with an earlier clock than the last one (single player opens many worlds in one game) left the blink and the dash locked, and a Void wearer invulnerable, until its clock caught up.
- **The Void dash's invulnerability lets the fixed costs through** (the coordinator's decision R22, Task 22's review): its 12 invulnerable ticks give way to damage that bypasses effects (the Zenith fall rescue's and the Void realm's fifth of the max health, starving), as the Shroud's do (R16) and the stage ward does, at every stage and for the Ascendant set's dash too (`AscendantAbilities.invulnerableTo` asks `VoidAbilities`'; the Ascendant set, never hungry, refuses starving anyway). Before, a dash timed just before a fall rescue made the rescue free, and so the Void realm's fifth: the dash's invulnerability is from 1.x, the rescue from B3a. Damage that bypasses invulnerability still passes as before.
- **New, beside the unchanged night stars: the falling stars by day** (Daylight Stars, set stage IV). They ask the wearer's open sky, as the stage III stars always asked the wearer's night sky, never the attacker's (`StellarAbilities.onHurt`): a wearer under a roof by day calls none.

### Decisions taken where the spec was silent

The coordinator's decisions file holds the amendments (its §B) and the architecture; these are the plan's (the list goes on in "Decisions taken where the spec was silent (continued)", after the bench section):

1. **The split first, then stage V** (decision C.1): the stage logic moves into `evolution/` with `MAX_STAGE` still 3 (Task 2); one task then raises it with the thresholds, the values, the weapon rows, the recast cooldowns and the stage IV/V recipes (Task 3), so no commit has a stage IV or V without its costs.
2. **The tide, storm and magma rows continue their step** at IV and V (tide 2.5/3, storm 5/6 targets and 0.6/0.7 of the hit, magma 10/12 s): spec §1.3 says each row does, and gives no numbers for these three (the coordinator's answer Q5).
3. **The recast formulas** (spec-given, §2.3; their change for stages II and III is listed under "Changed for existing gear"): the blink 100/80/64/51/41 ticks and the dash 80/64/51/41/33, each `round(base x 0.8^(stage-1))` with a floor (20, and 13 above the dash's 12 invulnerable ticks); the set-stage texts say the new times.
4. **New ability damage is the player's magic** (`indirectMagic(player, player)`, as the Stellar falling stars): no weapon weakness or resistance applies, and every hit on a boss goes through `CelestialBoss.hurt` and its 8 % cap. Bosses are never pushed by a set ability's push (Titan's tide); the frost slow does reach them from Primal Force, as the Titan set's frost does today (Titan Stride's touches skip bosses: R12 below).

### Tier bench at stage V (C1 Task 20)

The runs were on `10cfd2a4` (the Task 18 review fixes) with this task's changes, committed with this section:

```
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_(tier_|fight_[a-z_]+_standard_1:)'
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_(tier_[a-z_]+_5|fight_[a-z_]+_standard_1):'
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_survey_tier5_'
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_'
```

- **Run 1**, the first command with the spec's values (+3 / +4 in every family): 8 minutes 40 seconds, 55 tests.
- **The tuning rounds**, the second command (tier V and B1's Standard solo fights, 22 tests): 3 minutes 23 seconds and
  3 minutes 19 seconds.
- **The final run**, the first command with the final values: 8 minutes 18 seconds of work, 55 tests. The machine slept
  for 27 hours 24 minutes in the middle of it (the log stops at 20:08:28 and goes on at 23:32:32 the next day, in the
  Astral Seraph's tier III fights). The bench counts ticks, so the sleep moved no number: its tier V medians equal the
  second round's, run at the same values, but for the Magma Titan (2096 → 2109) and the Void Sovereign (12007 → 12008).
- **The tier V survey**, the third command: 54 seconds, 11 tests.
- **The B1 bench**, the fourth command: 15 minutes 5 seconds, 66 tests.

**Setup.**
- Standard, solo. Each tier fights with gear at its own stage (`AscensionBenchTests.gearStage`; tier V: stage V) through
  the real `STAGE` component, as in B2a.
- **The titan rows** (the four titans) fight from tier II in the Titan set and with a titan sword and battleaxe, all of
  the element neutral for their titan, with the row's Sharpness and Protection (amendment 3; A26 for the armour):
  - Frost Titan and Magma Titan: tide;
  - Tide Titan and Storm Titan: frost.

  `BenchCompat.titanGear` changes the gear before the stage is set; `neutralElement` names the element.
  `AscensionBenchTests.titanRowsWearTitanGearFromTierII` pins it (batch `c1_bench_gear`, in the suite). Tier I, B1's
  bench, keeps every row's own gear.
- **The goal and the floor** are checked at tier V only (amendment 4): x1.5 at most (`GOAL`) and x1.0 at least
  (`RATIO_FLOOR`) of the boss's tier I target. Tiers II to IV are logged (`goal=- floor=-`). Every tier is still held to `STRETCH`.
- *Family* is the weapon family whose stage bonus the row's fight takes (`BossReference.ROWS`, and amendment 3 for the
  titans). *gearH (V)* is the gear scaling's health multiplier at the end of the tier V fights (the `[Bench]` lines'
  `gearH=`; the same in each row's fights at tiers II to V).

| Boss | Family | I (target) | I (run) | II | III | IV | V | V/I | gearH (V) | Goal | Floor |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Frost Titan | titan | 860 | 861 | 874 | 900 | 939 | 978 | 1.137 | x1.05 | met | ok |
| Tide Titan | titan | 960 | 952 | 972 | 1024 | 1077 | 1109 | 1.155 | x1.05 | met | ok |
| Storm Titan | titan | 820 | 822 | 920 | 972 | 1011 | 1050 | 1.280 | x1.00 | met | ok |
| Magma Titan | titan | 1840 | 1836 | 1875 | 1927 | 2005 | 2109 | 1.146 | x1.00 | met | ok |
| Sentinel Construct | titan | 740 | 744 | 830 | 953 | 985 | 1010 | 1.365 | x1.00 | met | ok |
| Ender Colossus | titan | 3460 | 3457 | 3807 | 4159 | 4557 | 4923 | 1.423 | x1.00 | met | ok |
| Astral Seraph | imperial | 2800 | 2798 | 3461 | 3851 | 3890 | 3929 | 1.403 | x1.00 | met | ok |
| Nebula Leviathan | imperial | 2820 | 2811 | 3266 | 3643 | 3682 | 3708 | 1.315 | x1.00 | met | ok |
| Sun Herald | imperial | 4800 | 4800 | 5606 | 6295 | 6347 | 6425 | 1.339 | x1.00 | met | ok |
| Void Sovereign | stellar | 9200 | 9207 | 10299 | 11209 | 11269 | 12008 | 1.305 | x1.00 | met | ok |
| First Ascendant | stellar | 12040 | 11893 | 13740 | 15012 | 15724 | 17346 | 1.441 | x1.00 | met | ok |

The stretch (a tier's median over the target, divided by its health factor; `STRETCH` allows at most 1.15):

| Boss | II (x1.2) | III (x1.4) | IV (x1.6) | V (x1.8) |
|---|---|---|---|---|
| Frost Titan | 0.847 | 0.748 | 0.682 | 0.632 |
| Tide Titan | 0.844 | 0.762 | 0.701 | 0.642 |
| Storm Titan | 0.935 | 0.847 | 0.771 | 0.711 |
| Magma Titan | 0.849 | 0.748 | 0.681 | 0.637 |
| Sentinel Construct | 0.935 | 0.920 | 0.832 | 0.758 |
| Ender Colossus | 0.917 | 0.859 | 0.823 | 0.790 |
| Astral Seraph | 1.030 | 0.982 | 0.868 | 0.780 |
| Nebula Leviathan | 0.965 | 0.923 | 0.816 | 0.730 |
| Sun Herald | 0.973 | 0.937 | 0.826 | 0.744 |
| Void Sovereign | 0.933 | 0.870 | 0.766 | 0.725 |
| First Ascendant | 0.951 | 0.891 | 0.816 | 0.800 |

- **All 55 passed.** Every tier V fight meets the goal and the floor: from x1.137 (the Frost Titan) to x1.441 (the First
  Ascendant). The largest stretch is the Seraph's at tier II, 1.030: B2a's tier II value, unchanged, since nothing C1
  changed at stages II and III reaches the bench's fights. B2a's largest, the Seraph's tier V 1.117 with stage III gear ("Closing runs"), is 0.780 with
  stage V gear.
- **Watch item, the First Ascendant's tier V:** x1.441, 4.1 % of headroom: its fight may grow 4.1 % before it misses the
  goal, which it is 3.9 % under (x1.459 against this run's own tier I, 11893: 2.8 % of headroom). It is the median of only 5 fights (16811 to 17626; the longest is x1.464), its tier IV had one fight
  7 % over that tier's median (16850 against 15724), and with stellar at the spec's +3 / +4 it sat at x1.494 (run 1)
  and x1.492 (round 1). Next come the Ender Colossus, x1.423 (5.4 % of headroom, 5.1 % under the goal), and the Astral Seraph, x1.403 (6.9 %, 6.5 % under), both
  medians of 49 fights. The largest move seen at fixed values was 1.9 % (the Storm Titan, run 1 → round 1). A change
  that reorders the bench (C2's perks and sockets, new bench tests) should look at these three rows first.
- **The titan rows gain only the stage bonus and the better blade, less a little health.** The gear score counts every
  item at stage I, but a titan sword is a better weapon than the netherite reference: offense (9 + 2.5) x 1.6 = 18.4
  against the Frost and Tide Titans' rows' 16.8 (x1.095). From tier II, Standard's gear scaling (strength 0.5) therefore
  gives these two titans x1.048 health (`GearScaling.health`, the `gearH=1.05` above). `BenchCompat.prepare` rescales at
  once, and the ratchet keeps the higher ratio. The Storm and Magma rows already hold a titan sword and stay at x1.00.
  The Titan armour scores higher than the netherite too. That raises only the titans' damage (`gearD` x1.32 to x1.48 at
  tier V), which no fight length reads.
- **Armour and the stage ward move no row** (the coordinator's amendment). Vanilla caps armour at 30 and toughness at
  20, and every full set reaches them by stage III, so the armour numbers were not tuned. The stage ward (R8) only cuts
  what the player takes.
- **The abilities on the bench's rows.**
  - No row presses a key, sprints or stands near a second player, so Primal Force, Imperial Command, the Supernova, the
    Crown and Titan Stride never act. Titan Stride's touches would skip bosses anyway (R12).
  - The First Ascendant's row wears the Ascendant set, so at tier V its Four Seals absorb some of his hits. That matters
    neither for the fight's length nor for the bench's player: the bench makes its attackers whole every tick (health,
    absorption, no effects), so they never die.
  - The Void Sovereign's row wears the full Stellar set at set stage V, so its Daylight Stars may strike the Sovereign
    when he hurts the wearer (8 damage, every 4 s at most, under the open sky). This run does not separate their share.
  - Nobody wears the Void set, so the Void Shroud never acts.

**The tuning** (decision D.2 as extended by R1). Only the weapons' stage IV and V damage moved, per weapon family. In
each round a family with a row over x1.5 and none under x1.0 went up by 1 at stage V, and IV followed V:
IV = 2 + ⌈(V − 2) / 2⌉. The V/I of every row at each set of values (IV / V per family: titan, imperial, stellar, void,
ascendant):

| Boss | Run 1: 3/4 everywhere | Round 1: imperial 4/5 | Round 2: imperial 4/6, stellar 4/5 | Final run (round 2's values) |
|---|---|---|---|---|
| Frost Titan | 1.137 | 1.137 | 1.137 | 1.137 |
| Tide Titan | 1.155 | 1.155 | 1.155 | 1.155 |
| Storm Titan | 1.305 | 1.280 | 1.280 | 1.280 |
| Magma Titan | 1.146 | 1.146 | 1.139 | 1.146 |
| Sentinel Construct | 1.365 | 1.365 | 1.365 | 1.365 |
| Ender Colossus | 1.423 | 1.423 | 1.423 | 1.423 |
| Astral Seraph | **1.612** | **1.501** | 1.403 | 1.403 |
| Nebula Leviathan | **1.532** | 1.416 | 1.315 | 1.315 |
| Sun Herald | **1.506** | 1.420 | 1.339 | 1.339 |
| Void Sovereign | 1.376 | 1.377 | 1.305 | 1.305 |
| First Ascendant | 1.494 | 1.492 | 1.441 | 1.441 |
| Lowest, highest | 1.137, 1.612 | 1.137, 1.501 | 1.137, 1.441 | 1.137, 1.441 |

- **Run 1** (52 of 55 passed): the three imperial rows missed the goal, and nothing was under the floor.
  - The titan and stellar rows were inside the window, so they kept their values.
  - Imperial went to +4 / +5.
- **Round 1:** the Seraph still missed, by 2 ticks (4202 against 4200).
  - Imperial went to +6 at stage V (IV stays +4).
  - That would have broken the order: an imperial sword would deal 10 + 6 = 16 at stage V, a stellar sword 11 + 4 = 15.
    So the stellar family went up too, to +4 / +5. Its two rows stay well over the floor (x1.305 and x1.441).
- **Round 2:** all 22 passed. The final run confirmed it at the same values.
- **The rows that moved without a change of their own** are the bench's noise between runs (D.3):
  - the Storm Titan, 1070 → 1050 between run 1 and round 1;
  - the Magma Titan, 2109 → 2096 → 2109.
- **The first estimate** (linear damage a second over B2a's stage III ratios) put the Seraph at x1.77 with +4 and x1.51
  with +7. The runs gave x1.612 and needed only +6 (x1.403). A shorter fight meets fewer of the Seraph's choirs, which
  linear damage a second leaves out: its tier V fights healed a mean of 0.150 of its max health, against 0.231 with
  B2a's stage III gear ("Tier bench", "After the Task 21 fix").

**The final `StageValues.WEAPON_DAMAGE`**, stages I to V:

| Family | Damage by stage | Sword at stage V | Battleaxe at stage V |
|---|---|---|---|
| Titan | +0 / +1 / +2 / +3 / +4 (the spec's) | 9 + 4 = 13 | 11 + 4 = 15 |
| Imperial | +0 / +1 / +2 / +4 / +6 | 10 + 6 = 16 | 12 + 6 = 18 |
| Stellar | +0 / +1 / +2 / +4 / +5 | 11 + 5 = 16 | 13 + 5 = 18 |
| Void | +0 / +1 / +2 / +4 / +5 (R21, after the bench) | 12 + 5 = 17 | 14 + 5 = 19 |
| Ascendant | +0 / +1 / +2 / +3 / +4 (the spec's) | 14 + 4 = 18 | 16 + 4 = 20 |

- **The void family after the bench** (the coordinator's decision R21, from the Task 20 review): the bench left void at
  the spec's +3 / +4, so imperial, stellar and void tied at stage V (swords 16, battleaxes 18) and stellar and void at
  stage IV (15). Void went to +4 / +5, so the Void set's weapons climb above Imperial's and Stellar's at stage V (a
  sword 17, a battleaxe 19; at stage IV 16 and 18) and stay under the Ascendant's (18, 20). No bench row fights with a
  Void weapon (`BossReference.ROWS` and the titan rows' Titan gear), so no bench number moves and the bench was not run
  again.
- **The bounds hold:** III's +2 < IV < V ≤ +8 in every family, and at stage V each family's sword and battleaxe deal at
  least the earlier family's (13 ≤ 16 ≤ 16 ≤ 17 ≤ 18, and 15 ≤ 18 ≤ 18 ≤ 19 ≤ 20).
  `StageFiveTests.weaponValuesAtStagesFourAndFive` pins the table and checks every bound.
- **The Codex** gives one row per family, since the families now differ (`weapons.evolution.gains`, EN and DE).
- The multitool's mining speed, the weapon abilities' IV and V entries and the armour's stage numbers are the spec's,
  untuned.

**The tier V survey:** all 11 passed. Every boss's largest hit is exactly its cap, and none passes it:
- 63.08 for the Frost, Tide and Storm Titans, 66.59 for the Magma Titan;
- 78.70 for the Sentinel Construct and the Ender Colossus;
- 91.76 for the Seraph, the Leviathan and the Herald;
- 99.31 for the Void Sovereign, 107.41 for the First Ascendant.

The adds that hit stay well under the caps: the Seraph's wardens 45.00, the Leviathan's starlings 37.50, the Void
Sovereign's wraiths and the First Ascendant's 60.00. The gear's stage changes no boss's hit before armour.

**The B1 bench, once** (D.3): all 66 passed, B1's pins among them (each Standard solo median within 10 % of its target
and ±20 % of 1.1.0, the 4-player band). Stage I gear has no C1 change but the First Ascendant row's +4 health (amendment
5), which moves no fight's length.

The Standard medians against the last B1 table: B2a's closing bench ("Closing runs") for the ten, and the First
Ascendant's "After the Task 25 fix".

| Boss | Solo, last table → now | Difference | 4 players, last table → now | Difference |
|---|---|---|---|---|
| Frost Titan | 861 → 861 | 0 | 1063 → 1063 | 0 |
| Tide Titan | 952 → 952 | 0 | 1183 → 1183 | 0 |
| Storm Titan | 822 → 822 | 0 | 1043 → 1043 | 0 (B3b's run: 1033) |
| Magma Titan | 1706 → 1836 | +130 (+7.6 %) | 2203 → 2203 | 0 |
| Sentinel Construct | 744 → 744 | 0 | 897 → 907 | +10 (+1.1 %) |
| Ender Colossus | 3457 → 3457 | 0 | 4653 → 4663 | +10 (+0.2 %) |
| Astral Seraph | 2798 → 2798 | 0 | 3953 → 3953 | 0 |
| Nebula Leviathan | 2811 → 2811 | 0 | 4053 → 4053 | 0 |
| Sun Herald | 4787 → 4787 | 0 | 6503 → 6503 | 0 |
| Void Sovereign | 9207 → 9207 | 0 | 11333 → 11333 | 0 (B3b's run: 11343) |
| First Ascendant | 11893 → 11904 | +11 (+0.1 %) | 18511 → 18511 | 0 |

- **The Magma Titan's solo** is its other known cluster, 1836. The balance pass measured 1706 in run 1 and 1836 in runs
  2 and 3, and its target came from 1836. It is now −0.2 % off its target of 1840, against −7.3 % before. This task's
  own tier runs met 1836 too.
  - **The order differed.** The last table's runs were full `^bench_` runs (B2a's closing bench, 120 tests; B3b Task
    25, 132), this one `^bench_fight_` (66 tests), so the Magma Titan's solo test had other predecessors: the order
    effect BALANCE knows ("Repeatability", *Order dependence*; "Closing runs", *What the order moved*).
  - **The evidence.** All five of this task's runs that fought it (run 1, both rounds, the final run and this one,
    under three filters: 55, 22 and 66 tests) gave the same five fights, 1823 / 1706 / 1836 / 1836 / 1849: median
    1836, range 1706–1849, exactly the table of "Fight bench after the balance pass" (1836, 1706–1849).
  - **Nothing in C1 reaches that fight.** Its row wears netherite with one Titan chestplate (storm), a tide titan sword
    and a netherite axe, all at stage I: one Titan piece is no pair (and the Titan 2-piece is no attribute), the stage
    ward starts at stage IV, the set abilities need a full set at set stage IV, and C1's boss and minion changes
    concern only a player's allies and decoys, which the bench never makes.
  - A full `^bench_` run (the closing's, if it runs one) is the cross-check: it should land on 1706 again.
- **The other moves** are within their fights' known spread, of the size the order of a run moves:
  - the Sentinel Construct's and the Ender Colossus's 4-player fights, +10 ticks each;
  - the First Ascendant's solo, +11.
  - The Storm Titan's and the Void Sovereign's 4-player medians are B2a's again, as they have moved before.
- **No pin flipped.**

### Decisions taken where the spec was silent (continued)

5. **The numerals** live in `evolution/Numerals`; `AscensionTier.roman` delegates (decision C.2: one helper).
6. **The Ender Strike's cooldown floor (60 ticks) and the Void pierce's cap (0.5)** are named constants (`WeaponAbilities.ENDER_COOLDOWN_FLOOR`, `VOID_PIERCE_CAP`), pinned with every row at every stage (`StageFiveTests.weaponRowsRiseWithTheirFloors`).
7. **JEI cycles every multi-item slot** (`StationRecipe.Example.choices`): the listed bosses' splitters, and the titan multitool's any core, which showed one core before. Every choice is checked to be its recipe's (`JeiDataTests`).
8. **The tooltip names every choice** of a slot, joined by " / " (both Imperial bosses' splitters; any core).
9. **The station's next cost** is dimmed ghosts of the next stage's materials in its empty slots, each with its tooltip, a slot's choices taking turns each second, only for a piece whose next step is that station's (`EvolutionCosts.ghosts`).
10. **The splitter and the Trial Star got a tooltip line, the Spark a JEI page**; the armour and weapon pages count five stages (`AscendantTextTests`' list grew to 66).
11. **The Titan 2-piece is the worn elements' whole level I**, the frost slow on attackers and the freeze immunity included, water breathing with faster swimming too (the coordinator's answer Q1; none of it is an attribute, so the gear score stays), idle while the full Titan set is worn.
12. **The Titan abilities' touches**: frost Slowness II (3 s Stride, 4 s Primal Force), tide a horizontal push of 0.6 or 1.2 (never a boss), storm +1 or +3 on the same magic hit (no lightning damage: two hurts in one tick would meet the target's invulnerable ticks), magma 3 or 5 s of fire. A boss takes Titan Stride's 2 damage and no touch, Primal Force's frost and fire but no push (R12).
13. **The Afterimage's look** is a pulsing violet pillar of light in nebula dust over a lavender ring on the ground (`PlayerFx`; made readable by day after the showcase's first look, `f9b5dd65`, `c495e8c6`). The image takes no damage (not even `/kill`: only its life or its owner ends it), cannot be picked, and no boss picks it of its own accord (`attackable` false: the Wither). A boss's minions take it as their target too (`BossMinion.setTarget` and `canAttack` accept a player's decoy, `AbilityTargets.decoy`; the coordinator's answer Q2); bosses never do. One image every 5 s at most (R14).
14. **The allied sentinel**: 1.2 blocks, 30 health, 4 attack damage, 4 armour, speed 0.3, 20 s counted in game time; it refuses every player's damage (but what bypasses invulnerability), so no ability, sweep or arrow of anyone's hurts it, and it never targets a player or a player's ally.
15. **The Supernova's blindness** is Blindness for 3 s, the target dropped (a brain mob's attack target too, `AbilityTargets.dropTarget`), and no new target taken until it ends (`LivingChangeTargetEvent` cancelled; a herd's brain writes, which no event sees, erased before each of the mob's ticks): vanilla's Blindness alone does little to a mob.
16. **The Void Rift** pulls non-boss monsters within 5 blocks of its spot, 0.15 a tick and at most 0.27 a tick across (its pull and about a zombie's walk), run by its owner's set tick and only from the open rift nearest them (several players' rifts never add up). A monster on the ground is kept on it (`SafePush.keptOnGround`: a rift past an edge, over a hole or lava draws it to the edge and no farther); one in the air or swimming is left alone, but for one that never falls (a vex, a phantom, a ghast: `SafePush.falls`), which is pulled in the air too. One rift a player, one every 5 s at most (R15). Its rim is twelve short magenta beams 5 blocks out (`RIM_BEAMS`): by a world border it keeps only the beams with both ends inside it, since `PlayerFx` leaves out every part past the border (R23; Task 21's review found the rim's beams thrown at the Fx guard, `BossFx.prepare`).
17. **The Four Seals' look** is a synced 4-bit attachment (`celestialascent:four_seals`, synced only to connections with NeoForge's attachment channel) and a player render layer drawing each ready seal as its realm's lit Zenith lamp; a spent seal flashes (the coordinator's answer Q6). The attachment exists only while seals are ready (removed at 0 and when the set comes off; the coordinator's decision R4), and before a change of dimension for a player without the channel (`AscendantAbilities.beforeTravel`): NeoForge's initial sync (login, respawn, a change of dimension) sends every synced attachment a player holds without asking the predicate, and a connection without the channel throws on it.
18. **The Crown** raises any damage another player deals within 8 blocks of a worn Ascendant set at set stage IV or more by 10 %, once however many wear it, never the wearer's own, never on a player, never damage that bypasses invulnerability, never a fake player's hit (NeoForge's `FakePlayer`: a machine's or a block's, which would otherwise take +10 % beside a wearer; Task 21's review); on a mod boss inside `bossHit` (under the cap). A boosted hit sends a small gold spark on its target's head: a crown of five short points of gold light round a gold core, each a tube of light, rising over its first ticks, 12 ticks in all (`AscendantAbilities.SPARK_POINTS`, `SPARK_COLOR` 0xFFB52E). A light tube lays a band of its colour under its glow by day, so the gold holds against a bright sky, where the first look's rim of light turned white (Task 21's review) and a beam does too (`fx_gallery_daylight_day` shows the Seraph's gold beam white and its gold streak, a tube, gold). `PlayerFx`, under the wearer: the wearer and whoever sees the wearer get it; never under the target, whose own effects, a boss's, the client keys by that entity. At most once a second per ally (the coordinator's answer Q4).
19. **The stage V glow** is the existing `AutoGlowingGeoLayer` and `_glowmask`: stage V parts with glowing texels; its trims are thin 1-texel lines in the set's own glow colour (R18); no Java.
20. **The band always starts below the old atlas**, whose height doubles, even where free rows were left in it: the old image is then the new one's top region, pixel for pixel.
21. **`StageBones` reads a bone's stage from `Stages.boneStage`**; stages IV and V show at once (no grow-in: only bosses grow parts in, and no boss has them).
22. **The previews**: a set's stage sheet has five columns once it has stage IV/V bones; the titan's stage III variant sheet hides them; the other sheets show every bone, stage V.
23. **The weapons' IV and V sprites** (16 by 16): IV a second glowing edge, guard gems, glowing tips, one more sparkle, stronger tier ornaments; V a bright tip and a soft glow ring hugging the silhouette (`Roles.halo`, now with the diagonals: a light, translucent tint of the tier's aura colour), on titan blades white in the tinted layer, so it takes the element's colour.
24. **Each piece names its set's 2-piece bonus** in its tooltip (`tooltip.celestialascent.set2.<set>`).
25. **The ability classes are event subscribers** for their own listeners (static), so the instances `AscendantAbilities` embeds stay plain objects.
26. **The bench's titan rows' armour** wears the same neutral element as their weapons.

### The coordinator's answers and decisions after the plan's review

- **Q1** the Titan 2-piece is the whole level I (decision 11). **Q2** a boss's minions take the Afterimage (decision 13). **Q3** the recast follows the spec, stages II and III too ("Changed for existing gear" above). **Q4** the Crown's gold spark (decision 18). **Q5** the tide, storm and magma rows continue their step (decision 2). **Q6** the Four Seals' synced attachment and render layer (decision 17).
- **R1** the stage IV/V weapon damage may differ per weapon family (titan, imperial, stellar, void, ascendant), each family rising (III < IV < V, V at most +8) and a later family's sword (battleaxe) at stage V never below an earlier one's; the multitool's mining speed is not tuned. `StageValues.weaponDamage(family, stage)`; the tier bench (above) searched the values: imperial +4 / +6, stellar +4 / +5, the others the spec's +3 / +4, until R21 raised void to +4 / +5.
- **R2** the Stellar 2-piece is idle under the full Stellar set, as the Titan 2-piece is: the full set's glide and its sneak-to-drop win.
- **R3** the Void Shroud's cooldown lives under `Player.PERSISTED_NBT_TAG` ("PlayerPersisted"): a logout, a restart and a death all keep it.
- **R4** `celestialascent:four_seals` exists only while seals are ready (decision 17).
- **R5** every armour art task ran its proofs and the full suite before the coordinator's look.
- **R6** no mutation step restores a file with `git checkout --`: it copies the file aside and back, or patches and reverses in memory.
- **R7** a fresh survival test player refuses every hit for its first 60 ticks: every new test that hurts a player first calls `Bosses2Tests.hurtable(p)` (the player's light tick, 61 times).
- **Four Seals and knockback** (decision C.9's pin): a hit a seal takes whole runs vanilla's hurt on and so knocks back; in play the full Ascendant set's own knockback resistance (0.5 a piece, capped at 1) takes that knockback (`fourSealsAbsorbHits` pins both).
- **The G key** (`key.celestialascent.toggle`) is named the second armour ability ("Second Armor Ability", "Zweite Rüstungsfähigkeit"): at set stage V it fires Primal Force and Imperial Command.
- **The Ender Strike's tooltip** shows its cooldown with decimals (stage V: 4.25 s, the integer division showed 4 s).

### The coordinator's decisions during execution (R8–R21)

From the task reviews; the decisions file's "During execution" holds them too.

- **R8, the stage ward** (Task 3's review): vanilla caps armour at 30, toughness at 20 and knockback resistance at 1, and every full set reaches the caps by stage III (Stellar, Void and Ascendant at stage I already), so spec §1.3's IV/V armour values give a full set nothing. They stay (they count below the caps, in mixed sets), and stages IV and V also give a ward with no cap: 2 % (IV) and 4 % (V) less incoming damage per worn piece, summed (a full set: 8 % and 16 %). `evolution/StageWard`, on `LivingIncomingDamageEvent` at NORMAL (after the one-shot cap at HIGH), players only; it skips damage that bypasses invulnerability (the void, `/kill`) and the fixed costs that bypass effects (the Zenith fall rescue's and the Void realm's fifth of the max health, starving). No attribute, so out of the gear score. Each piece's tooltip gives its own share (a stage V piece: "Stage ward: 4% less damage taken" / "Stufenschutz: 4 % weniger erlittener Schaden"); its test, `StageFiveTests.stageWardShrinksDamageTaken`, is the one beyond the plan (1966, not 1965). On the bench the armour lever is inert (the caps) and the ward only cuts what the player takes, so it moves no fight's length.
- **R9** (Task 3's review): the station warns when the recipe in its slots would take a piece above stage I back to stage I (an upgrade into the next set starts the evolution over; `EvolutionCosts.resetsStage`): "Upgrading resets it to stage I" / "Das Aufwerten setzt es auf Stufe I zurück". The reset was silent before.
- **R10** (Task 5's review): health survives a relog and leaving the End ("Changed for existing gear").
- **R11** (Task 6's review): vanilla's and other mods' bosses count for the abilities' limits. A boss there is every `CelestialBoss` and every entity in `celestialascent:bosses` (the Wither, the Ender Dragon) or in `Tags.EntityTypes.BOSSES` (`AbilityTargets.boss`): never fooled, pulled, blinded or pushed, since each would take a fight's moves out of its hands. The 8 % cap stays `CelestialBoss`'s own.
- **R12** (Task 7's review): Titan Stride's element touches skip bosses, which take its 2 damage only: a stride can come every second and would keep a boss slowed or burning. Primal Force keeps its frost and fire on bosses, never its push. Every tide push is horizontal (made safe by `SafePush`).
- **R13** (Task 7's review): per-player game-time stamps (`armor/PlayerStamps`) are cleared at logout and ignored when they come from a later clock: every set ability's cooldown and the Void dash's invulnerability ("Changed for existing gear"). What must outlive a logout (the Shroud's cooldown) lives in the persisted data.
- **R14** (Task 8's review): one Afterimage every 5 s at most (`ImperialAbilities.IMAGE_GAP`, 100 ticks): the image lasts 3 s and the blink recasts in 51 ticks at set stage IV and 41 at V, so without the gap a wearer could keep the monsters near, a boss's minions too, on an image for good. The blink itself works as ever.
- **R15** (Task 10's review): one Void Rift every 5 s at most (`VoidAbilities.RIFT_GAP`, 100 ticks): the rift lasts 2 s and the dash recasts in 41 ticks at set stage IV and 33 at V, so a rift could otherwise stay open all the time.
- **R16** (Task 10's review): the Void Shroud's 3 s of intangibility let the fixed costs through, as the stage ward does (it gives way to damage that bypasses invulnerability or effects).
- **R17** (Task 11's review): a seal absorbs only a hit from another entity: an attacker, its projectile, or a boss's hazard (whose source entity is the boss), a boss's hit at most up to its one-shot cap. Fall, fire and lava, poison, wither, drowning, suffocation, cactus, the wearer's own damage and the fixed costs pass, and a hit vanilla's hurt cooldown or a raised shield would drop spends no seal.
- **R18** (Task 14's review): every set's stage V glow is a thin 1-texel line trim in the set's own glow colour, no thick flat bars: `mats.rim_line` (a line cube laid over a part, the successor to Task 14's `rim5`) for Imperial, Stellar, Void and Ascendant; the Titan set, approved before, draws the same 1-texel line on its lit parts' own faces (`mats.edge_glow`). Every stage IV/V part passes the coplanar check (`plane_scan.py`).
- **R19** (Task 16's review): the Void set's spinning shard ring passes through the crown's crystals on purpose: it is spectral, so the geometry is kept; the showcase shows it in game (`c1_armor_void_ring_*`).
- **R20** (Task 16's review): the shipped stage I–III leg and boot coplanar pairs stay as they are in C1, since the spec freezes stages I to III ("Notes for C2, D and E").
- **R21** (Task 20's review): the Void family's weapons +4 / +5 at stages IV / V, so they climb above Imperial's and Stellar's ("The void family after the bench", above).
- **R22** (Task 22's review): the Void dash's 12 invulnerable ticks let the fixed costs through, as R16 has the Shroud's do ("Changed for existing gear"). Every player defence now does, but the Ascendant set's immunity to starving (it is never hungry).
- **R23** (the pre-closing review): `PlayerFx.send` leaves out any part with a spot past the world border, and any line with an end past it (`BossFx.insideBorder`'s test, a debug line in development, nothing in production), for every player ability: the Crown's spark on a target past the border and Primal Force's fallback bolts threw in development, and an owner outside the border had its own spot's parts refused.

### The 2-piece bonuses against the bosses (as the spec has them)

- **Two Void pieces ignore Darkness** (spec §2.1: "immune to Darkness"), whoever brings it: the Void Sovereign's (his rend and his aura), his wraiths', the Nebula Leviathan's breath's and the Sun Herald's eclipse's. The fights keep their other effects.
- **The Titan 2-piece's frost slow reaches bosses** from mixed sets (spec §2.1: the worn elements at level I): a frost piece worn in a pair slows whoever hurts the wearer with Slowness II, a boss too, as the full Titan set's frost does.

### What C1 built

- `evolution/`: `Stages` (the components with their old ids `armor_stage` and `resonance`, `MAX_STAGE` 5, 600/1800/4000/8000, `boneStage`), `Resonance`, `EvolutionCosts` (a step per set and stage; stage IV at the set's station with two splitters of one listed boss, stage V at the Ascension Altar with a Spark of the First, a Trial Star and the set's material; `ghosts`, `resetsStage`), `StageValues`, `StageWard` (R8), `Numerals`; `ArmorStages` keeps the armour's own parts and one-line delegates (Tasks 2, 3).
- The weapon rows to stage V with their clamp, floor and cap; the blink and dash cooldowns recast (x0.8 a stage, with floors) (Task 3).
- The display: the numerals I–V, the station's next cost and its reset warning (R9), JEI's choices, the tooltip's choices, the stage ward's line, the materials' texts (Tasks 3, 4).
- Set bonuses 2.0: a 2-piece hook in `ArmorSets` (abilities and attribute bonuses, `set2_<set>_<name>`), the five 2-piece bonuses; the First Ascendant's reference row at 44 health (Task 5); the health kept over a relog and out of the End (R10), the set bonuses back after a respawn.
- `PlayerFx`, `AbilityTargets`, `PlayerAlly` (Task 6), `PlayerStamps` (R13); the ten abilities: Titan Stride and Primal Force (7), Afterimage and Imperial Command with `Afterimage`, `AlliedSentinel` and its renderer, the bosses' guard against a player's ally, a boss's minions taking the image (`BossMinion`, `AbilityTargets.decoy`) (8), Daylight Stars and the Supernova (9), the Void Rift and the Void Shroud (10), the Crown with its spark and the Four Seals (11).
- The art: the stage helpers in `armorlib`, `Model.pack_banded`, `mats.edge_glow` and `mats.rim_line`, `StageBones` and the stage sheets to stage V, the proof tools in `tools/art/` (12) and the coplanar check (`plane_scan.py`, the reviews of Tasks 13 to 16); each set's stage IV and V parts and glow (13 to 17); the weapons' IV/V sprites and models (18).
- The Codex (19), the tier bench's goal and floor at stage V with the titan rows on Titan gear (20), the showcase's `c1_*` steps (21), with the Afterimage's, the Void Rift's and the Crown spark's looks made readable by day; after Task 21's review the Crown spark is a crown of gold tubes, every `c1_*` frame can be shot alone (its setup in steps without a shot) and the Crown shot's second player is a mock player, as the GameTests make.

### Tests

| Class | Batch | Tests | Task |
|---|---|---|---|
| `EvolutionSplitTests` | default | 1 | 2 |
| `StageFiveTests` | `c1_stages` | 12 | 3 (11), Task 3's review (the stage ward, R8) |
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

54 new tests: the suite went from 1912 to 1966, the plan's 53 and the stage ward's (`StageFiveTests.stageWardShrinksDamageTaken`, R8).

- **Changed, of other parts:** `ArmorStageTests` (stage III goes on to IV), `BossReferenceTests` (44 health; three pieces keep the 2-piece +4), `GuideTests` (the Trial Star's use), `AscendantTextTests` (66 keys, and its "Evolution 2.0" exemption from the number checks dropped, as `FinaleCodexTests`'), `AscensionBenchTests` (its javadoc, the floor, the explicit goal and floor cases, the bench's shape), `BenchCompat` and `BenchGear` (the titan rows' gear, the 2-piece bonuses), `Bosses2Tests` (`hurtable`, R7), `TrialTestKit` (grid id 181), `JeiDataTests` (every JEI choice is its recipe's), `AstralSeraphTests` (below). The shared `BossMinion` changed (a player's decoy as a target), tested by `ImperialStageTests.aBossMinionTakesTheAfterimage`.
- **What the review fixes extended** (one test added, the ward; the rest are assertions and cases in existing tests):
  - `StageFiveTests`: the altar's two Void recipes (Task 2's review), the titan items' element, the recast in play and the stage ward's own test (Task 3's), the ward's fixed costs (Task 5's), stamps from a later clock (Task 7's), the void family's row (Task 20's, R21);
  - `StageDisplayTests`: the reset warning and the ghosts' rules (Task 3's), the titan pieces' and the titan multitool's ghosts and JEI choices (Task 4's);
  - `TwoPieceTests`: the bonuses after a respawn (Task 4's), the titan pair idle under the full set and the health over a relog (Task 5's), the health out of the End (Task 7's);
  - `PlayerFxTests`: an effect longer than 3 s and a boss as the owner refused, a fake player no receiver, a tracking player one (Task 6's), the parts past a shrunk world border left out (R23); `TitanStageTests`: Stride spares bosses its touches, the cap testable (Task 7's);
  - `ImperialStageTests`: a Wither never lured, the sentinel's safe catch-up, lives in game time, brain mobs lured, one image every 5 s (Task 8's), the sentinels' spots beside a boxed-in owner and a cleanup however the test ends (Task 10's), the image's three sends and their life (Task 21's);
  - `StellarStageTests`: a brain mob's target dropped, the blind leaving with the mob (Task 9's), the Supernova holding herds (Task 11's);
  - `VoidStageTests`: a safe pull, the gap between rifts, the Shroud letting fixed costs through, the cooldowns' edges (Task 10's), the rift's friction and cap, the nearest rift per owner (Task 12's), the rim's twelve beams and the look's life, the rim by a world border (Task 21's), a fall rescue's fifth paid within the Void and the Ascendant set's dash (R22, Task 22's);
  - `AscendantStageTests`: seals spending no hit vanilla would drop and letting fixed costs through, the Crown's and the seals' rules (Task 11's), vanilla's hurt window (Task 13's), the seals' record never stale (Task 15's) and kept in one rule (Task 17's), the Crown spark's shape and gold, no Crown for a fake player (Task 21's);
  - `ArmorLookTests`: `boneStage` 2 (Task 12's), the strict test per piece (Task 17's); `WeaponLookTests`: the ring (Task 17's), the models pinned per stage (Task 18's); `EvolutionCodexTests`: the rows pinned per paragraph (Task 19's);
  - `AscensionBenchTests`: the titans' neutral elements against `BossCounters.COUNTERS`, no other boss with one (its row keeps its own gear), Protection and the battleaxe's element and stage, the bench's shape (`TIERS` II to V, a fight per boss and tier and a survey) (Task 20's).
- **The Astral Seraph's `arenaChangesOffFallsBack`** failed once in Task 12's first suite run, right after the machine woke from sleep: a timing flake older than C1 (the stage change's scene counts the seraph's own ticks, its wells pulse on the level's). The fixes in Tasks 14 and 16 (from the reviews of Tasks 12 and 14) make it wait for each stage change's real end (and `hurtable`, a timeout of 460). It has passed every run since and is no longer a known flake.

### Notes for C2, D and E

- **C2 (perks, sockets, the station's tabs):** `evolution/perk/` and `evolution/socket/` sit beside `evolution/`; `Stages.asFirstStage` is the one copy the gear score takes, to be extended to drop `perks` and `sockets`. The station's ghosts (`EvolutionCosts.ghosts`) and its reset warning (`resetsStage`) belong to the Evolve tab. `StationRecipe.Example.choices` serves a Sockets category too. The 2-piece hook (`ArmorSets.pairAbility`, `pairBonus`) shows how a per-piece hook can tick; the perks' own dispatch is C2's (spec §6.1). A perk's cooldown belongs in a `PlayerStamps` (R13), its target rules in `AbilityTargets` (R11). When C2 re-measures the bench, the First Ascendant's tier V is the row to watch (4.1 % of headroom; the bench section's watch item).
- **D (3D arsenal):** the weapons' 2D sprites of stages I to V (and the titan blades' gem layers) are what it replaces; `ItemModelGen.weapons()` overrides stages 2 to `MAX_STAGE`. The weapon families' swords deal at stage V: titan 13, imperial 16, stellar 16, void 17, ascendant 18 (battleaxes 15, 18, 18, 19, 20); a reworked family keeps R1's bounds (`StageFiveTests.weaponValuesAtStagesFourAndFive`).
- **E (the port pass):** no new data component; one new synced attachment, the only new synced data of C1 (`celestialascent:four_seals`, NeoForge 21.1's `AttachmentType.Builder.sync` with a per-player predicate; held only while seals are ready and taken off before a change of dimension for a connection without the channel, because NeoForge's initial sync asks no predicate: a port with another sync must keep that rule or its own), and one server-only attachment on mobs (`celestialascent:supernova_blinded`, neither saved nor synced); two persisted-data keys under `PlayerPersisted`, which survives a death (`celestialascent:void_shroud`, `celestialascent.health_on_logout`); two new entity types (`afterimage`, `allied_sentinel`, MISC, never saved); `DataComponentIngredient`/`CompoundIngredient` for the splitters; the events C1 hooks, per loader version: new to the mod `LivingChangeTargetEvent`, `EntityTravelToDimensionEvent`, `PlayerEvent.Clone`, `EntityLeaveLevelEvent` (`PlayerFx.onLeave`), `EntityRenderersEvent.AddLayers` and `EntityTickEvent.Pre` (beside the Grounded effect's `.Post`), and in use before C1 `LivingFallEvent`, `PlayerRespawnEvent` and `LivingDamageEvent.Post`; the armour textures' heights doubled (titan and ascendant 512 by 512, the others 256 by 512); the stage V glow through each GeckoLib version's glowing layer; `AbilityKey` stays 0/1 (H/G).
- **E, the shipped leg and boot coplanar pairs** (R20): 18 face pairs of stage I–III cubes, across a leg and its boot, in all five sets; 6 of them exact (0 px apart: two each in Imperial, Stellar and Ascendant), the other 12 at 0.05 px, the coplanar check's threshold. They can z-fight when leggings and boots of the set are worn together. A sub-pixel export nudge (armorlib's `nudge`/`grow`, as the stage IV/V parts use) would fix them, but it changes the frozen stage I–III geo, so it waits for E. `plane_scan.py` reports only pairs with a stage IV/V cube, so the list is kept here (bone#cube as the scan numbers them; stages I–III are frozen, so the numbers hold):
  - Titan (4, at 0.05 px): `armorRightLeg#7`/`armorRightBoot#1` west; `armorLeftLeg#0`/`armorLeftBoot#0` west; `armorLeftLeg#7`/`armorLeftBoot#0` and `armorLeftLeg#7`/`armorLeftBoot#1` east.
  - Imperial (3): `armorRightLeg#6`/`armorRightBoot#4` and `armorLeftLeg#6`/`armorLeftBoot#4` up, exact; `armorLeftLeg#0`/`armorLeftBoot#0` west.
  - Stellar (7): `armorLeftLeg#0`/`armorLeftBoot#0` west; `armorRightBoot#4`/`stage2_kneeStarR#0` east and `armorLeftBoot#4`/`stage2_kneeStarL#0` west, exact; `stage2_kneeStarR#0`/`stage2_bootStarR#2` and `stage2_kneeStarL#0`/`stage2_bootStarL#2`, north and south each.
  - Void (1): `armorLeftLeg#0`/`armorLeftBoot#0` west.
  - Ascendant (3): `armorLeftLeg#0`/`armorLeftBoot#0` west; `armorRightBoot#5`/`stage2_kneeMedallionR#0` and `armorLeftBoot#5`/`stage2_kneeMedallionL#0` south, exact.

### Known limits

- The Afterimage is a pillar of violet light in nebula dust, not a copy of the player's model.
- A logout or a restart readies every set ability and every seal and closes a rift: their timers are the server's memory, cleared at logout (R13), so a player may relog mid-fight to refill four seals (outside a Trial, which a logout leaves). Only the Void Shroud's cooldown is kept, in the player's persisted data (R3: logout, restart and death keep it).
- The Trial's sweeps (arrival, pause, win) discard everything but players, items, XP orbs and the players' own things: allied sentinels and images go at a rush's pause.
- Daylight Stars uses the falling stars' existing look (`Fx.fall`), as stage III's stars do.
- The station shows the next cost only for a piece whose next step is that station's (a Titan piece at the Imperial Forge shows none).
- The stage III Imperial blink's shockwave still pushes bosses: behaviour from before C1, kept (the new abilities never push one).
- A Wither may target an allied sentinel: decision C.6's guard is `CelestialBoss`'s, and a vanilla boss picks any living thing. It never picks the Afterimage (`attackable` false).
- A lured piglin flips between the image and no target each tick (its brain keeps only the target its own rules pick), but never back to the player.
- The Void Shroud comes after the death's sound and its `ENTITY_DIE` game event (vanilla's hurt plays the sound, the event goes before NeoForge's death event): part of hooking the death. A Shroud sounds like a death, then the Enderman's call follows.
- The Crown also boosts hits on the First Ascendant's realm seals (a player's hit near a wearer, as on any target).
- With the dash at set stage V, its 12 invulnerable ticks every 33 give about 36 % uptime when it is pressed on cooldown.
- A rollback to preview13 or 1.1.0 puts stage IV and V stacks back to stage I when the save loads: their `armor_stage` of 4 or 5 is outside the old codec's range (1 to 3), and vanilla leaves out a component it cannot read and keeps the rest of the stack.
- Imperial keeps 3 leg/boot coplanar warnings of its stage V lit shin and cuisse lines, on faces without texels in the overlap (`plane_scan.py`): harmless, a face with nothing to draw there cannot flicker.
- The stage V rings' lights are shaded where they lie on the texture, not as they turn, so at each 4 s loop seam every light's shading jumps: barely visible (the lights are full bright and 1 to 3 px), and the same in every set.

### Runs

- **The full suite:** three times in a row, "All 1966 required tests passed" each time (1912 and the 54 new tests), in 8.8, 8.4 and 8.6 minutes (527, 502 and 517 s of wall time).
- **runData** left the tree clean.
- **Encodings:** every text file C1 changed (157 files, `git diff --name-only fb8621d0 HEAD`) decodes as strict UTF-8, with no byte order mark and no U+FFFD. No working copy mixes line endings, and no committed blob has a CR.
- **The art:** the byte proof, chained (`regen_all.sh`, its 16 generators each `exit 0`, then runData), left all 1366 hashed files identical; the stage proof OK for all five sets (28 checks), each against its pre-art base (titan `e1b91112`, imperial `ecc9c807`, stellar `242f5be5`, void `300d8710`, ascendant `84fe8330`); 150 plane face pairs and none one-sided, no coplanar stage IV/V pair (the 3 known Imperial leg/boot warnings); the armour validator and `build_all.validate()` clean.
- **The commits:** the plan commit `9c30627d` and 49 commits after it, this one included, every one by Bleron with the trailer (`t23/commits.txt`).
- **The preview jar:** `./gradlew jar -Pmod_version=2.0.0-preview14` built `build/libs/celestialascent-2.0.0-preview14.jar` (its `neoforge.mods.toml` says version 2.0.0-preview14), copied to `C:\modwork\ca_feature\preview\` with its notes for the user (`celestialascent-2.0.0-preview14-notes.md`: stages IV and V, the stage ward, the new abilities, and that a rollback to preview13 or 1.1.0 drops stage IV and V items); `gradle.properties` unchanged.

## C2: Builds (Evolution 2.0, part two)

Plan: `docs/superpowers/plans/2026-12-24-evolution-c2-builds.md` (its appendix A is the API sheet). Decisions: `docs/superpowers/plans/2026-12-24-evolution-c2-decisions.md`. Spec: `docs/superpowers/specs/2026-12-20-evolution-2-design.md` (§3, §4, §5; §6.2–6.4 and §6.6 for C2).

### Anchors at the start of C2

Base commit: `44ba2ecc` (C1 closed, preview14). Full suite: 1966 tests. The table names each place by its class and method, with what C2 did there; a file without another root is under `src/main/java/com/celestialascent/`.

| Symbol | File | What C2 did there |
|---|---|---|
| Stages.asFirstStage | `evolution/Stages.java` | a copy at stage I also loses its perks and sockets, so the gear score reads neither |
| Stages.modifierId, isStageModifier | `evolution/Stages.java` | unchanged; a build modifier's id starts with the same `stage_` prefix (`Build.modifierId`, `Build.playerModifierId`) |
| GearScore.Equipped.itemOnly | `boss/difficulty/GearScore.java` | unchanged; by that prefix it drops the build's modifiers as well |
| CelestialAscent (constructor) | `CelestialAscent.java` | loads the two components (`Perks.PERKS`, `Sockets.SOCKETS`) and fills the registry (`Parts.init`) |
| Empire.upgrade | `empire/Empire.java` | clears the perks and the sockets of the upgraded piece |
| Weapons.upgrade | `weapons/Weapons.java` | unchanged; it goes through `Empire.upgrade` |
| Weapons.station | `weapons/Weapons.java` | unchanged; the station where a set's pieces are edited (`StationEdits.home`) |
| StationBlockEntity.data | `core/station/StationBlockEntity.java` | a fourth value, why the matched recipe waits (`waitReason`) |
| StationBlockEntity.serverTick | `core/station/StationBlockEntity.java` | a stage-up waits for its pick, an upgrade of a piece with a build for a confirm; the splitters go back at the finish |
| StationMenu.client, quickMoveStack | `core/station/StationMenu.java` | eight data values (`DATA_COUNT`), the tab, `clickMenuButton`; the materials' slots are open in the Evolve tab only |
| StationScreen.renderLabels | `client/StationScreen.java` | the tabs, the two overlays, the pick and confirm card, the refusal box (their places: `core/station/StationLayout`) |
| CelestialJeiPlugin.registerRecipes | `compat/jei/CelestialJeiPlugin.java` | the Sockets category, the perk pages, the screen's extra areas; the + button from the Evolve tab only |
| Coins.pay | `economy/Coins.java` | unchanged; `canPay`, `shortfall`, `charge` and `shortfallMessage` stand beside it |
| Coins.format | `economy/Coins.java` | groups the thousands by its reader's language |
| PylonBlock.useWithoutItem | `empire/PylonBlock.java` | asks for the coins before it takes anything |
| TrialAltarLayout.eachLine | `trial/TrialAltarLayout.java` | takes the language its amount is written for |
| PendingItems.add | `trial/PendingItems.java` | unchanged; a station's splitters are owed through it too |
| TrialFlow.deliverOwed | `trial/TrialFlow.java` | public, for `StationEdits` |
| AscensionItems.splitter, bossOf | `boss/ascension/AscensionItems.java` | unchanged; `Sockets.bossOf` reads a splitter's boss through it |
| BossReference.BOSSES | `boss/difficulty/BossReference.java` | unchanged; its order gives a boss's place in a removal's button id |
| CelestialBoss.accentColor | `boss/CelestialBoss.java` | unchanged; a power's stone has its boss's colour (`PowerId.color`) |
| CelestialBoss.hurt, finalDamage | `boss/CelestialBoss.java` | `finalDamage` applies the build's bonus first (`withBuild`, ruling B.29); the 8 % is a constant, `HIT_CAP`; `hurt` is unchanged |
| BossCounters.bossHit | `weapons/BossCounters.java` | unchanged: no build in it (B.29) |
| ArmorSets.syncBonuses, onTick | `armor/ArmorSets.java` | both sync the build's player modifiers (`Build.syncPlayer`), the tick before `restoreHealth` |
| ImperialAbilities (the shockwave's hit), VoidAbilities (the tear's hit) | `empire/ImperialAbilities.java`, `abyss/VoidAbilities.java` | wrapped in `Build.abilityHits`: a melee hit, never a swing's main target |
| WeaponAbilities.broke, drops | `weapons/WeaponAbilities.java` | the one listener that mines more than the broken block; `intoInventory` is public |
| SafePush.of | `boss/SafePush.java` | scales the push by the victim's build first (`factored`); `pull` is the same without it |
| BossKnockback.onKnockback, onExplosionKnockback | `boss/BossKnockback.java` | unchanged code; the first runs after the build's knockback hooks, the second takes the build's factor through `SafePush.of` |
| SkyBinding.bound | `ascendant/SkyBinding.java` | `BOUND_FOR_TESTS`, read in development only |
| Net | `core/Net.java` | protocol 9, the Double Jump payload |
| DamageTypeTagGen, DataGen | `datagen/DamageTypeTagGen.java`, `datagen/DataGen.java` | the side hit's damage type and its three tags |
| LangGen, LangGenDe | `datagen/LangGen.java`, `datagen/LangGenDe.java` | one call each into `BuildLang` (the perks' and powers' texts: `evolution/build/BuildTexts`); the line for owed items names a station |
| AscendantTextTests.KEYS | `test/AscendantTextTests.java` | 68 keys (66 before): the First Ascendant splitter's two powers |
| TrialTestKit (grid ids) | `test/TrialTestKit.java` | `K_C2_SKY_RUN` 182; the next free one is 183 |
| AscensionBenchTests.RATIO_FLOOR | `test/AscensionBenchTests.java` | unchanged; the build's fight has a floor of its own, `BUILD_FLOOR` |
| BenchCompat.prepare | `test/BenchCompat.java` | reads a `_build` preset (`buildPreset`, `buildGear`) |
| Showcase.C1_LONG | `client/Showcase.java` | unchanged; C2's frames are `c2Shots` and `c2Rest` |
| accesstransformer.cfg | `src/main/resources/META-INF/accesstransformer.cfg` | unchanged: C2 adds no line |
| neoforge.mods.toml | `src/main/templates/META-INF/neoforge.mods.toml` | the `[[mixins]]` entry |

### Changed for existing gear

What C2 changes for what existed before it (gear, coins, blocks, boss pushes, messages, the Codex):

- **Crafting repair of evolved gear** (the coordinator's answer Q7): the crafting grid no longer repairs a piece above stage I, or one with perks or sockets (each gear class's `isRepairable`, `BuildGuards.repairable`). Its vanilla recipe builds a new stack that keeps only curses: two evolved helmets came out as one stage I helmet without resonance or enchantments (stages II and III since 1.x, IV and V since C1). The anvil repairs as before. The grindstone no longer merges an evolved piece: one on top is vanilla's own refusal (`isRepairable`), one below is refused (it was consumed and repaired nothing); a piece alone is disenchanted as before. A socketed piece is refused wherever it would be consumed (the anvil's right slot, the grindstone's bottom slot). Since the bows and crossbows, the first gear that wears as made at a station, the grid and the grindstone also refuse an infused piece and one with resonance (two infused titan bows came out as one without an element), and the anvil's right slot refuses a bow or crossbow above stage I or with perks; a stage I one, an enchanted book and the set's material work there as before.
- **Coin amounts** (the coordinator's decision I.1): every amount groups its thousands by its reader's language, never by the machine's locale: a dot for German, a comma for every other language (a Swiss system showed 15'900, a French one 15 900). The client's screens and tooltips read the client's selected language; the server's messages (the pylon, the shop stall's rent and sales) the receiving player's. B3b's section recorded it as left for a later economy pass.
- **The pylon takes nothing it cannot be paid for** (decision I.3): it checked the carried coins and the bank together, then paid from one of them, so with 2,000 carried and 2,000 banked it took the plating and the purpur, failed to pay and was restored unpaid (since 1.x). It now asks first whether the carried coins or the bank alone cover the 3,000, names the shortfall when neither does (`message.celestialascent.coins_short`), and takes nothing.
- **A stage-up waits for its perk** (amendment B.1): a station no longer takes a piece to stage II, III, IV or V until the piece has a pick for that stage; its progress stays at 0 and the Evolve tab says so. The pick is free and may be changed until the stage is reached; it is made at the station that does the stage-up (stage V: the Ascension Altar). A station that was part-way through a stage-up when the world first opens with C2 starts it again once the pick is made. Upgrades into the next set, infusions and the Sky Altar's star core charge do not wait. The gate is in `StationBlockEntity.serverTick`, not in the recipes, so JEI's pages and the recipe tests are as they were.
- **An upgrade into the next set of a piece with a build waits for a confirm** (amendment B.3): a station no longer upgrades a piece with socketed splitters or a reached perk until a player presses "Confirm upgrade" in the Evolve tab; its progress stays at 0 meanwhile and nothing leaves the piece. The confirm holds for the base exactly as it was (any change clears it) and is kept in memory only: after a server restart the upgrade waits for a new confirm (P10). At the finish the splitters go to the player who confirmed (answer Q8: within 8 blocks into the inventory, else at the feet; anyone else owed them, an online player at once). A piece without a build upgrades as before. The pending-items line (`trial.celestialascent.delivered`) now names a station too.
- **Boss pushes on a Bulwark, Firm Stance or Roots wearer** (answers Q3, Q4; the coordinator's ruling B.17): `SafePush.of` scales a push's horizontal change by the victim's build (`Build.pushFactor`: Bulwark ×0.75, Firm Stance ×0.9, Roots ×0.5 while sneaking; the product, never below 0.5: Bulwark and Firm Stance ×0.675, any build with Roots sneaking ×0.5); the lift stays. A boss's explosion fires no knockback event, so its knockback is cut by the factor alone (`BossKnockback.onExplosionKnockback`). The First Ascendant's pushes on a flier (his Wing Gale and his last wave, aloft) are set without a safety check and take the factor through `SafePush.factored`. The Ender Colossus's ambush throw is aimed at ground it checked: for a wearer it checks the ground at the cut reach and is set through `SafePush.pull` (cut after the check, a throw across a gap came down in it; Task 12's review, I1); with no ground on the way at the cut reach it lets go, as it always did: where it holds the victim when there is ground under it, else at its feet. The three pulls call the new `SafePush.pull`, with no factor: the giant's grasp (`GiantMoves.graspPull`), the Void realm's grasp (`VoidRealm.pull`) and the Sovereign's chain (`VoidSovereign.yank`). A boss's knockback event is cut once, by the perks' knockback hooks; its safe velocity (`SafePush.knockback`) now goes through `pull`. A player without a build is pushed, pulled and knocked back exactly as before.
- **The multitool's 3x3 and a refused break** (decision E, "General"): `WeaponAbilities.broke` runs at LOW and does nothing for a cancelled break, so a centre the arena or a boss's fixed edit refuses (`TrialEvents.onBreak`, NORMAL) mines and resonates nothing around it. Before, in an order the listeners' registration decided, it could mine the ring around a refused centre (each ring block still checked by its own event) and resonate a refused ore. One nesting guard now serves every multi-block break (`weapons/MultiBreak`, the 3x3 and the multitool's perks): a block broken inside one starts none of its own.
- **What the 3x3 leaves standing** (ruling B.18, `MultiBreak.breakAll`): each block of the ring now meets the checks vanilla makes for the first one alone. A block the player may not touch (`mayInteract`: spawn protection, the world border) and one it makes no progress on (a protection mod's refusal through `PlayerEvent.BreakSpeed`) stay, as unbreakable blocks always did. The ring stops with one use of the tool left. That use belongs to the player's own block, so the tool no longer breaks inside its own 3x3 and the last block keeps its drop.
- **The multitool's ore glow** (`WeaponAbilities.broke`, `senseOres`, `unlight`): the ores are sensed after the extra blocks are mined, not before, so no ore of the 3x3 glows on in the air. An ore that goes takes its glow with it, whichever tool mined it, and the glows end with their server (`onServerStopped`: in single player the next world started with the last one's positions marked as lit).
- **A player's push on a monster in flight** (ruling B.20): the Tide Titan set's strike (`TitanAbilities`) throws one that flies (`SafePush.flies`) by the whole push. Before, the landing check of a push on foot held it back wherever it had no ground under it. A walking target is made safe as before.
- **The tooltip of gear from stage II up** (rulings B.23, B.26): it has two pages. The first shows the piece (its set's name, its stage and resonance on one line, its ward, its perks and its sockets); with Shift held the second shows the set's bonuses or the weapon's abilities, which used to follow the stage. Stage I gear reads as before. A boss's splitter names its two socket powers.
- **The Codex** (`GuidePageFlow`, `GuideScreen`, `core/Units`): in every chapter a list breaks over a page only between its entries, a number stays on one line with its %, s or ✦, and a chapter's name wider than the contents' column is drawn smaller instead of cut. The mod has a chapter more, "Perks & Sockets", right after Armor Evolution.
- **The network protocol** went from 8 to 9 with the Double Jump payload: client and server need the same preview.

### Decisions taken where the spec was silent

The coordinator's decisions file holds the amendments (its §B), the architecture and the answers Q1–Q10; 1 to 11 are the plan's (P1–P11 in its header), the rest were taken while it was built:

1. **American English names:** Armorbreaker and Fortune's Favor (the spec's working titles were British); the mod's English is American ("Armor Evolution").
2. **One ward sum:** every victim cut a perk or power gives as a share (Iron Will, Rock, Roots, Vigilance, the Sentinel and First Ascendant armour wards) is summed and applied once, at NORMAL: the hit times max(0, 1 − the sum). Like C1's stage ward it lets damage that bypasses invulnerability or effects through. Unbending's heavy-hit cut is separate, after armour (LivingDamageEvent.Pre).
3. **Lifesteal counts every melee hit** of the player (sweep victims too); a perk or power's on-hit effect only the main target of a real swing. It heals a share of the health the hit took, never of the overkill past a kill (the target's health when the hit reached it bounds it; review t06 M5). The Imperial blink's shockwave and the Void dash's tear are melee hits for the build too (a playerAttack the player deals): the percentage sum and lifesteal apply to their flat 6 and 5, as C1's boss multipliers of the held weapon already do; they are never a main target, so no on-hit part reacts to them (review t06 M8).
4. **Item-level modifiers are data:** the eight unconditional perk modifiers (Padding, Unbending's health, Light Foot, Spring, Sure Footing's movement efficiency, Flow, Quick Hands, Long Reach) and the Ender Colossus weapon reach are declared in the perk and power table and applied by the dispatch's item handler; every conditional one is a hook.
5. **Player-level modifiers touch four attributes only** (max health, movement speed, max absorption, gravity), under an id prefix of their own, so the sync never takes off an item's modifier (Padding's health sits on max health too); it updates a modifier only when its value changes, so no attribute update goes out every tick.
6. **Percentage speeds and attack speed multiply the total** (`ADD_MULTIPLIED_TOTAL`: +5 % is ×1.05), as vanilla's Speed effect and sprint do.
7. **Spring's jump strength is +0.163:** vanilla's 0.42 jumps 1.25 blocks, 0.583 jumps 2.25 (the ballistic of `LivingEntity.travel`: gravity 0.08, then ×0.98 a tick).
8. **All of C2's texts in one new datagen file** (`datagen/BuildLang.java`), called once from `LangGen` and `LangGenDe`. The names and texts of the perks and powers are in `evolution/build/BuildTexts`, each written once: `BuildLang` makes the lang keys of them, `GuideChapters` the Codex's lists (final review, M2).
9. **Every perk name fits 90 pixels** of the vanilla font in both languages, so the Perks tab draws two options a row.
10. **The upgrade confirm is transient:** the station keeps the confirming player and its fingerprint of the base in memory only; after a reload the upgrade waits for a new confirm, and nothing has left the piece.
11. **A machine's FakePlayer has no build** (LANE-GUIDE §3.17).
12. **Sure Footing's ground** (decision E, Sure Footing): a wearer's ground is at most as slippery as vanilla's plain ground (friction 0.6, `PerkValues.SURE_FOOTING_FRICTION`; ice is 0.98, blue ice 0.989): no sliding, and no grip beyond vanilla's on any other block. The table's other values the spec leaves open are the coordinator's (decisions E and F) or the plan's own above (Spring's jump strength, the names within 90 px). Multitool II A is named "Quick Hands" / "Flinke Hände", not "Efficiency", the vanilla enchantment's name in both languages, which a multitool's tooltip can show beside it.
13. **The build's pierce and its side hits** (decisions B.14, C.8): a build's pierce against a non-boss (Cleaver, the Sentinel weapon power) is one armour reduction, at most half the armour's (`Build.PIERCE_CAP` 0.5). The Void weapon keeps its own pierce, also at most 0.5; the two multiply as vanilla's reduction modifiers do, so a Void battleaxe with Cleaver and Sentinel sockets ignores at most 75 % of the armour (0.5 × 0.5 kept), the two caps' bound; today's perks and powers reach 62.5 % (Cleaver 10 % and three Sentinel sockets 15 % keep 0.75 of the reduction, times the Void weapon's 0.5 at stage V). Against a boss pierce is a percentage inside the +30 % instead. Side hits (Bleed, Star Blade, Quake, Whirlwind, Stomper, the Storm bolt) are flat damage of the player's, outside the +30 %: no percentage bonus or lifesteal applies to them, and on a mod boss each meets the 8 % cap. A side hit names the player as its cause and has no direct entity (review t06 M10): the kill, a boss's poise and loot share, the Resonance of the held weapon and the XP stay the player's, and in PvP a raised shield neither blocks it nor is disabled by it (the axe rule of a direct hit). A part never side-hits the target of the hit whose on-hit hook runs (a nested kill would post its death twice): `SideHits.hit` throws in development and defers it a tick in production.
14. **The station's buttons** (decisions D.1, D.6): one id table, `core.station.StationButtons` (tabs 0–2, the pending pick 10–11, the free choices 20–27, the re-choices 30–37, the inserts 40–42, the upgrade confirm 60, the removals 100–207: the number of filled sockets the screen saw, a socket frame among them and the boss expected in it, one of the ladder's 11 or, in a twelfth place, any boss off the ladder, 72 ids in use, so a removal pressed twice before the screen saw the first one's answer is refused, as the splitters behind it moved up and one fewer is filled; a socket holding a boss no longer on the ladder has its Remove like any other and gives that boss's splitter back, as an upgrade does), read by the screen, the menu and the tests. Each viewer's tab is its own menu's (two players at one station may look at different tabs); the server checks every press again: the menu still valid (defence in depth: vanilla drops a button press on a menu that is no longer valid before the menu sees it, so this refusal, `away`, never reaches a player), the tab the button belongs to, a piece of evolving gear, the station (the piece's set's or the Ascension Altar; a pick only at the station of the next stage), the stage, the cost. A refusal is a red line on the action bar naming its reason (`message.celestialascent.station.*`; a cost through `message.celestialascent.coins_short`). The station's condition gates recipes and stage-ups only (answer Q9).
15. **The First Ascendant's realm seals are capped as bosses for the build** (the coordinator's ruling on review t06 I1, `Build.capsAsBoss`): a build's percentage sum stops at +30 % on a seal and its lifesteal at 5 %, as on any boss (and on a player, decision 45). A seal is no boss to the abilities and stays one (it takes no effect, no push and no Celestial Bane), but it is a skill check of the Last Ascension's charge, sized in his reference gear's hits (`RealmSeal.SEAL_BASE`: three of 20 a seal at the hardest case, 58.5 health): an uncapped sword build (+45 % and more) would break each in two hits. Capped at +30 %, 20 × 1.3 = 26 still needs three, as C1 sized them.
16. **One confirmer at a time** (decision B.3): while a player's confirm stands, another player's is refused (`message.celestialascent.station.already_confirmed`), so the splitters never change hands by a second press; a dead player within 8 blocks is owed them like an absent one (PendingItems, handed over at the respawn), as a dead player's inventory would lose them. The confirm is bound to the base alone: a change of the materials keeps it, as only the base's build is at stake (its splitters and perks), and any change of the base clears it, so a confirm sent while another player swaps the base confirms the new one (only the player who swapped it can lose by that). Inserting takes one splitter from the stack carried on the cursor (the menu's carried stack); removing gives it to the inventory, or the feet when it is full (a creative player with a full inventory loses it, as vanilla's inventory does). A Remove press names its frame, the boss shown there and how many sockets the screen saw filled: a removal moves the later splitters up and leaves one fewer filled, so the same press sent twice is refused the second time (`message.celestialascent.station.socket_moved`), with one boss stacked in every socket too. That guards a press sent before the screen saw the first one's answer. A singleplayer or LAN world answers within a frame or two, before a double click's second press, which then names the splitter that moved up and is valid: so the screen sends no edit on the place of the one before within 500 ms of it (`StationLayout.mayEdit`, Windows' default double-click time; a frame's insert and its Remove are one place), while a press on another place waits only for the server's answer. Together a double click on Remove charges once at any latency (Task 9's review; the place and the 500 ms from Task 11's review).
17. **The station screen** (decisions D.1–D.4, D.9): the three tabs stand above the panel (56 px each). Perks and Sockets lay an overlay over the machine area and keep the base slot where it is: rows II and III above it, IV and V below it, two perks a row in small text (0,75 of the font), the re-choose button with its cost beside the slot; the three socket rows right of it (a frame with the boss's stone in its colour, its name, Remove with its cost). The Evolve tab's next-stage pick and the upgrade confirm sit on a card left of the panel, as the panel's note corner keeps C1's notes and has no room for more; on a screen narrower than the panel and the card together, the card lies over the panel's left edge, and a slot under it still takes its own click. A re-choice takes two clicks (the other perk, then the button), a free choice one; the costs show red when neither the carried coins nor the bank alone can pay (the screen reads the bank from the menu's synced data, as the client knows no bank; the server decides). An edit press waits for the server's answer (no second edit for the same piece within a second, until it changed or a refusal came), and a press on the place of the edit before it goes out 500 ms after that edit at the earliest (`StationLayout.mayEdit` and `EditPlace`: a socket frame, its insert and its Remove alike; a perk cell; a card cell; the re-choose button), so a double click sends one press at any latency and a double click on Remove pays once, while a quick press on another place (the next free stage, the next socket) goes out as soon as the answer came; the server refuses a removal pressed before the screen saw the first one's answer as well (Task 8). The Remove line answers only on a filled frame, so no Remove answers where none is drawn: an empty frame's second text line lies in its place and answers as its frame. A double click there with a splitter inserts it and never takes it out again because both presses are one place within 500 ms (the time floor), not because of that check. A carried splitter goes into the first empty socket (the sockets stay filled in order), which alone takes the click and lights up under it; a later empty socket says the one above fills first. A socket holding a boss off the ladder shows as "Unknown boss" with a grey stone and no power, and has its Remove like any other (the removals' twelfth place, Task 7's review). The sprites (tabs, frames, one greyscale gem tinted per boss) are a new `textures/gui/station_tabs.png` from `tools/art/gen_station_tabs.py`, in each station's palette; the five station GUIs and the JEI crop are byte-identical (the art proof, 17 generators). JEI keeps its overlays off the tabs and the card, and its + button works from the Evolve tab only. A refusal the server sends for a press goes to the action bar as before, but the action bar lies under the screen's dimming and the panel, so while a station screen is open the client shows it in a box of the screen's own instead (the coordinator's look ruling): the panel's width, below the panel, else above the tabs, else over the inventory, at most 4 lines (an amount's ✦ kept on its number's line by a no-break space: the font breaks at U+0020 only), a red frame, for 4 s with a fade; the narrator still reads it. It takes the station's refusals (one list, `StationEdits.REFUSALS`, which the fit test checks key by key) and the coin shortfall (`message.celestialascent.coins_short`), and nothing else: the line about the splitters given back after an upgrade stays in the chat. While it shows the box is solid to the mouse: no slot under it is hovered (no highlight, no tooltip, no click, no hotbar key), and a click on it dismisses it. JEI does not know the box: the screen gives JEI the tabs and the card as extra areas, which JEI hands to its grids beside the panel alone (the ingredient list, the bookmarks and their histories), and the box never reaches those grids, so it is not among them. Known limit: with JEI's non-default "centre search bar" option, JEI places its search field from the panel's rectangle alone, below the panel, and at some screen heights (1080p at the automatic GUI scale: 270 px) it covers the last lines of a box placed below the panel; a click there focuses JEI's field instead of dismissing the box (Task 11's review). A refusal less than a second old when the screen closes (the player stepped away, the station broke) goes to the action bar. Every text on the overlays ends 2 px off their frame. German terms: "Perk"/"Perks", "Sockel", the tabs "Entwickeln", "Perks", "Sockel".
18. **Hunter's Sight** (decisions E, B.12): each client tick marks the entity under the wearer's crosshair within 32 blocks when it is a living monster (an Enemy, never a player's ally or teammate). A block or any other entity in the way stops the look. It glows on the wearer's screen for 5 s from the last look, as vanilla's outline in its team colour (white without a team), through the mod's first client mixin (`Minecraft.shouldEntityAppearGlowing`). No flag changes on the server: other players see nothing, and a boss glows on the wearer's screen alone. A look at a part of a multipart monster (the Ender Dragon's) marks the monster, and another client level (a dimension, another server behind a proxy) forgets every mark.
19. **Clear Head**: half the duration, rounded, at least a tick; an endless effect stays endless; a refresh merges its halved duration (vanilla keeps the longer one). The caller's effect instance is never written (a stack of tipped arrows shares one): the effect is refused (`MobEffectEvent.Applicable`) and a halved copy is added in its place, so the caller's `addEffect` answers false, and `/effect give` says it could not apply the effect though the halved copy holds; `execute store success` (a command block's chain) reads 0 from it. What other mods see, for a wearer's Blindness or Nausea (Task 12's review, M7): `Applicable` fires twice, for the caller's instance and for the copy, so a listener's side effects there (a counter, a statistic, a trigger) run twice; a mod that shortens the effect in place in `Applicable` shortens both, so its cut is applied twice; a second mod that also refuses and adds a copy of its own would halve this one's copy and this one its copy, in turn, down to a tick (each guards only its own copy). This mod has no other listener there.
20. **Vigilance's "from behind"**: vanilla's shield rule turned round. The flat way from the projectile's source position to the wearer points where its head faces; a hit from the side, at a right angle, is not from behind.
21. **Presence of Mind's heavy hit**: the health the hit took (after armour and absorption, `LivingDamageEvent.Post`), more than 20 % of the max health. The fixed costs (`#minecraft:bypasses_effects`) and damage that bypasses invulnerability never count.
22. **Focus** counts the hits that land on a main target (one the hurt cooldown swallows is none). A main-target hit on another target starts it again, a sweep victim's hit counts nothing, and taking the helmet off forgets the count.
23. **Battle Lust and Bloodrush count every kill of the wearer** (any living thing `LivingDeathEvent` names it the killer of, a boss's minion mid-fight too). Battle Lust lasts 5 s from the last kill. Bloodrush counts the kills of the last 10 s, at most 3 (a fourth pushes out the oldest). A respawn forgets both (`BuildStamps`, `Build.onForget`).
24. **Second Skin**: a player-level +4 `MAX_ABSORPTION`. The barrier comes on the first tick with that room, then every 20 s. It raises the absorption to 4 and never lowers it (a golden apple's stays above).
25. **Unbending's heavy hit**: the hit after armour, enchantments and Resistance (`LivingDamageEvent.Pre`), more than 30 % of the max health (its own +4 counted). The cut is 15 % of it, before absorption; the fixed costs pass.
26. **Bulwark** cuts the strength of a boss's knockback event (`BossKnockback.byBoss`), once; a boss's push that is no knockback event is cut by `SafePush`'s victim factor (Task 12).
27. **Endurance** refunds a quarter of each tick's rise of the exhaustion level, vanilla's wrap at 4 included (`FoodData.tick` takes 4 off and a point of saturation or food, at most once a tick). A level below the last one, or a point of saturation or food fewer than the last tick's, is that wrap, so a rise of 4 or more in the wrap's own tick (a regeneration's heal adds up to 6 after the wrap's check) is read whole. The first tick worn only looks, and a respawn starts it again.
28. **Nimble** starts on a hit with an attacker (an entity behind it: a blow, a projectile, a boss's move); a fall, fire or drowning do not.
29. **Hunting Fever**: a living `CelestialBoss` (minor bosses and guards too) outside a scene, the wearer within its participant box (its bounding box grown by 64).
30. **Nimble's window** ends at a respawn (`BuildStamps`, cleared through `Build.onForget`).
31. **Charge, Rock and Roots** follow what the server sees: the sprint and the sneak key arrive one round trip after the client's.
32. **Double Jump**: the client sends its payload when the jump key is newly pressed in the air (read before the player's own tick, so a ground jump never counts). The server keeps the 3 s on its own clock and decides every jump; the client only rate-limits its packets to one per 5 client ticks (`DoubleJumpClient.SEND_GAP`, the fix after Task 13's review: a client cooldown on the client's clock let through presses the server still refused, and then locked the key for 3 s more). The server checks everything again and sets an upward speed of 0.5 on the client's own last horizontal movement (`ServerPlayer.getKnownMovement`: the server keeps no walking speed of a player), sent with `hurtMarked`. The client does not predict it, so the jump comes a round trip after the key.
33. **Air Step** (ruling B.31: it is never more dangerous than no perk): a hover starts when the wearer's client falls off the ground without a jump, past a drop (no block within 1.05 below its feet: a step down a stair or a block is no edge). Only the client's own movement (`ServerPlayer.getKnownMovement`) tells a fall from a jump: the server's own move leaves the ground a tick before the client does, and a jump of that tick, the usual gap jump, is none to the server (no `LivingJumpEvent` in the air). So no hover starts before the client has reported a fall (`fallDistance` above 0: its packets alone change it, and one on the ground takes it back). The movement down is no proof: the packet of a landing has it too, though its client stands and, with the jump key held, jumps next. Taken for a fall on the last 0.3 of a platform, it cut that jump to 0.42, 0.75 or 1.00 blocks at round trips of 2, 3 and 4 ticks and threw it 4.7 high at one of 1 (1.25 is right; Task 24's review, I2). Under Slow Falling none starts: that wearer falls slowly already, and the game forgets its fall every tick. None starts less than 4 ticks after a jump the server saw or 4 ticks and more after it last saw the wearer on the ground. A wearer that rises (a jump the server did not see, a launch such as the Void set's dash) or is pushed or hit gets none, not on the way down either; nor does one on a ladder or in scaffolding. A blink into the air out of a run (the Imperial set's) may start one where it comes out, as the wearer stood on the ground less than 4 ticks before: harmless, it only hangs there for the ten ticks. The hover sits about a quarter of a block under the edge in single player and lower with a slower connection, by what the client falls in a round trip. It sets `GRAVITY` ×0 (`-1`, `ADD_MULTIPLIED_TOTAL`) for 10 ticks, once per leave of the ground, and the speed up or down to 0, sent with `hurtMarked`: without that the fall already begun went on (about 0.15 blocks a tick, 2 to 3 blocks in the 10 ticks), and one thrown off an edge rose. The speed across stays: the client's last movement times the friction of the ground it left (0.546 on plain ground, Sure Footing's counted; sent whole, a sprinter jumped from 0.18 to 0.31 blocks a tick past the edge), or 0.91 when two moves came in one tick and the last was in the air already, or a push it got on the ground that its client has not answered yet, if that is faster. A landing ends it (looked for right under the feet: without gravity the server's own move never touches the ground), and so do the bound sky, Grounded, a respawn, and every push or hit. A boss's push on a hovering wearer is judged by the gravity it falls with after (`SafePush.gravity`, the attribute's base value): a flight without gravity would come down on ground far behind the gap the push really ends in. So the hover may not outlast the push: in the air vanilla's knockback keeps the vertical speed, 0 in a hover, and as long as only a lift ended it, a boss's plain hit carried the wearer up to ten ticks past the ledge it was judged to land on (11 of 18 settings with the void behind the ledge; none without the perk, none now; Task 24's review, I1). A push or hit is known by `hurtMarked`: whatever pushes a player sets it, and the tracker takes the hover's own mark back, with the motion, before the wearer's next tick. Two knockbacks leave no mark by then, a player's swing (`Player.attack` sends the motion and takes the mark back itself) and a blow a boss deals from `core/Scheduler`, after the players' ticks: for these Air Step has the `knockback` hook. A blow from the Scheduler without a knockback does not end the hover, and does not move the wearer either.
34. **Stomper**: centred on the wearer; 1 damage for each whole block beyond 3, at most 8, each a side hit (no melee hit, outside the +30 %). It works while Grounded too: B.13 names the perks that soften a fall, and Stomper hits others. Its ring is one ring pool without `SPREAD`, drawn twice (light for its bright rim on dark ground, cloud for pale ground), so it eases out to 3 blocks in about 4 ticks and is gone by 12; the Fx library has no ease-out for a `SPREAD` pool, and a plain pool's fade over its last quarter shrinks it to 35 % of its radius.
35. **Featherfall** (answer Q2): 5 blocks off the landing's distance in `LivingFallEvent`, never below 0; falls up to 8 blocks are safe.
36. **Sure Footing**: for the wearer, ground at most as slippery as plain ground (friction 0.6; ice and slime alike). Cobwebs only (`Blocks.COBWEB`): berry bushes and powder snow hold as before.
37. **Roots halves a boss's push, and no build cancels one through `SafePush`** (the coordinator's ruling B.17, after Task 12's review): knockback resistance multiplies after the knockback event (`strength × (1 − resistance)`), and every full set at stage V reaches a resistance of 1, so Roots' "no knockback while sneaking" alone does nothing in its own stage-V use. Roots therefore also halves bosses' pushes while sneaking (`PerkValues.ROOTS_PUSH` 0.5 in `Build.pushFactor`), and the factor has a floor, `Build.PUSH_FACTOR_FLOOR` 0.5: a perk may weaken a boss's push down to half, never cancel it (spec §3.3). Bulwark, Firm Stance and Roots while sneaking would give 0.3375; the floor makes it 0.5. The factor has a ceiling too, `Build.PUSH_FACTOR_CEILING` 1: a build never strengthens a boss's push (each part returns a factor in (0, 1]; Task 14's review, M6). The floor governs the pushes through `SafePush` alone: a boss's knockback events are the knockback hooks', which Roots still cancels while sneaking. A throw aimed at checked ground (the Ender Colossus's) checks its landing at the cut reach; the First Ascendant's pushes on fliers take the factor too. The texts: "While sneaking: no knockback, bosses' pushes halved and 2% less damage taken" / "Beim Schleichen: kein Rückstoß, Stöße von Bossen halbiert und 2 % weniger Schaden".
38. **The sword's perks** (C2 Task 14; the numbers are decision E's): Bleed bleeds 1 a second as a side hit of the player who made the wound, at the wound's first tick and then every 20 ticks, so 3 times in its 3 s; a main-target hit while it bleeds keeps that rhythm and makes it last 3 s again (a quick sword neither stops nor doubles it); a main-target hit that took no health (a shield or the absorption took it whole) makes no wound; a wound whose player left the level, or reloaded from disk, bleeds no more (`BleedingEffect`: the wound is an attachment beside the effect, not saved). The wound belongs to its Bleeding (Task 14's review, M1): it is written only once the effect took hold, so a target that refuses effects keeps none, and it goes when that Bleeding ends (it ran out, milk, a command), so a Bleeding from another source (`/effect`, a bleeding creeper's lingering cloud) bleeds as no player, never as an earlier attacker. Bosses bleed too, which means the mod's own bosses and other mods' bosses that take effects: vanilla's Wither and Ender Dragon refuse every effect (their `addEffect` answers false), so neither bleeds. Star Blade counts main-target hits on one target (`HitCounter`: a new target starts again; the bench's bare hits count; the sword out of the main hand forgets the count, as Focus's helmet does) and strikes every monster whose feet stand in a lane 1.5 wide and 6 long from the player's feet along its yaw, never the target struck, for half the sword's own damage at its stage (`CelestialWeapon.damage`: no Sharpness, no set bonus, no Strength). Its streak is two light tubes on one path 1.1 over the feet, a slim flat band of deep star blue (0x3373FF, radius 0.4: a blade of light, narrower than the 1.5 lane) and a white filament (radius 0.06), because a light tube's day band (`SheetPainter`) greys a pale tint by day and the planned pale blue 0x9CC8FF read as a white blob. Execution reads the target's health share before the hit, strictly under 25 %. Scythe grows the sweep box about its middle to √1.5 its width and depth (+50 % area, its height unchanged); `Player.attack`'s reach check (the entity reach, feet to feet) still decides each victim. Bleeding has an icon (`tools/art/gen_effects.py`): a player can bleed too (PvP, `/effect`).
39. **The battleaxe's perks** (C2 Task 15; the numbers are decision E's): Woodcutter speeds every block in `#minecraft:logs` (logs, wood, stems, hyphae, stripped ones too) through the break-speed hook, which client and server both run. Concussion is Slowness I. Concussion and Armorbreaker act only on a hit that dealt damage, as Bleed's wound (38): a main-target hit that a raised shield, the absorption, a boss's own cut or its safety net took whole slows nothing and lays or counts no stack (Task 15's review, M2). Quake needs a final crit, so a jump each time, and has no cooldown of its own; it strikes around the target's feet. Whirlwind spins around the player on a sneaking swing at a living target, whether a monster is near or not, and its 6 s run from the spin (`PlayerStamps`: kept over a death). Armorbreaker on a monster: one stack more per main-target hit, at most 3, the full 5 s again (`ArmorBrokenEffect`, −2 armour a stack, the effect's own modifier `celestialascent:effect.armor_broken`); on a boss no effect and no armour change: the attacker's own stacks on that boss (a new boss starts again, a death or a logout forgets them), +2 % each inside the +30 % from the next hit on (B.14). Quake's 30 % and Whirlwind's 60 % are of the axe's own damage at its stage (`CelestialWeapon.damage`). Quake looks heavier than Stomper's landing (34) and unlike it: a shock front races out from the struck target's feet at a steady speed (`SPREAD` ring pools, radius 3, 7 ticks, fading over the last 2), a thin pale edge of light (0xFFEBCC, 0.3 wide) leading a 1.2-wide band of ochre earth (0xC8803A, drawn as dust, which lies brown on the ground, and as light), and 13 clods of brown earth (tinted rocks, 0.45 large, thrown 2.4 high, 16 ticks). Whirlwind's wall is one funnel round the player's feet (3 at the top, 2.4 at the foot, 1.4 high, 12 ticks, the stone grey 0xB8B2A6), drawn as dust and as light: a cloud's mid-grey sprite alone reads dark on dark ground. Armor Broken has an icon (`tools/art/gen_effects.py`).
40. **The multitool's perks** (C2 Task 16; the numbers are decision E's): Fortune's Favor adds 1 to every gameplay Fortune query of the multitool (`GetEnchantmentLevelEvent` knows no use: only block loot reads Fortune), never with Silk Touch, nothing baked into the stack. Smelting smelts the drops of a block in `#c:ores` that are raw materials or ores (`#c:raw_materials`, `#c:ores` items) through the smelting recipe, its XP as a furnace pays it (the whole part, the fraction as a chance), never with Silk Touch. Tunneler (sneaking) mines one ring around the block where the multitool's 3x3 is off or absent, two where it is on; it never takes an ore from Vein Finder or a log from Lumberjack, and the 3x3 steps aside while it acts. What a break mines besides its own block (a vein, a tree, Tunneler's area or the 3x3) is decided once, from the world before the first of those blocks goes, and mined by one listener (`WeaponAbilities.broke`, which asks `MultitoolPerks.moreBlocks`): as two listeners the second judged a world the first had mined already, so the 3x3 could take a build's only plank and Lumberjack then fell the build, and which ran second differed between a jar and the dev folder (Task 18's review, I1). Lumberjack never fells a player's build (the coordinator's rulings, B.18 after Task 16's review): it fells only a grown tree, the logs of the broken log's own block connected through all 26 neighbours, up and sideways from the break, never down (the stump and what stands under it stay), and only when they touch at least 3 leaves that grew (`LeavesBlock.PERSISTENT` false: a player's placed leaves are persistent, and so count a mod's leaves without the property) within 1 block of the group's logs and nothing within 1 block of any of them looks built: a stripped log or wood (the broken log too: no tree grows one), planks, wooden slabs and stairs, doors, trapdoors, fences, gates, signs, beds, glass and panes, chests, wall torches or lanterns (`MultitoolPerks.builtNear`); a torch standing on the ground is no build (ruling B.22), as tree farms are lit with them. A log wall, a tree of placed leaves, a tree against a build and any log broken while sneaking break alone; nether fungi (wart caps and shroomlights, no leaves) are never felled. With the multitool's 3x3 on, Lumberjack takes the logs it fells and, while sneaking, every log (one log on purpose); every other log the 3x3 mines as it mines stone (a log wall, a build: Task 16's review, M1). Vein Finder follows the broken ore's own block (not every ore) through all 26 neighbours, every way. At most 128 and 16 blocks with the one broken, each through `destroyBlock` (its own event and refusals, spawn protection and the world border, the tool's wear: a 128-log tree costs 128 durability; a stage V tool gains no resonance, as at any stage V). Every multi-block break, the 3x3 too, skips a block the player could not mine at all (unbreakable, or no destroy progress: a `BreakSpeed` refusal, as protection mods refuse) and stops with one use of the tool left: that use is the player's own block's, which vanilla breaks after the extra blocks, so the tool never breaks inside a multi-block break and the block the player mined keeps its drops (Task 16's review, I1 and M2). The ore sense looks after the extra blocks are mined (Task 20's review, I2): before them it lit the very vein that was being mined, and seven glowing copies hung in the empty hole for 5 seconds; so too for the 3x3 and Tunneler over ores. An ore an earlier break lit takes its copy with it when a player mines it, with whatever tool (Task 22's review, M3: going for the vein that lit up is what the sense is for). Magnet: the drops into the inventory as the Void multitool's direct drops, the block's XP as orbs at the holder's feet (a pickup: Mending takes it); every tick loose items and orbs within 6 blocks fly to the holder's feet at 0.4 blocks a tick while it holds the multitool, but not the items it threw itself, nor items not yet free to pick up, nor another player's owned items (a boss's loot shares, its trophy), nor anything without gravity (a boss's drops held over their safe spot would drift off over the void once the pull stopped). On one multitool Smelting comes before Magnet (the dispatch runs a stack's perks in PerkId order). A machine's FakePlayer has no build: its multitool's 3x3 works as before, whatever perks the tool has, except Fortune's Favor, which belongs to the stack and counts wherever the stack's Fortune is asked.
41. **The armour socket powers** (C2 Task 17; the numbers are decision F's, per copy, at most three copies of a power counted over the whole build): a blow's attacker (Frost slows it, Magma burns it) is the living entity that dealt the hit itself, no projectile's shooter, as the Titan set's slow on attackers; both answer only a blow that landed: no boss hazard (`boss_hazard` names its boss as the direct entity, however far off it stands) and no hit a shield blocked whole, while one the absorption took counts, as for vanilla's Thorns (C1's Titan set answers all of these; it stays as it is); Frost never slows a boss (B.12), Magma burns one (spec §4.3), and a longer burn it already has is kept. Tide (in water or rain) and the Sun Herald (in daylight under the open sky) heal a copy's half heart at most every 10 s (8 s), only while the wearer is hurt, so stepping into the water hurt heals at once; daylight is the clock's day (outside the Sky Altar's night hours, `Stars.nightSky`) in a dimension with a day, with nothing over the head, as the Stellar set's open sky. The Nebula Leviathan's dodge (5 %, B.15) takes a blow, `mob_attack` or a player's attack with the attacker as its direct entity, so a boss's blows too (`CelestialBoss.strike`: melee, charges, slams round it), never its hazards (`boss_hazard`), a projectile, magic or a cost that bypasses effects or invulnerability; it is rolled once per hit (the source, for that tick: vanilla asks up to three times, and a hit dealt inside another's listener never makes the outer one roll again), and a logout or a respawn forgets the roll. One dodge counts for the attacker's further tries too, with one mist (ruling B.24): a boss's move that marks its target only once its strike landed reads a dodged blow as swallowed and strikes again on its next ticks, and a slime or a magma cube strikes on every tick it touches (without this, three copies avoided 1.5 % of its hits instead of 15 %, with a mist three times a second). It holds for the same attacker, of a boss the same attack run (`CelestialBoss.attackRun`), and for less than 10 ticks, as long as a landed hit's damage immunity would have swallowed them (a stronger blow of that attacker in them is covered too, which only a player strikes that fast; a dodge from later than now, the clock set back, counts as none). Nothing is rolled for a blow that immunity swallows (`invulnerableTime` over 10, unless the source bypasses it). A stronger one in it, which lands for the difference, is rolled as any other (ruling B.28: without it four husks striking around the wearer took three copies from 15 % to 3.9 % of a strong attacker's blows), once its amount is final: at LOW, as the first line of the Four Seals' listener (`BuildEvents.dodgeInCooldown`, `AscendantAbilities.landsInCooldown`), as the stage ward, the build's ward and the Tide weapon's +2 on a wet target change it at NORMAL in no set order; what a seal took of a hit in that cooldown counts as held by it. A dodge there sets the amount to 0, never cancels the event (NeoForge would keep the hit on its damage stack): vanilla drops the blow itself, the cooldown stays as it was, and no seal is spent. The Ender Colossus's dodge (10 %) is rolled once per projectile and wearer and kept on the projectile, which flies on after a dodge; the step is 2 blocks sideways across the flight, to a spot inside the world border on safe ground (`SafePush.safeGround`), in no warning zone, with the whole body's way there free (no fence, wall or pane stepped through) and room to stand where it really lands: level first (ruling B.27); over what is low in its way (a carpet, snow, a slab) raised by as little as it takes, at most the wearer's step height; and only from where nothing carries it down, at most 3 blocks under the block the feet are in. The landing is found with the body itself, falling as an entity falls, not with vanilla's random teleport, whose search starts a block below the feet: on a floor lower than a full block (bottom slabs, closed trapdoors, soul sand, a dirt path) it missed that floor and set the wearer down in the room under it, or refused the step. Neither the ground there nor any block the body touches is in the step's own tag `unsafe_step` (all of `unsafe_landing`, and sweet berries, cactus, wither rose, powder snow, cobweb and end portal; an unlit campfire is allowed), nor is there any liquid (asked there, since `safeGround` takes the first ground it meets from two blocks over the feet, which under a tunnel's ceiling or leaves is the ceiling), else the other side; with neither, no dodge and no movement at all (everything is asked before the teleport), and none for a rider, a mount with a passenger, a sleeper or a glider. A dodged homing bullet (a shulker's, the Ender Colossus's) bursts (the shulker bullet's sound, a puff): the dodge's cancel comes before the Colossus's own bullet handler, and the bullet would turn back for its target. The Void Sovereign's chain yank is an announced blow though it strikes outside its ring, whoever is beyond it (ruling B.24, `CelestialBoss.strikeAnnounced`): no dodge; its damage and pull are as before. Neither dodge works against what a warning zone announced (the coordinator's rulings on B.15 and B.19), a dodge kept from before included: the wearer stands in the outline of a zone shown now (any boss's or an arena's), or of a boss's zone whose impact has come, until that attack's recovery begins (or it ends) and 2 ticks more, since a zone discards itself on its impact tick, while its attack may go on striking in it (a charge, a wave, a swallowed hit tried again, delayed hits; `CelestialBoss.zoneCovers` keeps the record; an attack that ended early bars nothing after it, but a steady zone outlives its attack, as its hit does (the Storm Titan's `chain_lightning`: the next link's circle when the first link's kill ends the attack), so it bars 2 ticks past its impact, as a zone of no attack does). The outline counts at any height, as the First Ascendant's dive, blink cuts, gale and grasp slash and the Ender Colossus's beam strike a zone's whole column. That bars a little too much now and then (a blow nothing announced high over or under a zone, or where a sweep has already passed): the safe side, chosen on purpose, as a dodge that voids a shown attack would be worth far more than its 5 %. Blows and projectiles nothing announced can still be dodged. The Nebula's dodge is asked last (LOW): a blow the worn set refuses anyway (the Void set's dash) is never rolled and shows no mist. The Astral Seraph's fall cut is a factor on the fall's damage multiplier (two copies x0.7), so it multiplies with Soft Landing; nothing while Grounded (B.13); the Zenith's fall rescue cost is no fall. The Sentinel and First Ascendant wards join the one ward sum (P2). Looks, by day (LANE-GUIDE §3.10), in each boss's colour: the mist is a filled pool of glowing nebula gas round the wearer's feet (radius 1.4, as the Leviathan's own pools, 16 ticks): a haze the blow passed through, with no ring, so it reads as neither Stomper's ring nor Quake's front, and no shell round the body, which read as a shield bubble at the look gate; the step is a crackling arc between the two spots at chest height and a spot of light (radius 0.7) where the wearer stood, 12 ticks, with vanilla's teleport particles along it. The plan's star dust (a nebula volume round the body) was left out: at a body's size it holds a few motes and did not show; a cloud dome round the legs read as a solid bowl.
42. **The weapon socket powers** (C2 Task 18; the numbers are decision F's, per copy, from the main hand's sockets alone, the multitool's too): the damage powers (the Sentinel's pierce, the Astral Seraph's and the Sun Herald's +10 %, the First Ascendant's +5 %) and the Void Sovereign's lifesteal count on every melee hit of the held weapon, sweeps too (decision C.4), inside +30 % and 5 % against a boss, a First Ascendant realm seal and another player (decision 45); the on-hit ones (Frost, Tide, Storm, Magma, Nebula) act only on the main target and only for a hit that dealt damage, as Bleed's wound (38): one a shield or the absorption took whole does nothing. A realm seal is a boss to all of them but Storm and Magma, whose bolt and fire reach it outside the +30 %, as decision C.8 has every side hit and fire. The Storm bolt's chance grows with the copies (10 % a copy, from the attacker's own random), its 2 damage does not; it strikes the tick after the hit as a side hit, a look and no vanilla lightning (which would convert mobs and burn): from inside the hit it could kill the target there, and vanilla posts the death event before its dead check, so the death would count twice. The Tide push is 0.3 a copy, horizontal, away from the attacker, also the tick after the hit (vanilla's knockback, which follows the hit, halves what it finds); never a boss. It never makes the hit weaker (ruling B.20, `SafePush.onTop`): on top of the motion the target has it adds the strongest share of itself with which the target still lands on safe ground and comes to rest on it, or nothing (Task 20's review, I1: asked only where the target first touches the ground, three copies let a husk hit in the air 2 to 5.5 blocks from an edge slide over it; the slide after the landing is about 2 blocks at three copies, on ice far more; only a player's push asks this, no boss's). The target's own body is followed there tick by tick with vanilla's collision (Task 22's review, I1: judged by points without walls, a push over a gap into the wall behind it counted as landed, and the target hit the wall and fell in): a wall, a pane or a roof stops it, a step no higher than its own lifts it, and the ground is looked for from its feet down, as from two blocks over them the roof of a tunnel passed for the ground of the cliff under it. Its speed is vanilla's too: the friction, the brake (soul sand, honey) and the bounce (slime, beds) of the block that carries it, which at an edge is another than the one under its middle (vanilla's supporting block); in water 0.8 a tick and the current, as soon as its box is in it; Slow Falling's gravity; a chicken comes down slower. A share with which its box would touch lava is refused, whatever carries it. The simulation leaves out Levitation, cobwebs, ladders and spiders that climb a wall, besides other entities in its way and slime's own brake on what hardly bounces any more. Struck for real in about 40,000 random settings (floors, gaps, walls, steps, roofs, lava, half of them with water, several kinds of mob, one to three copies), 35 targets were lost that the same plain hit had left on; in 24 of those the push had added nothing, so that is the difference between two runs of the same hit. A hit costs about 0.1 ms there, the mean over settings most of which are at an edge. So a mob at a ledge is knocked off it no less than by a plain sword and the push itself sends nothing into the void, lava or fire; what flies (`SafePush.flies`, the one list the Astral Seraph's power reads too) takes it whole, with no landing asked. Breakthrough and the Titan set's tide touch follow only the part for fliers; on the ground both are as they were. On a player the push comes as more strength in that hit's own knockback (`WeaponPowers.tideKnockback`), where knockback resistance and the victim's perks cut it with the rest: a tick later the server holds a stale velocity of a player, and sending it stopped the knockback their own game was flying. A sprint, the Knockback enchantment or a weapon's own knockback (the Tide weapons') brings a second knockback in the same swing, which halves the velocity it finds: the push then leaves the first and joins the second whole, so a copy adds its 0.3 there too (0.15 before), and what is judged safe is the velocity the swing ends with, down to exactly the plain swing's (Task 20's review, M1). It belongs to its own attacker's knockback: a Tide hit inside the target's hurt cooldown brings none, and leaves nothing to another attacker's in the same tick (M2). For the same reason no side hit (the Storm bolt, Bleed, the area perks) sends its target's motion any more (`#minecraft:no_impact`). A flying monster (the Astral Seraph's) is a monster that is a `FlyingMob` (Ghast, Phantom), a flying boss (the Astral Seraph, the Nebula Leviathan, the Wither, the Ender Dragon, the First Ascendant in his ascended flight), a Vex (the Void wraiths), a Blaze, one a `FlyingMoveControl` moves (the storm wisps, the shield drones), or one without gravity; the undead (the Sun Herald's) are vanilla's `#minecraft:undead`. A Frost or Ascendant weapon's own slow (Slowness II, 3 to 7 s) and a Magma weapon's own burn (4 to 12 s) overlap the powers' Slowness I (2 s a copy) and fire (3 s a copy): vanilla keeps the stronger slow (a weaker, longer one waits hidden under it) and the longer burn, so the powers add only what outlasts the weapon's own. The Nebula's blind is the Supernova's (`StellarAbilities.blindFor`, which the nova uses too, keeping a later end that already holds: Blindness, the target dropped, no new one taken), 1 s a copy, at most once every 5 s on the same target, whoever hits it, counted from the last blind this power gave it (ruling B.21: the spec says "briefly", and 1 s on every swing of a sword never ended); the Supernova neither starts that gap nor waits for it; never a boss. Looks, by day (LANE-GUIDE §3.10): the bolt is one branching strike from 7 blocks straight above onto the target in the Storm Titan's white-blue (0x9FC4FF, 6 ticks), upright, so nothing like the Colossus's level violet arc; the wave is a small crest of the Tide Titan's own water (no tint, 1.4 to each side, 1.1 high) from 1.2 blocks before the target to 2.4 past it along the push (10 ticks and its break), a body of water that travels one way, where Stomper and Quake are rings. The plan's 0.9 by 0.7 was a dark hump the target hid.
43. **The tooltip's build lines** (C2 Task 19; two pages since its review, ruling B.23; ruling B.26): gear with perks at stage II and up has two tooltip pages, as one with the set's lines and the build's is taller than the screen at the default GUI scale (270 pixels at 1080p, 240 at 1440p and 4K; a German Titan piece at stage V needed 385 to 405, and vanilla cuts the top off). The piece's page: the set's name (a Titan piece's element beside it) with what Shift shows, "Imperial Set · Shift: set bonuses" (a weapon has no set line: its element, and "Shift: abilities" as its last line, unless there is nothing behind it: a titan sword or battleaxe without an element); the stage's line, with the resonance, at full resonance with the station and the materials alone ("Stage IV · Ready to evolve at: ...": ready says that it is full), at stage V with "Fully evolved" and the ward ("Ward: 4%"); at stage IV the ward's own line; then the build: the chosen perks on one line ("Perks: Hunter's Sight · Vigilance"), the reached stages without one on another ("Choose at a station: perks III, IV"), the pending pick ("Next perk (V): ..."), a line a power ("◆◆◆ <boss>, each: <power line>", the stones in the boss's colour, the name beside them because several colours are close; the numbers are one copy's, hence "each") and one line for the empty sockets. With Shift held: the set, its lines, the 2-piece line and the set stages, or the weapon's abilities, what it is strong against and what resists it. Vanilla's lines follow on both. Stage I gear keeps its one page with everything, so JEI's list, the creative tab and every new piece show the set in full; JEI's recipe pages pass Shift on. Measured with the font's widths and NeoForge's wrapping, every set and kind, a titan piece in every element, the longest different bosses, every stone over the cap or none, below full resonance and at it, both languages (`BuildTooltipTests.thePagesFit`): over an armour slot at most 265 pixels at 480x270 with four enchantments, 225 at 427x240 without, 265 behind Shift; without enchantments at most 265 at 480x270 in every column of the inventory (in the middle NeoForge wraps to 224 pixels, the narrowest). Known limits, over gear lying in the middle columns only: with four enchantments a stage IV or V armour piece reaches 275 in English and 305 in German, at 427x240 without enchantments 265 and 285, and the page behind Shift 315 and 325 at 480x270. Names only: a perk's text is in the station's hover, the Codex and JEI. The vanilla attribute lines name a power once: the held weapon gives the Ender Colossus's reach as one item modifier with its copies' sum ("+1.5 Entity Interaction Range" for three), not one a socket, which listed "+0.5" three times. The over-cap mark counts every power's copies over the player's slots, feet, legs, chest, head, then the main hand (a piece's sockets in order), only when that very stack is worn or held where it acts (a chest's or JEI's copy is never marked): in a power's line the stones past the third are dark grey and struck through, the last ones, with "2 over the cap of 3" after the text; when all of them are, the boss is struck through too, and "over the cap of 3, no effect" stands in the place of the power's text. A boss's splitter lists its armour and its weapon power after C1's two lines; a socketed one of a boss the game no longer knows shows as a stone without a power.
44. **A build's bonus on a mod boss counts after its armour** (ruling B.29, after Task 22's bench; spec §3.3's "at most +30 %" is meant in health lost): `BossCounters.bossHit` is what it was before C2 (weakness, resistance, the Ascendant bonus, oil, Stage Breaker, the Crown, all before the 8 % cap), and `CelestialBoss.finalDamage` multiplies what armour, enchantments and effects leave by `Build.bossFactor`, then the boss's own cut (a shell or a ward sees the whole hit), then the safety net. The bonus lifts a hit to at most 8 % of the max health. The factor read there is the swing's: its marks stand for the tick, and its counters move only once a hit has landed. A tagged boss of another mod, the Wither, the Dragon and the First Ascendant's realm seals keep the bonus on the hit before their armour (`BuildEvents.attackerBonus`), since they have no such last step. The numbers: "Tier bench with the reference build", *The cap and the armour*.
45. **A player as the target meets the two numbers of the caps** (ruling B.30, after the final review; `Build.capsNumbers`, `Hit.capped`): a build's percentages add at most +30 % to a hit on another player, and its lifesteal heals at most 5 % of the damage dealt. Without them a build killed a player in full netherite with Protection IV in one hit. A player is no boss otherwise (`Build.capsAsBoss`, `Hit.boss`): slows, pushes and blindness work on them, the pierce and Armorbreaker take armour off, Execution has its 20 %. As on a realm seal the bonus counts on the hit before the armour, so the health lost grows by more than 30 % (10.6 to 14.7 is x1.38, the pierce included). What a stage V weapon does with Strength II on its own numbers is not the build's matter. Measured: the health one charged critical hit of an Ascendant weapon at stage V with Sharpness V takes (all A perks, three First Ascendant splitters; sword · battleaxe; a player has 20 health, 44 in Ascendant V; "/": every 5th hit, with Focus; Battle Lust and Bloodrush after three kills change nothing any more):

    | | Netherite, Protection IV | the same, after 3 kills | the same, Strength II | Diamond, Protection IV, Strength II | Ascendant V, Protection IV, Strength II, 3 kills |
    |---|---|---|---|---|---|
    | No build | 10.6 · 11.6 | 10.6 · 11.6 | 13.7 · 14.8 | 14.5 · 15.7 | 8.7 · 9.3 |
    | Build, before | 18.3 / 26.5 · 22.2 / 30.2 | 23.1 / 30.4 · 27.4 / 34.4 | 24.0 / 32.6 · 28.1 / 36.6 | 24.6 / 32.6 · 28.1 / 36.6 | 16.5 / 22.9 · 20.3 / 27.6 |
    | Build, now | 14.7 · 16.4 | 14.7 · 16.4 | 19.1 · 21.0 | 20.5 · 22.1 | 11.3 · 12.8 |

### Checked and left as it is

- **Grid 11's "forgot 2 stale arena-edit records in its slot"** in every full run is the expected output of `TrialWorldTests.placementForgetsStaleArenaEdits` (`TrialTestKit.K_STALE = 11`): the test plants three records of a boss that is never added, two of them inside the slot's footprint, and asserts that the next `TrialArena.place` forgets exactly those two. Nothing to fix.
- **Presence of Mind's Resistance and the gear score** (decision H.3): nothing in `boss/difficulty/` reads an effect (no `MobEffect`: the gear score, the gear scaling, the fight pace, the safety net; Strength counts only through its attack-damage modifier), so the 2 s of Resistance II leave a boss's scaling as it was.
- **Breakthrough's push** (the coordinator's ruling on decision E): decision E's 0.6 is the push speed, about 1.3 blocks on the ground (a sideways speed of 0.6, as the Titan set's tide touch; "0.6 blocks" would barely clear the path). Every 10 ticks of a sprint the server sees, each monster within 1.5 blocks (its hitbox at most 1.0 wide and 2.0 tall, never a boss) gets it, square to the wearer's facing and away from its path, made safe by `SafePush`. `PerkValues.BREAKTHROUGH_PUSH` stays 0.6.
- **Double Jump and Air Step against the Ascendant set's flight**: both refuse a player free to fly (`mayFly`: the flight's double tap wins), as decision E says; under the Zenith's bound sky the flight is off and so are they.
- **Hunting Fever and Nimble against the grasps** (Task 12's review, M1): the giant's grasp and the Void realm's grasp are sprintable pulls (`SafePush.sprintablePull`, which reads the victim's movement speed): they settle at about 0.113 and 0.108 a tick, so a sprinter outruns them and a walker is drawn in. Hunting Fever's +15 % (active exactly in a boss fight) and Nimble's +10 % move that threshold: a plain walker with the fever pushes 0.1127, the giant's grasp exactly, and walks out of the Void realm's; a Void-set walker with it walks out of both. Vanilla's Speed I and C1's Ascendant set (+25 %) already do the same, and Part D's speed sockets (the Storm and First Ascendant armour powers) will too. Left as it is: the grasps still pull every wearer, a sprinter is still the intended escape, and a speed bonus making a pull easier to escape is what speed is for.

### Tier bench with the reference build (C2 Task 22)

The runs were on `2668da1a` with this task's changes, committed with this section:

```
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_(tier_|fight_[a-z_]+_standard_1:)'
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_'
```

- **The tier run**, the first command: 10 minutes 44 seconds, 66 tests (44 tier fights, 11 build fights, B1's 11 Standard solo fights).
- **The B1 bench**, the second command: 11 minutes 42 seconds, 66 tests.
- Each ran on one server with a run folder of its own, the two at the same time.
- **The 11 build fights again**, for ruling B.29 (*The cap and the armour*, below): `-PtestOnly='^bench_tier_[a-z_]+_build:'`, on
  one server, 118 seconds. Every other row has no build, and a factor of 1 changes no float (`CelestialBoss.withBuild` returns the
  hit as it is, and `bossHit` only lost a multiplication by 1), so those stand as they were.
- **In parts** (the same 66 tests over eight servers) both runs take about 2.5 minutes, and pass too, but a fight's line can differ:
  of three tests run alone, the Frost Titan's build fight and the Void Sovereign's tier V gave the same lines as in parts,
  the Sentinel Construct's tier V 48 of 49 (its median the same). In all, 996 of the tier run's 1122 fights and 883 of B1's
  1122 have the same line on one server and in parts: the order dependence of "Repeatability". The tables are the runs on one
  server. In parts the 4-player band goes unchecked wherever a pair's two fights land on different servers.

**Setup.**
- C1's tier bench as it was (Standard, solo, gear at the tier's stage, the titan rows on Titan gear of their neutral element
  from tier II), and per boss one more fight at tier V with **the reference build** (decision K.2): preset
  `standard_t5_build` (`BenchCompat.buildPreset`), test `bench_tier_<boss>_build`. After the stages (`stageGear`),
  `BenchCompat.buildGear` gives every evolving worn piece and the held sword (hotbar slot 0) the A perk of every stage it has
  reached (II to V) and a splitter in each of its three sockets. The battleaxe on the hotbar stays without, since only the
  held weapon acts. Then the equipment is applied again: the build's item modifiers (item-kind ids, `stage_build_*`), and
  its player modifiers through `syncBonuses` (`ArmorSets.syncBonuses` runs `Build.syncPlayer`; player-kind ids,
  `stage_build_player_*`: the First Ascendant row's capped armour health and speed). Nothing of C2 is in `BossBench`, `BenchGear`,
  `BenchTests` or `BossReference`: they still compile in 1.1.0, whose bench copy swaps only `BenchCompat`.
- **The splitters** (`BenchCompat.buildSplitter`):

  | Rows | Splitters | What they do to the boss |
  |---|---|---|
  | Frost and Magma Titan (tide gear) | Tide Titan | nothing (no push on a boss) |
  | Tide and Storm Titan (frost gear) | Frost Titan | nothing (no slow on a boss) |
  | Sentinel Construct, Ender Colossus (Titan gear, frost weapons) | Frost Titan | nothing |
  | Astral Seraph, Nebula Leviathan, Sun Herald (Imperial) | Sentinel Construct | the weapon's pierce: +5 % a copy, +15 %, inside the +30 % (B.14) |
  | Void Sovereign (Stellar) | Astral Seraph | nothing: he is no flier, so the row's build is its perks |
  | First Ascendant | First Ascendant | +5 % a copy, +15 % |
- **What the A build does on the bench.** The bench's hit (`BossBench.hit`) is a bare `boss.hurt(playerAttack)`, with no
  swing, no crit and no sweep:
  - Headhunter and Keen Edge (crits) never act. Quake is the battleaxe's, which is not held; Scythe and Whirlwind are B
    perks, not in the build.
  - Every hit is a main-target hit (no swing mark that tick, answer Q6). So Focus adds +50 % to every 5th, and Star Blade's
    wave goes out on every 4th. The wave never strikes the target it came from: on the bench, the boss's adds, and, while
    the First Ascendant's seals stand, whatever is in the lane beyond a seal.
  - `restore` makes the attackers whole every tick. So Titan Heart (+10 % above 80 % health) is always on, and Lifesteal
    heals nothing that counts.
  - Edge adds +5 % on every hit. Weak Spot adds +10 % under 30 % of the boss's health, and Execution +10 % under 25 %.
  - Battle Lust and Bloodrush act only after the attacker's own kill. The chores kill with `kill()`, which names no killer,
    so only an add the wave kills counts.
  - Every share goes through `Build.bossFactor`, which multiplies each hit's final damage, after the boss's armour, and stops at
    +30 % (ruling B.29).
- **The checks** (answer Q10, `AscensionBenchTests`):
  - The stage-only tier V fight is checked against the goal (x1.5) and the floor (x1.0). It is also checked at the +30 %
    cap: its ratio / 1.30 must be at least `BUILD_FLOOR` (x0.85; `tierProblem`, the `atCap=` field): what a build at the cap
    on every hit would leave of it (*The cap and the armour*, below).
  - The build fight is checked against the goal and `BUILD_FLOOR` on its own ratio (`buildProblem`). STRETCH does not apply
    to it: at tier V the goal is stricter. Each one also fails at its start if its attacker's build does not count on the boss
    (`buildIsOn`): without the build it would be the stage-only fight, which lies within the same bounds.
  - The build fights' seeds differ from the stage-only fights', because the preset's name is part of the seed
    (`BossBench.seed`). The two runs are separate measurements.
- `AscensionBenchTests.theReferenceBuildOnTheBench` pins the preset, the splitters, the gear score without the build and the
  factor's +30 % (batch `c2_bench_build`, in the suite); `BuildHitTests.theBossFactorKeepsUnderItsCaps` its place after the armour. `tierBenchArithmetic` pins the shape (11 × 6 = 66 tests)
  and the checks' edges, and `FinaleBenchTests.theRingFollowsTheGiant` knows the 11 new tests by name. The bench grew from
  132 to 143 tests.

**The stages alone, tier V** (C1's run again; *C1* is C1's final run, "Tier bench at stage V (C1 Task 20)"; */ 1.30* is the
check at the cap; *gearH* is the gear scaling's health multiplier of the tier V fights):

| Boss | I (target) | I (run) | II | III | IV | V (C1) | V | V/I (C1) | V/I | / 1.30 | gearH | Goal | Floor | At the cap |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Frost Titan | 860 | 861 | 874 | 900 | 939 | 978 | 978 | 1.137 | 1.137 | 0.875 | x1.05 | met | ok | ok |
| Tide Titan | 960 | 952 | 972 | 1024 | 1083 | 1109 | 1109 | 1.155 | 1.155 | 0.889 | x1.05 | met | ok | ok |
| Storm Titan | 820 | 822 | 920 | 959 | 1011 | 1050 | 1070 | 1.280 | 1.305 | 1.004 | x1.00 | met | ok | ok |
| Magma Titan | 1840 | 1836 | 1875 | 1927 | 2005 | 2109 | 2109 | 1.146 | 1.146 | 0.882 | x1.00 | met | ok | ok |
| Sentinel Construct | 740 | 744 | 830 | 953 | 985 | 1010 | 1010 | 1.365 | 1.365 | 1.050 | x1.00 | met | ok | ok |
| Ender Colossus | 3460 | 3457 | 3807 | 4159 | 4557 | 4923 | 5030 | 1.423 | 1.454 | 1.118 | x1.00 | met | ok | ok |
| Astral Seraph | 2800 | 2798 | 3461 | 3851 | 3890 | 3929 | 3929 | 1.403 | 1.403 | 1.079 | x1.00 | met | ok | ok |
| Nebula Leviathan | 2820 | 2811 | 3266 | 3643 | 3682 | 3708 | 3708 | 1.315 | 1.315 | 1.011 | x1.00 | met | ok | ok |
| Sun Herald | 4800 | 4800 | 5606 | 6295 | 6347 | 6425 | 6425 | 1.339 | 1.339 | 1.030 | x1.00 | met | ok | ok |
| Void Sovereign | 9200 | 9207 | 10299 | 11222 | 11284 | 12008 | 12014 | 1.305 | 1.306 | 1.005 | x1.00 | met | ok | ok |
| First Ascendant | 12040 | 11893 | 13740 | 15012 | 15724 | 17346 | 17346 | 1.441 | 1.441 | 1.108 | x1.00 | met | ok | ok |

**The reference build, tier V** (*Build / stages* is the build fight's median over the stage-only fight's; *gearH* is the
build fights', the same as the stage-only fights' when the gear score leaves the build out):

| Boss | Splitter | V (build) | Build/I | Build / stages | gearH | Goal | Floor (x0.85) |
|---|---|---|---|---|---|---|---|
| Frost Titan | Tide Titan | 809 | 0.941 | 0.827 | x1.05 | met | ok |
| Tide Titan | Frost Titan | 917 | 0.955 | 0.827 | x1.05 | met | ok |
| Storm Titan | Frost Titan | 855 | 1.043 | 0.799 | x1.00 | met | ok |
| Magma Titan | Tide Titan | 1706 | 0.927 | 0.809 | x1.00 | met | ok |
| Sentinel Construct | Frost Titan | 807 | 1.091 | 0.799 | x1.00 | met | ok |
| Ender Colossus | Frost Titan | 4036 | 1.166 | 0.802 | x1.00 | met | ok |
| Astral Seraph | Sentinel Construct | 2811 | 1.004 | 0.715 | x1.00 | met | ok |
| Nebula Leviathan | Sentinel Construct | 2850 | 1.011 | 0.769 | x1.00 | met | ok |
| Sun Herald | Sentinel Construct | 4917 | 1.024 | 0.765 | x1.00 | met | ok |
| Void Sovereign | Astral Seraph | 10297 | 1.119 | 0.857 | x1.00 | met | ok |
| First Ascendant | First Ascendant | 13125 | 1.090 | 0.757 | x1.00 | met | ok |

- **All 66 passed in both runs.** The stages alone: V/I from x1.137 (the Frost Titan) to x1.454 (the Ender Colossus); at the cap the lowest is the Frost Titan's, x0.875 against x0.85.
- **The reference build:** from x0.927 (the Magma Titan) to x1.166 (the Ender Colossus), every row within x0.85..x1.5. A build fight lasts x0.793 of its stage-only fight on average (x0.715 to x0.857; *Build / stages*). Before ruling B.29 the same fights ran from x0.871 to x1.124, x0.748 on average.
- **The stage-only fights against C1's final run:** the largest move is the Ender Colossus's, 4923 → 5030 (+2.2 %). A fight without perks or sockets has an empty build (a factor of 1), so a move is the bench's noise from the run's order (11 more tests; BALANCE, "Repeatability"): the same code in parts gave the Storm Titan's 1050 and the Ender Colossus's 4923, C1's own.
- **Watch item, the First Ascendant** (C1's): x1.441 with the stages alone, 4.1 % of headroom to the goal; x1.090 with the build.
- **The B1 bench:** 11 of 11 Standard solo medians equal C1's; the 4-player band and B1's pins held (all 66 passed).
- **B1 medians more than 2 % from C1's** (the Magma Titan's solo on its known clusters 1706 and 1836 aside): the Ender Colossus's 4 players 4663 → 4563 (-2.1 %). Nothing of C2 reaches a stage I fight, so a move is the order's noise ("Repeatability"): the same code in parts gave the Ender Colossus's 4 players 4653.

**The cap and the armour** (ruling B.29, C2 Task 22's follow-up). The build's factor counts after the boss's armour, on the
final damage (`CelestialBoss.finalDamage`, before the shell or ward and the safety net's window), so a hit with a build takes
at most 1.30 times the health of the same hit without it, on every boss. It lifts a hit to at most 8 % of the boss's max
health (`CelestialBoss.HIT_CAP`) and never lowers one that is above that already (another mod's listener). In the hurt
cooldown vanilla compares the hits without the factor, which counts on the difference that lands. The 8 % limit holds per
hit, not per cooldown: with a full build a hit of 5 % of the max health and then, in the same cooldown, one of 8 % land
5 % x 1.30 and (8 % - 5 %) x 1.30, 10.4 % together (without a build 8 %). Measured with
one bare hit of each row's tier V gear, without a build and with the reference build on a boss under 25 %:

| Boss | Armour / toughness | Health a hit takes | At the cap | Factor | Factor before B.29 | V/I / 1.30 |
|---|---|---|---|---|---|---|
| Frost Titan | 14 / 6 | 9.566 | 12.435 | x1.300 | x1.412 | 0.875 |
| Tide Titan | 14 / 6 | 9.566 | 12.435 | x1.300 | x1.412 | 0.889 |
| Storm Titan | 12 / 6 | 10.806 | 14.047 | x1.300 | x1.399 | 1.004 |
| Magma Titan | 18 / 6 | 6.583 | 8.558 | x1.300 | x1.446 | 0.882 |
| Sentinel Construct | 16 / 6 | 8.686 | 11.291 | x1.300 | x1.431 | 1.050 |
| Ender Colossus | 20 / 10 | 2.932 | 3.811 | x1.300 | x1.421 | 1.118 |
| Astral Seraph | 18 / 10 | 3.901 | 5.072 | x1.300 | x1.397 | 1.079 |
| Nebula Leviathan | 20 / 10 | 3.508 | 4.561 | x1.300 | x1.433 | 1.011 |
| Sun Herald | 22 / 12 | 2.037 | 2.649 | x1.300 | x1.457 | 1.030 |
| Void Sovereign | 25 / 15 | 1.081 | 1.405 | x1.300 | x1.300 | 1.005 |
| First Ascendant | 25 / 15 | 0.677 | 0.880 | x1.300 | x1.300 | 1.108 |

- Until then the factor multiplied the hit in `bossHit`, before the armour. Vanilla's armour takes a smaller share off a
  larger hit (it counts `armor - damage / (2 + toughness / 4)`, at least a fifth of the armour and at most 20), so the same
  +30 % took up to x1.457 the health; only against the 25 armour of the Void Sovereign and the First Ascendant, which counts
  as the full 20 after either hit, was it x1.30.
- So V/I / 1.30 is exact now: what a build at the cap from the first hit to the last would leave of the stage-only fight. The
  lowest is the Frost Titan's x0.875 against the floor of x0.85, so the point that was open here (three titans under it at the
  real cap) is closed, with no number changed.
- A build fight still ends below or above x1 / 1.30 = x0.769 of its stage-only fight: the rows without a damage power reach the
  cap only on every 5th hit and near the end; the Astral Seraph (x0.715) also heals less often in a shorter fight, and the
  First Ascendant's x0.757 is within the spread of his five fights (16811 to 17626 with the stages alone, 12906 to 13247 with
  the build).

The stretch of the stage-only fights (a tier's median over the target, divided by its health factor; `STRETCH` allows at
most 1.15):

| Boss | II (x1.2) | III (x1.4) | IV (x1.6) | V (x1.8) |
|---|---|---|---|---|
| Frost Titan | 0.847 | 0.748 | 0.682 | 0.632 |
| Tide Titan | 0.844 | 0.762 | 0.705 | 0.642 |
| Storm Titan | 0.935 | 0.835 | 0.771 | 0.725 |
| Magma Titan | 0.849 | 0.748 | 0.681 | 0.637 |
| Sentinel Construct | 0.935 | 0.920 | 0.832 | 0.758 |
| Ender Colossus | 0.917 | 0.859 | 0.823 | 0.808 |
| Astral Seraph | 1.030 | 0.982 | 0.868 | 0.780 |
| Nebula Leviathan | 0.965 | 0.923 | 0.816 | 0.730 |
| Sun Herald | 0.973 | 0.937 | 0.826 | 0.744 |
| Void Sovereign | 0.933 | 0.871 | 0.767 | 0.725 |
| First Ascendant | 0.951 | 0.891 | 0.816 | 0.800 |

**The tier V survey** was not run again: C2 changes no boss's hit before armour (the wards cut only what the player
takes), and the survey's Finale preset has no build.

**The B1 bench, once** (decision K.4): the Standard medians against C1's ("Tier bench at stage V (C1 Task 20)", its B1
table). Stage I gear has no perks or sockets, so nothing of C2 reaches these fights:

| Boss | Solo, C1 → now | Difference | 4 players, C1 → now | Difference |
|---|---|---|---|---|
| Frost Titan | 861 → 861 | 0 | 1063 → 1063 | 0 |
| Tide Titan | 952 → 952 | 0 | 1183 → 1183 | 0 |
| Storm Titan | 822 → 822 | 0 | 1043 → 1043 | 0 |
| Magma Titan | 1836 → 1836 | 0 | 2203 → 2203 | 0 |
| Sentinel Construct | 744 → 744 | 0 | 907 → 907 | 0 |
| Ender Colossus | 3457 → 3457 | 0 | 4663 → 4563 | -100 (-2.1 %) |
| Astral Seraph | 2798 → 2798 | 0 | 3953 → 3953 | 0 |
| Nebula Leviathan | 2811 → 2811 | 0 | 4053 → 4053 | 0 |
| Sun Herald | 4787 → 4787 | 0 | 6503 → 6503 | 0 |
| Void Sovereign | 9207 → 9207 | 0 | 11333 → 11343 | +10 (+0.1 %) |
| First Ascendant | 11904 → 11904 | 0 | 18511 → 18511 | 0 |

### The coordinator's answers and decisions

The decisions file (`docs/superpowers/plans/2026-12-24-evolution-c2-decisions.md`) holds the amendments B.1 to B.16, the answers and the rulings in full. Where a ruling changed an answer or an amendment, the line below says what holds now. "Decision N" is the numbered list above.

The answers to the planner's questions:

- **Q1, modifiers that would escape the count of 3:** the Void Sovereign's and the First Ascendant's armour health are player modifiers. An item modifier is used only where one item alone can never pass the count (the main hand's powers, every perk). `Build.syncPlayer` runs before a relogged health comes back, from `ArmorSets.onTick` and from `syncBonuses`.
- **Q2, Featherfall:** the landing's distance less 5 in `LivingFallEvent`, never below 0, nothing while Grounded.
- **Q3, Firm Stance:** it also takes 10 % off a boss's push through `Build.pushFactor`; with Bulwark a push is ×0.9 × 0.75.
- **Q4, pulls:** the factor scales only the horizontal change, `cur + (v − cur) × f` (`SafePush.factored`). The three pulls (`GiantMoves.graspPull`, `VoidRealm.pull`, `VoidSovereign.yank`) and the Ender Colossus's aimed throw call `SafePush.pull`, which leaves it out.
- **Q5, the side hit's damage type** (`celestialascent:build_side_hit`) is in `#minecraft:bypasses_cooldown`, `#minecraft:no_knockback` and `#minecraft:no_impact`. Armour applies. The third tag keeps a hit on a player from sending the server's stale velocity, which stopped the knockback of the hit before it.
- **Q6, the main target:** a melee hit on the target this tick's swing marked, or any melee hit of a player without a swing mark this tick (`Build.mainTarget`). Never inside `Build.abilityHits`: the blink's shockwave and the dash's tear.
- **Q7, crafting repair** refuses a stack above stage I, an infused one, or one with resonance, perks or sockets ("Changed for existing gear").
- **Q8, an upgrade's splitters** go to the player who confirmed it (`StationEdits.returnSplitters`): within 8 blocks of the station into the inventory, or at the feet when it is full; anyone farther away, dead or offline is owed them through `PendingItems`, and one online gets them at once through `TrialFlow.deliverOwed` where it can hand them over (not in an arena, not dead).
- **Q9, the station's condition** (the night sky, the pylons) gates recipes and stage-ups only. Picking, choosing, inserting and removing ignore it.
- **Q10, the bench:** the stage-only tier V fight is checked at the +30 % cap too; the build's fight is checked against the goal and `BUILD_FLOOR` ("Tier bench with the reference build").

Settled while the plan was written:

- **Two kinds of modifier id:** an item's is `Build.modifierId` (`stage_build_<name>`), the player's `Build.playerModifierId` (`stage_build_player_<name>`). `Build.syncPlayer` sets and removes only the second kind.
- **The melee gate:** `Hooks.percent`, `pierce` and `lifesteal` are asked for the player's melee hits alone (`Build.melee`). A side hit, a projectile or magic gets none of the three. (Since D1 for the hits of the player's own weapon, `Build.own`: a melee hit, or an arrow of a Celestial bow or crossbow they shot.)
- **A knockback event is cut once,** by `Hooks.knockback` (Bulwark only from a boss, Firm Stance always). `SafePush.knockback` takes the event as it is left; the victim's factor in `SafePush.of` is for a boss's push that is no knockback event.
- **A respawn forgets a part's state** as a logout does (`Build.forget`). What must outlive a death is a `PlayerStamps` stamp or saved data.
- **A multipart entity is one target:** the marks and the counters compare `Build.whole` (the Ender Dragon for its parts).
- **Side hits and pushes from a hit's own hook wait a tick** (the Storm bolt, the Tide push). A kill inside the target's own `LivingDamageEvent.Post` posts its death twice, and vanilla's knockback, which follows the hit, halves a push.
- **The multitool's II A is "Quick Hands" / "Flinke Hände":** the id `EFFICIENCY` and its lang key stay, but the name of a vanilla enchantment is not used twice.
- **German terms:** "Perk"/"Perks", "Sockel", "Aufwertung" for an upgrade into the next set, "Aufstiegssplitter" (never "Splitter" alone).
- **Perks without a part in `Parts`:** the data-only ones; `HUNTERS_SIGHT` (`client/HuntersSight`) and `DOUBLE_JUMP` (`client/DoubleJumpClient` and the payload), whose key and look need the client; `TUNNELER`, `LUMBERJACK` and `VEIN_FINDER`, which `WeaponAbilities.broke` asks through `MultitoolPerks.moreBlocks`. `Parts.hasBehaviour` is false for all of them.
- **A weapon's own damage** (Star Blade 50 %, Quake 30 %, Whirlwind 60 %) is `CelestialWeapon.damage`: the weapon at its stage, without Sharpness, set bonuses or Strength.

Rulings during execution:

- **B.17:** Roots also halves a boss's push while its wearer sneaks, and `Build.pushFactor` never goes below `PUSH_FACTOR_FLOOR` 0.5: a build weakens a push, it never cancels one. The First Ascendant's pushes on fliers take the factor, and a throw aimed at checked ground checks the cut reach (decision 37).
- **B.18:** Lumberjack never fells what looks built, and every multi-block break skips the blocks vanilla would refuse the player (decision 40).
- **B.19:** a dodge never works against what a warning zone announced, at any height over the zone, until its attack's recovery begins, plus 2 ticks. Frost and Magma answer only blows that landed, no hazard. One dodge covers a boss's same attack run for less than 10 ticks (decision 41).
- **B.20:** a player's push never makes a hit weaker. What flies takes it whole; what walks takes the strongest share with which it comes to rest on safe ground, on top of the motion it has (decision 42).
- **B.21:** the Nebula weapon power blinds the same target once in 5 s at most, 1 s a copy (decision 42).
- **B.22:** a standing torch marks no build for Lumberjack; wall torches and lanterns do (decision 40).
- **B.23:** gear from stage II up has two tooltip pages, the second behind Shift (decision 43).
- **B.24:** the Void Sovereign's chain yank counts as announced, though it strikes outside its ring. A dodge holds for the same attacker of any kind, and nothing is rolled for a blow the hurt cooldown swallows (decision 41).
- **B.25:** perks and sockets have a Codex chapter of their own (`builds`), right after Armor Evolution.
- **B.26:** the armour page's first line carries the hint at Shift, the stage's line its resonance, readiness or ward, so no page without enchantments is taller than 270 pixels in any column of the inventory (decision 43).
- **B.27:** the Ender Colossus's step lands level first, then on a low step up, only then up to 3 blocks lower, and never in or on the tag `unsafe_step` (decision 41).
- **B.28:** a blow in the hurt cooldown that is stronger than the last one is rolled for the Nebula's dodge like any other, once its amount is final. The dodge sets the amount to 0 and never cancels the event (decision 41).
- **B.29:** "at most +30 % against a boss" counts in health lost: `CelestialBoss.finalDamage` applies the build's bonus after armour, and `BossCounters.bossHit` knows nothing of it (decision 44).
- **B.30:** a player as the target meets the same two number limits as a boss, +30 % and 5 % lifesteal, and is no boss otherwise (decision 45).
- **B.14, completed:** the texts of Armorbreaker, Cleaver and the Sentinel's weapon power name what they do to a boss (+2 % damage a stack, +10 %, +5 % a copy), as Execution's does. The tooltip, the station, the Codex and JEI show the same text.
- **B.31:** Air Step is never more dangerous than no perk: any push or hit ends the hover, a hover starts only after a fall the wearer's client has reported, and none starts under Slow Falling (decision 33).
- **Listener order:** two of the mod's listeners on one event at one priority never depend on which runs first, as the jar registers classes in another order than the dev folder (LANE-GUIDE rule 26).
- **Air Step** starts only when the wearer's client itself falls (decision 33; B.31 says how that is known).

### What C2 built

Paths are under `src/main/java/com/celestialascent/` unless they name another root. LANE-GUIDE §3.18 has the surfaces and the rules for using them.

- **Perks, `evolution/perk/`:** `PerkOption`, `PerkChoices` (the value of the component `celestialascent:perks`) and `Perks` (its reads and writes); `PerkKind`, `PerkId` (the 56 perks) and `PerkValues` (their numbers); `Perk` and one class per kind with its perks' behaviour, `HelmetPerks`, `ChestplatePerks`, `LeggingsPerks`, `BootsPerks`, `SwordPerks`, `BattleaxePerks`, `MultitoolPerks`; `DoubleJump` (the payload); `BleedingEffect` and `ArmorBrokenEffect`.
- **Sockets, `evolution/socket/`:** `Sockets` (the component `celestialascent:sockets`), `PowerId` (the 22 powers) and `PowerValues`, `SocketPower`, `ArmorPowers` and `WeaponPowers`.
- **The build, `evolution/build/`:** `BuildTexts` (the perks' and powers' names and texts), `Build` (what a player wears and holds, read fresh for every event; the modifiers, the marks, the caps), `BuildEvents` (the one dispatch), `Hooks` (what a part may implement), `Parts` (the registry), `Hit`, `HitCounter`, `BuildStamps`, `SideHits` (extra hits and their damage type), `Attr` and `Shown` (declared modifiers and shown numbers), `BuildGuards` (crafting repair, anvil, grindstone), `BuildTooltip` (the two pages).
- **The station, `core/station/`:** `StationButtons` (the button ids), `StationEdits` (the server's checks and edits, the splitters' return), `StationLayout` (the screen's geometry), with the tabs, waits and confirms in `StationMenu`, `StationBlockEntity` and `client/StationScreen`. The art is `textures/gui/station_tabs.png` from `tools/art/gen_station_tabs.py`.
- **The client:** `client/HuntersSight`, `client/DoubleJumpClient`, and the refusal box's hook in `ClientSetup`.
- **The mod's first mixins:** `mixin/client/HuntersSightMixin`, `mixin/SureFootingFrictionMixin`, `mixin/SureFootingWebMixin`, in `src/main/resources/celestialascent.mixins.json`. C2 adds no access transformer line: Clear Head refuses the effect in `MobEffectEvent.Applicable` and adds a halved copy.
- **Shared code that grew:** `SafePush` (`factored`, `pull`, `onTop`, `strengthOnTop`, `withoutPush`, `flies`, `gravity`, `unsafe`), `CelestialBoss` (`HIT_CAP`, the build's bonus in `finalDamage`, `zoneCovers`, `attackRun`, `strikeAnnounced`, `flies`), `Telegraph.containsFlat`, `StellarAbilities.blindFor`, `weapons/MultiBreak`, `CelestialWeapon.damage`, `economy/Coins`, `core/Units`.
- **Texts and recipe viewers:** the perks' and powers' names and texts in both languages are in `evolution/build/BuildTexts`, every other C2 text in `datagen/BuildLang.java`; the Codex chapter `builds` in `guide/GuideChapters`; `compat/jei/SocketsCategory`, `SocketsLayout`, `PerkPages` and `StationGuiHandler`.
- **The bench and the showcase:** the reference build in `test/BenchCompat`, its floor and cap checks in `test/AscensionBenchTests`; 90 frames in `Showcase.c2Shots` and `c2Rest`.

### Tests

| Class | Batch | Tests | Task |
|---|---|---|---|
| `BuildDataTests` | `c2_data` | 6 | 2 |
| `CoinsTests` | `c2_coins` | 3 | 3 |
| `BuildTableTests` | `c2_table` | 2 | 4 |
| `BuildTests` | `c2_build` | 4 | 5 |
| `BuildHitTests` | `c2_hits`, `c2_hits_boss` | 4 | 6 |
| `StationMenuTests` | `c2_station` | 6 | 7 |
| `StationUpgradeTests` | `c2_station_upgrade`, `c2_station_upgrade_confirm` | 5 | 8 |
| `StationScreenTests` | `c2_screen` | 1 | 9 |
| `HelmetPerkTests` | `c2_helmet` | 8 | 10 |
| `ChestplatePerkTests` | `c2_chest` | 8 | 11 |
| `LeggingsPerkTests` | `c2_hunting`, `c2_legs` | 8 | 12 |
| `BootsPerkTests` | `c2_boots`, `c2_boots_zenith` | 10 | 13 |
| `SwordPerkTests` | `c2_sword`, `c2_sword_boss` | 8 | 14 |
| `BattleaxePerkTests` | `c2_axe`, `c2_axe_boss` | 8 | 15 |
| `MultitoolPerkTests` | `c2_tool` | 9 | 16 |
| `ArmorPowerTests` | `c2_armor_powers` | 12 | 17 |
| `WeaponPowerTests` | `c2_caps`, `c2_weapon_powers` | 16 | 18 (13), final review (3) |
| `BuildTooltipTests` | `c2_tooltip` | 2 | 19 |
| `BuildCodexTests` | `c2_codex` | 2 | 20 |
| `BuildJeiTests` | `c2_jei` | 1 | 21 |
| `AscensionBenchTests` | `c2_bench_build` | 1 | 22 |

124 new tests: the suite went from 1966 to 2090. The bench grew by 11 (132 to 143), outside the suite (the reference build's fights, `bench_tier_<boss>_build`).

- **What the tests need to know:** the perks and powers that act on a real swing or a crit are tested with `BuildTestKit.swing` and `crit`, which mark the tick as `Player.attack` does; Air Step with `MovingClient`, a player whose own game moves it a round trip away; the +30 % on a real `CelestialBoss` with armour (`BuildHitTests.theBossFactorKeepsUnderItsCaps`, `WeaponPowerTests.aBuildAddsAtMostThirtyPercentOnABoss`) and on a player in netherite (`WeaponPowerTests.aBuildAddsAtMostThirtyPercentOnAPlayer`); the blink's shockwave and the dash's tear as no main target in `HelmetPerkTests.focusEveryFifthHitOnOneTarget` and `SwordPerkTests.starBladeSendsAWaveEveryFourthHit`.
- **Changed, of other parts:**
  - `AscendantTextTests`: the two powers of the First Ascendant's splitter (66 to 68 keys).
  - `AscendedMoveTests`, `EnderColossusTests`, `LastAscensionTests`: a wearer whose build cuts the push (B.17).
  - `GiantMoveTests`, `SentinelConstructTests`, `VoidSovereignTests`: a wearer whose every dodge roll is forced, against announced attacks (B.19, B.24).
  - `TitanStageTests`: a flier takes the tide's push whole (B.20).
  - `WeaponTests`: the 3x3 stops with one use of the tool left.
  - `StageFiveTests`: the set's lines behind Shift, the ward's short form at stage V (B.23, B.26).
  - `TrialMenuTests`: coin amounts in the reader's language.
  - `GuideTests`: lists break between their entries, a number stays with its unit.
  - `AscensionBenchTests`, `BenchCompat`, `BossBench`, `FinaleBenchTests`: the reference build, its floor and its fights.
  - `TideTitanTests`: `tideOrphanedByARealChunkUnload` waits in real time for the chunk system's own threads. It failed now and then on a busy machine.
  - `FontWidths`: the width of the no-break space. `TrialTestKit`: the grid id 182.
- **New for every test:** `TestConnections` lets a test player receive GeckoLib's two animation packets. Without it, a test player that tracks a boss throws on the boss's animation trigger, and whether it tracks one depends on time.

### Notes for D and E

- **D (weapons, bows, shields):** (The bows' and crossbows' three open points below are answered: "D1: Bows and crossbows".)
  - **Ranged weapons are the first thing players ask for, and C2 has no answer for them yet.** Three things are open:
    - A perk list of their own. `PerkKind` has seven kinds, and its texts (each written once, in `BuildTexts`), station rows, Codex headings and JEI pages follow from the kind; the sword's perks (sweep, crit, "every 4th hit") do not fit a bow.
    - Which hits count as the weapon's own. `Build.melee` takes only a `playerAttack` the player deals itself, so an arrow gets no percentage, no pierce and no lifesteal, and `Build.mainTarget` is false for it: none of the on-hit perks and powers acts. A ranged kind needs its own answer in those two methods, and the arrow has to remember the weapon that shot it, since the main hand may have changed when it lands.
    - The sockets' weapon powers on projectiles: whether an arrow brings the bolt, the wave or the blind, and how often. The caps hold either way (+30 % and 5 % lifesteal against a boss or a player, `Build.bossFactor`, `Build.lifestealHeal`). `Hit.source` is there for this: its direct entity is the arrow, and a hook has no other way to see it (no part reads it yet).
  - **The slots:** `Build.SLOTS` is the four armour slots and the main hand. A shield, or anything else held in the off hand, needs a slot there and in the tooltip's count over the cap (`BuildTooltip.overCap`).
  - **A look for sockets on the 3D model** (spec §6.5): `Sockets.of(stack)` gives the boss ids in frame order, and `PowerId.color` the boss's colour. The tooltip's stones are text ("◆"); the mod has no `ClientTooltipComponent`.
  - **A model changes no number:** the stage's values come from `StageValues` and `Weapons.attributes`, a build's from `Build.modifierId` and `Build.playerModifierId`.
- **E (the ports, 2.0.0 on 21 targets: Forge 1.20.1 to 26.2 and NeoForge 1.20.4 to 26.2):**
  - **The components** `celestialascent:perks` and `celestialascent:sockets` are persistent and synced, and are loaded in the mod's constructor. A port keeps their ids and their codecs' fields. `perks` has four fields `ii`, `iii`, `iv`, `v`, each optional; a value without any pick is never stored. `sockets` is a list of at most 3 ids; an unknown one is kept and `Sockets.takeAll` returns it as a splitter. A target without data components (before 1.20.5) keeps both in the stack's NBT, as its port keeps the stage.
  - **The mixins** are this branch's first. Eleven of the 1.1.0 ports already have mixins of their own, for what their loader lacks: every Forge target but 1.21.1, and NeoForge 1.20.4, each in a `celestialascent.mixins.json`. C2's three go into the port's own file beside them.

    | Mixin | Where | What it calls |
    |---|---|---|
    | `client.HuntersSightMixin` | `Minecraft.shouldEntityAppearGlowing`, at `RETURN` (`@ModifyReturnValue`) | `HuntersSight.glows` |
    | `SureFootingFrictionMixin` | the `BlockState.getFriction` call in `LivingEntity.travel` (`@ModifyExpressionValue`) | `BootsPerks.friction` |
    | `SureFootingWebMixin` | the head of `Player.makeStuckInBlock`, cancellable | `BootsPerks.ignoresStuck` |

    Each calls one public static method. A port rewrites the injection point for its Minecraft version and keeps the method, which the GameTests call directly. A new mixin needs a coordinator decision (LANE-GUIDE rule 30).
    - **Names:** NeoForge 21.1 runs on Mojang's names in production, so this branch has no refmap. Forge 1.20.1 and 1.20.4 run on SRG names: their ports have a refmap (MixinGradle in `build.gradle`, `refmap` in the config) and an access transformer in SRG names. The newer Forge ports and NeoForge 1.20.4 have neither.
    - **Registration:** NeoForge 21.1 reads `[[mixins]]` in `neoforge.mods.toml`. Forge reads the jar manifest's `MixinConfigs` attribute, as the ports' build files set it. Forge 1.21.1 has no mixins yet and needs that set up.
    - **MixinExtras** (`@ModifyReturnValue`, `@ModifyExpressionValue`) comes with NeoForge 21.1.219 as 0.5.0, and with the Forge versions the ports of 1.21.10, 1.21.11, 26.1.2 and 26.2 build against. The Forge ports of 1.20.1, 1.20.4, 1.21.1, 1.21.3, 1.21.4, 1.21.5 and 1.21.8 have none: there the mod bundles and starts it, or uses `@Redirect` and `@Inject` instead. The other NeoForge versions are not checked.
    - **Starting a real client is part of every port.** The config says `required: true`, so a wrong injection point or a missing refmap stops the client at its start, and no GameTest sees the client's mixin. Search its log for `Mixin apply failed` and `InvalidInjectionException`.
  - **The payload** `celestialascent:double_jump`, client to server, has no fields; `Net`'s protocol is "9". The server checks everything again (`BootsPerks.doubleJump`). A loader without NeoForge's payload registrar sends it over its own channel.
  - **The station:** `StationMenu.clickMenuButton` takes `StationButtons`' ids, sent with `handleInventoryButtonClick`: 0–2 the tabs, 10–11 the pick, 20–27 a free choice, 30–37 a re-choice, 40–42 an insert, 60 the confirm, 100–207 a removal, 97 ids in use. A removal's id is `100 + ((filled − 1) × 3 + frame) × 12 + boss`: the number of filled sockets the screen saw, the frame, and the boss's place in `BossReference.BOSSES` (11 for any other), so a press made before the last answer came is refused. The menu's `ContainerData` has eight values: progress, its maximum, the condition, why the recipe waits, and the viewer's bank balance in four 16-bit parts. **On Forge 1.20.1 and 1.20.4 (and NeoForge 1.20.4, the same Minecraft) the packet carries the id in one signed byte** (`ServerboundContainerButtonClickPacket`; a `VarInt` in 1.21.1), so the ids above 127, most of the removals, arrive as negative numbers and do nothing. Those targets need a payload of their own for the buttons, or `id & 0xFF` before `StationButtons.decode`.
  - **The screen:** its tabs and its card lie outside the panel, so `StationScreen` overrides `hasClickedOutside` and gives JEI its extra areas (`compat/jei/StationGuiHandler`). JEI's + button works from the Evolve tab only.
  - **The GUI art** is one new texture, `textures/gui/station_tabs.png`; the five station textures and JEI's crop of them are unchanged. The two effect icons come from `tools/art/gen_effects.py`.
  - **NeoForge events new to the mod with C2:** `GetEnchantmentLevelEvent`, `PlayerEvent.BreakSpeed`, `AttackEntityEvent`, `LivingEquipmentChangeEvent`, `LivingEvent.LivingJumpEvent`, `MobEffectEvent.Added` and `Applicable`, `AnvilUpdateEvent`, `GrindstoneEvent.OnPlaceItem`, and on the client `ClientChatReceivedEvent.System` (the station's refusal box, `ClientSetup`) and `ClientTickEvent.Pre`. Forge 26.1.2 and 26.2 have `SystemMessageReceivedEvent` in the place of `ClientChatReceivedEvent.System`. Forge has no `BlockDropsEvent`, and from 1.21.1 on no `ItemAttributeModifierEvent` that works; the ports already work around both for 1.1.0, and C2's `BuildEvents` needs both again. Forge has no `GetEnchantmentLevelEvent`. On 1.20.1 and 1.20.4 the multitool can override `IForgeItem.getEnchantmentLevel` for Fortune's Favor; from 1.21.1 on Forge has neither, so it takes a mixin or a loot modifier there. Forge and NeoForge 1.20.4 have no `EntityInvulnerabilityCheckEvent` and no `LivingIncomingDamageEvent` either: C2's dodge, ward, bonus and pierce go where those ports already put what 1.1.0 does in the two events.
  - **Order within an event matters,** whatever the loader calls its priorities; each listener's javadoc in `BuildEvents` gives its reason. Among them: the build's bonus and pierce at HIGH, before the flat additions at NORMAL (the Tide weapon's +2); the player's knockback hooks at HIGH, before `BossKnockback` (LOWEST) turns the rest into motion; the ward at NORMAL; `BuildEvents.invulnerable` at LOW, after the worn set's own immunity; `BuildEvents.dodgeInCooldown` as the first line of `AscendantAbilities.seals`; `WeaponAbilities.broke` at LOW, after a protection's refusal.
  - **Data:** the damage type `build_side_hit` with its three tags, the block tag `unsafe_step`, the effects `bleeding` and `armor_broken`, and three attachments that are never saved: `bleeding_wound`, `colossus_dodges`, `nebula_blinded`.
  - **Access transformer:** C2 adds no line.

### Known limits

- **Hunter's Sight** is a glow on the wearer's own client. Nobody else sees it, and the server marks nothing.
- **The bench underestimates a real build** ("Tier bench with the reference build"): it lands no crits and no sweeps, so Headhunter, Keen Edge, Quake, Scythe and Whirlwind never act there. It also heals its attackers every tick, so Titan Heart is always on. The +30 % cap holds either way.
- **Fortune's Favor** adds its level to every Fortune query of the multitool, as `GetEnchantmentLevelEvent` does not say what the level is for. Only block loot reads Fortune.
- **What the server decides comes a round trip late:** Air Step, Double Jump and the conditional speeds (Charge, Nimble, Hunting Fever). An Air Step hover sits lower the slower the connection is, and a push that ends it reaches the wearer's client a round trip later, after it has moved on (decision 33).
- **The Tide push's simulation** leaves out Levitation, cobwebs, ladders, spiders that climb a wall, other entities in the way, and slime's own brake on what hardly bounces any more (decision 42).
- **A boss's push under a low roof:** `SafePush.safeGround` looks for ground from two blocks over the landing height, so it takes a roof two blocks high over a gap for ground. That concerns the pushes of bosses alone (a player's looks from the feet down), and no arena of the mod has such a roof.
- **A dodged blow in the hurt cooldown** (ruling B.28) still sets off the worn set's `ArmorAbility.onHurt`, since that runs before the blow's amount is final. A blow the cooldown swallows has always done the same.
- **An upgrade's confirm** is kept in memory only. After a restart or a chunk's unload the upgrade waits for a new one; nothing has left the piece.
- **A machine's fake player** has no build: no perk or power acts for it, except Fortune's Favor, which belongs to the stack.
- **A part's per-player state** (Focus's and Star Blade's counts, Armorbreaker's stacks on a boss, the short windows) starts over at a respawn and at a logout. The cooldowns kept as `PlayerStamps` outlive a death.
- **Firm Stance and Roots at full knockback resistance:** a full set at stage V has a resistance of 1 and takes no vanilla knockback anyway, so there both act through `Build.pushFactor` alone.
- **The Ascendant set ignites** whatever its wearer hits, side hits included (`AscendantAbilities`, since C1), so a perk's extra hit sets its target on fire too.
- **The tooltip of gear with four enchantments** may be taller than the screen when the piece lies in the middle columns of the inventory (up to 305 of 270 pixels in German), and so may its page behind Shift (decision 43).
- **The older showcase frames** `gui_<station>` show the station screens as they were before the tabs.
- **A rollback to preview14 or earlier** takes the perks and the sockets off every piece when the world loads, and the splitters in the sockets are lost with them: the components are unknown there. The piece itself stays, with its stage, name and enchantments; the log says "Tried to load invalid item" for it. Only what lies in a Trial's stash (`TrialStash`: a player who died in a run and has not respawned yet) is lost whole, as its codec reads such a stack as an empty slot.
- **Client and server need the same preview** from this one on: the network protocol went from 8 to 9.

### Runs

- **The full suite:** three full runs of every test on the closed tree (`da634c72`), each "2090 passed of 2090 kept" (1966 and the 124 new tests). One ran in a single server (13.7 minutes, 821 s of wall time): only that shows a batch that leaves something behind for a later one. Two ran in parts (`suite_par.py`: 8 servers at once, each batch in exactly one of them; 2.9 and 2.9 minutes, 174 and 172 s): only separate servers show a test that leans on an earlier batch. Both ran while the single server was still at work.
- **The final review** of the whole of C2 found one important point (a build had no caps against players, ruling B.30); its fixes and those of Task 24's review (B.31) are in `da634c72`, with three tests of their own. A review of that commit found nothing more.
- **runData** left the tree clean.
- **Encodings:** every text file C2 changed (178 files, `git diff --name-only 44ba2ecc HEAD`) decodes as strict UTF-8, with no byte order mark and no U+FFFD. No working copy mixes line endings, and no committed blob has a CR.
- **The art:** the byte proof, chained (`regen_all.sh`, its 18 generators each `exit 0`, the effect icons' `gen_effects.py` among them, then runData), left all 1373 hashed files identical. The stage proof passed for all five sets (28 checks) against C1's pre-art bases (titan `e1b91112`, imperial `ecc9c807`, stellar `242f5be5`, void `300d8710`, ascendant `84fe8330`): C2 changed no armour art. 150 plane face pairs, none one-sided; the armour validator and `build_all.validate()` clean. Of the mod's own assets C2 changed or added only `textures/gui/station_tabs.png`, `textures/mob_effect/armor_broken.png`, `textures/mob_effect/bleeding.png`.
- **The commits:** the plan commit `77c845d0` and 52 commits after it, this one included, every one by Bleron, each with its trailer (`t25/commits.txt`).
- **The preview jar:** `./gradlew jar -Pmod_version=2.0.0-preview15` built `build/libs/celestialascent-2.0.0-preview15.jar` (18,361,108 bytes; its `neoforge.mods.toml` says version 2.0.0-preview15 and names `celestialascent.mixins.json`). It was copied to `C:\modwork\ca_feature\preview\` with its notes for the user (`celestialascent-2.0.0-preview15-notes.md`: the perks, the sockets, the limits against bosses and players, what changed for existing gear, and that a rollback to preview14 takes the perks, the sockets and the splitters in them off every piece while the piece stays). `gradle.properties` is unchanged, and the jar is installed nowhere but in the scratch server below.
- **A start with the finished jar** outside the development setup: a scratch NeoForge 21.1.219 server from the official installer, with this jar and GeckoLib 4.9.3 alone, came up (`Done (4.928s)!`) without one line at ERROR. Its debug log shows both common mixins going in (`SureFootingWebMixin` into `Player`, `SureFootingFrictionMixin` into `LivingEntity`). A Void sword at stage III, summoned as an item with two perks and a splitter in its socket, read back whole (`/data get entity`); a Sun Herald was summoned and killed; `stop` ended the server with exit code 0. The rollback was tried on copies of that world: preview14 keeps every piece with its stage, name and enchantments and takes off its perks and sockets, in a chest, a shulker box and a bundle alike; under preview13 stages IV and V fall back to stage I. The client's mixin (`HuntersSightMixin`) ran only in the development client so far.

## D1: Bows and crossbows (the arsenal, part one)

Plan: `docs/superpowers/plans/2026-12-27-arsenal-d1-ranged.md`. Spec: `docs/superpowers/specs/2026-12-27-arsenal-d1-ranged-design.md` (§2 the numbers, §7.2 the bench).

### What D1 built

Paths are under `src/main/java/com/celestialascent/` unless they name another root. LANE-GUIDE §3.19 has the surfaces and the rules for using them.

- **The ten items,** `<set>_bow` and `<set>_crossbow` (25 weapons now): `weapons/ranged/` with `CelestialBowItem`, `CelestialCrossbowItem`, `RangedValues` (the numbers), `Shot` (what an arrow remembers), `ShotDamage` (its damage at the impact), `RangedAbilities` (the set abilities on arrows, the Ender Arrow), `ArrowMotion` (the payload for fast arrows).
- **Perks:** `evolution/perk/BowPerks` and `CrossbowPerks`, two kinds and 16 perks more (72 in nine kinds). `Hooks` got `shot` and `arrowSpeed`, `Build` got `of(player, source)` and `own`.
- **Two mixins more** (five now): `mixin/CrossbowChargeMixin`, how long a crossbow loads, and `mixin/CrossbowShotMixin`, that a bolt of ours came from a crossbow.
- **The look:** `tools/art/weapons3d/` writes 450 geometry files, 50 textures and 90 icon files; `client/RangedLook` (draw and load states, zoom, the hands), `client/WeaponGlow` (the render type of what glows), `client/GlowLayer` (the same strength for armour and creatures), `client/SkyRenderer` (the star skies under a shader pack).
- **Data:** the loot condition `not_a_shot`, the enchantment tag `exclusive_set/celestial_bane`, the attachments `shot` (saved with the arrow), `shot_stack` and `arrow_flew` (not saved).
- **The network protocol** went from 9 to 10 with `arrow_motion`: client and server need the same preview.

### The decisions and their numbers

**Items.**

- **Damage of a full shot:** the set's sword at the same stage ×1.45 for an arrow (a half up), ×2 for a bolt.

  | Set | Arrow, I to V | Bolt, I to V |
  |---|---|---|
  | Titan | 13, 15, 16, 17, 19 | 18, 20, 22, 24, 26 |
  | Imperial | 15, 16, 17, 20, 23 | 20, 22, 24, 28, 32 |
  | Stellar | 16, 17, 19, 22, 23 | 22, 24, 26, 30, 32 |
  | Void | 17, 19, 20, 23, 25 | 24, 26, 28, 32, 34 |
  | Ascendant | 20, 22, 23, 25, 26 | 28, 30, 32, 34, 36 |
- **A fixed number:** no random crit, no loss over distance, none more for a faster arrow. Rounded once, at least 1. A bow drawn in part deals vanilla's share of it.
- **Draw 20 ticks, load 30** (vanilla's crossbow 25); Quick Charge I, II, III: 27, 25, 22. The mod's bonuses to attack speed count: in the Ascendant armour 16 and 24. The shortest load is 17 (with Quick Charge III and Quick Crank).
- **Walking while drawing a bow:** 60 % of the speed in every direction (vanilla 20 %). Loading a crossbow: vanilla's 20 %.
- **The gap** between two bolts of loaded crossbows: 15 ticks for a player, whichever of ours they carry.
- **A bolt deals 75 % to a player.** An arrow deals its full damage.
- **Power** is +1 a level. **Every other damage enchantment** is what it adds to a sword's hit, by the same ×1.45 and ×2 (Celestial Bane V: +18 and +25). Celestial Bane and Power exclude each other.
- **The mod's bonuses to attack damage** count: a flat one by the same factors (the Ascendant set's +6), a percentage as it is (a constellation's +5 %). Strength does not, as in vanilla.
- **Multishot's outer bolts** deal the full damage, but call no ability, perk or power that waits for a main target.
- **Only a player's arrow is a shot.** A mob's deals vanilla's damage. One that sticks, bounces off or gets another owner is vanilla's from then on.
- **A raised ward** sends an arrow back at vanilla's damage and at most 3.15 blocks a tick.
- **Wear:** the bows and crossbows wear as vanilla's do; the Ascendant ones never. The older gear made at a station still does not (whether it shall is open).
- **Repair:** the grid and the grindstone refuse a piece with an element or resonance, the anvil an evolved one in its right slot ("Changed for existing gear" of C2).
- **Vanilla's advancements** count them as a bow and a crossbow, those for kills with a crossbow too ("Who's the Pillager Now?", "Two Birds, One Arrow", "Arbalistic"). "Ol' Betsy" does not (known limits).
- **A rocket already loaded** in the vanilla crossbow is shot once after the Titan Forge; ours load none.

**Set abilities,** the sword's values of the stage unless a number says otherwise.

- **Titan:** Frost slows for 60 to 140 ticks. Tide deals +2 to a wet target and pushes. Storm arcs in 20 % of the hits, to 2 to 6 targets for 30 to 70 %. Magma burns for 4 to 12 s.
- **Imperial, the Ender Arrow:** a full shot reaches 24, 32, 40, 48, 56 blocks at once, every 160, 140, 120, 100, 85 ticks. The timer is its own, not the Ender Strike's.
- **Stellar, the falling star:** every full shot's hit, at most one in 60 ticks (one timer with the sword's), 4 to 12 damage within 2 blocks, at night or in the Fallen Stars.
- **Void:** ignores 20, 30, 40, 45, 50 % of the armour; heals half of the sword's 5, 8, 12, 14, 16 % of the damage, since an archer stands in safety.
- **Ascendant:** Frost, Magma, the Ender Arrow, the star at any time of day, and Void.

**Perks** (`PerkValues`; the +30 % cap against a boss and a player covers all of them).

| Stage | Bow A | Bow B | Crossbow A | Crossbow B |
|---|---|---|---|---|
| II | Taut String: +5 % | Light Step: full walking speed while drawing | Heavy Bolt: +5 % | Quick Crank: loads 5 % faster, at least a tick |
| III | Eagle Eye: +1 % a block, at most +15 % | Swift Escape: +15 % speed for 40 ticks | Armor Piercer: ignores 10 % of the armour | Nail Bolt: 20 ticks, the same monster every 100 |
| IV | Volley: every 4th full shot two more arrows, 10 degrees to each side, 50 % each | Gale Arrow: ×1.5 speed | Blast Bolt: 35 % within 2.5 blocks | Running Reload: full walking speed while loading |
| V | Comet Arrow: every 5th full hit 60 % within 3 blocks | Skyhunter: 80 % less gravity for up to 40 ticks | Siege Bolt: +25 % sneaking | Cover: 20 % less damage while loading |

- **The share of a burst** (Comet Arrow, Blast Bolt) is of the weapon's damage, not of the hit's.
- **The hit that nails** does not push the monster it nails: neither its knockback, nor a Tide splitter, nor the falling star it calls. Any other hit or star does, and the star pushes everybody else. A monster that flies is pushed as always, and a boss, a realm seal or a player is never nailed.
- **Cover** adds up with the other wards.

**Sockets.**

- **C2's values, stacking and caps** hold for arrows. One main target a shot: the first creature its own arrow hurts.
- **The Ender Colossus's splitter** gives a bow or crossbow +10 % arrow speed a copy instead of reach.
- **The Tide splitter** on a player adds its 0.3 a copy inside the arrow's own knockback, less for Punch.
- **From the off hand** the armour's perks and powers act, the weapon's own do not.
- **Headhunter and lifesteal** do not count for arrows: every full shot would be a crit, and an archer stands in safety.
- **A punch with a bow or crossbow** counts for no weapon.

**Resonance and gear score.**

- **A kill feeds the very stack that shot,** else its best match: main hand, off hand, inventory. What the arrow set off counts as its kill. A boss's kill feeds the held weapon.
- **The gear score** counts a bow or crossbow on the hotbar or in the off hand with what it deals a second at stage I, without perks and sockets.

**Changed for the older parts.**

- **The First Ascendant's riposte** answers who strikes him in its 30 ticks. It still refuses every hit of a player, but no longer answers what an earlier one left behind: a falling star (a weapon's or the Stellar armour's), Bleed and every other side hit, Thorns. A projectile counts by when it was loosed, not by when it lands, so an archer has the same 8 ticks to stop as a swordsman. Everything else is a blow: a mace, another mod's weapon or spell, the player's own ability.

**The look.**

- **Budget** of a state, body and glow together: 125 elements and 650 faces (stages I to IV), 140 and 720 (V).
- **Cost:** 1.9 MB in the jar (the PNGs with a palette, the geometry without the parts' names; 2.2 MB before that), about 52 MB of memory, under 2 ms a frame with twenty stage V crossbows in view.
- **The glow under a shader pack:** the pack's entity shader and, over it, its emissive one at 35 %. By day the elements can be told apart, at night they still glow.
- **Armour, bosses and minions** glow the same way (`client/GlowLayer`): GeckoLib's own layer adds the pack's light at full strength, so they burned out to white, and free parts were see-through. Two passes instead of one over a model that glows, only while a pack is on; without one nothing changes. Glowing pixels burnt to white, with BSL by day:

  | | Before | At 35 % |
  |---|---|---|
  | The five armour sets | 70 % | 46 % |
  | Frost Titan | 60 % | 27 % |
  | Void Sovereign | 41 % | 7 % |
  | First Ascendant, as a knight | 71 % | 57 % |
  | First Ascendant, ascended | 72 % | 30 % |
  | Minions | 23 % | 6 % |
- **The star field** is left out under packs that would paint it solid (Known limits).
- **The scenes for the gallery** are steps of the showcase (`client/RangedGallery`, filter `d1_(row|stages|draw|worn|ability|perk|boss|text)_.*`): 37 frames in the mod's own places, drawn at 3840x2160 and halved, the texts in German at 1920x1080. Four more with BSL (two by day, two at night) were taken with temporary steps and are not in the code.

### The ranged bench

How fast the bow and the crossbow of a set kill a boss beside the set's sword (`RangedBenchTests`, in `BossBench`'s fights):

```
./gradlew runGameTestServer -Pbench -PtestOnly='^bench_ranged_'
```

- 30 tests, `bench_ranged_<boss>_<row>`: three bosses, one of each armour class, ten rows each. A test fights the row with the
  sword, then the bow, then the crossbow, as many fights each as the boss has in the other benches (5, the Ender Colossus 49).
  The tables below are one run on one server (26 minutes).
- One line a weapon in the log, `[BenchRanged]`: `share` is the sword's median over the weapon's, `shareCrit` the same against
  a sword with 30 % critical hits, `shareRate` the ratio of the health taken a tick with the healed part (no luck of a fight's
  heals in it; it is never more than 2.3 points from `share`), `paused` the ticks a shot waited for a raised ward, `missed` the
  shots whose own arrow did not hurt the boss, `netHeld` what the safety net held back.
- In the suite stand three tests of it (batch `d1_ranged_bench`, 2 seconds): its arithmetic, its archer, and the pairs of perks below.
- The bench now has 173 tests (143 and these 30). `BossBench` got one opening for it, `BossBench.Attack`: the ticks between two
  hits, when an attacker waits, what a hit is. The sword's answers are its defaults.
- **The older sword rows are as they were.** The tier bench, its build fights and B1's Standard solo fights (66 tests, 1122
  fights, over four servers), twice with the old code and twice with the new: the two old runs agree with each other in 1087
  fights to the last field, an old one with a new one in 1079 to 1094, the two new ones in 1074. What differs is what differs
  between two runs of the same code ("Repeatability").

**For whom the numbers hold.** The share depends on the sword it is set against:

| Against a sword that | Bow | Crossbow |
|---|---|---|
| never crits (what the goals of spec §7.2 mean), mean over the set's own armour | **91 %** | **94 %** |
| crits on 30 % of its hits, the same rows | **77 %** | **79 %** |
| never crits and has the perks Edge and Keen Edge, the highest row without enchantments (Frost Titan V, build) | 98.5 % | **113 %** |

- A real sword player lands between the first two lines: some of the swings are jump crits, never all.
- The third line is a sword built for crits that lands none: Keen Edge gives nothing to a plain hit. The same rows with it: crossbow 113 % (Frost Titan), 111 % (Ender Colossus), 87 % (Void Sovereign); with enchantments 119 %, 107 % and 94 %. The bench's sword has the perks that are worth most to it, Flow and Bleed, and against that one the crossbow's highest rows are 104 % and, with enchantments, 110 %.
- So in these fights the crossbow is never ahead of the best sword build by more than a tenth, and a sword with 30 % crits is ahead of both weapons in every row.

**Setup.**

- **One gear for the three weapons of a row:** the same armour, and all three on the hotbar, the one in use selected, so the
  boss's gear scaling is the same (a test fails if it is not). Standard, solo, no crits, the bosses at tier I for stage I and at tier V
  for stage V.
- **The gear:** Frost Titan: Titan armour and weapons of tide, his neutral element, at stage I too. Ender Colossus: his reference
  row (Titan, frost weapons). Void Sovereign: his reference row (Stellar). *Ascendant V*: Ascendant weapons in the full
  Ascendant armour, against each of the three. The armour keeps its Protection IV.
- **The shot** is a real one: drawn or loaded and shot through the item, then every arrow that left flies into the boss with
  vanilla's own tick. Nothing about its damage is the bench's.
- **The pace:** what the item takes to draw or load, and 2 ticks (bow) or 3 (crossbow) more to let go and press again: spec
  §2.1's 22 and 33. The bench shoots at that pace even into the boss's hurt cooldown (an Ascendant shot's falling star starts
  one); the sword waits for its end, as before. The gap of 15 ticks between two bolts never comes into play.

  | Gear | Sword | Bow (draw) | Crossbow (load) |
  |---|---|---|---|
  | plain | 13 | 22 (20) | 33 (30) |
  | Quick Charge III | | | 25 (22) |
  | Flow / Quick Crank | 12 | | 31 (28) |
  | Quick Charge III and Quick Crank | | | 24 (21) |
  | Ascendant armour | 10 | 18 (16) | 27 (24) |
  | Ascendant armour and Quick Crank | 10 | | 26 (23) |
  | Ascendant armour, Quick Charge III, without and with Quick Crank | | | 21 (18), 20 (17) |
- **A build:** the armour's reference build (C2) and, on the weapon, three First Ascendant splitters and the perks that are
  worth most against a boss: sword Flow, Bleed, Execution, Star Blade; bow Taut String, Eagle Eye (from 10 blocks), Volley, Comet Arrow;
  crossbow Quick Crank, Armor Piercer, Blast Bolt, Siege Bolt (sneaking). All three reach the +30 % a boss takes at most, so
  Flow and Quick Crank, which are speed and stand outside it, are worth more than the 5 % of Edge and Heavy Bolt. With Edge and Keen Edge in place of
  Flow and Bleed the sword's stage V build fights last 7 to 11 % longer.
- **The sword with crits** is worked out, not fought: 70 % plain hits and 30 % at x1.5 of the attack damage (not of
  Sharpness), each behind the boss's 8 % cap and armour, as the fight's boss has them.

**The goal rows,** without enchantments (ticks the boss could be hurt until it died, medians; *Share* is the speed against the
sword that never crits, which is what the goals of spec §7.2 mean; *crits* against the one with 30 %; *Held back* is what the
safety net kept of the boss's health):

| Boss | Row | Sword | Bow | Share | Crossbow | Share | Bow, crits | Crossbow, crits | Held back (sword / bow / crossbow) |
|---|---|---|---|---|---|---|---|---|---|
| Frost Titan | I | 1030 | 1103 | **93.4 %** | 1059 | **97.3 %** | 78.3 % | 81.6 % | - |
| Ender Colossus | I | 5247 | 5393 | **97.3 %** | 5085 | **103.2 %** | 80.1 % | 85.0 % | - |
| Void Sovereign | I | 11716 | 13621 | **86.0 %** | 14853 | **78.9 %** | 74.8 % | 68.6 % | - |
| Frost Titan | V | 1173 | 1191 | **98.5 %** | 1158 | **101.3 %** | 81.6 % | 83.9 % | - |
| Ender Colossus | V | 6804 | 6977 | **97.5 %** | 6735 | **101.0 %** | 80.6 % | 83.5 % | - |
| Void Sovereign | V | 14281 | 16393 | **87.1 %** | 17493 | **81.6 %** | 75.8 % | 71.0 % | - |
| Frost Titan | V, build | 843 | 905 | **93.1 %** | 809 | **104.2 %** | 77.2 % | 86.3 % | - |
| Ender Colossus | V, build | 4539 | 5151 | **88.1 %** | 4560 | **99.5 %** | 72.8 % | 82.3 % | - |
| Void Sovereign | V, build | 10306 | 12675 | **81.3 %** | 12620 | **81.7 %** | 70.7 % | 71.0 % | - |
| Frost Titan | Ascendant V | 413 | 481 | **85.9 %** | 462 | **89.4 %** | 72.3 % | 75.3 % | - |
| Ender Colossus | Ascendant V | 1403 | 1515 | **92.6 %** | 1525 | **92.0 %** | 79.2 % | 78.7 % | 11 % / 4 % / 8 % |
| Void Sovereign | Ascendant V | 4113 | 4847 | **84.9 %** | 4981 | **82.6 %** | 73.8 % | 71.8 % | - |
| Frost Titan | Ascendant V, build | 333 | 363 | **91.7 %** | 325 | **102.5 %** | 77.2 % | 86.3 % | 4 % / 0 % / 0 % |
| Ender Colossus | Ascendant V, build | 1353 | 1461 | **92.6 %** | 1381 | **98.0 %** | 79.2 % | 83.8 % | 38 % / 29 % / 32 % |
| Void Sovereign | Ascendant V, build | 3653 | 3945 | **92.6 %** | 3877 | **94.2 %** | 80.5 % | 81.9 % | 13 % / 3 % / 4 % |

| Goal | Bow | Crossbow | |
|---|---|---|---|
| Own set (I, V, V with a build): each row 75 to 105 %, mean 80 to 95 % | 81 to 98 %, mean 91.4 % | 79 to 104 %, mean 94.3 % | met |
| Full Ascendant armour: at least 75 % | 85 to 93 %, mean 90.1 % | 83 to 102 %, mean 93.1 % | met |
| For information, against 30 % crits: own set | 71 to 82 %, mean 76.9 % | 69 to 86 %, mean 79.2 % | |
| For information, against 30 % crits: Ascendant armour | 72 to 80 %, mean 77.0 % | 72 to 86 %, mean 79.6 % | |

**Against the calculation** (spec §2.1, at the bench's 13 ticks a sword hit): the Frost Titan's rows and the Ender Colossus's at
stage I come out within 4 points of it. The Colossus at tier V and the Void Sovereign come out lower, up to 50 points: they have
more than the 1024 health the attribute holds, so the boss divides every hit (`damageScale`) before its armour sees it. Behind
25 armour the smaller hits then all lose the same four fifths, and what is left is the plain ratio of the numbers: 16 against 11
at 22 and 13 ticks is 86 %, 22 against 11 at 33 and 13 is 79 %. A big hit's advantage behind armour is one of the smaller bosses.

**With enchantments** (Sharpness IV or V on the sword, as in the reference rows, as much Power on the bow, Quick Charge III on
the crossbow; no goal of its own):

| Boss | Row | Sword | Bow | Share | Crossbow | Share | Bow, crits | Crossbow, crits | Held back (sword / bow / crossbow) |
|---|---|---|---|---|---|---|---|---|---|
| Frost Titan | I | 796 | 795 | **100.1 %** | 853 | **93.3 %** | 86.7 % | 80.8 % | - |
| Ender Colossus | I | 3457 | 3281 | **105.4 %** | 3728 | **92.7 %** | 90.3 % | 79.5 % | - |
| Void Sovereign | I | 9207 | 10343 | **89.0 %** | 11228 | **82.0 %** | 79.6 % | 73.4 % | - |
| Frost Titan | V | 978 | 949 | **103.1 %** | 928 | **105.4 %** | 87.6 % | 89.5 % | - |
| Ender Colossus | V | 5024 | 4755 | **105.7 %** | 4822 | **104.2 %** | 89.9 % | 88.7 % | - |
| Void Sovereign | V | 12035 | 13467 | **89.4 %** | 13403 | **89.8 %** | 79.3 % | 79.7 % | - |
| Frost Titan | V, build | 687 | 707 | **97.2 %** | 627 | **109.6 %** | 82.6 % | 93.1 % | - |
| Ender Colossus | V, build | 3441 | 3589 | **95.9 %** | 3483 | **98.8 %** | 81.6 % | 84.1 % | - |
| Void Sovereign | V, build | 8667 | 10409 | **83.3 %** | 9891 | **87.6 %** | 73.9 % | 77.8 % | - |
| Frost Titan | Ascendant V | 413 | 473 | **87.3 %** | 401 | **103.0 %** | 74.7 % | 88.1 % | - |
| Ender Colossus | Ascendant V | 1403 | 1515 | **92.6 %** | 1452 | **96.6 %** | 80.5 % | 84.0 % | 13 % / 8 % / 18 % |
| Void Sovereign | Ascendant V | 4023 | 4665 | **86.2 %** | 4255 | **94.5 %** | 76.1 % | 83.4 % | - |
| Frost Titan | Ascendant V, build | 333 | 345 | **96.5 %** | 303 | **109.9 %** | 82.6 % | 94.0 % | 6 % / 0 % / 7 % |
| Ender Colossus | Ascendant V, build | 1343 | 1461 | **91.9 %** | 1323 | **101.5 %** | 80.0 % | 88.3 % | 40 % / 34 % / 46 % |
| Void Sovereign | Ascendant V, build | 3653 | 3927 | **93.0 %** | 3623 | **100.8 %** | 82.1 % | 89.0 % | 16 % / 7 % / 14 % |

- Own set: bow 83 to 106 %, mean 96.6 %; crossbow 82 to 110 %, mean 95.9 %. Ascendant armour: bow 86 to 96 %, mean 91.2 %; crossbow 94 to 110 %, mean 101.0 %.
- Over 105 %: Ender Colossus V, bow 105.7 %; Frost Titan V, build, crossbow 109.6 %; Frost Titan V, crossbow 105.4 %; Frost Titan Ascendant V, build, crossbow 109.9 %; Ender Colossus I, bow 105.4 %. Against a sword with 30 % crits none of them is above 95 %.
- No shot waited for a ward in any of the fights (`paused=0`): the archer stands where the sword does. 2 of
  187 718 shots did not hurt the boss.

**The pairs of perks** (`noPerkOfAPairIsFarBetterEverywhere`, in the suite): a Titan weapon at stage V with one perk, 20 full
shots over about ten blocks, the arrows really flown; damage a tick against its partner's. No perk may be more than 1.6 times as
good as the other both on one boss and on a group of five monsters.

| Weapon, stage | A against B | One boss | Five monsters |
|---|---|---|---|
| Bow II | Taut String, Light Step | x1.05 | x1.05 |
| Bow III | Eagle Eye, Swift Escape | x1.10 | x1.10 |
| Bow IV | Volley, Gale Arrow | x1.00 | x1.26 |
| Bow V | Comet Arrow, Skyhunter | x1.00 | x1.48 |
| Crossbow II | Heavy Bolt, Quick Crank | x0.99 | x0.99 |
| Crossbow III | Armor Piercer, Nail Bolt | x1.10 | x1.00 |
| Crossbow IV | Blast Bolt, Running Reload | x1.00 | x2.40 |
| Crossbow V | Siege Bolt, Cover | x1.25 | x1.25 |

Volley's x1.26 is two half shots on every fourth, each on a neighbour (half of 19 is rounded up to 10). On a single target its two arrows deal
nothing: they meet it in the hurt cooldown of the shot's own.

Comet Arrow's and Blast Bolt's x1.48 and x2.40 are those of a weapon without enchantments and without the Ascendant armour. A
burst does not grow with either while the shot does: an Ascendant V bow and crossbow in that armour come to x1.36 and x2.05
(worked out).

### Known limits

- **The bench's sword** swings every 13 ticks, a real player's every 12: against that one every share without a speed bonus is about a
  thirteenth lower. A sword player also has to leave the boss for its attacks, which an archer need not. Neither is in the numbers.
- **The falling star** of an Ascendant weapon comes with a full shot, but with a sword only from a critical hit. So the
  Ascendant rows give the bow and the crossbow their stars and the sword none, not even in the column with crits. A Stellar
  weapon's star needs the night and stands in no row.
- **The safety net** holds back a part of the boss's health where the gear is far above its boss (*Held back*). It slows the fastest weapon most, so
  those shares lie nearer to 100 % than the weapons do.
- **Far fights are not measured.** Beyond 12 blocks a boss closes in or raises its ward, at most 60 of every 260 ticks, so an
  archer loses at most 23 % of the shots there.
- **Volley is a perk for groups:** 0 % on a single target, half a shot on each neighbour it hits.
- **A player in unenchanted netherite dies from one hit** of an Ascendant V arrow, bolt or jump crit alike, if the attacker wears the
  Ascendant armour. What it deals behind the armour (20 health):

  | Ascendant V | No build | Full build | Full build, against Protection IV |
  |---|---|---|---|
  | Arrow, Power V | 30.4 | 42.0 | 15.1 |
  | Bolt, at 75 % | 26.8 | 36.8 | 13.3 |
  | Sword, jump crit, Sharpness V | 29.5 | 40.7 | 14.7 |

  The rule that holds: nobody with Protection IV dies in one hit. 15.1 was the most in what was run (netherite, the Titan and the
  Ascendant set at V).
- **An older version of the mod** (2.0.0-preview15, 1.1.0) does not know these items: a world opened with it loses its bows and
  crossbows, also those forged from a vanilla one. That is how the game treats an unknown item (its log: "Tried to load invalid
  item"). Tried with preview15 on the finished jar's world: only the bows and crossbows were gone, from a chest and out of a
  shulker box; the box kept its other items, and every other piece its stage, perks, sockets, name and enchantments.
- **Damage enchantments of other mods that roll a random number** are rolled more than once for a shot: `ShotDamage` asks for
  what they add, then vanilla's arrow does. The hit can come out a little beside the number the first roll gave.
- **Vanilla's advancement "Ol' Betsy"** (shoot a crossbow) asks for vanilla's own crossbow, so ours do not earn it.
- **A nailed monster's mount** walks on, and carries its nailed rider with it: the nail holds the one the bolt hit.
- **A bolt faster than 3.9 blocks a tick that pierces somebody** flies on more slowly on the client's screen than on the server, since vanilla cuts its motion again there. What it hits is the server's.
- **If the shooter is in another dimension** when the arrow hits, only Frost and Magma act: no arc, healing, push or star.
- **After a restart** an arrow still in the air no longer knows its very stack; the best match gets the resonance.
- **Under a shader pack** (Iris 1.8.12 on 1.21.1; the weapons seen with BSL, Complementary and E-LITE, the star field with thirteen packs):
  - Up to Iris 1.8.8, and with Oculus by its code, the glow is one pass instead of two: it glows, but by day a free-standing crystal takes on the colour of what is behind it.
  - Armour and creatures do not have that difference. They were tried with BSL and Complementary only. The Ascendant halo and the Stellar crown stay pale with BSL.
  - E-LITE ignores the 35 %: glowing parts are white there. The Ascendant crossbow stays pale by day under BSL, as its texture is nearly white.
  - No star field with Solas, Prismarine, UShader, iterationT and Erbium, which paint their own sky; with Solas, UShader and Erbium no constellations either. Seraphic and Skygleam turn the pink nebula red.
  - The Abyss is nearly black under Complementary, as it was before D1.
  - Under BSL rain and blizzard (boss effects) are faint at night, and the orange warning cone looks yellow.

### Tests

| Class | Batch | Tests |
|---|---|---|
| `RangedItemTests` | `d1_items` | 15 |
| `ShotTests` | `d1_shot`, `d1_shot_boss` | 26 |
| `ShotEnchantTests` | `d1_enchant`, `d1_enchant_boss` | 7 |
| `RangedAbilityTests` | `d1_abilities`, `d1_abilities_allies`, `d1_abilities_boss` | 32 |
| `RangedBuildTests` | `d1_build`, `d1_build_boss` | 17 |
| `BowPerkTests` | `d1_bow`, `d1_bow_boss` | 20 |
| `CrossbowPerkTests` | `d1_crossbow`, `d1_crossbow_boss` | 15 |
| `RangedTextTests` | `d1_text` | 9 |
| `RangedBenchTests` | `d1_ranged_bench` | 3 |
| `WeaponLookTests` | the armour looks' batch | 5 (4 new) |
| `BuildTableTests` | `c2_table` | 3 (1 new) |
| `RiposteTests` | `b3a_kit` | 7 |

156 new tests: the suite went from 2090 to 2246. The bench grew by 30 (143 to 173), outside the suite.

- **Changed, of other parts:** `VoidSovereignTests.wraithLeavesWithoutItsSovereign` waits until the chunks round the Sovereign have loaded their entities. A wraith waits up to five checks for that, and the test grid loads them in wall-clock time; the test had counted ticks and failed now and then.

### Notes for D2, D3 and E

- **D2 (3D models for the other weapons):** the toolkit still has places that know bows and crossbows only: `WeaponLookTests.shown`, the tint in `WeaponsClient.colors` (a crystal instead of a gem for every 3D weapon), the state lists of `ItemModelGen.ranged`, `elkit.first_person`, `VANILLA` in `build.py`.
- **D3 (shield, relics):** `Build.SLOTS` is still the four armour slots and the main hand. The off hand counts for a bow's shot only through `Shot.mainHand`.
- **E (the ports):** `docs/ports/PORTING.md`, "2.0: D1".

### Runs

- **The full suite:** three full runs of every test on the closed tree (`f41675c3`), all 2246 tests passed in each (2090 and the 156 new ones). One ran in a single server (16.1 minutes by its log; the script that watched it ran out of memory on the way, so its exit code was not recorded), which shows a batch that leaves something behind for a later one. Two ran in parts (`suite_par.py`, each batch in exactly one of 6 and 8 servers at once; 250 and 197 s), which shows a test that leans on an earlier batch.
- **The final review** of the whole of D1 by two readers found one important point (the First Ascendant's riposte punished a player for what an earlier hit had left behind) and five minor ones; the fixes are `c5004168` to `52ea11b5`, with nine tests of their own.
- **runData** left the tree clean.
- **Encodings:** every text file D1 changed (818, `git diff --name-only 5b0e0160 HEAD`) decodes as strict UTF-8, with no byte order mark and no U+FFFD. No working copy mixes line endings, and no committed blob has a CR.
- **The art:** the byte proof (`regen_all.sh`, its 19 generators each `exit 0`, then runData) left all 2204 hashed files identical.
- **The preview jar:** `./gradlew jar -Pmod_version=2.0.0-preview16` built `celestialascent-2.0.0-preview16.jar` (20,833,814 bytes; its `neoforge.mods.toml` says version 2.0.0-preview16 and names `celestialascent.mixins.json`), with notes for the user in German. `gradle.properties` is unchanged.
- **A start with the finished jar** outside the development setup: a scratch NeoForge 21.1.219 server with this jar and GeckoLib 4.9.3 alone opened a world made in preview15 without one line at ERROR. Every piece in it kept its stage, perks, sockets, resonance, name and enchantments, in a chest, a shulker box and a bundle alike. An Ascendant crossbow at V with four perks and three splitters, a Titan bow and a Void bow in a shulker box read back whole; a skeleton held a Stellar bow; the First Ascendant was summoned and killed; `stop` ended the server with exit code 0. The log shows both crossbow mixins going in. The client side (models, shader packs, the arrow's payload) ran in the development client only.

## D2: The melee weapons' looks (the arsenal, part two)

Spec: `docs/superpowers/specs/2026-12-28-arsenal-d2-melee-3d-design.md`. How a look is made: `LANE-GUIDE.md` §3.19, for a port: `docs/ports/PORTING.md`, "The melee weapons (D2)".

**Looks only.** The fifteen swords, battleaxes and multitools have 3D models and new icons at each of their five stages. No damage, speed, reach, ability, recipe, text or save format changed: every number above stands as it was. `ItemModelGen`, the tint in `WeaponsClient` and the moment the hand dips for another look are all of the game's code that D2 touched.

### Sizes

- **In the hand** a weapon stands where vanilla's netherite tool of its kind does. A block is 16 units: the Titan sword goes from 24 at stage I to 30 at V. Swords and battleaxes grow by about a quarter from I to V, the multitools less (the Titan's 17 %).
- **At rest** no weapon comes nearer to the crosshair than vanilla's (measured at 1600 × 900: 478 to 560 pixels, vanilla's sword 493, axe 517, pickaxe 478).
- **In a swing** the crosshair is hidden for 0 to 10.5 % of the time, vanilla's own tools for 4.0 (sword), 6.2 (axe) and 9.0 % (pickaxe). The most above vanilla's is the Ascendant battleaxe at V, 4.3 points; five were allowed.

### Budget

Elements / faces of a stage, body and glow together. Allowed are 125 / 650 from I to IV and 140 / 720 at V, as for the bows; the most used is 110 / 551 and 129 / 589.

| | I | II | III | IV | V |
|---|---|---|---|---|---|
| Titan sword | 52/266 | 59/332 | 59/392 | 82/521 | 84/563 |
| Titan battleaxe | 29/159 | 39/216 | 48/299 | 61/377 | 68/437 |
| Titan multitool | 27/147 | 32/169 | 33/175 | 48/291 | 50/308 |
| Imperial sword | 45/212 | 45/212 | 49/230 | 67/322 | 95/501 |
| Imperial battleaxe | 39/192 | 45/226 | 57/282 | 80/414 | 89/456 |
| Imperial multitool | 38/195 | 36/180 | 36/179 | 47/244 | 61/320 |
| Stellar sword | 58/290 | 72/368 | 86/432 | 110/551 | 114/589 |
| Stellar battleaxe | 62/294 | 62/296 | 72/355 | 79/390 | 88/447 |
| Stellar multitool | 83/383 | 84/386 | 90/415 | 103/483 | 115/559 |
| Void sword | 47/248 | 51/270 | 56/292 | 84/390 | 98/466 |
| Void battleaxe | 33/181 | 40/209 | 54/278 | 67/338 | 77/417 |
| Void multitool | 40/193 | 40/191 | 45/204 | 66/274 | 82/371 |
| Ascendant sword | 64/290 | 74/339 | 85/399 | 106/502 | 120/582 |
| Ascendant battleaxe | 78/345 | 80/363 | 92/413 | 107/467 | 129/551 |
| Ascendant multitool | 32/161 | 36/178 | 39/190 | 48/222 | 52/243 |

One texture of 128 × 128 a stage and a weapon, icons of 32 × 32.

### Known limits

- **In the first person at rest** the picture's edge cuts what stands far out: the Imperial battleaxe's outer blade, the loose teeth of the Titan sword at V. In a swing they come into the picture.
- **Under BSL by day** faces that are nearly white in their texture burn out: the Stellar edges, part of the Titan's frost.
- **The multitool's crystals** keep the set's own light, the Titan's a white one: a multitool takes no element.
- **The Void multitool's icons** at II and III differ only mildly.
- **Other players' hands** were seen in one client with players added to its world, not with a second client on a server. Shader packs besides BSL and other game versions were not tried with these fifteen; they use the bows' glow, whose limits stand under D1.

### Runs

- **The full suite:** two full runs of every test on the closed tree (`90da51a4`), all 2245 tests passed in both, each in a single server (808 and 575 s). One test less than after D1: the one for the flat sprites went with them, and the look test reads all 25 weapons now.
- **runData** left the tree clean.
- **Encodings:** every text file D2 changed (252, `git diff --name-only 575dd37f HEAD`) decodes as strict UTF-8, with no byte order mark and no U+FFFD. No working copy mixes line endings, and no committed blob has a CR.
- **The art:** the byte proof (`regen_all.sh`, its 19 generators each `exit 0`, then runData) left all 2443 hashed files identical.
- **The preview jar:** `./gradlew jar -Pmod_version=2.0.0-preview17` built `celestialascent-2.0.0-preview17.jar` (21,612,392 bytes; its `neoforge.mods.toml` says version 2.0.0-preview17 and names `celestialascent.mixins.json`), with notes for the user in German. `gradle.properties` is unchanged.
- **A start with the finished jar** outside the development setup: a scratch NeoForge 21.1.219 server with GeckoLib 4.9.3 opened a world of preview16 with this jar, and then with preview16's again, without one line at ERROR and with exit code 0 each time. The data of four chests (every kind of weapon, armour, a shulker box, a bundle; stages, elements, perks, sockets, resonance, names, enchantments and wear among them) read back the same to the letter after each change, as did a wither skeleton's battleaxe on the way back. The client side ran in the development client only.
