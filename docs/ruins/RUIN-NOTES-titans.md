# Ruin notes: the Titan shrines (R-2a: tide, storm, magma)

Per ruin: what was built, the decisions where the spec or the guide left room, deviations, find rates, known limits and
what the merge must know. Generators: `tools/ruins/tide.py`, `storm.py`, `magma.py`, sharing `tools/ruins/titan_kit.py`
(parametrised copies of frost's footprint, path, vault room, stair shaft, cap and statue builders; `frost.py` keeps its own,
as reviewed). Registrations: `ruins/site/TideSite`, `StormSite`, `MagmaSite`. Tests: `test/TideRuinTests`,
`StormRuinTests`, `MagmaRuinTests` (bands X 40000-42000, 42500-44500, 45000-47000; batches `ruins_<key>`,
`ruins_<key>_arena`). `tools/make_shrines.py`: `MIGRATED = {'frost', 'tide', 'storm', 'magma'}` (the old one-piece
templates and their `shrines/<key>` pools stay for old worlds).

## Tide shrine

**What it is.** A sunken temple of the tide on a sea shore: the core (77 x 77, three variants) has its floor at the
water's top, so the sea laps at one side and the land at the other. The old tide shrine's fight floor block for block
(prismarine floor, pillars at 12, dais, altar); a fight ring of dark prismarine and sandstone paving; a broken ring wall with
four gates (sea lanterns on the gate pillars, arches over some); round towers on the diagonals; drowned statues (one holds a
trident) at the north and south gates. Outer pieces: lighthouses and sea shrines on the wings, the cistern hall over the
vault, an arrival gate at the end of the approach. Vault: a spiral stair 16 down, the antechamber (sigil tablet), corridors,
the treasury (brine crawlers on watch), the drowned crypt (drowned) and the flooded cistern (a basin two deep, guardians in
it). Tablets: `tidecallers` (sea shrine, cistern), `sigil` (antechamber), `sleeper` (crypt), `keepers` (treasury).

**Decisions.**
- **The floor at the water's top** (`water: shore`, `level: surface`): the Tide Titan's tide is water placed into air on a
  floor no water gets into (`TideTitan.planLayer`, `floorTight`, `sideTight`), so the fight floor must be dry. On a shore the
  median surface is the water's top (62) or a little above; every find so far put the floor at 62.
- **`ground_level` 2 and an arcade under the floor.** Layers 0..1 under the floor: piers every 5 blocks, arch crowns
  between them on the grid lines, solid under what stands two or more high and under the broken edge; structure void
  between the piers, so at sea the water stays round them (on land the ground does). The foundation (`solid_depth` 64)
  carries every layer-0 block on down to the sea bed. 2, not more: the GameTests run on the superflat floor 3 above the
  world's bottom, and a layer under it would be cut off and read as floating by the audit.
- **A sunken terrace** beyond the floor's broken edge (template layers 0..1, structure void over it): one or two blocks
  under the water on the sea side, with broken columns rising out of the water, bleached coral, sea pickles and sea
  lanterns; the cover (`medium: water`) grows sea grass and kelp on it. On the land side it lies in the ground; the
  column stumps show above the grass.
- **Dead coral only.** Live coral dies out of water within moments (seen in the arena round trip: two fans died between the
  snapshots); the sea side gets its living colour from the cover.
- **Full blocks only within 22 of the altar** in the fight ring: a waterloggable block beside the tide's pool shrinks the pool
  away from it.
- **Paths: terrain matching with piers.** A shore ruin cannot know which of its four paths will cross the sea. A new
  processor, `celestialascent:piers` (`ruins/PierProcessor`, registered in `Ruins`, right after `terrain_steps`), builds piers
  under a path wherever it lies on water: pillars along its edges every 4 blocks to the bed, arches between, a deck under
  the middle. The path lies flush on the water's top as a causeway; on land nothing changes.
