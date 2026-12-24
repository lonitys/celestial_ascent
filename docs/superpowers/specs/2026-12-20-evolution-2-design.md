# Evolution 2.0 (Celestial Ascent 2.0, sub-project C): design

Designed with the user on 2026-12-20. The user chose the recommended option at every question and approved each section below as presented ("perfekt"). Two points were made precise while writing and are marked *(made precise)*. It builds on:
- A: the boss framework, `2026-11-25-bosses-2-design.md` (the 2.0 roadmap: C = "perk choice per stage, core sockets, stages IV and V, set bonuses");
- B1: presets, gear scaling and the gear score, `2026-12-02-endgame-b1-difficulty-design.md`;
- B2a/B2b: Ascension tiers, splitters, the Trial, Trial Stars and the tier bench, `2026-12-04-endgame-b2-ascension-design.md`;
- B3: the First Ascendant and the Spark of the First, `2026-12-09-endgame-b3-final-boss-design.md`;
- the weapons, `2026-11-18-weapons-design.md`, and the original armour evolution, `2026-11-15-celestial-ascent-design.md`.

## Where C sits
| Part | Contents |
|---|---|
| A, B1–B3 | boss overhaul, difficulty, Ascension tiers, the Trial, the final boss (done; `feature/bosses-2` at `cc1c8410`, 1912 tests, preview13) |
| **C (this spec)** | **stages IV and V for all gear, set bonuses 2.0, a perk choice per stage, core sockets** |
| D | the 3D arsenal (3D models for every weapon stage, bows, crossbows, shields, relics) |
| E | the port pass into all 21 targets, then 2.0.0 |

C is one spec built in two parts on `feature/bosses-2` (§6.6):
- **C1 "Stages IV–V":** the stages, their costs and look, and set bonuses 2.0. It ends with preview14.
- **C2 "Builds":** perks, sockets, the station's tabs and the bench with a build. It ends with preview15.

