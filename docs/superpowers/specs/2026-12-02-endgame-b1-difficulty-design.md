# Boss difficulty for modpacks (Celestial Ascent 2.0, sub-project B1): design

Approved by the user on 2026-12-02. This design answers the feedback that bosses should be "the final challenge of a modpack".

## Where B1 sits
Sub-project B (Endgame, see the roadmap in `2026-11-25-bosses-2-design.md`) is too large for one plan. The user chose this order:

| Part | Contents |
|---|---|
| **B1 (this spec)** | difficulty presets, per-boss values, scaling to the players' gear, a safety net against damage that gear doesn't show, and the balance pass left from phase 3 |
| B2 | Ascension tiers (rematches at higher tiers) and a boss rush trial, with the ten existing bosses |
| B3 | the new final boss after the Void Sovereign, tuned against B1's scaling |

Each part gets its own spec, plan and in-game check. B1 is built on `feature/bosses-2`, after the P3-C animation lanes have merged.

## Decisions taken with the user
- **Scaling:** a gear score plus a safety net. The score is taken from the participants' attributes. The net is a minimum fight length, so the boss can lose only so much health per second.
- **Presets:** three of them, Relaxed, Standard and Modpack Finale. Standard is the default.
- **Per-boss values:** in the config file, one section per boss. No datapack files.
- **What Finale does:** it makes the fight more dangerous, not much longer. Bosses hit harder and attack in a faster rhythm, and the fight runs only about 25 % longer than Standard.
- **Reference point:** the gear Celestial Ascent itself gives up to each boss. A test keeps it in step with the real items, and the config can shift it per boss.
- **The four design parts:** approved as presented. Their content is §1–§4 below.

## 1. Presets and config

### Presets
One value sets a server's whole boss difficulty: `bosses.preset = relaxed | standard | finale`. The default is `standard`.

