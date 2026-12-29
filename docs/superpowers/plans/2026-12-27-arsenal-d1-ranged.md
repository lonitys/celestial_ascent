# D1 "Ranged weapons" Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A bow and a crossbow for each of the five sets, in 3D, with stages I–V, 16 perks, working sockets and set abilities, at about 80–85 % of the sword's sustained damage. Ends with preview16.

**Architecture:** An arrow carries a `Shot` (what it remembers besides vanilla's copy of its weapon). `ShotDamage` sets its exact damage at the impact. `BossCounters.weapon` and a ranged branch in `Build` make every existing rule ask the arrow's own weapon. The models are vanilla JSON elements written by python.

**Tech stack:** NeoForge 21.1.219 (MC 1.21.1), Java 21, GeckoLib 4.9.3 (untouched here), MixinExtras, python + numpy/PIL for art.

**Spec:** `docs/superpowers/specs/2026-12-27-arsenal-d1-ranged-design.md`. **Maps** (read the sections your task names): `<notes>\maps\kinds.md`, `hits.md`, `models.md`.

**Older than what was built.** The rulings made while building are not worked into this plan. What was built: the spec, BALANCE "D1" and LANE-GUIDE §3.19. Among the surfaces below, `Shot` has one more component (`landed`: its main hit has hurt whom it struck), `Hooks` has `arrowSpeed` besides `shot`, and `ArrowMotion` is new.

`<notes>` is the folder of the building agents' notes, outside the repository.

This plan pins surfaces, rules, numbers and tests, and leaves method bodies to the implementer. Where the real code differs from a name here, adapt and say so. Where the intent looks wrong, stop and report NEEDS_CONTEXT.

---

## Two lanes

| Lane | Worktree | Branch | Tasks |
|---|---|---|---|
| Code | `bosses2` | `feature/bosses-2` | 1–8, 12–14 |
| Art | `d1-art` | `feature/d1-art`, from Task 1's commit | 9–11 |

- The art lane owns: `tools/art/weapons3d/`, `models/item/weapon3d/`, `textures/item/weapon3d/`, the ten weapons' icons, `ItemModelGen`, `WeaponsClient`, `client/RangedLook`, `WeaponLookTests`. The code lane does not touch these after Task 1.
- Everything else belongs to the code lane. Task 12 merges the art lane.

## Ground rules

C2's ground rules hold (`00_header.md` of its notes, "Ground rules for every agent" and "The encodings check"), with these changes:
- **Scratch and logs:** `<notes>\tasks\tNN\`. Tools: `<notes>\tools\`.
- **Full suite:** `python -I -X utf8 <notes>/tools/suite_par.py <worktree> <outdir> --expect <n>`, in the background; pass line `SUITE PASSED: <n> passed of <n> kept`. The base count is 2090. Each task reports its new count. Only one full suite at a time over both lanes: take the shared lock of `tools/lock.sh` first.
- **Test names:** batches `d1_items`, `d1_shot`, `d1_enchant`, `d1_abilities`, `d1_build`, `d1_bow`, `d1_crossbow`, `d1_text`; a test with a living boss goes into `<batch>_boss`.
- **Real shots in tests:** shoot through the item (`releaseUsing`, `use`) at least once per rule. A test may then place the arrow in front of its target, but never calls `hurt` with a home-made source.
- **Commit trailer:** `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`. Never push, amend, stash, `sed -i`, `gradlew --stop`, or change git config. No e-mail address in any file.
- **Never touch** a boss's values, existing loot, or existing content and component ids.

## Binding surfaces

```java
// weapons/WeaponKind.java: appended after MULTITOOL
BOW("bow", ...), CROSSBOW("crossbow", ...);
public boolean ranged();                 // BOW, CROSSBOW. fights() stays true for both.

// weapons/ranged/RangedValues.java: the numbers, no state
static int damage(SetId set, WeaponKind kind, int stage);        // spec 2.1: bow (29 * D + 10) / 20, crossbow 2 * D
static float factor(WeaponKind kind);                            // 1.45f, 2f
static int drawTicks(@Nullable LivingEntity shooter);            // 20, less with the mod's attack speed bonus
static int loadTicks(ItemStack crossbow, @Nullable LivingEntity shooter);  // 30 / 27 / 25 / 22, the speed bonus, Quick Crank
static final float PLAYER_BOLT = 0.75f, VOLLEY = 0.5f;
static final int BOLT_GAP = 15;

// weapons/ranged/Shot.java: a saved attachment on AbstractArrow
record Shot(float power, boolean full, boolean extra, boolean mainHand, boolean sneaking, Vec3 from, Optional<UUID> struck)
static @Nullable Shot of(@Nullable Entity projectile);           // null for any arrow that is not from our bows
static @Nullable Shot of(DamageSource src);                      // ARROW type, direct entity one of our arrows
boolean main(Entity target);                                     // !extra && struck is this target; the off-hand weapon gives no parts, the armour does

// weapons/ranged/ShotDamage.java
static float total(AbstractArrow arrow, Shot shot, ItemStack weapon, Entity target);
static void onImpact(ProjectileImpactEvent e);                   // LOWEST, not cancelled: marks struck, sets the base

// weapons/BossCounters.java
static ItemStack weapon(DamageSource src);                       // melee: main hand; our arrow: its own stack; else EMPTY
// meleeWeapon stays for rules that are really about melee

// evolution/build/Hit.java
record Hit(DamageSource source, boolean melee, @Nullable Shot shot, boolean main, boolean crit, boolean charged, boolean boss, boolean capped)
boolean ranged();   // shot != null
boolean own();      // melee || ranged

// evolution/build/Build.java
static Build of(Player p, DamageSource src);                     // worn armour + the weapon: our arrow's stack (none if shot from the off hand), else the main hand
static boolean own(ServerPlayer p, DamageSource src);            // melee, or an arrow of ours that p shot

// evolution/build/Hooks.java
default void shot(ServerPlayer p, AbstractArrow arrow, Shot shot, int n) {}   // the main arrow of a full shot, after it is in the world
```

---

## Code lane

### Task 1: The ten items

**Files:** create `weapons/ranged/CelestialBowItem.java`, `CelestialCrossbowItem.java`, `RangedValues.java` (damage and factors only), `test/RangedItemTests.java`. Modify `WeaponKind`, `Weapons`, `CelestialWeapon`, `ItemTagGen`, `ItemModelGen`, `LangGen`, `LangGenDe`, `EmcGen` output, the pinned tests of kinds.md §9.

- [ ] Write the failing tests (`d1_items`): durability, enchantability, rarity, fire resistance and repair material by set; Ascendant unbreakable; no attack damage at any stage, Tide included; the tags; 4 elements on both titan ones and re-infusing; each upgrade keeps enchantments, name and a loaded bolt; every evolution step to V at its station; crafting repair refused above stage I; the crossbow refuses a rocket (`getSupportedHeldProjectiles` and `getAllSupportedProjectiles` are `ARROW_ONLY`).
- [ ] Build them. Traps: kinds.md §1 (`properties` gives no durability; `Weapons.attributes` adds a sword's damage from stage II; enchantability 1; the netherite base) and §3.1 (`use` must not reach `WeaponAbilities.use`).
- [ ] `CelestialWeapon.damage` returns `RangedValues.damage` for the two kinds. Narrow `SwordPerkTests:333` to the melee kinds.
- [ ] `PerkKind.of` returns null for the two kinds until Task 5. Models: parent `minecraft:item/bow` and `minecraft:item/crossbow`, replaced in Task 9.
- [ ] `runData`, subset, full suite, commit: `D1 Task 1: ten bows and crossbows, their stations, evolution and tags`.

### Task 2: The shot and its damage

**Files:** create `Shot`, `ShotDamage`, `client/RangedClient.java`, `mixin/CrossbowChargeMixin.java`, `test/ShotTests.java`, `test/ShotEnchantTests.java`. Modify the two items, `RangedValues`, `BossAi.reflect`, `Enchants` (Bane's exclusive set), the enchantment tag datagen.

- [ ] Failing tests (`d1_shot`): the exact damage of a full shot for every set and stage at 5, 20 and 50 blocks; a half draw; an arrow three times as fast deals the same; a pierced second target gets the full number; an arrow after save and reload; the shooter switched to a sword; a spectral and a tipped arrow; an off-hand shot; a bolt on a player at 75 %; an arrow of a vanilla bow unchanged.
- [ ] Failing tests (`d1_enchant`): Power I–V +1 each; Bane by level and kind (+18, +25 at V); Bane and Power exclude each other both ways; Quick Charge 27/25/22; Punch, Flame, Infinity, Multishot, Piercing as vanilla.
- [ ] Failing tests: a reflected arrow and a reflected bolt that already pierced an add come back with vanilla damage; nine loaded crossbows shoot once per 15 ticks; full Ascendant armour adds +6 × factor and 25 % speed, Strength adds nothing.
- [ ] The damage: `base = (total − 0.5) / speed − v`, `v = modifyDamage(level, weapon, target, src, 0)`. `total` = the table × `power`, plus the mod's flat bonuses × factor, plus Power's 1 per level, plus every other enchantment's `v` × factor; then × the mod's percentage bonuses, × 0.75 for a bolt on a player, × 0.5 for an `extra` of Volley; a whole number, at least 1. Clear the crit flag. hits.md §1.2 and §6 (2, 3, 4) have the reasons.
- [ ] "The mod's bonuses" are the modifiers of the namespace `celestialascent` on the shooter's `ATTACK_DAMAGE` and `ATTACK_SPEED` that no held item brings.
- [ ] The load time has one source: `CrossbowChargeMixin` at the return of `CrossbowItem.getChargeDuration`, calling `RangedValues.loadTicks` for our crossbows.
- [ ] `RangedClient`: `MovementInputUpdateEvent` multiplies the impulse by 3 while drawing a bow of ours (0.6 of walking speed).
- [ ] Mutations: drop the `− 0.5`; drop `− v`; read the main hand instead of the arrow's stack; skip the reset in `reflect`. Each must fail a named test.
- [ ] Subset, full suite, commit: `D1 Task 2: an arrow's own weapon and its exact damage`.

### Task 3: Boss counters, set abilities, resonance, gear score

**Files:** create `weapons/ranged/RangedAbilities.java`, `test/RangedAbilityTests.java`. Modify `BossCounters`, `WeaponAbilities`, `Resonance`, `GearScore`, `WeaponTooltip` (the ability lines).

- [ ] Failing tests (`d1_abilities`, `d1_abilities_boss`): weakness, resistance, the Ascendant bonus, oil and Stage Breaker on a boss by the arrow's weapon, after a switch too; the two "arrow without a weapon" tests stay as they are; each element; Void pierce, and half the healing; the falling star on a full hit, its 60 ticks, its night rule.
- [ ] Ender Arrow tests: range and cooldown by stage; the bow shoots on during the cooldown; no target, no line of sight, a half draw and an ally: a normal arrow; a raised ward reflects it; it is the shot's own arrow (damage and pickup unchanged).
- [ ] Resonance tests: an arrow's monster kill feeds the bow in the main hand, off hand and inventory in this order; never the sword now held; nothing if the bow is gone; a boss kill feeds the held weapon as today.
- [ ] Gear score tests: bow alone, crossbow alone, sword alone, sword and bow (as the sword alone); Bane counted once at its ranged value; stages, perks and sockets not counted.
- [ ] `BossCounters.weapon` replaces `meleeWeapon` in `bossHit`, `otherBosses`, `WeaponAbilities.incoming` and `damaged`.
- [ ] Ender Arrow: at the shot, `lookTarget` at 24/32/40/48/56 blocks; the arrow is placed 1.5 blocks before the target's box on the line of sight, at full speed; a violet trail from bow to target (`Fx2`), Ender sound. Its cooldown is a `PlayerStamps`, never the item cooldown.
- [ ] Subset, full suite, commit: `D1 Task 3: bosses, set abilities and resonance know the arrow's weapon`. Look gate: the Ender Arrow's trail.

### Task 4: The build and the sockets on arrows

**Files:** modify `Hit`, `Hooks`, `Build`, `BuildEvents`, `WeaponPowers`, `PowerId`, `BuildTexts`, `BuildTooltip`. Create `test/RangedBuildTests.java`.

- [ ] Failing tests (`d1_build`, `d1_build_boss`): all 11 weapon powers on an arrow, and none of them from the off hand; one main target a shot with Piercing, Multishot and an extra arrow; percent and pierce also for the second pierced target; the +30 % and 5 % caps on a boss and a player; Weak Spot, Focus, Battle Lust, Bloodrush and Titan Heart count, Headhunter and Lifesteal do not; the bow's build acts after a switch, the sword's never; an arrow landing in the tick of a swing at another target; a kill by arrow runs the arrow's build.
- [ ] `Build.hitOf`'s ranged branch: `crit` false, `charged` = `shot.full()`, `main` = `shot.main(target)`. It never reads `SWINGS` or `CRITS`.
- [ ] The five melee gates (kinds.md §3.3) ask `Build.own`; `Build.of(p, src)` in `attackerBonus`, `pre`, `post`, `kill` and `percent`.
- [ ] Lifesteal (chestplate) checks `hit.melee()`; Void Sovereign counts both.
- [ ] Ender Colossus: on a ranged weapon +10 % arrow speed a copy and no reach modifier; `PowerId` gets a ranged text used by tooltip, station, Codex and JEI.
- [ ] Tide pushes away from the shooter; on a player it joins the arrow's own knockback as it does the swing's.
- [ ] Subset, full suite, commit: `D1 Task 4: perks and sockets act on arrows`.

### Task 5: The perk table and the bow's perks

**Files:** create `evolution/perk/BowPerks.java`, `test/BowPerkTests.java`. Modify `PerkKind` (BOW, CROSSBOW, appended), `PerkId` (16 entries), `PerkValues`, `Parts`, `BuildTexts` (2 kinds, 16 perks, EN and DE), `RangedClient`, `BuildTableTests`, `BuildTooltipTests`.

| Id | Stage | Rule | German name |
|---|---|---|---|
| TAUT_STRING | II A | +5 % | Straffe Sehne |
| LIGHT_STEP | II B | full walking speed while drawing (impulse × 5) | Leichter Schritt |
| EAGLE_EYE | III A | +1 % per block from `shot.from()` to the target, at most +15 % | Adlerauge |
| SWIFT_ESCAPE | III B | +15 % speed for 40 ticks after a main hit | Rückzug |
| VOLLEY | IV A | every 4th full shot: two extra arrows at ±10°, 50 %, not picked up, no arrow used | Salve |
| GALE_ARROW | IV B | arrow speed × 1.5 | Windpfeil |
| COMET_ARROW | V A | every 5th full main hit: 60 % of the bow's damage (a full shot's, without perks and splitters) as side hits within 3 blocks, not the target | Kometenpfeil |
| SKYHUNTER | V B | drawing in the air and falling: gravity −80 %, at most 40 ticks until the next landing; never while Grounded or under a bound sky | Himmelsjäger |

