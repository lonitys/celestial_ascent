# Ruin guide (Ruins 2.0, for the R-2 agents)

How a boss ruin is built, checked and shown. The frost shrine (`tools/ruins/frost.py`) is the reference: copy it.
Spec: `docs/superpowers/specs/2026-11-29-ruins-2-design.md`.

## What a ruin is

A structure of type `celestialascent:ruin` (`ruins/RuinStructure`). Its start holds, in this order:

1. **The core** (start pool, rigid). The arena, centred on the site, its floor at the site's ground height.
2. **The skirt** (`ruins/RuinSkirtPiece`, if the JSON has `"skirt"`). It blends the land into the core and the outer buildings.
3. **Paths, buildings and the vault**, in jigsaw order:
   - paths are `terrain_matching`;
   - buildings are rigid and hang off path ends;
   - the vault is rigid and hangs off a building.

Code finds the core with `RuinStructure.core(start)`, never by name. A "surface piece" is any rigid piece that is the core or is attached to a path (`RuinStructure.surfacePiece`); the skirt and the audit only look at those. Maps and the compass point at `RuinStructure.target(start)`, the core's middle.

A ruin's own registrations (vault loot, inscriptions, arenas, showcase tour) live in `ruins/site/<Name>Site.java`, listed once in `RuinSites.ALL` (see "Parallel lanes"). Its arenas (`ruins/RuinArena`) are the fight floors the checks look at: usually one on the core, two in the ruined capital (see "More than one arena").

## Adding a ruin, step by step

1. **Copy `tools/ruins/frost.py`** to `tools/ruins/<ruin>.py` and set `SID`, `P`, `LOOT`, `BIOMES` and the materials.
2. **Build the core.**
   - Copy the old arena block for block from its `make_*.py` (see `old_arena`).
   - Its floor is the template's bottom layer (y = 0) on land; on a sky island or in a hall, the `ground_level` layer (see "`ground_level` and `fixed_y`"). Nothing over 1 block high may stand in the fight ring.
   - Give it an irregular ground disc (`footprint()`, the `EDGE` band), never a full square. Make the template wide enough that the disc never touches its sides (frost: 71 x 71 for a disc of radius 31 to 37).
   - Bake the cracking in with `age()`. Rule processors on the core read the world for each of its 25 000 entries in every chunk.
   - Put the sockets at the template's edge, facing out.
3. **Build the paths.** `path()`: terrain_matching, `terrain_steps` first in their list.
4. **Build the buildings.** Rigid, front to the north, with the door socket at y = 1. Put a ground block (y = 0) under everything that stands, since the foundation only builds under the bottom layer.
5. **Build the vault.** Rigid. It goes down from a building through a vertical socket, at least 12 blocks under that building's floor. It must fit above the world's bottom: the jigsaw drops pieces below the build height.
6. **Set up the content**, all in your ruin's own file `ruins/site/<Name>Site.java` (it exists already; see "Parallel lanes"):
   - Chests: `Tpl.chest(..., 'celestialascent:chests/ruins/<key>_vault')`. Return a `RuinLoot.Vault` from `vault()`.
   - Tablets: `Tpl.tablet(..., '<ruin>/<name>')`. Register the texts in `lore()` (`LoreEntries.ruin(...)`, then `LoreEntries.entry(...)` per tablet), in EN and DE. One tablet must name the summoning item.
   - Arenas: return them from `arenas()` (see "More than one arena").
   - Guardians: `Tpl.guardian(x, y, z, id)`. Mod minions get `Guardian:1b`; every guardian gets `PersistenceRequired`.
7. **Write the structure JSON.** Call `D.ruin_structure(SID, ..., terrain='none', skirt={...}, site={...})`.
   - Keep the old structure set's spacing and salt.
   - `D.tags`.
8. **Run `python tools/ruins/<ruin>.py`.** It writes everything, then runs `checks.run()`, which must pass.
9. **Run `./gradlew runData`** if you added lang keys, tags or loot tables (commit `src/generated` only after rebasing or merging: see "Parallel lanes").
10. **Add the per-ruin tests** in your own class `test/<Name>RuinTests.java` (copy `FrostRuinTests`; below), then run `./gradlew runGameTestServer`.
11. **Add the showcase tour:** return a `RuinSite.Tour` from your site's `tour()` (dimension, origins found with `/celestialascent ruins find`, the pieces to photograph, the boss check). Run the tour (below) and look at every shot.

## Processors and their order

| List | Processors, in this order | Notes |
|---|---|---|
| core | `foundation`, `cover` | Cracking is baked into the template. The foundation uses a big `solid_depth`: a solid base, no stilts under the arena. |
| ruin (buildings) | `rule`s, `block_rot` on `#celestialascent:ruin_fragile`, `foundation`, `cover` | `ruin_fragile` is walls, bars, chains and panes, never stairs or slabs. |
| path | `terrain_steps`, then `rule`s | `terrain_steps` must come FIRST: it pairs blocks with their template positions by index, and puts every column on the real ground (snow layers, the skirt). |
| vault | `rule`s | No foundation is needed underground. |

- **`foundation`:**
  - Builds down to the ground: `top`, then `fill`, then `bottom` rubble.
  - Where the drop is over `solid_depth`, it builds stilts every `stilt_spacing` blocks, with arches between them.
  - A column that finds no ground within `max_depth` gets only its top layer (`top_depth` blocks, at least one: `FoundationProcessor`, `Math.max(1, topDepth)`), never a hanging wall. It never gets nothing: over the void every bottom-layer column hangs one `top` block under itself. So **no foundation on any piece over the void** (see "The End and the void").
- **`cover`:**
  - `top` goes on the open tops of full blocks, `side` (vines, lichen) on their open sides, across chunk borders too.
  - `medium: water` grows kelp, seagrass and sea pickles where the world has water, waterlogged. Underwater pieces must use structure void where the sea should stay: template air makes a dry pocket.
- **`terrain_steps`:** turns a one-block climb into a stair facing up the slope. It never makes a step across a chunk border, so the result does not depend on chunk order.

## Site rules (`"site"`, `ruins/SiteRules`)