- **Buildings stand in the water on their foundations** (`no_shore: ["ruins/tide/"]`): with the skirt's shore the first tour
  showed grass islets round them (an ocean biome's shore is grass).
- **No waterlogging from the sea** (`liquid_settings: ignore_waterlogging`, a new structure option): the first tour found the
  vault flooded at a deep coast, where the jigsaw had put part of it in the open sea and every chest, lantern and slab placed
  where the water was came out waterlogged, pouring it into the sealed rooms. `tideVaultStaysDryInTheSea` builds the vault
  with water at every waterloggable block's place and finds none waterlogged and no water in it but the cistern's.
- **Biomes:** warm and temperate coasts only (`beach`, `ocean`, `lukewarm_ocean`, `warm_ocean`, `deep_ocean`,
  `deep_lukewarm_ocean`). A cold coast's land is snowy, and the titan's tide refuses to rise where it would freeze.
- **Exclusion:** villages, 8 chunks (frost's), as a village's houses can reach a beach.
- **Loot:** R-1's scaffolding kept (it already follows the rule; the derived loot test passes).

**Shots** (first tour, three sites: (-19824, 28032), (29680, 19696), (-38368, -22064); audits 0 floating bottom columns of
1584 to 1714, 0 blocks in the fight rings; the boss check: the tide rose round the titan on the real floor, filled its
circle, and the arena came back block for block). Fixed after it: the flooded vault, the grass islets, the gate arches full
of dirt on the land side (`titan_kit.open_arch`), the land left on the walls' stumps (`clear_above`).

**Find rate** (`sitebench tide_shrine`, dev world seed 1448277976, 3 areas of 81 cells round (3000, 3000), (-6000, 2000),
(2000, -7000)): as first written (biome share 0.4) 9 of 243 cells (3.7 %; refused mostly `biome`, 209: no coast in
reach); biome share 0.3 (shipped) 11 of 243 (4.5 %); spread 6 and rise 10 on top gave nothing more. The village zone takes
58 of 243 cells but only one site. Rarer than the old ocean shrine (any ocean cell): coasts are a small part of the world.
Five finds far out (-20000 30000, 30000 20000, -40000 -20000, 24000 -36000, -52000 8000) all found one, floor at 62, audit
0 of 2300-2450 bottom columns over open space.

**Retrogen:** the height correction reads a `level: surface` ruin at the water's top (`SiteCheck.groundY` without
`throughWater`) and keeps its floor offset (`floorOffset` = ground_level 2): median first-free 63 minus (minY 60 + 2 + 1)
= 0. `RetrogenTests` covers a surface water ruin end to end.

**Tests** (`TideRuinTests`): generates, vault, deterministic, altar where predicted, 64 starts, and the arena round trip:
the Tide Titan's stage change raises its tide on the real core (at least 220 water blocks, no flowing water, the reef
standing), and once it is gone the arena is as before.

## Storm shrine

**What it is.** A wind-scoured mountaintop sanctum (core 71 x 71, three variants, floor at the template's bottom layer as
frost's): the old storm shrine's fight floor block for block (calcite and copper, pillars at 12 with their rods and amethyst,
dais and altar); scorched paving in the fight ring (star-shaped splashes of basalt and blackstone where the sky struck,
broken rods lying on the ground, a copper bulb sunk in the floor here and there); a broken wall of tuff bricks banded with
oxidised copper, four gates with rods on their pillars and wind-torn banners on their outer faces, arches over some; rod
towers on the diagonals, one struck down to a stump with its top scattered black; storm-caller statues (polished tuff, a
copper head, a staff) at the north and south gates. Outer pieces: rod towers and weather chapels (copper roofs) on the wings,
the conductor hall (copper grates in its floor) over the vault, a long stair up the slope (approach 24 or 27 blocks, the
steps processor turns climbs into stairs) to an arrival gate. Vault of tuff and copper: antechamber (sigil tablet),
corridors, treasury, the capacitor hall (rows of lit copper bulbs, budding amethyst), the callers' crypt; storm wisps on watch
(`Guardian`), two per chamber. Tablets: `rodkeepers` (chapel, capacitor), `sigil`, `sleeper` (crypt), `keepers` (treasury).

**Decisions.**
- **The rods' ring.** The Storm Titan drives six rods into the floor 7 blocks round where it stands (nudged up to 2 blocks
  and 0.24 rad), only into air or low plants. The old floor already keeps the ring at 7 from the altar open (its amethyst
  stands at 8 to 12); nothing was moved. `stormRodRingIsOpenOnTheCore` checks every cell of the ring on six seeds (all three
  core variants): a full floor block, two blocks of air over it.
- **Guardians:** storm wisps only (no vexes: they fly through walls and out of the vault; no charged creepers).
- **Exclusion:** frost, 6 chunks (`D.structure_set(..., exclusion=('celestialascent:frost_shrine', 6))`), as the guide says.
- **Villages:** a find on a meadow lay on a village: its dirt paths floated 4 to 7 blocks over the arena, where the skirt
  had cut the land after the village's paths were laid on it. The set's one exclusion zone is frost's, so ruins got a new
  option, `"avoid": [{"set": "minecraft:villages", "chunks": 8}]` (`RuinStructure.Avoid`, see the guide): no start within 8
  chunks of a village cell whose biome takes a village. `stormKeepsOffVillages` checks both sides.
