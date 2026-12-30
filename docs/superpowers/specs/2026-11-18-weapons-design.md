# Weapons, tools and boss counters: design

**Status:** approved by the user on 2026-11-18.

**Target:** develop (MC 1.21.1, NeoForge 21.1.219). The content is ported to every version branch afterwards. Mod version becomes **1.1.0**.

**Goal:** the mod has armor but no weapons or tools. This adds them, plus four ways to fight bosses better:
- elements and weaknesses,
- enchantments,
- weapon evolution,
- consumables.

Everything follows the patterns that already exist for armor: the same five tiers, the same stations, the same evolution flow.

## 1. Items: 15 weapons and tools

Ids are `<tier>_sword`, `<tier>_battleaxe` and `<tier>_multitool`, for the tiers titan, imperial, stellar, void and ascendant. English names: "<Tier> Sword", "<Tier> Battleaxe", "<Tier> Multitool". German: "<Stufe>-Schwert", "<Stufe>-Kampfaxt", "<Stufe>-Multiwerkzeug".

**Stats.** Damage is the total shown in the tooltip; vanilla netherite sword is 8, netherite axe 10.

| Tier | Sword dmg | Battleaxe dmg | Multitool dmg | Mining speed | Durability | Enchantability |
|---|---|---|---|---|---|---|
| titan | 9 | 11 | 7 | 10 | 2600 | 18 |
| imperial | 10 | 12 | 8 | 11 | 3000 | 20 |
| stellar | 11 | 13 | 9 | 12 | 3600 | 25 |
| void | 12 | 14 | 10 | 13 | 4400 | 25 |
| ascendant | 14 | 16 | 12 | 15 | unbreakable | 30 |

**Attack speed:** sword 1.6, battleaxe 1.0, multitool 1.2.

**Item behaviour:**
- All items mine everything netherite can mine. They are fire resistant, and their rarity follows the SetId.
- The battleaxe behaves like a vanilla axe: it disables shields, strips logs and is in the axe tags.
- The multitool is pickaxe, axe and shovel in one:
  - it is in the mineable tags for all three;
  - it strips logs and makes paths;
  - it is also in `#minecraft:pickaxes`, `#minecraft:axes` and `#minecraft:shovels`, so enchantments apply.
- Swords are in `#minecraft:swords`.
- All 15 items are in `celestialascent:weapons`, a new tag used by the enchantments.

**Crafting** happens at the tier's station, like the armor upgrade chain:
- netherite sword/axe/pickaxe → titan → imperial → stellar → void → ascendant;
- the multitool's start is a netherite pickaxe.

Each item costs the same materials as the helmet upgrade of that tier. Use `Empire.upgrade` / `Titans.infuse` semantics: enchantments and names carry over, stage and resonance are reset.

**Titan elements:**
- The titan sword and titan battleaxe are infused with an element at the Titan Forge, exactly like titan armor: core + shards, re-infusing allowed. They use the "%s-Infused %s" name pattern.
- The titan multitool has no element.

**Weapon abilities** (sword and battleaxe; the values are for stage I / II / III):
- **Titan, depends on the element:**
  - Frost: Slowness II for 3 / 4 / 5 s.
  - Tide: +1 / 1.5 / 2 extra knockback, and +2 damage while the target is in water or rain.
  - Storm: 20 % chance of an arc that hits 2 / 3 / 4 nearby enemies for 30 / 40 / 50 % of the damage. Use a short, real lightning-arc look, no particle spam (the user dislikes pointless particles).
  - Magma: sets the target on fire for 4 / 6 / 8 s.
- **Imperial, Ender Strike:** right-click dashes up to 6 / 8 / 10 blocks to the enemy you look at and strikes it. Cooldown 8 / 7 / 6 s, shown with the vanilla item cooldown.
- **Stellar:** a critical hit at night (`Stars.nightSky`, or anywhere in the Fallen Stars) calls a falling star onto the target, dealing 4 / 6 / 8 damage in a radius of 2. Cooldown 3 s.
- **Void:** 20 / 30 / 40 % of the hit ignores armor, and you heal 5 / 8 / 12 % of the damage dealt.
- **Ascendant:** Frost slow, Magma fire, Ender Strike, falling stars at any time of day, and the Void pierce and lifesteal, all at the stage's values.