- **Search:** the core may move `search_radius` from the chunk's middle, in steps of `search_step`.
- **Under the core:** sampled within `core_radius` every `sample_step`. The 10th to 90th percentile spread must be at most `max_spread`.
- **Around it:** out to `outer_radius`, the land may rise at most `max_outer_rise` and drop at most `max_outer_drop`. That ring must hold at least one sample on a grid of `2 * sample_step`; the codec refuses it otherwise.
- **`water`:** `dry`, `shore`, `submerged` or `any`. **`level`:** `ground` or `surface`.
- **`biome_share`, `min_y`, `max_y`.**
- **`fixed_y`:** for the Nether lava sea or sky islands. The terrain is not sampled; only the biome counts.
- **`high_ground`** (R-2a fix round, the storm shrine): `{"max_below": 1, "weight": 1.5}` refuses a core whose median ground lies more than `max_below` under the median of the ring round it (out to `outer_radius`; refusal `low`), and scores the higher candidates first (`weight` per block over the ring's median). A slope passes (its ring's median is the core's); a hollow or a slope's foot does not.
- **`void`** (End islands): `{"mode": "ignore", "depth": 24, "min_solid": 0.8}`. A sample whose ground lies at the world's bottom (the void) or more than `depth` under the median of the solid ones counts as missing, not as a drop: the spread, rise and drop are taken over the solid samples, and at least `min_solid` of the core's samples must be solid (else `void` in the refusals). The default (`"mode": "drop"`) counts every sample, so a site near an island's edge reads as a cliff. See "The End and the void".
- **Frost:** search 24 / 12, core 26 / 6, spread 5, outer 44, rise 8, drop 7, dry, biome share 0.9, min_y 58.
- **Cost and caching:**
  - Each terrain sample costs about 1 ms. Each candidate first gets a coarse look from 9 samples; only the best ones get the full rating.
  - Results are cached per chunk, so world generation, structure checks and retrogen share one search.
  - Code on the server thread must never search; use `RuinStructure.prefetch` and ask again later. `retrogen/StructureSurvey` does this for maps and the compass.

## The skirt (`"skirt"`, `ruins/RuinSkirtPiece`)

`{"margin": 16, "building_margin": 12, "max_cut": 16, "max_fill": 16}` (and optionally `"no_shore": [...]`, see Water), used with `"terrain_adaptation": "none"`.

- **Steep hills:** on land rising more than about 0.7 blocks per block beyond a building's margin, some 2-block steps remain where the blend meets the hill (the land must climb what the pad and apron did not; a 1-D model of the pull shows it for every curve that keeps the land flat near the pad). Keep buildings off such slopes, or give the ruin a wider `building_margin`.

- **Footprints:** each surface piece's footprint is the set of columns its floor layer fills (the core's `ground_level` layer, a building's bottom layer). The core's is irregular.
- **How it blends:**
  - The land on a footprint is set to that piece's floor (its pad), also for a building inside the core's margin.
  - **A level apron round buildings:** within 2 blocks of a building's footprint (`BUILDING_APRON`) the land stays at its pad; its blend starts beyond and still ends by the margin. Without it the land rose two blocks within three of the frost_1 vault hall's wall on its uphill side. The core has none (its irregular edge does that job).
  - Around it, the land is pulled toward the floor over a span that grows with the height to make up. The blend's own slope stays at 0.6 blocks per block or less, up to the margin.
  - Where several footprints reach, the floor the land moves toward is their mix, each weighted by its pull over its distance squared: next to a building its own floor counts, not the core's.
  - The span wanders by up to 20 % with the angle round each footprint (an unstretched span takes at most 88 % of the margin, so it can grow too), the distance is warped by up to 1.5 blocks in the middle of the band (a smooth noise, 10-block cells), and the height is dithered (0.4 of a block) before rounding. The slope's steps meander; they no longer run round the ruin in rings.
- **What it cuts and copies:** only natural ground, the block tag `#celestialascent:skirt_ground` (soil, stone, sand, gravel and other mods' `#c:sands` and `#c:gravels`, snow, ice, terracotta, ores, netherrack, end stone; datagen in `BlockTagGen`). Never on starstone (the Fallen Stars) or abyssal stone: a ruin with a skirt that can generate where the generator's default block is not skirt ground is reported at server start (`RuinStructure.groundProblems`, `Ruins.startProblems`), like one under a ceiling.
  - Powder snow and ice are copied as snow blocks, ores as their stone. No powder snow is left right under a laid top.
  - A column whose top is anything else (a crop, a block entity, a build) is left alone.
  - Every column inside another structure's pieces is left alone (read from the chunk's structure references). The skirt cannot cut an igloo, a village or anything else.
  - A cut stops one block above a buried block that is neither natural ground nor cave air (a chest, a build, water), so that block stays covered.
  - **Caves:** a cut goes through cave air like ground, and where a cave lies right under the new top it lays two blocks of filler under it (`CAVE_LID`; never sand or gravel there: sandstone or stone), so the cave stays covered. It used to stop above the cave, which left the land up to three blocks high on a one-block lid: the bank beside frost_1's vault hall.
- **Trees:**
  - World generation places trees after structures, so the skirt rarely meets a trunk there; it leaves such a column as it is.
  - In a live world (retrogen, `/place`, tests), the whole natural tree goes with the cut: its logs and the leaves no other log holds (`RuinSkirtPiece.removeTree`). A bush's leaves on a cut column take their bush along (its log stands next to them), so no one-column bump of leaves is left.
  - Only a natural tree goes: it must hold a leaf block at distance 1 that no player placed, and have no stripped log or bark block (`*_wood`, `*_hyphae`). A palisade of logs, stripped logs, bark blocks or a player's (persistent) leaves beside it make it a build: it stays, with its column.
  - It also stays if it touches a block entity or a player-made block (`#celestialascent:retrogen_avoid`), reaches above the height cap or beyond the skirt's box plus 8 blocks (`TREE_BEYOND`: the retrogen's player-build scan reaches as far), or touches a chunk that is not loaded. Every position is checked with `hasChunkAt` before it is read, so a tree never loads or generates a chunk on the server thread.
  - Leaves that only overhang a column stay; their tree still holds them.
  - Why whole trees: a skipped trunk column would stand as a pillar in the slope, and a cut trunk would leave its crown floating.
  - **Chunk order:** in a live world the same trees go in any chunk order (every chunk of the start is loaded before placing; the determinism test plants trees across chunk borders). In world generation one exception remains: tree parts a neighbouring chunk's features put on the ground (a bush's leaves, a 2x2 trunk's edge) are there or not depending on which chunk was decorated first, so such a column may be skipped in one order and cut in the other (a bump of a column or two at most).
  - Huge mushrooms, chorus plants and mossy-cobble boulders are never taken: they have no leaves (mushrooms), players farm them (chorus) or build with them (mossy cobblestone), and the skirt cannot tell those from a build. Their columns stay as they are. World generation places chorus and mushrooms after structures; boulders come before (old-growth taigas, no ruin biome so far): put a ruin there only after checking the shots.
