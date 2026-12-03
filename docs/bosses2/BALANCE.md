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
    window; safety net (Task 12). (At Task 21's measured target, 1720 ticks, the window is 14.5 %: still exceeded.)
- **Task 21** (measured typical hits and target lengths: every boss's Standard safety net and reference defense
  moved): none. The tests that depend on a target length compute it from the row (`SafetyNetTests`, the Magma shell
  and Seraph ward tests set their window through `withMinFightShare(... / target)`), the gear-scaling tests compute
  the defense from the row's typical hit (`DifficultyWiringTests`, `BossReferenceTests`), and the full suite
  (1339) passed unchanged.

## Attack survey (2.0)

`test/AttackSurvey.java` (Task 20), measured by Task 21 on `43ea1f6d`:
`./gradlew runGameTestServer -Pbench -PtestOnly='^bench_survey_'`. Every run so far (two in Task 20, three in Task 21)
gave the same typical hits and capped-hit shares; the per-attack numbers below are the last run's (a few rows of
randomly aimed attacks move by a hit between runs). Since Task 21 a survey fails when its typical hit is more than 0.5
off `BossReference`'s.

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
| Frost Titan | 10 | 0.0645 | 11 (9) | 14 | 0 | 0 |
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
  damage over time a real fight has. Task 24 decides the burn cap with this in mind.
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
| 2 | blizzard | 10 | 20 | 28 | 12 | 0 | 0 | 5/5 |  |  |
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
| 2 | *ambient (1200 ticks)* | 9 | 27 | | 9 | | 0.45 | | | no_rods |
| 2 | storm_dash | 13 | 13 | 13 | 13 | 0 | 0 | 5/5 |  |  |
| 2 | chain_lightning | 10 | 10 | 10 | 10 | 0 | 0 | 5/5 |  |  |
| 2 | static_field | 3 | 27 | 27 | 3 | 27 | 3 | 5/5 |  |  |
| 3 | *ambient (1200 ticks)* | 9 | 18 | | 9 | | 0.3 | | | no_rods |
| 3 | tempest | 11 | 11 | 11 | 11 | 0 | 0 | 5/5 |  |  |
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
| 3 | cataclysm | 14 | 14 | 28 | 14 | 0 | 0 | 5/5 |  |  |
| 3 | molten_rain | 7 | 49 | 49 | 14 | 0 | 0 | 5/5 |  |  |

#### Sentinel Construct

| Stage | Attack | Largest hit | Total, standing | Worst run | Most in 20 ticks | After it | DoT/s | Landed | Cut | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 1 | laser | 5 | 15 | 15 | 10 | 0 | 0 | 5/5 |  |  |
| 1 | stomp | 12 | 12 | 12 | 12 | 0 | 0 | 5/5 |  |  |
| 1 | sweep_laser | 10 | 10 | 10 | 10 | 0 | 0 | 5/5 |  |  |
| 1 | mortar_salvo | 10 | 20 | 20 | 20 | 0 | 0 | 5/5 |  |  |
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
| 2 | shulker_barrage | 4 | 8 | 8 | 4 | 8 | 4 | 5/5 |  |  |
| 2 | healing_crystals | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | heal |
| 2 | inversion | 10 | 10 | 10 | 10 | 0 | 0 | 5/5 |  |  |
| 3 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | | no_pillars_guards |
| 3 | gravity_well | 20 | 20 | 20 | 20 | 0 | 0 | 5/5 |  |  |
| 3 | rift_storm | 4 | 12 | 16 | 4 | 12 | 4 | 5/5 |  |  |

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
| 2 | crystal_wardens | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | summons (its adds took 12, largest hit 6) |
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
| 2 | starspawn | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | summons (its adds took 15, largest hit 5) |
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
| 3 | heliacal_rise | 16 | 65 | 67 | 25 | 2 | 2 | 5/5 |  |  |

#### Void Sovereign

