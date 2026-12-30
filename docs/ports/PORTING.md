# Porting Celestial Ascent to other Minecraft versions

**Goal:** the same mod (same features, art, ids and texts) on every target below, for NeoForge and Forge.

**Reference:** branch `develop` in `C:\modwork\celestial_ascent`.
- MC 1.21.1, NeoForge 21.1.219, GeckoLib 4.9.3, JEI 19.39 API.
- 141 Java files, 58 GameTests.
- Never modify `develop` or the main worktree. The one exception: you copy your release jar into `release/curseforge/files/` there.

## Targets

Each target has its own branch and its own worktree: `C:\modwork\ca_ports\<loader>-<mc>`.
- The loader versions in the table were the newest stable builds on 2026-11-17. Check for a newer stable build when you start.
- Compile against the version you pick, and use it as the lower bound of the dependency range.

| Branch | MC | Loader | GeckoLib | Java | Ported from |
|---|---|---|---|---|---|
| port/neoforge-1.20.4 | 1.20.4 | NeoForge 20.4.x (newest stable) | 4.4.4 | 17 | develop |
| port/forge-1.20.4 | 1.20.4 | Forge 49.2.13 | 4.4.4 | 17 | port/neoforge-1.20.4 |
| port/forge-1.20.1 | 1.20.1 | Forge 47.4.28 (recommended) | newest 4.x for forge-1.20.1 | 17 | port/forge-1.20.4 |
| port/forge-1.21.1 | 1.21.1 | Forge 52.1.20 | 4.9.3 | 21 | develop |
| port/neoforge-1.21.3 | 1.21.3 | NeoForge 21.3.100 | 4.7.3 | 21 | develop |
| port/forge-1.21.3 | 1.21.3 | Forge 53.1.16 | 4.7.3 | 21 | forge-1.21.1 + neoforge-1.21.3 |
| port/neoforge-1.21.4 | 1.21.4 | NeoForge 21.4.161 | 4.8.5 | 21 | neoforge-1.21.3 |
| port/forge-1.21.4 | 1.21.4 | Forge 54.1.22 | 4.8.5 | 21 | forge-1.21.3 + neoforge-1.21.4 |
| port/neoforge-1.21.5 | 1.21.5 | NeoForge 21.5.101 | 5.1.0 | 21 | neoforge-1.21.4 |
| port/forge-1.21.5 | 1.21.5 | Forge 55.1.18 | 5.1.0 | 21 | forge-1.21.4 + neoforge-1.21.5 |
| port/neoforge-1.21.8 | 1.21.8 | NeoForge 21.8.57 | 5.2.2 | 21 | neoforge-1.21.5 |
| port/forge-1.21.8 | 1.21.8 | Forge 58.1.26 | 5.2.2 | 21 | forge-1.21.5 + neoforge-1.21.8 |
| port/neoforge-1.21.10 | 1.21.10 | NeoForge 21.10.64 | 5.3-alpha-3 | 21 | neoforge-1.21.8 |
| port/forge-1.21.10 | 1.21.10 | Forge 60.1.18 | 5.3-alpha-3 | 21 | forge-1.21.8 + neoforge-1.21.10 |
| port/neoforge-1.21.11 | 1.21.11 | NeoForge 21.11.48 | 5.4.5 | 21 | neoforge-1.21.10 |
| port/forge-1.21.11 | 1.21.11 | Forge 61.2.4 | 5.4.5 | 21 | forge-1.21.10 + neoforge-1.21.11 |
| port/neoforge-26.1.2 | 26.1.2 | NeoForge 26.1.2.x | 5.5.2 | 25 | neoforge-1.21.11 |
| port/forge-26.1.2 | 26.1.2 | Forge 64.1.5 | 5.5.2 | 25 | forge-1.21.11 + neoforge-26.1.2 |
| port/neoforge-26.2 | 26.2 | NeoForge 26.2.0.x | 5.5.6 | 25 | neoforge-26.1.2 |
| port/forge-26.2 | 26.2 | Forge 65.1.5 | 5.5.6 | 25 | forge-26.1.2 + neoforge-26.2 |

**Ported from "A + B"** (Forge ports after 1.21.1):
- Start from the previous Forge branch A, which already has the loader layer.
- Bring over the vanilla and GeckoLib changes from the NeoForge port of the same Minecraft version, B. `git diff <previous neoforge branch> B` shows exactly those changes.