- **Water:**
  - Ice with water under it counts as water, never as land.
  - Columns under water are only ever filled above the water. Nothing is cut below sea level.
  - Inside the core, water over its floor stays (the tide pool needs it).
  - **Buildings never stand in water:** under a building's footprint and within 2.5 blocks of it (`SHORE_BAND`; a path's end touching the building lies in that band) the water is filled up to the building's pad with the local shore: sand in sandy biomes and on beaches, else grass over dirt, snowy under a snow layer where it is cold enough to snow. That happens even where the pad is the water's own height (a frozen lake's top), which the plain blend never fills. Open water farther out stays.
  - Not for a building that stands in the water by design (a pier, a tower in a lake): name it in the skirt's `"no_shore"` (regular expressions found in template names, e.g. `["pier", "sea_tower"]`; frost names none, so its arrival gate on a frozen lake gets its shore). Not either where the water's top lies more than a block above the pad, or the fill would be deeper than `max_fill`.
- **Ravines:** a fill reaches at most `max_fill` minus the distance to the nearest footprint, and never higher than the blend still reaches beyond the column. A ravine is plugged near the ruin and slopes down along itself, a block per block at most, never a free-standing plug.
- **No snow blocks near walls:** within 6 blocks of a footprint no snow block stays on top, also where the land keeps its height: snowy grass with a snow layer instead (dirt below). In the `ice_spikes` biome the band is 12 blocks (`SNOW_FREE_ICE_SPIKES`): its big spikes are wider and lean, and one reached the frost_2 vault hall's wall from 7 blocks. Vanilla's ice spikes start on snow blocks and grew against the frost walls.
- **Height cap:** nothing more than 6 blocks above the skirt's box changes (the retrogen's player-build scan reaches 6 over the start's box).
- **Core overhangs:** protected, see below. **Ceilings:** it does nothing there, see below.
- **Margins:** the largest margin counts toward the 128-block range: `max_distance_from_center + search_radius + margin <= 128`.
- **Why not vanilla's beard:** `beard_thin` falls off within about 4 blocks. It left 3-block banks at the core, dug-in buildings and the square outline. `beard_box` per piece is impossible, since terrain adaptation is set per structure.

## `ground_level` and `fixed_y`

- **`ground_level`** (structure JSON, default 0) is the core template's layer that lies at the site's height: the median ground (`level: ground`), the water's top (`level: surface`) or exactly `fixed_y`. `RuinStructure.assemble` puts that layer there, in place of the top ground block.
- **The skirt's pad is that layer too** (`RuinSkirtPiece.footprint(..., layer)`: the core's footprint is the columns its `ground_level` layer fills, at that layer's height; buildings use their bottom layer). Before R-1d it was always layer 0, so a core with `ground_level` 2 had its land blended two blocks under its floor.
- **Layers under `ground_level`** lie under the site's height: on land a basement or foundation in the ground, on a sky island the island's underside, in the Abyss the hall's floor and what is under it. They are not part of the footprint.
- **`fixed_y` lands on the `ground_level` layer**, like a sampled site height. Retrogen's height correction reads the same layer (`SiteCheck.floorOffset`).
- **Sky islands and the Abyss hall need `ground_level` > 0**, with the island or hall layers below it: an island cone 14 blocks thick under its floor is `ground_level: 14`, and `fixed_y` is the floor's height.
- **Never copy frost's `old_arena` for an island.** It drops every layer of the old template below `fy` (the old shrine's foundation under its floor), which is right on land, where the foundation processor builds down to the real ground. The old sanctums have a 14-layer island cone under their floor (`make_star_structures.py`, `sanctum()`: `depth = 14`, the cone at lines 96-110): drop it and the floor floats over the void. Keep the cone and set `ground_level` to its depth.

## What the toolkit checks (`tools/ruins/checks.py`)

- **grounded:** every block connects, face to face, to the template's bottom layer. Allow exceptions with `Tpl.allow_floating`.
- **supported:** hanging blocks (lanterns, torches, chains, carpets, snow, buttons, ladders, vines, signs, amethyst) have their support.
- **rot-safe:** applies to pieces with `block_rot`. No hanging block stands on a rot-able block, and nothing is held up only by rot-able blocks.
- **path order:** every terrain_matching list starts with `terrain_steps`.
- **gravity:** sand, gravel, concrete powder, anvils, scaffolding and dragon eggs have a block right under them. Air, water, structure void or any block 1.21 calls replaceable there lets them fall: plants, snow layers of any height, hanging roots, nether roots and sprouts (`FallingBlock.isFree` reads the replaceable flag). The bottom layer stands on the world's ground, except in a piece marked `t.over_void`. Pointed dripstone has its support (under a standing one, over a hanging one).
- **fluids:** water, lava and waterlogged blocks cannot spill:
  - nothing beside or under them is template air, a plant or a block the flow washes away: torches, flowers, saplings, crops, rails, buttons, levers, redstone, pressure plates, carpets, snow layers (always an error; waterlogged blocks and kelp are fine);
  - none touches structure void or the template's edge, where the world's block decides. A piece placed in the sea may: set `t.open_water = True`.
- **lava and fire:** no flammable block (overworld wood, leaves, wool, hay, bookshelves, ...; not crimson or warped wood) beside lava or up to 3 above it within a block: lava's random ticks light fire there.
- **over the void:** in a piece marked `t.over_void = True` (a bridge between sky islands, a debris island) the bottom layer stands on nothing: no gravity block, fluid or block that needs a block under it (a torch, a carpet, a standing lantern) on that layer.
- **jigsaws:** every jigsaw with a pool names a pool this run wrote (or one on disk); that pool or its fallback holds a jigsaw named like the target; a vertical jigsaw meets one facing the other way (`down_*` onto `up_*`).
- **core edge:** a core (an element of a start pool) keeps its bottom layer off the template's sides, except within 3 blocks of a jigsaw on that side.
- **hanging signs** hang from the block above, wall hanging signs from a block at one end of their board. They are not standing signs.