**Multitool abilities:**
- **Imperial and up:** sneak + right-click in the air toggles 3×3 mining. The mode is shown in the action bar and in the tooltip.
- **Stellar and up:** mining an ore highlights all ores within 5 / 7 / 9 blocks for 5 s. Use glowing block display entities, removed after 5 s.
- **Void and up:** drops go straight into your inventory; whatever doesn't fit drops as usual.
- **Ascendant:** all of these.

## 2. Weapon evolution

The weapons evolve exactly like armor, in 3 stages, with the same `STAGE` and `RESONANCE` components and the same REQUIRED values (600 / 1800).

**Resonance:**
- The weapon in the main hand that lands a kill gains the same `worth` as armor.
- For boss kills, every player at the fight resonates their held weapon.
- The multitool also gains 2 resonance per ore block mined.

**Completing an evolution:** at the tier's station, with the same materials as that tier's armor evolution. Titan weapons need cores of their own element.

**Per stage:**
- Stage II: +1 damage (multitool +1 mining speed). Stage III: +2 damage (multitool +2 mining speed).
- The ability gets stronger (values above).
- The look changes (section 6).

The "resonance full" message, tooltip lines and JEI evolution pages work as they do for armor.

## 3. Elements and weaknesses

**Multipliers:** a weakness gives ×1.5, a resistance ×0.5. Both are config options: `combat.weaknessMultiplier` and `combat.resistanceMultiplier`.

**Order:** the multipliers apply before the existing 8 % single-hit cap in `CelestialBoss.hurt`, and the cap stays.

| Boss | Weak to (×1.5) | Resists (×0.5) |
|---|---|---|
| Frost Titan | Magma element | Frost element |
| Magma Titan | Frost element | Magma element |
| Tide Titan | Storm element | Tide element |
| Storm Titan | Tide element | Storm element |
| Sentinel Construct, Ender Colossus | Storm element | – |
| Astral Seraph, Nebula Leviathan, Sun Herald | Imperial weapons | – |
| Void Sovereign | Stellar weapons | – |

**Where the bonuses come from:**
- "Element" means a titan weapon of that element.
- Ascendant weapons get ×1.25 against every boss, and nothing resists them.
- Only the main-hand weapon counts.
- Arrows and other projectiles don't count. (Since 2.0 an arrow of a Celestial bow or crossbow does, for the weapon it was shot from: `2026-12-27-arsenal-d1-ranged-design.md` §2.3.)

**Where the weaknesses are shown:**
- in each boss's Codex section;
- on a JEI info page;
- in the weapon tooltip: "Strong against: …".

## 4. Enchantments

The enchantments are data-driven (1.21) and generated by datagen. All four are treasure enchantments:
- not in `#minecraft:non_treasure` / `#minecraft:in_enchanting_table`;
- not `tradeable` for vanilla librarians.

| Id | Max | Applies to | Effect | Exclusive set |
|---|---|---|---|---|
| `celestial_bane` | V | weapons: swords, axes, `celestialascent:weapons` | +2.5 damage per level against entities in the new entity tag `celestialascent:bosses` (all mod bosses, ender dragon, wither) | `#minecraft:exclusive_set/damage` |
| `stage_breaker` | III | weapons | for 6 / 8 / 10 s after a boss changes stage, your hits on that boss do +20 / 35 / 50 % | – |
| `starward` | IV | armor | 6 % less damage per level from mod-boss attacks. The total across all pieces is capped at 40 % | `#minecraft:exclusive_set/armor` |
| `resonance` | III | armor and `celestialascent:weapons` | +25 % resonance per level for that item | – |

**Implementation:**
- `celestial_bane` can be pure JSON: a `damage` effect with an entity-tag condition.
- `stage_breaker`, `starward` and `resonance` are marker enchantments whose logic lives in code:
  - `stage_breaker` in `CelestialBoss.hurt` (the stage-change time is already tracked for the stage banner);
  - `starward` in a damage event that checks the source entity is a `CelestialBoss`;
  - `resonance` in `addResonance`.

**Where to get them:**
- **Boss loot:** each mod boss drops an enchanted book with one of the four enchantments at 35 % (`BossDrops` and loot datagen).
  - Titans roll levels from the lower half of the range.
  - Later bosses roll up to the maximum.