| Stage | Attack | Largest hit | Total, standing | Worst run | Most in 20 ticks | After it | DoT/s | Landed | Cut | Note |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 1 | void_cleave | 26 | 26 | 26 | 26 | 0 | 0 | 5/5 |  |  |
| 1 | void_meteors | 18 | 72 | 72 | 36 | 0 | 0 | 5/5 |  |  |
| 1 | black_hole | 8 | 40 | 40 | 16 | 0 | 0 | 5/5 |  |  |
| 1 | abyssal_rend | 20 | 20 | 20 | 20 | 0 | 0 | 5/5 |  |  |
| 1 | shadow_step | 20 | 20 | 20 | 20 | 0 | 0 | 5/5 |  |  |
| 1 | void_snare | 12 | 12 | 12 | 12 | 0 | 0 | 5/5 |  |  |
| 2 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 2 | wraith_call | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | summons |
| 2 | collapse | 12 | 12 | 12 | 12 | 0 | 0 | 5/5 |  |  |
| 2 | void_chains | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 |  | chains |
| 3 | *ambient (1200 ticks)* | 0 | 0 | | 0 | | 0 | | |  |
| 3 | unmaking | 22 | 88 | 88 | 44 | 0 | 0 | 5/5 |  |  |
| 3 | abyssal_throne | 0 | 0 | 0 | 0 | 0 | 0 | 0/15 | yes | far_band |

## Fight bench (2.0)

Measured by Task 21 on `43ea1f6d` with Task 21's changes (49 fights for the bosses with random heals; the reference's
measured typical hits and target lengths, which move the safety nets; this run had the Sentinel's and the Colossus's
targets at 680 and 6460, before the last measurements made them 740 and 6860):
`./gradlew runGameTestServer -Pbench -PtestOnly='^bench_fight_'`. The whole matrix and the ten surveys take about 10
minutes. Reference gear, world difficulty Normal; the model is below ("Bench model"). The safety net held nothing
back in any fight but the Ender Colossus's: at most 0.13 % of its health in a few Standard solo fights (in stagger
windows), and 1.12 times its max health in the Finale solo fight that did not end (see "Did not finish").

**Columns.** *Fight ticks*: the median of the fights' lengths, in ticks the boss could be hurt (scenes, the intro and
stage changes left out: the safety net's target length is in these ticks). *Min–max*: the shortest and the longest
fight. *Total ticks*, *most adds* (alive at once), *netHeld* (what the safety net held back, as a share of max health),
*staggers* and *healed* (what the boss healed, as a share of max health) are the median fight's. *maxDrift*: the
farthest the boss got from its spawn in any fight, in blocks. *Finale / Standard*: the ratio of the two medians.

### Medians

