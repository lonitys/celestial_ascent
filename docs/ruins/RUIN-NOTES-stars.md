# Ruin notes: the star gate and the three sanctums (R-2c)

Lane C of Ruins 2.0 (RUIN-GUIDE "Parallel lanes"): the star gate in the outer End, its compact fallback, and the Seraph,
Leviathan and Herald sanctums over the Fallen Stars. Updated after the review's fix round (scratchpad r2c_fix_brief.md).

| What | Where |
|---|---|
| generators | `tools/ruins/star_gate.py` (both gates); `tools/ruins/sanctum.py` (what the sanctums share) with `seraph.py`, `leviathan.py`, `herald.py` (each its own layout and look); `tools/ruins/starlib.py` (fragments, craters, noise, vault pieces) |
| sites | `ruins/site/{StarGate,Seraph,Leviathan,Herald}Site.java` (`StarGateSite.COMPACT`: the compact gate) |
| tests | `test/{StarGate,Seraph,Leviathan,Herald}RuinTests.java`, `test/SanctumChecks.java`, `test/SanctumRetrogenTests.java` (batches `ruins_<key>`, `ruins_<key>_arena`, `retrogen`; X 60000 to 67500, Z 12000 and 12500) |
| old templates | `tools/make_star_structures.py`: all four in `MIGRATED`; it still writes the legacy pools `stars/<name>` and their templates for old worlds |

## The fix round in short
| # | Finding | What changed | Test |
|---|---|---|---|
| 1 | Arrivals landed on sanctums | the arrival's height from the generator (terrain alone), no structure piece within 3 over it, the return portal only in natural starstone (`StarPortalBlock.arrival`) | `starGateArrivalsLandOnTheGroundNotOnASanctum` |
| 2 | No way up to the sanctums | a stair of floating stepping stones from every arrival landing down to y 183 | `<key>StairReachesThePlain` (4 starts each) |
| 3 | The star gate too rare | the compact gate in the same set; the main gate checks its whole footprint | `compactGate*`, `starGateOpensOnTheRuin` (both), `bothGatesShareTheSetAndTheCompassTag` |
| 4 | Sky-island behaviour keyed on fixed_y | `sky_island` in the structure JSON (`RuinStructure.skyIsland`) | `onlyTheSanctumsAreSkyIslands` |
| 5 | Retrogen over old sanctums | a new cell is skipped where an old sanctum stands within 11 chunks (`retrogen/OldSanctums`) | `newSanctumCellsKeepOffOldSanctums` |
| 6 | `FULL_MOD` changed other lanes' output | opt-in (`tpl.use_mod_full_blocks()`) | `test_checks.py`; lanes A and B regenerate unchanged |
| 7 | The leviathan's rim broke on a 52-degree arc | its own round arena island of the old size; the observatory on islands round it | `leviathanRimRunsAllRoundItsIsland`, `leviathanBridgesHangOnNoRimColumn` |
| 8 | Palette swaps | each sanctum its own outline, keel, bridges, debris islands, hall place and vault room | the generates checks (each its own pieces) |
| look | speckled floors, leviathan patchwork, seraph's orange "gold", the keel seam, the herald's keel near the hills, chorus by the paths, tour cameras, stale showcase steps | see the sections below | the vault-in-rock and island tests, the tour |
| Abyss | reachable? | yes: the real level has holes to the void (measured, below); no void rifts | `aWorthyFallThroughTheFallenStarsLandsAliveInTheAbyss` |

## The second fix round in short
| Item | What changed | Test |
|---|---|---|
| A. Return portals | the portal's column accepts the portal an earlier trip made (`arrivalAt`), `arrive` reuses it: repeated trips stand on one spot with one portal | `repeatedArrivalsReuseTheirReturnPortal` |
| B. Speckled gate floors | no obsidian, blackstone or starstone in the floors, bands, rubble or worn slabs; weathered at 4 to 8 % into end stone brick slabs and purpur pillars; obsidian only in courses and plinths; the vault floors purpur | the tour's shots |
| C. Medium gate | `star_gate_medium` in the set (main 90, medium 9, compact 1) and the compass tag; the compact gate richer | `mediumGate*`, `starGateOpensOnTheRuin` (all three), `bothGatesShareTheSetAndTheCompassTag` |
| The gate's vaults in rock | every vault piece of the main and medium gates in a shell of end stone (`starlib.shell`) | `mediumGateVaultIsInTheRockAndNothingFloats` |
| Structure check over the arrival | a registered start over the column moves the arrival off it | `arrivalsKeepOffAStructureOverTheirColumn` |
| Retrogen through its hook | `Retrogen.process` decides the cell "none" for the old sanctum | `retrogenSkipsNewSanctumCellsNearOldOnes` |
| Leviathan bridges | the rim check on the whole sanctum in 3 cores x 4 turns | `leviathanBridgesHangOnNoRimColumn` |
| Arrival fallback | the platform at y 196, over the plain | `FALLBACK_Y` |
| Cameras | the arena camera stands on the land past a small ruin's edge; every sanctum vault has its themed chamber (with the treasury's loot), glass columns in their middles, the choir's crystals off the camera's axis | the tour's shots |
| Compact site 0's fragment | the first compact gate's jigsaw vault showing in the cliff; gone since its vault moved into its core (a836acc) | the tour's shots |

