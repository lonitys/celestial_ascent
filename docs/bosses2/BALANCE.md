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
    window; safety net (Task 12).

## Attack survey (2.0)

## Fight bench (2.0)

## 1.1.0 baseline

## Balance decisions

- **Attack pace under Relaxed lengthens the short gaps too** (Task 2, `BossTuning.pacedGap`). The spec only forbids a
  faster pace from shortening a gap below 20 ticks or shortening the 12/6-tick gaps of stages 2 and 3. A slower pace
  scales every gap, so under Relaxed (×1.25) the 12- and 6-tick gaps become 15 and 8. This is deliberate: "gaps ×1.25"
  holds for every gap, and stage 3 stays a little calmer on Relaxed. `TuningTests.pacedGapScalesTheGaps` pins it.