Every rule has fixtures in `tools/ruins/test_checks.py` (`python tools/ruins/test_checks.py`). Add one when you add a rule.

The builders in `shapes.py` keep decay safe: `crumble(..., y_max=)` leaves roofs whole, and `prune()` removes what decay left hanging.

## Per-ruin tests (`test/RuinChecks`, `test/<Name>RuinTests`)

Add a `RuinChecks.Case` (`Case.of(<Name>Site.SITE, vaultPool, sigil)` takes the structure, loot table and arenas from your site): structure id, vault pool, sigil inscription, loot table, and its arenas (`RuinArena`, below; one on the core: `new Case(id, pool, sigil, loot, fightFloor, ringOuter, altarAbove)`). Then add one short test per check, as the frost lines do:

- **`generates`:** pieces and their names, the main arena's altar at the site's middle and ground height, and for every arena a clear fight ring, a floor without holes and with its headroom, and the altar reachable on foot (`RuinChecks.arenaProblems`).
- **`vault`:** chambers, chests, the sigil tablet, guardians that stay.
- **`deterministic`:** two chunk orders on hilly land give the same blocks; another seed gives another layout.
- **`altarWherePredicted`:** the core's rotation matches the prediction, and the altar lands on the site's middle. The port pass relies on this.
- **`manyStarts`:** 64 seeds, assembled only, each with its vault, sigil tablet and chests.
- **`arenaRoundTrip`:**
  - Spawn the boss at its altar, then drive its arena edits: stage changes and forced attacks.
  - The edits must happen, and the arena must be identical once the boss is gone.
  - Give it its own batch.
