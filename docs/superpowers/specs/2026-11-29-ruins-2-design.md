# Ruins 2.0: boss ruins become ruin complexes

**Status:** approved directions from the user, 2026-11-29.

**The user's request:** "Die Ruinen sollten deutlich besser, größer und integrierter in die Welt werden." (The ruins should be clearly better, bigger and better integrated into the world.)

**Choices the user made:**
- all boss ruins;
- a ruin complex around the arena;
- vaults to explore, with chests, guardians and hints about the boss.

**Today:** every boss ruin is one flat ~33×33 disc, built by a Python script (`tools/make_shrines.py`, `make_capital.py`, `make_star_structures.py`). It is placed as a one-piece jigsaw with `beard_thin`. On slopes the discs are cut into the terrain (the frost shrine shot), and there is nothing around them.

## 1. Which structures

| Ruin | Boss | Where | Today |
|---|---|---|---|
| Frost shrine | Frost Titan | overworld, snowy biomes | 33×33 disc |
| Tide shrine | Tide Titan | overworld, coasts and oceans | 33×33 disc |
| Storm shrine | Storm Titan | overworld, peaks and highlands | 33×33 disc |
| Magma shrine | Magma Titan | Nether, lava seas | 33×33 platform |
| Ruined capital | Sentinel Construct (and the Colossus's throne) | The End | 57×57 disc with a cube |
| Star gate | (portal to the Fallen Stars) | The End (outer islands: end highlands and midlands; R-1d: it stays there, same id) | 25×25 |
| Seraph, Leviathan and Herald sanctums | Astral Seraph, Nebula Leviathan, Sun Herald | Fallen Stars (sky islands) | 31×31 islands |
| **New:** Abyss citadel | Void Sovereign | the Abyss | none today; the beacon works anywhere in the Abyss |

**The trade cities are not part of this.** They are inhabited and already multi-piece.

The Void Sovereign keeps its "summon anywhere in the Abyss" rule. The citadel is a themed place to find and a recommended arena; it is not a requirement.

## 2. The shape of a ruin complex
Each complex measures about 80–120 blocks across and is built from jigsaw pieces around a fixed core.

1. **Arena core (rigid).** The existing fight floor and altar, kept geometrically compatible with the converted boss (see §5). It is upgraded in look and detail outside the fight floor only.
2. **Fight ring.** A keep-out ring around the altar, about 24 blocks, or the boss's largest arena edit plus 4. Only low detail goes here (rubble, cracks, moss, ≤1 block high), so arena edits (pillars, rods, tide walls, walls) keep working.
3. **Outer ring.** Ruined structures in the boss's style:
   - collapsed walls and towers, statues, gates, braziers;
   - 2–4 outlying buildings (watch posts, shrine houses, broken bridges);
   - 2–3 variants of each, so two finds of the same ruin look different.
4. **Approach.** 1–2 paths or stairways that follow the terrain from the outer ring outward, with broken paving, markers and a sense of arrival.
5. **Vault.** Below or beside the ruin, entered from an outlying building, and placed outside the fight ring.
   - 2–4 chambers linked by corridors, with a small layout variation per find.
   - Element-themed loot chests (§4).
   - A few guardians (§4).
   - Inscriptions: lore tablets that unlock a Codex lore entry about the boss when read. One of them hints at how to summon it.

### Dimension specifics
- **Nether, magma shrine:** basalt and blackstone causeways across the lava sea. Ruins sit on basalt pillars and the vault is in the netherrack shore.
- **End, ruined capital:** the capital becomes a ruined city quarter: broken streets, plazas, the throne hall for the Colossus, purpur ruins. It stays on its island; outer pieces hang over the island edge only as broken bridges.
  - **Two arenas (R-1d):** the Sentinel Construct fights on the core; the Ender Colossus fights in the throne hall, its own arena piece. The ruin framework checks every declared arena (`RuinArena`).
- **End, star gate (R-1d):** it stays in the outer End (its biomes and id unchanged). Its set keeps 8 chunks from the capital's with an exclusion zone (RUIN-GUIDE, "Overlap and spacing").
- **Fallen Stars, sanctums:** a main island with the arena, plus 3–6 small floating debris islands linked by broken bridges, with fallen star fragments. "Integration" here means floating debris and islands, not ground fit.
  - The Leviathan's rim break needs a real island edge near the fight floor; keep it (§5).
- **Abyss, citadel:** a dark fortress ruin in a cave hall: void-crystal braziers, chasms, a throne floor as the arena.

## 3. Integration into the world (the core of the request)
1. **No floating or cut-in discs.**
   - A `foundation` structure processor extends every piece's bottom layer down to solid ground with themed foundation blocks (stone → cobble → rubble at the bottom).
   - Where the ground is far below, it builds stilts or arches instead of a solid wall.
   - ~~The terrain adaptation is `beard_box` for the core and `beard_thin` for outer pieces.~~ **Amended (R-1 fix round):** vanilla sets terrain adaptation per structure, not per piece, so `beard_box` for the core alone is impossible. R-1 used `beard_thin` for the whole ruin plus the `foundation` processor.
   - **Decision (R-1 fix round):** `beard_thin` falls off within about 4 blocks, which left 3-block banks at the core, dug-in outer buildings and a readable square outline. Ruins now use `"terrain_adaptation": "none"` with three changes:
     - A **terrain skirt** (`RuinSkirtPiece`, the ruin's `"skirt"`) slopes the land into every rigid surface piece over a margin (frost: 16 around the core, 12 around buildings). Its slope grows no steeper than 0.6 blocks per block where the margin allows, and it cuts and fills with the local surface blocks.
     - An **irregular core edge**: the core's ground is a noisy disc whose last blocks break into patches, never a square of paving.
     - **Paths re-project** onto the blended land (`terrain_steps`).

     The site rules stay as they were (the find rate is unchanged). See `docs/ruins/RUIN-GUIDE.md`.
2. **Paths follow the terrain.** Path pieces use `terrain_matching` projection; buildings stay `rigid`.
3. **Site choice.** A custom structure type, `celestialascent:ruin` (a jigsaw subclass), checks the site before it places:
   - **Height variance under the core:** it picks the flattest spot within a small search radius and rejects cliffs and mountain faces. This replaces today's "cut into the mountain".
   - **Biome-specific rules:**
     - tide: the shore, with the core partly submerged and the vault under water level;
     - storm: a highland or peak;
     - frost: a snowy plateau or valley floor, not a cliff face;
     - magma: lava-sea level.
   - It never overlaps villages or other structures. It uses the existing structure-set exclusion.
4. **Weathering and decay processors**, per biome and dimension: `block_rot` for missing blocks, `block_age` for mossy and cracked variants, vines and overgrowth in green biomes, snow layers and ice in frost, kelp, seagrass and sea pickles under water, scorched and charred blocks for storm, magma, basalt and crying obsidian for magma, chorus for the End.
5. **Scale.** Spacing stays rare (the existing `random_spread`), adjusted for the bigger footprint. `max_distance_from_center` is about 80–128.

## 4. Exploration content
- **Loot.** One loot table per element for the vault chests:
  - building materials of the theme;
  - consumables;
  - progression materials one tier below the boss's own drops;
  - a small chance of a summoning material.
  - Never better than the boss's loot. A chest's loot rolls once per chest, as vanilla does.
- **Guardians.** Themed vanilla or mod mobs, placed as persistent entities in the vault pieces, a few per vault. For example: strays and frost shardling husks (frost); drowned and guardians (tide); charged-free creepers are a no-go, so storm uses vexes or the mod's storm wisps in a dormant variant; magma cubes and blazes (magma); endermen and shulkers (End); the mod's star mobs (Stars); void mobs (Abyss).
  - They must never be the boss's own linked minions, which die with the boss.
  - No spawners, except where a theme strongly needs one (none planned).
- **Lore tablets.** A new block or a lectern-like display. Reading it unlocks a Codex lore page, per player (the Codex already tracks per-player unlocks). One tablet per ruin names the summoning item.

## 5. Compatibility with the boss fights
- The arena core keeps the fight floor's size, flatness, headroom and the altar's position relative to the floor.
- Where a boss depends on arena geometry, the core keeps it:
  - Herald: pillars as cover and its island;
  - Leviathan: an island rim within 2 blocks of the void, with island columns 3–16 thick;
  - Seraph: sanctum pillars;
  - Tide: a pool space with a closed shell;
  - Storm: rods at radius 7;
  - Colossus: crystal pillars;
  - Sentinel: pylons;
  - Frost: wall lanes.
- Nothing in the fight ring is taller than 1 block, so arena edits aren't refused.
- The ruin pieces are ordinary blocks, so the arena edit system (record and restore) is unaffected.
- **Tests:** every boss's arena tests must still pass, and an "arena on the real ruin" check per boss must pass: arena edits succeed, the restore is clean, the shots are readable.

## 6. Tooling
- **Generator.** Extend the Python generators into a small toolkit, `tools/ruins/`:
  - piece builders: walls, towers, arches, stairs, rubble, decay masks;
  - jigsaw connectors, written into the NBT;
  - per-ruin scripts producing all pieces and their variants;
  - template pools and the structure JSON.
  - It reuses `tools/nbt.py`.
- **Processors.** Defined in data (processor lists). `foundation` is a Java processor, registered with the mod.
- **Showcase "ruin tour".** For each ruin, generate it in a real world at a real fitting site (`/place structure`, or `locate` then teleport), then photograph it:
  - from the approach;
  - from above;
  - into the arena;
  - inside the vault;
  - with day and night variants where useful.
  - Look at every shot. Integration problems (floating, cut-in, holes) must be fixed, not explained away.
- **GameTests:**
  - each structure generates without exceptions;
  - the fight ring is clear;
  - the altar position is reachable;
  - the vault has chests and tablets;
  - processors are deterministic per seed.

## 7. Order of work
1. **R-1 (framework):**
   - the `ruin` structure type with site check;
   - the `foundation` processor;
   - the decay processor lists;
   - lore tablets plus Codex unlocks;
   - loot-table scaffolding;
   - the generator toolkit;
   - the ruin tour in the showcase.
   - **Pilot:** the frost shrine complex end to end.
2. **R-2 (content, parallel after the pilot):**
   - a: tide, storm, magma shrines;
   - b: ruined capital (+ throne hall) and Abyss citadel;
   - c: star gate plus the three sanctums.
3. **Review:** spec and quality review per task, a check of every shot, and the boss arena tests on the new cores.

## 8. Risks
- **World generation cost.** Bigger jigsaw structures slow chunk generation. Keep piece counts modest and measure world-generation time in a dev server.
- **Existing worlds.** Already-generated ruins stay as they are. New chunks get the new ruins. Document this in the changelog.
- **Port pass.** Structure JSON formats change between Minecraft versions (1.20.x vs 1.21.x processors and pools), so the port pass must regenerate per target.
