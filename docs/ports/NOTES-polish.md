# Notes: fix/polish (1.1.0, before release)

These fixes were made on develop (MC 1.21.1, NeoForge 21.1.219) and came up while porting. Carry them into the
version branches. All paths are under `src/main/java/com/celestialascent/` unless they say otherwise.

## 1. ProjectE EMC exploits

**Problem:** ProjectE logged 16 of our items as "EMC Exploit". Each one had a fixed EMC value higher than its
crafting recipe costs:
- the four sigils (worth 150,000, made from 14,000 to 45,000 EMC of ingredients);
- Celestial Oil, the Star Compass, the Abyssal Beacon, Ascension Pearls and the Primordial Core;
- the codex, the quest board and the shop stall;
- the Titan Forge, Sky Altar, Void Infuser and Ascension Altar.

Station-made armor and weapons also had fixed values. ProjectE could not check those, because it does not know our
stations.

**Fix:** only things that are found or dropped keep a fixed value. Everything crafted, brewed or made at a station
has none, and ProjectE works its value out from the recipe. ProjectE reads crafting and brewing recipes by itself. The
station recipes are now written into our custom-conversion file as conversions.

| File | Change |
|---|---|
| `compat/Emc.java` | `VALUES` now holds only found and dropped items. New `stationConversions()`: one conversion for every station recipe example whose result is a different item (evolution and re-infusion are skipped). When an ingredient accepts several items (the titan multitool's "any core"), each of them gets its own conversion. |
| `datagen/EmcGen.java` | Writes `values.before` (the fixed values) and `groups.stations.conversions` (sorted). Datagen fires no common setup, so EmcGen calls the six station recipe builders itself. `json()` is public so the test can use it. |
| `abyss/Abyss`, `armor/ArmorStages`, `empire/Empire`, `stars/Stars`, `titans/Titans`, `weapons/Weapons` | `recipes()` is now `public`, because EmcGen calls it. |
| `titans/Titans`, `empire/Empire`, `stars/Stars`, `abyss/Abyss`, `weapons/Weapons`, `weapons/Consumables`, `economy/Economy`, `guide/Guide` | In `init()`, removed the fixed values of everything crafted or station-made: sigils, armor, weapons, stations, oil, compass, beacon, pearl, primordial core, star core, starstone bricks, bank counter, shop stall, quest board, titan anvil and codex. Kept: titan shard and cores, dragon heart, imperial plating, ender gear, colossus core, imperial seal, stardust, starstone, starlit starstone, star crystal, void essence, void heart, abyssal stone and the coins. |
| `stars/Stars` | `DORMANT_STAR_CORE` goes from 20M to 40M. Charging at the Sky Altar consumes nothing else, so a Star Core is worth its dormant core, and this keeps the Star Core at its old 40M. |
| `weapons/Consumables` | The brewing mixes are now a list (`MIXES`, record `Mix`), used by both the brewing event and the test. |
| `compat/ProjectECompat` | Armor repair now reads the piece's value from ProjectE (`IEMCProxy.INSTANCE.getValue(ItemLike)`, by reflection), because `Emc.VALUES` no longer has armor. Same shape as forge-1.20.1: public `available()`, `value()`, `emc()`, `setEmc()`, `repair(player)`, and a `sync` that skips players without a connection. |
| `guide/GuideChapters` | ProjectE chapter, paragraph `emc` (EN and DE). It used to say "an Ascendant Chestplate 1.6 billion". It now quotes a boss drop (a Titan Shard is worth 250,000 EMC) and says crafted items are worth what goes into them. It fits on page 1 in both languages. |
| `test/EmcTests.java` (new, 4 tests) | `craftingNeverCreatesEmc`: takes our fixed values plus ProjectE 1.1.0's values for the vanilla items we use (`VANILLA`), and works them through every crafting recipe (from the recipe manager), every station recipe example and every brewing mix, the same way ProjectE does. It fails if any output is worth more than its inputs, if an ingredient has no value, or if one of our items ends up without EMC (except the world-only blocks and ores in `NO_EMC`). It logs all derived values. `brewingMixesAreRegistered`. `emcDataIsUpToDate`: the committed `pe_custom_conversions/celestialascent.json` equals `EmcGen.json()`. `projectEAgreesAndRepairs`: runs only when ProjectE is loaded. It checks that ProjectE's own value for every item of ours equals the derived one, and tests the repair on a player that never joins. |
| `src/generated/.../pe_custom_conversions/celestialascent.json`, lang files | Regenerated. |

**Verified:**
- 76/76 GameTests pass.
- With ProjectE 1.1.0 in `run/mods`:
  - ProjectE loads the `stations` group and logs no exploit for our items. It still logs its own 3 vanilla ones (gold nuggets, iron nuggets, andesite).
  - ProjectE's values equal ours for all 84 of our items and potions, checked both in its `pregenerated_emc.json` and by `projectEAgreesAndRepairs`.
  - The repair test passes.
  - The ProjectE jar comes from the user's CurseForge instance. It is not on a maven we use.
- With ProjectE loaded, 42 mock-player tests fail with "Payload projecte:sync_world_transmutations may not be sent to the client". This happened before the fix too, and it is not our code.

Some values now (ProjectE computes the same):

| Item | EMC |
|---|---|
| Sigils | 13,952 to 45,380 |
| Celestial Oil | 125,384 |
| Steadfast potion | 83,342 |
| Helmets: Titan / Imperial / Stellar / Void / Ascendant | 3.1M / 11.1M / 63.9M / 110.3M / 251.8M |
| Ascendant chestplate | 467M |
| Primordial Core | 21.5M |
| Titan Forge | 558,835 |
| Sky Altar | 2.5M |
| Ascension Altar | 106M |

**For the ports:**
- Only develop and **forge-1.20.1** keep ProjectE. The other branches only need the `recipes()` visibility and `Consumables.MIXES`, and even those are optional.
- forge-1.20.1 needs the whole fix, plus these changes:
  - Its EmcGen writes ProjectE 1.0.1's format. Write the station conversions in that format.
  - Rebuild `EmcTests.VANILLA` from ProjectE 1.0.1's values. To get them, set `usePregenerated = true` in `config/ProjectE/mapping.toml`, start a server, and read `config/ProjectE/pregenerated_emc.json`.
  - `ForgeTests.projectEEmcRepair` reads the titan chestplate's value with `Emc.of(...)`. That value no longer exists, so read ProjectE's value instead (`ProjectECompat.value`).

**Not fixed (outside this task):**
- Villager trades are not recipes, and some of them sell items for coins worth less EMC. For example, at the Relic Dealer, 1 Ender Aster (320,000 EMC) buys 2 Imperial Plating (3M), and 1 Star Aster (3.2M) buys 8 Stardust (6.4M).
- With ProjectE, players can transmute coins and buy those items. The trades' uses and restocks limit how much they gain.

## 2. Sky Altar: the condition line covered the title

**Problem:** `StationScreen` drew the unmet condition right-aligned on the title row. "Needs the open night sky" is
127 px wide and the German line was 167 px, so both covered "Sky Altar".

**Fix:** the line moves to the free corner below the output. That corner lies right of the lowest material slot
(x 86 to 168). The text is centred and wrapped, and its last line sits on the inventory label's line (y 63 and 72).
Nothing else is in that corner; the faint star glyph above it ends at y 62.

| File | Change |
|---|---|
| `client/StationScreen.java` | New `drawCondition(...)`: wraps the text to the corner's width with `font.split`, centres each line and puts the bottom line at `inventoryLabelY`. |
| `datagen/LangGenDe.java` | `gui.celestialascent.needs_night_sky` changes from "Braucht den offenen Nachthimmel" to "Braucht freien Nachthimmel", because the old text needs three lines there. The EN text is unchanged and wraps as "Needs the open" / "night sky". |
| `tools/art/wave2/gen_guis.py` | `station(..., text_corner=True)` for the Sky Altar keeps that corner free of specks. The mock draws the text where the screen does. Only `textures/gui/sky_altar.png` changes; the other station textures come out byte-identical. |
| `client/Showcase.java` | The GUI steps now share `openGui(...)`. Two new shots:<br>- `gui_sky_altar_de` switches the client to German for the shot, and the next step switches back to the previous language.<br>- `gui_sky_altar_night` shows the altar at night, where the line is gone.<br>The existing `gui_sky_altar` shot (daytime) shows the English line. The tour now waits while resources reload (`mc.getOverlay() != null`). |

**Verified:**
- I looked at the screenshots `ca_gui_sky_altar.png` (EN), `ca_gui_sky_altar_de.png` (DE) and `ca_gui_sky_altar_night.png`.
- I also checked `ca_codex_projecte.png` in EN and DE.

**For the ports:**
- `StationScreen` and the art use the vanilla GUI API, so they are the same on every branch.
- Copy `sky_altar.png`, the screen change and the DE lang line, then run datagen.
- The Showcase steps use `Minecraft.reloadResourcePacks` and `LanguageManager.setSelected`, which exist in 1.20.x and 1.21.x.

## 3. GameTest clean-up (the test part of port/forge-1.20.1 5672d65, plus more)

**Problems:**
- A boss test that passes leaves its boss and its survival mock player behind. The boss keeps fighting while the next batch runs on the same ground.
- The Storm Titan starts a thunderstorm when it changes stage. The weather cycle is off in GameTest worlds, so the storm never ends. On Forge 1.20.x, where the test world is saved, it even lasts into later runs. The rain makes `weaknessResistanceAndCap`'s "neutral" Tide hit wet (+2), and the test fails on every later run.
- `titanKillRecordsProgressAndOwnedLoot`: the titan scales its health by the players within 64 blocks on its first tick, and the test counts them again at tick 5. When parallel tests add mock players in between, the counts differ. NeoForge 1.21.5 and Forge 1.21.3 saw 3, then 7.

| File | Change |
|---|---|
| `test/CoreTests.java` | `cleanUp(h, boss, player)`: calls `boss.discard()` and `PlayerList.remove(player)`, then clears the weather. `clearWeather(level)`: clear weather, and sets the rain and thunder levels to 0 so the rain stops at once instead of fading out. |
| `test/BossAiTests.java` | `fight(...)` and `ultimate(...)` call `cleanUp` after their checks, as in 5672d65. |
| `test/WeaponTests.java` | `cleanUp` is also called in three tests 5672d65 did not have, because the 1.20.1 branch has no 1.1.0 yet: `stageBreakerWindow` (its boss has AI), `starwardReducesBossDamage`, and `steadfastOnlyAgainstUltimates` (its forced ultimate would keep running). `weaknessResistanceAndCap` starts with `clearWeather`. |
| `test/GameTestWorld.java` (new) | On `ServerStartedEvent` of a `GameTestServer`, it clears the weather, so every run starts under a clear sky. Vanilla 1.21.1 already does this. On Forge 1.20.x, add the line to the existing `GameTestWorld.started`. |
| `test/TitanTests.java` | `titanKillRecordsProgressAndOwnedLoot` gets `batch = "titan_kill"`, so it runs alone. On 1.21.5+, give it its own test environment instead. |

**Verified:** I ran the full suite 3 times in a row after all of this. Every run was green (76/76).

**For the ports:**
- 1.20.1 already has the BossAiTests part.
- Every branch needs `clearWeather`, the cleanup calls in WeaponTests, the weakness-test line, the start-of-run weather and the separate titan batch.

## 4. Event handler names (safety for Forge)

Forge's EventBus collides when two `@SubscribeEvent` methods in the same package have the same name and the same
event. On develop, the client package had two such pairs. They now have distinct names:

| Before | After |
|---|---|
| `ClientSetup.renderers(RegisterRenderers)` and `ContentClient.renderers(RegisterRenderers)` | `ClientSetup.blockEntityRenderers`, `ContentClient.entityRenderers` |
| `ClientSetup.GameEvents.tick(ClientTickEvent.Post)` and `Showcase.tick(ClientTickEvent.Post)` | `ClientSetup.GameEvents.abilityKeys`, `Showcase.showcaseTick` |

I scanned every package and found no other duplicate. `core` has two methods named `register`, but they handle
different events (DebugCommands and Net). When a port adds a handler, keep its name unique within the package.