| Boss | Preset | Players | Fight ticks (median) | Min–max | Total ticks | Most adds | netHeld | Staggers | Healed | maxDrift | Finale / Standard |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Frost Titan | relaxed | 1 | 575 | 549–575 | 715 | 3 | 0.0000 | 2 | 0.0000 | 0.5 |  |
| Frost Titan | standard | 1 | 809 | 809–809 | 949 | 3 | 0.0000 | 3 | 0.0000 | 1.2 |  |
| Frost Titan | finale | 1 | 1082 | 1069–1082 | 1222 | 3 | 0.0000 | 0 | 0.0000 | 1.0 | 1.34 |
| Frost Titan | relaxed | 4 | 903 | 893–903 | 1043 | 3 | 0.0000 | 3 | 0.0000 | 1.0 |  |
| Frost Titan | standard | 4 | 1663 | 1663–1683 | 1803 | 3 | 0.0000 | 1 | 0.0000 | 1.0 |  |
| Frost Titan | finale | 4 | 2493 | 2493–2503 | 2633 | 3 | 0.0000 | 1 | 0.0000 | 1.0 | 1.50 |
| Tide Titan | relaxed | 1 | 627 | 627–627 | 767 | 3 | 0.0000 | 3 | 0.0000 | 0.0 |  |
| Tide Titan | standard | 1 | 926 | 926–926 | 1066 | 3 | 0.0000 | 3 | 0.0000 | 0.0 |  |
| Tide Titan | finale | 1 | 1199 | 1199–1199 | 1339 | 3 | 0.0000 | 1 | 0.0000 | 0.0 | 1.29 |
| Tide Titan | relaxed | 4 | 1063 | 1063–1063 | 1203 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  |
| Tide Titan | standard | 4 | 1913 | 1893–1913 | 2053 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  |
| Tide Titan | finale | 4 | 2843 | 2843–2853 | 2983 | 3 | 0.0000 | 2 | 0.0000 | 0.0 | 1.49 |
| Storm Titan | relaxed | 1 | 562 | 562–562 | 702 | 3 | 0.0000 | 2 | 0.0000 | 0.0 |  |
| Storm Titan | standard | 1 | 796 | 796–796 | 936 | 3 | 0.0000 | 3 | 0.0000 | 0.0 |  |
| Storm Titan | finale | 1 | 1043 | 1043–1056 | 1183 | 3 | 0.0000 | 1 | 0.0000 | 0.0 | 1.31 |
| Storm Titan | relaxed | 4 | 893 | 883–893 | 1033 | 3 | 0.0000 | 3 | 0.0000 | 0.0 |  |
| Storm Titan | standard | 4 | 1693 | 1693–1713 | 1833 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  |
| Storm Titan | finale | 4 | 2513 | 2503–2513 | 2653 | 3 | 0.0000 | 1 | 0.0000 | 0.0 | 1.48 |
| Magma Titan | relaxed | 1 | 1121 | 1121–1173 | 1261 | 3 | 0.0000 | 0 | 0.0000 | 0.0 |  |
| Magma Titan | standard | 1 | 1706 | 1602–1719 | 1846 | 3 | 0.0000 | 2 | 0.0000 | 0.0 |  |
| Magma Titan | finale | 1 | 2304 | 2174–2330 | 2444 | 3 | 0.0000 | 2 | 0.0000 | 0.0 | 1.35 |
| Magma Titan | relaxed | 4 | 1953 | 1843–2033 | 2093 | 3 | 0.0000 | 2 | 0.0000 | 0.0 |  |
| Magma Titan | standard | 4 | 4093 | 3643–4293 | 4233 | 3 | 0.0000 | 1 | 0.0000 | 0.0 |  |
| Magma Titan | finale | 4 | 6223 | 6033–6653 | 6363 | 3 | 0.0000 | 5 | 0.0000 | 0.0 | 1.52 |
| Sentinel Construct | relaxed | 1 | 510 | 497–536 | 650 | 3 | 0.0000 | 2 | 0.0100 | 0.0 |  |
| Sentinel Construct | standard | 1 | 744 | 666–757 | 884 | 4 | 0.0000 | 3 | 0.1000 | 0.0 |  |
| Sentinel Construct | finale | 1 | 913 | 835–1040 | 1053 | 4 | 0.0000 | 3 | 0.1000 | 0.0 | 1.23 |
| Sentinel Construct | relaxed | 4 | 815 | 745–847 | 955 | 4 | 0.0000 | 3 | 0.1000 | 0.0 |  |
| Sentinel Construct | standard | 4 | 1550 | 1431–1600 | 1690 | 4 | 0.0000 | 2 | 0.1000 | 0.0 |  |
| Sentinel Construct | finale | 4 | 2225 | 2120–2534 | 2365 | 4 | 0.0000 | 2 | 0.1000 | 0.0 | 1.44 |
| Ender Colossus | relaxed | 1 | 3150 | 2495–3504 | 3290 | 8 | 0.0000 | 3 | 0.4500 | 4.9 |  |
| Ender Colossus | standard | 1 | 6457 | 4970–8779 | 6597 | 8 | 0.0000 | 4 | 1.0500 | 4.9 |  |
| Ender Colossus | finale | 1 | **did not finish** (run 1 of 49: 35930 ticks) | | 36000 | 4 | 1.1173 | 0 | hpLeft 0.9393, healed 7.5813 | 4.9 | |
| Ender Colossus | relaxed | 4 | 8743 | 5393–10933 | 8883 | 8 | 0.0000 | 8 | 1.3500 | 44.0 |  |
| Ender Colossus | standard | 4 | **did not finish** (run 1 of 49: 35930 ticks) | | 36000 | 4 | 0.0000 | 0 | hpLeft 0.9178, healed 4.6818 | 15.1 | |
| Ender Colossus | finale | 4 | **did not finish** (run 1 of 49: 35930 ticks) | | 36000 | 4 | 0.0000 | 0 | hpLeft 0.9678, healed 3.1809 | 14.9 | |
| Astral Seraph | relaxed | 1 | 1485 | 1225–1485 | 1625 | 3 | 0.0000 | 1 | 0.2250 | 7.6 |  |
| Astral Seraph | standard | 1 | 2252 | 1862–3071 | 2392 | 4 | 0.0000 | 1 | 0.2250 | 7.6 |  |
| Astral Seraph | finale | 1 | 3591 | 2499–6880 | 3731 | 4 | 0.0000 | 2 | 0.4500 | 7.6 | 1.59 |
| Astral Seraph | relaxed | 4 | 3303 | 2293–3803 | 3443 | 3 | 0.0000 | 2 | 0.4500 | 7.6 |  |
| Astral Seraph | standard | 4 | **did not finish** (run 2 of 49: 35860 ticks) | | 36000 | 3 | 0.0000 | 36 | hpLeft 0.6934, healed 7.7217 | 7.6 | |
| Astral Seraph | finale | 4 | **did not finish** (run 1 of 49: 35860 ticks) | | 36000 | 3 | 0.0000 | 39 | hpLeft 0.8474, healed 5.2988 | 7.6 | |
| Nebula Leviathan | relaxed | 1 | 1706 | 1706–1719 | 1846 | 0 | 0.0000 | 1 | 0.0000 | 10.2 |  |
| Nebula Leviathan | standard | 1 | 2798 | 2785–2811 | 2938 | 0 | 0.0000 | 2 | 0.0000 | 9.9 |  |
| Nebula Leviathan | finale | 1 | 3812 | 3799–3825 | 3952 | 0 | 0.0000 | 2 | 0.0000 | 10.2 | 1.36 |
| Nebula Leviathan | relaxed | 4 | 3513 | 3513–3533 | 3653 | 0 | 0.0000 | 2 | 0.0000 | 10.1 |  |
| Nebula Leviathan | standard | 4 | 7093 | 7073–7123 | 7233 | 0 | 0.0000 | 3 | 0.0000 | 10.2 |  |
| Nebula Leviathan | finale | 4 | 10553 | 10513–10583 | 10693 | 0 | 0.0000 | 4 | 0.0000 | 9.8 | 1.49 |
| Sun Herald | relaxed | 1 | 2798 | 2798–2798 | 2938 | 3 | 0.0000 | 1 | 0.0000 | 0.9 |  |
| Sun Herald | standard | 1 | 4787 | 4787–4787 | 4927 | 3 | 0.0000 | 2 | 0.0000 | 1.8 |  |
| Sun Herald | finale | 1 | 6607 | 6581–6620 | 6747 | 3 | 0.0000 | 2 | 0.0000 | 1.8 | 1.38 |
| Sun Herald | relaxed | 4 | 5833 | 5833–5853 | 5973 | 3 | 0.0000 | 2 | 0.0000 | 1.8 |  |
| Sun Herald | standard | 4 | 10183 | 10173–10193 | 10323 | 3 | 0.0000 | 4 | 0.0000 | 1.8 |  |
| Sun Herald | finale | 4 | 14263 | 14233–14303 | 14403 | 3 | 0.0000 | 6 | 0.0000 | 1.8 | 1.40 |
| Void Sovereign | relaxed | 1 | 6425 | 6425–6451 | 6565 | 4 | 0.0000 | 4 | 0.0000 | 5.7 |  |
| Void Sovereign | standard | 1 | 9194 | 9168–9220 | 9334 | 4 | 0.0000 | 5 | 0.0000 | 6.0 |  |
| Void Sovereign | finale | 1 | 11508 | 11495–11508 | 11648 | 4 | 0.0000 | 6 | 0.0000 | 6.5 | 1.25 |
| Void Sovereign | relaxed | 4 | 10163 | 10143–10193 | 10303 | 4 | 0.0000 | 5 | 0.0000 | 19.5 |  |
| Void Sovereign | standard | 4 | 17733 | 17713–17743 | 17873 | 4 | 0.0000 | 8 | 0.0000 | 13.2 |  |
| Void Sovereign | finale | 4 | 24823 | 24803–24853 | 24963 | 4 | 0.0000 | 12 | 0.0000 | 23.4 | 1.40 |

