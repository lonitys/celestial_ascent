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

## Adding a ruin, step by step

1. **Copy `tools/ruins/frost.py`** to `tools/ruins/<ruin>.py` and set `SID`, `P`, `LOOT`, `BIOMES` and the materials.
2. **Build the core.**
   - Copy the old arena block for block from its `make_*.py` (see `old_arena`).
   - Its floor is the template's bottom layer (y = 0). Nothing over 1 block high may stand in the fight ring.
   - Give it an irregular ground disc (`footprint()`, the `EDGE` band), never a full square. Make the template wide enough that the disc never touches its sides (frost: 71 x 71 for a disc of radius 31 to 37).
   - Bake the cracking in with `age()`. Rule processors on the core read the world for each of its 25 000 entries in every chunk.
   - Put the sockets at the template's edge, facing out.
3. **Build the paths.** `path()`: terrain_matching, `terrain_steps` first in their list.
4. **Build the buildings.** Rigid, front to the north, with the door socket at y = 1. Put a ground block (y = 0) under everything that stands, since the foundation only builds under the bottom layer.
5. **Build the vault.** Rigid. It goes down from a building through a vertical socket, at least 12 blocks under that building's floor. It must fit above the world's bottom: the jigsaw drops pieces below the build height.
6. **Set up the content.**
   - Chests: `Tpl.chest(..., 'celestialascent:chests/ruins/<id>_vault')`. Add a `RuinLoot.Vault` to `RuinLoot.ALL`.
   - Tablets: `Tpl.tablet(..., '<ruin>/<name>')`. Add the texts to `guide.LoreEntries`, in EN and DE. One tablet must name the summoning item.
   - Guardians: `Tpl.guardian(x, y, z, id)`. Mod minions get `Guardian:1b`; every guardian gets `PersistenceRequired`.
7. **Write the structure JSON.** Call `D.ruin_structure(SID, ..., terrain='none', skirt={...}, site={...})`.
   - Keep the old structure set's spacing and salt.
   - `D.tags`.
8. **Run `python tools/ruins/<ruin>.py`.** It writes everything, then runs `checks.run()`, which must pass.
9. **Run `./gradlew runData`** if you added lang keys, tags or loot tables.
10. **Add the per-ruin tests** (below), then run `./gradlew runGameTestServer`.
11. **Add the showcase tour.** One `Tour` line in `client/RuinTour.TOURS`, with origins found with `/celestialascent ruins find`. Run the tour (below) and look at every shot.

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
  - A column that finds no ground within `max_depth` gets only its top layer, never a hanging wall.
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
- **Frost:** search 24 / 12, core 26 / 6, spread 5, outer 44, rise 8, drop 7, dry, biome share 0.75, min_y 58.
- **Cost and caching:**
  - Each terrain sample costs about 1 ms. Each candidate first gets a coarse look from 9 samples; only the best ones get the full rating.
  - Results are cached per chunk, so world generation, structure checks and retrogen share one search.
  - Code on the server thread must never search; use `RuinStructure.prefetch` and ask again later. `retrogen/StructureSurvey` does this for maps and the compass.

## The skirt (`"skirt"`, `ruins/RuinSkirtPiece`)

`{"margin": 16, "building_margin": 12, "max_cut": 16, "max_fill": 16}`, used with `"terrain_adaptation": "none"`.

- **Footprints:** each surface piece's footprint is the set of columns its bottom layer fills. The core's is irregular.
- **How it blends:**
  - The land on a footprint is set to that piece's floor.
  - Around it, the land is pulled toward the floor over a span that grows with the height to make up. The blend's own slope stays at 0.6 blocks per block or less, up to the margin.
  - It cuts or fills with the column's own top and filler blocks (snow, grass, sand, stone).
- **Water:** columns under water are only ever filled above the water. Nothing is cut below sea level.
- **Margins:** the largest margin counts toward the 128-block range: `max_distance_from_center + search_radius + margin <= 128`.
- **Why not vanilla's beard:** `beard_thin` falls off within about 4 blocks. It left 3-block banks at the core, dug-in buildings and the square outline. `beard_box` per piece is impossible, since terrain adaptation is set per structure.

