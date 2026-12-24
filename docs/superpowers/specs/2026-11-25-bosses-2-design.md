# Boss overhaul (Celestial Ascent 2.0, sub-project A): design

Approved by the user on 2026-11-25 ("perfekt weiterr"). The work answers player feedback that asked for:
- better boss animations and abilities;
- bosses strong enough to be "the final challenge of a modpack";
- 3D weapons;
- more of the evolution system.

## 2.0 roadmap (user's choices)

Everything is built on develop's target (MC 1.21.1, NeoForge 21.1.219) first. The whole of 2.0 is then carried into all 21 targets in one port pass (sub-project E).

| # | Sub-project | Contents |
|---|---|---|
| **A** | **Boss overhaul (this spec)** | per-attack animations, new moves and combos, scenes, smarter AI, arena mechanics, minions |
| B | Endgame | final boss after the Void Sovereign, Ascension tiers (NG+ rematches), boss rush trial, modpack config (presets, per-boss values, gear-aware scaling) |
| C | Evolution 2.0 | perk choice per stage, core sockets, stages IV and V, set bonuses |
| D | 3D arsenal | 3D models for every weapon and tool in all stages, plus new item types with evolution: bow/crossbow, shield, relics |
| E | Port 2.0 | all of the above into the 21 targets, as with 1.1.0 |

Each sub-project gets its own spec, approval, plan and in-game verification. The mod version becomes 2.0.0 only at the end. Until then the feature branches keep 1.1.0.

## Decisions taken with the user

- **Arena changes:**
  - Bosses change the terrain during the fight, and every change is restored afterwards.
  - Blocks with block entities are never touched.
- **Scenes:**
  - Letterbox bars, a title card and a dedicated animation; the boss is invulnerable during the scene.
  - The camera stays with the player: no camera takeover.
  - Scenes can be switched off in the config.
- **Movesets:** 8–10 attacks per boss plus 1–2 combos. Every attack, old and new, gets its own animation.
- **All four boss options:**
  - per-attack animations;
  - new abilities and movesets;
  - intro, stage-change and death scenes;
  - smarter AI with arena mechanics.

## 1. Combat framework (shared by every boss)

### 1.1 Attack timeline

- `BossAttack` gets three windows: `windup(ticks)` (telegraph), `active(ticks)` and `recovery(ticks)`. Together they replace the plain `duration`; `duration` = sum.
- `onTick` keeps receiving the attack tick, plus a helper `window(i)` returning WINDUP / ACTIVE / RECOVERY.
- The animation for `attack.<id>` is authored to the same timing: wind-up pose at the end of WINDUP, impact at the first ACTIVE tick, recovery to idle.
- During RECOVERY the boss does not start another attack. This is the player's opening.
- Damage stays in each boss's existing range. A new attack's single hit lies between that boss's weakest and strongest existing single hit. Damage over time follows the boss's existing per-tick values.

### 1.2 Warning zones (telegraphs)