- **Loot:** R-1's scaffolding kept.

**Shots** (first tour, three sites in meadows and windswept hills, floors at 122 to 130; audits 0 floating, 0 in the rings;
the boss check: six rods round the titan, the arena restored block for block). Fixed after it: grass caps on the ring
wall's stumps where the hill rose higher than the wall (the skirt never cuts into a build, so its cut stopped a block
above the stumps): `clear_above` carves the land off everything standing beyond the fight ring; dirt under the gate arches
(`open_arch`); fresh orange copper keystones (now weathered), a busy black-and-white ring (now tuff and andesite), the
conductor hall's copper grates showing the dirt under them (now cut copper).

**Find rate** (`sitebench storm_shrine`, 3 areas of 81 cells): in the guide's mixed lowland areas ((3000, 3000),
(-6000, 2000), (2000, -7000)) 0 of 243 (no storm biome in reach: refused 235 `biome`, 8 `steep`). In mountain country
(round the three finds, (-27936, 40352), (29184, 16592), (-40976, -24928)) 8 of 243 accepted as shipped (spread 6, rise
and drop 10, biome share 0.8, min_y 85), 5 of them outside frost's zone, which takes 102 of 243 cells (42 %). Looser rules
(spread 7, rise and drop 12, biome share 0.7, min_y 80) found the same 8; stricter (spread 5, rise and drop 8) 5. The
biomes, not the rules, set the rate: the storm biomes are few, and flat ground among them fewer.

**Tests** (`StormRuinTests`): generates, vault, deterministic, altar where predicted, 64 starts, the rods' ring, the village
rule, and the arena round trip: the stage change grows at least 5 of the 6 rods on the real core, and once the titan is
gone the arena is as before.

## Magma shrine

**What it is.** A sunken forge-temple out on the Nether's lava sea (core 71 x 71, three variants). The old magma shrine's
fight floor block for block (polished blackstone, its bricks, gilded blackstone, magma rings; basalt and crying obsidian
pillars at 12 with lava cauldrons and shroomlights; dais and altar). Outer ring: a broken wall of blackstone bricks with
gilded traces and magma veins, gate pillars crowned with lava cauldrons, chains from the arches' keystones, forge towers (a
hearth and an anvil inside), titan statues with magma heads, and broken crane beams reaching out past the floor's edge with
chains hanging over the lava. Rigid causeways (5 wide, their edges broken, never their middle, lanterns on posts, three
blocks of air over them) lead to forge towers, forge shrines, the crucible hall and an arrival gate. Vault of polished
blackstone: antechamber (sigil tablet, a magma brood on watch), corridors, treasury (magma cubes), forge hall (anvils,
hearths, a brood and a blaze), the crucible (a lava basin two deep sunk into the floor, magma cubes in it). Tablets:
`smiths` (forge shrine, crucible), `sigil`, `sleeper` (forge hall), `keepers` (treasury).

**Decisions.**
- **A ceiling dimension:** no skirt, no terrain matching pieces, no terrain steps; every piece rigid, joined jigsaw to
  jigsaw (the buildings' door sockets at y = 0, so their floors line up with the causeways'; frost's y = 1 suits a building
  on a terrain matching path only). `fixed_y` 31: the floor replaces the lava's top.
- **Foundations on purpose:** basalt stilts every 4 blocks down through the lava to its bed with arches between (core,
  buildings, causeways: `solid_depth` 2, `max_depth` 24); where the bed lies deeper only the top layer is built.
- **Finding the lava sea:** with `fixed_y` nothing was sampled, so the core could land in the netherrack and carve its arena
  out of rock. New site rule `open` (see the guide): the generator's block at 31 lava or air with 8 of air over it on 85 %
  of the core's samples (radius 30) and 60 % of the ring's (to 64).
- **The fight ring open to its headroom:** two finds had netherrack overhangs in the ring (303 and 824 blocks over 1 high
  between 7 and 14 over the floor); the template now keeps the whole ring air to 15 over the floor (the rest of the disc
  to 8): on the open sea it is air for air.
- **Nether wastes only:** a find in the basalt deltas had 4144 blocks in its ring: the biome's own basalt columns, placed
  after the structures. The old shrine stood in both.
