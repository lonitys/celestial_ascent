# Ruin notes: the End capital and the Abyss citadel (R-2b)

Lane B of Ruins 2.0 (worktree `C:\modwork\ca_feature\ruins2-b`, branch `feature/ruins-2b`): the ruined capital of the
Ender Empire (the Sentinel Construct and the Ender Colossus) and the new Abyss citadel (the Void Sovereign). One section
per ruin; what the merge must know is at the end.

## The ruined capital

Generator `tools/ruins/capital.py`; registrations `ruins/site/CapitalSite.java`; tests `test/CapitalRuinTests.java`
(batches `ruins_capital`, `ruins_capital_arena`, `ruins_capital_throne`; X band 50000 to 53000).

### What it is

A city quarter of the Ender Empire on its End island, about 100 blocks across (the core 99 x 99, its ground an irregular
disc of radius 38 to 44 that runs out to the template's edge along three avenues), plus broken bridges off the avenues'
ends and a vault under the city.

- **The Sentinel's plaza** (the main arena, the core's middle): the Pylon of the Throne on a 5 x 5 dais with four end-rod
  obelisks, an inlaid mosaic floor of purpur, obsidian and crying obsidian to radius 12.5 (eight purpur pillar spokes),
  the fight ring to 17.5 paved (end stone bricks and purpur: obsidian there read as holes in the first tour) and strewn with one-high rubble (slabs, fallen stairs and end rods, shulker boxes), a purpur
  curb.
- **The throne hall** (the Colossus's arena), north of the plaza and part of the core: a roofless hall, interior 25 x 25
  round the Empty Throne, walls two thick (purpur inside, end stone bricks outside, an obsidian base course), at least 9
  high all round (broken higher up; variant c has a great breach high in the east wall), purpur pillar pilasters with end
  rods, magenta windows, buttresses outside, four corner piers rising to 21 with broken ribs reaching in high over the
  fight floor (above its headroom of 14), soul lanterns on chains from the ribs (variant a). The throne stands in the
  middle on a 5 x 5 obsidian dais with steps before it and a high back of purpur pillars and end rods behind it. The
  floor is the old capital's checker of purpur and obsidian with a magenta carpet aisle from the gate to the steps. Seven
  blocks before the throne (where the throne calls the Colossus) lies the **portal ring**: an obsidian star (the two
  squares the Colossus's intro portal draws) in a crying obsidian rim, with twelve End portal frames round it (half with
  their eyes). The gate (7 wide, 8 high) faces the plaza, sealed by the Imperial Barrier, under an arch with a dragon head.
- **The quarter**: avenues east, west and south out to the template's edge (end stone bricks between purpur kerbs); the
  Pylons of Craft and Trade on raised plazas west and east (as in the old capital: obsidian in a purpur rim, end rods on
  corner pillars; the relic pedestal on the trade plaza); the forge beside the craft pylon (a chimney, damaged anvils, a
  blast furnace, a soul campfire), market stalls of purpur slabs on pillars beside the trade pylon (shulker boxes as their
  wares); the treasury over the vault (south-west); ender-city towers (two standing, 13 to 24 high, magenta slits and end
  rod crowns; in variant c one stands and the others lie broken across the streets as fallen sections of purpur pillars);
  9 to 11 ruined houses (end stone brick walls on purpur pillar corners, purpur floors, flat roofs fallen in); guard
  statues at the avenues' mouths (purpur robes, a dragon's head for a helm; spear, orb or broken); rubble and shulker
  boxes; dead chorus (flowers at age 5, so it never grows into the streets) on end stone patches near the edge.
