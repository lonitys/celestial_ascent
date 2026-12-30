# Notes: feature/weapons (1.1.0, weapons, tools and boss counters)

Spec: `docs/superpowers/specs/2026-11-18-weapons-design.md`. Built on develop (MC 1.21.1, NeoForge 21.1.219).

## What was added where

| Area | Files |
|---|---|
| Items, tiers, recipes, stage stats | `weapons/Weapons.java` (registration, tags, station recipes, stage/Tide attribute event), `weapons/WeaponTier.java` (the stat table, a vanilla `Tier`), `weapons/WeaponKind.java` |
| Item classes | `weapons/CelestialSwordItem` (extends `SwordItem`), `CelestialBattleaxeItem` (extends `AxeItem`), `CelestialMultitoolItem` (extends `DiggerItem`), shared helpers in `CelestialWeapon` |
| Abilities | `weapons/WeaponAbilities.java` (on-hit effects, Ender Strike, falling stars, 3x3 mining, ore sense, drops into the inventory) |
| Boss counters | `weapons/BossCounters.java`; applied in `boss/CelestialBoss.hurt` before the 8% cap (`BossCounters.bossHit`) |
| Enchantments | `weapons/Enchants.java` (keys, datagen bootstrap, Stage Breaker/Starward/Resonance logic, book trades); JSON in `src/generated/.../enchantment/` |
| Oil, potion | `weapons/Consumables.java` (oil item + component, steadfast effect, 2 potions, brewing, expiry tick) |
| Ultimates | `boss/BossAttack.ultimate()`, `CelestialBoss.dealingUltimate()` / `asUltimate(...)`; the 10 ultimates are marked in the boss classes |
| Evolution | `armor/ArmorStages.java` now handles weapons too (`setOf`, `resonate`, `resonateHeld`, weapon evolution recipes, tooltip) |
| Loot books | `boss/BossDrops.Book`, `datagen/EntityLootGen.book`, JEI `SummonCategory` |
| Client | `client/WeaponsClient.java` (stage item property, element tint, oil tooltip), `client/WeaponShowcase.java` (dev showcase), `client/GuideScreen` (contents rows shrink for 13 chapters) |
| Datagen | `datagen/DataGen` (DatapackBuiltinEntriesProvider for enchantments; its lookup now feeds loot, recipes and tags), `WeaponTagGen` (entity + enchantment tags), `ItemTagGen`, `BlockTagGen`, `ItemModelGen.weapons()`, `RecipeGen` (oil), `LangGen`/`LangGenDe` |
| Codex, JEI | `guide/GuideChapters` (chapter `weapons`, `*.weak` tips), `compat/jei/CelestialJeiPlugin` (info pages) |
| Art | `tools/art/gen_weapons.py` (45 sprites + 6 titan gem layers + oil + effect icon), preview `tools/art/preview/weapons.png`. Since 2.0 `tools/art/weapons3d` draws the weapons and their icons; `gen_weapons.py` keeps the oil and the effect icon |
| Tests | `test/WeaponTests.java` (14), `JeiDataTests.bossDropsMatchLootTables` knows the books |

## Loader-specific code (for the ports)

Keep these in mind; everything else is vanilla API.

- **Registration:** `CAReg.MOB_EFFECTS`, `CAReg.POTIONS` (DeferredRegister), components via `CAReg.COMPONENTS.registerComponentType`.
- **Events** (`@EventBusSubscriber`): `ItemAttributeModifierEvent` (Weapons), `LivingIncomingDamageEvent` (WeaponAbilities, BossCounters, Enchants, Consumables), `LivingDamageEvent.Post`, `CriticalHitEvent`, `BlockEvent.BreakEvent`, `BlockDropsEvent` (WeaponAbilities), `RegisterBrewingRecipesEvent`, `PlayerTickEvent.Post` (Consumables), `FMLCommonSetupEvent` (recipes), client: `FMLClientSetupEvent`, `RegisterColorHandlersEvent.Item`, `ItemTooltipEvent`, `RenderGuiEvent.Post` (showcase caption).
- **Void armor pierce** uses NeoForge 21.1's `DamageContainer` (`addReductionModifier(Reduction.ARMOR, ...)`). Forge/older NeoForge have no damage container: scale the armor part yourself (e.g. `LivingHurtEvent` + `CombatRules`), or move that share of the damage to an armor-bypassing source.
- **Multitool tool actions:** `canPerformAction(ItemStack, ItemAbility)` with `ItemAbilities.DEFAULT_*_ACTIONS` (Forge: `ToolAction`/`ToolActions`). `useOn` delegates to the netherite axe and shovel.
- **Battleaxe shield disabling** comes from `AxeItem` (NeoForge's default `canDisableShield`).
- **`Enchants.displayBook`** uses `CommonHooks.resolveLookup` to reach client registries for JEI displays.
- **Datagen:** `DatapackBuiltinEntriesProvider` (Forge has the same class name in `net.minecraftforge.common.data`).
- **Version-sensitive vanilla:** data-driven enchantments (1.21+; 1.20.x needs `Enchantment` subclasses), `Registry.getHolder` (1.21.2+: `get`), `EntityTypePredicate.of(TagKey)` (1.21.2+ takes a HolderGetter), item `Tier`/`SwordItem`/`DiggerItem` (1.21.2+ replaced by `ToolMaterial` and item properties), `ItemProperties` for the stage override (1.21.4+ uses item model definitions with `range_dispatch`), `Potion(String, ...)` name.

## Gotchas found

- New mock players can't be hurt for their first 60 ticks (`spawnInvulnerableTime`); damage tests must wait or they pass with zeros.
- A boss with AI scales its health by every mock player within 64 blocks, including other tests' players; measure multipliers on a NoAI boss.
- GameTest positions are reused between batches; clear the area before ray tests.
- The GameTest run now passes `--world world` (build.gradle) so it no longer overwrites `run/devworld`.
- Weapon sprite parts are flat 16x layers; the 1.0.1 zero-thickness-plane fix (develop 46145da, cherry-picked) does not apply to them.
- The tooltip shows total damage: attribute modifiers are built from the totals with `Item.BASE_ATTACK_DAMAGE_ID`; stages replace that modifier.
- Showcase (`client/WeaponShowcase`): ability shots print what was measured in a caption drawn below mid-screen; GUI layers stack upwards in z, so anything drawn at the top in `RenderGuiEvent.Post` hides behind the boss bars and the stage banner's edge glow.
- Armor stands seen from the side show a held sprite face-on only with the arm rotated about x alone (`RightArm:[-145f,0f,0f]`); a y rotation turns the sprite edge-on.
- Zombies burn in the showcase's daylight; ability shots use husks so any fire comes from the weapon.
- Steadfast potions use visible effect instances (otherwise the potion loses the effect colour) and hide the swirls with `EffectParticleModificationEvent`.
- New showcase shots: `weapons_*`, `hud_ability_*`, `hud_oil_applied`, `hud_steadfast*`, `hud_enchantments`, `tooltips_*`, `jei_weapon_*`, `jei_info_{weapons,oil,steadfast}`, `jei_brewing_steadfast`, `jei_oil_recipe`, `jei_summon_books`, `jei_trades_relic_books`, `codex_weapons*`; gallery 29-33.
- `tools/art/build_all.py` now skips animated textures (`*.png.mcmeta`) in the 16x16 check (the star portal strip failed it on develop).
