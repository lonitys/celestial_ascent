"""Ruins 2.0 generator toolkit: boss ruins as jigsaw complexes (spec docs/superpowers/specs/2026-11-29-ruins-2-design.md).

Modules
  tpl.py      Tpl, a template grid: set/box/walls/air, stairs/slab/lantern, chest(loot), tablet(lore), mob/guardian,
              jigsaw(orientation, name, target, pool, final), stamp(sub, x, y, z, quarter_turns), write(rel).
  shapes.py   builders: mix() palettes, Noise1D, wall_run/ring_wall, round_tower/square_tower, arch, stair_run, statue,
              rubble, crumble (gravity-safe decay), decay_mask.
  data.py     JSON: element/pool, processor_list with rules/block_rot/block_age/foundation/cover/steps, ruin_structure,
              structure_set, tags.
  preview.py  top and side views of written templates (tools/ruins/preview/, not committed).
  frost.py    the frost shrine, the pilot: read it as the reference for a ruin script.

A ruin script (R-2: tide.py, storm.py, ...) writes, under data/celestialascent/:
  structure/ruins/<ruin>/*.nbt                  every piece and its variants
  worldgen/template_pool/ruins/<ruin>/*.json    core (start pool), wings, paths, buildings, vault_* pools
  worldgen/processor_list/ruins/<ruin>/*.json   core / ruin / path / vault lists
  worldgen/structure/<id>.json                  type celestialascent:ruin with its "site" rules
  worldgen/structure_set/<id>.json, tags/...    placement (keep the old spacing and salt: same grid as before)

Rules that matter (learned on the frost pilot)
  * The core's floor is its template's bottom layer (y = 0): beard terrain adaptation levels the land to the bottom
    layer plus one; layers under the floor would leave a moat. The foundation processor builds below instead.
  * Keep the old arena block for block (frost.old_arena copies make_shrines' floor, pillars, dais and altar); only add
    outside the fight floor. Nothing over 1 block high within the fight ring (24.5 from the altar for the frost).
  * Pieces face north: the socket that attaches a piece sits on its z = 0 side. Sockets used by the pilot:
      core gate 'ruin/gate' -> path entry 'ruin/path'; path end 'ruin/path_end' -> building door 'ruin/door' (y = 1);
      hall stairwell 'ruin/vault_down' (down_north) -> stair top 'ruin/vault_top' (up_north);
      vault exits 'ruin/vault_out' -> chamber entries 'ruin/vault_in' (fallback pool: caps).
  * Paths use terrain_matching (each column follows the land; terrain_steps turns climbs into stairs), buildings and
    vault pieces are rigid (foundation + cover processors). Rigid children of terrain_matching pieces sit at the
    generator's ground height at the socket.
  * The vault goes down from a building at the end of a wing and runs back under the outer ring: rigid pieces only,
    12 blocks under the hall's floor; size (jigsaw depth) 10 allows the antechamber and up to three chambers.
  * Chests: Tpl.chest(..., 'celestialascent:chests/ruins/<element>_vault') (tables: ruins.RuinLoot, datagen).
    Tablets: Tpl.tablet(..., '<ruin>/<name>') with the texts in guide.LoreEntries (EN and DE).
    Guardians: Tpl.guardian(x, y, z, 'minecraft:stray') or a mod minion (it gets Guardian:1b: no boss, keeps watch).
  * max_distance_from_center + site.search_radius + 12 (terrain adaptation) must stay within 128.

Check a ruin: python tools/ruins/<ruin>.py, then ./gradlew runGameTestServer (RuinTests pattern) and the showcase
ruin tour (client.RuinTour); /celestialascent ruins find <id> <x> <z> locates one in a dev server.
"""