| Value | Relaxed | Standard | Finale |
|---|---|---|---|
| Health | ×0.7 | ×1.0 | ×1.25 |
| Damage | ×0.7 | ×1.0 | ×1.5 |
| Attack pace (the gaps between attacks) | ×1.25 | ×1.0 | ×0.8 |
| Gear scaling strength | 0 (off) | 0.5 | 1.0 |
| Minimum fight length (share of the boss's target length) | off | 40 % | 70 % |
| Extra health per added player (× the global `scalePerPlayer`, default 0.2) | ×0.75 (+15 %) | ×1.0 (+20 %) | ×1.25 (+25 %) |

- **Health per added player:** corrected by the user's decision of 2026-12-04 (see "User decision 2026-12-04: group health" at the end). Until then the row read ×0.7 (+35 %), ×1.0 (+50 %) and ×1.2 (+60 %) of a `scalePerPlayer` of 0.5.

- **Attack pace** scales only the gaps between attacks: each attack's own cooldown and the global gap after it.
  - Except where a cooldown is a limit on what the attack does (the Colossus's crystals): a faster pace never shortens it below its own value.
  - It never scales windups, telegraphs, active windows, recoveries or scenes. The telegraphs stay as readable as they are, and every animation keeps its timing.
  - Hazards on their own clocks (the Storm Titan's sky strikes, the Sentinel's pylon zaps, the Sun Herald's sun fire, burn ticks) keep their rhythm on every preset; under Finale they hit harder through the damage multiplier. A boss's first attack after it appears and its immediate answers to a hiding or out-of-reach target are not gaps and stay unpaced.
  - A faster pace never takes a gap below 20 ticks, and never shortens a gap that is already shorter (the 12- and 6-tick gaps of stages 2 and 3). Combo cooldowns are paced too.
- **Health and damage multiply** the existing global `healthMultiplier` and `damageMultiplier`, which stay.

### Config layout (`celestialascent-common.toml`)
```toml
[bosses]
preset = "standard"          # relaxed | standard | finale
healthMultiplier = 1.0       # stays, multiplies the preset
damageMultiplier = 1.0       # stays, multiplies the preset
scalePerPlayer = 0.2         # stays, the preset multiplies it (0.5 until 2026-12-04, see the end)
perPlayerMigrated = true     # set by the mod: scalePerPlayer was checked for the old default
lootShare = 0.05             # stays
showScaling = true           # the chat line at the start of a fight (see section 3)

[bosses.frost_titan]         # one section per boss; -1 = take the preset's value
healthMultiplier = -1.0
damageMultiplier = -1.0
attackPace = -1.0
gearScaling = -1.0           # strength, 0..1
minFightShare = -1.0         # 0..1, 0 = off
referenceGear = -1.0         # multiplies this boss's reference gear (2.0 = expect gear twice as strong)
```
- **Sections:** the ten bosses, in ladder order:
  - `frost_titan`, `tide_titan`, `storm_titan`, `magma_titan`;
  - `sentinel_construct`, `ender_colossus`;
  - `astral_seraph`, `nebula_leviathan`, `sun_herald`;
  - `void_sovereign`.
  
  B3's final boss adds its own section.
- **Comments:** today every option is commented in English only. The new and changed `bosses` options get English plus a `DE:` line.
- **Existing installs** keep their values. A file without `preset` reads as `standard`, so nothing changes for them. The one exception: a `scalePerPlayer` still at the old default 0.5 moves to 0.2 once (the amendment of 2026-12-04 at the end).
- **Changes** to the file take effect at the boss's next scaling update (every 100 ticks).
- **One resolver** (`BossTuning`) gives a boss type its effective values: the preset, then the global options, then the boss's section.
  - All boss damage goes through it, including the places that read `ModConfig.BOSS_DAMAGE_MULT` directly today: minions, the Colossus's bullets, the Herald's sun fire, and the boss melee in `CelestialBoss`. The Tide Titan's thrown tridents carry a mark and go through it too (a player's trident a warded boss throws back stays unscaled). A minion or wraith whose boss is gone (unloaded) uses its boss type's tuning without gear scaling; a ruin-guardian minion, which has no boss, uses the preset and global options; wild and ruin-guardian wraiths stay vanilla. Effects a hit leaves (Wither and the like) keep their vanilla level and length: the hit is scaled, never its effect.

## 2. Gear score and safety net

### The score
The score is taken per participant. A participant is a player within 64 blocks of the boss, the same set the player-count scaling uses.

**Offense.** The best melee damage per second from the hotbar:
- the attack damage the player would have with that item in the main hand, effects included, plus the item's enchantment damage against this boss;
- times the attack speed with that item, at most 2 hits a second: a boss takes a full hit at most every 10 ticks
  (vanilla's hurt immunity), so a faster swing never lands more damage.

The mod's own weakness and resistance multipliers are left out, and so are the permanent constellation bonuses a player earns by killing bosses. A player who brings the right element or tier, or who has climbed the ladder, must never make the boss tougher. Full armor set bonuses come from the gear itself: they count, and the reference includes them when its armor is a full set. Ranged and magic damage don't appear in attributes; the safety net covers them.

**Defense.** The player's effective health against a typical hit of this boss: the median of its attack damages at the current preset, before any gear scaling, and as the world's difficulty scales a mob's hit on a player (vanilla's rule: Easy min(hit/2+1, hit), Normal hit, Hard 1.5 x hit). Strong armor gains more against harder hits, so on Hard the same gear rates higher than on Easy. It counts:
- max health;
- armor and toughness, through vanilla's armor formula;
- protection enchantments, through vanilla's enchantment protection.

**Ratios.** Each score is divided by the boss's reference, from `BossReference`, times the boss's `referenceGear`:
- `offenseRatio = offense / reference offense`
- `defenseRatio = defense / reference defense`

**The reference** is the gear Celestial Ascent gives up to that boss: the weapons and the armor set of the tier before it, with Protection IV throughout (a survival player can't get V), Sharpness IV for the Titans and Sharpness V from the Empire bosses on. Inside a region, each earlier boss also hands out upgrades of the region's own tier, and the reference counts them: the average base drops of the earlier bosses (no Looting, no trades), after the region's crafting station, buy the weapon first, then the armor pieces by defense (chestplate, leggings, helmet, boots), except that a weapon upgrade that would lose the boss's tier weakness is skipped for the next armor piece. With the real drop tables this adds a Titan sword at the Storm Titan, a Titan sword and chestplate at the Magma Titan, and Stellar leggings at the Sun Herald, which keeps the Imperial sword it is weak to. A Titan item's element is never a weakness or resistance of the row's boss, so a reference fight is neutral in elements; the tier weaknesses stay (the Star bosses are weak to the Imperial tier and the Void Sovereign to the Stellar tier), because every player arrives with that tier and the fight is meant that way. The table lives in code, one row per boss, and each row names its items, their elements and the enchantments. A unit test computes the same numbers from the real items and fails if the table drifts.

### What it changes
```
health multiplier = clamp(1 + (mean offense ratio - 1) × strength, 1, 4)
damage multiplier = clamp(1 + (mean defense ratio - 1) × strength, 1, 2.5)
```
- **The mean** is over the current participants, with each player's ratio counted as at least 1: gear below the reference counts as reference gear, so it dilutes a stronger player's scaling no more than a reference-geared companion would (a companion in no armor standing by can't cancel a tank's). The player count is already scaled on its own. Creative players count for the player count but not for the gear score; spectators count for neither.
- **Strength** is the preset's gear scaling: 0, 0.5 or 1. The boss's `gearScaling` overrides it.
- **It only scales up.** Gear below the reference never makes a boss weaker than its preset.
- **Ratchet:** within one fight, each player counts with the highest score they have shown. Starting with a weak weapon and switching later doesn't help. A player who leaves drops out of the mean. The ratchet keeps each ratio before the boss's `referenceGear`, so a change to `referenceGear` applies at once to every player already seen; the preset's damage and the world difficulty that shape a defense ratio are taken when it is observed. The ratchet lives as long as the boss, also across a party wipe.
- **When:** in the existing scaling update, every 100 ticks. It keeps the health fraction, as a rescale for players arriving or leaving does today, and works through the existing effective-health path (`damageScale`) above the 1024 attribute cap.
- **The 8 % per-hit cap stays.** It is a share of effective max health, as now.
- **The loot share** counts each player's damage as a share of the boss's max health at the time of each hit, so a rise in max health later in the fight never takes a player below `lootShare`. Resonance keeps following the boss's effective max health, gear and preset scaling included, so a longer fight against a scaled boss pays about the same per minute.

### The safety net (minimum fight length)
- **The rule:** a boss can't die faster than its target length × `minFightShare`.
- **Target length:** each boss has one in `BossReference`. It is its Standard fight length at reference gear, measured by the bench in §4.
- **How the cap works:** the boss loses at most `window / minFightTicks` of its effective max health in any window of 100 ticks. Short bursts get through. Sustained melting doesn't.
- **What it covers:** every damage source that goes through the boss's `hurt`: players, their pets, turrets, magic, damage over time, the environment.
- **Scenes** don't count: the boss can't be hurt during them anyway. Damage taken just before a scene stays in the window for the rest of its 100 ticks.
- **Minor bosses** (the Ender Colossus's guards) skip the safety net and the gear scaling: the net meters the fight against the boss itself. They keep their own type's preset and global health and damage, the health per player, the 8 % per-hit cap and poise.
- **Absorbed damage shows:** a short shimmer on the boss and a soft sound, at most once every 10 ticks.
- **Example:** a target of 180 s at Standard (40 %) gives a minimum of 72 s, so at most about 6.9 % of the boss's health in any 5 s.

## 3. What players see
- **A chat line** to the participants when the scaling first applies, and again when a multiplier changes by more than 0.1. For example: "The Frost Titan adapts to your gear: health ×1.6, damage ×1.3" ("Der Frosttitan passt sich eurer Ausrüstung an: Lebenspunkte ×1,6, Schaden ×1,3").
  - It is sent only when a multiplier is above ×1.05.
  - `showScaling = false` turns it off.
- **The boss bar:** under Finale, a ✦ after the boss's name. Otherwise it is unchanged.
- **The Codex:** a new page, "Difficulty" / "Schwierigkeit", explaining the presets, the gear score and the safety net. Generated for both languages like the other pages.
- **`/celestialascent boss info`** (operators): for the nearest boss, the preset, the effective values, each participant's ratios and score, the multipliers, and the safety net's current window.

## 4. Balance pass and tests

### The fight bench
A GameTest harness that measures a boss fight the same way every time:
- **Attackers:** mock players with the boss's reference gear. They hit at their weapon's attack interval whenever the boss can be hurt, with ideal uptime. Their hits go through the real damage path.
- **The victim:** a mock player that stands in every attack's area.
- **Recorded:** the fight length, the damage each attack deals, and the damage over time per second (stacked hazards included).
- **Settings:** each preset, 1 and 4 players.

**Target for Standard:** each boss's fight length within ±20 % of 1.1.0 at the same gear. Since the amendment of 2026-12-04 (at the end) this holds for the solo fights; a Standard fight at 4 players must last ×1.10 to ×1.50 of the same boss's solo fight in the same run.
- 1.1.0 is measured with the same bench in a temporary worktree at the 1.1.0 release commit (`56f46e07`, develop). That bench code is never committed to develop.
- The numbers go into a table in `docs/bosses2/BALANCE.md`. Each boss's target length in `BossReference` comes from there.

### The open balance items (PHASE3.md "Balance"), each decided with bench numbers
- **Poise vs the 8 % cap.** A single capped hit must no longer stagger on its own; it should take two capped hits within 3 s, or several normal ones. The 8 % cap applies before the boss's armor, so what one capped hit really takes differs per boss. The share is therefore derived from the measured per-boss numbers by a fixed rule: two capped hits must stagger every boss, the shielded Seraph (×0.7) included, and one must not. The estimate is about 0.09. What the safety net holds back still counts toward poise, so staggers stay possible under Finale.
- **Magma:**
  - the molten rain (49 to a player standing still);
  - the lava pool (25);
  - the stacking of damage over time (up to 11 a second): one cap for all its damage over time together, with the value taken from the bench.
- **Tide:** the tsunami must be as escapable by jumping as by swimming up.
- **Herald:** its single hits (7 to 38 with the halved burns) narrowed to a tighter range.
- **Colossus:**
  - the healing crystals: how much they heal, and a cooldown no shorter than their life, counted from the moment the last crystal is gone (broken or expired), so a set is never followed straight away by the next;
  - the levitation chain in rift_storm (overlapping bullets);
  - the stage-3 crowd (five guards plus up to four Riftlings).
- **Void Sovereign:**
  - the throne band (8 every 20 ticks);
  - the Unmaking (up to 88 to one player);
  - the possible fifth Void Wraith after an unload.
- **Seraph:** the choir's crystals follow the Colossus's crystal rule: all of them, never broken, mend at most a quarter of its health. (Found by the bench, Task 21: today a choir mends up to 67.5 %.)
- **Self-heals and the player count.**
  - **The problem:** a boss's heals that are a share of its max health also grow with the health per player. A group's damage only grows about ×1.2 (the boss's hurt immunity caps any group at about two full hits a second), but at 4 players its health is ×2.5 under Standard and ×3.5 under Finale (at the health per player of the time; since the amendment of 2026-12-04 ×1.6 and ×1.75). A heal therefore costs a group about twice the fight time it costs one player. The bench found this in Task 21: the Seraph at 4 players does not finish under Standard or Finale, because its choir outheals the group.
  - **The rule:** such heals count the boss's health without the per-player bonus: its max health divided by `1 + perPlayer × (players − 1)`. That covers the Seraph's choir, the Colossus's crystals and the Sentinel's self-repair.
  - **Unchanged:** the gear multiplier and the preset's health still count, because players' damage grows with them.

### Tests
- **Unit tests (pure functions):**
  - the gear score and the ratios;
  - the multiplier formulas, the clamps and the ratchet;
  - the safety-net window;
  - `BossReference` matching the real items.
- **GameTests:**
  - each preset applied;
  - per-boss overrides and the -1 fall-through;
  - an old config without `preset` reads as Standard;
  - the ratchet across a weapon swap;
  - a player leaving;
  - the safety net capping a turret-like source, but not a short burst;
  - attack pace scaling gaps but not windups;
  - every boss damage path going through `BossTuning`;
  - the chat line's thresholds.
- **The bench numbers,** checked against the ±20 % target as a test with a tolerance (since 2026-12-04 the solo fights; the 4-player fights against their solo fights). It is slow, so it runs in its own batch.

## User decision 2026-12-04: group health

**Why.** Each extra player within 64 blocks added `scalePerPlayer` (0.5) × the preset's factor: +35 %, +50 % or +60 % health. A group's damage grows only about ×1.2, because a boss takes a full hit at most twice a second (its hurt immunity), so 4-player fights lasted 1.9 to 2.5 times as long as solo (1.1.0 alike). Asked on 2026-12-04, the user chose the recommended option, +20 % per extra player under Standard, with Relaxed and Finale adjusted to match:

| Preset | Factor × `scalePerPlayer` 0.2 | Per extra player | 4 players, health × | Expected 4 players / solo (group damage ×1.2) |
|---|---|---|---|---|
| Relaxed | ×0.75 | +15 % | 1.45 | about 1.2 |
| Standard | ×1.0 | +20 % | 1.60 | about 1.33 |
| Finale | ×1.25 | +25 % | 1.75 | about 1.46 |

- **Migration.** NeoForge keeps a value already written in `celestialascent-common.toml`, so every server that ran 1.1.0 or a 2.0 preview holds `scalePerPlayer = 0.5`. A stored value that still equals the old default 0.5 exactly counts as untouched and moves to 0.2, once: the marker `perPlayerMigrated` (set by the mod) records that the check ran, so an admin who sets 0.5 again afterwards keeps it. Any other value is the admin's choice and stays. Renaming the key was rejected: it would silently drop deliberate values.
- **The bench rule.** Standard solo stays within ±20 % of 1.1.0 (§4). A Standard fight at 4 players is no longer compared with 1.1.0's 4-player length, since its health changed on purpose: its median must lie within ×1.10 to ×1.50 of the same boss's Standard solo median, both from the same run. Relaxed and Finale stay reported, not pinned.
- **Confirmed unchanged** at the same time, after the user saw the trade-offs: the poise share stays 0.09 (not 0.08), and the Astral Seraph keeps 1,550 health (not 1,400 to sit below the Nebula Leviathan). Both are recorded in `docs/bosses2/BALANCE.md`.

## Out of scope for B1
- Ascension tiers and the boss rush (B2).
- The final boss (B3).
- A preset per world. The config is per installation. A world-level override can come with B2 if Ascension needs one.
- Datapack overrides.
- Scaling ranged and magic damage by score. The safety net covers them.