- [ ] One test per perk, plus its limits (`d1_bow`); a loop over **all** PerkKinds that every perk has a behaviour or an item modifier (kinds.md §2, the silent `Parts` trap).
- [ ] Names at most 90 px in both languages. Counters clear through `Build.onForget` and when the bow leaves the hand.
- [ ] Subset, full suite, commit: `D1 Task 5: the bow's perks`. Look gate: the Comet Arrow's burst and the Volley.

### Task 6: The crossbow's perks

**Files:** create `evolution/perk/CrossbowPerks.java`, `test/CrossbowPerkTests.java`. Modify `PerkValues`, `Parts`, `RangedValues.loadTicks`, `RangedClient`.

| Id | Stage | Rule | German name |
|---|---|---|---|
| HEAVY_BOLT | II A | +5 % | Schwerer Bolzen |
| QUICK_CRANK | II B | loads 5 % faster, at least 1 tick | Schnelle Kurbel |
| ARMOR_PIERCER | III A | pierce 10 % (a boss: +10 % in the sum, as the Cleaver) | Panzerstecher |
| NAIL_BOLT | III B | Slowness VII for 20 ticks and no jump, once per target every 100 ticks; no boss, seal or player | Nagelbolzen |
| BLAST_BOLT | IV A | every main hit: 35 % of the crossbow's damage (a full shot's, without perks and splitters) as side hits within 2.5 blocks, not the target | Sprengbolzen |
| RUNNING_RELOAD | IV B | full walking speed while loading | Laufend laden |
| SIEGE_BOLT | V A | +25 % if `shot.sneaking()` | Rammbolzen |
| COVER | V B | ward 20 % while loading | Deckung |