## The star gate
### What it is
- **Core** (55 x 55, `ground_level` 2), centred on the pedestal: the old 25 x 25 disc, gate, frame pillars, pedestal and
  purpur pillars block for block (`make_star_structures.star_gate_blocks`), the gate's centre 5 north of the pedestal, which
  faces it: the portal opens exactly as before. Round it two great copper arcs, a low broken ring wall with four gaps and
  gate posts, craters with fallen fragments (never on the disc), a fallen telescope, an orrery's rings or a mounted telescope.
- **Paths** (terrain matching, 3 to 11 long) out of the four gaps: north to the archive (the vault hall), south to the
  arrival arch, east and west to a tower or a chart house.
- **No chorus against the ruin**: no bare end stone on any of its surfaces (chorus, a feature placed after structures, grows
  only on end stone); a worn band of brick 3 wide along both sides of every path, 2 round the towers and chart houses
  (`rimmed`), 3 round the archive's sides and back, 3 behind the arrival arch (the review's shot: chorus hung into the path
  behind it). Chorus still grows on the island beyond those bands.
- **Vault**: under the archive a 16-deep spiral, an antechamber (chest, the tablet naming the Imperial Seal, an enderman),
  then the treasury (2 chests, a shulker) or the star archive. Every vault piece sits in a **shell of end stone** (2 thick at
  its sides and under it, 1 over it; the spiral none over it), its doorways carried out through it (`starlib.shell`): an
  audit of real starts found the main and medium gates' vaults hanging out of a thin island or a cliff at about 1 site in 4
  (vault faces in the terrain's air: up to 1275 cells); with the shell the island's own stone shows there, never a room's
  wall.
- **Floors**: end stone bricks with a few purpur accents (4 to 5 %), worn at 4 to 8 % into end stone brick slabs and purpur
  pillars; no obsidian, blackstone or starstone in the paving, the worn bands, the rubble or the paths' worn slabs (they
  read as black holes in End light). Obsidian only in deliberate courses: the ring wall's foot, the arcs' plinths, the
  telescope's mount, the path markers' feet.
- **Reach 48** from the pedestal (core 27 + path + building with its band; the paths were shortened for the bands). The
  capital's zone (8 chunks) leaves 144 - 24 - 16 = 104 = 56 + 48 between the capital's core and the gate's: **zero margin**,
  as before (for the merge: the capital must keep within 56 with its search of 24).

