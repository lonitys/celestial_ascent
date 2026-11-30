# Ruin notes: the star gate and the three sanctums (R-2c)

Lane C of Ruins 2.0 (RUIN-GUIDE "Parallel lanes"): the star gate in the outer End and the Seraph, Leviathan and Herald
sanctums over the Fallen Stars.

| What | Where |
|---|---|
| generators | `tools/ruins/star_gate.py`; `tools/ruins/sanctum.py` (the sanctums' shared builder) with `seraph.py`, `leviathan.py`, `herald.py` (their themes); `tools/ruins/starlib.py` (fragments, craters, outlines, 2D noise, vault pieces in any palette) |
| sites | `ruins/site/{StarGate,Seraph,Leviathan,Herald}Site.java` |
| tests | `test/{StarGate,Seraph,Leviathan,Herald}RuinTests.java`, `test/SanctumChecks.java` (batches `ruins_<key>`, `ruins_<key>_arena`; X bands 60000 to 67500, Z 12000) |
| old templates | `tools/make_star_structures.py`: all four in `MIGRATED`; it still writes the legacy pools `stars/<name>` and their templates for old worlds |

## The star gate

### What it is
- **Core** (55 x 55, `ground_level` 2: two layers of end stone under the floor, room for the craters' bowls), centred on the
  pedestal. The old 25 x 25 disc, gate, frame pillars, pedestal and purpur pillars are copied block for block
  (`make_star_structures.star_gate_blocks`), the gate's centre 5 north of the pedestal, which faces it: the portal opens
  exactly as before (`StarGatePedestalBlock.gateCenter`: five in front, one lower).
- Round it: two great arcs of star metal (verdigris copper) over the gate (one whole, one broken off over the pedestal, its
  fallen half in the forecourt), a low broken ring wall of purpur over obsidian with four gaps and gate posts, two or three
  craters with fallen star fragments (never on the gate's disc), a fallen telescope (a), an orrery's broken rings (b) or a
  telescope on its mount (c), rubble and end rods.
- **Paths** (terrain matching, short: 4 to 11) out of the four gaps: north to the archive (the vault hall), south to the
  arrival arch, east and west to an observatory tower or a star chart house (2 variants each).
- **No bare end stone on any surface of the ruin** (floors, rubble, walls, the paths' broken slabs, the craters' bowls;
  no processor rule turns bricks into end stone): chorus, a feature placed after structures, grows only on end stone, and in
  the first tour it grew against the ring wall, out of the paths' gaps and against the archive's walls. The core's broken
  edge leaves no gaps within 2 of the ring wall; every building has a paved apron (the archive a rim 2 wide). Chorus still
  grows on the island round the ruin (the skirt's blended end stone).
- **Vault**: under the archive a 16-deep spiral, an antechamber (chest, the tablet naming the Imperial Seal, an
  enderman), then the treasury (2 chests, a shulker) or the star archive.
- Reach: about 48 blocks from the pedestal (core 27 + path + building: the archive with its paved rim 27 + 4 + 17), 8 more
  than the 40 the capital's zone was planned with; the gate's search radius is 16 (the zone's math in RUIN-GUIDE assumed
  24), so 144 - 24 - 16 = 104 blocks stay between the capital's core and the gate's: room for the capital's planned 56 and
  the gate's 48.

### Site and find rate
- Rules (`star_gate.json` `site`): search 16 (step 8), core 36 (step 6), spread 6, outer 48 (rise 8, drop 7, as frost's),
  `water: any`, biome share 0.7, `min_y` 40, **`void: ignore` with `min_solid` 1.0**: every core sample out to 36 must be
  solid, so the paths (terrain matching, ending at about 35) and the buildings stand on the island; the void beyond it is
  no cliff. A terrain matching path over the void would drop to the world's bottom (RUIN-GUIDE "The End and the void").
- Skirt: margin 12, buildings 10, cut and fill 16 (end stone is skirt ground). Range: 64 + 16 + 12 = 92 <= 128.
- Measured (`sitebench`, the dev world's End, 3 areas of 81 cells round (3000, 3000), (-6000, 2000), (2000, -7000)):

| Rules | Sites | In cells the capital's zone leaves |
|---|---|---|
| before: R-1d's sketch (core 14, `min_solid` 0.85, search 24) | 111 of 243 (46 %) | 69 (28 %) |
| core 42, `min_solid` 1.0, spread 6, search 16 | 29 (12 %) | 17 (7 %) |
| core 42, `min_solid` 0.95, spread 8, search 16 | 44 (18 %) | 26 (11 %) |
| core 36, `min_solid` 1.0, spread 7 (or 8), search 16 | 45 (18.5 %) | 27 (11 %) |
| core 36, `min_solid` 1.0, spread 7, search 24 | 52 (21 %) | 31 (13 %) |
| core 36, `min_solid` 1.0, spread 7, search 20 | 47 (19 %) | 27 (11 %) |
| **chosen: core 36, `min_solid` 1.0, spread 6, rise 8, drop 7, search 16** | **40 (16.5 %)** | **24 (10 %)** |

  The price of a complex that stands on its island: a star gate in about 1 of 10 grid cells (26 x 26 chunks) instead of
  1 of 3.5 with R-1d's sketch. The star compass still finds the nearest. The first tour's third site (spread 5, drop 9)
  showed a tower's foundation standing 4 high over the downhill land (the skirt's fill stops where the land beyond falls
  away): the rules went to frost's spread and drops. Search 24 would find a few more sites, but the gate's pieces reach
  about 48, and 144 - 24 - 16 = 104 >= 56 + 48 keeps the two complexes apart.
- `find` in the dev world: star gates at (3376, 2640), (-6624, 1664) and (1776, -7872), 15 pieces each, 0 bottom
  columns over open space, the plaza's ring clear.

### Tests (`StarGateRuinTests`, batch `ruins_star_gate`)
generates (four paths, two outer buildings, the archive, the arrival arch; the plaza open, the pedestal reachable), vault
(chambers, chests, the seal tablet, guardians that stay), chunk-order determinism and another layout for another seed, the
pedestal where predicted, 64 starts with vault, sigil and chests, and **the gate opening on the ruin** for six seeds (every
core variant and rotation: the 3 x 3 of crying obsidian five in front of the pedestal and one lower, ringed by the frame
and its pillars, nothing standing on it; a dragon head, then the Imperial Seal turn exactly those nine blocks into the
portal). No arena round trip: the gate has no boss (its arena, "gate", is the plaza measured from the pedestal: open 12
round it, no ring).

### Tour (`RuinTour`, `-PshowcaseOnly=ruin_star_gate_.*`, a fresh dev world)
Three sites, (3390, 62, 2648), (-6610, 61, 1666), (1784, 62, -7864): 15 pieces each, 0 of 2631 to 2653 bottom columns over
open space, the plaza open round the pedestal. Best shots (`run/screenshots/`): `ca_ruin_star_gate_2_aerial` (the whole
complex on its island, the archive and a tower), `ca_ruin_star_gate_0_approach` (through the arrival arch along the path to
the arcs), `ca_ruin_star_gate_1_arena` (the plaza, the gate and its arcs), `ca_ruin_star_gate_2_outer` (a tower at its
path's end), `ca_ruin_star_gate_0_vault_room` (the treasury with its shulker, starstone floor), `_codex` (the seal tablet).
What the tours changed: the first tour (`gate1`) showed chorus growing out of the paths' gaps, against the ring wall and
the archive's walls (bare end stone on the ruin's surface: now none, see above), and a tower's foundation standing 4 high
over downhill land at a site found with spread 5 and drop 9 (now frost's spread 6, rise 8, drop 7). The third tour shows
chorus only on the island round the complex, about 2 blocks from the buildings' aprons and beside the paths (the skirt's
end stone): left as the End's own vegetation.

## The sanctums (shared)

### Where they float: over the plain, not in the sponge
A terrain probe (a temporary command reading the generator's base columns, 16 641 columns per area round (0, 0),
(20000, -15000) and (-30000, 8000)) shows what the Fallen Stars are: `noise_settings/fallen_stars.json` is the End's
`base_3d_noise` alone, without the End's island falloff, so between y 32 and 184 the starstone is a sponge about half
solid (45 to 58 % at every height), and on top lies a cratered plain at 184 to 193 (the gallery shot `19_fallen_stars`).
The old sanctums' floors (100, 120, 140) lay inside that sponge: an 81-block box round such a floor was 99 % air in only
1 to 2 % of places. Nothing there is a sky island, and the leviathan's rim break (void within 24 under the rim) could not
work.

So the sanctums float over the plain: **fixed_y 222 (herald), 228 (seraph), 234 (leviathan)**. The main island's underside
hangs at most 26 under its floor (the keel under the vault: the herald's lowest block at 196, over the plain's highest
point, 193; most of the plain lies at 184 to 189). Its tallest ruins reach about 15 over the floor (the leviathan's to 249,
under the build limit 256). Players arrive on the plain (the portal's `Travel.surface`) and see the sanctums hanging 30 to
50 blocks over it: they climb, pillar up or glide from the islands' own bridges.

### One structure set for the three
The three sanctums share the same band of sky. With three independent sets (spacing 18 each) a second sanctum's start lay
within 7 chunks of a given one about half the time (the 15 x 15 window holds 0.69 starts of each other grid on average),
and two complexes reaching 62 blocks from their middles would have grown into each other. Exclusion zones cannot fix it:
a set names one other set, never back (a cycle overflows the stack), and three sets with one zone each always leave one
pair open. So the sanctums now share **`worldgen/structure_set/fallen_sanctums.json`** (weights 1:1:1, spacing 11,
separation 7, salt 715263104): starts at least 8 chunks (128 blocks) apart, each sanctum about as frequent as before
(1 in 363 chunks, before 1 in 324). The old three set files are gone (deviation from "keep the set's spacing and salt":
an old world's sanctums keep their pieces; new chunks place new starts on the new grid; a new start near the edge of an
old world's explored land can meet an old, partly generated one there).

### The main island (core, 65 x 65, `ground_level` 26)
- The old sanctum's floor (radius 13, its theme's glass rings), six pillars at radius 10 with their crystals, the 5 x 5
  dais and the altar, block for block (`make_star_structures.sanctum_blocks`); the old 14-deep cone under it is not
  copied: the new island under the core is a superset of it.
- The island: radius about 28 (noisy, smoothed, at least what stands on it plus 1.5), its depth half an ellipsoid 25 deep
  under the arena, lumpy (two octaves of noise, 0.9 to 1.24 of it), thinning to 2 over its last blocks (3 per block in
  from the edge), stardust ore and starlit starstone in it, crystals hanging from its underside. A keel under the vault
  (within 20 of a point 16 north of the altar: 18 to 23 deep) wins over the edge's thinning down to 12 + 4 per block in
  from the edge, so the vault's stair at the island's north edge stays inside the rock (the first tour's seraph showed the
  stair's wall under a thin edge). Tongues of island run out under the avenues to the sockets at the template's sides.
- The fight floor 13.5 (the old floor), the fight ring to 17.5 (the theme's paving, crystals, slabs, end rods: 1 high at
  most), the outer ring from 18 to the edge (the theme's ruins, a crater or two with fragments).
- Sockets: east, south (the approach) and west at the island's edge (bridges), and the vault hall's on the floor in the
  north (`up_west`: the hall turns a quarter counterclockwise against the core, so its stair's doorway faces the island's
  middle and the vault runs under the arena, where the island is deepest).
- No processors on the core (nothing reads the world for its 66 000 entries), no foundation anywhere (every piece is over
  the void or inside the island), no skirt (starstone is no skirt ground).
- Cost (`placebench`, 3 runs): a sanctum's core 3.4 to 3.6 ms per chunk (25 chunks), the star gate's 1.8 (16 chunks),
  frost's 1.7 (36 chunks).

### Bridges and debris islands (rigid, `over_void`)
- Bridges: a spine at y 0, a deck 3 wide at y 1 (the deck's layer is the joint's), railings with gaps, posts with lights;
  variants with missing slabs, a sway or a gap of one or two blocks (a jump). East and west: 11 to 13 long to `isles`;
  south: 12 or 14 long to `arrival`; a short one (7 or 8) from a shrine island to an islet.
- Debris islands: a ragged disc (radius 6 to 8) reaching the template's north side at its socket, its underside up to its
  floor's depth, rounded. `isle_fragment` (a crater with its fragment), `isle_shrine` (the theme's small building, variant
  a with a second socket east to an islet), `isle_arrival` (a paved landing with the theme's beacons), `islet`.
- A start holds 3 bridges and 3 debris islands, plus an islet when a shrine island's variant a comes up: 3 to 4 islands.

### The vault (inside the main island)
- The vault hall (11 x 11, its floor its bottom layer: it stands on the island's floor, a step up; 18 to 28 north of the
  altar, outside the fight ring) hangs off the core's `up_west` socket; its bottom-layer `down_north` socket leads to
  frost's 16-deep spiral, then the antechamber (chest, the sigil tablet, a guardian), then one room past it: the treasury
  (2 chests, the keepers' tablet, 2 guardians) or the theme's chamber (the boss's tablet, a chest, a guardian), and caps.
  No corridors (frost's vault has them): a corridor's turn left a chamber outside the island's rock in the first finds.
- Why it fits: a socket whose front cell lies inside its piece's box places its child inside that box (vanilla
  `JigsawPlacement`), and the child's own children inherit that free space. The hall's socket is on the core's floor, so
  the hall, the stair and every chamber must fit inside the core's box (the island's 26 layers under the floor): they do,
  and they carve their rooms out of the island's rock.
- `RuinChecks.vault` takes the hall as the vault's first piece (its floor is its box's bottom): chests 6 or more under it.

## The Seraph sanctum (fixed_y 228)
- **Look**: a white and gold celestial cloister. A colonnade of quartz pillars at radius 21 (every 15 degrees, a quarter
  to a third fallen to stumps with rubble) with gilded capitals (waxed fresh copper: gold without gold blocks to mine) and
  smooth quartz lintels between standing neighbours; a low cloister wall at 26 with a gilded course; two choir statues
  (knight or priest) at the approach with halos (end rods); lanterns at the colonnade's foot; one or two craters with
  fragments in the south-west and south-east. Debris islands: broken quartz pillars, a small chapel (the hymn tablet; a
  broken dome or roofless), two gilded pillars with halos at the arrival.
- **Arena (spec 5, "the sanctum pillars")**: the six quartz pillars at radius 10 stay; the seraph's own three crystal
  pillars rise at radius 8 (6.5 to 9.5) round the ground under it in stage 2: that ring is open on the ruin (tested: 90 %
  of its cells a sturdy floor with 4 blocks of air).
- **Vault**: Crystal Wardens (`Guardian:1b`), the crystal choir (six crystals on starlit pedestals round a pillar of light).
- **Lore** (`seraph_sanctum/`): `sigil` (sixteen stardust at the altar), `hymn` (the choir's history; chapel and hall b),
  `boss` (its crystal pillars, lances, nova, choir), `keepers` (the wardens).

## The Leviathan sanctum (fixed_y 234)
- **Look**: a nebula-stained observatory torn open. A ring wall of purpur and deepslate at 23 to 24.6 with nebula glass
  (purple and magenta stained glass, amethyst, crying obsidian) in its windows, its copper dome ribs curving in from it and
  broken off over the outer ring; the great telescope in the west on its mount (or fallen, c); amethyst clusters stuck in
  the outer ring's floor; a crater or two. Debris islands: a broken telescope platform (the torn tablet), purpur stumps
  with amethyst, purpur and crying obsidian beacons at the arrival.
- **Arena (spec 5)**: the torn side, centred south-east, 26 degrees either side (and 8 more of transition): the island ends
  at 17.5 there, 4 blocks past the fight floor, thinning to its edge (2 + 3 per block in), so
  `NebulaLeviathan.rimColumns` finds columns 3 to 16 thick within 2 of the void, near the fight floor. Elsewhere the
  island reaches 28 to 31, beyond the rim scan (24 + 2), so the outer ruins, the vault hall and the debris islands never
  break; the bridges are 2 thick (never rim). Tested: at least 40 rim columns, the nearest within 19 of the altar, none
  under another piece; the arena round trip breaks at least 60 blocks and restores them all (its box now reaches 20 under
  the floor).
- **Vault**: Starlings (`Guardian:1b`), the orrery (copper rings round a starlit orb, nebula glass in the floor).
- **Lore** (`leviathan_sanctum/`): `sigil`, `torn` (the night the dome tore; platform and hall b), `boss` (rim break,
  burrow, devour, tide), `keepers` (the starlings).

## The Herald sanctum (fixed_y 222)
- **Look**: a sun temple of gilded stone with a cracked dais. Sun pylons (2 x 2 sandstone obelisks, 7 to 9 high, gilded caps,
  a shroomlight sun; some broken) round the platform at 21; a sun gate (a half disc of gilded sandstone, broken through)
  behind the altar's north side; cracks of blackstone and gilded blackstone running out across the platform from the fight
  ring; craters with fragments. Debris islands: sandstone stumps with gilded caps, a sun shrine (a gilded disc on a plinth,
  four columns, the dawn tablet), sandstone beacons with shroomlight at the arrival.
- **Arena (spec 5, "the pillars as cover, and its island")**: the six gold pillars at radius 10 stay (the supernova needs
  a block between its core and a player's eyes; the pylons are more cover farther out); its sun fire kindles 5 to 11
  round it on air over full blocks: that ring is open on the ruin (tested: 90 % of its cells). The island is whole round
  the arena (no torn side).
- **Vault**: Ember Acolytes (`Guardian:1b`), the sun chamber (a shroomlight sun over copper rays in the floor).
- **Lore** (`herald_sanctum/`): `sigil` (the seraph and the leviathan first, then sixteen stardust), `dawn` (the temple's
  history; shrine and hall b), `boss` (cover from the supernova, its fire, its rain), `keepers` (the acolytes).

## Loot
Every vault table is `RuinLoot.Vault` from its site (datagen `chests/ruins/<key>_vault`). The sanctums: the theme's blocks,
food and potions of the theme, diamonds, gold, emeralds, netherite scrap, the Empire's plating and gears (one tier below
the star bosses: their star core, stardust and star and ender asters never come up), titan and gold asters; stardust at
5 % (one grain; sixteen summon), books at 30 %. The star gate: End-tier blocks, chorus and pearls, diamonds and asters up
to the titan's, stardust at 5 %. **Stardust is in `RuinTests.VAULT_ALLOWED`** (a star boss's summoning input and one of its
drops: without it a vault could name no summoning item of the stars).

## Tests (each sanctum: `<Name>RuinTests`, batches `ruins_<key>` and `ruins_<key>_arena`)
generates (three bridges, three debris islands, the arrival, the vault hall; ring clear, floor whole, the altar reachable),
vault, chunk-order determinism and another layout for another seed, the altar where predicted, 64 starts with vault, sigil
and chests, the geometry check (above) and the boss's arena round trip on the real core: the seraph's stage change raises
its 3 pillars (at least 12 edits), the leviathan's last one breaks the torn side's rim (at least 60), the herald's kindles
its sun fire (at least 9); after the boss is gone the arena box is as before, block for block. In the test world the
sanctums float at their fixed_y (`RuinChecks.floorY`), 290 blocks over the superflat ground.

## Shared files touched (each a short, separate hunk)
| File | Change | Why |
|---|---|---|
| `test/RuinChecks.java` | `floorY` (a `fixed_y` ruin floats at its height in the test world) used by `start`, `generates` and `altarWherePredicted`; `generates` skips the floating audit for `fixed_y` ruins; `deterministic` sculpts hills and plants trees only for a ruin with a skirt; the arena box reaches 20 under the floor | the sanctums' island and vault hang 26 under the floor (at the superflat ground they would lie under the world's bottom); their land is not the test world's; the leviathan's rim columns are up to 16 deep. **Lanes A (magma, fixed_y 31) and B (the Abyss citadel) meet the same: their fixed_y ruins now float at that height in the tests too; check their `generates` lines after the merge.** |
| `test/RuinTests.java` | stardust in `VAULT_ALLOWED` | a star boss's summoning input and its drop at once |
| `ruins/RuinAudit.java` | the core's bottom layer of a `fixed_y` ruin with `ground_level` > 0 is not audited | a sky island's underside hangs by design |
| `client/RuinTour.java` | `groundOrFloor`: an edge or hall-ground camera over the void stands at the arena's floor; the arena's restore check reaches 20 under the floor | over an End island's edge the camera stood at the world's bottom (also for the capital); the leviathan's rim columns |
| `tools/ruins/checks.py` (+ fixtures) | star crystals need the block behind their facing | they are amethyst cluster blocks |
| `tools/ruins/tpl.py` (+ fixture) | `FULL_MOD`: starstone, starlit starstone, starstone bricks, stardust ore, the gate frame, abyssal stone, void essence ore are full blocks | every mod block counted as not full (walls did not connect to them, `solid()` was false) |
| `tools/ruins/preview.py` | colours for the End and the Fallen Stars | previews |
| `tools/make_star_structures.py` | `star_gate_blocks` and `sanctum_blocks` return the old blocks; `MIGRATED` has all four | the ruin scripts copy the old arenas block for block; old worlds keep the legacy pools `stars/<name>` |
| `docs/ruins/RUIN-GUIDE.md` | the Fallen Stars' heights; `RuinChecks.floorY` | the old heights lay inside the sponge |
| `ruins/site/{StarGate,Seraph,Leviathan,Herald}Site.java` | filled in | own files |
| generated lang and loot | 4 vault tables, 17 inscriptions | run `runData` again after the merge (every lane writes the same two lang files) |

## What the merge must know
- The sanctums' three structure sets are gone; `worldgen/structure_set/fallen_sanctums.json` places all three. Nothing
  else names the old sets (checked: `starGatesKeepTheirDistanceFromCapitals` names `star_gate` and `ruined_capital` only).
- The star gate's set keeps its exclusion zone against `celestialascent:ruined_capital` (lane B's set must keep that id).
- `RuinChecks` hunks (above) touch shared checks: rerun lanes A's and B's `generates`, `deterministic` and
  `altarWherePredicted` tests after the merge, by name.
- Run `./gradlew runData` after merging (lang files, loot tables).

## Known limits
- `RuinAudit` (the `ruins find` command, the tour's log) no longer counts the core's bottom layer of a `fixed_y` ruin with
  layers under its floor (a sky island's underside hangs over the plain by design; before, 433 to 452 "bottom columns over
  open space" were logged per sanctum). Its other surface pieces would still count (the sanctums have none).
- The star gate needs its whole complex on one island: about 1 grid cell in 10 has one (R-1d's sketch: 1 in 3.5).
- End cities share the gate's biomes; the gate's core can still be placed over one (one exclusion zone per set, taken by
  the capital). Not seen in the shots so far.
- The sanctums float 30 to 50 blocks over the plain with no way up built in (a ladder or stair down to the plain cannot know
  how far the plain lies under it, and a template's blocks would carve into it): players pillar up, build, or glide in.
  Before, the old sanctums lay buried in the sponge at 100 to 140, reachable only by digging.
- Chorus plants grow on the island's end stone after the ruin is placed (features come after structures): next to the
  core's broken edge and the skirt, not on its paving or the buildings' aprons.
- Base GameTests seen failing once each in this lane's runs, never twice in a row and unrelated to the ruins:
  `afailedtestcleansupafteritself` (twice in the first runs), `tidepullstopsattheedge`, `rimspareswhathangsonit` (both
  NebulaLeviathanTests timing checks; other lanes ran suites and tours on the same machine meanwhile).

## Tours of the sanctums (`-PshowcaseOnly=ruin_(seraph|leviathan|herald)_.*`, a fresh dev world)
- Sites: seraph (920, 230, 712), (-3288, 230, 2120), (3704, 230, -5080); leviathan (744, 236, 920), (-3160, 236, 2120),
  (3704, 236, -5240); herald (904, 224, 920), (-3112, 224, 1976), (3880, 224, -5080). 11 to 15 pieces each, nothing over
  1 high in the fight rings. The boss checks on the real ruins: the seraph's pillars rise, the leviathan breaks the torn
  side's rim (its `_boss_attack` shows the gap), the herald kindles its sun fire round the dais in stage 2; after each
  fight "0 blocks differ from before the fight".
- Best shots (`run/screenshots/`): `ca_ruin_seraph_0_aerial` and `ca_ruin_seraph_boss_stage` (the cloister, the
  colonnade, the bridges), `ca_ruin_seraph_1_approach` (from the arrival island along the bridge), `ca_ruin_seraph_0_edge2`
  (the island's underside with its debris islands), `ca_ruin_leviathan_0_aerial` and `ca_ruin_leviathan_boss_attack` (the
  ring wall, the ribs, the torn side), `ca_ruin_herald_0_aerial`, `ca_ruin_herald_0_approach`, `ca_ruin_herald_1_edge`
  (the pylons, the sun gate, the island hanging over the plain), the `_vault_room` and `_codex` shots of each.
- What the first sanctum tour changed (1bcd29e): the seraph's underside showed the vault stair's wall where the island
  thinned at its north edge (now the keel, above, and the hall 18 to 28 out); the tour's approach camera stood inside the
  arrival island and the outer camera looked at no island (`TourPieces`: the outer camera now looks at a shrine or
  fragment island (a start may have no shrine island), the approach camera looks along the approach bridge).
- Left as they are (cameras only): an `_edge` camera sometimes stands in the plain's hills under the island and shows only
  starstone (`herald_0_edge`; `_edge2` of the same site shows the island); `leviathan_2_hall` has one of the copper ribs in
  the foreground.