## What the toolkit checks (`tools/ruins/checks.py`)

- **grounded:** every block connects, face to face, to the template's bottom layer. Allow exceptions with `Tpl.allow_floating`.
- **supported:** hanging blocks (lanterns, torches, chains, carpets, snow, buttons, ladders, vines, signs, amethyst) have their support.
- **rot-safe:** applies to pieces with `block_rot`. No hanging block stands on a rot-able block, and nothing is held up only by rot-able blocks.
- **path order:** every terrain_matching list starts with `terrain_steps`.

The builders in `shapes.py` keep decay safe: `crumble(..., y_max=)` leaves roofs whole, and `prune()` removes what decay left hanging.

## Per-ruin tests (`test/RuinChecks`, `test/RuinTests`)

Add a `RuinChecks.Case`: structure id, vault pool, sigil inscription, loot table, fight floor and ring radii, and altar height. Then add one short test per check, as the frost lines do:

- **`generates`:** pieces and their names, the altar, a clear fight ring, a flat floor with headroom, and the altar reachable on foot.
- **`vault`:** chambers, chests, the sigil tablet, guardians that stay.
- **`deterministic`:** two chunk orders on hilly land give the same blocks; another seed gives another layout.
- **`altarWherePredicted`:** the core's rotation matches the prediction, and the altar lands on the site's middle. The port pass relies on this.
- **`manyStarts`:** 64 seeds, assembled only, each with its vault, sigil tablet and chests.
- **`arenaRoundTrip`:**
  - Spawn the boss at its altar, then drive its arena edits: stage changes and forced attacks.
  - The edits must happen, and the arena must be identical once the boss is gone.
  - Give it its own batch.
- **Spots:** every test that places blocks uses its own spot, 500 blocks apart. It calls `RuinChecks.restore` before and after, and `keepLoaded` (an expiring ticket) instead of forcing chunks.

## Dev world, showcase and benches

- **Real-terrain world:** `bash tools/devworld/prepare.sh` makes `run/saves/devworld`, seed 1448277976, from the committed `tools/devworld/level.dat`.
  - `--server <name>`: a dev server world.
  - `--fresh`: only new land, for benches.
  - The GameTest server writes a flat level.dat over the world it opens. Never run tests in the showcase world.
- **Tour:** `./gradlew runClient -Pshowcase -PshowcaseOnly="ruin_.*"`. Shots go to `run/screenshots/ca_ruin_*`. Back them up; the next run overwrites them.
- **Lock** (`C:/modwork/ca_feature/.showcase.lock`):
  - Take it with mkdir, retrying every 60 s.
  - Write `owner.txt` = `<lane> YYYY-MM-DD HH:MM:SS`.
  - It is stale only if that line parses and is over 90 minutes old.
  - Release only your own lock.
- **Dev server commands** (`/celestialascent ruins ...`): `find`, `place`, `stats`, `bench` (chunk generation), `sitebench`, `placebench` and `mapbench`.

## Do-nots (from the reviews)

- No `block_rot` under supports: no lantern, chain or anything hanging on a wall, rail or other rot-able block.
- `terrain_steps` first in path lists.
- Guard the outer-ring percentile. The codec does it; do not build `SiteRules` by hand with an empty ring.
- No vault or entry in the fight ring.
- Guardians use `Guardian:1b` and `PersistenceRequired`.
- Over the void or on sky islands:
  - use `fixed_y` or island-aware rules;
  - keep the foundation off for bridges;
  - expect `beard_thin` blobs under overhangs, or use the skirt with care: it needs ground.
- In the Nether, set foundation depths on purpose: stilts would reach into lava. `max_depth` stops them, and then only the top layer is built.
- Check big complexes against the 128-block range and overlap with neighbouring structures.
- Check once in a cutaway view whether `beard_thin` carves pockets around underground vaults. The skirt does not touch them.
- Never search sites on the server thread.
- No square core outline; never let a footprint touch the template's sides.