### Site
- Rules (`star_gate.json`): search 16 (step 8), **core 52** (step 6; it was 36), spread 6, outer 60 (rise 8, drop 7),
  `water: any`, biome share 0.7, `min_y` 40, `void: ignore` with `min_solid` 1.0: every sample out to 52 solid, the whole
  footprint (its buildings' corners reach about 49) on the island. Out to 36 the review's question held: an audit of real
  starts (below) found towers, chart houses, the archive and an arrival arch with up to 67 bottom columns over the void at
  about half the main gates (24 pieces at 44 gates); out to 48, 4 pieces at 20 gates (the corners and the sample grid's
  gaps).
- Skirt: margin 12, buildings 10, cut and fill 16. Range 64 + 16 + 12 = 92 <= 128.

## The medium gate (`star_gate_medium`, the second fix round)
- **What it is** (47 x 47, `ground_level` 2): the main core (the old gate, the arcs, the ring wall, its craters, its
  telescope or orrery) cut to the ring wall's outer face, its east and west gaps closed by fallen wall (rubble inside), a
  slim archive (the archive's hall with a worn band 1 wide, 15 x 14, `medium_archive`) right at the north gap with the
  shelled vault under it, the arrival arch right at the south gap; no paths, no outlying buildings. Reach 37.8 (the
  archive's far corners); against the capital: 144 - 24 - 16 = 104 >= 56 + 38, a margin of 10.
- **Site**: search 16, core 38 (step 5), spread 7, outer 46 (rise 9, drop 8), `min_solid` 1.0. Skirt as the main gate's.
  Range 56 + 16 + 12 = 84.
- The archive and the arch hang off the rigid core (no path between): they are no surface pieces (no skirt pad of their
  own: the core's skirt reaches 12 past the core, over most of the archive), their foundation processor fills under them.
- `StarGateSite.MEDIUM` in `RuinSites.ALL` (one line, for the tour and `find`); the main gate's vault table, inscriptions
  and plaza.

## The compact gate (`star_gate_compact`, the fix round's fallback)
- **One set, three gates**: `worldgen/structure_set/star_gate.json` lists the main gate (weight 90), the medium one (9) and
  the compact one (1). Vanilla draws one by weight and, where it generates nothing, drops it and draws again among the
  rest (`ChunkGenerator.createStructures`, checked in the 1.21.1 source). So the main gate stands where its island holds it,
  the medium one where only its island does, the compact one in most other cells with an island. The retrogen tries them
  in the set's order. `#celestialascent:star_gate` holds all three: the star compass finds them.
- **What it is** (41 x 41, `ground_level` 19): the old gate block for block (the same portal), a paved forecourt round the
  disc with purpur stumps and walks east and west, a broken ring wall standing on the forecourt (open at the walks and
  toward the hut), the great arc over the gate (broken in variant b), a mounted telescope west of the pedestal (variant b:
  an orrery's stump with its fallen copper ring), a small crater with its fallen fragment east of it,
  and south of the plaza a hut (9 x 9, `vault_hut`) over its vault, **built into the core** (`compact_vault`): frost's
  spiral under the hut, the antechamber (chest, the seal tablet, an enderman) and the treasury (two chests, the keepers'
  tablet, an enderman, a shulker), all in a block of end stone down to the template's bottom (up to the floor under the
  paving, else 4 over the rooms' ceilings, so the land round it covers it) with a ragged shallower ring. (Its first version
  hung the main gate's vault pieces off the hut by jigsaw: the re-tour showed them poking out of a thin island's underside
  and out of a ravine's wall.) Every surface block within 19.2 of the pedestal; the main gate's loot table and
  inscriptions.
- **Site**: search 24, core 20 (step 4), spread 7, outer 28 (rise 9, drop 8), `min_solid` 1.0: the island solid under the
  whole footprint. Skirt margin 16 (the shared determinism check's trees stand at the core's box edge), cut and fill 16.
  Range 56 + 24 + 16 = 96. Reach about 20, so against the capital: 20 + 24 = 44 <= 64, a margin of 20.
- `StarGateSite.COMPACT` is listed in `RuinSites.ALL` (one line after the star gate's: the tour and `find` need it); it has
  no vault or lore of its own (they are the main gate's).

### Find rates after the second fix round (three gates; `cagates3`, a temporary probe: for every cell of the set the gate
that stands there by vanilla's weighted draw with the cell's seed, failed draws dropped; for each start its surface
pieces', archive's and arch's bottom columns over the void, its vault pieces' faces in the terrain's air, its vault flooded
from its chests in the generated world (a fresh world), end cities touching it; 5 areas of 81 cells)

| Area | Cells clear of the capital | Main | Medium | Compact | Gates (of all cells) | Main + medium (of the gates) |
|---|---|---|---|---|---|---|
| (3000, 3000) | 54 | 5 | 1 | 13 | 19 (23.5 %) | 31.6 % |
| (-6000, 2000) | 53 | 2 | 6 | 14 | 22 (27.2 %) | 36.4 % |
| (2000, -7000) | 51 | 1 | 5 | 14 | 20 (24.7 %) | 30.0 % |
| (9000, -2000) | 59 | 2 | 2 | 14 | 18 (22.2 %) | 22.2 % |
| (-4000, -9000) | 56 | 4 | 7 | 20 | 31 (38.3 %) | 35.5 % |
| **all** | **273** | **14** | **21** | **75** | **110 (27.2 %)** | **31.8 %** |

  First medium rules (its full archive, core 43, spread 6): 11 medium gates (main + medium 25 %); the slim archive and
  core 40: 16 (27 %); core 38 with the compact gate's spread, rise and drop: 21 (31.8 %, chosen). Surface columns over the
  void: 2 of about 73 000 (one main core's edge). Vaults: none leaks in the generated world (0 of 35); their shells show in
  the terrain's air at about 1 site in 3 (a lump of end stone under a thin island, where the rooms' walls showed before).
  End cities touching a gate: 2 of 110 (a medium and a compact one). The per-area share of main and medium gates stays
  under 30 % in 1 area of 5 (22 % at (9000, -2000), few large islands there).

### Find rates of the first fix round (the dev world's End, seed 1448277976; `cagates`, a temporary probe that rates every cell of the star gate's
set with both gates' rules, and `cagateaudit`, which builds the real starts and checks their surface pieces' bottom columns
against the terrain and end cities against the gate; 5 areas of 81 cells, about 65 % of them outside the capital's zone)

| Rules | Main gate | Compact gate | A gate (either) | Over the void (audit) | End cities touching |
|---|---|---|---|---|---|
| before the fix round: the main gate alone (core 36) | 44 of 405 cells (10.9 %) | - | 44 (10.9 %) | 24 pieces, 484 columns (of every 2nd) | - |
| first compact rules (core 22, `min_solid` 0.88, search 16) | 24 of 243 | 45 | 45 (18.5 %) | - | - |
| compact core 20, `min_solid` 0.95, search 20 | 24 of 243 | 54 | 54 (22.2 %) | - | - |
| compact core 18, `min_solid` 1.0, search 24, spread 8 | 24 of 243 | 65 | 65 (26.7 %) | - | - |
| main core 36 + compact core 19 (search 24, spread 7) | 44 of 405 | 115 | 115 (28.4 %) | main: 24 pieces, 484 columns; compact: 2 cores, 4 columns | 2 of 115 |
| main core 48 + compact core 20 | 20 of 405 | 110 | 110 (27.2 %) | main: 4 pieces, 10 columns | 2 of 110 |
| **chosen: main core 52 + compact core 20** | **15 of 405 (3.7 %)** | **110** | **110 (27.2 %)** | **1 core edge, 2 columns** | **2 of 110** |

  Per area (81 cells each, all counts in cells outside the capital's zone): (3000, 3000) 19 (23.5 %), (-6000, 2000) 22
  (27.2 %), (2000, -7000) 20 (24.7 %), (9000, -2000) 18 (22.2 %), (-4000, -9000) 31 (38.3 %). The target (25 % of all cells
  with a gate outside the capital's zone) is met over the five areas, not in each. The main gate now stands in few cells (its
  whole footprint must be on one island); the compact one in most: almost every cell with a main site has a compact site
  too, so the main gate's strictness costs no gates. The over-void columns left: 2 under the edge of one main core (a gap
  narrower than the sample grid). End cities: 2 of 110 gates (both compact) have an end city within 4 of their box.

## Arrivals in the Fallen Stars
`StarPortalBlock.arrival`: the height comes from the generator (`getBaseHeight`, the terrain alone: a sanctum floating over
the column does not count); the column must be natural starstone (or starlit starstone) with 2 blocks of room and no
structure piece within 3 over the ground; the return portal goes 3 east on natural starstone (at most 2 higher or lower).
A later trip from the same gate reuses the portal the first one made (the portal's column accepts it: before, the second
trip refused it as no longer natural and turned another block further on into a portal). Else the nearest such column in
rings out to 48; over the void with no ground near, a platform at y 196, over the plain (was 110, in the sponge). The test
server bakes only its preset's dimensions (no Fallen Stars, no Abyss): the GameTest runs the same code in its End (end stone
the natural ground) with a sanctum's core over generated terrain. Checked in the real Fallen Stars on the dev server
(`caarrive`, a temporary probe: a whole seraph sanctum placed over the column, the world's surface there at 235): arrivals
at (1500, 187, 1500) and (-2000, 186, 3000) on starlit starstone, their portals in starlit starstone 3 east.

## The sanctums (shared)
### Where they float
The Fallen Stars (terrain probe, 16 641 columns per area): a sponge of starstone about half solid from y 15 to 184, a
cratered plain on top at 184 to 193, and holes through it to the void (below). The sanctums float over the plain:
**fixed_y 228 (herald), 232 (seraph), 236 (leviathan)**; every underside keeps at least 8 clear over the plain's highest
point and a crystal on it (`PLAIN_TOP` 195: the herald's deepest block at 204). The tallest ruins reach about 250 (the build
limit is 256).

### One structure set for the three
`worldgen/structure_set/fallen_sanctums.json` (weights 1:1:1, spacing 11, separation 7, salt 715263104): starts at least
128 apart. A start's whole complex is turned by the jigsaw's first draw (4 turns) and its core drawn from 3 variants, so
neighbouring sanctums of one kind differ (the tests cover all 3 x 4).

### What they share
- **The stair down to the plain** (`sanctum.stair`, from every arrival landing's far side): a broken spiral of floating
  stepping stones (radius 6, every 2nd cell of a 4-connected ring), each one lower than the one before with at most one
  block between, every 7th a landing level with the last one three cells on (a jump of 2 at most), down to y 183 (under the
  plain's lowest top, 184: its foot always meets the plain; where the plain is higher its last stones lie in it). A light
  block every 4th stone (glowstone, pearlescent froglight, shroomlight), a lantern under some, the theme's stone; nothing
  else in its template (structure void round it: where it lies in the plain it only swaps those stones in), no foundation.
  Its head is level with the landing's floor, beside it. Heights: 46 (herald) to 54 (leviathan).
- **Bridges** (rigid, `over_void`): a deck 3 wide on a spine, railings with gaps, posts with lights; variants with a sway
  or a gap of one or two (a jump).
- **The vault**: the hall (11 x 11) on an island's floor, frost's 16-deep spiral, the antechamber (chest, the stardust
  tablet, the keepers' tablet, a guardian), then the theme's own chamber (since the second fix round in every vault, with
  the treasury's loot: two chests, two guardians; the treasury is gone), all inside the island's rock: `vault_cells` works out
  every cell the vault takes under its hall (for the hall's turn and the antechamber's exit side), `keel_map` builds rock 22
  deep under them and 2 round them, thinning off smoothly, and every generator checks that the vault and the 2 round it lie
  at least 4 inside the outline and 20 deep (`check_vault_fits`); the leviathan's observatory searches its hall's place
  (`fit_hall`). The rooms carve their space out of that rock (a socket whose front cell lies inside its piece's box keeps
  its children inside that box: vanilla `JigsawPlacement`).
- **The island body** (`fill_island`): the outline from the layout, the depth `profile`: rounded off toward the edge (a
  smooth steep slope, 1.2 + 3.5 e + 0.35 e^2 for e blocks in), the deepest column hanging down to the template's bottom.
- **Floors**: each theme's own materials, weathered at 6 to 8 % into its own softer variant (calcite, rough sandstone,
  purpur pillar); no dark starstone holes; the island's natural edge (starlit starstone) only in the last block or two.
- No foundation anywhere (every piece hangs over the void or lies inside an island), no skirt (starstone is no skirt
  ground), `sky_island` set (RuinAudit leaves the core's underside out, the tests place them at fixed_y).

## The Seraph sanctum (fixed_y 232): a white and gold cloister
- **Layout**: a quatrefoil (a disc of 22 with four round wings; the east wing, 13.5, holds the vault hall), a smooth deep
  bowl underneath with a keel under the vault. Three bridges: south along the nave to the arrival landing and its stair,
  north to a chapel island (variant a with an islet beyond it), west to a fragment's crater island.
- **Look**: a colonnade of quartz pillars at 20 with **gold block capitals** and smooth quartz lintels, some fallen; low
  cloister walls round the north, south and west wings with a **raw gold** course; two choir statues at the nave with halos;
  lanterns; craters with fragments between the wings. No copper.
- **Arena** ("the sanctum pillars"): the six quartz pillars at 10 with their crystals; the ring 6.5 to 9.5 where its own
  pillars rise stays open (tested in all 12 core turns).
- **Vault**: runs west from the east wing under the arena: antechamber, then the **crystal choir** (a round
  domed room 13 across and 11 high, tiers of quartz seats round its wall, six crystals on starlit pedestals round a pillar of
  light). Crystal Wardens.

## The Leviathan sanctum (fixed_y 236): an observatory torn open
- **Layout**: the core (31 x 31) is the arena alone on its own **round island of the old size** (radius 13.6 to 14.6: the
  old floor, six purpur pillars, dais and altar), 3 to 13 thick toward its edge with jagged spikes under its middle. So the
  rim break of stage 3 (every column within 24 of home and more than 6 from it, top within 3, 3 to 16 thick, within 2 of a
  void column) takes the island's outer two rings **all the way round**, as the boss was designed
  (docs/bosses2/LANE-NOTES-stars.md: "on the leviathan's sanctum (radius 13) that is its outer 2 rings"). Its arena:
  `RuinArena.core(13.5, 14.5, 2)` (the ring is the island's edge).
- **Bridges** leave it north, east, south and west **one or two blocks off its edge** (the socket cells are air: a jump),
  so nothing rests on a rim column; and no post or railing on them within the rim scan (out to 26: a post on the deck makes
  a column 3 thick, which the break would take).
- **The torn observatory on its own islands, beyond 26** (never in the rim scan): north the observatory (47 x 47: an arc
  of its ring wall round the arena with nebula glass windows, copper dome ribs reaching in and broken off, nebula stains, a
  crater, the vault hall), east a torn piece of the dome (ribs ripped off and fallen, a nebula-stained crater), west the great
  telescope on its mount (fallen in variant b; the tablet of the night the dome tore), south the arrival landing and its
  stair.
- **Materials**: purpur (floors, walls, pillars), oxidized copper (ribs, telescope) and accents of amethyst, purple glass
  and crying obsidian. No deepslate, no star bricks.
- **Vault** (in the observatory's rock): antechamber, then the **orrery** (a tall round room 13 across and
  12 high, a starlit orb on a purpur column, copper rings round it at three heights hung on chains, nebula glass in the
  floor). Starlings.

## The Herald sanctum (fixed_y 228): a gilded sun temple
- **Layout**: a sun, a disc of 23 with twelve rays out to 30, and a temple terrace on its north side; underneath an
  **inverted stepped pyramid** (terraces 3 high) with a keel under the vault, its deepest block at 204 (9 over the plain's
  highest point). **The sun road**: south from the arena a causeway, two small pylon islands in a row over bridges, then the
  arrival landing and its stair; east a causeway and a bridge to a sun shrine's island.
- **Look**: sun pylons (sandstone obelisks with gold caps and a shroomlight sun) on the rays' tips, some broken; on the
  terrace the vault hall before a great broken sun gate (a half disc of sandstone with a gold rim and a shroomlight heart);
  copper rays in the floor along the rays; cracks of gilded blackstone across the fight ring from the dais.
- **Arena** ("the pillars as cover, and its island"): the six gold pillars; its sun fire's ring 5 to 11 open; the island
  whole round the arena out to 21 (tested in all 12 core turns).
- **Vault**: runs south from the terrace under the arena: antechamber, then the **sun chamber** (a long
  vaulted hall 9 wide and 19 long, sandstone columns along its sides, a sun of gold and shroomlight on its far wall, copper
  rays in its floor). Ember Acolytes.

## The Abyss
The progression check (`Abyss.fallIntoAbyss`: a player under y -24 in the Fallen Stars who beat the Sun Herald goes to the
Abyss) works: the real level has holes through the sponge to the void. Measured with a temporary probe on the generator's
columns (`caholes`, a 1-in-4 grid over 2048 x 2048 blocks round (5000, 5000), (-30000, 8000) and (20000, -15000)): about 4 %
of the columns are open from the sky to the world's bottom, in 224 to 304 holes per area (134 to 175 of 16 columns or more),
the nearest open column from a point within 59 to 68 blocks (median), 136 to 148 (nine in ten), 247 to 290 at most; a flood
of the air from the sky reaches y 0 in 5 of 6 areas of 192 x 192. So no void rifts. `Abyss.fallInto` (the same logic, split
out) is tested: rejected before the Herald, after it the player stands on the other level's ground, the fall forgotten.
The codex says "leap into one of the chasms" (was "jump off any island").

## Old worlds
- **Retrogen** (`retrogen/OldSanctums`, called from `Retrogen.process`): a `fallen_sanctums` cell is skipped when an old
  sanctum's start (legacy `stars/<name>` pieces, found on its old set's grid: spacing 18, separation 7, salts 715263101 to
  715263103) lies within 11 chunks of the cell's spot. Tested with a synthetic old start.
- **Changelog line** (for the 2.0 changelog): "Old worlds: new floating sanctums appear in explored Fallen Stars land only
  where no old sanctum stands nearby." And: "Star gates are more common: where no island holds the whole observatory, a
  compact gate stands instead."

## Loot
Every vault table is `RuinLoot.Vault` from its site. The sanctums: the theme's blocks, food and potions, diamonds, gold,
emeralds, netherite scrap, the Empire's plating and gears (one tier below the star bosses), titan and gold asters; stardust
at 5 %, books at 30 %. The star gate (both gates): End-tier blocks, chorus and pearls, diamonds and asters up to the titan's,
stardust at 5 %. Stardust is in `RuinTests.VAULT_ALLOWED`.

## Tests
- Star gate: generates, vault, determinism, pedestal where predicted, 64 starts, the gate opening on both gates (six seeds
  each), the arrival (above), the Abyss fall (above); the compact gate's own generates (on a block of land 24 high: its
  rooms, 3 chests and 2 tablets under the floor), determinism, pedestal where predicted, all 3 cores with their vault; the
  set and the tag.
- Each sanctum: generates (its own pieces), vault, determinism, altar where predicted, 64 starts, its arena geometry in all
  3 x 4 core variants and turns (core alone), **the stair walked stone by stone** in 4 starts (`SanctumChecks.stairWalk`:
  head beside the landing's floor, foot at 184 or under, every stone reached from the foot: one up with at most one block
  between (middles within 2.25) or level with two (3.2), room to jump), **the vault wrapped in rock** in 3 starts
  (`vaultInRock`: every block just outside a vault piece's box solid or another vault piece), the arena round trip on the
  real core (seraph 12 edits at least, leviathan 100, herald 9). The herald: its island whole out to 21. The leviathan: its
  rim in every twelfth of its island (12 starts), no piece on or beside a rim column. `onlyTheSanctumsAreSkyIslands`.
- `SanctumRetrogenTests`: an old sanctum keeps a new cell off within 11 chunks, not at 13, a new-template start does not.

## Shared files touched (each a short, separate hunk)
| File | Change | Why |
|---|---|---|
| `ruins/RuinStructure.java` | `sky_island` (codec field after `ground_level`, a constructor overload, `skyIsland()`) | the sanctums' underside and test placement (item 4) |
| `ruins/RuinAudit.java` | the core's bottom layer skipped for a sky island | a sky island's underside hangs by design |
| `test/RuinChecks.java` | `floorY`, the floating audit, the hills and trees, the arena box 20 deep: only for a sky island | every other ruin as on the base |
| `test/RuinTests.java` | stardust in `VAULT_ALLOWED` | a star boss's summoning input |
| `client/RuinTour.java` | `groundOrFloor` (over the void the arena's floor; beside a sky island 6 under its floor), the restore check 20 deep for a sky island, `piece` rises past a block in front, the arena camera onto the land past a small ruin's edge | End and Fallen Stars cameras; lane A's `surfaceY` overlaps `groundOrFloor` (merge) |
| `client/Showcase.java` | the Fallen Stars' cameras at y 253, the sanctum step finds the nearest sanctum | the old sanctum's spot at y 140 is gone |
| `ruins/site/RuinSites.java` | `StarGateSite.COMPACT` and `StarGateSite.MEDIUM` after `StarGateSite.SITE` | the small gates' tours and `find` arenas |
| `retrogen/Retrogen.java` | the `OldSanctums` check before the site search | item 5 |
| `abyss/Abyss.java` | `fallInto` split out of `fallIntoAbyss` (behaviour unchanged) | the Abyss test |
| `stars/StarPortalBlock.java` | the arrival (item 1) | |
| `guide/GuideChapters.java` | the Fallen Stars' and the Abyss's texts | the stairs, the chasms |
| `tools/ruins/tpl.py` | `FULL_MOD` opt-in (`use_mod_full_blocks`) | lanes A and B regenerate unchanged (checked in scratch copies) |
| `tools/ruins/checks.py` (+ fixtures) | star crystals need the block behind their facing | they are amethyst cluster blocks |
| `tools/ruins/preview.py` | colours for the End and the Fallen Stars | previews |
| `tools/make_star_structures.py` | `star_gate_blocks`, `sanctum_blocks`, `MIGRATED` | the ruin scripts copy the old arenas |
| `docs/ruins/RUIN-GUIDE.md` | the Fallen Stars' heights, `floorY` | |
| generated lang and loot | 4 vault tables, inscriptions, the codex | run `runData` again after the merge |

## What the merge must know
- `RuinStructure`: one full constructor in codec order (lane C's `sky_island` after `ground_level`, lane A's `avoid` and
  `liquid_settings` at the end), plus the 7-argument delegate.
- `RuinTour`: fold this lane's sky-island and over-the-void logic (`groundOrFloor`) into lane A's `surfaceY`; keep lane
  B's ceiling cameras.
- `RuinChecks`: `floorY` for a sky island, otherwise lane B's ground + lift; the skirt-trees assert becomes
  `!skyIsland && skirt().isPresent()`.
- `preview.py` `COLORS`: concatenate both lanes' lists.
- End cities: lane A's `avoid` against `minecraft:end_cities`, 4 chunks, on all three gates after the merge.
- The star gate's set keeps its exclusion zone against `celestialascent:ruined_capital` (lane B's set must keep that id);
  the zone's margin for the main gate is zero (104 = 56 + 48), for the medium gate 10, for the compact gate 20.
- The sanctums' three old sets are gone; `fallen_sanctums` places all three.
- Run `./gradlew runData` after merging (lang files, loot tables).

## Known limits
- Where the plain under a stair is a hole to the void, its foot hangs over the hole (rare: about 4 % of columns; nothing in
  a rigid template can know).
- **End cities** share the gate's biomes and a set has one exclusion zone (the capital's). Measured: 2 of 110 gates (both
  compact ones) have an end city's box within 4 of theirs. Not fixed here: lane A's `RuinStructure` `avoid` option ("keep
  away from another structure set", R-2a) does exactly that; after the merge give both gates `"avoid": [{"set":
  "minecraft:end_cities", "chunks": 4}]` (one line each in star_gate.py's structure calls). Writing a second mechanism into
  the shared `RuinStructure` here would collide with lane A's.
- Chorus grows on the island beyond the worn bands.
- `RuinAudit` leaves out the core's bottom layer of a sky island only.
- The GameTest server has no Fallen Stars or Abyss: those tests run in its End.
- Base GameTests seen failing once each in this lane's runs, never twice in a row: `afailedtestcleansupafteritself`,
  `tidepullstopsattheedge`, `rimspareswhathangsonit`, `arenachangesofffallsback` (other lanes ran suites and tours on the
  same machine meanwhile).

## Tours
**Second fix round** (`fix3`: all four ruins, the medium and the compact gate, a fresh dev world, 229 shots, all looked at;
then `fix4`, the gates' vault shots again after the vault camera was fixed):
- Star gate: 3 sites, 13 to 15 pieces, 0 of 2869 to 2899 bottom columns over open space. The floors read clean: end stone
  bricks with purpur accents, no black holes (`ca_ruin_star_gate_0_approach`, `_0_arena`, `_0_hall_ground`, `_0_outer`).
- Medium gate: 2 sites, 7 to 9 pieces, 0 of 1703 bottom columns over open space; the arrival arch at the south gap, the
  archive at the north one (`ca_ruin_star_gate_medium_0_approach`, `_0_day`, `_1_aerial`, `_0_hall`).
- Compact gate: 2 sites, 0 of 572; its arena camera stands on the land now (`ca_ruin_star_gate_compact_0_arena`: the
  broken ring wall, the telescope, the arc), its site 0 cliff shows no fragment or vault (`_0_edge2`).
- Sanctums: the vault-room shots show the themed chambers (`ca_ruin_seraph_0_vault_room`: the choir, no crystal in the
  lens; `ca_ruin_leviathan_1_vault_room`: the orrery round its glass column; `ca_ruin_herald_1_vault_room`: the sun
  chamber); the three boss checks: 0 blocks differ after the fights.
- The gates' first `_vault` shots looked into the void under the room: the camera's eye stood in the floor (the rock shell
  lowered the room box's bottom); fixed (`inside` finds the floor) and re-shot (`fix4`, 12 shots): the antechambers, the treasury
  with its star floor and the star archive seen from their floors (`ca_ruin_star_gate_0_vault_room`, `ca_ruin_star_gate_medium_1_vault`).

**First fix round:** one tour of all four ruins and the compact gate (`-PshowcaseOnly=ruin_(star_gate|seraph|leviathan|herald).*`, a fresh dev
world, 211 shots, all looked at), then the compact gate again after its vault moved into its core.
- **Star gate**: 3 sites, 13 to 15 pieces, 0 of 2954 to 2976 bottom columns over open space. The worn bands keep chorus off
  the paths and away from the walls (`ca_ruin_star_gate_2_approach`: the path behind the arrival arch clear; chorus only
  on the island beyond). Best: `ca_ruin_star_gate_2_aerial`, `ca_ruin_star_gate_0_approach`, `ca_ruin_star_gate_1_arena`.
- **Compact gate**: 2 sites, 0 of 707 to 714 bottom columns over open space; the first version's vault showed through a
  thin island (`ca_ruin_star_gate_compact_1_arena`) and a ravine (`_0_edge2`): fixed (above). Re-toured (`fix2`, 14 shots): the ravine at site 0 shows no vault wall any more (`ca_ruin_star_gate_compact_0_edge2`),
  both sites audit 0 of 572 bottom columns over open space. A probe on the dev server (`casealed`: the air from the vault's
  chests flooded, 6-connected, under the floor) found the vault closed at all 5 compact gates in 5 areas: exactly 904 air
  cells each (the spiral and the two rooms), 0 cells reaching outside the core's box. The two `_arena` shots still show the
  rooms: that camera stands 24 south of the pedestal at the floor's height (the tour has no approach piece for the compact
  gate), inside the land past its 19-block forecourt, and the renderer shows the cavities through the rock.
- **Seraph**: 3 sites; the quatrefoil, the gold capitals and courses (gold, not orange), the stair winding down to the plain
  (`ca_ruin_seraph_0_day`, `ca_ruin_seraph_2_aerial`, `ca_ruin_seraph_1_outer`); the edge cameras now look at the island's
  side from beside it (`ca_ruin_seraph_1_edge`), no longer from inside the plain's hills. Boss check: its pillars rise, 0
  blocks differ after the fight.
- **Leviathan**: 3 sites; the round arena island with four bridges off its edge, the observatory, the torn dome and the
  telescope on their own islands, purpur and copper (`ca_ruin_leviathan_0_aerial`, `ca_ruin_leviathan_2_aerial`,
  `ca_ruin_leviathan_0_approach`). Boss check: the rim breaks **all the way round** the island
  (`ca_ruin_leviathan_boss_dying`), 0 blocks differ after the fight. The hall camera has no rib in front of it any more.
- **Herald**: 3 sites; the sun with its rays, the sun road of pylon islands, the stepped underside clear of the plain, the
  long sun chamber (`ca_ruin_herald_0_aerial`, `ca_ruin_herald_0_approach`, `ca_ruin_herald_0_vault_room`,
  `ca_ruin_herald_1_edge2`). Boss check: its sun fire on the ring (`ca_ruin_herald_boss_stage`), 0 blocks differ after.
- Left as they are (cameras only): the compact gate's `_arena` camera stands inside the land (above);
  `ca_ruin_seraph_1_vault_room` has a crystal in front of the lens; the vault cameras show
  the antechamber and the treasury more often than the themed chambers (the tour takes the first room piece it finds).