- **Spots:** every test that places blocks uses its own spot, 500 blocks apart, inside your ruin's coordinate band ("Parallel lanes"). It calls `RuinChecks.restore` before and after, `keepLoaded` (an expiring ticket) instead of forcing chunks, and `RuinChecks.hold(h, area)` (the base's `FailedTestCleanup.holdGround`) for the area it places a ruin or spawns a mob in, so the base's cleanup keeps its guardians and bosses as its own (see "Merging the Bosses 2.0 base").
- **Batches:** `ruins_<key>` and `ruins_<key>_arena` (each boss's arena round trip in its own batch), never another ruin's.

## More than one arena (the ruined capital)

A ruin may hold several fight floors: the capital's Sentinel Construct fights on the core, its Ender Colossus in the throne hall, a piece of its own. Declare each as a `ruins.RuinArena`:

| Field | Meaning |
|---|---|
| `name` | what the checks call it ("core", "throne hall") |
| `piece` | null for the core, else a regular expression the arena piece's template name contains (`"throne_hall"`); the first matching piece of the start |
| `altar` | what the arena is measured from: `RuinArena.BOSS_ALTAR` (titan and summoning altars), the Empty Throne (`s -> s.getBlock() instanceof ThroneBlock`), a pylon |
| `fightFloor`, `ringOuter` | the floor's radius and the fight ring's outer radius round the altar |
| `altarAbove` | how far the altar stands above the fight floor |
| `headroom` | how high the ring must be clear and the floor open: 14 under the sky, the inner height in a roofed hall |

- **What checks them:** `RuinChecks.generates` runs `arenaProblems` on every arena (ring clear, no holes, 90 % of the floor open up to its headroom, the altar reachable on foot from the ring's edge within the arena's piece); `RuinAudit.audit(level, start, arenas)` counts each ring's blocks for the showcase and `/celestialascent ruins find` and names the arena; `RuinChecks.arenaRoundTrip(h, case, arena, ...)` drives one boss's arena edits on its own arena.
- **The main arena** is the core's (`Case.main()`): its altar lands on the site's middle at the site's ground height (`altarWherePredicted`), and maps and the compass point at the core's middle (`RuinStructure.target`). An arena in another piece has its own floor height: the jigsaw decides it, nothing else.
- Keep a hall's walls beyond its `ringOuter`, and its roof above the boss's tallest arena edit (the Colossus's crystal pillars).
- The synthetic two-arena test: `RuinTests.everyArenaOfARuinIsChecked` (a made-up core and a roofed hall with the throne, at another height; a pillar in the hall's ring is found and named).

## Parallel lanes (R-2)

Three lanes build the remaining ruins at once: **A** tide, storm, magma; **B** the ruined capital and the Abyss citadel; **C** the star gate and the three sanctums. Each lane works in its own worktree and branch; they are merged one after another.

- **Your own files.** Every ruin has its registrations in `ruins/site/<Name>Site.java` (vault, lore, arenas, tour), already listed once in `RuinSites.ALL`; its tests in `test/<Name>RuinTests.java`; its generator in `tools/ruins/<ruin>.py`. Never edit a shared list: `RuinLoot.ALL`, `guide.LoreEntries` and `client.RuinTour.TOURS` are made from `RuinSites.ALL`, and no ruin is added there. A shared file you must touch (the guide, `checks.py`) gets a short, separate hunk.
- **Coordinate bands** for the tests (X; Z 12000 as frost's; spots 500 apart inside your band). Frost uses 12000 to 14800, the shared skirt tests 15000 to 20000, the surveys and retrogen 30000 to 31500.

| Lane | Ruin | X band |
|---|---|---|
| A | tide | 40000 to 42000 |
| A | storm | 42500 to 44500 |
| A | magma | 45000 to 47000 |
| B | ruined capital | 50000 to 53500 |
| B | Abyss citadel | 54000 to 57500 |
| C | star gate | 60000 to 61500 |
| C | Seraph sanctum | 62000 to 63500 |
| C | Leviathan sanctum | 64000 to 65500 |
| C | Herald sanctum | 66000 to 67500 |

- **Batch names** are unique per ruin: `ruins_<key>`, `ruins_<key>_arena`.
- **Generated data:** run `./gradlew runData` to test, but commit `src/generated` (lang files, loot tables, tags) only after rebasing onto or merging the latest base, then run it again: every lane's lang keys land in the same two generated files, and a regenerated file merges cleanly where a hand-merged one does not.
- **What the GameTests cannot see:** the per-ruin GameTests run in the flat overworld test level. The Nether's lava sea, the End's void, the Fallen Stars' islands and the ceilings of the Nether and the Abyss are not there, so they are checked only in the shots (the tour runs in the real dimension: `RuinSite.Tour.dimension`). A test may use the real Nether or End level of the test server (`SkirtTests.skirtAndStepsDoNothingUnderACeiling` does), but its terrain is generated, not made for the test.
- **Showcase lock:** one tour at a time across all lanes (see the lock below).

## Dev world, showcase and benches

- **Real-terrain world:** `bash tools/devworld/prepare.sh` makes `run/saves/devworld`, seed 1448277976, from the committed `tools/devworld/level.dat`.
  - `--server <name>`: a dev server world.
  - `--fresh`: only new land, for benches.
  - The GameTest server writes a flat level.dat over the world it opens. Never run tests in the showcase world.
- **Tour:** `./gradlew runClient -Pshowcase -PshowcaseOnly="ruin_.*"` (one ruin: `"ruin_<key>_.*"`). Shots go to `run/screenshots/ca_ruin_*`. Back them up; the next run overwrites them.
- **Lock** (`C:/modwork/ca_feature/.showcase.lock`):
  - Take it with mkdir, retrying every 60 s.
  - Write `owner.txt` = exactly `<lane> YYYY-MM-DD HH:MM:SS`.
  - It is stale only if that line parses strictly and is over 90 minutes old.
  - Release it with `rm -rf`, also on failure, and only your own.
- **Dev server commands** (`/celestialascent ruins ...`): `find`, `place`, `stats`, `bench` (chunk generation), `sitebench`, `placebench` (`[piece]`: 1 times the skirt), `mapbench`, `profile` (the land along four lines from a piece) and `heights <x0> <z0> <x1> <z1>` (a grid of the land's heights: where a bank or a pit is). `sitebench <id> <x> <z> <cells> rules <json>` rates the cells of any structure's set with the site rules you give (a ruin not converted yet), and every `sitebench` counts the cells another set's exclusion zone takes. In another dimension: `execute in minecraft:the_end run celestialascent ruins sitebench ...`.

## Dimensions with a ceiling (magma in the Nether, the Abyss citadel)

- The surface heightmap is the roof there. So no `"skirt"`, no `terrain_matching` paths and no `terrain_steps`.
- They would do nothing anyway: the skirt and the steps skip such dimensions and log an error. At server start every ruin that can generate in such a dimension and has a skirt or terrain matching pieces is logged as an error (`RuinStructure.ceilingProblems`).
- Use `site.fixed_y` (the lava sea: 31; the Abyss: the hall's floor, 0 to 40, see "The Abyss") and connect rigid pieces with rigid causeways or stairs (rigid onto rigid joins jigsaw to jigsaw, no projection).
- Set foundation depths on purpose (see the do-nots).
- **Finding the lava sea (R-2a, `site.open`):** with `fixed_y` nothing is sampled, so a ruin could land in the netherrack round the sea and carve its floor out of rock. `"open": {"above": 8, "core_share": 0.85, "outer_share": 0.5}` reads the generator's own column (`getBaseColumn`: the noise's lava and rock, not the roof the heightmaps see) and wants the block at `fixed_y` a fluid or air with `above` blocks of air over it on that share of the core's samples and of the ring's out to `outer_radius` (refusal `closed`; the most open candidate wins). The magma shrine uses it; it costs a column per sample (cached per search).
- **Lava springs (R-2a, `seal_springs`):** the Nether's springs (fluid springs, placed after surface structures) pour from the ceiling onto the floor below; the first magma tour had lava puddles in two of three arenas. `celestialascent:seal_springs` (`ruins/SealSpringsProcessor`) turns every lava source with air beside or under it over the piece's columns into `plug` (netherrack) and flowing lava into air; it needs the springs placed first, so the magma shrine's structure step is `top_layer_modification`. With a `margin` it also seals round the piece; a ruin widens such a piece's box by its margin (`SealSpringsProcessor.widen`, called in `RuinStructure`), so the piece is placed in every chunk the margin reaches (a chunk only the margin reached was never sealed). It counts the piece's own blocks as they will stand: lava its own cut opens is sealed too.
- **The tour under a ceiling (R-2a):** `client.RuinTour` keeps its overhead cameras 40 blocks over the altar there (`CEILING_UP`) and finds the ground for its edge and hall cameras downward from above the altar (`surfaceY`): the heightmaps read the roof.

## Water (tide)

- **Cover:** `cover` with `medium: water` grows kelp, seagrass and sea pickles where the world has water.
- **The sea stays where the template has structure void.** Template air makes a dry pocket.
- **Dry rooms** (a vault under the sea bed, an air-filled shrine) need a complete shell: no structure void in their walls, floor or ceiling, or they flood once the water updates. Mark pieces placed in the sea `t.open_water = True`; `checks.py` then accepts water at their edges, but water next to template air still fails.
- **No waterlogging from the sea (R-2a, `"liquid_settings": "ignore_waterlogging"`):** with vanilla's default every waterloggable template block placed where the world has water is waterlogged: a chest, a lantern or a slab of a sealed vault that the jigsaw put out in the sea pours that water into the rooms (the first tide tour found its vault flooded). A ruin whose dry rooms can lie in water sets it in its structure JSON (`D.ruin_structure(..., liquid_settings='ignore_waterlogging')`); `RuinPlacer.assemble` uses it too. Cover placed in water is waterlogged all the same.
- **Site:** `water: shore` (25 to 75 % of the core's samples under water) or `submerged` (at least 90 %). `level: ground` puts the floor on the sea bed, `level: surface` on the water's top.
- **Retrogen (fixed in R-1c):** the height correction (`SiteCheck.evaluate`) measures a ruin in water as its site rule does (`level: ground` reads the sea bed through the water, `SiteCheck.groundY(..., throughWater)`), and keeps its floor offset (`SiteCheck.floorOffset`). It used to lift a water core to the water's top. A water ruin without a skirt still gets no terrain blending in retrogen.
- **The skirt** only fills above water and never cuts below sea level: on a shore it blends the land side.
- **Paths:** `terrain_steps` looks through air, plants, snow and tree parts, not water, so a terrain matching path over water lies on the water's surface, floating. Keep terrain matching paths on land. Over water use rigid causeways or piers: their foundation builds through the water to the sea bed (stilts deeper than `solid_depth`, only the top layer deeper than `max_depth`).
- **Piers (R-2a, tide):** a shore ruin cannot know which of its paths will cross the sea. `celestialascent:piers` (`ruins/PierProcessor`), right after `terrain_steps` in a path's list, builds piers under a terrain matching path wherever its layer lies on water: pillars along its edges every `spacing` blocks down to the bed, arches between them, one block of deck under the inner columns (only the deck where the bed is deeper than `max_depth`). On land it does nothing. The tide's paths (`tools/ruins/tide.py`, `piers()`) use it: the path lies flush on the water's top as a causeway.

## Converting a structure: keep the old templates

- Never delete the old one-piece template and pool of a structure you convert. Worlds from before the update finish their starts with them in chunks generated later.
- `tools/make_shrines.py`: add the key to `MIGRATED` (`{'frost'}` now; R-2a adds `tide`, `storm`, `magma`). It then writes only the old template and pool, and `tools/ruins` writes the structure, its set and tags.
- `tools/make_capital.py` and `tools/make_star_structures.py` have the same switch (`MIGRATED = set()`): add `ruined_capital`, or `star_gate`, `seraph_sanctum`, `leviathan_sanctum`, `herald_sanctum`.
- Keep the structure's id and its set's spacing, separation and salt (the same grid as before).
- **New starts get new pool ids.** The one-piece generators keep writing their legacy pool and template for old worlds, migrated or not (`LEGACY_POOLS` in `make_shrines.py`, `make_capital.py`, `make_star_structures.py`: `shrines/<key>`, `empire/capital`, `stars/<name>`). The ruin script's pools go under `ruins/<key>/` (`ruins/capital/core`, `ruins/star_gate/core`, ...), never a legacy id: the two scripts would overwrite each other's file. `checks.py` refuses a legacy id.
  - Old starts saved before the update do not need any pool: their pieces are saved with them and name the legacy template (`empire/ruined_capital`, `stars/star_gate`), which stays.
  - New starts use the new structure JSON's `start_pool` (`ruins/<key>/core`) and the pools its jigsaws name.
  - `make_capital.py` writes only `empire/capital` (the legacy pool) once `ruined_capital` is in its `MIGRATED`; `make_star_structures.py` writes only the four `stars/<name>` pools and templates for migrated names. Neither writes the structure, set or tags then.
- **Changelog item (2.0):** "Boss ruins generated before this update stay as they were. One that was only partly generated finishes in its old look, without its terrain beard in chunks generated after the update." (An old start loads with the new structure definition, whose terrain adaptation is `none`.)

## Core overhangs

- Columns the core's template occupies above its bottom layer only (arches, bridges, island rims, overhanging roofs) are protected: the skirt leaves them alone entirely (`Footprint.builtAbove` without `filled`). Before R-1c the cut deleted such blocks where the land under them stood over the floor.
- The land under an overhang stays as it was. If it could reach into the overhang, give the column a bottom-layer block (then it is part of the footprint) or build the overhang higher.
- Buildings are placed after the skirt, so it never cuts their overhangs (eaves); it only levels their pads.

## Gravity blocks and fluids

`checks.py` catches both now (see the checks above). Tide is sand-heavy: put sand on solid blocks or on the bottom layer, never over air or void.

## Lava (magma)

- **Lava follows the water rules:** structure void keeps the lava sea, template air makes a pocket (a dry room in the lava, which needs a closed shell like a dry room under the sea), and `t.open_water = True` works for lava too (`checks.py` treats every fluid alike).
- **The cover processor has no lava medium:** nothing grows in lava. Give magma's lists no `medium`; decorate with blocks in the template (magma blocks, basalt, crying obsidian).
- **No flammable block near lava** (`checks.py`: wood, leaves, wool, hay within a block of lava, up to 3 above it): its random ticks light fire. Nether wood (crimson, warped) does not burn.

## Overlap and spacing

- A structure set has one `exclusion_zone` (frost uses it for villages, 8 chunks), and **only one of two sets may name the other**: vanilla checks a zone by asking whether the other set places a start nearby (`hasStructureChunkInRange`), which checks the other set's own zone, which asks the first set again, without end (a stack overflow at world generation).
- **Star gate and ruined capital** (both in the outer End's highlands and midlands): the star gate's set has `exclusion_zone: {other_set: celestialascent:ruined_capital, chunk_count: 8}` (the newer structure gives way; `make_star_structures.py STAR_GATE_EXCLUSION`, and `tools/ruins/star_gate.py` must pass the same zone to `D.structure_set` once the gate is migrated). Why 8:
  - The zone is measured between start chunks (Chebyshev), so two starts lie at least 9 chunks (144 blocks) apart along one axis.
  - Each core may move `search_radius` (at most 24 planned) from its start chunk's middle, so their middles stay at least 144 - 2 x 24 = 96 blocks apart.
  - The capital's pieces should reach at most about 56 blocks from its core's middle and the star gate's at most about 40 (96 together). Plan the R-2 layouts within that, or raise the zone (it may go up to 16).
  - The cost: every capital start chunk (all of the grid, whether a capital stands there or not: the zone does not know the biome or the site) takes the star gates within 8 chunks of it, about (2 x 8 + 1)^2 / 28^2 = 37 % of the star gate cells. Measured: 85 of 243 (35 %; `sitebench star_gate` counts them, see "The End and the void"). 10 chunks would take 56 %.
- Ruin sets that share biomes or meet at their edges need one: frost (frozen peaks, snowy slopes, grove) and storm (jagged and stony peaks) meet on the peaks. **Storm needs `exclusion=('celestialascent:frost_shrine', 6)`** in `D.structure_set` (frost's own zone is taken by villages, and only one side may name the other).
- **A second set to keep away from (R-2a, `"avoid"`):** a structure set has one exclusion zone. A ruin's structure JSON may list more: `"avoid": [{"set": "minecraft:villages", "chunks": 8}]` (`D.ruin_structure(..., avoid=[('minecraft:villages', 8)])`, `RuinStructure.Avoid`). No start where one of that set's random spread starts lies within the chunks and the biome at its middle lets one of its structures stand (a village cell in the sea or on a peak does not count; vanilla's zone takes every cell). Storm uses it for villages (meadows hold them: a storm shrine was found on a village, its dirt paths floating where the skirt had cut the land). `sitebench` counts these sites as kept off. The three star gates (main, medium, compact) keep 4 chunks off `minecraft:end_cities` so (the merge's decision: the gates' one zone is the capital's, and end cities share their biomes): measured in the dev world's End (seed 1448277976, the areas above and (9000, -2000), (-4000, -9000)), 110 of 405 cells (27.2 %) had a gate before, 94 (23.2 %, accepted: the Star Compass finds them) after, main and medium 35 then 31 of them (31.8 %, 33.0 %); no end city's box overlaps a gate's, and 1 gate of the 94 (a compact one, at (2984, -5256)) has an end city's box within 16 blocks of its own, the same single gate within 64 blocks (measured by generating both, a temporary probe of the merge; sitebench does not measure boxes).
- **By box (`"box_margin"`, the merge):** `{"set": "minecraft:end_cities", "chunks": 12, "box_margin": 16}` (`D.ruin_structure(..., avoid=[('minecraft:end_cities', 12, 16)])`) measures between the boxes instead: every start of that set within the chunks is generated as vanilla generates it (its own biome and terrain checks), and the ruin keeps off if its box comes within the margin of the ruin's assembled box (that verdict is worked out with the chunk's cached site search, `RuinStructure.found`, which maps and the Star Compass prefetch off the server thread; the jigsaw in `findGenerationPoint` stays lazy. Measured: a prefetched structure check takes 0.01 ms per capital cell on the server thread, 10 to 16 ms per cell with a site when the pieces were built there). The ruined capital uses it against end cities: both are large, so the start-chunk rule left an end city's box overlapping 2 of 45 capitals' boxes at 4 chunks and 1 of 38 at 6. By box (the dev world's End, the three areas above): 46 of 243 cells (18.9 %; 56 without any avoid, 45 at 4 chunks, 38 at 6), no end city's box overlapping or within 16 blocks of a capital's. The master Titansmith's capital map makes up for the drop. `sitebench` assembles such a ruin to count it (`RuinStructure.avoidsAt`); `capitalKeepsItsBoxOffEndCities` checks the rule against a real end city in the test server's End.
- Igloos (snowy plains, snowy slopes, snowy taiga): frost's one zone is taken. The skirt no longer cuts other structures, but the core still places over an igloo in its footprint. If a shot shows one, measure how often it happens before adding a datapack exclusion or a site check.
- Measure the find rate with `sitebench <id> <x> <z> <cells> [biome_share]` before you change site rules. Since the R-2a fix round it also makes vanilla's own biome check at the core's centre (`Structure.isValidBiome`, which the site search does not: without it the rates were upper bounds), counts the sites the ruin's `avoid` keeps off, gives the mean distance to the nearest ruin (half the cell over the root of the share), and for a set with more than one ruin (a fallback) the share of the whole set. Since the second fix round the site search itself refuses a candidate whose middle is off the biomes (`SiteSearch.rate`) and moves on to the next one, instead of losing the cell to vanilla's check.
- **A fallback in the same set (R-2a fix rounds, storm and tide):** vanilla draws a set's structures by weight and tries the next where the drawn one finds no site (`ChunkGenerator.createStructures`). The storm and tide sets hold the full shrine (weight 19) and a compact one (weight 1, so a cell where both fit gets the full shrine 19 times in 20): the same core without wings and approach; storm's on rougher land, tide's with more reach (search radius 40) and its hall at the north gate (the whole ruin within 64). Both are in the shrine's structure tag, which the maps, the compass and the tour look up, and the site names them (`RuinSite.fallbacks`, so `RuinSites.byStructure` finds the arena, vault and inscriptions).
- Keep `max_distance_from_center + search_radius + skirt margin <= 128` (the codec refuses more).

## The End and the void (the ruined capital, the star gate, the sanctums)

Over the void the generator's ground is the world's bottom: a column with no block reads its ground as the minimum build height (0 in the End and the Fallen Stars). Everything that follows the ground follows it there.

- **No terrain matching paths over the void.** Vanilla's projection puts a terrain matching piece on the surface heightmap, which over the void is the world's bottom, and `terrain_steps` looks down through open blocks to the bottom too (`StepsProcessor.groundHeight`). A path is fine on an island only where every column of it has the island's ground under it; between islands, and at an island's edge, use rigid bridges (rigid onto rigid joins jigsaw to jigsaw, no projection).
- **No foundation on any piece over the void.** The foundation never builds nothing: a bottom-layer column without ground within `max_depth` still gets its top layer (one block at least) hanging under it. Bridges, island rims and debris islands get no `foundation` in their processor list; shape their undersides in the template. Mark them `t.over_void = True` so `checks.py` checks their bottom layer (no sand, fluid or torch standing on nothing).
- **The skirt** does nothing over the void (no ground: the column is left alone). On an End island it can blend the island's end stone (end stone is skirt ground) where the land is there; in the Fallen Stars it never can (starstone is not skirt ground; reported at server start). Shape a sky island in the template, with its underside under the `ground_level` layer (see "`ground_level` and `fixed_y`").
- **Site search on End islands:** the void's samples read as the world's bottom, so the default site rules refuse every site near an island's edge (`max_spread` for the core, `max_outer_drop` for the ring). Use `"void": {"mode": "ignore", "depth": 24, "min_solid": 0.85}` (see Site rules): void samples are left out, and at least `min_solid` of the core must stand on the island. The R-1d numbers are below.
- **R-1d numbers** (`sitebench ... rules`, the dev world's End, seed 1448277976, 3 areas of 81 cells round (3000, 3000), (-6000, 2000), (2000, -7000); rules sketched for R-2, `"water": "any"`, `"biome_share": 0.7`, `"min_y": 30`):

| Ruin (rules) | `void: drop` | `void: ignore` (depth 24, min_solid 0.85) |
|---|---|---|
| ruined capital (core 30, step 6, spread 6, outer 48, drop 8) | 50 of 243 cells (21 %); refused: 79 steep, 33 height, 80 biome | 79 (33 %); refused: 14 steep, 64 void, 86 biome |
| star gate (core 14, step 4, spread 4, outer 28, drop 6) | 92 (38 %); refused: 32 steep, 31 height, 88 biome | 111 (46 %); refused: 6 steep, 37 void, 89 biome |
| star gate, cells the capital's zone leaves (85 of 243 taken, 35 %) | 58 (24 %) | 69 (28 %) |

  With `drop` the void samples make the core look steep and its median sink to the world's bottom ("height"); with `ignore` those sites are judged on their island, and only cores hanging too far over an island's edge are refused ("void"). Re-measure with your final rules.
- **The Fallen Stars** have no terrain to search: the sanctums bring their islands. Use `fixed_y` with the island under `ground_level`.
  - R-2c measured the dimension: its noise is a starstone sponge about half solid from y 32 to 184, with a cratered plain on top at 184 to 193. The old heights (100 to 140) lie inside the sponge, so the sanctums float over the plain (fixed_y 222 to 234) and share one structure set (`fallen_sanctums`: three sets in one band of sky would overlap). See `docs/ruins/RUIN-NOTES-stars.md`.
  - In the GameTests a sky island (`sky_island` with `fixed_y`) floats at its height (`RuinChecks.floorY`), and its floating audit is skipped: its land is not the test world's. Another `fixed_y` core (the Abyss citadel) stands on the test ground raised by its `ground_level`, and so does any core whose layers under the floor would reach under the superflat world's bottom (the capital's keel of 6, the compact gate's rock of 19); every other ruin's floor lies at the ground, its layers under it in the ground (the tide's and the star gate's two).
- **Keep the vault inside the main island** or on its own debris island: one hanging under an island over the void floats.
- **The star gate** stays in the outer End (its biomes `end_highlands` and `end_midlands`, its id unchanged), 8 chunks from any ruined capital (see "Overlap and spacing").

## The Abyss (the citadel)

- **The dimension** (`dimension_type/abyss.json`): y -64 to 127, a ceiling, no sky light. Its terrain (`worldgen/noise_settings/abyss.json`) is the Nether's 3D noise between a floor that thickens from y -72 to -40 and a roof that thickens from 104 to 128: caverns between about -40 and 104, solid abyssal stone under and over them. **Bedrock is the bottom 5 blocks (-64 to -60) and the top 5 (123 to 127).** No fluid, no surface; abyssal stone is no skirt ground.
- **The citadel carves its own hall** at `fixed_y`: the template's air carves the cavern out (air replaces whatever the noise put there), and a **closed shell** (walls, floor and ceiling of blocks, no structure void in them) keeps the random caverns from breaking in. Structure void only where the noise's rock may stay (outside the shell).
- **A sane `fixed_y` band: the hall's floor at 0 to 40.** A hall up to about 50 high then keeps its ceiling under the roof band (104 up), and a vault 17 or more blocks under the floor stays well above the bedrock (-59). From -40 down to -72 the caverns close up, and the rock is solid down to the bedrock; with its floor over 60, a 50-high hall reaches into the roof band.
- **`ground_level`** is the hall's floor layer; layers under it (the shell's floor, a stair down) are below `fixed_y`.
- No skirt, no terrain matching pieces (the ceiling; see below). The Void Sovereign keeps its "summon anywhere in the Abyss" rule: the hall is a recommended arena, not a requirement.

## Per-boss arena geometry (spec section 5)

| Boss | Keep in the core |
|---|---|
| Nebula Leviathan | the island's rim within 2 blocks of the void; island columns 3 to 16 blocks thick |
| Storm Titan | the rods at radius 7 |
| Tide Titan | the pool space with a closed shell |
| Sun Herald | the pillars as cover, and its island |
| Astral Seraph | the sanctum pillars |
| Ender Colossus | the crystal pillars |
| Sentinel Construct | the pylons |
| Frost Titan | the wall lanes |

The arena round-trip test (`arenaRoundTrip`) only checks that the edits happen and are restored, not the geometry. Keep the geometry by design (copy the old arena block for block, `old_arena`) and check it in the shots.

## Merging the Bosses 2.0 base

- The base's `FailedTestCleanup.dropLeftovers` drops mod mobs loaded from disk outside a running test's ground in the GameTest server, and a failed test's cleanup sweeps mod mobs round it by place. Ruin tests place guardians and bosses thousands of blocks from their grid spots.
- Merged (feature/bosses-2 at bd90da42): the base keeps no exemption for guardians; instead every ruin test that places a ruin or spawns a mob far from its grid spot holds that ground (`RuinChecks.hold`, in the shared checks that place a start, `SanctumChecks`, and the lane tests that place or spawn themselves). A new ruin test does the same. Suite after the merge: 1204 of 1204, three runs in a row.
- Network: both branches register payloads in `core/Net.java`; the merged registrar version is above both sides' (5 after the first merge: the ruins' `Lore.Sync` with the bosses' `BossFxPayload`).
- The tour after the first merge (`-PshowcaseOnly=ruin_.*`, every ruin): every audit 0 floating, every fight ring clear, all ten boss checks restoring 0 blocks. Since then one ruin per dimension (frost, magma, the capital, the herald, the citadel) also shoots the bosses' effects in its boss check (`_fx_stage_t20`, `_fx_attack_t12`, `_fx_attack_t28`; `RuinTour.FX_RUINS`); a filter that leaves those out still runs the stage change and the attack (`RuinTour.framesAfter`).
- The tour finds a ruin by its structure tag (the storm and tide shrines' tags hold their compact fallbacks), less every structure that has a tour of its own (the star gate's tag holds the medium and compact gates, which R-2c tours on their own).
- Second merge (feature/bosses-2 at 09520620, the four effect polish rounds: f80c419d): the only conflict was `Net.java`, registrar version 6. runData stayed clean; suite 1216 of 1216, three runs in a row.

## Every shot

Look for ice spikes or vegetation against walls, buildings half buried on slopes, floating parts, cut faces and square outlines. Fix them; don't explain them away.

## Do-nots (from the reviews)

- No `block_rot` under supports: no lantern, chain or anything hanging on a wall, rail or other rot-able block.
- `terrain_steps` first in path lists.
- Guard the outer-ring percentile. The codec does it; do not build `SiteRules` by hand with an empty ring.
- No vault or entry in the fight ring.
- Guardians use `Guardian:1b` and `PersistenceRequired`.
- Over the void or on sky islands:
  - use `fixed_y` or `"void": {"mode": "ignore"}`;
  - no foundation on any piece over the void (it always hangs a top block under each column without ground);
  - no terrain matching path over the void (it drops to the world's bottom);
  - no skirt in the Fallen Stars (starstone is no skirt ground; see "The End and the void").
- No skirt, terrain matching paths or `terrain_steps` under a ceiling (Nether, Abyss).
- No terrain matching path over water: it floats (see Water).
- In the Nether, set foundation depths on purpose: stilts would reach into lava. `max_depth` stops them, and then only the top layer is built.
- Check big complexes against the 128-block range and overlap with neighbouring structures.
- Check once in a cutaway view whether `beard_thin` carves pockets around underground vaults. The skirt does not touch them.
- Never search sites on the server thread.
- No square core outline; never let a footprint touch the template's sides.