### Did not finish

Five tests fail, the same five in each of Task 21's three full runs, because a fight did not end within 36000 ticks (a
test stops at its first such fight; the table shows that fight). None is a harness failure: in each the boss heals
about as fast as the attackers wear it down, or faster.

| Test | Fight ticks | Health left | Healed (shares of max health) | Staggers | Why |
|---|---|---|---|---|---|
| `bench_fight_ender_colossus_finale_1` | 35930 | 0.9393 | 7.5813 | 0 | crystals (Task 28) |
| `bench_fight_ender_colossus_standard_4` | 35930 | 0.9178 | 4.6818 | 0 | crystals (Task 28) |
| `bench_fight_ender_colossus_finale_4` | 35930 | 0.9678 | 3.1809 | 0 | crystals (Task 28) |
| `bench_fight_astral_seraph_standard_4` | 35860 | 0.6934 | 7.7217 | 36 | choir (new) |
| `bench_fight_astral_seraph_finale_4` | 35860 | 0.8474 | 5.2988 | 39 | choir (new) |

- **Ender Colossus** (Standard and Finale at 4 players, Finale solo): its healing crystals. Each set heals about 15 % of
  its health in the 100 ticks before the bench breaks it (3 crystals, 1 % each every 20 ticks), and a new set can come
  every 500 ticks (the attack's cooldown, shorter than the crystals' 600-tick life). Solo under Standard they mend
  about its whole health again over a fight. This is the crystal balance item of Task 28. Its provisional target
  length adds to it under Finale: the target counts the heals, so the safety net lets through less of its health per
  100 ticks than a reference player deals (2.2 % against about 2.5 % with the 6460 of this run, 2.1 % with the final
  6860), and the net held back 1.12 times its max health in the Finale solo fight. With the estimated target (3080)
  the net held nothing and that fight did not end either.