- [ ] One test per perk and its limits (`d1_crossbow`, `d1_crossbow_boss`); Quick Crank with Quick Charge III and Ascendant speed together stays above `BOLT_GAP`.
- [ ] Subset, full suite, commit: `D1 Task 6: the crossbow's perks`. Look gate: the Blast Bolt's burst.

### Task 7: Texts, Codex, JEI

**Files:** modify `WeaponTooltip`, `LangGen`, `LangGenDe`, `BuildLang`, `GuideChapters`, the info texts of `compat/jei`; `test/RangedTextTests.java`; `BuildCodexTests`, `BuildJeiTests`.

- [ ] Every (b) and (c) entry of kinds.md §8. The tooltip shows the full shot's damage and the draw or load time with the stack's enchantments.
- [ ] Codex: the weapons chapter gets the two kinds, their damage table, the Ender Arrow, moving while drawing; perks and sockets chapters; "what stays vanilla" (Endermen, the Wither at half health); no text says that projectiles do not count.
- [ ] Every number in a text comes from the code's constants. The tooltip fits two pages at the default GUI scale.
- [ ] `runData`, subset, full suite, commit: `D1 Task 7: the ranged weapons in tooltip, Codex and JEI`.

### Task 8: The ranged bench

**Files:** modify `test/BossBench.java`, `test/AscensionBenchTests.java`; `docs/bosses2/BALANCE.md`.