- A new non-saved, hitbox-less entity `WarningZone` replaces the stained-glass `Fx.marker` block displays used as telegraphs.
- Properties: shape (circle, ring, line, cone, square), size, duration, colour (the boss's accent colour from `CelestialBoss.ACCENT`) and an optional delay.
- The client renders it as a flat translucent decal just above the ground. It fills from the centre (or along the line) and reaches full when the hit lands. The rim pulses during the last 5 ticks.
- No particles are spawned for a telegraph: the user dislikes pointless particles.
- Every area attack with a delay uses a warning zone. Instant melee hits are telegraphed by the wind-up pose alone.

### 1.3 Combos

- A combo is a fixed chain of 2–3 attacks, run back to back without the global cooldown. A chained attack skips its own WINDUP if the previous one ended in its RECOVERY pose. Chained links keep their windup unless the attack opts in with `chainSkipsWindup()` and provides an `attack.<id>_chain` animation.
- A combo starts like an attack: it has a weight, a minimum phase, a range check and a cooldown of its own.
- Each attack in a chain still starts its own cooldown.

### 1.4 Movesets per phase

- Each attack declares the phases it is used in (it already can, with `phases(min, max)`).
- An attack may declare a stronger variant for later phases, for example the Frost Titan's slam becomes a triple slam in phase 3. Variants are separate `BossAttack`s with their own animation, sharing the id prefix.

### 1.5 Exhaustion (stagger)

- **Poise:** damage the boss took in the last 3 s. When it exceeds 6 % of max health, the boss is staggered. Only damage with an attacker entity counts (a player, the owner of a projectile, pet or TNT); lava, fire and other environmental damage never stagger a boss.
- **After every ultimate** the boss is staggered. This also applies inside the 20 s lockout, and it starts the lockout again.
- **While staggered** (50 ticks):
  - plays `stagger`;
  - does not attack;
  - takes +25 % damage. The bonus is applied before the 8 % per-hit cap, like the elemental weakness.
- **No stun-lock:** at least 20 s between two staggers.
- **Boss bar:** shows a short "Exhausted" / "Erschöpft" tag while it lasts.

### 1.6 Scenes

A scene state machine on `CelestialBoss` has the states NONE, INTRO, TRANSITION and DEATH. It is synced to every player within 64 blocks by a new `BossScenePayload` (boss entity id, scene, stage, length in ticks).

| Scene | Length | What happens |
|---|---|---|
| INTRO | 120 ticks; 40 if every player within 64 blocks has defeated this boss before | intro animation (rises from the altar, breaks out of ice, …); title card with name and epithet (`boss.celestialascent.<id>.epithet`) |
| TRANSITION | 70 ticks | animation `phase2` / `phase3`; card with the stage name; armor-break and part-growth (the existing grow-in); knockback shockwave; the arena changes for the new phase; minions arrive |
| DEATH | 140 ticks (was 60) | `death` sequence (parts break off and dissolve); the constellation draws; the loot appears at the end |

- **During any scene:**
  - the boss is invulnerable;
  - it does not move or attack;
  - attack cooldowns are paused.
- **Damage taken during INTRO or TRANSITION** is ignored, with no hurt sound.
- **A stage change deals no damage:** its shockwave only pushes players back, and the bosses' own stage-change effects are visual. Minions it calls fight on their own.
- **Minor bosses** (adds that join another boss's fight, such as the Ender Colossus's guards) play no scenes: no intro, no letterbox or card, and the plain TRANSITION and DEATH lengths.
- **Client overlay `SceneOverlay`:**
  - letterbox bars slide in over 10 ticks and out over 10 ticks;
  - a centred title card in the accent colour, using the same style as the existing stage banner;
  - the boss bar stays visible.
- **The existing `stage_breaker` window starts when the TRANSITION ends**, not when it starts.
- **Config `cinematicScenes`** (default true). When false:
  - no overlay is drawn;
  - INTRO is skipped;
  - TRANSITION is 30 ticks;
  - DEATH is 80 ticks.

### 1.7 Arena changes

`ArenaEdits` is the only way a boss changes blocks.

**Limits:**
- Edits are allowed only within 32 blocks horizontally of the boss's home. Home is the summon position, or the spawn position for `/summon`.
- These are never changed:
  - blocks with a block entity;
  - blocks in tag `celestialascent:arena_protected`, which holds bedrock, portals, our altars and pedestals, spawners, and anything else unbreakable;
  - fluids, except what the boss placed itself.
- Each edit records the original state once, the first time that position changes.

**Storage:** a `SavedData` per dimension, keyed by boss UUID. Edits therefore survive restarts.

**When edits are restored:**
- after the DEATH scene;
- when the boss is removed for any other reason except chunk unload (discard, `/kill`, despawn), right away;
- **safety sweep:** if a boss has not been seen for 30 minutes of game time, its edits are restored the next time their chunk loads.

**How edits are restored:**
- Restoring sets the original state with flags that do not drop items and do not update neighbours in a way that breaks redstone.
- Edits are restored from the top down, so falling blocks don't fall.

**Config `arenaChanges`** (default true). When false, arena hazards become damage zones with warning zones only, and no block changes.

### 1.8 AI rules

| Situation | Detection | Answer |
|---|---|---|
| **Ranged cheese** | ≥ 70 % of the boss's damage taken in the last 10 s came from projectiles, and the target is > 12 blocks away | The boss uses its gap closer (each boss marks one attack `gapCloser()`), or it raises a 3 s projectile ward that reflects arrows and tridents back. |
| **Flying target** | The target is gliding with an elytra, flying (abilities.flying), or more than 6 blocks above the ground for 3 s | Ground-based bosses use an anti-air move. It applies the new effect `celestialascent:grounded` (5 s: no elytra glide and no flight, slow fall cancelled) and pulls the target down. Flying bosses (Seraph, Leviathan) don't ground; they chase. |
| **Hiding** | No line of sight to the target for 4 s while within 24 blocks | Per boss style: break the cover with a restored arena edit, pull the target out, or teleport next to it. |
| **Pillaring / unreachable** | Existing `antiCheese` | Kept. When the boss teleports, the cover rule applies. |

The ranged rule needs at least 2 projectile hits in its 10 s window, so a single stray arrow does not set it off.

### 1.9 Minions

- **Base class:** a shared `BossMinion` (GeckoLib) with low health (20–40) and no loot. It gives small XP.
- **Lifetime:** it dies when its boss dies or is removed, and it despawns if it loses its boss.
- **When they arrive:**
  - 2 arrive with the TRANSITION to phase 2, and 3 with the TRANSITION to phase 3;
  - summon attacks add more;
  - at most 4 are alive per boss.
- **Config `bossMinions`** (default true).
- **Art:** each minion is built with the same art pipeline and materials as its boss. It has the animations `idle`, `walk` (or `fly`), `attack`, `spawn` and `death`.

## 2. Bosses: moves, combos, minions, arena

Damage values are relative to that boss's existing attacks (see 1.1). In the tables, "new" marks new attacks; the rest exist and get their own new animation. **Ult** marks the boss's existing ultimate. It gets its own animation where it shared one before (e.g. `absolute_zero` used `attack.blizzard`, and `devour` used `attack.nebula_breath`).

### Frost Titan (400 HP)
- **Moves:**
  - phase 1: slam, ice_spikes, frost_breath, **new: frozen_grasp** (grabs the nearest player within 4 blocks, freezes them for 1 s and throws them 10 blocks; gap closer);
  - phase 2: + blizzard, **new: glacier_wall** (3 ice walls rise in lines through the arena, split it, and melt after 30 s; arena edit), **new: avalanche** (a 3-wide line of falling icicles; warning line);
  - phase 3: + absolute_zero (ult), **new: shatter** (every ice block the titan created bursts into shards that damage players within 3 blocks of it), **variant: slam → triple slam**.
- **Combo:** slam → ice_spikes → shatter (phase 3).
- **Minion:** Frost Shardling, a small ice golem.
- **Arena:** the ground around the titan freezes in rings: radius 8 at phase 2 and 16 at phase 3, top blocks become packed ice or snow. Glacier walls.
- **Anti-air:** icicle volley upward plus grounded.

### Tide Titan (450 HP)
- **Moves:**
  - phase 1: trident_throw, tidal_wave, whirlpool, **new: riptide_lunge** (spears forward 12 blocks; gap closer);
  - phase 2: + water_jet, **new: bubble_prison** (traps one player in a water bubble for 3 s with no breathing; hitting the bubble pops it early), **new: rising_tide** (arena edit: water rises 1 block in phase 2 and 2 blocks in phase 3, only into air);
  - phase 3: + tsunami (ult), **new: undertow** (pulls every player within 16 blocks toward the titan for 2 s).
- **Combo:** trident_throw → riptide_lunge → whirlpool.
- **Minion:** Brine Crawler, a coral-armoured crab.
- **Arena:** the water level rises.
- **Anti-air:** trident volley plus grounded.

### Storm Titan (500 HP)
- **Moves:**
  - phase 1: lightning_call, wind_gust, thunder_clap, **new: thunder_spear** (thrown spear that explodes in a 3-block circle);
  - phase 2: + storm_dash (gap closer), **new: chain_lightning** (jumps between up to 4 players or minions within 8 blocks), **new: static_field** (4 circles that pulse every 20 ticks for 10 s);
  - phase 3: + tempest (ult), **new: eye_of_storm** (pulls players toward the centre while a ring of lightning closes in).
- **Combo:** storm_dash → thunder_clap → chain_lightning.
- **Minion:** Storm Wisp, a flying spark.
- **Arena:**
  - copper lightning rods (arena edit) grow at phase 2 and strike their surroundings every 6 s;
  - players can break them, and broken rods are not restored;
  - the original blocks under them are restored.
- **Anti-air:** lightning targets fliers directly, plus grounded.

### Magma Titan (600 HP)
- **Moves:**
  - phase 1: meteor, eruption, flame_breath, **new: magma_fist** (ground punch; a 10-block line of magma cracks follows it);
  - phase 2: + lava_pool, **new: obsidian_shell** (shell with 15 % of max health; while it holds, the titan takes 50 % less damage; breaking it staggers the titan), **new: lava_geysers** (5 geysers under the players, warning circles);
  - phase 3: + cataclysm (ult), **new: molten_rain** (falling magma globs over 12 blocks around the titan for 5 s).
- **Combo:** magma_fist → eruption → lava_geysers.
- **Minion:** Magma Brood, a lava beetle.
- **Arena:**
  - magma-block cracks at phase 2;
  - lava streams in phase 3, edits only, never placed on a player;
  - lava that the titan placed never flows beyond its edit area.
- **Anti-air:** fire geyser upward plus grounded.

### Sentinel Construct (300 HP; 4 → 8 moves)
- **Moves:**
  - phase 1: laser, stomp, **new: sweep_laser** (a beam rotating 180°; jump or duck behind cover), **new: mortar_salvo** (6 shells with warning circles);
  - phase 2: + charge (gap closer), **new: shield_drones** (2 drones that make the construct immune until they are destroyed);
  - phase 3: + overload (ult), **new: self_repair** (channels for 4 s to heal 10 %; 15 % of max health in damage interrupts it and staggers it).
- **Combo:** charge → stomp → sweep_laser.
- **Minion:** Shield Drone, flying (also summoned by shield_drones).
- **Arena:** energy pylons (arena edit: purpur and end rod pillars) switch on at phase 2 and zap players near them every 4 s.
- **Anti-air:** laser tracks fliers, plus grounded.

### Ender Colossus (900 HP)
- **Moves:**
  - phase 1: void_slam, ender_beam, rift_blink (gap closer), **new: portal_ambush** (vanishes and reappears behind the farthest player, then grabs);
  - phase 2: + shulker_barrage, **new: healing_crystals** (3 end crystals on pillars; each heals 1 % per second until broken), **new: inversion** (levitation for every player within 16 blocks for 2 s, then a slam down);
  - phase 3: + gravity_well (ult), **new: rift_storm** (4 rifts that fire shulker bullets for 8 s).
- **Combo:** rift_blink → portal_ambush → void_slam.
- **Minion:** Riftling, a small end creature.
- **Arena:** end stone pillars rise and sink, as arena edits. They carry the healing crystals.
- **Anti-air:** inversion plus grounded.

### Astral Seraph (1,200 HP, flying)
- **Moves:**
  - phase 1: light_lances, wing_gust, dive (gap closer), **new: halo_disc** (throws its halo; it returns like a boomerang);
  - phase 2: + radiant_nova, **new: feather_storm** (a cone of blade feathers), **new: crystal_wardens** (summons 2 Crystal Wardens);
  - phase 3: + crystal_choir (ult), **new: judgement_beam** (a vertical beam that follows the target with a delay, warning circle).
- **Combo:** dive → wing_gust → light_lances.
- **Minion:** Crystal Warden, a floating crystal.
- **Arena:** crystal pillars (arena edit) at phase 2. While a pillar stands, the seraph takes 30 % less damage. Players break them.
- **Air:** chases fliers instead of grounding them.

### Nebula Leviathan (1,400 HP, flying)
- **Moves:**
  - phase 1: void_bite, nebula_breath, coil, **new: tail_whip** (a wide sweep behind it);
  - phase 2: + star_rain, **new: burrow_dive** (dives under the island and bursts up under a player, warning circle; gap closer), **new: starspawn** (summons 2 Starlings);
  - phase 3: + devour (ult), **new: gravity_tide** (alternating pull and push waves for 6 s).
- **Combo:** coil → void_bite → nebula_breath.
- **Minion:** Starling, a small star serpent.
- **Arena:** island edge blocks break away in phase 3 as arena edits, only where the island is at least 3 blocks thick.
- **Air:** chases.

### Sun Herald (1,600 HP)
- **Moves:**
  - phase 1: solar_flare, sunburst, corona_ring, **new: dawn_blade** (melee staff sweep in 3 hits);
  - phase 2: + eclipse, **new: sunspear_volley** (5 spears into warning lines), **new: solar_wind** (pushes every player away 8 blocks; gap breaker);
  - phase 3: + supernova (ult), **new: heliacal_rise** (rises 8 blocks and rains fire for 5 s; gap closer on landing).
- **Combo:** dawn_blade → sunburst → sunspear_volley.
- **Minion:** Ember Acolyte, a small robed fire spirit.
- **Arena:** sun-fire patches. They are a new block `sun_fire`: it never spreads, burns players standing in it, and is restored as an arena edit.
- **Anti-air:** sunspears aimed upward plus grounded.

### Void Sovereign (3,000 HP; 7 → 10 moves)
- **Moves:**
  - phase 1: void_cleave, void_meteors, black_hole, abyssal_rend, **new: shadow_step** (teleports behind the target and cleaves; gap closer);
  - phase 2: + wraith_call, collapse, **new: void_chains** (tethers up to 3 players for 4 s; moving more than 8 blocks away pulls them back and hurts them);
  - phase 3: + unmaking (ult), **new: abyssal_throne** (arena edit: the floor crumbles into the void in rings from the outside in for 20 s, then restores ring by ring).
- **Combo:** shadow_step → void_cleave → abyssal_rend.
- **Minion:** the existing Void Wraith, unchanged.
- **Arena:** the crumbling floor of abyssal_throne. Players stand on what remains.
- **Anti-air:** void chains pull fliers, plus grounded.

### Texts

- Every boss gets an epithet:
  - EN and DE;
  - key `boss.celestialascent.<id>.epithet`.
- Every new attack gets a hint line if it has a mechanic the player must answer, using the same key pattern as today's ultimate hints. Examples: break the shell, pop the bubble, break the pillars, keep moving.
- Each boss's language entries go in their own method in `LangGen` / `LangGenDe`, so that parallel work does not conflict.

## 3. Animations

**Per boss:**

| Animation | What it is |
|---|---|
| `idle` | 3 versions, one per phase; each phase also changes the posture: hunched, enraged, … |
| `walk` / `fly` | 3 versions, one per phase |
| `intro` | |
| `phase2`, `phase3` | |
| `death` | 140-tick sequence |
| `stagger` | |
| `attack.<id>` | one for every attack, including variants and the ultimate, each its own clip and at least as long as its attack |

That is about 20 animations per boss.

**Hurt flinch:** no `hurt` clip. The flinch on a hit is procedural and additive: the boss renderer tilts the bones the boss names in `flinchBones()` (default `body` and `head`; a model whose legs hang under `body` names its torso instead, so the feet stay planted) a few degrees away from the hit, on top of whatever the animations play, and eases it back within 8 ticks, at most once every 10 ticks. GeckoLib 4 has no additive blending between controllers, so a clip on its own controller would take over the bones it touches.

**Authoring:**
- Animations are written with the existing procedural pipeline: `tools/art/titans`, `tools/art/bosses`, `anim_helpers`, `Clip`.
- Each animation has key times for preview renders. The sheets are checked with `geo_preview.py`.
- Stage parts (`stage2_*`, `stage3_*`) must stay attached and animate with their parent bones.

**Quality bar:**
- clear anticipation, impact and follow-through;
- no limb clipping through the body;
- feet planted while standing;
- every attack recognisable from its pose alone.

## 4. Configuration (sub-project A part)

`cinematicScenes`, `arenaChanges` and `bossMinions` are added to `celestialascent-common.toml`, each with EN and DE comments. Everything else for modpacks comes in sub-project B.

## 5. Codex and JEI

- **New Codex chapter "Boss fights" / "Bosskämpfe":** covers warning zones, exhaustion, scenes, arena restoration, minions and the AI rules (no cheese).
- **Boss pages** list the new attacks with their counters.
- **JEI boss info pages** mention minions and exhaustion.

## 6. Tests

**GameTests:**
- **Attacks:**
  - every new attack and variant runs to the end without exceptions and deals damage to a survival mock player;
  - every combo runs its full chain.
- **Scenes:** the boss takes no damage during INTRO, TRANSITION and DEATH. The `stage_breaker` window starts when the TRANSITION ends.
- **Exhaustion:**
  - it triggers on 6 % poise and after an ultimate;
  - it gives +25 % damage before the cap;
  - there is a 20 s lockout.
- **Arena:**
  - edits are restored after death, discard, and save + reload;
  - a chest inside the area is untouched;
  - edits outside 32 blocks are refused;
  - `arena_protected` blocks are untouched.
- **AI:**
  - a projectile-only attacker triggers the gap closer or the ward;
  - an elytra or flying target gets `grounded`;
  - a hidden target triggers the cover rule.
- **Minions:**
  - the cap of 4 holds;
  - minions die with the boss;
  - `bossMinions=false` spawns none.
- **Config:** `cinematicScenes=false` skips INTRO.
- **Existing tests:** all keep passing. Fix the known flake in `BossAiTests.ultimate`: `setTarget(p)` before `forceAttack`.

**Showcase** (`client/Showcase.java` gets new steps). Each step is looked at with the Read tool:

| Step | What it shows |
|---|---|
| `boss2_<id>_intro` | letterbox and title card |
| `boss2_<id>_<attack>` | every attack at its impact frame, with its warning zone if it has one |
| `boss2_<id>_phase2` / `_phase3` | the transition frames |
| `boss2_<id>_stagger` | the boss staggered |
| `boss2_<id>_death_1..3` | three frames of the death sequence |
| `boss2_minions` | lineup of all minions |
| `boss2_<id>_arena_before` / `_during` / `_after` | before, during and after; `after` must match `before` |

Bosses that have one also get an anti-air shot.

## 7. Implementation order

1. **Framework plus pilot boss (Frost Titan):**
   - everything in section 1, the Frost Titan fully as in section 2, config, the Codex chapter and the tests;
   - this sets the template for the other bosses.
2. **Three parallel lanes on sub-branches of the framework branch:**
   - Titans: Tide, Storm, Magma;
   - Empire and Abyss: Sentinel, Colossus, Void Sovereign;
   - Stars: Seraph, Leviathan, Herald.

   Each lane does moves, animations, minion, arena, texts, tests and showcase for its bosses.
3. **Integration:**
   - merge the lanes;
   - run the full GameTest suite 3 times in a row;
   - run the full showcase, and look at every shot;
   - balance pass, so that fight lengths stay within ±20 % of 1.1.0 at the same gear (difficulty presets come in B);
   - merge into develop.

**Branch:** `feature/bosses-2`, worktree `C:\modwork\ca_feature\bosses2`.