- **Astral Seraph** (Standard and Finale at 4 players): its crystal choir, which is **not** on the spec's list of
  balance items. The choir is a stage-3 ultimate (cooldown 600 ticks, 480 under Finale's pace): 3 crystals each heal
  1.5 % of its max health a second until broken, 22.5 % in the bench's 100 ticks. Every completed ultimate staggers the
  boss, so *staggers* counts the choirs. In the first full run the Standard test's first fight stalled: 37 choirs
  healed 7.98 times its max health while the attackers dealt 8.03 (a choir about every 970 fight ticks, the group's
  22.4 % per 1000). In the last run its first fight ended after one choir (5533 ticks) and the second stalled. Once
  stage 3 comes, a 4-player group only just outdamages the choir, so a fight either ends before many choirs or stalls.
  Under Finale (health ×3.5, a choir every 480 ticks) the choir outheals the group, and the Seraph climbs back towards
  full health. Solo, each choir costs about 550 fight ticks and the fight ends.

Both are one cause: a heal that is a share of max health grows with the player count (health ×2.5 at 4 players under
Standard, ×3.5 under Finale), while a group's damage grows ×1.2 at most (the boss's 10-tick hurt immunity takes at most
2 full hits a second from any group, against a solo sword's 1 every 12 ticks). 1.1.0 has the same choir (1.5 % per
crystal a second, cooldown 600) and its bench breaks the choir's crystals the same way, so the 1.1.0 baseline (Task
22) is likely to stall there too. Nothing in the plan changes the choir, and Task 33 expects every fight to end: the
choir needs a balance decision (for example the rule Task 28 gives the Colossus's crystals: all of them, never broken,
mend at most a quarter of its health; unbroken, the choir mends 67.5 % today).

### Finale against Standard

The spec says a Finale fight runs "about 25 % longer" (health ×1.25 at reference gear). That holds solo. At 4 players
the expected ratio is 1.40, because Finale also adds 60 % health per extra player instead of 50 %: 1.25 × 2.8 / 2.5.
*Model* is what health and vanilla's armor formula alone give (the reference sword, the boss's armor and toughness from
the survey, its tier weakness; no staggers, no heals).