## Decisions taken with the user
1. **Which gear:** all five sets (Titan, Imperial, Stellar, Void, Ascendant) and all 15 weapons go to stage V. Every set stays playable at the top, and the B2a tier bench measures every boss row up to stage V.
2. **Costs:** stage IV costs Ascension Splitters of the set's own bosses. Stage V costs one Spark of the First and one Trial Star per piece. Trial Stars are limited (first win per rush and tier: 4 rushes × 5 tiers = at most 20 per player), so a player can bring at most about 20 pieces to stage V and chooses which.
3. **Perk choice:** at every stage-up (II, III, IV, V) the player chooses 1 of 2 perks for that piece, so a piece has 4 choices. Re-choosing costs coins at the station. Pieces already at II or III choose their missing perks at the station for free.
4. **Perk pools:** each item kind has its own perk pairs, the same in every set: helmet, chestplate, leggings, boots, sword, battleaxe and multitool. That makes 56 perks. A set's identity comes from its set bonuses and from the sockets' boss powers.
5. **Sockets:** a socket holds an Ascension Splitter. Each of the 11 bosses gives its own power, one on armour and another on a weapon. Stage III opens 1 socket, IV a second and V a third.
6. **Set bonuses:** a new small bonus with 2 pieces of a set, so mixing sets pays. The full set gains one new, visible ability at set stage IV and another at V. The linear formulas that would reach 0 at stage V are recast.
7. **Look:** armour gets new model parts for IV and V, as II and III have today, and a glow in the set's colour at V. Weapons get new 2D sprites for IV and V; D replaces them with 3D.
8. **Build parts:** two parts, C1 and C2, each with its own plan and preview jar.
9. **Fairness** (B1's rule, carried forward): stages, perks and sockets never make a boss tougher. The gear score keeps scoring every item at stage I without perks or sockets. The challenge stays with the Ascension tiers.

## 1. Stages IV and V (C1)

### 1.1 Resonance
- The thresholds become 600 (II), 1800 (III), **4000 (IV)** and **8000 (V)**. A piece still needs full resonance for its next stage before the station takes it.
- What a kill is worth is unchanged (`ArmorStages.worth`): a boss gives half its effective maximum health to everyone at the fight. A First Ascendant kill gives up to 2100, and a boss at a high Ascension tier gives far more than at tier I. Each new stage takes roughly 2–4 strong boss fights.
- The Resonance enchantment's +25 % per level applies as before.

### 1.2 Costs and stations
**Stage IV** is done at the set's own station: 2 Ascension Splitters of the set's bosses, plus the set's core. The two splitters may be any mix of the listed bosses.

| Set | Station (slots) | Splitters from | Plus |
|---|---|---|---|
| Titan | Titan Forge (2) | the titan of the piece's element. The titan multitool takes any titan's. | 2 cores of the piece's element (the multitool: any core) |
| Imperial | Imperial Forge (3) | Sentinel Construct or Ender Colossus | Colossus Core + 3 Imperial Plating |
| Stellar | Sky Altar (2, night sky) | Astral Seraph, Nebula Leviathan or Sun Herald | Star Core |
| Void | Void Infuser (2) | Void Sovereign | Primordial Core |
| Ascendant | Ascension Altar (3) | First Ascendant | Primordial Core + Star Core |

**Stage V** is done at the **Ascension Altar** for every set: 1 Spark of the First + 1 Trial Star + one set material.
- The altar has 3 slots, and it is where the First Ascendant is summoned. The Titan Forge, Sky Altar and Void Infuser have only 2 slots, which a stage V recipe cannot fit.

| Set | Set material for V |
|---|---|
| Titan | 2 cores of the piece's element (the multitool: any) |
| Imperial | Colossus Core |
| Stellar | Star Core |
| Void | Primordial Core |
| Ascendant | Dragon Heart |

Weapons follow their set, as today: titan swords and battleaxes take cores and splitters of their own element.

### 1.3 Fixed values per stage
These grow as before, from the `STAGE` component in the attribute handlers, never baked into the stack.

| Stage | Armour, per piece | Weapons |
|---|---|---|
| II | +1 armour, +0.5 toughness | +1 damage |
| III | +2 armour, +1 toughness, +0.05 knockback resistance | +2 damage |
| **IV** | **+3 armour, +1.5 toughness, +0.10 knockback resistance** | **+3 damage** |
| **V** | **+4 armour, +2 toughness, +0.15 knockback resistance** | **+4 damage** |

- The multitool's mining speed keeps growing by 1 per stage.
- The weapon abilities' value rows (`WeaponAbilities`) get entries for IV and V. Each row continues its step; cooldowns shrink, and each has a floor. The design values:
  - Frost: 60/80/100/**120/140** ticks.
  - Ender: range 6/8/10/**12/14**, cooldown 160/140/120/**100/85**.
  - Star damage: 4/6/8/**10/12**.
  - Void: pierce 20/30/40/**45/50** % (50 % is the cap), heal 5/8/12/**14/16** %.
  - Ore radius: 5/7/9/**10/11**.
  - The plan may tune IV/V against the bench (§6.4) but keeps every row rising.

### 1.4 Existing saves
- Pieces at stages I–III keep their stage, resonance and look and can simply continue to IV.
- The `STAGE` codec's range grows from 1–3 to 1–5, and old values read unchanged.
- Upgrading a piece into the next set (`Empire.upgrade` and its kind) resets it to stage I, as today. For C2's additions see §4.4.

### 1.5 Fairness
- The gear score (`GearScore`) keeps scoring a stage-I copy of every item (`ArmorStages.asFirstStage`). Stage bonuses never count. From C2 on, the copy also drops perks and sockets.
- Set attribute bonuses count, as B1 decided: the full set's bonuses and the new 2-piece bonuses.
- The tier bench goal (B2a) turns from "recorded" into "checked" now that a stage V exists (§6.4).

### 1.6 Look
**Armour:** each of the five armour geos gets `stage4_*` and `stage5_*` bones that grow in like today's `stage2_*`/`stage3_*`. Examples: bigger shoulder plates, crown points, wing roots. `StageBones` learns the two new prefixes.
- At stage V, parts of the armour glow in the set's colour (a full-bright layer).
- The art scripts keep stages I–III byte-identical. Every other asset (other armour, every boss) is proven byte-identical, as B3b proved its art changes.

**Weapons:** 30 new sprites (`<id>_4`, `<id>_5`) and the titan weapons' gem layers for IV and V. The model overrides go up to stage 5.

### 1.7 Display
- The numerals I–V come from one helper instead of the hard-coded "II/III". This covers:
  - the tooltip (`ArmorStages.tooltip`);
  - the station's "evolved" message (`StationBlockEntity`);
  - the set-stage lang keys `tooltip.celestialascent.set_stage.<set>.<2..5>`.
- The station shows what the next stage costs.
- JEI: the stage IV recipes in the set stations' categories, the stage V recipes in the Ascension Altar's category.
- The tooltips and JEI info of the Ascension Splitter, Trial Star and Spark of the First say what they are used for. "Once Evolution 2.0 arrives" goes away.
- Codex (EN/DE): the "Armor Evolution" chapter and the weapons chapter's evolution section cover:
  - stages IV and V, their costs and the Ascension Altar;
  - the 2-piece bonuses;
  - the new set abilities.

## 2. Set bonuses 2.0 (C1)

### 2.1 The 2-piece bonus
It applies with 2 or more pieces of a set. A player wearing 2 Imperial and 2 Void pieces gets both sets' 2-piece bonuses; a full set has its 2-piece bonus too.

| Set | 2-piece bonus |
|---|---|
| Titan | the elements of the worn titan pieces at level I (frost walk, water breathing, speed, fire resistance), today full-set only |
| Imperial | +0.5 entity reach and +0.5 block reach |
| Stellar | slow falling while sneaking in the air |
| Void | immune to Darkness |
| Ascendant | +4 health |

### 2.2 The new full-set abilities
The set stage is still the lowest stage among the four pieces. The new abilities are drawn with the 2.0 effect geometry (sheets, volumes, beams, bolts), not with particles. Keys use the existing H/G ability keys (`AbilityKey` 0/1), on the key each set has free.

| Set | Set stage IV | Set stage V |
|---|---|---|
| Titan | **Titan Stride:** while sprinting, each jump's landing sends a small shockwave of the worn elements (2 damage and each element's effect, 3 blocks, at most once a second) | **Primal Force** (G): a strike of all worn elements around you: ice ring, wave, lightning, lava burst (8 damage, 6 blocks, cooldown 45 s) |
| Imperial | **Afterimage:** a blink leaves an Ender image for 3 s that monsters target instead of you | **Imperial Command** (G): 2 allied sentinel constructs fight at your side for 20 s (cooldown 90 s) |
| Stellar | **Daylight Stars:** the falling stars strike attackers by day too, at half the night's rate | **Supernova** (H) *(made precise: H, because the Stellar set's G is its night-vision toggle)*: a ring of starlight, 6 damage within 6 blocks, blinding monsters for 3 s (cooldown 40 s) |
| Void | **Void Rift:** the dash leaves a rift for 2 s that pulls monsters in | **Void Shroud:** instead of dying you become intangible for 3 s and heal 30 % of your health, once every 5 minutes |
| Ascendant | **Crown:** allied players within 8 blocks deal +10 % damage | **Four Seals:** four realm seals orbit you, like the First Ascendant's. Each absorbs one hit and recharges in 30 s. |

**Limits against bosses:**
- Bosses are not fooled by the Afterimage, and are not pulled by the Void Rift or blinded by the Supernova. The damage of every ability hits them normally.
- The allied constructs don't count as players for group health. They hit bosses with their own small damage.
- The Four Seals absorb a hit only up to the one-shot cap a boss's hit already has.

### 2.3 Formulas recast
- Cooldowns shrink by a percentage per set stage instead of fixed ticks, with a floor:
  - Imperial blink: 100 → 80 → 64 → 51 → 41 ticks;
  - Void dash: 80 → 64 → 51 → 41 → 33 ticks, still above its 12 ticks of invulnerability.
- Ranges keep growing evenly.
- No value of any set ability reaches 0 or turns negative at stage V. Tests pin every value at each stage.

### 2.4 Gear score
- The 2-piece bonuses' attributes count like the full set's (B1).
- The stage IV/V abilities are not attributes, and the gear score does not see them.

## 3. Perks (C2)

### 3.1 Rules
- At every stage-up (II, III, IV, V) the player chooses 1 of the 2 perks of that stage at the station. Pair A is mostly attack or active, B mostly defence or utility. Higher stages bring stronger perks.
- A perk acts only while its piece is worn (armour) or held in the main hand (weapons and multitool).
- **Re-choosing** a stage's perk costs coins at the station, paid as the mod's other coin costs are paid. Per perk:
  - stage II: 1 Titan Aster (1,000);
  - stage III: 5 Titan Asters;
  - stage IV: 1 Ender Aster (10,000);
  - stage V: 5 Ender Asters.
- **Existing pieces** at II or III choose their missing perks at the station for free. Until then they work as today.
- **The gear score** does not count perks (§1.5).

### 3.2 The 56 perks
| Piece | Stage | A | B |
|---|---|---|---|
| **Helmet** | II | Hunter's Sight: monsters you look at glow for 5 s | Clear Head: blindness and nausea last half as long |
| | III | Headhunter: +10 % critical damage | Vigilance: −25 % damage from projectiles from behind |
| | IV | Weak Spot: +10 % damage against targets under 30 % health | Iron Will: +4 armour while under 30 % health |
| | V | Focus: every 5th hit on the same target deals +50 % | Presence of Mind: after a heavy hit (over 20 % of your health), Resistance II for 2 s (every 30 s at most) |
| **Chestplate** | II | Battle Lust: Strength I for 5 s after a kill | Padding: +2 health |
| | III | Lifesteal: 3 % of melee damage heals you | Bulwark: −25 % knockback from bosses |
| | IV | Bloodrush: +5 % damage per kill in the last 10 s (at most 3) | Second Skin: every 20 s a barrier that absorbs 4 damage |
| | V | Titan Heart: +10 % damage while above 80 % health | Unbending: +4 health; heavy hits (over 30 % of your health) −15 % |
| **Leggings** | II | Charge: +10 % sprint speed | Steadfast: +0.1 knockback resistance |
| | III | Breakthrough: sprinting pushes small monsters aside | Endurance: hunger drains 25 % slower |
| | IV | Nimble: +10 % speed for 3 s after taking a hit | Rock: −15 % damage while sneaking |
| | V | Hunting Fever: +15 % speed while a boss fights nearby | Roots: no knockback and +2 armour while sneaking |
| **Boots** | II | Light Foot: +0.5 step height | Soft Landing: −50 % fall damage |
| | III | Spring: jump 1 block higher | Sure Footing: no sliding on ice, no slowdown in soul sand or cobwebs |
| | IV | Stomper: landing from 4+ blocks damages monsters nearby | Featherfall: no fall damage up to 8 blocks |
| | V | Double Jump: one jump in the air (every 3 s) | Air Step: hover briefly past an edge |
| **Sword** | II | Edge: +5 % damage | Flow: +5 % attack speed |
| | III | Keen Edge: +15 % critical damage | Bleed: hits make the target bleed for 3 s |
| | IV | Execution: +20 % against targets under 25 % health (bosses: +10 %) | Scythe: the sweep attack covers 50 % more area |
| | V | Star Blade: every 4th hit sends a blade wave 6 blocks forward | Soul Harvest: kills heal 2 hearts |
| **Battleaxe** | II | Heft: +5 % damage | Shieldbreaker: shields stay disabled longer |
| | III | Cleaver: ignores 10 % of armour | Concussion: hits slow for 1 s |
| | IV | Quake: critical hits release a small shockwave | Armourbreaker: −2 armour on the target for 5 s (stacks up to 3 times) |
| | V | Executioner's Axe: fully charged blows +25 % | Whirlwind: sneak + attack makes a spin attack (every 6 s) |
| **Multitool** | II | Efficiency: +15 % mining speed | Fortune's Favour: +1 luck |
| | III | Long Reach: +1 block mining reach | Smelting: ores drop smelted |
| | IV | Tunneler: 3×3 mining while sneaking | Lumberjack: fells whole trees |
| | V | Vein Finder: mines whole ore veins (up to 16 blocks) | Magnet: drops and XP fly to you |

Names are working titles. The plan writes the final EN/DE names into LangGen.

### 3.3 Limits against bosses
- No perk undoes a boss mechanic:
  - warning zones, the bound sky, "Grounded" and the one-shot cap all apply as before;
  - Double Jump and Air Step do nothing where the sky is bound (the Zenith before the break), and they never lift a Grounded player;
  - Hunter's Sight's glow and Concussion's slow do not touch bosses' own state beyond what vanilla effects already do to them.
- Percentage damage bonuses from perks and sockets add up to at most **+30 % against a boss**. Healing from lifesteal (perks and sockets together) is at most **5 % of the damage dealt to a boss**.

## 4. Core sockets (C2)

### 4.1 Rules
- Stage III opens 1 socket, IV a second and V a third.
- **Inserting:** at the station, an Ascension Splitter goes into a free socket and is consumed into it.
- **Removing:** at the station, the splitter comes back intact, for 1 Ender Aster (10,000) per splitter.
- Armour powers act from every worn piece. Weapon powers act only from the item in the main hand.
- **Stacking:** the same boss's power counts at most **3 times** across all worn and held gear. Further copies do nothing. The tooltip marks them.
- The perks' limits against bosses (§3.3) cover sockets too.
- **The gear score** does not count sockets (§1.5).
- **The tooltip** shows the sockets as coloured stones in their boss's colour, with each power's line. The model does not change; D may add it.

### 4.2 The 11 boss powers (per socket)
| Boss | On armour | On a weapon |
|---|---|---|
| Frost Titan | attackers are slowed for 1 s | hits slow for 2 s |
| Tide Titan | in water or rain, ½ heart of healing every 10 s | hits push back with a small wave |
| Storm Titan | +5 % speed | 10 % chance of a lightning strike |
| Magma Titan | attackers burn for 2 s | hits set the target on fire for 3 s |
| Sentinel Construct | +1 armour, +0.5 toughness | ignores 5 % of armour |
| Ender Colossus | 10 % chance to dodge a projectile with a short teleport | +0.5 reach |
| Astral Seraph | −15 % fall damage | +10 % against flying monsters |
| Nebula Leviathan | 5 % chance to dodge a melee hit in a burst of mist | hits blind briefly (not bosses) |
| Sun Herald | in daylight, ½ heart of healing every 8 s | +10 % against undead |
| Void Sovereign | +2 health | 2 % lifesteal |
| First Ascendant | a little of everything: +1 armour, +1 health, +3 % speed | +5 % damage |

### 4.3 Against bosses
- Bosses are not slowed, blinded or pushed by socket powers. Their own knockback and poise rules apply.
- Fire, lightning and damage bonuses hit them within §3.3's caps.

### 4.4 Upgrading into the next set
When a piece is upgraded into the next set and falls back to stage I (as today), its socketed splitters come back to the player and its perks are cleared. Nothing is lost. The splitters go into the inventory, or drop at the player's feet if the inventory is full.

## 5. The station, data, Codex and JEI (C2)

### 5.1 The station's tabs
Every station gets three tabs:
- **Evolve:** as today. The stage-up waits until the player has chosen one of the two perks of the new stage in the tab.
- **Perks:** the four stages of the piece in the input slot.
  - Each stage shows its two options; the chosen one is highlighted, and stages not yet reached are greyed out.
  - A "Re-choose" button shows its coin cost (§3.1).
- **Sockets:** 1–3 slots for splitters. A "Remove" button shows its coin cost (§4.1).

Perks and sockets can be edited at any station of the piece's own set and at the Ascension Altar. The server decides everything; the screen sends only button presses through the menu (no new payload where the menu's buttons suffice).

### 5.2 Data
- Two new persistent, synced data components on gear:
  - `celestialascent:perks`, one choice (A, B or none) per stage II–V;
  - `celestialascent:sockets`, up to 3 boss ids.
- Their effects come from event handlers and the attribute handler, never baked into the stack.
- The gear score's stage-I copy drops both (§1.5).

### 5.3 Codex and JEI
- **Codex (EN/DE):** new sections "Perks" (every perk per piece, re-choosing and its costs) and "Sockets" (the 11 powers, stacking, removing, the boss limits).
- **JEI:** a "Sockets" category (each splitter with its armour and weapon power) and info pages for the perks.

## 6. Technology, tests, build parts

### 6.1 Packages
- **`evolution/`** (C1) takes the stage logic out of `ArmorStages`, which already has 383 lines:
  - stage and resonance, the thresholds, `MAX_STAGE` 5;
  - the costs per set and stage;
  - the fixed values per stage;
  - the numerals.
  - `ArmorStages` keeps the armour-specific parts or delegates.
- **Set abilities:**
  - The new IV/V abilities go into each set's ability class (`TitanAbilities`, `ImperialAbilities`, `StellarAbilities`, `VoidAbilities`, `AscendantAbilities`).
  - `ArmorSets` gains the 2-piece hook next to the full-set dispatch.
- **`evolution/perk/`** (C2): one file per item kind (7 files) and a registry. Perks use the same kind of hooks as `ArmorAbility` (tick, hurt, attack, unequip, plus mining hooks for the multitool).
- **`evolution/socket/`** (C2): the 11 powers and the stacking count.
- **One shared dispatch:** a worn or held item's perks and socket powers are collected once per event, so each perk or power needs no listener of its own.

### 6.2 Tests (GameTests unless stated)
**C1:**
- resonance to IV and V and the station refusing a piece without full resonance;
- every stage IV recipe at its set station and every stage V recipe at the Ascension Altar, including the titan element rules and wrong splitters refused;
- the fixed values at IV and V for armour and weapons, and the weapon ability rows rising with their floors;
- every 2-piece bonus, including two mixed sets at once;
- each of the 10 new set abilities, including their limits against bosses;
- every recast formula at every stage (nothing at or below its floor);
- the gear score unchanged by stages IV/V;
- old saves' pieces at stage II and III read and evolve on;
- the numerals in tooltip, message and lang;
- an art proof that stages I–III and all other assets stay byte-identical.

**C2:**
- one test per perk (56);
- one per boss power on armour and on a weapon (22);
- the stacking cap of 3;
- the caps against bosses (+30 % damage, 5 % healing);
- Double Jump and Air Step under the bound sky and while Grounded;
- choosing, re-choosing and their costs; existing pieces' free choice;
- inserting and removing splitters with their costs;
- an upgrade into the next set returning the splitters and clearing the perks;
- the gear score unchanged by perks and sockets;
- the station refusing edits at the wrong set's station.

### 6.3 Showcase and gallery
- **C1:** every set at IV and V (front and back, in daylight and at night for the glow), the 10 new abilities, the weapons' new sprites, and the Codex pages EN/DE.
- **C2:** the station's three tabs EN/DE, a few perks and powers in action (Star Blade's wave, Double Jump, lightning, fire), and the Codex and JEI pages.
- Each part adds a gallery section at the end of the gallery.

### 6.4 The bench
**The tier bench (B2a)** checks its goal from C1 on: with gear at the tier's stage (tier V: stage V), a tier V fight lasts at most **×1.5** its tier I fight, for all 11 bosses (Standard, solo).
- *(Made precise)* Rows whose reference gear has no stages (the four titans' netherite) use the Titan set and titan weapons at the tier's stage from tier II on, the gear their own drops build.
- The existing STRETCH check (a tier's fight grows at most ×1.15 of what its health grows) keeps passing.
- *(Made precise)* A new floor: a tier V fight lasts at least as long as its tier I fight (ratio ≥ 1.0). Evolved gear makes a tier V fight shorter, but never easier than tier I.
- If the goal is missed, the stage IV/V values (§1.3, §2.2) are tuned, not the bosses.

**C2 re-measures** with a fixed reference build:
- for each piece, the A perks;
- one socket set per row, its own bosses' splitters where the row's set has them, else the First Ascendant's.
- Both the goal and the floor must hold.

**The B1 bench** (tier I, stage I gear) is unaffected: stage I gear has no perks or sockets.

### 6.5 Notes for D and E
- **D:** it replaces the weapons' 2D sprites of every stage with 3D models, and may give sockets a look on the model.
- **E (the port pass):**
  - the new components;
  - the station menu's tabs;
  - the full-bright glow layer per GeckoLib version;
  - `AbilityKey` stays 0/1 (H/G).

### 6.6 Build parts
| Part | Contents | Ends with |
|---|---|---|
| **C1 "Stages IV–V"** | §1, §2, the C1 tests, the tier bench goal and floor, the C1 showcase and gallery section | three full suite runs in a row, then **preview14** |
| **C2 "Builds"** | §3, §4, §5, the C2 tests, the re-measured bench, the C2 showcase and gallery section | three full suite runs in a row, then **preview15** |

Each part gets its own plan, written after this spec is approved (C2's after C1 is done), and is executed task by task with a review after each task, as B3 was.

## Out of scope for C
- 3D models of weapons and tools, bows, crossbows, shields and relics (D).
- New armour sets or new weapon kinds.
- Changing any boss's values: the bench tunes the gear.
- The port pass (E).