- [ ] `rangedHit` beside `hit` as hits.md §3 describes: a real arrow of ours through the impact, intervals 22 and 33 ticks (shorter with the shooter's speed bonus), no shot at a raised ward, the gear multiplier equal in both runs.
- [ ] Rows: Frost Titan, Ender Colossus, Void Sovereign; stages I and V; sword, bow, crossbow; and Ascendant V in full Ascendant armour.
- [ ] Goal (spec §7.2): each row 75–105 % of the sword's speed, the mean 80–95 %, Ascendant armour at least 75 %. If a value misses, stop and report the table with a proposal: the coordinator decides on the factors.
- [ ] The existing sword rows are unchanged to the tick. Commit: `D1 Task 8: the ranged bench`.

---

## Art lane

### Task 9: The toolkit, the Titan pair, and the game's view

**Files:** create `tools/art/weapons3d/{elkit,titan,build}.py`, `client/RangedLook.java`. Modify `ItemModelGen`, `WeaponsClient`, the two item classes (`shouldCauseReequipAnimation` only), `tools/art/build_all.py`, `proof/regen_all.sh`, `proof/hashes.py`, `WeaponLookTests`.

- [ ] models.md §4 is the sketch; the prototype is in `<notes>\proto\`. Hash all assets before the first change.
- [ ] `elkit`: elements, limbs, string (one shared texture rectangle), mirror, uv packer, the armour's painters, checks (angles, coordinates, budget 120 elements, coplanar faces), a renderer for previews and for the 32×32 icons.
- [ ] Glow in both forms: `light_emission: 15` and `neoforge_data`.
- [ ] First **one** bow and **one** crossbow at stage III in the dev client: both hands, first and third person idle, drawing and loaded, item frame, ground, inventory, glint, night. Look gate 1. Then stages I–V of both, all four elements. Look gate 2.
- [ ] Client: `pull`, `pulling`, `charged` for the ten items (`pull` over `RangedValues`' own ticks), the gem tint, FOV zoom, the hidden other hand.
- [ ] Every existing texture and model byte-identical. Commit: `D1 Task 9: 3D weapons, the Titan bow and crossbow`.

### Task 10: Imperial and Stellar

- [ ] `imperial.py`, `stellar.py`: spec §8.3, stages I–V, icons. One look gate per set in the client, day and night. Commit per set.

### Task 11: Void and Ascendant

- [ ] `void.py`, `ascendant.py`: the same. All five sets side by side in one sheet: each recognisable by silhouette alone, each stage richer than the last. Commit per set.

---

## Together

### Task 12: Merge, showcase, gallery
- [ ] Merge `feature/d1-art` into `feature/bosses-2` with a merge commit; full suite.
- [ ] Showcase scenes: every pair at I, III and V; draw and load; every set ability; the perks with something to see; a boss fight at range; tooltip, station, Codex and JEI in EN and DE. The coordinator looks at every frame. Then a gallery section.

### Task 13: Docs and the review of the whole
- [ ] BALANCE (a D1 section with every decision and number, known limits, port notes), LANE-GUIDE (the ranged surfaces and rules).
- [ ] A fresh reviewer reads all of D1 against the spec: PvP numbers, duplication, saves, 20 players shooting. Fixes in their own commits.

### Task 14: Close
- [ ] Three full suites in a row, `runData` clean, encodings, art proof, a production start of the jar, preview16 with German notes, gallery updated, memory and notes, merge into `develop` and push.

## Spec coverage

| Spec | Task |
|---|---|
| 1.1, 1.2 | 1 |
| 1.3, 2.1–2.3 | 2, 3 |
| 2.4 | 3 |
| 3 | 3 |
| 4 | 5, 6 |
| 5 | 4 |
| 6 | 3 |
| 7.2 | 8 |
| 7.4 | 7 |
| 7.5 | 12–14 |
| 8 | 9–11 |