- **The floor the titan needs:** within 16 of home its stage-2 cracks take its shrine's own stone (polished blackstone, its
  bricks, gilded blackstone) or natural ground, beyond only natural ground: the terrace is shrine stone to 16, the ring
  beyond blackstone, basalt, netherrack and magma; the avenues inside the ring natural blackstone. The fist charge stops
  before lava and drops: the floor is solid to the disc's edge (31 to 37). `magmaFightFloorCracksAndHoldsTheCharge`
  checks both on six seeds.
- **No lava in the core** (only lava cauldrons): no fire, nothing to be knocked into inside the arena.
- **The Nether's lava springs sealed:** the first tour found lava falls from the ceiling pouring onto the fight floor in two
  of three arenas (springs are placed after surface structures). New processor `celestialascent:seal_springs` in the core's
  list turns every lava source with air beside or under it over the core's columns (2 to 96 blocks over the floor) into
  netherrack; the ruin's step is `top_layer_modification`, after the springs. `magmaSealsTheSpringsOverItsFloor`.
  Springs outside the core's 71 x 71 columns are not sealed: a fall landing just beyond the disc's edge can still spread
  onto the outer floor.
- **Loot:** R-1's scaffolding kept.

**Shots** (first tour, three sites: (-2688, 4608), (4032, 2832), (-5632, -3728); audits 0 floating, 0 in the rings after
the headroom fix; the boss check: cracks on the real floor, the arena restored). Fixed after it: the lava falls (above), an
outer building in the netherrack shore (the open ring widened to 64), overhangs and basalt columns in the ring (headroom,
nether wastes only).

**Find rate** (`execute in minecraft:the_nether run celestialascent ruins sitebench magma_shrine`, 3 areas of 81 cells
round (400, 400), (-800, 300), (300, -900)): before the open rule (biome share 0.7 only, basalt deltas still in) 141 of 243
(58 %); open 8 / 0.85 / 0.5 within 50: 51 (21 %) with the deltas, 39 (16 %) in the wastes alone; as shipped (open 8 /
0.85 / 0.6 within 64) 32 of 243 (13 %, refused about 80 `closed`, 140 `biome`). Stricter rings cost more: 0.7 within 64
gave 24, 16 blocks of air over the floor 24, 24 blocks 14.

**Tests** (`MagmaRuinTests`): generates, vault, deterministic, altar where predicted, 64 starts, the fight floor, the site
rule (a synthetic Nether: found on the open sea, refused in rock, moved off a shore), and the arena round trip: the stage
change cracks at least 20 cells of the real core into magma, and once the titan is gone the arena is as before. The flat
overworld test level has no lava and no ceiling: those are checked in the shots.

## What the merge must know

**Shared files touched** (all additive, each in its own hunk):
- `ruins/Ruins.java`: two processor registrations, `piers` (`PierProcessor`) and `seal_springs` (`SealSpringsProcessor`).
- `ruins/SiteRules.java`: a new optional component `open` (`OpenRule`, default `NONE`); the old 15-argument constructor
  stays, so every `new SiteRules(...)` elsewhere compiles unchanged. `ruins/SiteSearch.java`: `Terrain.open` (a default
  method), `Reject.CLOSED`, the open rule in `rate` and `coarse` (only when `fixed_y` and `open` are set).
- `ruins/RuinStructure.java`: optional `avoid` (`Avoid`) and `liquid_settings`; the old 7-argument constructor stays;
  `avoids(ctx)`, `liquids()`; `findGenerationPoint` checks `avoid` first. `ruins/RuinPlacer.assemble` uses the owner's
  liquid settings. `ruins/RuinCommands.java`: `sitebench` passes the open rule through and counts the sites `avoid` keeps
  off (a longer line).
- `client/RuinTour.java`: cameras under a ceiling (`ceiling`, `CEILING_UP`, `surfaceY`); nothing changes under the sky.
- `test/FailedTestCleanupTests.java`: the running nested test stands 24 blocks above the failing one, not one grid step
  east (with 863+ tests the cleanup test lands at the grid's east edge, where the neighbour's chunks did not tick and it
  never started: the suite failed there every run). The other lanes hit it too.
- `tools/ruins/data.py`: `ruin_structure(..., avoid=, liquid_settings=)`. `tools/ruins/preview.py`: the titan shrines'
  colours. `tools/make_shrines.py`: `MIGRATED = {'frost', 'tide', 'storm', 'magma'}`.
