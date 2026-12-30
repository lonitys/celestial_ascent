# Lane guide: converting a boss to Bosses 2.0

This guide is for the three phase-2 lanes. Each lane converts three bosses on the framework phase 1 built. The Frost Titan
is the worked example throughout. A lane should be able to convert a boss from this guide alone; for the reasoning
behind a pattern, see `docs/bosses2/FROST-PILOT-NOTES.md` ("Patterns, one per kind of move" and "Animations").

Sources of truth, in this order:
1. the spec, `docs/superpowers/specs/2026-11-25-bosses-2-design.md`: §1 (framework), §2 (your boss's moves, numbers,
   minion, arena, anti-air), §3 (animations);
2. this guide;
3. the Frost Titan code, `src/main/java/com/celestialascent/titans/FrostTitan.java`, and its tests.

File references are `path:line` as of the end of phase 1 (branch `feature/bosses-2`). Java paths are under
`src/main/java/com/celestialascent/`, art paths under `tools/art/`. Line numbers drift as code changes: if a cited line
moved in your worktree, search for the method or field name.

## Contents

1. [Lane coordination](#1-lane-coordination)
2. [Order of work for one boss](#2-order-of-work-for-one-boss)
3. [Framework API cheat sheet](#3-framework-api-cheat-sheet)
4. [Hard rules](#4-hard-rules) (34)
5. [Animation checklist](#5-animation-checklist)
6. [Test checklist](#6-test-checklist)
7. [Showcase checklist](#7-showcase-checklist)
8. [Gotchas found in phase 1](#8-gotchas-found-in-phase-1)
9. [Open for phase 3](#9-open-for-phase-3)
10. [Per-boss pointers](#10-per-boss-pointers)
11. [The Frost Titan, commit by commit](#11-the-frost-titan-commit-by-commit)

---

## 1. Lane coordination

**Worktrees.** After phase 1 is reviewed, each lane gets its own worktree, branched from `feature/bosses-2`:

| Lane | Worktree | Branch | Bosses |
|---|---|---|---|
| Titans | `C:\modwork\ca_feature\bosses2-titans` | `feature/bosses-2-titans` | Tide, Storm, Magma Titan |
| Empire and Abyss | `C:\modwork\ca_feature\bosses2-empire` | `feature/bosses-2-empire` | Sentinel Construct, Ender Colossus, Void Sovereign |
| Stars | `C:\modwork\ca_feature\bosses2-stars` | `feature/bosses-2-stars` | Astral Seraph, Nebula Leviathan, Sun Herald |

Never push, never run `gradlew --stop` (the Gradle daemons are shared with other agents), never touch another lane's
worktree or `develop`. Commit after each boss, at least.

**Files each lane owns** (changes freely):

| Lane | Java | Art | Other |
|---|---|---|---|
| Titans | `titans/TideTitan.java`, `StormTitan.java`, `MagmaTitan.java`; its new minion classes in `titans/` | `titans/tide_titan*.py`, `storm_titan*.py`, `magma_titan*.py`, the minions' scripts; `timings/tide_titan.json`, `storm_titan.json`, `magma_titan.json` | its test classes (`TideTitanTests`, ...); its bosses' assets |
| Empire and Abyss | `empire/SentinelConstruct.java`, `EnderColossus.java`, `abyss/VoidSovereign.java` (and `VoidWraith.java` if needed); its minion classes | `bosses/sentinel_construct*.py`, `ender_colossus*.py`, `void_sovereign*.py`; its timings files | its test classes; its assets |
| Stars | `stars/AstralSeraph.java`, `NebulaLeviathan.java`, `SunHerald.java`; its minion classes; the new `sun_fire` block (plan, Phase 2) | `bosses/astral_seraph*.py`, `nebula_leviathan*.py`, `sun_herald*.py`; its timings files | its test classes; its assets |

**Shared files: small, additive changes only, each one listed in the lane's report**, so the phase-3 merge stays easy.
**Any file not in your owned list above is shared**, whether or not the table below names it. The obvious ones beyond
the table: `boss/BossTimings.java`, `BossClips.java`, `BossCombo.java`, `ZoneGround.java`, `ArenaLoot.java`,
`titans/TitanBoss.java` (shared by the Titans lane and the Frost Titan), `guide/*` and `compat/jei/*`.

| Shared file | What a lane may do |
|---|---|
| `boss/CelestialBoss.java`, `BossAttack`, `ArenaEdits`/`ArenaEditData`, `Hazard`, `LineWall`, `SpreadingRings`, `BossArtifacts`, `BossAi`, `BossMinion`, `Telegraph` | add a helper or hook; never change an existing signature or default |
| `core/Fx.java` | add an effect helper |
| `client/BossRenderer.java`, `MinionRenderer.java`, `HeadLookModel.java` | add, never change what the Frost Titan relies on |
| `client/Showcase.java` | add your own `<boss>Shots()` methods and one call each; do not edit the Frost steps |
| `client/ContentClient.java`, `titans/Titans.java`, `empire/Empire.java`, `stars/Stars.java`, `abyss/Abyss.java` | append your registrations (renderers, entity types, attributes) |
| `datagen/LangGen.java`, `LangGenDe.java` | only your bosses' own methods (`tideTitan()`, ...), already in place; then `./gradlew runData` |
| `datagen/EntityLootGen.java` | one empty loot table line per minion, as `EntityLootGen.java:63` |
| `animkit/` (`tools/art/animkit`) | add; never fork its contract into a script (`animkit.attacks`); the Frost Titan's animation file must stay byte-identical (rebuild it and compare) |
| `titans/validate.py`, `bosses/validate.py`, `titans/build_all.py` | add your bosses' and minions' entries (a bosses-family minion: one `MINIONS` entry in the unified contract, `docs/bosses2/PHASE3.md`) |
| the shared test classes (`AiRuleTests`, `Bosses2Tests`, `BossAiTests`, `AnimationTests`, `MinionTests`) | only the lines that name your boss (see "AI rule tests change" in section 8) |
| `tools/art/timings/*.json` | only your bosses' files; if a shared change rewrites all of them (`-PwriteTimings` after a blend change), say so |

The Empire and Stars lanes share the bosses family (`tools/art/bosses`): `bosses/validate.py`, `bosslib.py`,
`geo_preview.py`, `stage_preview.py` and `gen_stages.py`. Keep changes there additive and per boss.

**Each lane finishes** with the full GameTest suite 3 times in a row on its branch, all passing, and reports the counts.

---

## 2. Order of work for one boss

Do the steps in this order; each one builds on the last. The Frost Titan's commit for each step is in section 11.

### Step 1: existing attacks to windows and telegraphs

- Replace each `.duration(n)` with `.windup(w).active(a).recovery(r)` (`BossAttack.java:79-115`). The hit lands on the
  first ACTIVE tick: move it from `onTick` (`if (i == N)`) into `.onImpact(...)`.
- Every area attack with a delay gets a telegraph. Build it in `onStart` from the ground (`floor(p)`), keep it in a
  field and hit with `enemiesIn(zone)` in `onImpact`. Pattern: `slam`, `FrostTitan.java:173-182`.
- Replace `Fx.marker` telegraphs with warning zones.
- Replace raw `Scheduler.later` with `later()` / `laterUnlessDead()` (rule 4.1; your boss's raw uses are listed in
  section 10).
- Damage stays within the boss's 1.x range (spec §1.1): a new single hit lies between its weakest and strongest existing
  single hit.

### Step 2: new attacks, variant, combo, gap closer, anti-air, hiding

Follow the spec §2 entry of your boss. The pattern for each kind of move is in FROST-PILOT-NOTES ("Patterns"):

| Kind of move | Frost pattern | Frost code |
|---|---|---|
| area hit around the boss | 1, `slam` | `FrostTitan.java:173` |
| several waves | 2, `slam_triple` | `FrostTitan.java:367`, `tripleSlam` `:493` |
| wave along a line | 3, `ice_spikes` | `:185`, `spikeWave` `:455` |
| channelled cone | 4, `frost_breath` | `:200` |
| gap closer that moves the boss | 5, `frozen_grasp` | `:224` |
| anti-air | 6, `icicle_volley` | `:274`, `volley` `:630` |
| storm with hits inside it | 7, `blizzard` | `:293` |
| arena edit attack | 8, `glacier_wall` | `:328`, `raiseWalls` `:733`, `frostLine` `:744` |
| something falling onto a line | 9, `avalanche` | `:339` |
| ultimate with a zone per player | 10, `absolute_zero` | `:376`, `freezeCheck` `:652` |
| detonating what the boss left | 11, `shatter` | `:399`, `shatter` `:693` |
| stage change | 12, `onPhaseChange` | `:762`, `freezeColumn` `:782` |
| hiding | 13, `onTargetHidden` | `:1061` |
| combo and variant | 14 | `:168`, `:367` |

- **Variant:** a separate `BossAttack` with `.variantOf("<base>")` and its own animation; the base uses
  `.phases(0, n)` so the two never overlap (`slam` `phases(0, 1)`, `slam_triple` `phase(2)`). They share one cooldown lane.
- **Combo:** `BossCombo.of(id, links...)`; name the link forms that exist in the combo's stage (`BossCombo.validate`
  refuses a stage-3 combo naming `slam`).
- **Gap closer:** `.gapCloser()` with the range it closes, and a `.when(...)` that refuses targets it cannot act on.
- **Anti-air** (ground bosses): `.antiAir()`, a range that covers high targets, `.when(airborne)` exactly as the flying
  rule waits (see rule 4.9). Flying bosses (Seraph, Leviathan) have none: they chase.
- **Hiding:** override `onTargetHidden` with the spec's style: `breakCover(t)` (arena edit, teleports if refused),
  a pull, or the default teleport. Use `breakCover` only where an arena edit fits the boss (a titan smashing through a
  wall); a boss that blinks keeps the teleport. An attack started from a rule goes through `startAttackInternal`, never
  `forceAttack` (a test hook that throws in scenes).
- **Levitation** is a fine attack effect: the flying rule ignores height while the target is levitated.

### Step 3: arena edits and the `arenaChanges=false` fallback

- All block changes go through `arena().set(...)` or an edit group (section 3.4). Timed parts of the arena use timed,
  tagged edits; per-stage changes go in `onPhaseChange` (usually with `SpreadingRings`).
- For every edit path write the fallback that runs when `set` returns false or `LineWall.refused()` / the
  `SpreadingRings` refusal says so: a `Hazard` (a steady warning zone plus pulses). Frost: `frostLine`
  (`FrostTitan.java:744`), the frost field in `onPhaseChange` (`:762`).
- Decide your boss's "no ground" fallback for zones (rule 4.8).

### Step 4: the minion

- Entity: a `BossMinion` subclass (Frost: `titans/FrostShardling.java`): attributes through
  `BossMinion.minionAttributes(health, damage, speed, armor)` (health 20-40), `onHit` for its effect, sounds.
- Register: entity type and attributes (`titans/Titans.java:125`, `:143`), renderer
  (`client/ContentClient.java:21`, `MinionRenderer`), an empty loot table (`datagen/EntityLootGen.java:63`), name in
  `LangGen`/`LangGenDe`.
- The boss: `@Override protected EntityType<? extends BossMinion> minionType()` (`FrostTitan.java:142`). The stage
  changes then call 2 and 3; summon attacks call `summonMinions(n)` (cap 4 alive).
- Art: same pipeline and materials as its boss (`titans/frost_shardling.py`), animations `idle`, `walk` (or `fly`),
  `attack`, `spawn`, `death` (`BossMinion.animationNames()`), validated (`titans/validate.py:44`).
- The Void Sovereign keeps its Void Wraiths: no `minionType`, `minionsOnStageChange()` false, `shownMinion()` names
  the wraith (`GuideTests.shownMinionsMatchTheBosses` checks this).

### Step 5: the full animation set

About 20 clips: `idle`, `idle_p2`, `idle_p3`, the move loop (`walk` or `fly`) and its `_p2`, `_p3`, `intro`, `phase2`,
`phase3`, `death` (140 ticks), `stagger`, and `attack.<id>` for every attack (no `hurt`: the flinch is procedural).
Then `fullAnimationSet()` returns true (`FrostTitan.java:807`). Section 5 is the checklist.

### Step 6: texts

- In your boss's own method of `LangGen` and `LangGenDe` (Frost: `LangGen.java:438`, `LangGenDe.java:477`): the epithet
  is there already; add a hint for every new attack the player must answer (`message.celestialascent.hint.<attack>`),
  shown with `hint("<attack>")`.
- German numbers: a decimal comma and a space before the percent sign ("2,5 Sekunden", "6 %"; in a lang string the
  percent sign is doubled, "6 %%"). `GuideTests.bossFightsChapter` shows how to check numbers against the code.
- `./gradlew runData`, commit the generated `src/generated/resources/.../lang/*.json`.

### Step 7: tests

Section 6.

### Step 8: showcase

Section 7. Look at every shot.

### Step 9: notes

Write `docs/bosses2/<BOSS>-NOTES.md` (or a section in your lane's notes): the patterns you added, numbers, timings
table, pitfalls, every shared-file change. The coordinator merges them in phase 3.

---

## 3. Framework API cheat sheet

Names as they are at the end of phase 1. `CelestialBoss` methods are on `this` inside a boss.

### 3.1 `BossAttack` (`boss/BossAttack.java`)

```java
BossAttack.of("id")                        // id = animation "attack.<id>"
    .phase(min) / .phases(min, max)        // stages 0..2 it runs in; allowedIn(phase)
    .range(min, max).cooldown(t).weight(w) // weight >= 1
    .windup(w).active(a).recovery(r)       // windows; active(n) is required with windows (validate())
    .mobile()                              // may move in WINDUP and ACTIVE (never in RECOVERY)
    .when((b, t) -> ...)                   // extra start condition
    .ultimate()                            // stage-3 ultimate: exhausts the boss when it completes (a cut one does not)
    .gapCloser() / .antiAir()              // the AI rules start these (BossAi)
    .persists()                            // keeps running when its target dies or is lost: channelled area moves
                                           // that hit whoever stands in the zone; t may then be NULL in onTick/onImpact
    .variantOf("base")                     // an attack of the same boss (Bosses2Tests.variantsNameAnAttackOfTheirBoss);
                                           // shares the base's cooldown lane (baseId())
    .chainSkipsWindup()                    // as a chained combo link, starts on its impact; needs attack.<id>_chain
    .animation("attack.other")             // stand-in clip until its own exists; .noAnimation() for test attacks
    .onStart((b, t, i) -> ...)             // once; i = 0, or the impact tick for a chain link that skips its windup
    .onTick((b, t, i) -> ...)              // WINDUP and ACTIVE ticks; never in RECOVERY
    .onImpact((b, t, i) -> ...)            // once, on impactTick() = windup, before that tick's onTick
    .onEnd((b, t, i) -> ...)               // every end path; t may be NULL; ordinary (never ultimate) damage
```

Windows: `window(tick)` WINDUP / ACTIVE / RECOVERY; `duration()` = sum; `impactTick()` = windup. Boss side:
`currentAttack()`, `currentWindow()`, `inRecovery()`, `currentCombo()` (server only). `abortAttack()` ends the running
attack early from anywhere, also from its own callbacks. Tests: `forceAttack(id, target)`, `forceCombo(id, target)`;
the boss's own rules: `startAttackInternal(a, target)` (refuses quietly in scenes, staggered, dying).
`canStart(a, target)` tells whether an attack could be picked now; `setCooldown(a, ticks)` is a test hook.

**A lost target** (it died, left, turned creative, or the boss dropped it) ends the running attack at once by default:
right for a targeted move (a beam that follows its target, a grab, a lunge). An attack marked `.persists()` runs to its
normal end instead, so its zones stay and its `later()` hits come: in a group fight the first player to die no longer
takes a storm away from everyone else. From the tick the target is lost, its `onTick` and `onImpact` get `t == null`
(or the boss's new target once it picks one) and the boss stops turning toward it. So its code never needs the live
target: it hits through its zones (`enemiesIn(zone)`), and anything aimed at the target is aimed in `onStart` and kept
in a field (check `isEnemy(e)` before acting on a captured entity, which may be dead). A stagger, a scene (stage change,
death), `abortAttack()` or a forced attack still end it. In a combo the next link starts only with a target: without
one the combo ends with the persisting link (`BossLifecycleTests.persistingZoneOutlivesItsTarget`,
`comboEndsAfterAPersistingLinkWithoutTarget`).

### 3.2 Telegraphs and scheduling (`CelestialBoss`)

| Call | Use |
|---|---|
| `Telegraph.circle(c, r)`, `ring(c, in, out)`, `line(a, b, halfWidth)`, `cone(apex, dir, halfAngle, reach)`, `square(c, dir, half)` | shapes; `t.contains(pos)` is the hit test; `t.steady()`, `t.grown(reach)`; `t.throughGaps()` (B3b final fix 2) draws a big zone's columns without ground within 3 below flat at its own height instead of leaving them open (synced as `WarningZone.isThroughGaps`), for a hit whose column reaches deeper than the zone's usual 3: only the First Ascendant's over his islands; every other zone leaves it off |
| `telegraph(t)` / `telegraph(t, color)` | the running attack's zone, full on its impact tick; only in WINDUP, at least 2 ticks before the impact (`:1398`) |
| `telegraph(t, color, ticks)` | a zone with its own timing: later waves, staggered hits, steady hazards (`:1420`) |
| `t.moving()` with `telegraph(t, color, n + 1)` every `n` ticks | one step of a sweep (a wall closing in, a lava wave, a sun ring): a steady zone at full strength from its first tick to its last, no fade in or out (a plain `steady()` zone of 3 ticks never gets past ~15 %). Re-make it every `n` ticks where the sweep is then, with a life of **`n + 1`**; the client draws only the newest step, so the one-tick overlap never shows twice and never leaves a gap (`WarningZone.takesOverFrom`: same shape and colour, within 8 blocks, made in the older step's last tick or later). Not `n`: the old step goes on the tick the new one comes, and from a `later()` the client can miss a frame between them. Not more than `n + 1`: the extra ticks show both. Owned and hit-tested like any steady zone; `steady()` and `moving()` replace each other (the last wins) |
| `telegraphChannel(t, ticks)` | the running attack's steady area while it lasts, gone on every end path; only for the attack running now, from its callbacks or its own `later()` while it runs (`:1434`) |
| `later(ticks, r)` | a delayed part of the attack: dropped if the attack ended early or the boss died; nested `later()` and zones keep the outer run (`:1479`) |
| `laterUnlessDead(ticks, r)` | hazard pulses and cleanup: runs unless the boss is dead or gone, whatever happens to the attack (`:1499`) |
| `laterUnlessRemoved(ticks, r)` | a scene clip's own effects once begun (the intro shell bursts even if the boss is killed mid-intro) (`:1512`) |
| `asUltimate(r)` | a delayed ultimate hit counts as ultimate damage (`:1574`) |
| `hint(key)` | action-bar hint to players within 48 blocks on each axis (`playersNear(48)`: the boss's box grown by 48, a box, not a radius) |
| `stageColor()` | the boss's accent colour (zones, bar, hints) |

### 3.3 Combos (`boss/BossCombo.java`)

`BossCombo.of("id", "link1", "link2"[, "link3"]).phase(min).weight(w).cooldown(t).range(min, max)`, added to
`combos` in `registerAttacks()`. `validate` (at construction) refuses: fewer than 2 links, a link not of the boss, a
phase in which a link cannot run, a link repeating the one before, an ultimate anywhere but last, a duplicate id.
Links chain on the tick the previous one ends, without the global cooldown; a link cut short ends the combo, and so does
a link that ends without a target (a `.persists()` link whose target was lost and not replaced). Each link starts its
own cooldown; the combo's starts when it ends.

### 3.4 Arena edits (`boss/ArenaEdits.java`, `boss/ArenaEditData.java`)

| Call | Meaning |
|---|---|
| `arena().set(pos, state)` | a plain edit, restored at the end of the fight; returns false when refused |
| `arena().set(pos, state, tag, expiresAt)` | a layer with a tag and an expiry (game time; `ArenaEditData.FOREVER`: with the fight) |
| `arena().group(tag, expiresAt).set(pos, state)` | the same for a group of edits |
| `arena().positions(tag)` | where the tag's edits still stand (read from the saved record: also after a reload) |
| `arena().expire(tag)` | ends the tag's layers now, as their expiry would |
| `arena().restore(positions)`, `restoreAll()`, `count()`, `allowed()` | restore early; whether `set` edits can happen at all (signals stand regardless) |
| `arena().signal(pos, state, tag, expiresAt)` | a signal of the fight on the boss's own arena (B3a: his gate lamp lit): the block there turned into another state of itself, recorded and restored as every edit, but asked of neither switch nor claim, so it stands where `set` is refused. Never for a change of the ground: the block, its fluid and its collision shape must stay the same, and anything else is refused (a block waterlogged, a trapdoor opened, a slab made double) |
| `ArenaEdits.fixed(tag)`, `ArenaEdits.isFixed(tag)` | a fixed tag (the prefix `fixed/`): the boss's edits under it break only for a creative player (`TrialEvents.onBreak`); a plain tag's edits a player may break in a running arena (decision D9: the rods are there to be broken). The First Ascendant's floors, lit lamps and cover are fixed |
| `TrialEvents.editGuarded`, `onToolModify`, `onWax` | a survival player's tool change (an axe's strip or scrape, a shovel's path, a hoe's tilling) or wax on any boss's edit is refused, in every level and for every boss: the restore would otherwise find a player's block and keep it, the original lost (the oxidized-copper leak) |
| `ArenaEdits.NATURAL_GROUND` | tag of natural ground a boss may cover (soil, sand, gravel, stone, snow, nether and end ground) |

Layers stack: when a layer ends, the block becomes the layer under it, or the original once none is left. Timed layers
end in the level's own tick, also with the boss unloaded and after a restart; one due in an unloaded chunk ends as the
chunk loads. A player's block over an edit wins: it stays, the original drops as an item (lossless).
Ice and frosted ice where the boss put water (the cold froze an edge source, a Frost Walker crossed it) are still the
boss's water, not a player's block: the restore or expiry puts the original back, with no ice and no water left.

**`set` refuses** (returns false, changes nothing) when: arena changes are off, mob griefing is off there or a claim mod
refuses; the position is more than 32 blocks (horizontally) from the boss's home, unloaded or outside the build height;
the block has a block entity, is in `celestialascent:arena_protected`, is unbreakable, is part of a two-block thing, or
is portal-frame obsidian; it holds a fluid the boss did not place; the change would leave sand or a stalactite without
support; lava could pour in, or water or ice would touch lava; another boss owns the position. Placing fire, lava, a
gravity block, a block entity or half a two-block thing is a programming error: it throws in development.

### 3.5 Helpers for lingering things

| Class | Calls |
|---|---|
| `Hazard` | `Hazard.start(boss, area, ticks, every, e -> ...)`: steady zone plus `laterUnlessDead` pulses on `enemiesIn(area)`; `discard()`, `gone()`, `area()`, `until()` |
| `LineWall` | `LineWall.columns(boss, from, to, thick)`, `LineWall.raise(boss, columns, height, row -> state, rowDelay, group)`; `refused()`, `blocks()`; only into free space (a creature keeps its column free) |
| `SpreadingRings` | `SpreadingRings.spread(boss, centre, radius, step, minShare, column, onRefused, onDone)`; `step(radius, sceneTicksLeft(), preferred)`; column function returns `CHANGED`, `NOTHING` or `REFUSED`; refusal decided for the whole area |
| `BossArtifacts` (`artifacts()`) | `spikes(tag, list, zone, until)`, `hazard(tag, hazard, reach)`; edit groups by tag automatically; `any(tag)`, `zones(tag, reach)`, `burst(tag)`; `BossArtifacts.zonesAround(blocks, halfWidth, reach)` |
| `Fx` | `spike`, `fly`, `fall`, `block`, `reshape`, `warn`, `bolt`, `cone`, `ring`, `line`; every display carries `Fx.TAG` and is dropped on load |

### 3.6 Targets and allies

| Call | Meaning |
|---|---|
| `enemiesIn(Telegraph)`, `enemiesIn(Vec3, r)`, `enemiesIn(AABB)` | alive, not an ally, no boss, no spectator or creative player (`:494-512`) |
| `isEnemy(e)` | the same test for one entity (`:524`) |
| `isAlly(e)` | itself, its minions and their projectiles (`:710`): their damage never reaches the boss, adds no poise and is no ranged evidence, the ward does not reflect their projectiles, and the boss's hits and shockwave spare them |
| `BossKnockback.Ally` | an interface for a helper that fights on a boss's side without being a `BossMinion` (the Void Sovereign's Void Wraiths, vexes underneath: `VoidWraith implements BossKnockback.Ally`). While its `fightsForBoss()` says true (a wraith with its Sovereign), its hits knock back as a boss's do, made safe (`BossKnockback.bossSide` counts it), and its own knockback on top of a hit goes through `BossKnockback.knockback`; a wild one answers false and keeps vanilla's knockback. Being an `Ally` is about knockback only: whether the boss's effects spare it is the boss's own `isAlly` (the Sovereign overrides it to count its own wraiths), and it does not count toward the minion cap |
| `hitTarget(e, dmg)` / `hitArea(c, r, dmg, kb)` | scaled boss damage; never to an ally |
| `strike(e, dmg)` | `hitTarget` that returns whether the hit landed (`hurt` returned true; a stronger hit within the immunity lands for the difference). A hit blocked by a shield counts as landed: true, no health taken, so a retry does not cost the shield more durability. False when damage immunity or spawn invulnerability swallowed it (a raised shield changes nothing there), or for an ally. Mark a target struck only when `strike` returns true, so a swallowed hit is tried again |
| `strikeHazard(e, dmg)` | `strike` for an area or environmental hazard: the boss's `celestialascent:boss_hazard` damage (`BossHazardDamage`), which no shield blocks and which knocks nobody back. Burns, streams, pools, fire patches, damage over time (auras, pulsing fields, `Hazard` pulses), what falls from above (rain, globs, meteors, strikes from the sky) or rises from below (geysers, pillars, a cave-in), an expanding nova aimed at no one. Directed blows stay `strike` (blockable, knocked back from the boss): melee, charges, projectiles, beams aimed at a player, a shockwave round the boss. A push the hazard gives on purpose (a geyser's lift) is the move's own. `strike(e, dmg, hazard)` is the one both go through: override that one to see every hit. The classification of every boss's hits: `docs/bosses2/PHASE3.md`, "Hazards and blows" |
| `strikeAnnounced(e, dmg)` | `strike` for a blow the boss showed coming though its target stands in no zone's outline (the Void Sovereign's chains yank whoever is beyond their ring): no player's dodge works against it. A blow in a zone needs nothing: the zone bars the dodge (`zoneCovers`). |
| `ground(x, z, fromY)`, `floor(p)` | the ground under a point (`:536`, `:545`) |
| `groundUnder(e)`, `groundUnder(x, z, feetY)`, `groundAtFeet(x, z, feetY)` | the ground under a creature (or a spot by it) for a zone under it: `ZoneGround.groundUnder`, from its feet down at the very point, so a player in a low hut gets the zone on the hut's floor (not the roof `groundY` finds from 2 blocks over the feet), and one in a door, on a ladder or in an open trapdoor the floor it stands on. `groundUnder` falls back to `ground` where there is none; `groundAtFeet` gives null (phase 3) |
| `holdFacing(p)`, `faceTowards(p)`, `front(fwd, heightFrac)` | aim |
| `playersNear(r)`, `home()`, `horizontalDistance(e)` | |

### 3.7 Scenes, effects and the animation hooks

| Hook / call | Use |
|---|---|
| `onPhaseChange(newPhase)` | the stage change's arena edits and visuals, at the start of TRANSITION (no damage) |
| `onIntro(ticks)` | what the intro clip needs around the boss (Frost: the ice shell, `FrostTitan.java:842`) |
| `deathFx(sl, deathTime)` | the DEATH scene's effects, every tick from deathTime 1 (default: the 1.x smoke) (`CelestialBoss.deathFx`; Frost `FrostTitan.deathFx`) |
| `safeDropSpot(sl)` | where the death drops that would come at the boss land (absent recipients' loot, the plain loot, the XP): the boss with ground within 16 blocks under it (not lava or fire), else the nearest recipient alive in the level, else on top of `home()`'s ground, else at the boss held (no gravity); loot at a present recipient's feet is unchanged (`CelestialBoss.safeDropSpot`) |
| `sceneTickOf(scene, clipTick)` | the scene tick on which the clip shows `clipTick`, lag and speed included; fixed per scene (`CelestialBoss.sceneTickOf`; the art scripts: `animkit.timings` `scene_tick` / `clip_tick`). An effect fired on a beat finds the body at `clip_tick` of its first scene ticks: check a point it anchors to there, in both modes (the Void's `flash_ticks`) |
| `clipLag()` | `animTransition() + 1`: how far a scene or stagger clip shows behind the server at speed 1 (`CelestialBoss.clipLag`; `TIMINGS.lead_scene`). A veterans' intro beat shows only if `scene_tick("intro", "veteran", beat)` is under 40 |
| `attackClipLead()` | the attack blend (4 for a converted boss): how far attack clips are baked early |
| `animTransition()` | "main"'s blend: 5 for every boss (parts that spin freely spin in the renderer, `spinningBones()`, keyed by no clip) (`CelestialBoss.animTransition`) |
| `walkSpeed(phase)`, `exportWalk(x)` | a walker's steady ground speed per stage (vanilla's travel at full speed), exported as `walk_speed` and `stage_size`; the walks stride by it (TitanAnimTests / StarsAnimTests / EmpireAnimTests hold it to the game) |
| `spinningBones()`, `spinSpeed(moving)` | parts that spin on their own (bone, degrees a tick, axis; `SpinningBone`), turned by `client.HeadLookModel` after the clips on the entity's own time, and how fast now (eased in); no clip may key their rotation (`AnimationTests.spinningBonesAreNeverKeyed`). Storm Titan, Astral Seraph, Sun Herald, Void Sovereign |
| `sceneSpeed(scene)`, `sceneLength()`, `sceneTicksLeft()`, `sceneStart()` | the running scene's speed, length, time left and start |
| `fullAnimationSet()` | true once the full set exists: `AnimationTests` then checks it strictly (`:2492`) |
| `flinchBones()` | bones the procedural flinch tilts (default `body`, `head`) (`:1834`) |
| `exportTimings(Extras x)` | points and beats your clips and gameplay share (`x.point(name, Vec3)`, `x.beat(clip, name, ticks...)`) |
| `skipIntro()` | test and screenshot hook (summons: `{IntroDone:1b}`) |
| `passiveTick(target)` | what the boss placed in the arena (pools, streams, fire patches, pits, pylons, rifts, the burn clock over them); runs outside scenes, also while staggered |
| `auraTick(target)` | the boss's OWN auras and ambient attacks (the Magma heat, the Storm's strikes from the sky, the Void darkness, the Herald's kindling); runs outside scenes and never while staggered, before `passiveTick` (phase 3) |

### 3.8 AI rules

`BossAi` runs every 10 ticks after the scene and stagger guards: the ranged rule (starts the `gapCloser()` attack, else
raises the ward), the flying rule (starts the `antiAir()` attack, else the `GROUNDING_PULSE`), the hiding rule
(`onTargetHidden`). `BossAi.groundTarget(boss, t)` grounds and pulls a target down, never into lava or the void: where
the pull would come down there (followed all the way down, `SafePush.descent`), the flier gets a flat steer to the
nearest safe ground within `RESCUE_RADIUS` and Slow Falling for that descent (Grounded at least as long), both renewed
while it is still in the air, Slow Falling taken away as it lands. With no safe ground in reach it only floats: Slow
Falling renewed while it is in the air, but Grounded keeps its normal `GROUNDED_TICKS`, so it can glide or fly away once
that ends (a standing rule: never kill through the void); gliding or flying again ends that descent, and the flying rule
grounds it again. A passenger counts as down; a target that never falls (`SafePush.falls`: a Ghast, anything without
gravity) gets no descent and, where the pull is unsafe, no pull. Call it once per hit, never every tick: each call decides afresh. Known limit: the steer ignores collisions (a wall or ceiling on the way) and the
player's own steering.
`breakCover(t)` opens the line of sight through arena edits, teleporting if refused.

**Never apply a long Grounded yourself.** Each `groundTarget` call cuts any Grounded longer than `GROUNDED_TICKS` back to
that, whatever gave it, so the next anti-air hit would end yours early. Worse, a raw Grounded takes Slow Falling away
and keeps a flier from gliding outside the safe-descent rules, which breaks "never kill through the void". Ground
through `groundTarget`, which also sets the longer Grounded a safe descent needs.

### 3.9 The timings file

`./gradlew runGameTestServer -PwriteTimings` writes `tools/art/timings/<boss>.json` for every boss from the registered
attacks plus `exportTimings`; `TimingsTests.timingsFilesAreCurrent` fails while a checked-in file differs. The art
scripts read it (`animkit.timings`). Numbers are doubles (points) or ints (beats); arrays compare in order, so
re-registering attacks, beats or points in another order makes the file stale (on purpose: the scripts read them in
order too). After any timing change in Java: rewrite the files, then retime the clips the asserts name.


### 3.10 Fx 2.0: real effects (`core/Fx2.java`, `core/Fx2Hits.java`, `core/Fx2Shapes.java`)

Spec: `docs/superpowers/specs/2026-11-29-bosses-2-fx-design.md`. Elemental attacks are drawn as real geometry with the
vanilla textures (waves, lava, ice, light, lightning) instead of particle clouds. The server only **describes** an
effect; every client draws it as a pure function of its spec and the ticks since it started. Effects never decide a hit:
hits stay zone based (rule 14).

```java
Fx2.Handle wave = fx(Fx2.wave(from, to, halfWidth, height, ticks));     // CelestialBoss.fx: server only
fx(Fx2.pool(floor(position()), 6, 80).material(Fx2.Material.LAVA));
fx(Fx2.bolt(sky, strike, 6).color(0x9FC4FF).with(Fx2.FLASH));
wave.stop();                                                            // ends it early (fades out on the clients)
```

| Builder | Shape | Sizes (`width`, `height`, `inner`) and time |
|---|---|---|
| `Fx2.wave(from, to, halfWidth, height, ticks)` | water: a crest with a gentle back and a steep concave face rising as it travels `from` to `to`, curling into a thin lip over a barrel, breaking (peeling along the crest) into rolling white water and spray, draining with foam left on it; lava: a heavy, crusted, bulging nose that slumps | travels `ticks` at constant speed, breaks in `Fx2Hits.WAVE_BREAK` (20) more (each part of the crest a few ticks earlier or later: `waveBreakStart(spec, u)`); its ends taper over 22 % of its width; `.gaps(mask)`: 32 lanes across, bit set = water |
| `Fx2.wall(from, to, height, ticks)` | wall along the line: rises, holds, falls | `.width(t)` thickens its ripple; `.gaps(mask)` along it |
| `Fx2.whirlpool(centre, radius, ticks)` | a wide, shallow bowl on the ground sloping into a dark throat, a raised churning lip with a foam ring and spray, many thin spiral foam streaks over 3 or 4 main arms turning on it, spray spun up out of the eye (the Tide Titan's whirlpool) | a funnel with `VORTEX`: `inner` the eye (a sixth), `.spout(h)` adds a spinning spout `h` high; `COUNTER_CLOCKWISE` |
| `Fx2.funnel(base, radius, height, ticks)` | spinning cone with spiral streaks (waterspout, gravity well, eye wall) | top radius, bottom `inner` (default a fifth); `COUNTER_CLOCKWISE`; `Fx2.funnelAlong(base, tip, radius, ticks)` one lying any way, its narrow end on `base` (a maw's vortex, a rift) |
| `Fx2.tube(from, to, radius, ticks)` | jet: head shoots out, holds, tail follows | `.height(arc)` bulges it, `.inner(r)` tapers it |
| `Fx2.pool(centre, radius, ticks)` | disc with ripples: spreads, holds, shrinks | `.inner(r)` makes a ring, `.height(h)` the ripples |
| `Fx2.dome(centre, radius, ticks)` | dome growing with a wobble, popping at its end | `.height(h)` its vertical radius; `SPHERE` a whole bubble |
| `Fx2.bolt(from, to, ticks)` | branching lightning, 2 to 4 branches, flickers 2 to 8 ticks | glow `width`, core `inner`; `FLASH` calls the sky-flash hook |
| `Fx2.arc(from, to, ticks)` | crackling arc, re-forms every 2 ticks (chain lightning, zaps, tethers) | glow `width`, core `inner` |
| `Fx2.blizzard / rain / embers / stardust / motes(base, radius, height, ticks)` | a volume (`Kind.VOLUME`): flakes or streaks filling a cylinder on `base`, wrapping inside it, thinning out round warning zones; the camera inside gets a capped local fog (whiteout, haze, void dark) | `.wind(x, y, z)` blocks a second (blizzard: east 11 by default; `to` holds it, no position), `.density(d)` (0 to 4), `.inner(r)` a hollow middle, `Fx2.volumeBox(base, halfX, halfZ, height, ticks)` a box; fills in over its first ticks, thins over its last |
| `Fx2.beam(from, to, radius, ticks)` | a beam: a scrolling hot core in a coloured glow, soft tapered ends, flares where it starts and ends (capped: never past 1.8 and 2.4 blocks, nor far past its core; a big flare gets 16 wedges, so a wide pillar has no cap the size of a house over it; beams 0.3 to 0.8 wide look as before) | glow `width`, core `inner` (a third); shoots out over a sixth of its life, never under 1 or over 6 ticks (`beamReach`, `beamExtend`), thins over its last quarter (`beamScale`); `PULSE`; light (default; `.color` for lasers and repair beams) or void (a dark core). A pillar onto a circle: a modest beam (about 1 wide, core 0.5) and a pool of light the circle's size where it lands, its hit the circle's column; a beam the circle's width reads as a slab |
| `Fx2.debris(from, landing, spread, piece, ticks)` | pieces thrown from `from` on arcs, landing within `spread` of `landing` (its height is the floor), bouncing and sliding to a stop, sinking away at the end | `Fx2.Piece`: `ICE_SHARD`, `ROCK`, `LAVA_BOMB` (glowing, crusting, ember trail), `FEATHER` (swings down; `.color` tints it and draws it full bright: feathers of light), `ARMOR` (`.color` tints it), `STAR` (glowing, sparkling trail), `END_STONE`; `.count(n)`, `.height(h)`: each arc tops out 0.55 to 1.15 times `h` above the higher end, `.inner(s)` the size |

Every spec: `.material(WATER | LAVA | ICE | LIGHT | NEBULA | VOID | CLOUD | FIRE)` (water by default, its biome's water colour pulled toward a clear
ocean teal; lava cools in steps, molten, torn crust, closed crust of plates of very different sizes with glowing cracks, hottest at a wave's nose and a pool's middle, and sheds embers; ice is faceted crystal, its shards, visual only, standing above a wall's low slab, out of domes, on frost pools; nebula is violet, rose and teal gas with stars in it, glowing faintly, a rose edge; void is near-black violet with faint veins of light and a violet edge), `.with(Fx2.SPREAD)` (a pool or a dome spreads at constant speed over its whole life, `width / ticks` blocks a tick, a ring pool keeping its band, and fades over its last few ticks: a nova's ring, a shockwave, an expanding shell; its hit reads `poolRadius` / `poolInner` / `domeScale`, as the Seraph's nova and the Herald's corona do; a ring pool with it runs its grid round and across its band,
`Fx2Shapes.ringGrid`, so an arena-wide ring costs its band, not its area), `.with(Fx2.RIM)` (looks only: a
light dome or bubble drawn as a rim of light, clear where it is seen face-on and bright edge-on, so a big shell over the arena
reads as a shell, not a grey moon or fog: the Herald's supernova and corona, the Seraph's bubbles; a void dome (the polish
pass) clear face-on, dark edge-on with a violet glow laid along its silhouette: the Empire bosses' blasts; not for a
low dome a player looks across from eye height, which is edge-on all over and turns white, or solid dark for void),
`.with(Fx2.RING)` (a standing ring pool on its ring grid, as a `SPREAD` one: its cost follows its band, see the polish
pass below), `.color(rgb)` (0: the material's own; bolts default white-blue: Storm `0x9FC4FF`, Seraph `0xFFD36B`,
Sentinel and Void `0xB06BFF`), `.seed(s)` (0: the boss picks one), `.with(Fx2.NO_BAND)` (no foam or glow band). A volume's
material picks what fills it: ice snow, water rain, lava embers and ash, nebula star dust, void motes, light glints.

**Ids are append-only.** A kind and a material go over the wire as their ordinals (`BossFxPayload`): FX-2 appends new
kinds (beam, ...) and materials at the end of `Fx2.Kind` / `Fx2.Material`, never reorders or removes one. A client that
gets an id it does not know drops that effect and logs it once (`Kind.byId` is null), so an old client never draws a new
kind as an old one; `isSheet()` names the sheet kinds, so a new kind is no sheet unless it says so. Every id is
pinned by `Fx2Tests.kindAndMaterialIdsAreSafe` (stage c appended one material, `CLOUD`, id 6). Bump the payload
registrar version (`core/Net.java`, now `"10"` with D1's arrow motion) whenever a payload is new or its layout or decoding changes.

**What the framework does for you.** `fx` sends the spec to every player tracking the boss. An effect longer than
`BossFx.LONG` (40) ticks is sent again, with the ticks it has run, to a player who starts tracking the boss later, so a
late joiner sees it at the right point. Death (`die`) and removal end every effect of the boss; the DEATH scene may start
its own (from `deathFx`). Nothing is saved: after a chunk unload (which never calls `remove()`, trap 11) the clients drop
the effects with the entity, and the boss that loads again has none. Clients also end an effect on its own life, so a
missed stop never leaves one behind, and keeps at most 64 effects per boss and 512 in all (past that the one that ends
soonest goes: an arena-wide whirlpool started long ago stays). A spec that cannot be drawn (`Spec.problem()`: not finite,
a position past 30 million blocks, sizes past 64, life past 12 000 ticks, a wave without a direction) throws in
development like `Fx.warn` and is fixed in production; `fx` then refuses positions outside the level's world border, on
the spec as it is sent (a fixed one too). `.quality(n)` (one quality whatever the client's setting) is the showcase's
side-by-side hook: a production server strips it.

**Pattern: the hit front is the `Fx2Hits` function the effect is drawn with.** Where an effect moves, the hit logic
reads the same pure function as the renderer, never a speed of its own, so what players see and what hits them cannot
drift apart. Every function a hit may read lives in `core/Fx2Hits.java`, pinned by golden values
(`Fx2Tests.hitFrontsAreUnchanged`, `hitTimingsAreUnchanged`); the looks live in `Fx2Shapes` and the client painters, so a
visual tweak can never move a hit. Check what the front **swept since the last tick**, never a band at whole ticks only
(a wave faster than 1.8 blocks a tick would jump over a player standing between two bands):

```java
Fx2.Spec spec = Fx2.wave(from, to, HALF_WIDTH, 4, STEPS);    // its line zone: telegraph(Telegraph.line(from, to, HALF_WIDTH), color, STEPS)
Fx2.Handle wave = fx(spec);
Set<LivingEntity> struck = new HashSet<>();                  // consecutive sweeps overlap: strike each target once
for (int k = 1; k <= STEPS; k++) {
    int step = k;
    later(step, () -> {
        for (LivingEntity e : enemiesIn(Fx2Hits.waveSweepBox(spec, step - 1, step))) {
            // swept since the last tick, in a lane with water, no higher than the crest drawn at that lane
            if (struck.contains(e) || !Fx2Hits.waveHits(spec, step - 1, step, e.position())) continue;
            if (strike(e, DAMAGE)) struck.add(e);
        }
    });
}
```

**Hit with `handle.spec()`, the spec as it was sent.** `fx(spec)` sends a copy with its seed filled in (`BossFx.start`:
a seed of 0 gets a random one), and shapes vary with the seed (a wave's crest height along it, about a quarter of its
height either way, and where it breaks; a funnel's wobble; a turbulent tube), so a hit that reads a shape reads the spec
the handle returns, never the local one it was built from: in the recipe above, `Fx2.Spec spec = wave.spec() != null ?
wave.spec() : local` (the local spec only where the handle has none), or seed the spec before sending it
(`.seed(random.nextLong() | 1L)`). The same for a jet's `tubeHead`, a wall's `wallHeight`, a funnel's `funnelRadius`. An
effect started late (`fxStartedAgo(spec, k)`, the Tide's pre-rolled tsunami) is hit at its own time: `waveHits(spec, t0
+ k, t1 + k, pos)`. A golden test of a shape builds it with a fixed seed. Pinned by `MagmaTitanTests.hitsReadTheSpecsAsSent`
and `StormTitanTests.eyeWallHitsReadTheSpecAsSent` (the hit's spec is the spec of an effect the boss runs, seeded).

`Fx2Hits.waveFront(spec, t)` moves at constant speed, as a line zone with the same path and life fills (the zone's
fill front is the wave's foot: `fx_gallery_wave_zone_t*`). `waveSweep` reaches every point of the path once at any speed
(`waveSweepHitsEveryPointOnce`); `waveBand(spec, t, depth)` is the band at one moment (kept, pinned). `waveHits(spec, t0,
t1, pos)` is the whole hit test: the sweep, `covers`, and a vertical check against the crest drawn at that lane
(`Fx2Shapes.waveCrestTop`, plus a quarter block), so a tall wave reaches a player on a pillar (a zone's own `contains`
stops 2.5 blocks up) and a low one rolls past under them (`waveHitsFollowTheDrawnCrest`); `waveSweepBox` is the box to look
for entities in. `across(spec, pos)` and `along(spec, pos)` map a world position to the lane coordinate (0 left .. 1 right
across a wave, seen along its travel; 0 to 1 along a wall) and to blocks along the path, and `covers(spec, pos)` asks the
gap mask with them, so no lane writes its own projection; they are a wave's or a wall's only (any other kind throws).
`waveHeight` is the crest's nominal height (the drawn crest varies along it); `waveEnvelope` is a true bound of the whole
drawn wave but the spray (`waveEnvelopeBoundsTheDrawnWave`). The others: `waveCurl`, `waveBreakStart` (where along the crest it breaks when),
`tubeHead` / `tubeTail` / `tubePoint`, `funnelRadius` / `funnelScale` / `funnelSpin` (a whirlpool's too), `poolRadius` /
`poolInner`, `wallHeight`, `domeScale`, `boltStrike` / `boltBrightness`, `life`; a beam: `beamReach`, `beamScale`,
`beamHead`, `beamRadius` (its core and half its glow) and `beamHits(spec, t, box)`: the exact distance from the segment
`from` to the head to an entity's box (`segmentBoxDistanceSq`) against that radius, so a beam grazing a box's corner at
any angle hits it (`beamHitsAreUnchanged`, `beamHitsAreExact`). Volumes and debris never hit: they are looks only (a blizzard's damage, if any, is its zone's). Which damage a hit deals is the phase-3 rule, not the effect's: a wave sent at the target or a beam aimed at a player is a blow (`strike`, as in the pattern above), a pool, a falling rain or anything from the sky a hazard (`strikeHazard`; §3.6 and `docs/bosses2/PHASE3.md`, "Hazards and blows"). `Fx2Shapes.waveSwell` is visual only
(the drawn swell under `waveHeight`); `Fx2Shapes.bounds(spec)` is the box an effect never leaves.
An effect is not tied to its attack unless it is started as the attack's: **`attackFx(spec)`** (`CelestialBoss`) starts it
and keeps it on the running attack's run, and when the attack ends early (a stagger, a scene, its target lost, another
attack forced over it: its delayed hits are dropped, so what the effect showed will not come) it stops by itself after
the attack's onEnd; a finished attack's effects run out on their own. `attackFx(handle)` counts one started another way
(an instant beam started in the past) the same; `stopAttackFx()` in an onEnd stops them however the attack ends (a
downpour, a closing wall that must not outlive it); `attackFx()` lists the running attack's effects still running (a
GameTest hook; none between attacks). Started while no attack runs (between two, or by a delayed hit of one that
finished) an effect is an ordinary one. Every lane's bosses use it (they had their own copies: `runFx`/`endRunFx`,
`attackFx`/`endAttackFx`, `runFx`/`cutFx`, `EmpireFx.Run`).
A jet's hit (Tide stage c): `tubeHits(spec, t, box, margin)`, the box within the drawn radius (`tubeRadius`, per piece)
plus `margin` of the water standing between its tail and its head, its arc followed in 8 pieces (exact segment-to-box
distances); `tubeExtendTicks(spec)` is how long its head takes to land, to time the jet by.

**Client.** `client/fx/FxRenderer` draws after the translucent blocks, with frustum culling. Its clock is
`core/FxClock.CLIENT`, a tick count that only goes up (the level's game time jumps back with the server's time packet),
advanced first thing each client tick by `client/fx/FxClockTicker`; a warning zone's client-side age reads the same clock,
so a wave's foot and its zone's fill front stay in step. (A moving zone's handover to the next step of its sweep, §3.2,
compares the server ticks the steps were made on, `WarningZone.born()`, not this clock: the two never mix.) The painters and the budget read their sprite ids and distances
from plain constant classes (`FxSprites`, `FxBudget`), never from the renderer, so their server-side tests load no client
class.

- **Quality**, decided once per client tick per effect (never per frame): `fx.quality` (low, medium, high, ultra;
  `config/celestialascent-client.toml`; "Particles: Minimal" lowers it one step), low past 68 blocks and back under 60,
  and the frame's vertex budget over the effects in view: the nearest keep their quality, the farthest go low, then to a
  silhouette (body and depth only). The decision keeps until the effects together are more than 10 % over or 20 % under
  the budget. Only past a hard ceiling (three budgets: a flood of effects, never a real fight) are the farthest left out,
  logged once. The estimates are true upper bounds (`Fx2PaintTests`).
- **Details**: spray and crystals only in the full form (medium and up, within 64 blocks); a lower quality's details are
  exactly some of a higher one's, so nothing jumps when the quality changes.
- **The head-on wave** (Tide stage c): `client/fx/WaveLipPainter` adds to every water wave, in the full form only, the
  lip's curtain (falling water and foam hanging from the lip's tip in front of the hollow, facing a head-on camera) and
  spray thrown forward off the pitching lip, from the wave's own drawn cross-section (no hit or golden moves). The curl
  comes as a wave has come along its path: to have one curl when it reaches players, pre-roll it (start it part way
  along a longer path, `fxStartedAgo`, and hit at its own time).
- **Layers**, in order: debris (opaque, writing depth); the sheets with their foam, frost and crust, spray and crystals,
  and the volumes' flakes and veils (sorted back to front, no depth); the warning zones' lines on top of them; the
  sheets' depth (water only where it is at least 42 % opaque, so a beam or glow behind a thin lip or a bubble's clear face
  shows through, a thick wave still hides it: `fx_gallery_depth_beam_behind_*`); additive glow (lava glow and cracks,
  light, lightning, beams, glints, embers, bomb trails), depth tested; the lightning cores' depth.
- **Volumes** are a pure function of the spec and the time (`Fx2Shapes.volumeFlake`: wrapped in cells, no per-flake
  state); each quality draws a nested share of every cell's flakes (in strata whose numbers rise with their index, so a
  far cell stops at its first flake past its keep), all of them within 14 blocks and a thinning share farther (each grown
  to keep its share of the view); a big volume thins out from a nearer radius, its own (worked out once for a camera
  standing in it, so moving or turning never changes a flake). Only the cells in the view's frustum are visited, the
  nearest 1500 at most, and at most three times the cap's flakes are worked out: **the cost is bounded whatever the
  size** (measured at high with the camera inside: radius 14 height 12 0.10 ms, radius 64 height 40 0.20 ms, density 4
  0.21 ms; it was 2.7 and 5.9 ms). Flakes fade in over a narrow band of their keep, grow faint toward the region's sides
  and top and over warning zones, cross-fade at the swaps to their far quads and fade where they wrap in their cells:
  nothing pops. Snow and rain spread a few veils evenly over the volume and, **seen from outside, draw haze slices**:
  7 upright sheets across the line to the volume, through its depth, each its chord wide and the volume high, alpha
  `1 - exp(-sigma ds)` (sigma 0.07 per block times the density, averaged over the texture), a tiling haze texture drifting with
  the wind, gusts and fall; they fade out over the depth the fog fades in over (-1 to 3 blocks), so walking in hands over
  to the fog (`fx_gallery_haze_*`). Embers, star dust, motes and glints stay sparse. Volumes thin to a quarter in the air
  up to 3 blocks over a warning zone (and a block round it) and on the line of sight from the camera to the zone, never a
  column up to the sky; a zone in a volume draws its lines after the flakes.
- **Fog and the sky flash**: inside a volume the fog closes in (a blizzard to 24 blocks, never nearer; rain, embers,
  nebula and void less), starts 7 blocks out and takes its colour, fading in and out over five ticks; it listens late
  (low priority, cancelled events too) and steps aside in water, lava and powder snow and for a blind or darkened player.
  A bolt with `FLASH` brightens the fog for two ticks near its strike (once per stroke, never white; a bolt just behind
  the camera too); only a strong strike (power 0.5) asks for vanilla's sky flash, at most once per 36 ticks (it lights the
  whole world: a Storm stage 3 striking twice a second would flicker). Accessibility in
  `config/celestialascent-client.toml`: `fx.flashes = false` turns our flashes off (vanilla's "Hide Lightning Flashes"
  too), `fx.fog = FULL | REDUCED | OFF` scales the fog.
- **Budget**: the estimates are upper bounds (a sheet's grid with the share of its extra layers it is measured to draw
  at most, `SheetPainter.extraShare`; a volume's flakes a camera in it can see, its slices and the cells it visits), a
  whirlpool's grid grows with its radius, not its area, and over the budget the backdrop volumes go low and to a
  silhouette before any hero sheet. `Fx2PaintTests.bossStageThreeMixesHoldAtHigh` checks hand-written stage-3 mixes
  (Tide, Frost, Storm, Magma, the Sentinel's) at high. Every boss's **real** stage-3 mix is checked too: the effects it
  actually runs as its heaviest moves play out, each at its distance from the target player's eyes, decided as the
  client would at high, medium and low: nothing lowered, nothing a silhouette, the mix within each quality's budget, and
  no more effects at once than `FxStore.MAX_PER_ENTITY` (64, what a client keeps of one boss; the Storm and Magma tests
  want 8 fewer). Each attack's and stage change's random draws are seeded as it starts (runs still spread a few
  thousand with tick timing). The measured worst cases, in vertices, the most over the polish pass's final suite runs
  (each move's own is logged: `[TitansFxMix]`, `[StormFx]`, `[MagmaFx]`, `[StarsFxMix]`, `[EmpireFxMix]`):

  | Boss | Measured by | Players | High (70k) | Medium (56k) | Low (40k) | Heaviest | Effects at once |
  |---|---|---|---|---|---|---|---|
  | Frost | `TitansFxMixTests.frostStageThreeHolds` | 4 | 68.7k | 50.6k | 14.6k | absolute zero | 32 |
  | Tide | `TitansFxMixTests.tideStageThreeHolds` | 4 | 67.9k | 47.7k | 36.4k | the rising tide right after the stage change, its swell still racing out (the undertow 67.3k) | 9 |
  | Storm | `StormTitanTests.stageThreeMixHoldsAtHigh` | 4 | 61.5k | 38.9k | 25.1k | the tempest: its storm, its downpour, two sets of ring arcs, bolts, a sky strike on each player (the lightning call 60.3k) | 37 |
  | Magma | `MagmaTitanTests.stageThreeMixHoldsAtHigh` | 4 | 62.7k | 45.9k | 37.3k | the cataclysm (the flame breath over four standing pools 46.7k / 31.6k / 21.8k, 15 effects) | 43 |
  | Seraph | `StarsFxMixTests.seraphStageThreeHolds` | 4 | 27.9k | 23.2k | 19.3k | the light lances, with the choir | 32 |
  | Leviathan | `StarsFxMixTests.leviathanStageThreeHolds` | 4 | 31.6k | 26.5k | 22.8k | the star rain | 34 + 12 rifts |
  | Herald | `StarsFxMixTests.heraldStageThreeHolds` | 4 | 53.3k | 42.7k | 33.9k | the eclipse's four strikes with their rims (the supernova 49.4k) | 36 |
  | Sentinel | `EmpireFxMixTests.sentinelStageThreeHolds` | 4 | 17.9k | 11.6k | 8.1k | the mortar salvo on all four | 20 |
  | Colossus | `EmpireFxMixTests.colossusStageThreeHolds` | 4 | 33.4k | 22.8k | 16.5k | the gravity well with the rift storm's rifts still out | 14 |
  | Void Sovereign | `EmpireFxMixTests.sovereignStageThreeHolds` | 4 | 48.8k | 33.3k | 22.9k | the meteors on all four, the trenches open | 34 |

  The Storm's test plays the lightning call (a circle under each player), the chain lightning and the tempest and the eye,
  each with a sky strike on every player, since those add a strike per player. A ring pool's estimate follows its whole
  disc, not its band, unless it runs on its ring grid: it spreads (`SPREAD`) or stands with `RING` (the polish pass).
- **Daylight**: additive light barely shows against a bright sky, so the painters have a day look, all driven by one
  number. `FxRenderer` works it out once a frame, `FxPainters.skyDaylight`: `(skyDarken - 0.2) / 0.8` of the level's
  `getSkyDarken` (0.2 at night, 1 at a clear noon, less in rain and thunder), **0 where the dimension has no sky light**
  (the End's fixed time reads noon under its black sky: without the gate its bosses would get the day look in the dark),
  times the camera's sky light over 15 (under a roof the night look stays: right for a dark hall, though effects seen from
  under a roof against the bright sky outside wash out a little, `fx_gallery_daylight_roof`) and times one minus the local fog's gloom (a
  dark fog, the storm's slate rain or void motes, takes the day look away as it thickens to strength 0.5; a white one, a
  blizzard's whiteout, keeps it). It reaches every painter through the single entry point `FxPainters.daylight(float)`;
  each keeps its own response, blended, by day only: a bolt or arc a wider glow and a dark rim round its core in a deep
  shade of its own colour (each channel 0.24 times its square, the brightest as 1: the Storm's a deep storm blue, the
  Sentinel's violet arcs a deep violet, the Seraph's gold a dark amber); a light beam a band of its colour under its
  glow and a fuller core; a light tube a band under its own. At night nothing changes. Pinned by
  `Fx2PaintTests.daylightIsOneCurveForEveryPainter` (the curve, each response, the rims' colours) and the gallery's
  `fx_gallery_daylight_*` (day, night, a roof, inside and outside the storm's rain, the End), and
  `daylightEstimatesHoldAndStayInBounds` (the estimates hold by day).
- **Near fade**: a nebula sheet fades out within 5 blocks of the camera (gone by 1.5), so a breath's cloud at eye level
  never fills the screen. Since the polish pass every funnel (not a whirlpool) and dome at least 1.5 wide and every jet
  do too (`SheetPainter.nearFades`, the same distances), and a dome thins to 30 % for a camera deep inside it
  (`insideDome`): see "Added in the polish pass".
- **Cost**: `-PshowcaseOnly='fx_gallery_(setup|perf).*'` runs the `fx_perf` gate: a stage-3 full load (eye wall, rain,
  blizzard, whirlpool, waves (one rising and breaking every 60 ticks), lava pools, embers, beams, arcs, bolts and debris
  bursts) measured through `fx.quality` after 20 ticks of warm-up, then the empty view, then a Tide stage 3 alone. It
  fails (a crash report, after the shots) when at high the fx renderer's CPU p99 passes 2 ms, the GPU's time on the fx
  stages (a timer query through the backend) passes 2 ms at p99, the whole frame's p99 passes the empty view's by 4 ms,
  the Tide mix lowers anything, or a measurement is missing; it logs low, medium and ultra too.
- **Warning zones stay readable**: a zone under a sheet, or behind a sheet that hides what is behind it (not light)
  from where the camera stands (the line to its origin, its middle or its far end), keeps its fill under the effect (seen
  through it) and draws its rim and its moving front after the sheets, so a zone's outline and timing always show on top
  of the effects. The sheets count as they stand now, not their whole life's box. A zone in real water or under stained
  glass keeps all of itself in the entity pass (lines drawn after the translucent blocks would be hidden by them there):
  `fx_gallery_zone_flooded`. A moving zone (one step of a sweep, §3.2) is split the same way while it is drawn; once the
  next step has taken over (`handedOver`) neither pass draws it, and it is not asked for the top pass at all.
- **Real water and glass hide effects**: the sheets and the debris are depth tested against the world, so an effect
  behind (or under) real water or stained glass is cut off by it (a rock thrown behind a pond vanishes behind its
  surface). Place an effect on the water's surface, not below it: `floor(p)` finds
  the bed under water (water is not ground), so lift such an origin to the top of its water column (the first block up
  that is not water); keep effects out of glassed rooms.
- **Port boundary**: the painters and the renderer talk only to `FxBackend` (sprites, quads into the five layers, the
  frame's stages, the zones drawn on top, the fog and flashes, which blocks are translucent, the GPU timer); the port
  pass reimplements `VanillaFxBackend` per Minecraft version.

Look at `-PshowcaseOnly='fx_gallery.*'` for every shape and material (`fx_gallery_depth_*`: glow behind nearer sheets).

**Flag bits** (the coordinator's allocation; flags travel as a VarInt, so the high bits cost a byte at most).
`Fx2.FLAGS` names every flag constant and `KNOWN_FLAGS` is their OR with `QUALITY_BITS` (`Spec.sanitized` drops any other
bit); `Fx2Tests.flagBitsAreDistinct` checks each is one bit, distinct, outside the quality, on its own bit below, that
`FLAGS` misses no flag constant of `Fx2`, and that the reserved bit (18) is still free. A new flag: take your lane's next
reserved bit, add it to `FLAGS` and `KNOWN_FLAGS`, this table and the test.

| Bits | Owner | Flag |
|---|---|---|
| 0-6 | the base | `NO_BAND`, `COUNTER_CLOCKWISE`, `SPHERE`, `FLASH`, `VORTEX`, `PULSE`, `BOX` |
| 7 | Stars | `SPREAD` |
| 8-10 | (quality) | `QUALITY_BITS` (public): the forced quality, `Spec.quality` |
| 11 | Titans T2 | `CLOSING` |
| 12 | Titans T2 | `TURBULENT` |
| 13 | Empire (tubes: the polish pass) | `SHALLOW` |
| 14 | the polish pass (Empire's reserve) | `RING` |
| 15 | Stars | `RIM` |
| 16 | Stars (the polish pass) | `SPIRAL` |
| 17 | the polish pass (T1's reserve) | `FADE_IN` |
| 18 | Titans T1 | (reserved) |

**Added in stage c** (the Storm and Magma Titans' pass; additive, nothing existing changes):
- `Spec.closing(endShare)` (flag `Fx2.CLOSING`, bit 11, the share in the mask): a funnel that stands at its full radii on
  its first tick (it fades in, does not open or rise) and shrinks at a steady rate to `endShare` of them by its end
  (`Fx2Hits.funnelScale`, `funnelEnd`, `closes`): a closing eye wall whose foot is the hit ring
  (`Fx2Hits.funnelRadius(spec, t, 0)`, `StormTitan.eyeWallSpec`). Its wobble stays within half a block (under the wall's
  band). Not for a whirlpool.
- `Fx2.TURBULENT` (bit 12): a tube churns: its radius swells and pinches along it and over time and its surface tears into
  lumps (up to about 0.7 more radius: `Fx2Shapes.TURBULENT_SWELL`, `TURBULENT_LUMPS`, and `Fx2Shapes.bounds` allows for
  it), on a finer grid (round as a funnel, rows at 0.6 of a cell). Looks only: `tubeRadius`, `tubeHead` and `tubeTail`
  are unchanged. For geysers, fountains and flickering flames.
- `Fx2.Material.CLOUD` (id 6, appended; sprite `fx_cloud`, made by `tools/art/fx/gen_fx_textures.py`): storm cloud, soft
  nearly opaque slate billows lit from above, lit by the world, darker where a sheet is deep (a funnel's foot), no band,
  no glint: never glass or water. A volume of it is storm rain (rain under a dark slate gloom: its fog colour
  `0x3A414B`, strength 0.5; the rain's veils and haze slices as water's). A funnel of it frays at its top (the top
  quarter thins out raggedly, its foot whole: `Fx2Shapes.funnel`, pinned by
  `Fx2PaintTests.cloudFunnelFraysAtItsTop`) and dissolves by its erosion (the band) instead of fading evenly, thinner
  seen edge-on, writing depth only where fairly opaque, with square 5-block billows that shrink with a closing wall (at
  most to half). In the gallery: `fx_gallery_*_cloud`, `fx_gallery_cloud_*`. The polish pass made it lighter and softer
  and gave a funnel a soft cap (see "Added in the polish pass").
- The stage-change burst: override `CelestialBoss.stageBurst(ServerLevel)` (protected, as every lane does) for the boss's
  own effect in place of the generic ground ring. Keep it low and round the feet (the title card is under the body).
- `CelestialBoss.attackEndedEarly()` (as the Stars lane's): inside an attack's onEnd, whether it was cut short. The
  effects that showed a hit that will not come stop by themselves when started with `attackFx(spec)` (see the Fx 2.0
  pattern above); read it for the rest of what a cut attack must undo.
- `CelestialBoss.toggledBones()` / `boneShown(bone, partialTick)`: model parts the boss shows, hides and grows in by its
  own synced state, applied by `BossRenderer` after the stage parts (the Magma Titan's obsidian shell: bones `shell_*`,
  counted apart from the base cubes by `titans/validate.py`).
- Debris `ROCK` takes `.color`: deepslate in that colour (obsidian shards); without a colour it is as before.
- A jet or wall whose drawn height is the hit: read the drawn height (`Fx2Hits.tubePoint(spec, tubeHead(spec, t))`,
  `Fx2Hits.wallHeight(spec, t)`, `spec` = the handle's `spec()`) and hit the column over the zone up to it
  (`enemiesInColumn(zone, up)`), started so it stands at full height on the impact (the Magma Titan's geysers and
  fissures).
- Budget: an arena-wide sheet is not affordable (a pool of radius 30 estimates 167k vertices, over twice the budget); a
  volume of radius 28 costs about 15k, a sunk stream tube 2-3k. Check a boss's real mix with the effects it actually
  runs (`StormTitanTests.holdsAtHigh`: its `runningFx()` at their distances from a fighter, decided as the client would
  at high, medium and low, the whole mix at most each budget), with as many players as a fight may have.
- Volumes do not know roofs: rain or embers fall through a ceiling over the arena (no heightmap check in Fx 2.0; noted
  for a later shared volume mode).

#### Added in stage c (Empire lane): re-aiming a running effect

A beam that follows its target, a tether to a flying minion, a low beam sweeping round its boss: what moves every tick is
**re-aimed**, not started again (a new beam would shoot out and swell from nothing each tick and flicker).

```java
Fx2.Handle laser = fxStartedAgo(Fx2.beam(eye, end, 0.3, life + 6).inner(0.1), 6); // instant: full reach and width at once
Fx2.Spec before = laser.spec();
laser.aim(eye(), beamEnd());                                                      // every tick after
for (LivingEntity e : enemiesIn(box))
    if (Fx2Hits.beamSweepHits(before, laser.spec(), laser.age(), e.getBoundingBox())) strike(e, DAMAGE);
```

- **`Fx2.Handle.aim(from, to)`** moves a running effect's ends; its age, life and sizes stay. The server keeps the new
  ends (`handle.spec()` returns them; a player who starts tracking the boss later gets the effect as aimed now) and sends
  them to the players tracking it (`BossFxPayload.AIM`, registrar version `"4"`). Ends that did not move send nothing; an
  ended effect and a volume (whose `to` is its wind) ignore it. For beams, arcs and jets; a sheet's ends are its
  path, so re-aiming a wave is legal but makes no sense.
- **The client eases** the drawn ends from where they were to the new ones over the tick after the next tick boundary
  (`FxStore.Entry#drawn`, read by the renderer for the paint and the sheets' footprints): a beam re-aimed every tick
  turns smoothly at any frame rate. The ease moves each end on a straight line, so it is a chord of a sweep's circle:
  re-aim a turning beam every tick (10 degrees a tick at 13 blocks bows in by 0.05). A re-aimed effect keeps the
  quality and form the budget gave it (`FxBudget.Item#reaimed`; only its cost is worked out again), and a re-aimed arc
  keeps its crackle, its lines turned and stretched onto its ends until its next stroke (`BoltPainter`).
- **Each re-aim reaches the screen about two ticks after it was sent** (the ease starts at the next boundary and takes
  a tick). A projectile drawn by re-aims (a body and a trail riding its path) aims each tick where its path will be two
  ticks on (`EmpireFx.Shot.LEAD`), so it is drawn reaching its spot on the tick it lands.
- In development the re-aims log apart from the other payloads (`CelestialBoss#fxAimed`; `fxSent` holds starts, stops
  and clears, the last 256): a beam re-aimed every tick never pushes what a test reads out of the log.
- **`Fx2Hits.beamSweepHits(before, after, t, box)`**: whether the beam touched the box along that same ease between its
  spec the tick before and now (steps of at most `BEAM_SWEEP_STEP`, a quarter block, at each end), ending at age `t`.
  A sweeping beam hits whatever it was drawn crossing, at any speed (a single `beamHits` per tick would let a fast sweep
  jump a player standing between two ticks' angles). With no move it is `beamHits`.
- **An instant beam** (a laser has no flight): `fxStartedAgo(spec.ticks(life + 6), 6)` stands at its full reach and
  width from its first tick (`beamReach` takes at most 6 ticks, `beamScale` swells over 2), so its first tick's hit
  (`beamHits`) is the beam as drawn. Give a beam that hits through a window a life of 10 more than the window, so its
  last-quarter thinning comes after the last hit, and stop it when the window ends.
- Tests: `Fx2AimTests` (the payload, the store's ease and its box, trackers and newcomers, `beamSweepHits`).
- **`Fx2.SHALLOW`** (flag bit 13): a whirlpool that lies low. A whirlpool's bowl deepens with its size (its rim
  `Fx2Shapes.vortexRim` reaches 1.8 blocks at 13 wide), which suits the Tide's whirlpool in its own water but walls a
  player standing across a vortex on dry ground in: from 14 out they saw nothing but the bowl's inside. With `SHALLOW`
  the rim stays at most `Fx2Shapes.SHALLOW_RIM` (0.4): the Colossus's gravity well and the Sovereign's black hole.
  `Fx2ShallowTests`. A tube with it lies flat (the polish pass: see "Added in the polish pass").
- **Upright rifts** need no new kind: a funnel whose axis lies flat and is short (`EmpireFx.riftSheet`: from and to 0.4
  apart along the facing, `inner` a fifth of the radius) draws a swirling disc standing up, a portal to step through.
  The clients turn such a disc (`SheetPainter.uprightDisc`: a funnel, no whirlpool, its axis flat and shorter than half
  its radius) toward the camera just enough that it never faces it at less than 25 degrees (edge-on it read as a
  spike) and fade it out within 2.6 blocks of the camera (right at it, its texture's pixels filled the view). Looks
  only.
- **Star dust takes its spec's colour** (`Fx2.stardust(...).color(c)`, `VolumePainter`): its motes in that colour, a
  quarter of them white-hot (no colour: the nebula colours, as before). Bright motes that read by day, where void motes
  are dark specks: the Colossus's inversion, the Sovereign's unmaking windup.
- `Fx2Hits.funnelGrow` and `Fx2Hits.wallRise` are public: a funnel or wall started that many ticks in the past
  (`fxStartedAgo`) is open, or risen, from its first tick (the gravity well's pull reads the drawn rim from the pull's
  first tick).
- The Empire lane's stage-3 mixes are the bosses' real running effects with four players (`EmpireFxMixTests`, the
  pattern of `StarsFxMixTests`): every move under the 64-effect cap and within high, medium and low with nothing
  lowered. A pool's estimate grows with its whole disc (a ring pool 18 wide costs 34.5k at high, whatever its band),
  so no pool over a wide ring: the throne's trenches are motes, fog and a rim of beams. A ring pool whose cost follows
  its band is a missing shared primitive (built in the polish pass: `Fx2.RING`).

#### Added in the polish pass (the shared primitives after the four lanes' merge)

All looks only: no hit, damage or golden value moved (`Fx2Tests.hitFrontsAreUnchanged`, `hitTimingsAreUnchanged`);
pinned by `FxPolishTests`, the gallery's `fx_gallery_polish_*`.

- **Fade-in** (`FxStore.FADE_IN_TICKS`, 6): a sheet or volume re-sent to a late joiner (`BossFxPayload.late`, set by
  `BossFx.startSeenBy`; registrar `"5"`) or started part run with `Fx2.FADE_IN` (bit 17: the Tide's pre-rolled tsunami,
  its re-centred storm) rises from nothing over its first 6 ticks on that client, whatever its age, instead of popping in
  at full size. A deliberate pre-roll without the flag stands whole from its first tick (a gravity well open as it
  pulls, a projectile's body, the Seraph's thrown disc: they hit from that tick), and so does anything started at age 0;
  beams, bolts, arcs and debris never fade in. It counts the clock, or the client ticks it is shown where the game stands
  frozen (the showcase's frozen shots show it whole), keeps its start when it is sent again, and a stop while it fades in
  fades out from where it was. It is the entry's `fade`, so every painter, the fog and the budget see it.
- **Near fade for big sheets** (`SheetPainter.nearFades`, `NEAR_GONE` 1.5, `NEAR_FULL` 5, `NEAR_SIZE` 1.5): a funnel
  (not a whirlpool: one stands in its bowl) or dome at least 1.5 wide, and a jet coming down from higher than its end (a
  breath, a water jet: a sunk stream or a geyser rising under a flier stays whole), thin to clear within 5 blocks of the
  camera and are gone by 1.5 (the nebula's own near fade, made general; fire keeps `FIRE_NEAR_FLOOR`, 35 %, so a camera
  standing in a breath is still in its fire): a camera in a breath, beside a vortex or inside
  a shell sees out of it, not a wall of texture. A dome also thins to `INSIDE_DOME` (30 %) for a camera deep inside it
  (`insideDome`, over the outer fifth of its radius). Waves, walls and pools stay whole (one stands on a pool; a wave's
  face is the thing to read), so do small sheets (a thrown disc, a bubble round one creature).
- **The lava wave head on** (`WaveLipPainter`, lava): seen head on its bulging nose was a smooth glowing wedge. A lava
  wave now gets a **molten curtain** (strands of the flowing-lava sprite draping over the nose and sliding down its face,
  white-hot along their middles and glowing, breathing in length so it never stands still), the nose's **crust breaking**
  into dark torn plates along their tops (the broken-crust sprite, lit by the world), and **embers thrown forward** off
  the nose instead of spray (sparks and every fifth a molten gob on short arcs). On from the bulging nose (phase 0.45) to
  the slump (2.3), the full form only, nested across qualities, within the wave's box and its estimate
  (`LAVA_STRAND_QUADS`). The Magma Titan's crack surges and stage-2 crack surges have it.
- **CLOUD** (`SheetPainter.mat`, `Fx2Shapes.funnel`): lighter and softer from outside (alpha 0.9, a light slate
  `0xB0B8C2`, a lighter underside), eroded more at its silhouette and with a wide dissolving edge (no spiky crowns); and a
  funnel of it has a **soft cap**: from 0.6 of its height its top spreads out (up to 0.18 of its radius, at most a third
  of its height across: `cloudFlare`; 0.3 read as a hat's brim from the side) and bends over (`CLOUD_CAP_DROP` 0.2), its
  cap's top lit like the tops of clouds, its fray from 0.68 up. From high above the eye wall shows the cap's upper side instead of a thin ring of haze. The hit ring
  (the foot, `funnelRadius(spec, t, 0)`) is any funnel's; `Fx2Shapes.bounds` allows for the cap.
- **`Fx2.RING`** (flag bit 14, from the Empire's reserve): a standing ring pool runs its grid round its middle and across
  its band (`Fx2Shapes.ringGrid`, as a `SPREAD` one does), so its cost follows its band, not its disc (a ring 18 wide on
  the square grid cost 34.5k; on its ring grid a few thousand). Its rows across the band are as fine as a spreading
  ring's (0.3) and it keeps 32 texture repeats round it whatever the quality, so keep the band narrow (a few blocks) and
  use it for a wide ring or a thin band a square grid would alias: a small ring (radius under about 7) costs more on its
  ring grid than on the square one at low quality (the Tide's surge rings went over its low budget with it). Used by the
  Herald's eclipse rims (a 0.55 band) and the Colossus's inversion ring (radius 8).
- **RIM on void** (`SheetPainter`, `Mat.voidRim`): a void dome with `RIM` is drawn as a shell of void: clear face-on, dark
  edge-on, its band (violet glow) laid along its silhouette (its estimate counts every cell's band); it writes depth only
  where it is at least 42 % opaque, as water and cloud do (writing it where the shell is clear cut out the glow behind
  it). Not for a low dome seen from eye height (edge-on all over: a solid dark band). A light rim keeps more of a
  saturated colour (`Mat.rimWhite`: its whitening times 1 - 0.55 of its tint's saturation): the Herald's `SUN_HOT`
  whitens 7.5 % less, the Seraph's `NOVA_GOLD` 13 % less (their shots look as before or warmer). A rim of light a few blocks high seen from eye height still reads as a white
  bubble (the Sentinel's blasts were tried with it): its blasts are tall plain light domes.
- **Blasts** (`EmpireFx.blast`): a shell over a circle swelling to its size in its first ticks (as before: it stands over
  the circle the hit struck; a `SPREAD` shell lagged far behind the hit), drawn as a rim where it is tall enough to read
  as one from a player's eyes (`rim`), and a `SPREAD` ring racing out at its foot to its edge in about half the shell's
  life (band `FOOT_BAND` 1.1): the
  Sentinel's stomp, shells and bursts (light, no rim), the Colossus's slam, crush and stage burst, the Sovereign's
  meteors, Unmaking blasts and stage burst (void, a rim where tall). The stage bursts stay low and round the feet,
  without a rim.
- **The storm's sky** (`FxBackend.sky`, `FxRenderer.SKY_MOST` 0.85): while the camera stands in a storm cloud's rain (a
  `CLOUD` volume: the Storm Titan's storm and downpour), the sky disc fogs over toward the local fog's slate colour (the
  sky's fog ends at 6 blocks at full gloom, so its zenith keeps a little of the day's blue at 0.85), moving in and out
  with the fog (stepping by `FOG_STEP` over the storm's fog strength, so both reach nothing together); the ground's fog
  is the fog's own, so the arena stays readable. `fx.fog` scales it.
- **Rain by day** (`VolumePainter.daylight`, from `FxPainters.daylight`): rain's streaks a darker grey and up to 60 %
  fuller by day, its curtain seen from outside up to 70 % denser (`RAIN_DAY_ALPHA`, `RAIN_DAY_HAZE`): pale grey lines
  vanished into a bright sky (the Tide's sea storm was faint by day). At night nothing changes.
- **FIRE** (`Fx2.Material.FIRE`, id 7, appended; sprite `fx_fire` from `gen_fx_textures.py`, every other sprite
  byte-identical): flame tongues of noise streaming along the jet (scrolling fast), additive, coloured by a ramp along the
  jet's whole path (`SheetPainter.FIRE_RAMP`: white-yellow at its source, yellow-orange, orange, a deep red, a dark ember),
  soft at its silhouette, flickering in patches, its end going out: its opacity falls to nothing over the last
  `FIRE_END` (16 %) of its path back from its head, at its far end and at its head as it shoots out, so it never ends in
  a hard rim; by day a band of its ramp's colour under it. It has no band and no smoke of its own (a smooth band round the
  jet read as a glass hull from inside it; a `CLOUD` funnel of smoke over the breath's far end read as a flat dark fin
  by day): a caller adds smoke as particles. Its detail is the material's, not more tubes: the Magma Titan's breath is two
  wide flat layers of it (`breathFire`) where 20 light tongues stood (46.4k with four pools standing, 81-88k before),
  inside the cone it hits (below), and one vanilla campfire puff every 3 ticks over its far end and the upper
  edge of its fire, 2.4 or more over the floor (`breathSmoke`: no smoke at a standing player's eye height). A volume of
  it is embers (lava's, `VolumePainter`).
- **`SHALLOW` on a tube** (flag bit 13, the Empire's, read by tubes since the polish pass; looks only): the tube lies
  flat: its cross-section is level from side to side and `Fx2Shapes.TUBE_FLAT` (0.42) as tall as it is wide, its rounded
  ends blunter (`TUBE_FLAT_CAP`, 0.5 of its radius; a round tube's are 1.2), so a wide jet stays low over the ground it
  pours along. `Fx2Hits.tubeRadius` (and any hit reading it) still reads it round, a bound over it.
  `Fx2Shapes.tubeSwellMost` is the most a tube's drawn radius reaches over `tubeRadius` (its wobble, and a `TURBULENT`
  one's swelling and lumps at their peak: 1.12, 1.70). The Magma Titan's breath uses it so its drawn fire stays inside
  what it hits (review I1: its round torrent topped out near 6.8 over the floor and its lumps reached 1.2 past the
  cone's sides, so a player on a 3-high rock the cone misses was drawn engulfed): past the titan's front its top is at
  most `Telegraph.REACH_UP` + 0.5 over the floor, its sides at most half a block past the cone's
  (`MagmaTitanTests.breathFireStaysInItsCone`, at the stage-1 and stage-3 size, by the bound and by every point drawn).
  Keep any effect drawn where a hit reads: inside that hit's volume.
- **A churning jet of water** (`SprayPainter.jetDetails`: a `TURBULENT` water tube): white-water streaks along it with the
  flow (its band, `extraShare` 0.75), a mist skin peeling off its sides, droplets breaking off and falling, spray off its
  head while it shoots out and a crown of spray round its end once it has landed; its box allows for them
  (`Fx2Shapes.JET_SPRAY_REACH`, `JET_DROP_FALL`). The Tide's water jet and riptide.
- **Debris**: a tinted `ICE_SHARD` is drawn in its own light with a soft glow (pale ice that reads against a bright sky
  and at night: the Frost Titan's crown shards); a boulder in flight (`LAVA_BOMB` of `BOULDER` size or more: meteors,
  globs) draws a continuous tapered streak through its arc's earlier points, white-hot at the rock through orange and red,
  dark smoke over its back half, its embers dotted along it (`DebrisPainter.streak`).
- **The lava curtain** (`WaveLipPainter`) drapes over the nose's own face from the lip down, `LAVA_DRAPE` (0.25) in front
  of it, along the whole width (hung straight down from the tip it was inside the bulging nose and showed only at the
  ends).
- **`Fx2.SPIRAL`** (bit 16, the Stars lane's reserve; looks only): a funnel that winds visibly into its narrow end: its
  texture twists 4.5 times harder along it (`Fx2Shapes.SPIRAL_TWIST`) and scrolls fast into the throat, and its wide rim
  breaks into 3 ragged spiral arms (`SPIRAL_ARMS`) instead of a clean lip. Its radii are any funnel's. The Nebula
  Leviathan's devour.
- **Plain light domes by day** (`SheetPainter.dayBand`): a dome of light that stands where it swelled (without `RIM`,
  `SPHERE` or `SPREAD`) lays a band of its colour under its glow by day, as a light tube does: the Sentinel's blasts read
  violet, not as pale glass. The Herald's spreading sunburst and wind fronts keep their own look.
- **Readable by day** (C1): an effect must read by day, under a bright sky, not only at night, and a showcase shoots it
  by day too. The first look found three player abilities hard to see by day (fixed in `f9b5dd65`, `c495e8c6`): the
  Afterimage's nebula pillar, the Void Rift's nebula ring and the Crown's small light dome. A ring or a disc of light
  turns pale by day; a beam keeps its colour over the ground (the image's pillar, the rift's rim of twelve short magenta
  beams, those inside the world border), but against the sky its core and glow turn white (`fx_gallery_daylight_day`:
  the Seraph's gold beam); a `VOID` ring keeps its colour (the image's lavender ground ring); a light dome drawn as a
  `RIM` whitens its edge (`rimWhite`), so it is no way to keep a colour by day: the Crown's first spark, a gold `RIM`
  bubble, showed white against the sky. A light tube keeps its colour against the sky (its day band: the gallery's gold
  streak), so the Crown's spark is a small crown of five gold tubes and a gold core on its target's head (`NO_BAND`: a
  light tube's head band is near white; Task 21's review).

### 3.11 Difficulty (B1: `boss/difficulty/`)

Spec: `docs/superpowers/specs/2026-12-02-endgame-b1-difficulty-design.md`; numbers and every balance decision:
`docs/bosses2/BALANCE.md`. All of it is server side: the config (COMMON) is not synced, so on a client `tuning()` is
`BossTuning.DEFAULT`, and nothing a player sees may depend on it.

| Call | Meaning |
|---|---|
| `tuning()` | the boss's `BossTuning`: a `retune` if one is set, else the preset, then `[bosses]`, then its own `[bosses.<id>]` (`BossTuning.forBoss`); read again on every scaling update, every `SCALING_EVERY` (100) ticks |
| `damageFactor()` | the multiplier on every hit of the boss and its helpers: tuning damage x gear damage. `strike`, `strikeHazard`, `hitTarget` and `hitArea` apply it (all go through `strike(e, dmg, hazard)`); **a new damage path that does not go through them (a projectile's own hit, a helper that is no `BossMinion`) multiplies by it**, as the Colossus's bullets, the Herald's sun fire, the Tide Titan's thrown tridents and the Sovereign's wraiths do. The effects a hit leaves (Wither and the like) keep their vanilla level and length |
| `BossMinion.damageFactor()` | its boss's; while its boss is not loaded, its boss type's tuning without gear scaling (`BossTuning.forBoss(bossType)`: the preset, the global options and that boss's section); a minion of no boss (a ruin's guardian) the preset and the global options |
| `participants()` | players within `PARTICIPANT_RADIUS` (64) blocks (a box: the boss's bounding box grown by 64), alive, no spectators: they scale the health per player, and their gear counts (a creative player's does not) |
| `gearMultipliers()`, `gearBest(uuid)` | the gear scaling now (x1 without it); a player's best ratios this fight (the ratchet, before the reference gear, saved as `GearBest`) |
| `minorBoss()` | a minor boss (the Colossus's guards) has no safety net and no gear scaling; it keeps the rest of its type's tuning |
| `minFightTicks()`, `paceWindowShare()`, `paceLost()` | the safety net: the reference target x `minFightShare` (0: no net, also for a minor boss or a boss without a reference row); the share of max health it may lose per `FightPace.WINDOW` (100) ticks; what it lost in the current window |
| `netHeld()` | everything the safety net has held back so far, as shares of max health (not saved): for tests and the bench, and for a counterplay that counts damage as the poise does (the Sentinel's repair break adds what was held back since the repair began) |
| `finalDamage(src, dmg)` | a hit's final damage step, called by `SafetyNet` at the lowest priority of `LivingDamageEvent.Pre`, after the 8 % per-hit cap, armor, enchantments, effects and the other listeners: first the bonus of the attacker's build (`withBuild`: up to x1.30, which lifts a hit to at most `HIT_CAP`, 8 % of the max health; C2), then the boss's own cut (`reduceFinalDamage`), then the safety net's window on what is left (`paceDamage`). One method, so the order is structural, never a matter of how listeners were registered. Server side (a client's damage passes unchanged); returns the health the boss loses, before absorption |
| `reduceFinalDamage(src, dmg)` | the boss's own cut of a hit's final damage (after armor, enchantments, effects and the bonus of the attacker's build, before the safety net): what a shield, ward or shell of this boss takes away; none by default. `dmg` is the hit as the attacker really lands it: a lane that overrides this neither asks for the build again nor adds its bonus, and a shell with health of its own is worn down up to 1.30 times faster by a player with a full build. Runs once per hit, server side, from `finalDamage`, so a cut with side effects (a shell losing health) may rely on that. The Astral Seraph's ward and the Magma Titan's shell override it (B1 Task 12 replaced their own `LivingDamageEvent.Pre` listeners): a boss's own cut goes here, never into a listener of its own |
| `healBase()` | **a boss self-heal given as a share of max health uses it**: max health / (1 + perPlayer x (players - 1)), with the players its last scaling update counted (the gear and the preset's health stay in it). In attribute health points, as `heal` and `getMaxHealth()` are: above the 1024 cap the damage scale shrinks every hit by the same factor, so a share of the attribute is the same share of the effective health |
| `BossAttack.cooldownNeverShortened()`, `hasCooldownFloor()`, `cooldownAt(pace)` | a cooldown that caps a defensive effect (a heal, a shield, an immunity: its uptime), not only the boss's tempo: a faster pace never shortens it below its own value, a slower one still lengthens it; threats get faster (the heals and shields: the Colossus's healing_crystals, the Astral Seraph's crystal_choir, the Sentinel's self_repair and shield_drones, the Magma Titan's obsidian_shell; a new heal or shield adds it). `finishAttack` stores `cooldownAt(attackPace)` |
| `retune(t)`, `rescaleNow()` | tests and the bench: a tuning instead of the config (null: the config again); the scaling update now (players, gear, config) |
| `BossTuning.legacy()` | Standard without gear scaling and safety net: for a test that measures raw damage or health shares |
| `BossTuning.forPreset(p)`; `withGearScaling`, `withAttackPace`, `withMinFightShare`, `withDamage`, `withHealth`, `withPerPlayer`, `withReferenceGear`, `withShowScaling` | tests: a preset with the default global options; a copy with one value changed |
| `addPoise(share)` | tests and showcase: top the poise up (one capped hit no longer staggers, BALANCE.md Task 23) |
| `arena().standingTag(pos)` | the tag of this boss's edit standing at a position (`ArenaEdits.standingTag`, checked against the owner: its top layer's tag, the block still the one put there), or null: none, another boss's, untagged, broken or built over, an unloaded chunk. Read from the saved record (the Magma Titan's hot floor tells its own magma by it, Task 24) |
| `BossReference.row(id)` | the reference gear, typical hit and target length. A new boss (B3) adds a row (its id in `BOSSES` also gives it a config section) and is measured with the bench; a boss without a row gets no gear scaling and no safety net |

The attack pace (`BossTuning.pacedGap`) scales cooldowns, combo cooldowns and the global gap, never windows or scenes; a
faster pace never takes a gap below 20 ticks or shortens one already shorter, nor a floored cooldown below its own.
Hazards on their own clocks and a boss's immediate answers (its first attack, the hiding and out-of-reach rules) stay
unpaced. The safety net (`SafetyNet`) cuts a hit's final damage on `LivingDamageEvent.Pre` at the lowest priority, as the
last part of `finalDamage`: it meters the hit with the build's bonus in it and the boss's own cut taken off;
what it holds back still counts toward the poise; damage that bypasses invulnerability is never held back.
The bench: `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'` (120 required tests, about 10 minutes for B1's 70
(60 fight tests and 10 surveys) and about 6 more for B2a's 50 (40 tier fights and 10 tier V surveys, §3.13); BALANCE.md
says how to read them).
Every target and pin comes from one such full run (§8).

### 3.12 B1 balance patterns

Rules (BALANCE.md), with `m` the boss's typical hit (`BossReference`): **R1** every single hit in `[ceilTo(0.5 m, 0.5),
floorTo(2 m, 0.5)]`; **R2** one attack's total to a player who stands still at most `2.5 m` (`3.5 m` for an
ultimate); **R3** everything a boss deals over time to one player together at most `0.5 m` a second. Patterns B2, B3 and
C should reuse:

- **One clock for damage over time.** One summed and capped hit per pulse (`MagmaTitan.burnTick`, `cappedBurn`,
  `BURN_CAP`), or a per-victim gate: at most one hit a second from any of its sources (`VoidSovereign.dotStrike`,
  `DOT_GATE`). Rule R3.
- **A per-cast hit budget instead of a partial hit.** Whole hits only, at most so many a creature a cast, counted per
  UUID in a count made new at the cast's start (`MagmaTitan.RAIN_HITS` and `RainCount`; `VoidSovereign.UNMAKING_HITS`
  from `UNMAKING_PLAYER_BUDGET`), and no telegraph aimed at a creature the attack can no longer hurt. Rules R1 and R2.
- **A vanilla hazard placed by a boss goes on the boss's clock and keeps vanilla's escapes** (`MagmaHotFloor`:
  `vanillaRefuses`, the step record), told by the boss's own arena record (`arena().standingTag`).
- **The whole pass of a moving hazard decides, not its first tick** (`TideTitan.crestPass`, `Fx2Hits.waveOver` and
  `wavePassed`).
- **Strict add caps.** Count pending summons too; a newcomer over the cap sends the youngest add away
  (`EnderColossus.ADD_CAP`, `guardsPending`, `dismissSurplusRiftlings`). A tracked add removed for good frees its slot at
  once, an unload keeps it for a grace, and a returning one over the cap leaves (`VoidSovereign.WRAITH_GRACE`,
  `wraithCount`, `reportWraith`, `VoidWraith.remove`). Since B2a a cap is no fixed number: the constants (`MAX_MINIONS`
  4, `ADD_CAP` 6, `WRAITH_CAP` 4) hold at tiers I to III, and every cap and every gate derived from one reads them
  through `CelestialBoss.scaledCap` (`maxMinions()`, `EnderColossus.addCap()`, `VoidSovereign.wraithCap()`): x1.5 from
  tier IV, rounded down (6, 9, 6). A new cap does the same (§3.13).
- **Self-heals and their counterplay count health without the per-player bonus** (`healBase()`,
  `SentinelConstruct.repairBreakShare()`).
- **Gear stages stay out of the gear score** (sub-project C's stages IV and V too): stage bonuses come from the STAGE
  component in an ItemAttributeModifierEvent handler, with modifier ids `celestialascent:stage_*`
  (`ArmorStages.isStageModifier`), never baked into the stack's ATTRIBUTE_MODIFIERS; otherwise the gear score would
  count them (`ArmorStages.asFirstStage`).

### 3.13 Ascension tiers (B2a: `boss/ascension/`)

Spec: `docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md`, Part B2a; numbers and decisions:
`docs/bosses2/BALANCE.md`, "B2a: Ascension tiers". Each player climbs each boss's tiers I to V on their own; a tier
multiplies health and damage on top of B1's tuning and adds one reinforcement: III earlier moves, IV more adds and longer
hazards, V the rage. Everything below is server side except the payloads' fields.

| Call | Meaning |
|---|---|
| `ascensionTier()`, `activeTier()`, `setAscensionTier(t)` | the boss's tier (saved as `AscensionTier`; a save without one is tier I); the tier it fights at (I while `ascension.enabled` is false: read it wherever a tier acts); set it before the boss joins the level (every summon path does), or any time in tests (it rescales, keeping the health fraction). The Ender Colossus's guards are bosses of their own whose own tier stays I (none saved, no numeral, no win or reward), but they hit at the Colossus's tier: `SentinelConstruct.damageFactor` multiplies their hits by the Colossus's `activeTier().damage()`, read at each hit as a minion reads its boss's `damageFactor`; never the tier's health or a reinforcement, and tier I while the Colossus is not loaded (Task 23 fix). **An add that is a boss of its own takes its boss's tier's damage the same way** |
| `tuning()` | now B1's tuning with `activeTier().apply(...)` on top: health and damage multiplied, nothing else, so `updateScaling`, `damageFactor()`, `healBase()` and the gear score see the tier. The tier is applied in one place (`configTuning()`) and the result cached: made again on every scaling update and after a change of tier, retune or load, never per hit. `retune(t)` takes B1's tuning without the tier (the tier still goes on top) |
| `attackPhase()`, `phaseFor(attack)`, `phaseFor(combo)` | the stage whose attack and combo lists the boss draws from: from tier III the next one, never past its last; only for threats: `phaseFor` gives a floored defence (`hasCooldownFloor`: a heal, a shield, an immunity) its real `phase()` at every tier, and a combo with a floored link (`BossCombo.hasFlooredLink`) its real stage as a whole. `canStart` (both) and `BossAi.antiAirAttack` go through `phaseFor`; an attack's behaviour, auras, stage minions and the gap after an attack keep the real `phase()`. **A new boss gates its attacks by stage** (`BossAttack.phase` / `phases`, `BossCombo.phase`) and gets earlier moves for free, **and marks its heals and shields `cooldownNeverShortened()`** (§3.11), so they keep their stage; one that gates no threat by stage gets its combo cooldowns at `AscensionTier.FALLBACK_COMBO_PACE` (x0.8) instead (`stageGated()`) |
| `maxMinions()`, `scaledCap(base)` | an add cap at the boss's tier: x1.5 from IV, rounded down (`AscensionTier.cap`). **Every add cap and every gate derived from one goes through `scaledCap`** (`EnderColossus.addCap()`, `VoidSovereign.wraithCap()`); per-call summon counts stay; strict caps keep counting pending summons (§3.12). Read live: a tier dropped mid-fight refuses new adds, and the extras stay until they die |
| `hazardTicks(ticks)` | a lingering hazard's duration (or pulse count) at the boss's tier: x1.5 from IV. **Every arena hazard and lingering zone's duration goes through it**, behind an accessor the site and its test both read (`FrostTitan.wallTicks()`, `StormTitan.staticTicks()`, `VoidSovereign.throneHold()`); not an attack's windows or channels, warnings, the effects a hit leaves, defensive states (B1 decision 25) or what stands all fight. Damage per pulse stays (R3). **A hazard that now outlasts its attack's cooldown gets a gate**, so it never piles up: from tier IV the Frost Titan's glacier_wall waits while its walls stand (`wallsStand()`), and the Sovereign's throne respite stays tier I's (`keepThroneRespite`) |
| `rage()`, `barColorNow()` | tier V: on from the first time health is below `AscensionTier.RAGE_SHARE` (checked in `actuallyHurt` and the AI step), never off, saved as `Rage`; the bar red. In rage threats take `tuning().attackPace() x RAGE_PACE`: attack cooldowns without a floor, combo cooldowns, the gap after an attack (`BossTuning.pacedGap`: never below 20, a shorter gap never shortened); a floored cooldown keeps its value (`AscensionTier.cooldownAfter`). **A new pace site inside `CelestialBoss` uses `threatPace()`** for a threat and `tuning().attackPace()` for a defence; **a boss that sets an attack's cooldown itself reads `cooldownAfter(attack)`** (the Sovereign's throne respite does), so the rage changes both |
| `OneShotCap` | caps every hit of a boss before armor so that a player in the boss's `BossReference` gear takes at most 16 (`capOf(row)` before armor, `limit(row)` after it). On `LivingIncomingDamageEvent`, in this order: the Tide Titan's trident factor (HIGHEST), the cap (`cap`, HIGH), the player's defences (Steadfast, Starward, the armor abilities: NORMAL, so they still cut a capped hit), the backstop (`capBackstop`, LOWEST: the same cap again, for a hit another mod raised). Any living victim but a boss; damage that bypasses invulnerability is never capped. It finds the boss from the source's entity: the boss, a `BossMinion` (its boss, or its boss type while the boss is unloaded), a projectile owned by either, a hazard source with the boss (`BossHazardDamage.of`), a `VoidWraith` that fights for the Sovereign, a Tide Titan's trident whose titan is gone. **A new helper that is no `BossMinion` is added to `OneShotCap.bossPath`**, a new damage source carries the boss as its entity, and a listener that raises a boss's hit runs before HIGH (as the trident factor does); the tier V survey (`bench_survey_tier5_*`) finds any hit that escapes |
| `AscensionProgress.highest`, `unlocked`, `afterWin`, `recordWin`, `claimTrophy`, `releaseTrophy`, `hasTrophy`, `set`, `sync` | the player attachment `ascension` (boss to highest tier won and trophies given; a `Progress` kill reads as tier I won; copied on death). `recordWin` applies the group rule (`afterWin`: `won' = max(won, min(won + 1, N))`). `releaseTrophy` unclaims a trophy that never came: a boss destroyed in its death scene before the payout gives its online recipients' claims back, as does a payout that drops no trophy (`doMobLoot` off) (B2a final fix) |
| `AscensionRewards.forWin(boss, tier, trophy)`, `claimTrophy(player, boss, tier)`, `recordWin(player, boss, name, tier)` | what a win pays (tier - 1 splitters from II, the trophy), the first win's trophy claimed once per player, boss and tier, and one participant's progress with its unlock message (call it before `Progress.recordKill`). Public for B2b's rush, which calls them per rush and tier. A boss's death fixes the tier it pays at as it dies (`deathTier`, saved) |
| `AscensionAltar.SummoningBlock`, `Holder`, `payFor`, `selected`, `cycle`, `selectedOnStack`, `cycleStack` | the summoning side. **A new summoning block implements `SummoningBlock` (which boss) and its block entity `Holder` (a `TierSelections`, saved with it)**; its summon calls `payFor(player, selections, boss)` after its own refusals (null: refused, the refusal shown, nothing taken; a paid tier is confirmed on the action bar) and gives the boss the tier before `addFreshEntity`. A summon that picks its player itself (the pylon) or keeps the choice on an item (the beacon: `selectedOnStack`, `cycleStack`) calls `payFor(player, tier, boss)`. The sneak + right-click listener (`sneakCycle`) needs nothing more: it cycles unless the main hand holds a block, or the main hand is empty and the off-hand holds one (then vanilla's sneak-place runs) |
| `BossStagePayload` tier and rage flag, `BossScenePayload` tier | what the client knows of a boss's tier (bar numeral, red fill, intro card line); protocol `"8"` |
| `AscensionItems.splitter(boss, n)`, `trophy(boss, tier)`, `bossOf(stack)`, `BOSS`, `TIER` | the items' stacks and components (`ascension_boss`, `ascension_tier`; `TIER` is also the beacon's selection); the trophy's tier is its block state, its boss its block entity |

The tier bench (`AscensionBenchTests`, only with `-Pbench`): `bench_tier_<boss>_<n>` fights each boss at Standard,
solo, tiers II to V, with the attackers' gear at the stage a player realistically has (`gearStage`), against its tier I
target (`STRETCH`: at most x1.15 of the tier's health factor); `bench_survey_tier5_<boss>` surveys every attack at tier
V under Finale with the gear scaling's top damage and fails on any hit above `capOf(row)`, the hit before armor. A new
boss (B3) needs nothing more than its `BossReference` row and its id in `BOSSES` to join both.

### 3.14 The Trial (B2b: `trial/`)

Spec: `docs/superpowers/specs/2026-12-04-endgame-b2-ascension-design.md`, Part B2b; numbers and decisions:
`docs/bosses2/BALANCE.md`, "B2b: the boss rush (the Trial)". A Trial Altar sends its starter and everyone within 8
blocks into a colosseum of their own in `celestialascent:trial`; the rush's bosses come one after another at the chosen
tier, a 15-second pause between them; a win pays the rush's own rewards. All server side: the client has the altar's
screen (its state from the menu's extra data, Start a vanilla menu button) and vanilla boss bars. No custom payload,
protocol unchanged. The GameTest server has no mod dimension, so every trial call takes a `ServerLevel` (a run saves its
level's key) and the tests run the arena in the test overworld at far origins.

| Call | Meaning |
|---|---|
| `Rush` (`TITANS`, `EMPIRE_ABYSS`, `STARS`, `GREAT`): `bosses()`, `unlocked(p)`, `cap(p)`, `seals()`, `splittersPerBoss(t)`, `canPay`, `pay`, `missing`, `splitterReward(t)`, `coins()`, `key()` | the rushes. Bosses: `BossReference.BOSSES` in ladder order, filtered by each regional rush's set; **the Great Rush takes every row, so B3's boss joins it through its `BossReference.BOSSES` row alone** (with its coin row in `BossDrops`: `everyLadderBossHasCoinLoot` fails without one, and the Great Rush would pay too few coins). Unlock: every boss killed once (the Great Rush: the other three won, `TrialProgress`). Cap: the lowest `AscensionProgress.unlocked` among its bosses (I with tiers off). Cost: a seal per boss, from III the summon's splitters of each (creative: nothing); `pay` returns the taken stacks (kept for a refund); `missing` is for after `canPay` refused. Rewards: splitters x1.5 rounded down, coins x1.5 of the bosses' mean coin loot (`BossDrops`; memoized, so never called before the registries). Saves and the trophy's block state use `key()`; the menu's buttons and extra data and the trophy's item model go by `ordinal()`: reordering the enum needs `runData` |
| `TrialStart.refusal`, `whoGoes`, `tryStart(starter, altar, arena, rush, tier, grid, timings)`, `ROSTER_RADIUS` | a start: the checks (off, dead or spectating, no dimension, away from the altar's level, a run at this altar, already in a run, locked, over the cap, cannot pay, no free slot; then a missing template), the roster (the starter and everyone within 8 of the altar in its level, alive, no spectator, in no run), the arena placed, the payment kept for a refund, the run added (should `add` refuse, what was paid goes back), its chunks forced, each player's teleport guarded and facing C; should nobody of the roster be in the arena after the teleports, the run is aborted at once with its refund (`abortNow`) and the start returns null (final fix). The missing template's refusal and that abort come after the altar's menu has closed. The menu passes the trial dimension, `TrialArena.Grid.DEFAULT` and `TrialTimings.DEFAULT`; tests the test overworld, `TrialTestKit.grid(k)` and `TrialTimings.FAST` |
| `TrialFlow.tick` (each server tick, `TrialEvents`), `end`, `fail`, `abortAtStop`, `abortNow`, `abortAll`, `leave(p, home)`, `returnToAltar`, `toRespawnPoint`, `beacon`, `onBossDeath`; `HEAL_SHARE`, `MISSING_TICKS`, `DEATH_WAIT`, `MAX_SPAWN_REFUSALS` | the run's steps: the arrival (at its end a crashed run's leftovers go, but not the roster's things), each boss (the clock starts at the first spawn that goes through; a boss gone without a death comes again, a corpse is taken away, five refused spawns in a row abort the run), the pause (heal to half, sweep sparing the players' things), the win (the winners held at the last boss's death, checked in the arena then (`inArena`), paid at its removal; none online: a failure), the return; a failure when nobody is left; a player dropped for leaving the arena's box is told why (`trial.celestialascent.left_arena`) and returned; `abortAtStop` at a stop or after a crash (refund unless won, pending returns), `abortNow` while the server runs (home and refund now); a player leaving; the Return Beacon (two real uses, `TrialRun.confirmGiveUp`; one after a win). Every delivery of owed items goes through `deliverOwed` (package-private), which keeps them owed while the player is in the trial dimension or a running arena |
| `TrialRuns.get(server)`: `runs()`, `runOf(player)`, `at(altar)`, `byId`, `add`, `remove`, `freeSlot`, `arenaAt(level, pos)`, `setPendingReturn`, `takePendingReturn`, `load` | the overworld saved data: one run per altar (`GlobalPos`; `add` never overwrites: false at a held altar), slots 0 to 1023 (`freeSlot` reserves nothing: `add` the run before the next call), the returns owed at the next login; `load` (public for the reload tests) drops an unreadable run and the second of two at one altar |
| `TrialRun` | one run: altar, level, slot, centre C, rush, tier, timings, starter and paid stacks, roster and active players, boss index, phase and deadline, start, death and win ticks, current boss. **Every mutator marks its `TrialRuns` dirty by itself** (an `onChange` hook that `add` and `load` set and `remove` unsets), so a new transition needs no `setDirty()`. Not saved: its own `ServerBossEvent`, the winners held at the last boss's death (`holdWinners(inArena)`; `winners()` falls back to the active set after a restart), the beacon's asks (`confirmGiveUp`: `ASK`, `REPEAT` within `MIN_GAP` (10 ticks) of the latest use, `CONFIRM`), the spawn refusals |
| `TrialArena`: `place`, `footprint`, `chunks`, `force`, `sweep`, `discardDrops`, `box`, `inside`, `arrival`, `arrivalYaw`, `pillars`, `Grid`, the geometry constants | the colosseum: one template (`structure/trial/colosseum.nbt`, `tools/make_trial_arena.py`) placed fresh at every start: its chunks loaded, the arena-edit records in its footprint forgotten (`ArenaEditData.forgetIn`), a clear pass (every block and fluid within 40.5 of C, from C up to C + 12, containers emptied first), then the template; its chunks forced for the run's life. Arrivals on arcs south of C (radius 30, then 33, then 27, 1.5 apart, up to 75 degrees either side of the axis; 151 spots, then the two outer arcs' shared), never nearer C than 27, each facing C. Slot i at x = (i mod 32) x 2048, z = (i div 32) x 2048 from the grid's origin (production C at y 101). The arena: radius 48 round C, from 8 under the floor's bottom to C + `TOP` (72, 16 over the barriers' top; `inside`; `box` is its square for entity queries, the same top). The sweep discards everything in the box but players, items and XP orbs; given the roster (the arrival's clearing, the pause, the win) it also spares the players' things: their projectiles and tamed animals, every trident a player may pick up (pickup not `DISALLOWED`, whoever owns it now), vehicles, armor stands and hanging entities; bosses, minions, the bosses' projectiles, warning zones and effects go. A run's end sweeps everything. `discardDrops` the items and orbs |
| `CelestialBoss.setRushRun(id)`, `rushRun()`, `inRush()` | a rush boss (saved as `RushRun`; set before `addFreshEntity`): the short intro, no loot, splitters, trophy, XP, kill record, ascension record or "defeated" line at its death; resonance stays. **A boss's own death-time drop or record path checks `inRush()`, and so do its helpers that could drop anything**: a rush Colossus's guards share its rush (`EnderColossus.callGuard` sets their `rushRun`), a rush Sovereign's Void Wraiths drop nothing (`VoidWraith.inRush`, saved); a new boss's minor bosses or loot-dropping adds pass the rush on the same way (final fix). A rush boss whose run does not hold it as its current boss is discarded on its next tick (`TrialEvents.onJoin`; minor bosses are skipped: a guard is never its run's current boss), so `remove()` restores its edits: a test adding one outside a run uses `TrialTestKit.addHeld` |
| `TrialProgress`, `TrialStash`, `TrialRecords`, `PendingItems` | per player (attachments `trial` and `trial_stash`, copied on death): the rushes won (highest tier, first wins: `recordWin`, `claimFirst`), and a death's stash (`stash` at a death in a run: a second call merges into its extra stacks, never overwrites; `keep` adds stacks to it (drops other mods add, a logout's open menus); `restore` takes it first and puts back what it did not place should anything throw); per server: the best five times per rush and tier, and the items owed (refunds, a win's rewards that did not fit, and the summoning rituals' stakes: `ritualPaid` at a payment, built by `ritualCost`; `ritualDone` once the boss is in the level, true while it was pending; `refundRituals` at a stop or start), delivered at a login, a return to the altar or a respawn, never to a dead player |
| `TrialRewards.pay(p, rush, tier)`, `giveAll` | a winner's pay: the items in turn, each held or owed (`PendingItems`, never dropped in the arena), the first win's claim spent once its trophy and Trial Star are held or owed, the progress (the rush's, then each boss's `AscensionRewards.recordWin` and kill) recorded even if a stack throws, then the exception goes on (the flow logs it and pays the others). `giveAll` is public for the tests |
| `TrialConfig.enabled()` | `ascension.trialEnabled`: off refuses new runs; runs going finish |
| `ArenaEditData.forgetIn(box)` | drops every arena-edit record inside a box, no block touched: for a structure about to be rewritten (a Trial slot as it is placed). **Never on a box where a fight runs**: its boss's edits would stay for good |
| `TrialEvents` | the listeners: the tick; `LivingDeathEvent` and `LivingDropsEvent` at LOWEST, uncancelled (a rush boss's death noted; a run player's stash and the drops other mods add); `PlayerRespawnPositionEvent` at LOWEST (beside the altar, an anchor's charge given back); `PlayerRespawnEvent` at HIGHEST (the stash back); login (`welcome`), logout (open menus into the inventory, the pending return), a change of level; the no-building rule (`buildingRefused`: break, place, a bucket item's right-click; `onBreak` lets through the break of a boss's arena edit, `ArenaEditData.isBossPlaced`: the bosses' "break it" counterplay, final fix); `stopping(server)` and `started(server)` (public: tests call them as the stop and start do) refund the rituals' stakes, then abort every run |
| The tests' helpers (`test/TrialTestKit`) | `grid(k)` (test k's far origin, C at y 151, origins a whole row of slots apart: `GRID_SPACING`; the `K_*` ids in use are listed there), `arena(h, k)` (the colosseum placed and forced, its floor checked to be Trial Stone, cleared when the test ends), `start(h, starter, altar, [arena,] rush, tier, k[, timings])` (a real start with `FAST`, ended when the test ends; a start a test expects refused goes through it too), `clearBestTimes(h, rush, tier)` (a won run's test clears what it adds), `killBossesAsTheyCome`, `endRun`, `clearArena`, `afterTest(h, cleanup)` (runs passed or failed: `FailedTestCleanup` sweeps only the test's own area), `player`, `playerOnFloor`, `login`, `altar`, `unlock`, `seals`, `cheapRun`, `addHeld` |

The rules a boss lives by in the trial: home is C for every boss, edits reach 32 and the leash is 48 (the arena's floor
is 81 across, the barrier ring keeps players in up to C + 56); the floor's top is Trial Stone (in
`arena_natural_ground`), 3 thick; eight cover pillars stand at radius 24, outside every edit ring; no player but a
creative one builds in the trial dimension or in a running arena's box, but the blocks a boss raises (its arena edits)
break there as in any fight. B1's group health counts the players in the arena (`participants()` looks 64 blocks round
the boss; slots are 2048 apart). Every boss's edit mechanics are proven in the colosseum by `TrialArenaMechanicsTests`
(`b2b_arena_<boss>`), in the test overworld at a far origin (the GameTest server has no mod dimension), with the boss's
own test hooks: each forces its edit attacks there and checks they happen on the Trial Stone floor and restore after the
boss's removal.

### 3.15 The Zenith and the First Ascendant (B3a: `zenith/`, `ascendant/`)

Spec: `docs/superpowers/specs/2026-12-09-endgame-b3-final-boss-design.md` (B3a parts, §4.5); decisions:
`docs/superpowers/plans/2026-12-09-endgame-b3a-decisions.md`; numbers and the decisions the plan and the reviews took:
`docs/bosses2/BALANCE.md`, "B3a: the Zenith and the knight". A Zenith Sigil used on the Ascension Altar sends the
starter, and everyone within 8 blocks who has beaten the Void Sovereign, to a throne arena of their own in
`celestialascent:zenith`: a second kind of the Trial's runs. The First Ascendant fights there through four realm phases
and, since B3b, breaks at 40 % into his ascended form, the flying giant of the finale (§3.16). No custom payload,
protocol unchanged (the Stars realm's dark sky and the blade's colour read synced entity data). The GameTest server has
no mod dimension, so every Zenith call takes a `ServerLevel`, and the tests place the throne in the test overworld at
far origins.

| Call | Meaning |
|---|---|
| `TrialRun.Kind` (`RUSH`, `ZENITH`), `run.arena()`: `RunArena(kind, level, slot, centre)`, `ArenaKind` (`COLOSSEUM`, `ZENITH`) | A run's kind and its one arena; B3b adds a second arena, reserved at the start, for the Great Rush's last act in the Zenith (`next`, §3.16). The arena kind holds the template, box, arrival, boss spawn and placement, and `run.level()`, `slot()` and `centre()` read the arena. Saved flat in the run's tag: B2b's `Level`, `Slot` and `Centre`, plus `Arena` and `Kind`. A tag without them is a B2b colosseum rush. **New code reads a run's geometry through `run.arena()`, never through the colosseum's constants** |
| `RunTerms` (`RushTerms`, `zenith/ZenithTerms`), `TrialStart.tryStart(starter, altar, arena, terms, tier, grid, timings)` | What a kind of run asks of its start: its switch, its refusals (texts under `textPrefix()`: `trial.celestialascent.` or `zenith.celestialascent.`), who may go and who is told why not, and the payment, kept for a refund. The B2b signatures delegate with `RushTerms`. The Zenith has no switch: `ascension.trialEnabled` does not gate it |
| `TrialRuns.freeSlot(ArenaKind)`, `runOf(CelestialBoss)`, `runLink(boss)`, `RunLinked` | Slots are counted per arena kind. A boss's run is found by its rush link (`rushRun`) or by its own (`RunLinked.runId`, the knight's: he has no rush flag, so his loot and records stay). **Every place that asks which run a boss belongs to asks `runOf`** |
| `TrialFlow.runAltar(state)`, `Travel.ZENITH`, `Travel.arenaDimension(key)` | Either altar is a run's altar (for the stash and the respawn). The Trial and the Zenith are arena dimensions: no building, a player in no run goes to their respawn point, owed items wait |
| `ZenithArena` (`place`, `island`, `box`, `inside`, `arrival`, `bossSpawn`, `lamp(realm)`, `safeFloor`, the constants), `ZenithBlocks`, `Realm` | The throne arena: a disc of radius 30.5 with seven islands planned on seams, four realm gates with lamps, the dais and the throne to the north, the pad and the beacon to the south. One template (`structure/zenith/throne.nbt`, written by `tools/make_zenith_arena.py`, whose constants mirror these) is placed fresh at every start on the Trial's grid in the Zenith. The box is radius 46 (40 in B3a: B3b widened it for his aerial finale, whose soft edge pushes fliers back past 40 and holds them at 42, §3.16), from the floor − 24 to C + 72 |
| `ZenithStart.start(player, altarPos)` (the tests' seam `startAtAltar`), `AscensionAltarBlock` | The start: the altar used with a sigil in the main hand. Sneak + use cycles his tier (the altar is a B2a summoning block now); any other use opens the station |
| `ascendant/SkyBinding` (`tick`, `bound`, `forget`, `MODIFIER`), `zenith/FallRescue` (`tick`, `pay`, `GUARD`), `ZenithEvents` | The bound sky: a transient −1 `ADD_MULTIPLIED_TOTAL` on `CREATIVE_FLIGHT`, flight set down, glides stopped, its line at most every 40 ticks; never for creative or spectator players, and gone once his break frees the sky (its beat, tick 100 of 140; at once for a knight loaded past it) and once the fight is over (his death, the return). The fall rescue: below the floor − 12, a run's player goes to the nearest safe floor to the fall (`safeFloorNear`: never in his body, never on a gate's pillar, never on a seam about to break) and takes `min(max / 5, health − 1)` of `zenith_fall` (`pay`, never the last point), never twice within `GUARD`; a player in no run goes to their respawn point instead (unless creative). Mock players never tick: tests call both by hand |
| `CelestialBoss.giveLoot(level, id, player, here, stack)`, `TrialRewards.giveOrOwe` | The loot payout's one hook. By default the loot goes to the feet, as always. The knight in a run hands it through the Trial's give/owe path, only to a participant who is alive and in the arena |
| `CelestialBoss.stagesOf`, `lookStages()`, `stageLoop(base, phase)`, `transitionClip` | The bar's notches and gems come from a boss's own thresholds. `lookStages()` is how many looks a boss has (3; his is 5 since B3b), and `stageLoop` names the loop a stage plays (`idle`, `idle_p2`, ...). The defaults are unchanged for the ten |
| `CelestialBoss.toggledBones()`, `boneShown(bone, partialTick)`, `boneTint(bone)` | Client hooks `BossRenderer` reads from synced state: the bones a boss shows or hides by its state (his realm gems; since B3b his plates, wings and halo by his break, and the riposte's `blade_glow`: §3.16) and a colour multiplied into a bone and its children (his blade's element, from the synced `BLADE_ELEMENT` byte, cleared at his death, on his `blade` bone: `FirstAscendant.BLADE`, a child of `sword` with no turn and the sword's pivot, so the hilt stays gold and no pose changes). The defaults toggle nothing and tint nothing. **To tint part of a bone, give that part a child bone of its own with no turn at the parent's pivot**, and make every check of the art script measure both bones |
| `CelestialBoss.cutBlendTicks(cutClip, next, nextClip)`, `CUT_MARGIN`; `BossTimings.Extras.cutPops`, `tierThreeStages` | How long "main" blends out of a clip cut short: the default blends as before; his pops (0 ticks) into a loop after an attack that ended early and into the scenes his `CUT_POPS` name, the seams no first frame clears. Exported to his timings with `cutMargin` (written only for a boss with pops) and his tier-III stages (written only for a boss that gives them): `tools/art/bosses/first_ascendant_anims.py` reads them, and `TimingsTests.timingsFilesAreCurrent` fails while the file is stale. Stage scales are set on the model's pass only (`!isReRender`), so a glow layer's re-render keeps them |
| `FirstAscendant.transitionTicks`, `customServerAiStep` (B3a's `ENDS_AT_BREAK` and `finalDamage` override are gone) | B3a's temporary end (the blow that reached 40 % killed him) went in B3b: at 40 % his break begins, a TRANSITION of 140 ticks (60 with scenes off) into his ascended form, and his real death pays by the usual rule (§3.16). The `customServerAiStep` override stays: it ends each AI step with `syncBlade()`. B3a's `theBreakEndsTheFight` and `aHealthSetBelowTheBreakEndsHimToo` became `theBreakBeginsHisAscendedForm` and `aHealthSetBelowTheBreakBeginsItToo` |
| `FirstAscendant`'s realm machinery: `realmUp()`, `realmLog()`, `throne()`, `realmEpoch()`, `realmClock(t)`, `quiet(bool)`, `spreadOverFloor`; `ascendant/realm/`: `RealmHost`, `KnightRealm` (`registerMoves`, `setUp(saved)`, `tick`, `save`), `ElementsRealm`, `EnderRealm`, `StarsRealm`, `VoidRealm`; `ascendant/KnightMotion` | A realm is set up lazily in `passiveTick` (the first AI tick outside a scene in a realm phase) and torn down at the next stage change: every realm tag expires, its zones and lingering hazards go, its echoes vanish, and `realmEpoch` kills its scheduled beats. Its floor change spreads in rings over `REALM_SPREAD_TICKS` (12); the teardown is instant. Arena changes happen only on a Zenith throne (`throne()`); where the arena refuses a pylon or a hole, or off a throne, a marked spot or a void zone stands in. The standing realm is saved with him (`Realm`: its phase, its clock, each realm's own state) and carries on after a reload. `quiet` holds his scheduled beats and his echoes, for tests. **A realm reaches the boss only through `RealmHost`; new realm state goes in its realm class, shared machinery on `FirstAscendant`** |
| `FirstAscendant.hit`, `land(e, damage, pattern, hazard)` (`RealmHost.Landing`: `MISSED`, `BLOCKED`, `LANDED`), `untilHit`, `CelestialBoss.strike(e, damage, hazard)` | Each hit's class, a hazard or a blow (PHASE3.md's rule; his row is there), and each player once per hit pattern of an attack run. A blade rider and the counter's push come only with a blow that lands. **The warning is the contract**: a hit lands only inside a warning that stands on its tick (`untilHit` holds a warning drawn as an attack starts until its hit; a Verdict whose landing no longer fits fizzles) |
| `FirstAscendant.phaseFor(BossAttack)`, `drawPhase(a, p, earlier)` | Tier III's union: below the Void phase he draws his realm's moves, the base kit and the next realm's two (a floored move and his combos keep his phase). **Every selection of his goes through `phaseFor`**. The rift's holes and the shadow come only in the Void phase, behind `VoidRealm`'s own gate (`inOwnPhase`, private: each realm keeps its own): **a borrowed move that changes the arena needs such a gate in its realm** |
| `ascendant/StarsSky` (`DIM`, `FADE_TICKS`, `approach`, `takesTheStars`), `client/ZenithSky` (`factor()`) | The Stars realm darkens the Zenith's sky with no payload: the client reads his synced phase. In the Zenith, with a living knight in the Stars realm within 96 blocks, `ZenithSky` fades the factor to `DIM` (0.15) over `FADE_TICKS` (40) client ticks and back after. `SkyRenderer.FallenStarsEffects` scales its stars, nebulae and fog by it. Outside the Zenith the factor is 1. `StarsRealmTests.starGlassMadeAndRestored` pins the rule |
| Test hooks: `forceElement`, `beam`, `constellation`, `openHoles`, `lastConstellation`, `rods(i)`, `realmClock(t)` | Each realm's signature on demand, for the tests and the showcase |
| `AscendantDamage`, `boss/DotGate` | Every damage number of his in one table, checked against R1–R3 by a pure test. One damage-over-time clock per boss; the Void Sovereign uses it now too |
| `boss/EchoCapable`, `Echoes.arrive`, `of`, `vanish`, `reach`, `client/EchoLook` | The existing minions as echoes: a synced tint, a lifetime, half health, no loot, drawn translucent and tinted. **A minion that serves as an echo implements `EchoCapable`**; every `BossMinion` and the Void Wraith do. **An echo never despawns far from players** (`removeWhenFarAway` false: a `BossMinion` always, the Void Wraith while it is an echo); its life, its realm and its owner's checks send it off |
| `RealmHost.hintFirstShadow()` | The shadow's line ("dodge twice"), with the first shadow each player near him sees (within 48 blocks on each axis, as `hint`; an unsaved set of the players shown) |
| `BossSummons.summoningBlocks()`, `CelestialBoss.shownMinions()` | JEI's summoning catalysts come from one list (the Ascension Altar among them): **a new summoning block goes on it**. A summon page names the boss's minions: by default its one `shownMinion()`, his nine echo kinds in turn |
| The tests' helpers | `TrialTestKit.zenithArena(h, k)`, `zenithRun`, `ascensionAltar`, `refuseArenaChanges` and `configForBatch(switch, to)` with `restoreBatchConfig`, `refuseMobGriefing(server)` with `restoreBatchRules(server)` (each refused or ruled test in a batch of its own, the restore in its `@AfterBatch`), `receivedCount(p, key, overlay)`. `ZenithTestKit.worthy`, `start`, `throneRun` (his AI off), `liveThroneRun` (his AI on, his moves cooled, the players healed), `knight`, `defeat`. `AscendantKitTests.knight` (any floor), `standing`, `knightOnThrone` (a placed throne), `victim`, `target`, `near`, `standsOnTheHit`. `ArenaProofTests.lit` |

The rules he fights by in the Zenith:
- His home is C. He spawns on the dais and rises from the throne.
- His realm edits reach the floor's disc. Only the Zenith floor's own blocks change, and the lamps are lit as edits of
  their own: as signals (`ArenaEdits.signal`, the same block in another state, its fluid and collision shape unchanged),
  which light where the arena refuses his other changes (mob griefing off, arena changes off, a claim) and are recorded
  and restored as every edit.
- The Elements realm's dust is sparse and runs along his blade, placed from his rest grip in his body's frame
  (`ElementsRealm.bladeAt`), never while an attack of his runs or he reels from a stagger: the server plays no clip.
  **Keep a boss's particles off its face and chest**, where every close-up looks.
- No player but a creative one builds in the Zenith. Of the blocks he raises, only the pylons' end rods break; his floors,
  the lit lamps, the pillars and the pylons' bodies are fixed (only a creative player breaks them), and none of his blocks
  changes in place (no tool's change, no wax).
- B1's group health counts the players in the arena.
- Every realm's mechanic is proven on the placed throne by `ArenaProofTests` (`b3a_proofs`), and a whole ascent by
  `ZenithRunTests` (`b3a_e2e`).

### 3.16 The finale (B3b: `ascendant/finale/`)

Spec: `docs/superpowers/specs/2026-12-09-endgame-b3-final-boss-design.md` (B3b parts, §4.5); decisions:
`docs/superpowers/plans/2026-12-14-endgame-b3b-decisions.md` (its "Corrections after planning" bind); numbers and the
decisions the plan and the reviews took: `docs/bosses2/BALANCE.md`, "B3b: the break and the ascended form". At 40 % his
armour breaks: a TRANSITION of 140 ticks (60 with scenes off) in which he rises, grows to the giant (scale 3) and, on a
throne, the seams between the seven islands break away and the sky is freed. Then he flies, with nine moves of his own,
until his death in the air. No payload or protocol change.

| Piece | What it gives |
|---|---|
| `CelestialBoss.transitionTicks(newPhase, cinematic)` | a stage change's own length (his break 140/60); the timings write `transitionByStage` |
| `CelestialBoss.poiseLocked()` | true while poise must not stagger him: his whole Last Ascension; the framework's stagger after an ultimate still comes at its end |
| `CelestialBoss.shadowScale(pt)` | the renderer's shadow factor (his scale; 1 for the ten) |
| `CelestialBoss.giveLoot(...)` (a boolean now), `releaseUnpaidTrophies` (both internal, not API: `giveLoot` is a protected hook for a boss's own payout, `releaseUnpaidTrophies` private) | whether the payout handed over; an unpaid participant's trophy claim released (players online only) |
| `CelestialBoss.enemiesInColumn(zone, down, up)` | a column from `down` under the zone (the two-argument one's is `Telegraph.HEIGHT_RANGE`, 3, and calls it so): his anti-air columns under the islands |
| `FirstAscendant.formScale()`, `setFormScale(f)`, `GIANT_SCALE` (3), `fudgePositionAfterSizeChange` (false) | the synced scale (1 to 3, saved as `Scale`), his box and eyes with it, growing about its feet: vanilla's nudge is off, his fit checks replace it |
| `FirstAscendant.travel`, `canFlyToTarget`, `onTargetHidden`, `floor(p)` | his flight by velocity alone (0.91 kept a tick; with NoAi he stays still, as vanilla keeps such a mob); the hiding rule's answer runs his guard at once; **in stage 5 `floor(p)` is `Finale.finaleGround(p)`**, so a realm rider's patch lies under its victim, not under him |
| `FinaleHost` (extends `RealmHost`) | `finale()`, `formScale()`, `setFormScale()`, `moveSelf()`, `fxStartedAgo(spec, elapsed)`, `leaveShadow(...)` (a zone or a pattern of them, or a zone with its column's depth), `elementOn(...)` (with the storm jump's predicate), `ultimateHit(r)`; `RealmHost.enemiesInColumn(zone, down, up)` |
| `Finale` | the break's beats (`beat(tick, length)`, `LIFT_END`, `PLATES_*`, `GROW_*`, `SKY_FREE`), the lift (`liftTarget`, `openSky`, `grownFits`), `finaleGround(p)`, `centre()`, `onThrone()`, `islandSpot(k, p)`, `seams()`, `edge()`, `playersInArena()`, Shadow Echo's charges (`chargeShadows`, `startRun`, `shadowedRun`), `ascendedTicks()`, the seals (`keepSeal`, `letSealsGo`) |
| `FinaleMotion` | flight bounds (radius 28, feet from C + 2 to C + 24), the hover (5 up, 8 toward C, a drift of 0.35 a tick), the guard (a clear spot only; once a second in scenes and after a search that failed), `aloft(e)`, `clamp`, `inBounds` |
| `FinaleEdge` (`EDGE_PUSH` 0.8, `EDGE_HOLD` 42, `ASCENDED_CEILING_HOLD` C + 30, `RUN_REACH` 16, `EDGE_GAP` 40) | the soft edge on each of his ticks once his sky is free (only in his ascended form), his DEATH scene too: an aloft player's outward speed past 40 made inward, held at 42 and under C + 30, 3 under his crown at his flight's ceiling (a teleport where their box fits, the motion resent), the line every 40 ticks |
| `SeamBreak` (`TAG` `finale/seams`, `SEAM_COLUMNS` 1406, `SEAM_EDITS` 4218, `MOVE_PLAYERS` 68, `SEAMS_FROM` to `SEAMS_TO` 70 to 100) | the seams in rings, Seam Stone only; the players on seams moved at 68; `settled()`, and for a resume `movePlayersOnce`, `breakAll` |
| `FinaleMoves` | a move group's base: `begin(fromTick)` (and `begin(fromTick, takesCharge)`), `shadowed()`, `ground(p)`, `columnDepth()` (an anti-air column's depth: on a throne down to the rescue's line, C.y − 13; else 3), `column(zone)` (its zone drawn over the gaps where the column reaches deeper than 3: on a throne), `columnUp(zone, up)` (its height over the zone: on a throne at least to C + `COLUMN_TOP`, 32), `islandOf(e)`, `islandAt(p)`, `islandFloor(k)`, `toward(p)`, `untilHitAt(hit)` |
| `AscendedMoves`, `GiantMoves`, `LastAscension`, `RealmSeal` | the nine moves (`wing_gale`, `crown_dive`, `shadow_echo`, `four_realm_beam`, `elemental_cascade_giant`, `starfall_giant`, `blink_chain_giant`, `void_grasp_giant`, `final_ascension`) and the combo `ascended_onslaught`; `AscendedMoves.beamLine` and `GiantMoves.blinkCut` (a line from two points too close becomes a short line along the move); `GiantMoves.islandsBeside`; `RealmSeal.healthFor` (26 × group × tier × preset) |
| `ZenithArena` | `ISLANDS` (7), `islandCentre(k)`, `islandRadius(k)`, `islandOf(dx, dz)`, `islandEdges`, `edgesNearest`, `nearestIslandEdge`, `seamsOutward`, `safeFloorNear(l, c, x, z, avoid, skipSeams)`, `BOX_RADIUS` 46, `SOFT_EDGE` 40 |
| `SafePush.keptOnGround(e, v)` | a velocity kept on the victim's ground as a whole (the giant grasp's tick: a lagging client never slides into a seam) |
| `SceneLines` | the lines by boss path, scene and stage; `key(boss, scene, stage, length)`: no intro line in an intro shorter than `INTRO_TICKS`; `wrapWidth`, `MIN_WRAP`, `MAX_ROWS`, `MAX_HALF` |
| `TrialRun.next()`, `arenas()`, `nextArena()`, `arriving(until)`; `TrialFlow.moveOn`; `Rush.mayGo` | a run's last act in another arena (the Great Rush's Zenith, reserved and placed at the start, forced from the move on); the move (the players' things owed first, their pets after them to their arrival spots, a failed move back to the altar, nobody arriving an abort with its refund); in the Great Rush only his slayers go along |
| `NextStep.FINALE` | the step after the Ascendant armour, before `DONE` |
| The tests' helpers | `ZenithTestKit.finish` (his death from his real break), `defeat` (loaded past it), `kill` (the killing blow alone, under his tuning as it stands), `throneFloor`, `floorRestored`; `BreakTests.breakTick`, `reload`; `AscendantKitTests.knightOnThrone`, `clearBody`, `standsOnTheHit`, `zonesMadeIn` (the warning zones made in a box, in order); `EdgeTests.drawn` (those of them drawn over the gaps, or not); `TrialTestKit.untickWhileBatchRuns`, `untilArenaTicks` (an arena's forced chunks ticking its entities again, before `clearArena` sweeps it); far-origin grids 132 to 180 |

Hard rules of the finale:
- a zone in stage 5 lies on `Finale.finaleGround` (never `floor(position())`, which looks from his height in flight);
  `FirstAscendant.floor(p)` answers it in stage 5;
- a warning drawn as an attack starts stands to its hit with `untilHitAt(hit)` (any callback) or `untilHit` (from
  `onStart`), and every hit lands inside a warning that stands on its tick;
- a moving warning is steady (`isSteady`): tests check it with a moving zone's own check, not `standsOnTheHit`;
- every hit has its class (hazard or blow) and its row in `AscendantDamage.FINALE`;
- a stage-5 attack starts through `begin(i)`: it takes a Shadow Echo charge where one is left (the ultimate passes
  `false`), and a charged run deals its shadowed numbers and leaves its shadow;
- **a line from two points can have no length** (his column over his target, a blink to where he is): `Fx.warn`
  refuses it and throws in development, so build such a line with a minimum and a direction to fall back on
  (`beamLine`, `blinkCut`);
- a pull's centre lies on an island, and its tick keeps the victim's velocity on its ground (`keptOnGround`); a flier's
  pull and push are 3D, a glider is not pulled;
- **no flier out of reach:** in his ascended form the edge holds fliers under C + 30, under his crown at his flight's
  ceiling, and on a throne a move that answers fliers strikes its column down to the rescue's line (`columnDepth()`)
  and up to at least C + 32 (`columnUp`), its shadow the same column (`leaveShadow(zone, damage, hazard, down, up)`),
  and its zone is drawn over the gaps (`column(zone)`: flat at the floor's height over every gap, so a flier under the
  islands sees the warning from below; the islands' own tops hide it there); a new anti-air move does the same;
- a new stage-5 clip starts and ends on `idle_p5` (`hold_guard`, `hover_feet`), its inner beats read from Java
  (`ATTACKS.beat`), checked as a flier's (an island at least `FLIGHT_FLOOR` under his feet);
- a stage-5 test on the FLOOR template needs `skyAccess = true` (§8); one on a far-origin throne needs nothing.

### 3.17 Evolution 2.0, part one (C1: `evolution/`, set bonuses 2.0)

Spec: `docs/superpowers/specs/2026-12-20-evolution-2-design.md` (§1, §2); decisions:
`docs/superpowers/plans/2026-12-20-evolution-c1-decisions.md` (its "Corrections after planning" bind, "During execution"
among them); numbers and the plan's decisions: `docs/bosses2/BALANCE.md`, "C1: Stages IV–V". Five stages for every
armour piece and weapon; a 2-piece bonus per set; two new full-set abilities per set at set stages IV and V. No payload
or protocol change.

| Piece | What it gives |
|---|---|
| `evolution/Stages` | `MAX_STAGE` (5), `STAGE` and `RESONANCE` (ids `armor_stage`, `resonance`), `required` (600/1800/4000/8000), `evolve`, `asFirstStage` (the gear score's copy), `modifierId`/`isStageModifier` (`celestialascent:stage_*`), `boneStage` (a model bone's stage by its prefix) |
| `evolution/EvolutionCosts` | `Step(station, stationBlock, mats)` per set and stage; `step`, `matsFor`, `stationFor`, `ghosts`, `resetsStage`, `sample`; `splitters(count, bosses...)` (one slot, one boss's, any of the listed), `stageFive(material)` (the Ascension Altar for every set) |
| `evolution/StageValues` | armour, toughness, knockback and the ward per stage; weapon damage per weapon family and stage (`weaponDamage(family, stage)`); `recast(base, floor, setStage)` (x0.8 a stage); the attribute handlers read them; the bench tunes only IV/V (weapons per family: each rising, V at most `WEAPON_DAMAGE_CAP` +8, a later family's never below an earlier one's at V) |
| `evolution/StageWard` | the stage ward (2 % / 4 % a piece at IV / V, summed), players only, at NORMAL; it lets the fixed costs through |
| `evolution/Resonance`, `Numerals` | what a kill is worth and the kill listener; I–V |
| `armor/ArmorSets` | `pieceCounts`, `pairedSets`, `pairAbility`, `pairBonus` (`set2_<set>_<name>`): a set's 2-piece bonus with two or more pieces, a full set's too; `syncBonuses` puts them on with the full set's; `onRespawn`, `HEALTH_ON_LOGOUT` (the bonuses and the health back after a respawn, a relog, the End) |
| `armor/AbilityTargets` | `boss` (every CelestialBoss, `celestialascent:bosses`, `Tags.EntityTypes.BOSSES`), `ally` (a `PlayerAlly`), `decoy` (an ally monsters take as a target: the Afterimage), `monster`, `monstersNear`, `setTarget`, `dropTarget`, `dropBrainTarget` (a mob's target and, for a brain mob, its brain's attack target) |
| `armor/PlayerAlly` | `allyOwner`, `decoy`: a player's sentinel or image |
| `armor/PlayerFx` | `send(owner, spec)`: a player ability's Fx 2.0 effect under any owner entity but a boss; a part past the world border left out (R23), the rest checked by `BossFx.prepare`, at most `MAX_LIFE` (60 ticks); `sentBy(owner)` for tests |
| `armor/PlayerStamps` | `ready`, `within`, `stamp`, `clear`: a per-player game-time stamp (a cooldown, a short state), gone at logout, none when it is later than now |

Rules:
- a new stage value comes from the `STAGE` component through an attribute handler, never baked into a stack (§3.12);
- a set's stage IV/V ability checks the worn set (`ArmorSets.fullSet(p) == <set>`), not only `ArmorStages.setStage` (rule 25);
- its damage is the player's magic (`indirectMagic(p, p)`), once a target and hit; bosses take it through their hurt (the 8 % cap); it never pulls, pushes, blinds or fools a boss (`AbilityTargets.boss`: the mod's, vanilla's and other mods' bosses);
- its look goes through `PlayerFx` (a test reads `sentBy`; two looks do not: the Four Seals' standing seals are a synced attachment and a render layer, only a spent seal's flash is `PlayerFx`, and Daylight Stars reuse the falling stars' `Fx.fall`), and it reads by day as well as at night (§3.10, "Readable by day"); `PlayerFx.send` handles the world border for every player ability: it leaves out a part with a spot past the border, or a line with an end past it (`BossFx.insideBorder`'s test; a debug line in development, nothing in production; decision R23), so an ability never checks the border itself (the Void Rift's rim 5 blocks out, the Crown's spark on a target's head, Primal Force's bolts, an owner standing outside the border); a listener of it is a static method of the set's ability class;
- NeoForge's `FakePlayer` (a machine's, a block's) is no player to an ability: no `PlayerFx` receiver, no Crown ally;
- its cooldown, and any per-player game-time stamp, is a `PlayerStamps` (never a map of its own): cleared at logout, a stamp of a later clock counts as none (§8, "Evolution 2.0 (C1)"); what must outlive a logout or a death goes under `Player.PERSISTED_NBT_TAG` (the Void Shroud's `celestialascent:void_shroud`);
- to set or drop a mob's target, use `AbilityTargets.setTarget`/`dropTarget`: a brain mob (a hoglin, a piglin, a breeze) targets through its brain's attack target, which `Mob.setTarget` alone does not reach; never point them at a Warden (its anger picks its target: `setTarget` refuses one);
- a player's decoy: `BossMinion.setTarget` and `canAttack` take a player's decoy (`AbilityTargets.decoy`: the Afterimage) as well as a player or null, so a boss's minions chase the image (a shared-file change of C1); a mod boss never targets a player's ally (`CelestialBoss`' guard, rule 25's neighbour; a Wither may target an allied sentinel, never the image, decision C.6: BALANCE's Known limits);
- an entity a player's ability makes (the allied sentinel, the image) is never saved, and counts its life in game time (an expiry tick, not a count of its own ticks): one whose chunk stops ticking keeps no life for later;
- every player defence lets the fixed costs through (`#minecraft:bypasses_effects`: the Zenith fall rescue's and the Void realm's fifth of the max health, starving) and damage that bypasses invulnerability: the stage ward, the Void Shroud's intangibility, the Void dash's 12 invulnerable ticks (decision R22: before, a dash timed just before a fall rescue made it free), the Four Seals, as vanilla's Resistance and Protection do; the one exception is the Ascendant set's immunity to starving (it is never hungry);
- a synced attachment of player state exists only while it has something to show (`removeData` otherwise; `AscendantAbilities.FOUR_SEALS`), and comes off before a change of dimension for a player without the attachment channel (`beforeTravel`): NeoForge's initial sync (login, respawn, a change of dimension) sends every synced attachment a player holds without asking the sync predicate, and a connection without the channel (a GameTest player's) throws on it;
- a test that hurts a fresh survival player calls `Bosses2Tests.hurtable(p)` first (§6, "Survival players": unhurtable for its first 60 ticks);
- a stage IV/V armour part follows rule 24: bones `stage4_`/`stage5_` after every other bone, packed by `Model.pack_banded` (stages I–III exactly as `pack()`, the IV/V cubes in a band below, the atlas height doubled), its glow through `_glowmask`, its stage V trim a 1-texel line in the set's glow colour (`mats.rim_line`; the Titan set's on its parts' own faces, `mats.edge_glow`), more than 0.05 px off every neighbouring face (a leg/boot pair without texels on both faces in the overlap is only a warning: Imperial keeps three, its stage V lit shin and cuisse lines).

The art toolkit (`tools/art/`):
- `tools/art/proof/regen_all.sh` reruns every generator C1's and C2's art reaches, and the 3D weapons' (19 `exit` lines when all pass) and fails loudly (exit 1) if one fails, since a crashed generator leaves old files the hashes would call unchanged: always chain it, `bash tools/art/proof/regen_all.sh > LOG && ./gradlew runData && python -I tools/art/proof/hashes.py OUT`;
- `tools/art/proof/hashes.py OUT` is strict: every folder it hashes must exist and be readable (a missing one stops it); it compares one working copy with itself, before and after, never two checkouts; datagen's `.cache` is left out;
- `tools/art/armor/stage_proof.py` takes one pre-art base per set (`set=BASE`: titan=e1b91112, imperial=ecc9c807, stellar=242f5be5, void=0091372b, ascendant=84fe8330, each the commit before that set's stage IV/V art) and refuses a base whose geo already has stage IV/V bones;
- `tools/art/armor/plane_scan.py` holds the one-sided-plane check, the coplanar check (a stage IV/V pair moving as one, planes within 0.05 px: a failure), the leg/boot pairs (a failure where both faces have texels in the overlap, else a warning) and the rest-pose warnings (head, body and legs lined up as a player standing still holds them); stage I–III's own pairs are frozen;
- armorlib's `nudge` and `grow` move a cube or add to its inflate in the export only (the painter paints it as built, so no texel moves); `common_geo.mirror_params` mirrors a nudge for a part's other side, and `check_mirrored` (run as the module loads) checks the mirrored helpers stay symmetric;
- `mats.rim_line(lit, spark)` draws the stage V glow lines (a line cube over a part; its `edges`, `caps`, `faces`), `mats.edge_glow` a border on a part's own faces;
- `tools/art/build_all.validate()` checks every `fx_*` texture's size (a square power of two, a multiple of 16), as the block atlas needs. A generator that writes palette PNGs (`elkit.write_png`) needs `check_png` told so: it wants RGBA otherwise.

### 3.18 Evolution 2.0, part two (C2: `evolution/perk/`, `evolution/socket/`, `evolution/build/`, the station's tabs)

Spec: `docs/superpowers/specs/2026-12-20-evolution-2-design.md` (§3, §4, §5). What was built, its numbers, the decisions
with their reasons, the known limits and the notes for the ports: `docs/bosses2/BALANCE.md`, "C2: Builds". The plan's
documents (`docs/superpowers/plans/2026-12-24-evolution-c2-*.md`) are older than the rulings made while it was built.

C2 adds a choice of two perks at each of stages II to V for every evolving piece (56 perks, seven kinds of gear), up to
three boss splitters in a piece's sockets (a power on armour and one on a weapon for each of the 11 bosses), three tabs in
every station, the mod's first mixins and one payload (protocol 9). A **build** is what a player wears and holds of all
that. A **part** is one perk's or one power's behaviour.

| Piece | What it gives |
|---|---|
| `evolution/perk/Perks`, `PerkChoices`, `PerkOption` | the component `celestialascent:perks`, a pick a stage; `choice`, `set`, `clear`, `reached`, `nextStage`, `emptyReached`, `perk`, `reachedPerks`, `pendingPerk`, `rechooseCost`. A pick of a stage not reached yet is pending: it does nothing |
| `evolution/socket/Sockets` | the component `celestialascent:sockets`, at most 3 boss ids, unknown ones kept; `open` (1, 2, 3 at stages III, IV, V), `free`, `insert`, `remove`, `takeAll`, `bossOf`, `REMOVE_COST` |
| `evolution/perk/PerkId`, `PerkKind`, `PerkValues`; `evolution/socket/PowerId`, `PowerValues` | the one table of every perk and power: kind, stage, option, numbers, declared modifiers (`Attr`), the numbers its text shows (`Shown`). The tooltip, the Codex, JEI, the station and the tests read it |
| `evolution/build/Build` | `of(player)`: the build, read fresh from the items for every event; `copies`, `forEach`, `sum`, `any`. The player's modifiers: `syncPlayer`, `PLAYER_ATTRIBUTES`, `modifierId`, `playerModifierId`. A part's state: `onForget`, `forget`. The hit: `hitOf`, `melee`, `mainTarget`, `abilityHits`, `whole`. The caps: `bossFactor`, `capped`, `capsNumbers` (whom the +30 % and the 5 % hold against: a boss, a realm seal or a player), `capsAsBoss` (who is a boss to everything else), `lifestealHeal`, `BOSS_PERCENT_CAP`, `BOSS_LIFESTEAL_CAP`, `PIERCE_CAP`. A boss's push: `pushFactor`, between `PUSH_FACTOR_FLOOR` 0.5 and `PUSH_FACTOR_CEILING` 1. `player(e)`: the player a build may belong to, null for a FakePlayer |
| `evolution/build/Hooks`, `Parts`, `BuildEvents` | what a part may implement (every method empty by default); the registry, one line per kind and side; the one dispatch, which reads the build and calls the parts. `Hooks.dodgesInCooldown` is the dodge of a blow that lands in the hurt cooldown for its difference |
| `evolution/build/Hit`, `HitCounter`, `BuildStamps` | the hit as the attacker's hooks see it (`boss`: whether its target is a boss to the parts; `capped`: whether the two caps hold; `source`: for a bow's arrow, which no hook sees otherwise); main-target hits per player and target (Focus, Star Blade); short per-player times that a respawn forgets |
| `evolution/build/SideHits` | `hit`, `hitAll`, `around`: every extra hit of a part, with a damage type of its own (`build_side_hit`) and the target's hurt cooldown given back. `star(p)`: the source of a falling star. `leftBehind(source)`: whether nobody struck this blow now (a side hit, a star, Thorns); a boss that answers whoever strikes it asks this (`FirstAscendant.strikesNow`) |
| `evolution/build/BuildGuards` | crafting repair refuses a piece above stage I, an infused one, or one with resonance, perks or sockets; the grindstone refuses one in its bottom slot; the anvil refuses sockets in its right slot, and there also a bow or crossbow above stage I or with perks |
| `evolution/build/BuildTooltip` | the two pages of gear from stage II up (`paged`, `hint`): the piece, and behind Shift its set's bonuses or the weapon's abilities. `append`, `powerLine`, `splitter`, `overCap` and `markOverCap` |
| `evolution/socket/ArmorPowers` | `dodgeable`, `inWarningZone`, `daylight`; `ZONE_GRACE` (2 ticks a zone still bars a dodge after its attack), `DODGE_HOLDS` (10 ticks a dodge covers the same attacker), `UNSAFE_STEP` (the tag the Ender Colossus's step avoids) |
| `evolution/perk/MultitoolPerks`, `weapons/MultiBreak` | `moreBlocks`: what a break mines besides its own block (null: no perk takes it, the 3x3 may). `breakAll`: the one place that breaks extra blocks, with vanilla's refusals and one guard against nesting |
| `core/station/StationButtons`, `StationEdits`, `StationLayout` | the button ids and their encoders; every check and edit on the server (`mayEdit`, `picksHere`, `REFUSALS`, `returnSplitters`); the screen's geometry without a screen, which the fit tests read |
| `boss/SafePush` | `of`: a boss's push, cut by the victim's build (`factored`) and made safe; `pull`: made safe without the cut; `onTop`, `strengthOnTop`, `withoutPush`: a player's push on top of a hit, never weaker than the hit alone; `flies`: who takes such a push whole; `gravity`: the gravity a body falls with once a hover ends, as every push or hit ends it; `burns`, `unsafe`: what a block does to whoever lands on it |
| `boss/CelestialBoss` | `zoneCovers(pos, ticks)`: whether a warning zone announced what strikes there; `attackRun()`: which attack runs now (0: none); `strikeAnnounced`: a blow that counts as announced outside its zone; `flies()`; `HIT_CAP` (8 % of the max health a hit) |
| `economy/Coins` | `format(amount, language)` and `format(amount, reader)`; `canPay`, `shortfall`, `charge`, `shortfallMessage` |
| `core/Units.keep` | a number and its %, s or ✦ on one line, for whatever wraps text itself |
| `evolution/build/BuildTexts`; `datagen/BuildLang`; `guide/GuideChapters` (`builds`) | the name and text of every perk and power in both languages, each written once; every other C2 text and the lang keys of both; the Codex chapter "Perks & Sockets", whose lists are built from `BuildTexts` |

Writing a perk or a power:
- It is a `Hooks` implementation in its kind's class (`HelmetPerks` to `MultitoolPerks`, `ArmorPowers`, `WeaponPowers`) and reaches the dispatch through that class's map in `Parts`. It has no listener of its own (rule 27). A perk acts while its piece is worn or, for a weapon, in the main hand, from the moment its stage is reached. Armour's sockets give armour powers, the main hand's weapon powers.
- `n` is the count: 1 for a perk, 1 to 3 for a power, whose values grow with it (B.4, B.5).
- `percent`, `pierce` and `lifesteal` are questions, asked only for the hits of the player's own weapon (`Build.own`: a melee hit, or an arrow of a Celestial bow or crossbow they shot), as often as a test or the bench likes: they change nothing. What counts or triggers belongs in `afterHit`, which only a main target gets, or in `kill`.
- `afterHit` also comes for a hit that took no health. A part that needs damage checks `getNewDamage() > 0`.
- From inside `afterHit` a part neither side-hits nor pushes the struck target; it does so a tick later (`Scheduler.later`, rule 28).
- Armour, toughness and knockback resistance past vanilla's caps are a `ward` or a `pushFactor`, never an attribute (B.6). A ward lets through what bypasses invulnerability or effects.
- No slow, blind, push or pull on a boss (`AbilityTargets.boss`, B.12). A player gets them, but the caps' two numbers hold against a player as against a boss (B.30).
- A perk or power that does something else to a boss says so in its own text ("(bosses: +10%% damage)", B.14).
- A dodge never works against a boss's hazard or against what a warning zone announced (`ArmorPowers.dodgeable`, `inWarningZone`). A boss's blow that lands outside its zone but was announced goes through `strikeAnnounced`.
- A fall perk does nothing while its wearer is Grounded (B.13). Double Jump and Air Step do nothing under a bound sky either (`SkyBinding.bound`).
- A perk that changes how its wearer falls ends with any push or hit of it (`hurtMarked` at its tick, and the `knockback` hook for the two that leave no mark: a player's swing and a blow from `core/Scheduler`), since `SafePush` judges a push by a plain fall (B.31). The server knows that a client falls by `fallDistance` alone: its landing packet still moves down.
- A part's state for a player goes with `Build.onForget` (a logout, a respawn); `BuildStamps` and `HitCounter` do that themselves. A cooldown that must outlive a death is a `PlayerStamps`. State in a static map that outlives a server is cleared at `ServerStoppedEvent`.
- What a client sends is one round trip old, and the server's own move of a player is not the client's: `ServerPlayer.getKnownMovement` is what the client last did. A velocity set for a player (`hurtMarked`) stops whatever the client was flying, so set the whole of it.
- A cost is refused with `Coins.canPay` and `shortfallMessage` and paid with `Coins.charge`. A server's text formats an amount for its reader.
- A new lang key that names the First Ascendant, the Zenith or the Spark joins `AscendantTextTests.KEYS`. In German: "Perk", "Sockel", "Aufwertung" for an upgrade into the next set, "Aufstiegssplitter" (never "Splitter" alone).
- Its frames go into `Showcase.c2Rest` or beside the other looks in `c2Shots`, each one able to run alone (`-PshowcaseOnly`).

Testing it:
- `BuildTestKit`: pieces at a stage with perks and sockets (`at`, `perks`, `sockets`, `piece`), `wear`, `hold`, `apply`, `tick`, a real swing's marks (`swing`, `crit`, `charge`), `meleeHit`, and `SHIFT` for a tooltip's second page. `ArmorPerkKit`: a victim's or a boss's loss of health and the knockback of a hit. `StationTestKit`: a placed station, its menu, `click`, `press`, `runTicks`.
- A mock player never ticks: a build needs none, a player modifier comes with `BuildTestKit.apply` or `tick`, a payload is tested through its server method.
- `MovingClient` is a player whose own game moves it by vanilla's rules, a set round trip away from the server. Every test about falling, jumping, hovering or being pushed in the air uses it: `setOnGround` on a mock player shows neither the client's lag nor that the server's own move leaves the ground a tick before the client does.
- A push judged by `SafePush` is tested with the real body: hit the target, let it move, and look where it lies.
- A test that reads a mob's health or fire over several ticks takes husks, vexes or bosses. The test floor lets the sky's light through, and zombies burn by day.

### 3.19 Ranged weapons (D1: `weapons/ranged/`, `evolution/perk/BowPerks`, `CrossbowPerks`, `tools/art/weapons3d/`)

Spec: `docs/superpowers/specs/2026-12-27-arsenal-d1-ranged-design.md`. Numbers, decisions and known limits:
`docs/bosses2/BALANCE.md`, "D1: Bows and crossbows". The ports: `docs/ports/PORTING.md`, "2.0: D1".

A **shot** is an arrow or bolt that a player shot from a Celestial bow or crossbow. It is a hit of its weapon, as a swing is
one of the sword: with that weapon's damage, abilities, perks, sockets and resonance, as they were when it left.

| Piece | What it gives |
|---|---|
| `weapons/ranged/Shot` | what an arrow remembers, saved with it: `power`, `full`, `extra`, `mainHand`, `sneaking`, `from`, `struck`, `landed`. `of(entity)`, `of(source)` and `arrow(source)`: the shot, or null for any other arrow. `weapon(arrow)`: the one place that knows the arrow's weapon (a copy); `stack(arrow)`: the very stack it left. `main(target)`: whether that is the shot's one main target. `forget`, `sentBack`: from here on it is vanilla's arrow. `volley()`: an extra one of half the damage. `NotAShot`: the loot condition for an enchantment `ShotDamage` counts itself |
| `weapons/ranged/ShotDamage` | `total`: what a shot deals, rounded once; set as the arrow's base damage in `ProjectileImpactEvent` at LOWEST. `plain`: what the tooltip says. `perSecond`: what the gear score counts |
| `weapons/ranged/RangedValues` | the numbers: `damage`, `factor` (×1.45, ×2), `drawTicks`, `loadTicks`, `walkFactor`, `BOLT_GAP`, `PLAYER_BOLT`, `VOLLEY`; `bonus`, the mod's own modifiers on attack damage and speed |
| `weapons/ranged/RangedAbilities` | the set abilities where an arrow's differ from the sword's (Tide's push, the star, Void's healing), and `enderArrow` |
| `weapons/ranged/ArrowMotion` | the payload that tells a client how an arrow faster than 3.9 blocks a tick on an axis really flies |
| `evolution/perk/BowPerks`, `CrossbowPerks` | the 16 perks; `burst` (Comet Arrow, Blast Bolt), `glides` (Skyhunter), `nailedNow` and `ownStar` (Nail Bolt) |
| `evolution/build/Hooks` | `shot`: a full shot's own arrow has left the weapon and is in the world. `arrowSpeed`: a factor on the speed, multiplied over the parts |
| `evolution/build/Build` | `of(player, source)`: the build behind a hit, for an arrow the worn armour and its own weapon (from the off hand no weapon). `own`: a melee hit or a shot. `Hit.shot`, `ranged()`, `own()` |
| `weapons/BossCounters.weapon(source)` | the weapon of any hit: the main hand's of a melee hit, the arrow's own of a shot, else empty; empty for a punch with a bow too |
| `evolution/Resonance` | `byArrow(arrow, hits)`: what `hits` kill is the arrow's kill; `keeping(later)`: the same for what comes ticks later |
| `mixin/CrossbowChargeMixin` | how long a crossbow loads, for the item, the hand and the model alike (`RangedValues.chargeDuration`) |
| `mixin/CrossbowShotMixin` | a bolt of ours came from a crossbow (`Shot.fromCrossbow`), so vanilla's advancements for kills with one count it |
| `client/RangedLook`, `WeaponGlow` | the draw and load states of the models, the zoom, the hands; the render type of what glows |
| `client/GlowLayer` | what glows on armour, bosses and minions, in place of GeckoLib's `AutoGlowingGeoLayer`: under a shader pack as strong as the weapons (`WeaponGlow.ADDED`). A new renderer with a glowmask uses it |

Rules:
- **Never read the main hand in a hit.** The player may hold something else when the arrow lands. Ask `BossCounters.weapon(source)` for the weapon and `Build.of(p, source)` for the build.
- **An arrow's weapon is `Shot.weapon(arrow)`**, never `getWeaponItem()`: older Minecraft versions have no such method, and a port changes that one place.
- **What counts for a shot is asked of the shot,** not of this tick's swing: `hit.main()`, `hit.charged()` (a full draw). It is never `crit`.
- **A push goes through `SafePush` and respects the nail:** `CrossbowPerks.nailedNow(target)` before a push that a perk or a power gives with a hit. A boss and a realm seal are never pushed.
- **What an arrow sets off feeds its weapon.** The dispatch runs every part inside `Resonance.byArrow`, so a part calls it itself nowhere. What a part does later (`Scheduler.later`) is wrapped in `Resonance.keeping`.
- **Extra arrows** are made by `CelestialBowItem.volley`'s way: weapon, stack and `Shot` set together, `extra` before the Ender Arrow is asked. They deal damage and set off nothing.
- **A speed factor never changes the damage.** Change the speed through `Hooks.arrowSpeed`; vanilla's formula is turned round for whatever speed the arrow has at the impact.
- **A number in a text comes from the code** (`PerkValues`, `RangedValues`, `ShotDamage.plain`), never from the text.
- **A bow perk that changes how its shooter falls** follows §3.18's rule: any push or hit ends it. Air Step's own `hurtMarked` is no push.
- **Damage bonuses of the mod** on the player's attack damage and speed count for a shot by themselves: give the modifier an id of the mod's namespace.

Traps (each was found the hard way):
- A bolt that pierced a creature and then sticks in the wall behind it gets no impact event for the wall. `ShotDamage.afterHit` ends the shot of an arrow that did not move in its tick.
- An Enderman's dodge, a dragon's part and a target in its hurt cooldown are impacts without a hit. `struck` counts only once `landed` says so.
- A target in its hurt cooldown gets no knockback event. A mark left for "the knockback of this hit" must name its hit (`BossKnockback.taking`), or the next hit takes it.
- `struck` is written at LOWEST of `ProjectileImpactEvent`: read it in the damage events, not in an impact listener. A part that acts on a block hit listens before LOWEST.
- The client's copy of an arrow equals the server's (`Entity.equals` compares ids): a map keyed by arrows checks the side first.
- Volley's two arrows meet a single target in the hurt cooldown of the shot's own: they deal nothing to it.
- The falling star lands 10 ticks after its hit, as a hit of its own, on whoever stands there then.
- A player who comes near later is told of a fast arrow by vanilla's cut packets again: `ArrowMotion.tracked` answers every new watcher.
- In a bench or a test with a boss, the gear score remembers the best weapon the player held: put the weapons that are compared on the hotbar together.
- Two listeners at one priority have no order (rule 26). The knockback's: Tide's push of the set at HIGHEST, the parts at HIGH, `BossKnockback` at LOWEST.

Testing it:
- `ShotTestKit`: `archer`, `dummy` (a husk with 1000 health and no give), `shoot` (a real shot through the item), `aim`, `hit` and `damage` (the real impact on a target), `withPvp`, `forget`, `done`. `BuildTestKit` for stages, perks and sockets, `MovingClient` for whatever an archer does in the air.
- Shoot through the item at least once for every rule; never call `hurt` with a source made by hand.
- A crossbow aims by the head, and a new player's head is up to 6 degrees off: `archer` turns it.
- The bench: `RangedBenchTests` (`./gradlew runGameTestServer -Pbench -PtestOnly='^bench_ranged_'`).
- The client has no GameTest. Whoever touches a look runs the `d1_*` showcase frames (`CA_RANGED_SET=<set>` picks the set), and once with a shader pack.

How a weapon's look is made (all 25: D1's bows and crossbows, D2's swords, battleaxes and multitools):
- **One route for all.** `tools/art/weapons3d/<set>.py` draws a set's bow and crossbow, `<set>_melee.py` its sword, battleaxe and multitool. Each gives `STAGES`, `SHADERS` (material to colours and what glows) and `KINDS` (for each kind `states`, `make(stage, state, icon)`, `display(stage)`, `up`, `icons`, `yaw`, `fill`, `line` for the icon's outline). A melee weapon has the state `idle` alone. `elkit.py` has the parts: `box`, `mid`, `limb`, `line`, `spike`, `decal`, `mirror`, `twin`, `point`.
- Then `python tools/art/weapons3d/build.py <set>` and `./gradlew runData`. The geometry, the texture, the icons (32 by 32, drawn from the model; no sprite is painted by hand any more), the overrides and the tests follow from the files. `runData` stops, and `WeaponLookTests` fails, for a weapon that is not whole. A new set's name goes into `SETS` in `build.py`.
- The budget: 125 elements and 650 faces a state, 140 and 720 at stage V, body and glow together. The build tool refuses more.
- Faces of neighbouring parts stand 0.05 or more apart, or they flicker. What only glows needs something solid inside, since the body alone has to be a whole weapon.
- Only the Titan's parts take the element's tint, on every weapon but the multitool, which has none. A crystal of another set gets `tint=None`.
- New parts go at the end of the list: the noise follows a part's place, and an accepted stage would change its grain.
- Where a description disagrees with the set's existing weapons and armour, those win.
- The geometry files keep LF (`.gitattributes`), so a rebuild compares byte by byte.
- Save pictures with `elkit.write_png`: a palette where that is smaller and reads back the same. The geometry has no `name`: the game drops it, and only Blockbench shows it.

What the melee weapons taught:
- **In the hand** `elkit.held(quads, display, t=...)` draws the first person at any moment of vanilla's swing, `HANDHELD` is vanilla's own pose beside it. At rest nothing comes nearer to the crosshair than vanilla's netherite tool, and in a swing the crosshair is hidden for at most about five points of it longer.
- **The broad side that faces the player at rest is shaded to 0.39.** A gold that is right on a rim is a flat brown there: it wants a line in a light, saturated gold, one dark step beside it and the rest darker (`honed` in `imperial_melee.py`). Pale yellow turns to khaki.
- **A curve or a bend is made of straight pieces.** Each ends at the joint: one that runs past it shows its end face as a line or a dark corner on the lit edge. Look for such lines close up, at every joint. `flush=True` in a weapon's `KINDS` leaves out end faces that lie inside their neighbour (`Sheet.flush`); look at the weapon from all sides afterwards. It is off where it gains nothing or would let one look through: the Titan and Void battleaxes, the Void and Ascendant multitools, the bows and crossbows. The rule spares the ends of a wide bend, which only touch there; the Void battleaxe drops four of them itself (`drop`).
- **A narrow side that does not cut** is lit while the broad sides are at 0.39, so a step of a tenth of a unit shines as a thread: paint it as dark as the broad side looks (`inlaid` in `whet` and `honed`, `night` in `stellar_melee.py`).
- `point` is right for 0, 90, 180 and 270 degrees only. For a slanting point see `barb` in `imperial_melee.py`.
- **Icons:** what must be seen at 1x has to change the outline. More light inside the shape did not tell III from IV, a pair of spurs did. A star needs thin rays, or eight points become a disc.
- **To compare the sets,** the showcase lays them side by side: `d2_sets_*` (`client/MeleeGallery`: all 25 at V, the fifteen at every stage, in frames from both sides, on armour stands, in mobs' and other players' hands, by day and by night). `d2_row_*` alone shows an empty wall, since `d2_family` puts up its frames: run both.
- **The gallery's frames** (`ca_d2_*`) are the other steps of `MeleeGallery`, made like D1's in `RangedGallery`, whose places, light and camera it uses. Two are named otherwise than their step: `icons` is `d2_inventory` (`d2_icons` is taken), `bsl_worn_void` is `d2_worn_void_day`. A step that changes the time of day waits 30 ticks: the client hears of it every 20.

---

## 4. Hard rules

Each with its reason. Breaking one is a review failure. "Rule 4.n" elsewhere in this guide means rule n here.

1. **In boss and minion code, schedule only through `later()`, `laterUnlessDead()` or `laterUnlessRemoved()`, never a
   raw `Scheduler.later`.** A raw one escapes the attack run: an aborted attack, a stagger, a scene or the boss's death
   cannot cancel it, so a cut attack still hits where its warning vanished. Every boss still has some (section 10); each
   lane converts its own. The Frost Titan has none since 12b. Code that is no boss or minion (the altars, the throne,
   the star portal, the player ability classes, `Fx`) uses `Scheduler.later` legitimately: leave it alone.
2. **Every per-entity loop of an attack uses `enemiesIn(...)`** (or `isEnemy` for one target). It leaves out the boss's
   allies (its minions), other bosses, spectators and creative players; a raw `getEntitiesOfClass` pushes, freezes or
   debuffs your own minions and creative players.
3. **No fire and no lava; fluid sources only into air; nothing under gravity blocks.** Fire and lava spread outside the
   record and can burn bases (`set` refuses them; use a zone, a `Hazard`, or the Stars lane's `sun_fire`). Flowing water
   is not recorded and only dries up when its source goes; water meeting lava makes cobblestone or obsidian outside the
   record (`set` refuses water and ice next to lava). Sand or gravel would fall out of the record (`set` refuses to
   take away their support).
4. **Always handle `set()` returning false** with a warning zone plus damage (a `Hazard`). `mobGriefing=false`, claim
   mods and `fights.arenaChanges=false` refuse every edit, so the fallback is a real way the fight plays and must look
   good too.
5. **No tool-convertible or enderman-holdable placed states, and no ores.** A hoe, shovel or axe turns dirt, grass, logs
   or copper into another block: the restore then sees a player's block and keeps it (a farm). An enderman carries a
   holdable block out of the record (a copy). Ore XP is not suppressed by the boss-block loot modifier. Prefer packed
   ice, blue ice, end stone, purpur, basalt, smooth stone, prismarine or the mod's own blocks. (Not enforced by `set`:
   your review is the check.) Boss-placed blocks drop nothing (`ArenaLoot`).
6. **`onPhaseChange` deals no damage and no knockback.** The scene's shockwave is the only push, and the boss is
   untouchable during it (spec §1.6). Make it visual and arena-only; anything that spawns there must not hide the boss
   during the title card (the Frost pilot's old ice spikes did).
7. **Hits go in `onImpact`, not in `onTick` at `i == N`.** `onImpact` follows the windows; a hard-coded tick drifts
   when the windows change and skips for chained links that start at the impact.
8. **Zones are placed with `ground()` / `floor()` (under a creature: `groundUnder()`, phase 3); each boss chooses its own no-ground fallback.** `ground` puts a zone on
   snow layers and carpets (and counts candles, pots, heads and dripstone tips as ground: mind the Abyss caves). Without
   ground it keeps the old answer (13 blocks below); code that must tell "no ground" apart calls
   `ZoneGround.groundY(...)` (NaN) and decides: skip the zone, use the boss's height, or the void behaviour in your
   spec entry.
9. **Every `antiAir()` attack calls `BossAi.groundTarget(this, t)` on its hit, and a `gapCloser()` needs the range it
   closes.** The flying rule asks for the anti-air move; without `groundTarget` the target stays airborne and the rule
   fires again. Its `when` must accept what the rule waits for (`isFallFlying`, `abilities.flying`, or
   `ai().airTicks() >= BossAi.HIGH_TICKS`), or the rule asks, `canStart` fails and the boss waits for ever. The range
   includes height (0-40 for the volley). The ranged rule starts the gap closer for an archer more than 12 blocks away,
   so its range must reach that far.
10. **Head x/y keys only in head-free clips.** GeckoLib's head look sets the head's X and Y rotation every frame, after
    the clips, in every clip that plays while the head looks (loops, attacks, `phase`). Only `intro`, `phase2`,
    `phase3`, `death`, `stagger` and a minion's `spawn` own the head (`animkit.clip.Clip.HEAD_FREE`; the bake refuses
    head x/y keys elsewhere). Animate the neck instead.
11. **Bosses whose legs hang under `body` keep `flinchBones()` on the torso** (Sentinel Construct, Ender Colossus, Void
    Sovereign, Sun Herald: `List.of("torso", "head")`, already set). The flinch tilts the named bones; tilting `body`
    would swing the planted feet. If your new model renames the torso, follow it.
12. **Decide per boss whether its element effects hit its own minions.** The default is no: `enemiesIn` excludes them.
    Write the decision in your notes.
13. **`animTransition()` 5, and what it does to `clipLag()`.** "main" blends 5 ticks between base clips, for every boss.
    A part that spins freely (the Storm's vortex rings, the Seraph's halo and inner ring, the Herald's flame disc and
    rays, the Void's halo and chest star) is never keyed by a clip, since every blend (and the attack controller's
    blend-in) would turn it back the long way: it spins in the renderer (`spinningBones()`, `spinSpeed()`, phase 3
    round C; before it these bosses had blend 0 and one base pose for every stage). A scene clip shows `clipLag()` =
    `animTransition() + 1` = 6 ticks behind the scene. Never hard-code a lag: time effects with `sceneTickOf`, and the
    art scripts read the lead from the timings file. Keep a spinning bone untilted (tilt a mount bone it hangs from:
    the Seraph's and the Herald's `halo_mount`, the Void's `crown`).
14. **Telegraphs keep their `Telegraph` and hit with it** (`enemiesIn(t)` or `t.contains`), so what is shown is what
    hits. Never `hitArea(position(), r, ...)` for a telegraphed hit: it measures distance plus width, not the zone.
15. **Lingering hazards use steady zones** (`Hazard`, or `telegraph(t.steady(), color, ticks)` with `laterUnlessDead`
    pulses); the attack's own lasting area uses `telegraphChannel`. A steady zone outlives a cut attack (right for a
    hazard left behind), a channel never does.
16. **Attack state shared by `onStart`, `onTick` and `onImpact` lives in fields set in `onStart`; anything a delayed
    callback needs is copied into a local first; per-run sets ("hit once") are locals made in `onImpact`.** A later run
    of the attack must not change what an earlier `later()` sees.
17. **Restore in `remove()`, never on chunk unload.** A chunk unload goes through `setRemoved(UNLOADED_TO_CHUNK)` and
    must keep the edits for when the boss comes back. Before that it ends the boss's tracking (`onRemovedFromLevel` and
    `EntityLeaveLevelEvent` with no removal reason yet; section 6, "Simulating a reload"). A boss's own extra cleanup goes in its `remove()` override (Frost:
    the intro shell, `FrostTitan.java:940`).
18. **New attacks keep a stand-in `.animation(...)` until their own clip exists**, and the boss keeps
    `fullAnimationSet()` false until every clip is there.
19. **Always call super** in overrides of `tick`, `remove`, `die`, `addAdditionalSaveData`, `readAdditionalSaveData` and
    `registerControllers` (in bosses and minions). `CelestialBoss.tick()` sends the arena's `lastSeen` heartbeat
    (`CelestialBoss.java:990`; without it the safety sweep restores a living boss's arena after 30 minutes);
    `remove()` restores the arena and discards the minions (`:2117`); `die()` starts the DEATH scene, records the kills
    and kills the minions (`:2168`); the NBT methods save and load the scene, its length and start, the phase, the home
    and the pending loot (`:2348`, `:2376`); `registerControllers` builds both animation controllers (`:2537`). Add your
    own work before or after the super call, never instead of it (Frost: `FrostTitan.remove`, `:940`).
20. **Mark channelled area moves `.persists()`; targeted moves don't.** A lost target ends an attack at once by
    default, so in a group fight the first player to die would end a zone move for everyone: its zones vanish and its
    delayed hits are dropped (a storm, a whirlpool or tsunami, a blizzard, absolute_zero, a gravity well, a choir
    burst). A targeted move (a beam that follows its target, a grab, a lunge) must end with its target, so it keeps the
    default. A persisting attack's `onTick` and `onImpact` must handle `t == null`: hit through its zones, and read the
    target only from what `onStart` captured (section 3.1, "A lost target").
21. **A boss works with the Ascension tiers (§3.13).** Its attacks are gated by stage (earlier moves) and its heals and
    shields are `cooldownNeverShortened()` (they keep their stage, and their pace in rage), its add caps go through
    `scaledCap`, its lingering durations through `hazardTicks`, a cooldown it sets itself comes from `cooldownAfter` (a
    pace site in `CelestialBoss` uses `threatPace()`), a helper that is no `BossMinion` is known to `OneShotCap`, and its
    summoning block implements `AscensionAltar.SummoningBlock` with a `Holder` and pays through `payFor`. Otherwise a
    tier silently skips the boss: its fight at tier IV has no more adds, its hazard no longer lasts, one of its hits
    escapes the one-shot cap, or tier III brings a heal forward.
22. **A boss works in the Trial (§3.14).** Its `BossReference` row puts it in the Great Rush (and `Rush`'s set in its
    region's rush, if it has one), so its fight must work in the colosseum: an arena test in
    `TrialArenaMechanicsTests` (`b2b_arena_<boss>`) forces its edit attacks there and checks they happen and restore;
    its `BossDrops` entry has coin loot (a rush's coins are its bosses' mean coin loot); any drop or record it makes at
    its death itself checks `inRush()`, and so does every helper of it that could drop anything (a minor boss it calls
    gets its `rushRun`, as the Colossus's guards; an add with loot checks its boss's rush, as the Void Wraiths); a block
    its fight expects players to break is an arena edit, which the Trial's no-building rule lets them break; its
    summoning site, if it pays before a delayed spawn, records the stake (`PendingItems.ritualPaid`, `ritualDone` once
    `addFreshEntity` succeeds). Otherwise the Great Rush stalls on a mechanic the colosseum lacks or pays too few coins,
    a rush boss or its helpers pay loot on top of the rush's, its counterplay is refused, or a stop eats a summon's
    payment.
23. **No boss places a block that a tool or wax can change in place** (oxidizing copper, logs and wood, dirt and grass,
    anything a honeycomb waxes). The framework refuses a player's tool change or wax on a boss's edit
    (`TrialEvents.editGuarded`), but a dispenser's honeycomb or a block that weathers on its own escapes every guard, and
    the restore then keeps the changed block as the player's. Air, stone, the mod's own blocks and the blocks of rule 5
    are safe.
24. **A stage IV or V armour part never moves a stage I–III texel** (C1). Its bones are named `stage4_`/`stage5_`, come
    after every other bone (`armorlib.check_stage_bones`), and the script packs with `Model.pack_banded`; the proof is
    `tools/art/armor/stage_proof.py` against the set's pre-art base, with the hash proof for every other file. A naive
    `pack()` over the new cubes moves almost every UV of the set.
25. **A set's stage IV/V ability checks the worn set**, not only the set stage. `AscendantAbilities` holds its own Titan,
    Imperial, Stellar and Void instances, and `ArmorStages.setStage` is the Ascendant set's stage there: a lower set's
    new ability gated by the stage alone reaches every Ascendant wearer.
26. **Two listeners of the mod on one event at one priority must not depend on each other's order** (C2). The jar registers
    the `@EventBusSubscriber` classes in another order than the dev folder, so the GameTests see only one of the two. Give
    them different priorities, or make them one listener (`WeaponAbilities.broke`: what a multitool's break mines is
    decided once, before the first extra block goes).
27. **A perk or socket power has no listener of its own** (C2). It implements `Hooks` in its kind's class, and the one
    dispatch (`BuildEvents`) calls it with the build it reads from the items for that event (`Build.of`, nothing kept from
    the last tick). Mock players and the bench's attackers never tick, and a part with a listener of its own would need
    its own copy of the slot rules, the count of 3 and the FakePlayer check. Exempt: a client's key and look
    (`HuntersSight`, `DoubleJumpClient`), and an effect's own end (`BleedingEffect`).
28. **Every extra hit of a perk or power goes through `SideHits.hit`** (C2). Its damage type passes the hurt cooldown and
    moves nobody, and the target's `invulnerableTime` and `lastHurt` come back after it. A raw `hurt` inside a target's
    cooldown deals only what it has over the last hit, or starts the cooldown anew and swallows the player's next swing.
    A side hit on the struck target, or a push of it, waits for the next tick: inside that target's
    `LivingDamageEvent.Post` a kill posts its death twice, and vanilla's knockback, which follows, halves a push.
29. **A build's bonus against a boss or a player is a `Hooks.percent` or `pierce` share, its healing a `lifesteal` share**
    (C2). `Build.bossFactor` holds the sum at +30 %, `Build.lifestealHeal` the healing at 5 % of the damage, against
    whatever `Build.capsNumbers` names: a boss, a realm seal, a player. On a
    `CelestialBoss` the factor is applied in `CelestialBoss.finalDamage`, after the armour, so a hit takes at most 1.3
    times the health, and never more than 8 % of the boss's maximum with it. Any other target gets it at HIGH
    (`BuildEvents.attackerBonus`). A multiplier of a part's own escapes these caps (spec §3.3).
30. **A new mixin needs a coordinator decision** (C2). There are five: Hunter's Sight, Sure Footing's friction and
    cobwebs, and D1's two for the crossbows, how long one loads (`CrossbowChargeMixin`) and whether an arrow came from one
    (`CrossbowShotMixin`). Each calls exactly one public static method, which the tests call directly. The config is
    `required: true`: a wrong injection point stops the game at its start, and no GameTest starts a client. So whoever
    touches a mixin, and every port, starts a real client once and searches its log for `Mixin apply failed` and
    `InvalidInjectionException`. This branch needs no refmap, as NeoForge 21.1 runs on Mojang's names; what each other
    target needs is in BALANCE, "C2: Builds", *Notes for D and E*.
31. **A payload's server side checks everything again, and a new payload raises `Net`'s protocol** (`"10"` since D1's
    `arrow_motion`). The client asks and decides nothing. A test player has no channel for the mod's payloads, so a test calls the
    server method.
32. **A boss pushes with `SafePush.of`; a pull whose landing must be safe goes through `SafePush.pull`, a knockback
    event through `SafePush.knockback`** (C2). Only `of` cuts the push by the victim's build (`Build.pushFactor`:
    Bulwark, Firm Stance, Roots). A knockback event is cut once, by the parts' `Hooks.knockback`. A pull cut by a build
    would no longer be the pull that was tuned against a sprinting player. A throw aimed at ground that was checked
    multiplies its reach by `Build.pushFactor` before the check and goes through `pull` (`EnderColossus.throwVictim`). A
    push set without a landing check, on a flier, takes `SafePush.factored`.
33. **A build's modifier has one of two ids** (C2): an item's `Build.modifierId` (`stage_build_<name>`, through
    `ItemAttributeModifierEvent`), the player's `Build.playerModifierId` (`stage_build_player_<name>`, set and removed by
    `Build.syncPlayer` alone, on `Build.PLAYER_ATTRIBUTES` only). The gear score skips both by their `stage_` prefix and
    reads every item at stage I without perks and sockets (`Stages.asFirstStage`), so a build never makes a boss tougher.
34. **No C2 name goes into `BossBench`, `BenchGear`, `BenchTests` or `BossReference`.** They also compile in 1.1.0, whose
    copy of the bench swaps only `BenchCompat`: the reference build lives there (`buildPreset`, `buildGear`).

---

## 5. Animation checklist

How a clip is made is in FROST-PILOT-NOTES ("How a clip is authored", "Bedrock and GeckoLib pitfalls", "Timing tricks",
"Animation framework (Task 12a)"). Per boss:

- [ ] **Model script and anim script.** Write `<boss>_anims.py` next to the model script, on `animkit`, following the
      structure of `titans/frost_titan_anims.py`: `TIMINGS`, `CHECK`, `POSE`, `SHEETS`, `legs()` with the stage pose,
      `solve(..., strict=)` for contacts the gameplay depends on, `finish(c)` last in every clip. Titans use `titanlib`;
      bosses use `bosslib` (both re-export `animkit.clip`). The model script keeps the model and shaders byte-identical
      and imports `clips()` from the anim script.
- [ ] **Attack clips through `animkit.attacks`, never a copy of your own.** The timing contract of an attack clip (the
      windows asserted against Java's, the lead, the stage pose) lives there:
      `ATTACKS = attacks.Attacks(TIMINGS, stage_base=my_stage_base)`, then `ATTACKS.clip("slam", 18, 4, 16)`,
      `ATTACKS.clip("blizzard", 16, 60, 20, ends=(12, 75))` for a stage-2/3-only attack, `ATTACKS.beat(clip, name,
      ticks)`, and `ATTACKS.retimes` for the sheets (the module docstring has the API; Frost: `frost_titan_anims.py:103`).
      Your model supplies only `stage_base(c)` (its stage pose on the bones it owns, weighted by `c.stage_w`) and leg IK
      that reads `c.stage`/`c.stage_w`. **It is checked twice.** Both families' `export_anims` refuse a converted boss's
      `attack.*` clip without exactly that Retime (`animkit.attacks.check`), and write a lead marker into every retimed
      attack animation (`"celestialascent:lead": [lead, anchor]`; GeckoLib reads only `animation_length`, `loop` and
      `bones` of an animation, by name, so it ignores the key). validate.py's contract check (`animkit.contract`) then
      requires every attack clip of a converted boss to carry the timings' marker, so a file exported while the boss was
      still unconverted, or written by hand, fails too. Exempt, and nothing else: `attack.grounding_pulse`, and
      `attack.<id>_chain` only when `<id>` is an attack in the timings with `chainSkipsWindup`. Any other `attack.*` clip
      that is no attack in the timings fails (a typo, a stale timings file). Tests:
      `python -m unittest animkit.test_attacks` from `tools/art`.
- [ ] **The clip list:** `idle`, `idle_p2`, `idle_p3`, `walk`/`fly` and `_p2`, `_p3` (loops, starting on their base
      pose, a whole number of periods per term; one accepted exception, the Sun Herald's walk: §10), `intro`, `phase2`,
      `phase3`, `death`, `stagger`, `attack.<id>` for every attack. Keep `phase` (the AI's grounding pulse falls back to
      it).
- [ ] **Lengths come from the timings file**, never typed in: `ATTACKS.clip("slam", 18, 4, 16)` asserts the windows and
      makes the clip exactly as long as the attack; scene clips as long as their scenes (intro 120, phase 70, death 140,
      stagger 50); `ATTACKS.beat(clip, name, ticks)` for beats inside an attack (and `TIMINGS.beat` for a scene clip's).
- [ ] **Authored in server ticks, baked earlier by the lead.** `ATTACKS.clip` sets the Retime
      (`animkit.attacks.retime_for`): keys from `OPENING` (8) ticks before the impact on move `lead.attack` (4) earlier;
      the impact pose lands on the server's impact tick on screen.
- [ ] **Stage poses for stage-only attacks.** An attack that runs only from stage 2 or 3 starts and ends on that stage's
      base pose (`ATTACKS.clip(..., ends=(t_in, t_out))`, through your `stage_base`); validate checks each attack against
      the lowest stage it runs in.
- [ ] **`_chain` clips only for `chainSkipsWindup()` links.** They start on the impact, so they are built without a
      Retime (there is nothing before the impact to squeeze: `Retime` asserts `anchor > lead`), and both checks exempt
      them, but only for an attack with `chainSkipsWindup`. Their first frames show `lead` ticks late: hold the impact
      pose from frame 0 for a few ticks.
      No `_chain` clip without the flag (and none needed with it off).
- [ ] **Exports.** Override `exportTimings` for every point and beat clip and gameplay share (Frost:
      `FrostTitan.java:1022`), set `fullAnimationSet()`, run `-PwriteTimings`, then re-run your anim script and
      validate (an animation file exported before the boss counted as converted was never lead-checked).
- [ ] **Death and intro effects timed through `sceneTickOf`, in both scene modes.** Work the beats out once, as the
      death begins (`FrostTitan.DeathBeats`, used by `deathFx`); the plain 80-tick death plays the 140-tick clip at 1.75,
      a plain 30-tick stage change the 70-tick clip at 2, the veterans' intro cuts the intro at 40 (author it so the boss
      has risen by then), INTRO always plays at 1. Effects small and outside the body, nothing big on it while it breaks.
- [ ] **Sheets** (the 11b `clip_sheet.py` is `animkit/sheet.py` since 12a): `python <boss>_anims.py [clip ...]` writes
      the animation file and the key-frame sheets to `preview/clips/`; **look at every sheet**. Close views:
      `python tools/art/animkit/sheet.py <boss> <clip> "<ticks>"`.
- [ ] **Clipping and feet** (the 11b `anim_check.py` is `animkit/check.py`):
      `python tools/art/animkit/check.py <boss> [clip ...] --stage N` (bone groups from `CHECK`). Both families load in
      one process (`animkit.family.activate`, 12b).
- [ ] **Euler.** Key solved rotations through `euler.track` (`Legs.apply(..., continuous=True)` for the legs, the bosses'
      walkers with `shared_cache=True`), `euler.keys` / `euler.free` for a solved key between fixed ones, `euler.settle`
      last in every clip, `euler.sample_finer` for a held prop's chain. Both libs' `export_anims` run `euler.check`
      before the file is written, over the geo's rests, sparing only the model's `SPINS`: `(animation, bone)` pairs, or
      `()` where nothing spins (titans: the model script; bosses: `<boss>_anims.py`, a minion its model script). A bare
      name, a pair without its comma, a bone or clip that does not exist fails.
- [ ] **Walkers.** Export the walk (`exportWalk(x)` in `exportTimings`), stride each stage's walk with
      `rig.stride(walk_speed, stage_size, duty, period)` for a cycle the legs can reach, roll the feet on their soles
      (`Legs.pivoted(feet)`: a toe pivots off, a heel lands) and hold them in the bake (`Legs.apply(..., planted=
      rk.PLANTED_DRIFT)`; `BodyLegs` too). validate.py fails a walk whose worst contact slides over 3 %
      (`check.foot_slide`: every sole corner on the ground over the whole contact). Add the in-game speed test
      (`TitanAnimTests.walks`). Fliers have no walk.
- [ ] **Contacts.** A hand on a mark the gameplay depends on: `rig.solve(..., strict=)`; one set on the ground:
      `ground=` with its corners; write the arm's position keys first, allow for a later shrug with `follow=`, then
      `rig.check_contacts` once the clip has every channel.
- [ ] **`validate.py`** of your family, 0 errors. Both families decide "converted" the same way: the timings file's
      `fullAnimationSet` (flip `fullAnimationSet()` in Java, run `-PwriteTimings`, and validate applies the 2.0 rules; a
      converted titan's spec gives only its six loops' lengths in `common`). Then the family's full build
      (`titans/build_all.py`; bosses: the boss script, then `gen_stages.py` after any model change).
- [ ] **The minion's five clips** (`idle`, `walk`/`fly`, `attack`, `spawn`, `death`) and its validate entry.
- [ ] **In game:** the showcase (section 7).

---

## 6. Test checklist

Model your `<Boss>Tests` on `test/FrostTitanTests.java`. Per boss:

- [ ] **Every attack runs to its end** via `forceAttack` (one test each: the boss is alive at the end, a survival player
      in the zone is hurt, and through the whole RECOVERY position, `currentAttack()` and `dealingUltimate()` (false)
      do not change).
- [ ] **`everyAttackIsTested`** pins the moveset, the flags and the windows (`FrostTitanTests.java:364`).
- [ ] **The combo** runs its chain in order (`comboRunsItsChain`, `:387`).
- [ ] **Every `.persists()` attack outlives its target**: kill the target mid-attack; the attack runs on, its zone
      stays and still hurts a second survival player standing in it (the pattern:
      `BossLifecycleTests.persistingZoneOutlivesItsTarget`).
- [ ] **The mechanics** of every new move (Frost: grasp hold and throw, let go when cut, victim gone mid-hold, cone gone
      with its target, walls rise and melt, a standing player's column left free, shatter only on titan ice).
- [ ] **The arena is restored after a real AI fight** (`realFightRestoresTheArena`, `:1063`) and per stage change
      (`stageChangesFreezeTheGround`).
- [ ] **The fallback with `arenaChanges=false`**: hazards appear, hurt and slow, no block changes
      (`arenaChangesOffFallsBack`, `:973`). Put the config back as soon as the test no longer needs it, and in
      `@AfterBatch`.
- [ ] **Minion cap and lifecycle**: `MinionTests` covers the framework; add your minion's own behaviour
      (`shardlingSwingsAndSlows`) and add it to the minion checks that list minions.
- [ ] **AI rules with your own moves**: the ranged rule brings your gap closer, a flier meets your anti-air
      (`rangedCheeseBringsTheGrasp`, `flierMeetsTheVolley`); the hiding answer.
- [ ] **`AnimationTests.animationSetsComplete`** passes strictly once `fullAnimationSet()` is true; **`TimingsTests`**
      passes (rewrite the files after timing changes).
- [ ] **No raw push on an enemy**: `grep -n "push(\|setDeltaMovement(" src/main/java/.../<lane>/` finds no velocity set
      or added on an enemy that does not go through `SafePush` (`SafePush.of` on the combined velocity;
      `walkablePull` or `sprintablePull` for a pull, and `SafePush.pull` where its landing must be safe).
- [ ] **The suite 3 times in a row**, all passing.

Rules for writing them:
- **Call `skipIntro()`** on every spawned boss (or load it with `IntroDone`: `FrostTitanTests.titan(h, at, phase)`,
  `:67`, loads a boss straight into a stage without a stage change). `spawnWithNoFreeWill` still runs the AI step.
- **`spawnWithNoFreeWill` clears only the goal selector**: the target selector stays, so a boss spawned that way can
  still take a survival player it sees as its target and attack it (the `strikeTellsWhetherTheHitLanded` flake). A boss
  that must not act gets `setNoAi(true)`.
- **A vanilla mob that must stay where it was put** (a pig to grab) gets `spawnWithNoFreeWill`: with its goals, its
  random stroll moves it in about half the runs (the `frozenGraspThrowsAPig` flake). Its AI stays on, so it still falls
  and flies.
- **Bosses do not path on the GameTest floor** (a one-node path): test the mechanism (a goal's target, a velocity, a
  call), never a position reached by walking.
- **GameTestInfo de-duplicates scheduled Runnables by instance**: one lambda instance registered for two ticks runs
  once. Register a new lambda per tick (`onEachTick` does).
- **Never register tick callbacks from inside a callback** (it changes the schedule while it is read and crashes the
  server); keep entities that change mid-test in a holder.
- **Survival players** (`Bosses2Tests.survivalPlayer`): no physics (read a throw from the velocity), unhurtable for
  their first 60 ticks, difficulty not peaceful. Those 60 ticks are the player's own (`ServerPlayer.tick`, run only
  once its chunk ticks entities): on a freshly loaded spot of the grid they can end well after test tick 60, so a test
  that deals a single hit times it by `p.tickCount`, not by the test's ticks (phase 3 step B: `HazardTests.passesAShield`).
  They never tick otherwise either: `isInWater` and `onGround` stay as they were made. A pull through
  `SafePush.walkablePull` reads both, so a test player on the floor gets `setOnGround(true)`, and one standing in water
  one `doTick()` (it then sees the water).
- **`AiRuleTests.idle` leaves the anti-air free**: a boss with a flier test player in reach answers it by itself (the
  Storm Titan bolted and grounded the flier of a forced sky bolt's test before the test forced it). Put every attack on
  cooldown (`setCooldown` over `moveset()`) when only the forced one may run.
- **Spawn heights:** a boss at helper y 1 is sunk into the floor and cannot move; one that must move stands at y 2 with
  `setNoAi(true)` until the forced attack.
- **An attack object belongs to the boss instance that made it**: after a reload, force the new boss's attack by id.
- **Forcing an attack resets its cooldown** when it ends: re-idle afterwards (`AiRuleTests.idle`, `:105`).
- **Poise staggers on the boss's next AI tick**, not inside `hurt`.
- **Keep what a test watches on its floor**; tests that reach past the 16x16 floor (arena edits, big zones) get their
  own batch.
- **Simulating a reload:** boss NBT saved, `setRemoved(UNLOADED_TO_CHUNK)`, new instance loaded; arena data saved and
  loaded into the level's data storage. **It does not reproduce what `onRemovedFromLevel` and `EntityLeaveLevelEvent`
  see on a real unload** (phase 3, step B review). Vanilla ends the tracking first, as the chunk goes out of reach
  (`PersistentEntitySectionManager.updateChunkStatus` to HIDDEN, `stopTracking`), while `getRemovalReason()` is still
  null; it marks the entity `UNLOADED_TO_CHUNK` only later, as it stores it (`processChunkUnload`), when the section is
  out of reach and that removal ends no tracking: the hooks never see that reason. `setRemoved(UNLOADED_TO_CHUNK)` on a
  tracked entity calls them with it, which the game never does (the Tide Titan's orphaned-tide watch passed its tests so
  and never started in the game). And a chunk that comes back into reach before it unloads tracks the same instance
  again without any `onAddedToLevel`. For anything that hooks the end of a tracking, test with a real unload: a far
  chunk forced, the mob in it, the chunk let go (`setChunkForced(false)`), held with `holdGround` meanwhile
  (`TideTitanTests.tideOrphanedByARealChunkUnload`, `FailedTestCleanupTests.heldGroundKeepsItsReloadedMob`); for the way
  back before an unload, the level's entity manager both ways in one tick (`entityManager.updateChunkStatus`,
  `tideComesBackWithItsTitanBeforeTheUnload`).
- **Clean up**: `CoreTests.cleanUp(h, boss, player)` (discards the boss, removes the mock player, clears the Storm
  Titan's thunderstorm).
- **A failed test cleans up after itself** (`test/FailedTestCleanup`, for every test, nothing to opt into). A test that
  fails or times out never reaches its own `cleanUp`/`done`, and the framework's `fail()` discards nothing. So a
  listener on every test then does it: everything but players in the test's bounds (what `succeed()` discards), this
  mod's entities (bosses, minions, their projectiles) and the test players up to 32 blocks around, the players out of
  the player list, and a clear sky. The ground of tests still running is left alone. Passing tests are not touched:
  keep calling `cleanUp` at the end of yours. Known limit: a test player never moved from the world spawn stays (it is
  far from every test).
- **A test that puts mobs far from its floor and waits holds that ground** (phase 3 step B):
  `FailedTestCleanup.holdGround(h, area)` (an island high over the floor, forced chunks round it, a home 50 blocks off,
  a ruin thousands of blocks away). While the test runs, a mob of this mod that a chunk unload saved there comes back
  from disk (anywhere else it is dropped as a leftover), a failed neighbour's cleanup leaves the area alone, and the
  test's own failure sweeps it. A mob of this mod loaded from disk that did not join fresh this server session (an
  earlier run's leftover) is dropped wherever it loads, in a test's bounds too.
- **Time a boss test by the boss's clock, not the test's** (phase 3): a boss can start ticking many test ticks late (a
  freshly loaded spot of the grid loads its entities in wall-clock time; see PHASE3.md, "The late-ticking boss"). Make
  a `BossClock clock = BossClock.of(h, boss)` right after the boss and schedule with `clock.at(n, r)` instead of
  `h.runAfterDelay(n, r)` (`clock.tick()` for `h.getTick()`): with no lag it is the same tick, with a lag every check
  moves with the boss. Give the timeout room (the converted tests got 60 ticks more). To find tests that need it, run
  the suite with every boss starting late: `JAVA_TOOL_OPTIONS=-Dcelestialascent.test.lateBoss=N ./gradlew
  runGameTestServer` (`CelestialBoss.LATE_START`; N = 5 shows the tests with no slack at all). A reloaded boss counts
  as late again there, which a loaded chunk never does: ignore failures right after a simulated reload.
- **Several failures in neighbouring batches: look at the FIRST failure** (the first in the log). Before the cleanup
  above, one real failure left its boss fighting and its players loaded, and the tests of the next batches broke on that
  every run (`colossus_ambush`, then `colossus_ambush_throw`, `colossus_guards`, `sovereign_unmaking_persist`). The
  cleanup should stop that cascade, but if failures still come in a run, fix the first one and rerun before you read
  the others as flakes.
- **B1:** a test that depends on who stands near a boss (the health per player, the gear scaling, the chat line) gets a
  batch of its own: test players of the same batch count as participants of every boss within 64 blocks. A test that
  measures raw damage or health shares pins `boss.retune(BossTuning.legacy())`. Run a subset with
  `./gradlew runGameTestServer -PtestOnly='<regex on batch:name>'`.
- **The suite in parts:** several servers at once, each with a run folder of its own and its share of the batches through
  `-PtestOnly`, take a quarter of one server's time. Add up the tests each one kept and compare the sum with the suite's
  count, so that no batch is left out, and never let two servers share a world.
- **Loose Void Wraiths need a player nearby** (B1 Task 32): `VoidWraith.removeWhenFarAway` is true, so a wraith with no
  player within 128 blocks despawns at once, and in the full suite the grid can put every other test's player that far
  off. A test with wraiths stands a player of its own by them (`BalanceTests.sovereignWithWraiths`: a survival player).
- **A test that removes players removes only those it created** (B1 Task 32 review), never every player near its boss:
  a neighbouring test's player can stand within reach, and that test still uses it.
- **Mock players get a fresh random UUID** (`Bosses2Tests.survivalPlayer`, `BossBench`: `UUID.randomUUID()`): the test
  world keeps every saved player (§8, Tests).

---

## 7. Showcase checklist

Run: copy `run/devworld` to `run/saves/devworld`, then
`./gradlew runClient -Pshowcase -PshowcaseOnly='(hud_)?boss2_<boss>.*'`. Shots land in `run/screenshots/ca_<step>.png`.
**The folder is not wiped**: older shots stay next to yours, so check the file times (or move your old shots away)
before you judge a shot. Back up the shots you report.

- [ ] **Summons carry `{IntroDone:1b}`** (except the intro shots), with `PersistenceRequired:1b` and a fixed `Rotation`.
- [ ] **Intro shots:** the showcase player has defeated every boss, so the intro would be the 40-tick veterans' one
      without a card. `forgetKill(p, "<boss>")` first, `restoreKills(p)` after (see `Showcase.frostIntroShots`).
- [ ] **Frozen frames take their timing from the boss** (`/tick freeze`, `/tick step`): an attack frozen on its impact
      tick shows the impact pose (the clips lead by the blend); a scene's clip tick at `sceneTickOf(scene, t)`; the
      stagger `clipLag()` after it starts. Never offsets of your own.
- [ ] **A frozen frame shows its boss one tick on** (phase 3, documented rather than changed): vanilla draws a frozen
      entity at partial tick 1 (`DeltaTracker.getGameTimeDeltaPartialTick` answers 1 for an entity the tick manager
      freezes), and GeckoLib's animation time is the entity's `tickCount` plus the partial tick, so a boss frozen on
      server tick N shows its clip at N + 1 (where it would be as the next tick begins); its position is its tick-N one.
      Shot names follow the stepping: `_t20` means frozen on tick 20, showing the pose of 20 + 1, and every tour's frames
      were judged that way ("an attack frozen on its impact tick shows the impact pose" includes it). Not changed: the
      `/tick step` counts are spread over every lane's tour, so it is no one-place fix, and shifting them would move
      every frame already checked. Mind it when you compare a frozen frame with a sheet tick: add one.
- [ ] **Every step is named** (setups too), so the filter runs exactly your steps.
- [ ] **The shots per boss, as for the Frost Titan** (`Showcase.frostShots`):
  - `hud_boss2_<boss>_intro` and `_de` (letterbox and card), `boss2_<boss>_intro_t<k>` (several clip ticks);
  - every attack: the wide shot 2 ticks before the impact (zones), `_impact` (the impact pose from a player's eye
    height), named poses `_pose_t<k>`, and wide frames after the impact `_t<k>` (waves, channels, holds, walls);
  - `_phase2_t<k>`, `_phase3_t<k>`, `_stage2`, `_stage3`;
  - `_stagger`, `_stagger_t<k>`;
  - `_death_1/2/3` and **`_death_1/2/3_plain`** (cinematic scenes off: the faster clip, its shatter before removal);
  - `_blend_start_t<k>`, `_blend_end_t<k>`, `_blend_stagger_t<k>` (where a pop would show);
  - `_idles`, `_idle_p1/2/3`, `_walk_p1/2/3` (or `_fly_`);
  - `_antiair` (ground bosses), `_minion`, and the minion's own shots (`boss2_minion_<minion>`, spawn, swing, death);
  - `_arena_before`, `_arena_phase2`, `_arena_phase3`, `_arena_during`, `_arena_after` (after must match before).
- [ ] **Look at every shot** with the Read tool, and fix what looks wrong (clipping, a pose that reads badly, a zone that
      does not match its hit, effects covering the body, a title card covered).

---

## 8. Gotchas found in phase 1

**Framework and timing**
- `telegraph(t)` only works in WINDUP, at least 2 ticks before the impact; after that use `telegraph(t, color, ticks)`.
- `onStart` runs one tick before `onTick(0)`: schedule from `onStart` with `later(1 + impactTick - n, ...)` to land on
  the impact (avalanche).
- A stagger, a scene and the death end the running attack through `endAttack`, the only cleanup path; zones whose hit
  is still to come go, landed hits and steady hazards stay.
- `onEnd` sees a null target when the target was lost, and so do `onTick` and `onImpact` of a `.persists()` attack
  once its target is lost; damage in `onEnd` is ordinary damage, never ultimate.
- An ending attack's `onEnd` cannot start another attack (chain them in a combo).
- A stage change's shockwave sets players' velocity: do not mistake it for your attack's push in tests.
- The stage-change shockwave never pushes players into the void; your own pushes must do the same (trap 10 / void):
  pass them through `SafePush.of(e, push)`, which shortens a push that would land without ground under it. It cuts the
  push by the victim's build first (rule 32).
- `SafePush` counts what is in the block tag `celestialascent:unsafe_landing` under a landing point as unsafe, like the
  void: lava, fire and soul fire, magma, the Sun Herald's sun fire and lit campfires (phase 3: a tag, so `boss/` names no
  lane's block; a lane adds its own burning block in `BlockTagGen`). A push toward them is shortened the same way
  (`SafePushTests.pushNeverLandsInLavaFireOrMagma`, `unsafeLandingIsABlockTag`).
- `SafePush.of(e, push)` follows a living victim itself (`SafePush.landing(LivingEntity, Vec3)`): its gravity attribute
  and Slow Falling, one in the air (a jump) down to the ground under it, and it needs safe ground under both the far
  landing (air drag from the first tick) and the near one (`nearLanding`: 0.546 on the first tick from the ground);
  flowing water is no ground, only a source is.
- **Knockback is the framework's** (`boss/BossKnockback.java`, `SafePush.knockback`: vanilla's wherever it lands on
  ground). It covers every hit whose attacker is a boss or a `BossMinion`: `strike`, `hitTarget`, `hitArea` and every
  zone through them, a minion's bite and its own knockback, projectiles a boss or minion owns (a reflected arrow loses
  its bow, so no Punch), and explosions whose source is one of them or owned by one (a reflected wind charge or
  fireball). A helper that is no `BossMinion` is covered when it implements `BossKnockback.Ally` and its
  `fightsForBoss()` says so: the Void Sovereign's Void Wraiths do (phase 3 note: the empire lane added it; a wild wraith
  of the Abyss keeps vanilla's knockback). Other vanilla adds (the Tide Titan's drowned) are not: their hits are their
  own. A boss's hazards (`strikeHazard`) knock nobody back at all. Lanes write no knockback listener of their own; an explicit
  knockback on top of a hit goes through `BossKnockback.knockback(victim, s, rx, rz)`, never `victim.knockback(...)`.
  To make something immune, answer `EntityInvulnerabilityCheckEvent` (an armour set: `ArmorAbility.invulnerableTo`),
  never cancel `LivingIncomingDamageEvent`: NeoForge 21.1 then leaves the damage on the victim's damage stack.
- **A boss explosion names the boss or its projectile as the explosion's source entity** (`level().explode(this, ...)`),
  never null: `BossKnockback`'s explosion listener can only attribute it through that source, so a null one's knockback
  stays vanilla's raw push, into the void or lava.
- **A push after a hit** (an area's shove, a lift, a throw) is made safe together with the hit's knockback:
  `e.setDeltaMovement(SafePush.of(e, e.getDeltaMovement().add(push))); e.hasImpulse = true; e.hurtMarked = true;`
  (`CelestialBoss.hitArea`, the Frost Titan's slam, spikes and throw). `SafePush.of(e, push)` followed by `e.push(...)`
  is still unsafe: the check never saw the knockback the push lands on top of.
- **Pulls (trap 10): `SafePush.walkablePull(victim, landPush)` is THE way to write a pull.** The server sets a pulled
  player's velocity every tick (`hurtMarked`) from the pull and the drag alone, `u' = (u + p) f`, so a per-tick pull
  settles at `p f / (1 - f)` and the player's own push counts for one tick only. Tune `p` on land, then each tick, for
  each victim, push by `walkablePull(victim, p)`: on most ground it is `p` (up to 0.0733, a stronger one is cut to it);
  on ice, in water, in lava and in the air it is cut so the pull settles at 0.9 of the victim's own push there
  (`ownPush`, `pullFriction`: vanilla's travel; sprint-swimming keeps 0.9); a glider is not pulled, nor a passenger
  (pull its vehicle). Walkable is not safe: one who stands still still drifts to the centre, so a pull's centre must not
  lie over lava or the void. `WalkablePullTests` runs the model. A pull meant to be sprinted out of, not walked out of
  (the Tide Titan's undertow), uses `SafePush.sprintablePull` instead (phase 3 step B): the same with the victim's
  push sprinting (`ownPush(victim, true)`), so on land it keeps up to 0.0953 and off land it settles at 0.9 of a
  sprinter's push there. Where a pull must not end over a gap either, its velocity goes through `SafePush.pull` (the
  giant's and the Void realm's grasps), never `of`, which a build cuts (rule 32).
- `currentAttack()`, `currentWindow()`, `inRecovery()` are server only (null / false on the client).
- **A teleport is a blink only when announced** (phase 3 step B). The client snaps a boss to its next position only
  after a `BLINK_EVENT` (`CelestialBoss.snapsOnLerp`); every other move glides as vanilla's, however far (a boss sends
  its position every 3 ticks, so a dash of 3 blocks a tick arrives in 9-block steps that must still slide).
  `CelestialBoss.teleportTo` announces it (`announceBlink(to)`), so a boss teleport through it needs nothing more; one by
  `setPos` or `moveTo` calls `announceBlink(to)` first (the Leviathan's set-down at home). A dash, a lunge or a fall moves
  by `move()` and never does. A teleport that goes nowhere announces nothing (`blinkMoves`: no move packet would come for
  the flag, which would then snap the next real move within `BLINK_WAIT`). The client's flag logic is
  `CelestialBoss.blinkLerp` (used up by the move it announced, kept on a packet with only a turn, dropped after
  `BLINK_WAIT` ticks). The showcase's `boss2_motion_*` steps log the client's moves (`[MotionCheck]`).
- The home teleport (beyond `HOME_LEASH` 48 blocks) waits for the running attack (at most 60 ticks); a gap closer that
  slides must stay within `HOME_LEASH - 4` of home.
- The unreachable teleport counts only time without an attack.
- Minions die with their boss (`die()` calls `dieWithBoss` after its wasDead guard) and leave on their own once their
  boss is gone: a minion's "boss alive?" check sees `isAlive()` false during DEATH. Never keep a minion alive past its
  boss.
- Body yaw is never sent to the client: `tickHeadTurn` turns the body toward the head at 40 degrees a tick while acting.
  A gameplay point on the model reads the body yaw (`FrostTitan.modelPoint`).
- Short scenes play the clip faster (plain death 1.75, plain stage change 2); the speed is fixed for the whole scene.
  A player who starts tracking the boss mid-scene gets a speed fitted to the time left (`joinSpeed`, 12b), so their
  restarted clip does not outlast the scene.

**Arena**
- A change to the timed layers in the tick before an expiry used to skip that expiry (the old flake of
  `ArenaTimedTests`, fixed in 12b): the recompute now counts every timed layer.
- Survives a reload by design: arena edit groups (tag, expiry, stacking). Does not survive a reload by design: Fx
  displays (dropped as they load), hazards, channels, every zone. Build mechanics that must outlive a reload on tagged
  edits.
- A `SpreadingRings` refusal decided at the end keeps the columns that did change, with the stand-in on top: each column
  function must leave every column fine on its own.
- Frozen ground is not frost (the Frost Titan's freeze edits are untagged, so shatter does not hit the whole arena):
  tag only what a burst should find.
- `BossArtifacts.zonesAround` follows the run's principal axis (12b): linear, a thick diagonal wall gets its centre
  line.

**Tests**
- Arena edits and big zones reach into the neighbouring tests: give such tests their own batch.
- The GameTest grid starts at a random spot each run, so each test's chunk alignment and start tick change from run to
  run: timing and layout flakes appear about 1 run in 4. Run the suite several times before you trust a new test.
- Entities that leave the floor can land in a chunk that does not tick and freeze there.
- The GameTest world (`run/world`) keeps its data between runs (old arena records far away): never assert global counts
  of the level's data.
- A test that turns a config off puts it back as soon as it no longer needs it, not only in `@AfterBatch`.
- `AiRuleTests` changes when a boss gets its own gap closer or anti-air: `AiRuleTests.idle` leaves anti-air free; the
  ward tests put gap closers on cooldown; `groundingPulseWithoutOwnAntiAir` runs on `test/TestBoss` (phase 3): a minimal
  ground boss without anti-air, registered nowhere (it borrows the Frost Titan's entity type), so the AI rule's choice
  of the pulse is tested again.
- The Storm Titan's stage change starts a thunderstorm that never ends in the GameTest world: `CoreTests.cleanUp`
  clears it.
- Test players count as participants of every boss within 64 blocks, other tests' bosses too (B1): its health per player,
  its gear scaling and its chat line see them.
- **The fight bench is not deterministic across contexts** (B1 Task 33): a fight varies slightly with what ran before it
  in the same server. Entity UUIDs are not the cause (seeding them was tried and reverted). So every target and every
  pin comes from one full `./gradlew runGameTestServer -Pbench -PtestOnly='^bench_'` run, never from a subset (BALANCE.md,
  "After the balance pass", *Repeatability*).
- **The Sentinel Construct sits at the ±20 % edge** (B1 final review): its Standard solo median is 744 against a limit of
  752.4 (1.1.0's 627 × 1.2); its fights with a repair reach 757, and run order alone has moved the median between 731 and
  744. A reordered bench (a new or renamed batch in B2, say) can flip its check without any Sentinel change: if
  `BenchTests.check` fails on the Sentinel, look at its median against that edge first.
- **Standard at 4 players is held to its own solo fight** (the user's decision of 2026-12-04: +20 % health per extra
  player under Standard, +15 % Relaxed, +25 % Finale): `BenchTests.check` wants the 4-player median within ×1.10 to
  ×1.50 of the solo median of the same run (the pair's second test to finish checks it; `[BenchGroup]` log lines give
  every preset's ratio). 1.1.0's 4-player lengths are logged for information only. A server file that still holds the
  old `scalePerPlayer` 0.5 moves to 0.2 once (`ModConfig.migratePerPlayer`, marker `bosses.perPlayerMigrated`).
- **`run/world/playerdata` keeps every saved mock player.** A fixed or repeated profile UUID reloads an earlier run's
  player with its position and inventory (Task 33's seeded profiles crashed the second run on a GeckoLib packet to such
  a player). Give mock players fresh random UUIDs, or delete the saved file first.
- **A test player knows no mod's payloads but GeckoLib's two animation packets** (C2, `test/TestConnections`): it joins
  without the handshake, so NeoForge throws on any other one sent to it ("may not be sent to the client!"), and whether
  it tracks a boss at all depends on which chunks its first batch holds. Ask `hasChannel` before you send one of ours.

**Editing files (B1)**
- Edit with the Edit tool or byte-safe UTF-8 tools (Python reading and writing bytes, inserted text encoded as UTF-8):
  most files in a checkout here are CRLF (`core.autocrlf`: the docs, most Java sources), Git Bash's `sed -i` strips the
  CR, and a Latin-1 write once corrupted two files (Task 29). Keep a file's line endings and strict-decode it as UTF-8
  before committing.

**Art and GeckoLib**
- Overhead arms flip `rz`; a biceps flex needs the upper arm's twist; raised arms need the shrug (`shrug(c)`).
- Stage bones' scale belongs to `StageBones` (the grow-in): animate their parents, or rotate them.
- Euler keys interpolate per angle: look at the in-between ticks on the sheet.
- The animation file is large (IK and tremors bake to many keys): `export_anims` writes it compact. The server reads the
  converted bosses' files at start (`BossClips.warm`, 12b).
- After editing a boss model, rerun `bosses/gen_stages.py` (the stage UV layouts move); stage 1 stays byte-identical.
- The user dislikes pointless particles and white rods or flashes (except the Storm Titan's real lightning): prefer
  poses, model changes and warning zones. Particles were trimmed hard in the pilot (FROST-PILOT-NOTES, "Particles").
- Vanilla draws frozen entities up to a tick back for one frame each time the game freezes (`/tick freeze`, the end of
  every `/tick step`); GeckoLib then polled a blending-in controller's queue twice and lost its animation (the boss held
  its rest pose, an attack clip vanished: the "AI on" idle pose). `HeadLookModel.handleAnimations` makes such a frame a
  re-render, so GeckoLib's time never goes back (bosses and minions). No showcase needs its boss without AI for this.
- Should GeckoLib still leave "main" stopped without an animation, its handler restarts the loop on the next frame
  (`CelestialBoss.registerControllers`; only that state has no current animation while there is one to play).
- GeckoLib animates only what is drawn: an attack triggered while the boss was off screen waited and replayed when it
  was next drawn (1.x sets get no stop at a normal end). The client drops such a trigger as ATTACKING turns false
  (`CelestialBoss.dropUnplayedAttackClip`); a clip playing on screen plays out as before.
- `Showcase.AnimCheck` watches every boss in every frame of a showcase run (your own tour too: add `|anim_check.*` to
  the filter for the summary): GeckoLib's time never goes back, "main" never stays stopped without an animation, no
  attack clip plays without its attack, and some animation turns the boss's bones (else it is in the rest pose,
  whatever the cause). Each problem is an `[AnimCheck] FAIL ...` line; `anim_check_result` logs PASS or the count.
- A boss with AI turns to the camera player (its look goals) and, as an attack starts, its body to its head within a
  tick: a stage idle seen head-on can read as the rest pose (the Tide Titan's crouch did). Judge it by the
  `[AnimCheck]` lines, and freeze shots that compare frames at one angle (the Tide's `tideFaceStand`).

**The finale (B3b)**
- **A giant under the template's ceiling** (Tasks 4 and 5): vanilla GameTest puts a barrier ceiling over a test's
  template (relative y 11 for `CoreTests.FLOOR`) unless the test has `skyAccess = true`. The ascended knight is 9 blocks
  tall and hovers 5 over his target, so a stage-5 test on a template needs `skyAccess = true`, with a javadoc saying why.
  Tests on far-origin thrones (`TrialTestKit.zenithArena`) are outside the template and need nothing.
- **A throne's forced chunks end at C ± 31** (`TrialTestKit.zenithArena` forces exactly the template's chunks, C on a
  chunk's corner): a knight that must keep acting stays within 31 (flat, on each axis) of C, as the chunk beyond only
  loads. A test player put straight outside them never ticks, so its spawn immunity (60 ticks) never runs out and an
  assertion that it takes nothing passes for nothing: let it wait out its immunity on the test floor first, then move it.
- **A line sent to a test player is read a tick later**: a test that checks the action bar on the tick of the line's
  beat finds nothing yet (`FinaleRunTests` reads "The sky is free" a tick after its beat).
- **`Fx.warn` throws on a zone it refuses, in development** (GameTests run there): a line or cone shorter than
  `Telegraph.MIN_LENGTH` (0.1) among them. Lines from two points that can coincide (the beam's foot under him, a blink to
  where he already is) need a guard: `AscendedMoves.beamLine` and `GiantMoves.blinkCut` make such a line a short one along
  the move's direction (Task 28 and its fix, both found by the showcase).
- **The scene's letterbox and card draw in no-HUD shots too** (Task 28): frame the boss above the card, which covers the
  lower third (at GUI scale 4 on 1080p the boss's middle).
- **`-PwriteTimings` rewrites all eleven `tools/art/timings/*.json` with LF**, while their working copies are CRLF:
  afterwards restore every timings file whose content did not change (`git checkout -- <file>`; `git diff --quiet` tells)
  and convert the changed ones back to CRLF.

**Evolution 2.0 (C1)**
- **A per-player stamp outlives its world** unless it is a `PlayerStamps`: game time is each world's own, but a static
  map lives as long as the game, and single player opens many worlds in one. A stamp from a world whose clock was further
  on locked the blink and the dash, and kept a Void wearer invulnerable, until the new world's clock caught up (Task 7's
  review). `PlayerStamps` counts a stamp later than now as none and drops a player's stamps at logout: keep every
  per-player game-time stamp in one.
- **A brain mob's target is its brain's memory** (hoglins, zoglins, piglins, breezes: `Mob.getTargetFromBrain`), which
  `Mob.setTarget` does not reach, and a hoglin's hurt writes its herd's: set and drop targets through
  `AbilityTargets.setTarget`/`dropTarget`. Never a Warden's (its anger picks it). A piglin's fight still keeps only the
  target its own rules pick, so a lured piglin flips between the image and no target each tick.
- **`FOUR_SEALS` comes off before a change of dimension** for a player without the attachment channel
  (`AscendantAbilities.beforeTravel`): NeoForge's initial sync after it sends every synced attachment without asking the
  predicate, and a GameTest player's connection throws on it. A real client keeps its seals.
- **Fixed costs are `#minecraft:bypasses_effects`** (the Zenith fall rescue's and the Void realm's `zenith_fall`, a
  fifth of the max health; starving), and every player defence lets them through: the stage ward, the Void Shroud's
  intangibility, the Void dash's 12 invulnerable ticks (R22) and the Four Seals skip them, as they skip damage that
  bypasses invulnerability. A new defence does the same, or it cuts a cost a mechanic counts on. (The Ascendant set's
  immunity to starving is the one exception: it is never hungry.)
- **An entity a player owns counts its life in game time** (the allied sentinel's and the image's expiry tick, as
  `Afterimage` and `AlliedSentinel` keep it): a count of its own ticks stops while its chunk stops ticking, and the
  entity keeps the rest of its 3 or 20 s for later.

---

## 9. Open for phase 3

**Phase 3 has started: the consolidated TODO list, merged from this section and the three lanes' lists, is in
`docs/bosses2/PHASE3.md`; track open work there.** This section is kept as it stood at the end of phase 1.
Since B1: the poise against the cap and the fight lengths are decided (`POISE_SHARE` 0.09; every Standard fight with a
1.1.0 baseline within ±20 % of it), see PHASE3.md "Balance" and BALANCE.md Tasks 23 and 33.

- **Poise against the cap:** one capped hit (8 %) exceeds the 6 % poise, so a single strong hit staggers every 20 s.
  With strong modded weapons that may make bosses too easy. Consider requiring 2 hits or a higher share; decide in the
  balance pass with sub-project B's presets.
- **`passiveTick` during a stagger:** auras and ambient hazards (Storm strikes, Magma aura) keep running while the boss
  is staggered. Revisit if it plays badly.
- **Fight lengths** within ±20 % of 1.1.0 at the same gear (plan, Phase 3). Since the user's decision of 2026-12-04
  this holds for the solo fights; a Standard 4-player fight lasts ×1.10 to ×1.50 of its solo fight (BALANCE.md, "Group
  health").
- **A `findReady(predicate, target)` helper** (Task 7 idea) does not exist; `canStart(a, target)` over `moveset()` does
  the same. Add one if two lanes write the same loop.
- **`groundingPulseWithoutOwnAntiAir`** needs a test boss once no unconverted ground boss is left (section 8).
- **The bosses family's `validate.py` has no minion contract yet** (`titans/validate.py:44` has): the Empire and Stars
  lanes add theirs (additively, the first one in ports the titans' check). Done in phase 3: one contract for both
  lanes' minions (`docs/bosses2/PHASE3.md`, "The unified minion contract").
- **Merging:** shared-file changes from the three lane reports; the timings files (one per boss, so few conflicts);
  `Showcase` (keep all sides); registries (keep all lines).

---

## 10. Per-boss pointers

| Boss | Spec §2 | Java | Art script | Legs under `body` | `animTransition()` | Raw `Scheduler.later` to convert |
|---|---|---|---|---|---|---|
| Tide Titan (450) | spec `:168` | `titans/TideTitan.java` | `titans/tide_titan.py` | no | 5 | `:51` (trident cleanup), `:80` (tidal_wave) |
| Storm Titan (500) | spec `:178` | `titans/StormTitan.java` | `titans/storm_titan.py` | no | 5 (vortex rings in the renderer) | `:81` (lightning_call), `:191` (passiveTick strikes), `:206` (onPhaseChange ring) |
| Magma Titan (600) | spec `:191` | `titans/MagmaTitan.java` | `titans/magma_titan.py` | no | 5 | `:42` (meteorAt, meteor), `:105` (eruption), `:145` (lava_pool) |
| Sentinel Construct (300) | spec `:204` | `empire/SentinelConstruct.java` | `bosses/sentinel_construct.py` | **yes** (`torso`) | 5 | none |
| Ender Colossus (900) | spec `:214` | `empire/EnderColossus.java` | `bosses/ender_colossus.py` | **yes** (`torso`) | 5 | `:149` (onPhaseChange) |
| Astral Seraph (1,550, flies; 1,200 until B1 Task 33) | spec `:224` | `stars/AstralSeraph.java` | `bosses/astral_seraph.py` | no | 5 (halo, inner ring in the renderer) | `:65` (lance: light_lances, onPhaseChange's harmless lances) |
| Nebula Leviathan (1,400, flies) | spec `:234` | `stars/NebulaLeviathan.java` | `bosses/nebula_leviathan.py` (+ `_mats`, `_view`) | no | 5 | `:121` (star_rain) |
| Sun Herald (1,600) | spec `:244` | `stars/SunHerald.java` | `bosses/sun_herald.py` (+ `_mats`) | **yes** (`torso`) | 5 (flame disc, rays in the renderer; the walk starts sunk under the idle, the accepted exception to §5: below) | `:109` (eclipse) |
| Void Sovereign (3,000) | spec `:254` | `abyss/VoidSovereign.java` | `bosses/void_sovereign.py` (+ `_mats`) | **yes** (`torso`) | 5 (halo, chest star in the renderer) | `:61` (meteor: void_meteors), `:152` (collapse), `:167` (unmaking: also `asUltimate`) |

Spec line numbers are in `docs/superpowers/specs/2026-11-25-bosses-2-design.md`. Which helper replaces a raw use:
`later()` for an attack's own delayed hits; `laterUnlessDead()` for hazard pulses and cleanup (the trident discard, a
`passiveTick` strike, a stage change's effects); `laterUnlessRemoved()` only for a scene clip's own effects once begun.

Per boss, what to watch:

- **Tide Titan.** Moves today: trident_throw, tidal_wave, whirlpool, water_jet, tsunami (ult; borrows
  `attack.tidal_wave` today).
  rising_tide is an arena edit with water: sources only into air, never next to lava, and it dries up only when the
  sources go; the fallback is a damage zone. bubble_prison needs "hitting the bubble pops it early": an entity or a
  tagged edit, not a zone. Minion: Brine Crawler.
- **Storm Titan.** Moves: lightning_call, wind_gust, thunder_clap, storm_dash, tempest (ult; borrows
  `attack.lightning_call` today). Its lightning is the one allowed white flash. `animTransition()` is 5 (its rings spin in
  the renderer): scene effects lag 6 ticks. The lightning rods: vanilla's `lightning_rod` does not weather in 1.21.1 (copper blocks do: axes scrape
  and wax them, so never place those); its `powered` state changing still counts as the boss's block. Players may break
  the rods (not restored; the ground under them is). Re-check the rod in the port pass, where newer versions add
  weathering copper parts. Its stage change starts a thunderstorm (tests clear it). Minion: Storm Wisp (flies: `fly`).
- **Magma Titan.** Moves: meteor, eruption, flame_breath, lava_pool, cataclysm (ult; borrows `attack.eruption`
  today). The spec's "magma cracks" and
  "lava streams": `set` refuses lava and fire outright, so build them from non-spreading blocks (magma block is fine:
  it is not lava) plus zones; obsidian_shell's 15 % shell is a mechanic, not an edit. Minion: Magma Brood.
- **Sentinel Construct.** Four moves today (laser, stomp, charge, overload; overload borrows `attack.laser`), eight
  after. shield_drones
  are minions too (cap 4 counts them). Pylons are purpur and end rods: end rods are fine (no block entity), keep them
  out of `#enderman_holdable`. `flinchBones` stays on the torso.
- **Ender Colossus.** Moves: void_slam, ender_beam, rift_blink (gap closer per spec), shulker_barrage, gravity_well.
  End stone pillars carry healing crystals: end crystals are entities, keep them on the boss (discard in `remove()`),
  and the pillars as a timed, tagged group. inversion uses levitation (allowed: the flying rule ignores height while
  levitated). Its `onPhaseChange` has a raw scheduler today.
- **Void Sovereign.** Seven moves today (void_cleave, void_meteors, black_hole, abyssal_rend, wraith_call, collapse,
  unmaking). Keeps its Void Wraiths (no boss minion: `minionsOnStageChange()` false, `shownMinion()` the wraith).
  abyssal_throne crumbles the floor in rings and restores it ring by ring: timed, tagged layers on `SpreadingRings`;
  mind what stands on the floor (unstick happens on restore). unmaking is `mobile()` and the ultimate: its delayed hits
  through `later()` inside `asUltimate`.
- **Astral Seraph** (flies, `fly` loops). Moves: light_lances, wing_gust, dive (gap closer per spec), radiant_nova,
  crystal_choir (ult; borrows `attack.radiant_nova` today). No anti-air (it chases). Crystal pillars as tagged edits that players break; "while a pillar
  stands" reads `arena().positions(tag)`. Minion: Crystal Warden (floats).
- **Nebula Leviathan** (flies, `fly` loops, `animTransition` 5). Moves: void_bite, nebula_breath, coil, star_rain,
  devour (ult; borrows `attack.nebula_breath` today). burrow_dive is its gap closer; island edges break away only where the island is at
  least 3 blocks thick (a gravity check: nothing under sand). Minion: Starling.
- **Sun Herald.** Moves: solar_flare, sunburst, corona_ring, eclipse, supernova. The Stars lane makes the `sun_fire`
  block (never spreads, hurts standing players, restored as an arena edit) in the 16x pipeline. heliacal_rise lifts the
  boss 8 blocks: it must come back down within the home leash. `flinchBones` stays on the torso.
  **Its walk does not start on its base pose** (the one accepted exception to §5's loop rule): `walk`, `walk_p2` and
  `walk_p3` start at the passing position with the hips `SINK` = 4.2/3.2/2.2 px under the stage's idle
  (`sun_herald_anims.py`, `LT, SINK, BOB`: the lowered stance of the P3-C fix round). Accepted because "main"'s 5-tick
  blend carries the hips down over those ticks, which reads as the Herald settling into its stride; a loop that started
  on the idle's height would rise to it at every passing position and lose the stance. The cost, measured: per-axis
  lerping the legs from the idle's angles to the walk's dips the planted soles into the ground for about 2 ticks (blend
  ticks 2-3), at most 0.98 px in stage 1 (from the idle's first frame; 0.49 at its least), 0.25 in stage 2, 0.09 in
  stage 3, back on the ground once the walk plays. Nothing checks loop starts in code (`animkit.contract` checks only
  attacks' stage poses): it is deliberate, recorded here and in LANE-NOTES-stars, "The Herald's walk starts sunk".

---

## 11. The Frost Titan, commit by commit

The worked example, in the order a lane works:

| Step | Commit | What it shows |
|---|---|---|
| attacks to windows, new moves, arena, texts, tests | `e7cbddb` | `FrostTitan.java`, `FrostTitanTests.java`, `LangGen*`: the whole mechanics pass (Task 11a) |
| showcase steps, first notes | `0b1ce47` | `Showcase.frostShots`, `FROST-PILOT-NOTES.md` |
| framework helpers from the pilot | `214ba47`, `a013b6e`, `5f57942`, `1054a8e` | `floor`, `holdFacing`, `enemiesIn(Telegraph)`; Fx orphan cleanup; timed, tagged, stacked edits; channels, `Hazard`, `LineWall`, `SpreadingRings`, `BossArtifacts` |
| the minion | `a57c774` | `BossMinion`, `FrostShardling`, `MinionRenderer`, registration, loot, art, `MinionTests` |
| the animation set | `3ca0b37`, `58fa4c2`, `7b7b253` | `frost_titan_anims.py` on a rig toolkit, every clip, reworked from in-game shots |
| fix round | `a888f52`, `dc9bd18` | body turns with the head, the victim in the hand (`GRASP_GRIP`), head look off in scenes, death effects |
| the animation framework | `5fd7711`, `b9ba81c`, `5d08301` | scene speed, leads from the blends, the timings file, `animkit`, stage poses |
| phase-1 finish | `a2b19a1`, `a13d2c2`, `dcca144`, `9bcf568` | the expiry fix, channel ownership, linear artifact zones, late joiners, `laterUnlessRemoved`, `DeathBeats`, codex and JEI checks |
| 12b fix round | the commit after `4ca6998` | the attack-clip contract moved into `animkit.attacks` (Frost uses it, its file byte-identical), the export's retime check, both validators switched on the timings file |

Files of the Frost Titan to copy from:
- `titans/FrostTitan.java`: moveset (`:163-409`), attack parts (`:410-678`), frost and shatter (`:679-706`), walls
  (`:707-751`), stage change (`:752-803`), intro shell (`:804-945`), death effects and `DeathBeats` (`:946-1013`),
  timings export (`:1022`), hiding (`:1057-1063`).
- `titans/FrostShardling.java`, `client/MinionRenderer.java`.
- `tools/art/titans/frost_titan.py`, `frost_titan_anims.py`, `frost_shardling.py`; `tools/art/timings/frost_titan.json`.
- `test/FrostTitanTests.java`, `test/MinionTests.java`, `test/SceneTimingTests.java`, `test/ArenaTimedTests.java`.
- `client/Showcase.java`: `frostShots` (`:824`), `frostIntroShots` (`:893`), `frostSceneShots` (`:1025`),
  `frostDeathShots` (`:1079`), `frostBlendShots` (`:1102`), `frostLoopShots` (`:1141`), `frostArenaShots` (`:1211`).
