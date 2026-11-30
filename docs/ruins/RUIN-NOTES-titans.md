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
- **Buildings at the water's edge keep the skirt's shore** (sand up to their pad, 2.5 blocks round them); no `no_shore`.
- **Biomes:** warm and temperate coasts only (`beach`, `ocean`, `lukewarm_ocean`, `warm_ocean`, `deep_ocean`,
  `deep_lukewarm_ocean`). A cold coast's land is snowy, and the titan's tide refuses to rise where it would freeze.
- **Exclusion:** villages, 8 chunks (frost's), as a village's houses can reach a beach.
- **Loot:** R-1's scaffolding kept (it already follows the rule; the derived loot test passes).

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