- `docs/ruins/RUIN-GUIDE.md`: piers, the open rule, sealed springs, the tour under a ceiling, `avoid`, liquid settings.
- `src/generated` lang files: regenerated on the unchanged base 115bf28; run `runData` again after the merge.

**Own files:** `tools/ruins/{tide,storm,magma,titan_kit}.py` and their data under `ruins/{tide,storm,magma}/`;
`ruins/site/{Tide,Storm,Magma}Site.java`; `test/{Tide,Storm,Magma}RuinTests.java`; `ruins/PierProcessor.java`,
`ruins/SealSpringsProcessor.java`.

**Tours.** Three tours ran, each at the same 3 sites per ruin (shots backed up in the session's scratchpad, `ra/shots1..3`):
the first found what is fixed above; the second confirmed the fixes and showed dirt lumps in the storm ring wall's gaps and
magma buildings half buried in the shore rock (`clear_disc`, `envelope`); the third, after those: all nine audits 0 floating
bottom columns and 0 blocks in the fight rings, the three boss checks restored block for block. Best shots per ruin:
`ca_ruin_tide_0_aerial`, `tide_2_aerial` (the shore, the sea side's causeways), `tide_0_vault_room` (dry, crawlers on
watch), `tide_boss_stage` (the pool round the titan on the real floor); `storm_0_aerial`, `storm_1_arena`,
`storm_boss_stage` (six rods); `magma_1_top`, `magma_0_arena`, `magma_boss_stage` (cracks), `magma_1_approach`.

**Known limits.**
- Magma: where a causeway runs into the netherrack shore, its building now stands in a carved niche, but the rock above
  can still hang over it (the third tour's first site: the outer camera was in the rock); the vault of that site lies in
  the shore as the spec wants. Not fixed: the site rule would have to refuse every shore within 64.
- Tide: coasts are rare (about 4.5 % of cells in mixed land); a site's land side can rise up to 8 blocks over 44, and the
  skirt then cuts a broad apron. Paths over water lie flush on the water's top with piers under them; a path ending in
  deep water (over 24) gets only a deck.
- Storm: few cells (the storm biomes are few; frost's zone takes 42 % of them). The rods' ring is kept by the old floor.
- Magma: lava falls landing just outside the core's columns can still reach the outer floor; lava sea under a causeway
  deeper than 24 gets only the deck under it. The GameTests cannot see the Nether: its lava, ceiling and springs are checked
  in the shots (and by the synthetic site and spring tests).
- The vault tests build in the superflat test world's air; a scan over a vault piece one block thick must not use an
  inverted range (it walked off across the world and hung the batch: `tideVaultStaysDryInTheSea` guards it).

## Fix round (after the R-2a review)

**Storm: more shrines, on high ground** (the Storm Titan is summoned only at a shrine, and the primordial core needs all four
titan cores).
- Frost and villages by the ruin's own biome-aware `avoid` (vanilla's frost zone took 102 of 243 mountain cells whatever
  their biome); biomes added: windswept forest, savanna plateau, cherry grove (windswept savanna was in already; the cold
  highlands, frozen peaks, snowy slopes and grove, stay the frost shrine's); biome share 0.5 and min_y 78 (the review said
  about 0.6 and 80; the first bench at 0.6: the full shrine on 8 of 243 mountain cells and 5 of 486 mixed ones, before the
  centre check and the fallback); search radius 40 (range 72 + 40 + 16).
- `high_ground` (new site rule): the core at most a block under the median of the land round it, higher candidates first;
  the land may fall 14 round it, so the approach climbs.
- A compact fallback in the same set, `storm_shrine_compact` (weight 1 against 4): the same three cores without wings and
  approach (`core(v, compact=True)`: the north socket only, the other avenues end in the disc), the vault wing alone; spread
  13, rise and drop 20, biome share 0.2, min_y 70. In the `storm_shrine` structure tag (ShrineMaps, StructureSurvey and the
  tour find it there) and with its own biome tag. Vanilla's `ChunkGenerator.createStructures` draws a set's structures by
  weight and, when the drawn one's `generate` gives no start, removes it and draws again (read in the 21.1.219 sources), so
  the compact one gets every cell the full shrine cannot use.
- The fight ring calm: tuff bricks, 7.3 to 7.6 % variants (polished tuff, a few deepslate tiles, three small scorch marks,
  waxed weathered copper accents on the circle at 21); polished deepslate terrace; open to 15 over the floor. Every copper
  block waxed (lightning scrubs unwaxed copper orange). Bare rock (stone, andesite, gravel, tuff) in the broken edge's gaps,
  so the skirt levels the whole disc (the first try had grass and coarse dirt there: a cherry tree grew in a gap and its
  leaves reached into the fight ring, seen in the re-tour).

| Storm (`sitebench`, with the biome check at the core's centre) | full shrine | the whole set | mean distance (set) |
|---|---|---|---|
| before (round 1, no centre check): mountain areas | 5 of 243 (2.1 %) | - | about 1.3k |
| mountain areas ((-27936, 40352), (29184, 16592), (-40976, -24928)) | 7 of 243 (2.9 %) | 13 of 243 (5.3 %) | 830 |
| mixed sample (the guide's 3 areas, (-15000, 12000), (18000, -14000), (9000, 21000)) | 7 of 486 (1.4 %) | 18 of 486 (3.7 %) | 1000 |

The compact fallback gives 6 of the 13 mountain sites and 11 of the 18 mixed ones. Mean distance: half the cell (384) over
the root of the share. The biome is still the main refusal (65 to 78 of 81 cells per area).

**Tide.** Villages by `avoid`; skirt margins 24 and 20 (max_distance 80); the land rising at most 6 within 50; sand in the
broken edge's gaps; path steps placed in the sea waterlogged (no air pocket). Find rate with the centre check, 6 areas:
14 of 486 (2.9 %, mean distance 1130); the guide's 3 areas: 8 of 243 (3.3 %; round 1: 11 of 243 without the check, the
village zone took 58 cells). One site per area was refused by the centre check.

**Magma.** `exclusion_zone` minecraft:nether_complexes, 6 chunks (the ruin is placed after every vanilla structure; its air
cut through bastions and fortresses); outer share 0.7; springs sealed round the outer buildings and causeways (margins 6
and 4). Find rate (3 areas, centre check): 18 of 243 (7.4 %, mean distance about 700 Nether blocks); the zone takes 57 of
243 cells; round 1: 32 of 243.

**Codex.** `GuideChapters` (Finding the shrines, EN and DE): tide on warm and temperate coasts, storm on the highlands'
high ground with its new biomes, magma on the nether wastes' lava sea; lang regenerated.

**New tests.** Storm: `stormStandsOnHighGround`, `stormSetHoldsItsCompactFallback`, `stormCompactGenerates`,
`stormCompactIsTheSameInAnyChunkOrder`, `stormCompactAltarLandsWherePredicted`, `stormCompactStartsAlwaysHaveTheirVault`,
`stormCompactArenaRestoresOnTheRuin`; `stormKeepsOffVillages` now also fails if the biome is ignored (an ocean biome source:
free). Magma: `magmaKeepsClearOfNetherComplexes` (the real Nether's grids), `magmaRingIsAirToItsHeadroom`,
`magmaOpenRuleReadsTheRealNether` (the real `Terrain.open` against generated chunks), `openRuleNeedsAFixedHeight`,
`magmaSealsTheLavaItsOwnCutOpens`. Tide: `tidePathIsACausewayOverWater`, `tideLandSideIsGradedWithoutLoneColumns`; storm:
`stormLandRoundTheDiscIsSmooth` (both: hilly land with trees and a bush at chunk borders, chunk by chunk; no column 2 over
all four neighbours, no cut of 3 between natural columns, no bank of 2 over the floor).

**Re-tour (all three, 3 sites each, plus the storm fallback at (-40128, -19904)).** All ten audits 0 floating bottom
columns; the three boss checks restored block for block. Two audits showed 1 block in a fight ring, both found in the saved
world (`ra/ringscan.py` in the session's scratchpad reads the region files):
- storm site 1 (a cherry grove): cherry leaves at 24.4 from the altar, 8 up, from a cherry tree on a gap's coarse dirt at
  32: the gaps are bare rock now.
- magma site 2 (by a shore; outer share 0.7 moved it 12 blocks): netherrack at 22.8, 9 up, and two falls from 46 onto
  the fight floor (the boss shots show the lava on it). The ring's template air, cut into an overhang, opened lava closed
  in the rock just over it (the seal looked at the world only, so it saw a closed source), and a plug set at a source the
  template clears stood in the ring. `seal_springs` now counts the piece's own blocks as they will stand.
- the tide test above failed on the bush's leaf columns: the skirt left a column with leaves on its ground alone when it
  could not take their tree, and in world generation always (a neighbouring chunk's bush); such a column stood 2 over the
  land cut round it, the lone 1 x 1 columns of the review's `tide_1_edge`. `RuinSkirtPiece.clearTree` now clears leaves
  no log holds (live world) or lying on the ground (world generation) and cuts the column; trunks, players' leaves and
  kept trees keep theirs.
The compact fallback: the audit is clean (9 pieces, 0 of 3790 floating, 0 in the ring) and its arena round trip restored
block for block; its approach shot is dark (it has no approach, and the tour's fallback camera, 60 out and 20 up, stands
in the hill).

**Second re-tour (after those three fixes, the same ten sites).** All ten audits 0 floating and 0 blocks in the fight
rings (storm site 1 and magma site 2 included); the three boss checks restored block for block. Magma site 2 in the saved
world: no flowing lava and no open source within 38 of the altar (85 lava blocks over the floor within 40, all closed in
the rock; before: 433, two falls on the floor). Storm site 1's approach climbs through the cherry grove. Best shots
(scratchpad `ra/shots_fix2`): `ca_ruin_tide_0_aerial`, `tide_2_aerial` (the land side graded, sand to the shore),
`tide_boss_stage`; `storm_1_aerial`, `storm_1_approach`, `storm_0_arena` (the calm ring), `storm_3_aerial` (the compact
fallback on its hill), `storm_boss_stage`; `magma_1_top`, `magma_2_aerial`, `magma_boss_stage`, `magma_0_outer`.

**Code.** The helpers the three scripts shared (pool ids, the disc's geometry, the old arena, niches, vault rooms, piers,
processor lists) are in `titan_kit`; the outputs regenerated byte-identically before this round's changes.

**For the merge (new in this round).** `SiteRules` gained a 17th component, `highGround`; the codec reads `open` and
`high_ground` through one nested map codec (a group takes 16 fields at most); the 15- and 16-argument constructors stay.
`SiteSearch.Reject.LOW`. `RuinCommands.sitebench` prints more (centre check, the set, distances). `RuinTour`: `find` looks
the structure tag up, `clearEye` under a ceiling (small hunks, next to `surfaceY`). Lane C's `RuinStructure` constructor
(`skyIsland`) and this lane's `avoid`/`liquid_settings` meet in one constructor at integration.
`RuinSkirtPiece` (shared): `clearTree` (new, next to `removeTree`) replaces `worldgen || !removeTree(...)` at the two tree
checks in `postProcess`, and two doc paragraphs say so; every lane's skirt gets it (frost and the other lanes' tests pass:
896 of 896).

## Second fix round (after the re-review)

**Tide ring.** The ring was 74 % off its base (salt and pepper). Now prismarine bricks with about 10 % variants (`RING`
46:2:1:1 plus 2 % aging), the terrace dark prismarine 24:1 (3 % off), the paving 12:1:1; no coral or plain sandstone in
the paving (coral stays in the rubble beyond `FULL_R`), aging 0.02; sea lanterns every 20 degrees on the circle at 21
(`ring_floor`, 16 of them: the two on the east and west avenues give way to their paving). Every block a full block.

**Findability.** `SiteSearch.rate` refuses a candidate whose middle is off the biomes and the search moves on to the next
one. It recovered two tide cells over the six areas; storm had none to recover (0 off-centre with biome share
0.5), its compact (biome share 0.2) some. The tide stayed under 4 %, so it has a compact fallback too:
`tide_shrine_compact` (the core without wings and approach, the cistern hall straight at the north gate: no path, so the
vault fits within 64 of the altar), search radius 40, max_distance 64, the same site rules otherwise (the main refusal is
no coast within reach), weight 1 against 19, in the `tide_shrine` tag. Storm's compact weight is 19:1 too.

| Rates (`sitebench`, centre check) | before | now | mean distance (now) |
|---|---|---|---|
| Storm, mountain (3 areas): full shrine | 7 of 243 (2.9 %) | 7 of 243 (2.9 %) | 1130 |
| Storm, mountain: the set | 13 of 243 (5.3 %) | 15 of 243 (6.2 %) | 770 |
| Storm, mixed (6 areas): full shrine | 7 of 486 (1.4 %) | 7 of 486 (1.4 %) | 1600 |
| Storm, mixed: the set | 18 of 486 (3.7 %) | 20 of 486 (4.1 %) | 950 |
| Tide (6 areas): full shrine | 14 of 486 (2.9 %) | 16 of 486 (3.3 %) | 1060 |
| Tide: the set (with the compact) | - | 20 of 486 (4.1 %) | 950 |
| Magma (3 areas, Nether blocks) | 18 of 243 (7.4 %) | 12 of 243 (4.9 %) | 860 |

The set counts a cell once when either shrine has a site there; the compact alone has 8 of the 15 storm mountain cells,
13 of the 20 mixed ones and 4 of the 20 tide cells (where both fit, the full shrine gets 19 in 20).

**Magma.** The zone round the nether complexes is 8 chunks (it takes 94 of 243 cells; 57 at 6): over 841 magma cells of
the real Nether, with 6 two fortress bridges crossed a core's box at 7 chunks. At 8 one fortress bridge still crosses a
core's box at 9 chunks, but in its empty corner 17 blocks over the floor, where the ruin places nothing:
`magmaCoreTouchesNoNetherComplexPiece` checks every block the ruin places (air included, every piece) against the
complex's pieces as vanilla draws the complex. Magma blocks in the fight ring about 2 % (8 % before; they burn), 8 % beyond.

**A flaky storm arena test.** `storm(Compact)ArenaRestoresOnTheRuin` wanted 5 of the 6 rods; one run in about fifteen grew 4
(the ring starts at a random angle round the titan, 7.5 in front of the altar; the dais and an old pillar can each take
an angle, a storm point strikes there instead). It wants 4 now.

**Spring seals.** A piece that seals with a margin gets its box widened by it (`SealSpringsProcessor.widen`, called in
`RuinStructure.pieces`; AT on `SinglePoolElement.processors`), so it is placed in every chunk the margin reaches.
`magmaSealsItsMarginInChunksNoPieceReaches` builds a spring in the chunk off the core's corner that only the margin
reaches: sealed (it stayed before).

**Tests.** `stormStandsOnHighGround` on a mesa: with the rule on top, without it and with max_below alone (weight 0) on the
low land (designed with a port of the search, `ra/sitesim.py` in the session's scratchpad); `stormSetHoldsItsCompactFallback`
compares biome ids and the avoid lists as the codec writes them, and checks a chunk near a village start refused by
both; `RuinSites.byStructure` finds the compacts' sites (`RuinSite.fallbacks`). `skirtClearsLeavesLyingOnTheGround`
runs `clearTree`'s world generation branch on a live level (`RuinSkirtPiece.clearTreeAt`): the natural leaf on the
ground goes although a log holds it, the log and persistent leaves stay; a live world takes the tree whole. The tide
compact has the storm compact's tests, the arena with the pool checks (220 water, none flowing, lossless restore).

**Cameras.** `RuinTour.clearEye`: under a ceiling every eye walks toward its target to open air with 6 blocks of air
over it (as before); under the sky an eye walks when it is buried (a solid block, leaves, a log) or under the heightmap
with leaves (a crown, a cave in the hill), to open air over that heightmap; the edge cameras are not taken under an
overhang. Two short camera checks after the re-tour (the first rule walked every overworld eye and took `storm_0_edge2`
into the ruin; the second moved only buried eyes and left `storm_0_approach` in a gap of a crown and `storm_3_approach`
in a cave): now `storm_0_approach` looks up the hill at the shrine, `storm_3_approach` over the compact, `magma_2_approach`
through the gate down the causeway, `magma_2_edge2` from the lava sea, and the edge and ground cameras keep their spots
(`storm_0_edge2`, `tide_1_edge2`, `tide_1_hall_ground`). Shots: scratchpad `ra/shots_f2cam2` (and `ra/shots_f2cam1`).

**Re-tour (all three, the tide and storm compacts).** All 11 audits 0 floating and 0 blocks in the fight rings; the three
boss checks restored block for block. The tide ring reads calm: prismarine bricks, the dark terrace, a ring of sea
lanterns (`tide_0_arena`, `tide_boss_stage` on the compact). The tide tour's second and third origins now find a compact
in a nearer cell (the set's 19:1 still lets the compact win where the full shrine finds no coast): its cistern hall
stands at the north gate on the shore (`tide_1_aerial`, `tide_1_hall`). Magma site 0 moved (the zone of 8 took the old
cell). Shots: scratchpad `ra/shots_f2`.

**For the merge (new).** `RuinStructure.pieces` calls `SealSpringsProcessor.widen` (one line); the AT line;
`RuinSite.fallbacks` (a default method) and `RuinSites.byStructure` (one line); `RuinSkirtPiece.clearTreeAt` and the
clearTree docs; `SiteSearch.rate` (two lines). B's `clearEye(ServerLevel, eye, target)` replaces this lane's at
integration (as decided); its open-air rule for the overworld and under a ceiling is what this lane's tour needs.