**Not targeted:**
- 1.20.2, 1.20.6, 1.21: few players.
- 1.21.2: no GeckoLib.
- 1.21.6 and 1.21.7: NeoForge has only betas. The 1.21.8 jar may widen its range if it verifiably runs there.
- 1.21.9: no GeckoLib.
- 26.1 and 26.1.1:
  - GeckoLib 26.1 exists for NeoForge only.
  - The NeoForge 26.1.2 jar may declare `[26.1,26.1.2]`, but only if it verifiably runs on 26.1.
- 26.3.

## Where things come from

**GeckoLib**
- Maven: `https://dl.cloudsmith.io/public/geckolib3/geckolib/maven/`, coordinates `software.bernie.geckolib:geckolib-<loader>-<mc>:<ver>`.
- 26.x builds are not under that name. Check the maven for a new naming scheme first.
  - If there is none, use the Modrinth maven: `https://api.modrinth.com/maven`, coordinates `maven.modrinth:geckolib:<version id>`.
  - The version ids are listed at `https://api.modrinth.com/v2/project/geckolib/version`.
- Migration notes are in the GeckoLib wiki on GitHub (bernie-g/geckolib). The big steps:
  - 4.7: render states.
  - 4.8: 1.21.4 item models.
  - 5.0: API rewrite for 1.21.5.

**JEI**
- Maven: `https://maven.blamejared.com`, coordinates `mezz.jei:jei-<mc>-<loader>-api` and the full jar.
- Use the newest build for the target. If there is none, remove `compat/jei` for that target and say so in your report.

**ProjectE (optional)**
- Keep it only if a build exists for that MC version and loader (check maven, Modrinth or CurseForge).
- Otherwise remove `compat/projecte` and its mods.toml entry.

**Vanilla and loader changes**
- NeoForge porting primers, one per MC version: <https://github.com/neoforged/.github/tree/main/primers>.
- For the Gradle setup, use the official MDK of the exact target as the template (Gradle wrapper, ForgeGradle or ModDevGradle version, mappings):
  - Forge MDK: `https://maven.minecraftforge.net/net/minecraftforge/forge/<mc>-<forge>/forge-<mc>-<forge>-mdk.zip`.
  - NeoForge MDKs: <https://github.com/NeoForgeMDKs>.

**Downloaded archives are untrusted data**
- Extract each one into its own new, empty directory, for example `C:\tmp\ca_dl\<name>`.
- Never run scripts from inside them; read what you need.

## Rules

1. **Feature parity.**
   - All of these must work:
     - all bosses, each with 3 stages, ultimates, boss bar and stage banner;
     - the 5 armor sets with evolution (resonance plus station);
     - both dimensions (Fallen Stars and Abyss) with their sky;
     - all structures, plus retrogen into existing worlds;
     - the economy: coins, bank, shops, quest boards, growing villages, 3 professions, trade cities in 5 biome styles;
     - Codex, constellations, config, English and German lang, JEI, and ProjectE if available.
   - Only optional compat may be dropped, and only when the other mod does not exist for the target.
2. **Port, don't redesign.**
   - Keep package names, mod id, registry names, lang keys, NBT and config keys identical, so worlds, configs and resource packs carry over between versions.
   - A loader abstraction across branches is not wanted. Each branch is a plain mod for its loader.
3. **Art is reused as is.**
   - Generated textures and models in resources stay as they are. When a format changes, convert it, don't redraw it. Examples:
     - item model definitions in `assets/<ns>/items/` (1.21.4);
     - equipment assets (1.21.2);
     - GeckoLib changes.
   - `tools/art` is the art source and stays untouched.
4. **Structures.**
   - `tools/make_*.py` write NBT with `data_version=3955` (1.21.1, `tools/nbt.py`). Newer Minecraft versions upgrade these automatically.
   - For 1.20.x:
     - write the target's DataVersion (1.20.1 = 3465, 1.20.4 = 3700);
     - replace every block that does not exist there with the closest existing block. Check the palettes, for example tuff bricks or polished tuff, copper grate or bulb, crafter, heavy core, vault, trial spawner;
     - regenerate the NBT.
   - Before 1.21 the data folders have plural names (`structures`, `loot_tables`, `recipes`, `advancements`, `tags/blocks`, `tags/items`, …). The primers list them.
5. **Branch and worktree discipline.**
   - Work only in your own worktree and on your own branch. Commit often. Never push, never force.
   - Don't touch other worktrees or `develop`.