- **Broken bridges** (pool `bridges`, three variants): off each avenue's end, 7 wide, their deck at the avenue's height,
  a pier under the root (the island takes it where there is land; over the void it hangs as built), parapets of end
  stone brick walls with purpur posts and end rods, the far end broken off (b: it sags a block first; c: a gate arch over
  the root). Rigid, no foundation, `over_void` (RUIN-GUIDE "The End and the void"). Where the island's land reaches into
  a bridge (an avenue that ends on land, not at the island's edge), every block of it inside the land turns to end stone
  (a vanilla rule processor: any block, where the world's block is end stone): it shows over the void or over lower land
  only, never as a trench cut into a hill (the first tour's second site had one).
- **The vault**: from the treasury a ladder (the core's socket, its final state a ladder) drops into the treasury gate
  (the sigil tablet, a reliquary niche), a spiral stair of purpur goes down 13 blocks, then the antechamber (two chests,
  the pylons tablet, an enderman), and up to three chambers (hoard, archive, armory) with corridors, running north under
  the city. Guardians: endermen and shulkers (persistent), Riftlings in guardian mode.

### Decisions

- **Both arenas on the core.** The guide planned the throne hall as a piece of its own. It is part of the core instead:
  - A separate hall would stand outside the core's box (jigsaw children never overlap their parent's box), so 35 + 30
    blocks out: beyond the ~56 blocks the star gate's exclusion leaves the capital (RUIN-GUIDE "Overlap and spacing").
  - Only the core is sampled by the site search and blended by the skirt: a hall hung off the core would be neither (it
    is no surface piece), so it could stand over the void or cut into a hill.
  - The Pylon of the Throne's restore clears barriers within 48 blocks: in the core the gate is 18 from it, always.
  `RuinArena` handles it: both arenas have `piece` null; the plaza is listed first (`Case.main()`), the hall is found by
  its altar (the Empty Throne) in the core's box.
- **The throne in the middle of the hall** (in 1.x it stood at the north wall): `RuinArena` measures a ring round the
  altar, so the throne needs open floor on every side; and the Colossus has room round it for its pillars (10 out, closer
  if need be) and its guards (6 to 9 out). It still calls the Colossus 7 blocks before it, onto the portal ring.
- **Arena numbers.** Plaza: fight floor 12.5, ring 17.5 (the Sentinel's largest arena edit, its pylons 9 out, plus 4 as
  the spec says, with room), altar 2 over the floor (the pylon on its dais), headroom 14. Throne hall: fight floor 10.5,
  ring 11.5 (the interior is 12 to each side; the pilasters and piers stand beyond the ring), altar 2 over the floor,
  headroom 14 (no roof over the fight floor; the ribs and hanging lanterns are at 16 and up).
- **The three pylons** stay as in 1.x (craft, trade, throne): the Pylon of the Throne is the plaza's altar; craft and
  trade stand on their plazas 30 blocks out, where their Sentinels fight in the streets. Each calls its Sentinel 3 blocks
  south of itself as before.
- **The barrier.** The gate is filled with Imperial Barrier (inner course), the walls stand at least 9 high all round:
  the hall is sealed until the Pylon of the Throne is restored (`capitalThronePylonOpensTheHall` restores the other two
  first, the barrier stays, then the throne's: it is gone). The roofless hall can be climbed into over its walls, as the
  1.x hall could through its roof hole; the throne works without the barrier gone (1.x).
- **Ground level 0, no underside.** The floor is the core's bottom layer (frost's way): the shared `generates` and the
  audit read layer 0. Over the void a core edge would float, so the site keeps the core on its island (`min_solid` 0.95).
- **The core carves its own air** over every column with something built on its floor, up to 12 blocks, and both arenas
  to 14: the skirt cuts the land only over the core's bare floor and leaves any column with a block on it alone
  (`RuinSkirtPiece`: "only natural land above its ground layer goes, where its template has nothing there"). The first
  tour's find showed end stone hanging over rubble in the plaza ring where the island stood higher than the ring's air
  (3 then): 1 to 5 blocks over 1 high in three of four sites. Frost's ring air reaches 6, enough for its spread of 5.
- **No foundation over the void**: the bridges have none; the core has one (it fills dips under the floor as it is
  placed; the skirt levels the land after).
- **Chorus**: vanilla chorus grows on end stone after structures. The arenas and the hall have no end stone (paving), so
  none grows there; the quarter's edge has bare end stone, where it may.

### Site and find rate

`sitebench` in the dev world's End (seed 1448277976; 3 areas of 81 cells round (3000, 3000), (-6000, 2000),
(2000, -7000); about 80 of the 243 cells are refused for their biome in every variant):

| Rules | Found |
|---|---|
| R-1d sketch: core 30, step 6, spread 6, outer 48, drop 8, void ignore 0.85, search 24/12 | 80 of 243 (33 %) |
| core 40, spread 7, outer 56, rise 8, drop 12, void ignore 0.95, search 24/12 | 61 (25 %) |
| the same, void ignore 0.90 | 69 (28 %) |
| core 36, spread 8, outer 52, void ignore 0.95, search 24/**8** | 79 (33 %) |
| core 40, void ignore 0.95, search **16**/8 | 56 (23 %) |
| core 42, step 6, spread 8, outer 56, rise 8, drop 12, void ignore 0.95, search 24/8 (first tour) | 68 (28 %) |
| the same, void ignore **1.0** | 53 (22 %) |
| the same, sample step 5, void ignore 0.97 | 58 (24 %) |
| core 44, void ignore 1.0 | 43 (18 %) |
| core 46, void ignore 1.0 | 42 (17 %) |
| **final**: core 42, step 6, spread 8, outer 56, rise 8, drop 12, void ignore (depth 24, min_solid **1.0**), search 24/8, water any, biome share 0.7, min_y 30 | **53 (22 %)** |

The old one-piece capital had no site check (every cell in the right biomes, about 67 %, many of them hanging over the
void). The finer search step (8) buys back most of what the bigger core costs. With `min_solid` 0.95 (28 %) the first
tour's first site (core_a at 4636, 63, -3508) had its south-east edge over the void: floor patches with the foundation's
end stone hanging under them (`ruins column`; the audit does not count them, the foundation fills under them). Every core
sample on the island (1.0) leaves those sites out, at a cost of a fifth of the finds; the edge between samples (6 apart)
can still overhang by a few blocks. Raising `core_radius` further (to cover the hall's back corners, 48 out) costs more
than it buys. **For the coordinator:** 0.95 gives 28 % with rare overhanging edge patches; 1.0 gives 22 % without (my
choice: the user asked for integration first).

Range: `max_distance` 72 + search 24 + skirt margin 14 = 110 (of 128). The pieces reach at most 56 blocks from the core's
middle (the core's half width 49 plus the longest bridge, 7), the guide's plan against the star gate.

## The Abyss citadel

Generator `tools/ruins/citadel.py`; registrations `ruins/site/CitadelSite.java`; tests `test/CitadelRuinTests.java`
(batches `ruins_citadel`, `ruins_citadel_arena`; X band 54000 to 56300). New in 2.0: structure `abyss_citadel`, its set
(spacing 32, separation 12, salt 715265001) and biome tag (`celestialascent:abyss`).

### What it is

A dark fortress in a cave hall the citadel carves itself out of the Abyss's rock at `fixed_y` 16 (the hall's floor), about
75 blocks across, with galleries, outposts and a vault through the rock round it.

- **The hall** (the core, 75 x 75, `ground_level` 8): an ellipsoid dome of radius 32.5 (wandering by up to 1.6 with the
  angle), 26 high over the middle, its shell of abyssal stone (with blackstone and obsidian) two to three thick; the
  shell's floor (layer 0) under the whole hall.
- **The throne floor** (the arena): a flat disc of radius 19.5 at the floor's height: obsidian bands at radius 6, 12 and
  18 (where the abyssal throne's rings run), blackstone bands, crying obsidian veins along eight spokes; two layers of full
  blocks (polished blackstone and obsidian, deepslate tiles) under it. In the middle a low dais (5 x 5 less its corners)
  with the **anchor stone** (a lodestone, what the arena is measured from) and the Sovereign's seat behind it (an obsidian
  throne with a crying obsidian crest), amethyst on the dais's corners.
- **Eight void-crystal braziers** on a ring at 22.6 (a polished blackstone plinth, soul fire on crying obsidian, amethyst
  on its corners, walls round the basin).
- **The chasm** round it (radius 24 to 27.5, 6 deep): crystals on its walls, crying obsidian glowing in its rubble; the
  north and south causeways cross it whole, the east and west bridges are broken in the middle (a gap of one or two).
- **The outer terrace** under the falling dome: a broken curtain wall, four round towers (their inner sides taken by the
  chasm), twelve obsidian columns with crying obsidian bands rising into the dome, amethyst hanging from the dome over the
  terrace and the chasm (never over the fight), a gatehouse at the south tunnel's mouth.
- **Four tunnels** through the shell to the template's edge, at the floor's height: south, east and west into galleries
  (pool `wings`: straight with a niche, across a chasm on a broken bridge, half fallen in), each ending at an outpost
  (pool `outposts`: the wardens' guard hall, the shrine of the void with its great brazier); north a gallery to the
  **reliquary** (the vault's hall), from which a spiral stair goes down 16 blocks to the vault: an antechamber and up to
  three chambers (the ossuary, the chain hall with its empty cage, the scriptorium).
- **Openings**: every carved space has a closed shell (`seal()`: every structure-void cell within one or two blocks of
  its air becomes shell), except at the templates' edges: the outposts' exits run out to their template's edge and open
  into whatever lies there (the rock, or one of the Abyss's caverns), so the citadel can be found from the caves.
- **Guardians**: Void Wraiths in a new guardian mode (no Sovereign; they keep watch at their posts), one or two per room.

### Decisions

- **fixed_y 16** for the hall's floor: the guide's band is 0 to 40, and the Abyssal Beacon works only at height 40 or
  lower (a player on the floor stands at 17). The dome reaches 42, the vault about -1: well inside the caverns' band
  (-40 to 104), far from the bedrock (-60 and 123).
- **The arena** is measured from the anchor stone, a lodestone on the dais (the Sovereign has no altar: its beacon works
  anywhere in the Abyss). `RuinArena("throne floor", null, lodestone, 5.5, 20.5, 2, 18)`: the fight floor's radius 5.5
  covers only the dais, so the ring (nothing over one block high) runs from 5.5 to 20.5, over the whole stretch the
  abyssal throne crumbles (6 to 18 round the Sovereign) and more. Headroom 18 (the dome is 20 high at the ring's edge).
- **Abyssal stone only in the shell**, never on a floor anyone walks on: it cracks under standing players outside fights
  and the throne skips cracked blocks. The throne floor, the terrace, the causeways and the galleries are blackstone,
  obsidian and deepslate; the two layers under the throne floor are full blocks (polished blackstone, obsidian,
  deepslate tiles), so the throne and the collapse always find a full block under the floor.
- **A closed shell** (the guide): `seal()` grows a shell of one or two blocks round every carved air space of every piece,
  through the piece's own blocks; structure void is left only outside it. The rock under the hall is solid down to the
  shell's floor (a cavern under the hall meets a closed block, not a plate hanging under the floor). The test
  `citadelShellsAreClosed` reads every template: no air touches structure void inside it.
- **Finding it**: every Abyss cell of the set (32 chunks) has one (the biome is the Abyss everywhere, the height fixed).
  The outposts' exits run out to their template's edge and open into whatever lies there (the rock, or a cavern), and
  natural caverns cross the galleries' shells; a cavern above the dome meets its abyssal stone, which cracks under a
  player standing on it.
- **Guardians**: the brief's Void Wraiths in guardian mode did not exist (a wraith is a vex, it flies through walls and
  wanders). `VoidWraith` has a guardian mode now (additive): `"Guardian": 1b` from the structure sets its post where it
  was placed (saved as `GuardPos`, also its vex bound origin), and with no target it drifts back to within 4 blocks of
  it. One or two per room, three to six per vault.
- **No old template**: the citadel is new; nothing to migrate.

### Site and find rate

`fixed_y` 16, `search_radius` 0, biome share 0.9 (the Abyss is one biome): `sitebench abyss_citadel 0 0 4` in the dev
world's Abyss: 81 of 81 cells (100 %), 0.01 ms a check (no terrain is sampled). Range: `max_distance` 80 + 0 + 0 = 80.
The pieces reach about 68 blocks from the hall's middle (the core's half width 37, a gallery up to 15, an outpost 16); the
vault goes about 25 down.

## Tests

Both ruins' own classes, one short test per shared check (`RuinChecks`) plus their own:

| Test | What it checks |
|---|---|
| `capitalGeneratesWithBothArenasClear` | core first, skirt second; both arenas (ring clear, floor whole, headroom, altar reachable on foot); the three pylons broken in the core |
| `capitalVaultHasChambersChestsTabletsAndGuardians` | from `ruins/capital/vault_gate`: chambers, chests, the sigil tablet, guardians that stay |
| `capitalIsTheSameInAnyChunkOrder` | two chunk orders on hilly land with trees; another seed, another layout |
| `capitalPylonLandsWherePredicted` | the predicted rotation, the Pylon of the Throne on the site's middle |
| `capitalStartsAlwaysHaveTheirVault` | 64 seeds: vault, sigil tablet, chests |
| `capitalThronePylonOpensTheHall` | the gate's barrier (at least 40 blocks); craft and trade restored: it stays; the throne restored: none left |
| `capitalPlazaRestoresAfterTheSentinel` (batch `ruins_capital_arena`) | the Sentinel at its pylon, stage 2: its four pylons rise on the plaza (16 edits); gone: the arena block for block as before |
| `capitalThroneHallRestoresAfterTheColossus` (batch `ruins_capital_throne`) | the Colossus where the throne calls it, stage 2: its crystal pillars rise in the hall (at least 2; the third would stand in the gate), guards step out; gone: as before |
| `citadelGeneratesWithClearThroneFloor` | the hall first, four galleries, three outposts, the reliquary; the throne floor clear with its headroom, the anchor reachable |
| `citadelVaultHasChambersChestsTabletsAndGuardians` | from `ruins/citadel/vault_hall` (the reliquary): as the capital's |
| `citadelIsTheSameInAnyChunkOrder`, `citadelAnchorLandsWherePredicted`, `citadelStartsAlwaysHaveTheirVault` | as the capital's |
| `citadelShellsAreClosed` | every citadel template: no air touches structure void inside it (the openings are at template edges) |
| `citadelThroneFloorCanCrumble` | out to 18 from the anchor (beyond the dais): a full block, a full block under it, air over it, at the floor's height |
| `citadelGuardianWraithKeepsToItsPost` | a guardian wraith pushed 9 blocks off its post drifts back; saved as a guardian; no Sovereign |
| `citadelThroneFloorRestoresAfterTheSovereign` (batch `ruins_citadel_arena`) | the Sovereign at stage 3, its abyssal throne: the outer ring crumbles (at least 60 edits); gone: as before |

Suite: 874 GameTests (857 before this lane), all passing three runs in a row.

## What the merge must know

- **Shared files touched** (short hunks): `client/RuinTour.java` (extra arena shots, a boss check per arena, cameras out of
  the rock, edge cameras not in the void, ceiling-aware edge, hall-ground and piece cameras, night vision under a
  ceiling; `snapshot` takes the arena). R-2a also made the tour ceiling-aware (`surfaceY`): where the two overlap
  (edge, hall-ground, cameras under the Nether's and the Abyss's roof) keep one way; the multi-arena and per-arena boss
  check parts are only here;
  `ruins/site/RuinSite.java` (`Tour.moreBosses` and `bosses()`, `BossCheck.arena`; the old constructors stay, so other
  lanes' sites compile unchanged); `test/RuinChecks.java` (`generates` raises a core by its `ground_level`; the
  deterministic check's tree assertion only for ruins with a skirt); `abyss/VoidWraith.java` (the guardian mode);
  `tools/make_capital.py` (`MIGRATED`); the generated lang files and the two vault loot tables (regenerate with
  `runData` after merging: every lane's keys land in the same two lang files).
- **Lane C (the sanctums, `ground_level` 14)** hits the same `generates` problem the citadel did (layers under the floor
  fall below the superflat world's bottom and the audit counts them floating): the lift in `generates` handles any
  `ground_level`. If lane C changed `RuinChecks` for it too, keep one.
- **The guide** still says the throne hall is a piece of its own ("More than one arena"): in the capital both arenas
  are on the core (decisions above). `RuinArena` and the checks handle either.
- **The star gate's exclusion** (8 chunks, named by the star gate's set): the capital's pieces reach 56 blocks from its
  core's middle (the core's half width 49 plus the longest bridge), search radius 24, as the guide planned.
- **The capital never gives way** (`starGatesKeepTheirDistanceFromCapitals`): its set still has no exclusion zone. So it
  can overlap a vanilla End city (no zone against them is possible without breaking that rule); the skirt leaves an End
  city's columns alone, but the core places over its pieces. Not seen in the shots.
- **Lore keys**: `ruined_capital/{sigil,pylons,colossus,fall,emperor}`, `abyss_citadel/{sigil,throne,collapse,wardens,chains}`.
- **Vault tables**: `chests/ruins/capital_vault` (summon: the Dragon Heart, 3 %), `chests/ruins/citadel_vault` (the
  Abyssal Beacon, 3 %).

## Known limits

- **Capital edges between site samples** can still overhang the void by a few blocks (samples are 6 apart): floor
  patches with the foundation's end stone under them.
- **Bridges over land** turn into end stone where the land reaches into them; where the land is lower they stand as a
  causeway on their pier; their parapets over the land stay as low walls.
- **The capital's find rate fell** from every cell (1.x, no site check) to 22 % of the grid's cells (about a third of
  those in its biomes).
- **The citadel's dome** is abyssal stone: a player standing on it from a cavern above cracks it (the Abyss's own rule)
  and may fall into the hall.
- **The citadel's audit** (`/celestialascent ruins find`, the tour log) counts the hall's bottom over a cavern of the
  Abyss as "over open space": by design (the bottom is a closed block of rock; only the floor matters).

## Tours

Run with `-PshowcaseOnly="ruin_(capital|citadel)_.*"` (backups in the session scratchpad: `ruinsB/shots_tour3` for the
capital, `ruinsB/shots_tour5` and `ruinsB/shots_tour6` for the citadel). Capital sites: core_a at (4588, 63, -2916),
core_b at (2736, 62, 2744), core_c at (-6666, 65, 2008); every audit 0 bottom columns over open space and 0 blocks in
either fight ring; both boss checks restored 0 blocks. Citadel sites: core_c at (760, 18, 520), core_a at
(-4936, 18, -4904), core_b at (2152, 18, -3992); 0 blocks in the throne floor's ring; the Sovereign's check restored 0
blocks.

Best shots: `ca_ruin_capital_0_aerial`, `_1_approach`, `_0_arena1` (the throne hall from its gate), `_0_arena1_top`,
`_2_outer` (a bridge as a causeway over lower land), `_0_edge` (the skirt meeting the city), `_boss_stage` (the Sentinel's
pylons on the plaza), `_boss1_stage` and `_boss1_restored` (the Colossus's pillars in the hall, and gone);
`ca_ruin_citadel_0_top` (the throne floor from under the dome), `_1_arena`, `_0_edge`, `_0_outer` (a guard hall with its
guardian wraith), `_0_vault`, `_0_codex`, `_boss_attack` (the abyssal throne's rings).

Tour notes: the Abyss is dark (ambient light 0.04), so every shot under a ceiling is taken with night vision; under a
ceiling a camera whose view of its target is blocked (it stands in the rock, or in one of the Abyss's caverns behind the
dome) comes in along its line of sight to the hall's open space (`clearEye`). Citadel re-shoot: `ruinsB/shots_tour8`
(`ca_ruin_citadel_0_aerial`, `_0_approach`, `_boss_setup`, `_boss_attack` with the abyssal throne's ring). The
`_boss_stage` and `_boss_restored` frames still stand in the rock (their ray meets a column or the seat close to the
anchor, so the camera keeps its spot); the restore itself is logged (0 blocks differ).