| Boss | Solo | Model, solo | 4 players | Model, 4 players |
|---|---|---|---|---|
| Frost Titan | 1.34 | 1.25 | 1.50 | 1.49 |
| Tide Titan | 1.29 | 1.25 | 1.49 | 1.48 |
| Storm Titan | 1.31 | 1.25 | 1.48 | 1.47 |
| Magma Titan | 1.35 | 1.25 | 1.52 | 1.50 |
| Sentinel Construct | 1.23 | 1.25 | 1.44 | 1.41 |
| Ender Colossus | – | 1.29 | – | 1.48 |
| Astral Seraph | 1.59 | 1.34 | – | 1.47 |
| Nebula Leviathan | 1.36 | 1.36 | 1.49 | 1.49 |
| Sun Herald | 1.38 | 1.37 | 1.40 | 1.40 |
| Void Sovereign | 1.25 | 1.25 | 1.40 | 1.40 |

Two effects make Finale longer than its health alone, both in the boss code as it is:
- **The boss's armor takes more of a smaller hit.** Above the 1024 attribute cap the damage scale divides every hit
  before the armor (`CelestialBoss.hurt`), and vanilla's armor formula takes a bigger share of a smaller hit, up to its
  80 % top. Finale's larger scale therefore costs a few per cent more of each hit: the Sun Herald and the Nebula
  Leviathan solo (over 1024 already), and at 4 players every boss whose Finale health is over 1024 with its armor
  below the top. Where the armor sits at the top under both presets (the Void Sovereign; the Herald at 4 players) the
  ratio is the health's, 1.25 or 1.40. The bench matches the model within 0.03 wherever nothing else is at work.
- **Fewer staggers.** A hit is a smaller share of a Finale boss's health, so poise breaks less often and fewer stagger
  windows (×1.25 damage) come: the Frost, Tide and Storm Titans stagger 3 times solo under Standard, at most once under
  Finale, and run ×1.29 to ×1.34 where the model says 1.25.