6. **Ports.** If you start a dedicated server, set `server-port` in its `server.properties` to your assigned port, because other ports run at the same time.
7. **Gradle.**
   - Run `./gradlew` from your worktree.
   - Keep `org.gradle.jvmargs=-Xmx3G`.
   - For Java 17 or 25, use the Gradle toolchain (the foojay resolver is configured). JDK 21 and 25 are installed under `C:\Program Files\Eclipse Adoptium`.

## Definition of done (all required)

1. **Build.**
   - `./gradlew build` succeeds.
   - Datagen has been rerun for this version and its output committed.
2. **GameTests.**
   - Every test from develop's `test/` package is ported and passes.
   - If the GameTest framework changed (1.21.5 moved to registry/data-driven tests), adapt the harness and keep the test logic.
   - Report the count.
3. **Worldgen check on a dev server with a fresh world.**
   - `locate` every structure (13 in total):
     - Overworld: frost_shrine, storm_shrine, tide_shrine, trade_city, trade_city_desert, trade_city_savanna, trade_city_snowy, trade_city_taiga;
     - Nether: magma_shrine;
     - End: ruined_capital, star_gate;
     - Fallen Stars: seraph_sanctum, leviathan_sanctum, herald_sanctum.
   - `/place` a trade city at least once. Force-load its whole bounding box first, about ±160 blocks, as two forceload areas.
   - The log must show no errors from `celestialascent`.
   - The `celestialascent verify` debug command exists in dev (see `tools/server_check.sh`).