- **Relic Dealer:** sells books at levels I–II for coins (`Professions.trade`), so JEI shows them.

## 5. Consumables

**Celestial Oil** (`celestial_oil`, German "Himmelsöl")
- Shapeless recipe: titan shard + blaze powder + glass bottle → 2.
- Applying it: right-click with the oil while holding a weapon or tool in the other hand.
- The weapon gets a `celestial_oil` data component holding the game time it runs out (now + 5 min, config `combat.oilSeconds`).
- While it lasts, the weapon does ×1.25 against bosses, and the tooltip shows the remaining time.
- Visual feedback is the enchantment glint override while the oil is active. No particles.

**Potion of Steadfastness** (mob effect `steadfast`, German "Standhaftigkeit")
- Effect: −40 % damage from boss **ultimate** attacks.
  - Find how ultimates are implemented: the `boss_ultimates` GameTests use `forceAttack`.
  - Tag damage dealt during an ultimate so the effect can tell it apart.
- Potions: `steadfast` (3:00) and `long_steadfast` (8:00).
- Brewing:
  - awkward potion + titan shard → steadfast;
  - steadfast + redstone → long;
  - splash and lingering variants come automatically from vanilla.
- Needs an effect icon (18×18 GUI icon, 9×9 particle-free).

## 6. Art (quality matters a lot to the user: "astonishing")

**Sprites:**
- 16× item sprites, one per item per stage: 15 × 3 = 45. Plus the oil, the potion effect icon, and the station/JEI icons where needed.
- Generator: a new script `tools/art/gen_weapons.py`, wired into `tools/art/build_all.py`. Use the existing palettes and conventions from `tools/art/common.py` and `tools/art/armor`.
- Each tier must read clearly as its armor set:
  - Titan: shard blue-white metal with core gems.
  - Imperial: dark ender plating with gold trim.
  - Stellar: deep blue with star sparkles.
  - Void: black-purple with magenta cracks.
  - Ascendant: white-gold with every colour.
- Stages add ornament and glow: stage I plain, stage II extra parts, stage III a full ornate glow version. Keep the same silhouette family so the item stays recognisable.

**Titan elements:**
- The sword and battleaxe get an element-tinted layer, using an item color handler with `Element.color`.
- Or, if it looks clearly better, four sets of sprites.

**Stage switching:** an item model override on an item property `celestialascent:stage`.

**Check the result:**
- Render a preview sheet (all sprites at 8× zoom on dark and light backgrounds) to `tools/art/preview/weapons.png`.
- Look at it before going in-game. Iterate until every tier is clearly distinct and beautiful.

## 7. Integration

**Codex:**
- New chapter "Weapons & Tools" (DE "Waffen & Werkzeuge"), after the armor chapter, with the real station recipes and an explanation of evolution, enchantments, oil and potion.
- Each boss section gets a "Weak to" line.

**JEI:**
- Station recipes and evolutions come automatically through `StationRecipe.of`.
- New info pages: weaknesses, oil, steadfast.
- Brewing shows up in vanilla JEI automatically.

**Also:**
- Lang: English and German for everything (LangGen / LangGenDe).
- Config: `combat.weaknessMultiplier`, `combat.resistanceMultiplier`, `combat.oilSeconds`.
- Creative tab: the new items in tier order.

**GameTests** (new class `test/WeaponTests.java`), covering at least:
- each tier's damage, and mining (obsidian, ancient debris);
- weakness and resistance multipliers and the Ascendant bonus, all within the 8 % cap;
- `celestial_bane` damage;
- `stage_breaker` window;
- `starward` reduction and its cap;
- `resonance` multiplier;
- weapon resonance and the evolution recipe;
- titan weapon infusion;
- oil application and expiry;
- steadfast versus ultimate damage, but not versus normal attacks;
- multitool 3×3 and drops into the inventory;
- void lifesteal;
- Ender Strike cooldown.

All existing tests keep passing.

**Showcase** (new steps):
- a weapon lineup: armor stands holding all 15 items at stages I / II / III;
- titan elements;
- JEI pages;
- the Codex chapter;
- oil and potion.

Gallery shots for CurseForge come from these steps too.

**Release texts:** `README.md`, `release/curseforge/description.md` + `.html` and `changelog.md` (1.1.0 entry). Bump `mod_version=1.1.0`.