Some ratios move from run to run (Task 21's three full runs): the bosses with random heals, the Sentinel Construct
1.23 to 1.35 solo and 1.44 to 1.54 at 4 players (its self-repair) and the Astral Seraph 1.59 to 2.08 solo (its choir:
a longer stage 3 gets more of them, under Finale every 480 ticks of cooldown instead of 600, and each costs a solo
fight about 550 fight ticks); and the Magma Titan, 1.26 to 1.35 solo (its solo fights vary by up to 15 %).

**Solo ratios outside 1.15 to 1.35** (the plan's band; this run): the Magma Titan (1.351), the Astral Seraph (1.595),
the Nebula Leviathan (1.362) and the Sun Herald (1.380); the Ender Colossus has no Finale solo median (did not finish).
The Leviathan and the Herald are the armor effect above, the Seraph its choir, and the Magma Titan's 1.351 one of its
random runs (1.26 and 1.32 in the other two).

### The reference, set from these numbers (Task 21)

`BossReference.ROWS`: each typical hit is the survey's; each target length is the median of every Standard solo
fight Task 21 measured of the boss (three full matrices, three extra Standard solo runs and three runs of the pinned
tests: 45 to 257 fights), rounded to the nearest 20 ticks. The bench and the survey pin them (`BenchTests.check`: the
Standard solo median within 10 % of the target; `AttackSurvey.finish`: the typical hit within 0.5). A new typical
hit moves the row's reference defense, so the defense ratio of a player in other gear moves with it (the Void
Sovereign's most: 12 to 19); a reference-geared player still rates 1
(`BossReferenceTests.referenceRowsMatchTheRealItems`). A new target length moves the boss's safety net: the
minimum fight is 40 % of the target under Standard and 70 % under Finale, and *per window* is what the boss may
lose in any 100 ticks.

| Boss | Typical hit (estimate → survey) | Target ticks (estimate → bench) | Fights, their median | Target | Standard minimum, per window | Finale minimum, per window |
|---|---|---|---|---|---|---|
| Frost Titan | 9 → 10 | 860 → 800 | 45, 809 | 40 s | 320 (31.2 %) | 560 (17.9 %) |
| Tide Titan | 9 → 8 | 980 → 920 | 45, 926 | 46 s | 368 (27.2 %) | 644 (15.5 %) |
| Storm Titan | 12 → 12 | 940 → 800 | 45, 796 | 40 s | 320 (31.2 %) | 560 (17.9 %) |
| Magma Titan | 13 → 13 | 1800 → 1720 | 45, 1719 | 86 s | 688 (14.5 %) | 1204 (8.3 %) |
| Sentinel Construct | 10 → 10 | 640 → 740 | 241, 744 | 37 s | 296 (33.8 %) | 518 (19.3 %) |
| Ender Colossus | 12 → 10 | 3080 → 6860 | 257, 6859 | 343 s | 2744 (3.6 %) | 4802 (2.1 %) |
| Astral Seraph | 12 → 12 | 1700 → 2260 | 257, 2252 | 113 s | 904 (11.1 %) | 1582 (6.3 %) |
| Nebula Leviathan | 14 → 14 | 2420 → 2820 | 45, 2811 | 141 s | 1128 (8.9 %) | 1974 (5.1 %) |
| Sun Herald | 14.5 → 15 | 3740 → 4780 | 45, 4787 | 239 s | 1912 (5.2 %) | 3346 (3.0 %) |
| Void Sovereign | 12 → 19 | 8940 → 9200 | 45, 9194 | 460 s | 3680 (2.7 %) | 6440 (1.6 %) |

The **Ender Colossus**'s target is provisional: it counts what the healing crystals mend (about its whole health
again in a solo fight) and is more than twice the estimate, so its safety net is more than twice as tight (a minimum
of 2744 ticks under Standard, 3.6 % per window), and under Finale it binds at reference gear (see "Did not finish").
Task 28 changes the crystals; Task 33 measures every boss again and re-pins by the same rule.

The **Sentinel Construct**'s solo fights fall into two clusters, about half each: 666 to 679 ticks without a
self-repair, 731 to 757 with one. Its median lands on 679 or on 744 from run to run; its target, 740, keeps every
fight measured within 10 %. The Magma Titan's and the Sun Herald's fights step by 13 ticks, and their pooled medians
sit on a step (1706 or 1719, 4787 or 4800): adding runs moved the Magma Titan's between 1700 and 1720, so a new
measurement may round them 20 ticks the other way. The bench's ±20 % check against 1.1.0 waits for Task 22's
baseline (`BossBench.BASELINE_110` is still empty).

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
- **Runs:** 5 fights per test, 49 for the Sentinel Construct, the Astral Seraph and the Ender Colossus (their heals come
  at random, so their fights cluster by how many came); the median fight length counts (min and max are logged). Task
  21 raised the 9 (5 for the Sentinel) of Task 19 to 49: the Standard solo median must stay within 10 % of the target
  length it was measured as. Resampled from the 241 to 257 solo fights Task 21 measured of each, the three tests miss
  it together in about three runs of ten with 9 fights, one in eight with 25 and one in seventeen with 49, nearly all
  of it the Seraph's (the Sentinel's and the Colossus's targets keep their medians in). The Seraph's fights cluster by
  how many choirs came (1862, 2252, 2655 ticks: 0, 1, 2 choirs), 17 % apart, and its median sits in the one-choir
  cluster only while fewer than half its fights have two or more: in one of Task 21's ten measured runs 25 of 49 had,
  and the median was 2655. 99 fights would make that about one in ninety. A 49-fight test takes one or two minutes.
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

## 1.1.0 baseline

## Balance decisions

- **Attack pace under Relaxed lengthens the short gaps too** (Task 2, `BossTuning.pacedGap`). The spec only forbids a
  faster pace from shortening a gap below 20 ticks or shortening the 12/6-tick gaps of stages 2 and 3. A slower pace
  scales every gap, so under Relaxed (×1.25) the 12- and 6-tick gaps become 15 and 8. This is deliberate: "gaps ×1.25"
  holds for every gap, and stage 3 stays a little calmer on Relaxed. `TuningTests.pacedGapScalesTheGaps` pins it.