4. **Client.**
   - Run the showcase. Start with `./gradlew runClient -Pshowcase`; `client/Showcase.java` has the step list.
     - The save must exist in `run/saves/devworld`. A world created by the dev server works.
     - `-PshowcaseOnly=<regex>` skips shots whose names don't match, including named setup steps such as `hud_clear`. Run the full tour at least once.
   - Look at the screenshots and compare them with the 1.21.1 references in `C:\modwork\celestial_ascent\run\screenshots\`, which use the same file names.
   - At least these must look right:
     - all bosses, including their stage parts (`stage2_*` / `stage3_*` bones);
     - the 5 armor sets at stages I, II and III;
     - the HUD boss bar and the stage banner;
     - the Codex screen and the station GUIs;
     - the JEI pages;
     - a trade city;
     - the Fallen Stars and Abyss skies.
   - Fix every visual difference that vanilla's own changes don't explain.
5. **Production check.**
   - Install the real loader server with its official installer into `C:\tmp\ca_<loader>-<mc>\server`.
   - Add your jar, the matching GeckoLib and JEI.
   - Start it, `locate` structures, `summon` every boss, then stop it.
   - The log must show no errors from the mod.
   - If a script waits for "Done (", delete `logs/latest.log` before each start, or it matches the old log.
6. **Release jar.**
   - Name it `celestialascent-1.0.0+<mc>-<loader>.jar`. The mod version inside stays `1.0.0`.
   - Copy it to `C:\modwork\celestial_ascent\release\curseforge\files\`.
7. **mods.toml.** It is `META-INF/mods.toml` for Forge and NeoForge 1.20.4, and `neoforge.mods.toml` from NeoForge 20.5 on.
   - Loader range starts at the version you compiled against.
   - Minecraft range is exactly the target, or a wider range you verified.
   - GeckoLib range is `[<ver>,)`, capped below the next major.
   - JEI and ProjectE are optional.
8. **Notes.** Write `docs/ports/NOTES-<loader>-<mc>.md` on your branch: what changed, what was dropped and why, and gotchas for the next port in the chain. Commit it.
9. **Report.** Give a final report of at most 300 words:
   - status;
   - versions used;
   - test counts;
   - anything not working;
   - the jar path.

## Known gotchas (from develop)

- Station recipes must be built in `FMLCommonSetupEvent`, because `Ingredient.of` resolves items only then.
- Display entity setters and `StructureTemplate.palettes` need the access transformer (`META-INF/accesstransformer.cfg`).
- GeckoLib armor: the LEGS slot shows only leg bones.
- Retrogen:
  - `Level.getHeight` returns the world bottom for unloaded chunks, so load the chunk first.
  - New block tags do nothing until runData has run.
- Vanilla `isNight()` is true in daytime thunderstorms. We use `Stars.nightSky`, which goes by the clock.
- `run/world` is the GameTest superflat world, where structures never generate. The dev server uses `level-name=devworld`.
- Trade city:
  - The core's ground layer must be the template bottom (G=0). beard_thin adapts terrain to minY+1, so a foundation skirt digs a moat.
  - `Tpl.stamp` strips jigsaws unless `keep_jigsaws=True`.
  - `CityStructure` predicts the jigsaw start rotation with the same seeding as `GenerationContext.makeRandom`. If the target's `JigsawPlacement` draws the rotation differently, update the prediction. The `citySiteCheck` and `cityCoresHaveEverything` tests cover it.
- Debug commands (`verify`, retrogen pregen/hut) are only registered when `!FMLEnvironment.production`.
- JEI: compile against the API only, and add the full jar as `runtimeOnly` with transitive=false.

## 2.0: D1, the bows and crossbows

What is built: the spec `docs/superpowers/specs/2026-12-27-arsenal-d1-ranged-design.md`, LANE-GUIDE §3.19, BALANCE "D1". C2's notes for the ports (mixins, station packets, events) are in BALANCE, "Notes for D and E".

All of this was read from the loaders' and the mods' sources and jars on 1.21.1; nothing was built or run on another target. What is not known is said so.

### The item models

The geometry (`models/item/weapon3d/`), the textures and the icons are valid on every target and stay as they are. Only the wrappers differ, and only `datagen/ItemModelGen` writes them. A wrapper puts the body and the glow file of a state together, picks the state (`overrides`) and shows the flat icon in the inventory.

| Target | What it has | What `ItemModelGen` writes there |
|---|---|---|
| NeoForge 1.20.4, 1.21.1, 1.21.3 | `neoforge:composite`, `neoforge:separate_transforms`, named render types, `neoforge_data` | the same as on 1.21.1 |
| Forge 1.20.1, 1.20.4, 1.21.1 | the same loaders with `forge:` ids; no `light_emission`, no `neoforge_data` | `forge:` ids, and a copy of its own of each `_glow` file with `forge_data {block_light 15, sky_light 15}` (Forge 1.21.1 reads it on faces only). Without the copy the glow follows the world's light |
| Forge 1.21.3 | the same loaders, `light_emission` works | `forge:` ids only |
| NeoForge 1.21.4 to 1.21.11 | no `separate_transforms`; `items/*.json`; from 1.21.5 `neoforge:composite` merges everything into one render type | `minecraft:select` on `display_context` (gui: the icon), else `minecraft:composite` of the body and a wrapper model with the glow as its parent and the unlit render type |
| Forge 1.21.4 to 26.2, NeoForge 26.1.2 and 26.2 | the item wrapper ignores a model's render type (Forge from 1.21.5: concluded from a patch that is missing; NeoForge 26.x: not seen) | `minecraft:composite` of body and glow: bright through `light_emission`, but shaded by direction |

- **Never put `forge_data` into the shared geometry files:** NeoForge 1.20.4 and 1.21.1 throw on it.
- **From 1.21.4** the tints belong into `items/*.json` (`tints`; the second entry is the element, as for the ports' swords). The draw and load states need `using_item`, `charge_type` and a numeric property of the mod's own for the pull, since the pull depends on the shooter's speed (`RangedLook.fullDraw`).
- **From 1.21.10** there is the display context `on_shelf`. The files have no transform for it: the wrapper needs one.
- **1.21.11** has an atlas of its own for items, with the source folder `item`. The textures lie below it.
- **The body alone is a whole weapon** at every stage, so a target that cannot draw the glow loses the glow only.
- `WeaponLookTests` reads the wrappers and picks a state as the game does. It has to follow the format.

### The melee weapons (D2)

The swords, battleaxes and multitools have the bows' kind of look since D2, by the same route, so a port needs nothing new in kind: what `ItemModelGen` writes for a bow's idle state it writes for them, at five stages, with no draw states and no property but `celestialascent:stage`. D2 changed nothing else in the game's code.

- **The flat sprites are gone,** and with them the `item/handheld` models. `textures/item/weapons/<set>_<kind>_<stage>.png` (and `_gem_` for the Titan sword and battleaxe) kept their names but are 32 by 32 icons drawn from the models now. No file was left over. A port that still has the 16 by 16 ones of 1.1.0 takes all of them from here.
- **Existing `items/*.json` of a port** (from 1.21.4) name `<id>_stage<n>` for each stage; those names are the same. What they point to has to be the wrapper of the table above.
- **Without a composite model** a target shows the body alone, which is a whole weapon at every stage. Without a model by perspective the 3D body also stands in the inventory: there is no pose for `gui` in the geometry (the icon stands there), so such a port has to add one, or show the flat icon everywhere as `item/handheld` with its two layers.
- The look of all fifteen belongs into the port's client check: `d2_sets_*` and the pictures of `d2_*` in the showcase, once at night for the glow.

### The glow

The model names the render type `celestialascent:weapon_glow` (`client/WeaponGlow`, registered in `RegisterNamedRenderTypesEvent`).

- **An unregistered render type gives no message.** The model silently takes the ordinary lit type, and the tests only read the name in the JSON. So a glowing bow **at night**, without a shader pack and with one, is part of the look of every port.
- **It overrides `RenderType.draw`** and draws the uploaded vertex buffer a second time under a pack. The signatures of `draw` and of the buffer calls differed before 1.21. The unlit shader comes from `ClientHooks.ClientEvents`; where Forge keeps its own was not looked up.
- **Which shader mod calls `draw`:**

  | Version | What it does for each mesh | What the glow gets |
  |---|---|---|
  | Iris 1.8.12 and 1.8.14-beta.1 on 1.21.1 | `type.draw(mesh)` | both passes |
  | Iris 1.8.8 on 1.21.1 and on 1.21.4, 1.8.1 on 1.21.3 | sets up the states, draws by itself | the emissive pass alone |
  | Oculus 1.8.0 on Forge 1.20.1 | the same | the emissive pass alone |
  | Iris for 1.21.5 and later | gives the mesh to a render pipeline | nothing this way |

  Seen in a client: Iris 1.8.12 and 1.8.8 on 1.21.1. The emissive pass alone glows, but by day a free-standing crystal takes on the colour of what is behind it. An untried idea for those: the second drawing in `clearRenderState`, while the buffer is still bound.
- **From 1.21.5 on** render pipelines replace a shader chosen while drawing. Glow and star sky both need another way there. Nobody has looked at it yet.

### The glow of armour and creatures

`client/GlowLayer` takes the place of GeckoLib's `AutoGlowingGeoLayer` in the renderers of armour, bosses and minions. While a shader pack is on it fills what glows with the pack's plain entity shader first, then adds 35 % of the light: GeckoLib cuts those pixels out of the texture, so the model has holes there. It needs no `draw`, so it does not matter how Iris or Oculus draw. Read in GeckoLib's jars and in the ports' sources, compiled on 1.21.1 only:

| Target | GeckoLib | What to change |
|---|---|---|
| Forge 1.21.1 | 4.9.3 | nothing |
| 1.21.3, 1.21.4 | 4.7.3, 4.8.5 | Nothing in the layer. But the getters of `GameRenderer` that `WeaponGlow` asks whether a pack is on went with 1.21.2 (GeckoLib uses `CoreShaders.RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE`), so `packAddsLight()` needs another way |
| 1.20.1, 1.20.4 | 4.8.4, 4.4.4 | `GeoAnimatable` and `Color` are in `software.bernie.geckolib.core.*`. `getRenderType(T)` takes no buffer source. `reRender` ends in four floats (r, g, b, a) instead of one colour. `getEmissiveResource` is private: use `<texture>_glowmask.png` after `getRenderType` has registered it. The layer there never asks whether the entity is invisible or outlined and never reads the render colour: an echo's tint and alpha have to be handed on |
| 1.21.5 and later | 5.x | **These ports already have a `client/GlowLayer` of their own,** which rebuilds GeckoLib 4's two textures. The merge gives an add/add conflict: keep the port's file and add the fill pass to it, with the texture its `glow(...)` returns. 5.1 and 5.2 still have `reRender`. From 5.3 on the fill is a second `buildRenderTask` (5.3) or `submitRenderTasks` (5.4 and later), in a lower order than the light, since one order keeps no order between render types. Whether a pack is on has no answer there yet |

An echo minion, an invisible wearer and an outlined boss belong to the look of every port, besides day and night.

### The star skies

`SkyRenderer` draws the star field of the Fallen Stars, the Zenith and the Trial at `RenderLevelStageEvent.Stage.AFTER_SKY`; `renderSky` only keeps vanilla's sky away. A target needs that stage after the sky pass and effects whose `renderSky` can return true. Where the stage comes before or inside the pass, a shader pack paints the nebulae as hard, flat shapes again.

### The hand

A bow drawn faster than in 20 ticks moves the first-person hand through `IClientItemExtensions.applyForgeHandTransform` (`RangedLook.HAND`), registered in `RegisterClientExtensionsEvent`. Forge 1.20.1 has no such event: there the item gives its extension in `Item.initializeClient`. Which way the other Forge versions take was not looked up. Without it only the hand is late, not the shot.

### Loading a crossbow

The mixin `CrossbowChargeMixin` changes the return value of `CrossbowItem.getChargeDuration` and calls `RangedValues.chargeDuration`. What BALANCE's C2 notes say of mixins (refmap, registration, MixinExtras, starting a real client) holds for it. Before 1.21 the method is `getChargeDuration(ItemStack)` and does not know the shooter: there a load does not get the Ascendant armour's speed, unless the port finds the shooter another way. The numbers a test expects change with it.

### Vanilla's crossbow advancements

The mixin `CrossbowShotMixin` makes `AbstractArrow.shotFromCrossbow` true for a bolt of ours (`Shot.fromCrossbow`), so "Who's the Pillager Now?", "Two Birds, One Arrow" and "Arbalistic" count it. Read from the vanilla classes of the targets:

- **Before 1.21** (seen on 1.20.4) the arrow keeps this as a flag of its own, and vanilla's `CrossbowItem.getArrow` sets it for every arrow a crossbow makes. A port whose crossbow shoots through that code needs no mixin; one that makes the arrow itself calls `setShotFromCrossbow(true)`.
- **From 1.21.3 on** the method is gone. The trigger is `killed_by_arrow`, it is given the arrow's weapon, and the three advancements ask for the item `minecraft:crossbow` in `fired_from_weapon`. There a port has to hand the trigger a vanilla crossbow for a bolt of ours, where `AbstractArrow.onHitEntity` calls it.

`ShotTests.aBoltsKillIsACrossbows` shows whether it works. "Ol' Betsy" asks for vanilla's item on every version: a known limit.

### The network

`Net`'s protocol is `"10"`. New is `celestialascent:arrow_motion`, server to client: the arrow's id (a VarInt), where it is and how it flies (three doubles each). `ArrowMotion.tracked` sends it to a client that begins to track an arrow faster than 3.9 blocks a tick on an axis. A loader without NeoForge's payload registrar sends it over its own channel, as `double_jump`. Whether newer versions still cut an arrow's motion at 3.9 was not checked; where they do not, the payload can go.

### The arrow and its damage

- **An arrow's weapon.** Before 1.20.5 an arrow does not remember what shot it. The port keeps the stack in the `Shot` and answers it in `Shot.weapon(arrow)`, the one place that asks.
- **What an arrow carries:** `shot` is saved with it (the codec's fields `power`, `full`, `extra`, `main_hand`, `sneaking`, `from`, `struck`, `landed`), `shot_stack` and `arrow_flew` are not. A target without attachments keeps them its usual way.
- **Making and shooting it.** `createProjectile`, `shootProjectile` and `shoot` of `ProjectileWeaponItem` do not exist on 1.20.x: bow and crossbow have their own code there, the crossbow's in static methods. The port has to mark each arrow (`Shot.mark`, `Shot.loose`), change its speed (`BuildEvents.arrowSpeed`), ask the Ender Arrow, and report the full shot once all arrows are in the world (`Shot.shooting`), in this order.
- **The formula.** `ShotDamage.base` turns vanilla's `ceil(speed × enchantments(base))` round. Check vanilla's own `AbstractArrow.onHitEntity` on every target. On 1.20.x Power is added to the base when the arrow is shot, and no enchantment is asked at the hit.
- **`not_a_shot`** is a loot condition in Celestial Bane's JSON, so that vanilla does not add what `ShotDamage` has counted. On 1.20.x the enchantments are Java classes and vanilla asks none of them for an arrow: there it is not needed. Bane's exclusive set is the tag `#celestialascent:exclusive_set/celestial_bane` (vanilla's damage enchantments and Power); on 1.20.x that is `checkCompatibility`.
- **The hit inside its own knockback.** `BossKnockback.taking` reads NeoForge's `damageContainers`, which no other loader and no NeoForge before 21 has. It is the one place that asks which damage a creature is taking now; Tide's push and Nail Bolt depend on it.
- **From 1.21.2 on** using an item returns another type, enchantability and repair material are data components, and a creature is hurt through `hurtServer`. The ports' swords already have this; the two item classes need it too.
- **The tests** shoot through the item and fly the arrow's real tick, so they show most of these differences by themselves. They do not see the client: the look, the hand, the glow and the mixin's client side need a real start.
