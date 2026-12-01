package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.ruins.site.TideSite;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The tide shrine's own GameTests (R-2a): one short test per shared check ({@link RuinChecks}), its own batches and spots
 * (the tide's band: X 40000 to 42000, Z 12000), and the Tide Titan's pool on the real core.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TideRuinTests {
    private TideRuinTests() {}

    static final String BATCH = "ruins_tide", ARENA_BATCH = "ruins_tide_arena";
    static final int GEN_X = 40000, VAULT_X = 40500, DET_X = 41000, ARENA_X = 41500, Z = 12000;

    static final RuinChecks.Case TIDE = RuinChecks.Case.of(TideSite.SITE, "ruins/tide/vault_hall", "tide_shrine/sigil");

    /** The tide shrine generates in full: core, skirt, four paths, two outlying buildings, the cistern hall and the arrival gate. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideRuinGeneratesWithClearRingAndReachableAltar(GameTestHelper h) {
        RuinChecks.generates(h, TIDE, GEN_X, Z, names -> {
            h.assertTrue(names.stream().filter(n -> n.contains("_path_") || n.contains("approach_a") || n.contains("approach_b")).count() >= 4,
                    "four paths leave the gates: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("cistern_hall_")), "the cistern hall stands at the end of a wing: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("lighthouse") || n.contains("sea_shrine")).count() == 2, "two outlying buildings: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("tide_gate")), "the approach ends in an arrival gate: " + names);
        });
        h.succeed();
    }

    /** The tide vault: sealed chambers, chests rolling the tide vault table, the sigil tablet, guardians that stay. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, TIDE, VAULT_X, Z);
    }

    /** The tide shrine comes out the same in any chunk order, on hilly land; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideRuinIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, TIDE, DET_X, Z);
        h.succeed();
    }

    /** The tide core turns as predicted, and its altar lands on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void tideAltarLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, TIDE, GEN_X + 160, Z + 160);
        h.succeed();
    }

    /** Over many seeds every tide shrine has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, TIDE, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The Tide Titan on the real tide core: its stage change raises the tide (a pool of water behind its reef wall, arena
     * edits on the ruin's floor, none refused), and the pool has its room there: the core's floor is whole, dry and of
     * full blocks, so the pool round the titan fills most of its circle (radius 10) and no water flows. Once the titan is
     * gone the arena is as before, block for block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void tideArenaRestoresOnTheRuin(GameTestHelper h) {
        arena(h, TIDE, ARENA_X, Z);
    }

    /** The Tide Titan's pool on a core ({@link #tideArenaRestoresOnTheRuin}), for the full and the compact shrine. */
    private static void arena(GameTestHelper h, RuinChecks.Case c, int x, int z) {
        TideTitan[] titan = {null};
        int surge = 2 + Titans.TIDE_TITAN.get().create(h.getLevel()).tideSurgeTick();
        RuinChecks.arenaRoundTrip(h, c, x, z, (level, altar) -> {
            level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            TideTitan t = Titans.TIDE_TITAN.get().create(level);
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            t.load(tag);
            t.moveTo(altar.getX() + 0.5, altar.getY() - 2, altar.getZ() + 7.5, 180, 0);
            t.setHome(altar);
            level.addFreshEntity(t);
            titan[0] = t;
            return t;
        }, (helper, boss, target) -> {
            AiRuleTests.idle(boss); // only what the test forces
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
            });
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f)); // stage 2: the tide rises
            helper.runAfterDelay(surge + 30, () -> {
                TideTitan t = titan[0];
                helper.assertTrue(t.hasTide(), "the tide rose on the ruin's floor");
                int water = t.tideWater().size();
                // A circle of radius 10 holds about 330 cells; the dais and a pillar base take some.
                helper.assertTrue(water >= 220, "the pool has its room on the core: " + water + " water blocks");
                int flowing = 0;
                for (BlockPos p : BlockPos.betweenClosed(t.blockPosition().offset(-13, -2, -13), t.blockPosition().offset(13, 3, 13))) {
                    var f = helper.getLevel().getFluidState(p);
                    if (!f.isEmpty() && !f.isSource()) flowing++;
                }
                CoreTests.eq(helper, 0, flowing, "flowing water round the pool");
                helper.assertTrue(t.tideReef().stream().allMatch(q -> helper.getLevel().getBlockState(q).is(TideTitan.REEF.getBlock())), "the reef wall stands");
                helper.assertTrue(t.tideWater().stream().allMatch(q -> helper.getLevel().getFluidState(q).is(Fluids.WATER)), "its water stands");
            });
        }, surge + 40, 100);
    }

    // ------------------------------------------------------------------ the compact fallback (second fix round)

    /** The compact tide shrine: the same core without wings and approach, its cistern hall at the north gate (Z 13200). */
    static final RuinChecks.Case COMPACT = new RuinChecks.Case("tide_shrine_compact", "ruins/tide/vault_hall", "tide_shrine/sigil",
            TideSite.SITE.vault().table(), TideSite.SITE.arenas());
    static final int COMPACT_Z = 13200;

    /**
     * The tide set holds the full shrine and its compact fallback (weights 19 and 1: vanilla's ChunkGenerator draws one by
     * weight and tries the other where the first finds no site), both in the tide_shrine structure tag the maps and the
     * compass look up, the compact one with the tide's site (its arena, vault, inscriptions), the same biomes and avoid
     * list, more reach (search radius 40) and the whole ruin within 64 of its altar (so within 128 blocks of its chunk).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void tideSetHoldsItsCompactFallback(GameTestHelper h) {
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        var set = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET)
                .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "tide_shrine"));
        h.assertTrue(set != null, "the tide set");
        var names = set.structures().stream().map(e -> e.structure().unwrapKey().orElseThrow().location().getPath() + ":" + e.weight()).toList();
        CoreTests.eq(h, java.util.List.of("tide_shrine:19", "tide_shrine_compact:1"), names, "the set's structures and weights");
        var tag = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .getTag(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.STRUCTURE,
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "tide_shrine"))).orElseThrow();
        CoreTests.eq(h, 2, tag.size(), "the tide_shrine tag holds both");
        h.assertTrue(com.celestialascent.ruins.site.RuinSites.byStructure("tide_shrine_compact").orElse(null) == TideSite.SITE, "the compact one has the tide's site");
        var full = TIDE.ruin(level);
        var compact = COMPACT.ruin(level);
        var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, level.registryAccess());
        java.util.function.Function<net.minecraft.world.level.levelgen.structure.Structure, com.google.gson.JsonObject> json =
                st -> net.minecraft.world.level.levelgen.structure.Structure.DIRECT_CODEC.encodeStart(ops, st).getOrThrow().getAsJsonObject();
        CoreTests.eq(h, full.biomes().stream().map(b -> b.unwrapKey().orElseThrow().location().toString()).sorted().toList(),
                compact.biomes().stream().map(b -> b.unwrapKey().orElseThrow().location().toString()).sorted().toList(), "the same biomes");
        CoreTests.eq(h, String.valueOf(json.apply(full).get("avoid")), String.valueOf(json.apply(compact).get("avoid")), "the same avoid list");
        h.assertTrue(compact.site().searchRadius() >= 40 && compact.site().searchRadius() > full.site().searchRadius(), "more reach: " + compact.site().searchRadius());
        int maxDistance = json.apply(compact).get("max_distance_from_center").getAsInt();
        h.assertTrue(maxDistance <= 64 && compact.site().searchRadius() + maxDistance + 8 <= 128, "within 128 blocks of its chunk: " + maxDistance);
        h.succeed();
    }

    /** The compact tide shrine generates: core, skirt, its cistern hall at the north gate; no path, no outer building. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideCompactGenerates(GameTestHelper h) {
        RuinChecks.generates(h, COMPACT, GEN_X, COMPACT_Z, names -> {
            h.assertTrue(names.stream().anyMatch(n -> n.contains("compact_core_")), "a compact core: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("cistern_hall_")), "the cistern hall: " + names);
            h.assertTrue(names.stream().noneMatch(n -> n.contains("_path_") || n.contains("approach_") || n.contains("lighthouse")
                    || n.contains("sea_shrine") || n.contains("tide_gate")), "no paths, wings or approach: " + names);
        });
        h.succeed();
    }

    /** The compact tide shrine comes out the same in any chunk order; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideCompactIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, COMPACT, DET_X, COMPACT_Z);
        h.succeed();
    }

    /** The compact core turns as predicted, its altar on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void tideCompactAltarLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, COMPACT, GEN_X + 160, COMPACT_Z + 160);
        h.succeed();
    }

    /** Over many seeds every compact tide shrine has its vault (within 64 of the altar), the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideCompactStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, COMPACT, GEN_X + 200, COMPACT_Z + 200, 64);
        h.succeed();
    }

    /** The Tide Titan's pool on the compact core (at least 220 water, none flowing), its arena restored losslessly. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void tideCompactArenaRestoresOnTheRuin(GameTestHelper h) {
        arena(h, COMPACT, ARENA_X, COMPACT_Z);
    }

    /** Where the vault is built over water ({@link #tideVaultStaysDryInTheSea}): the band's last spot. */
    static final int SEA_X = 42000;

    /**
     * The tide vault can lie in the open sea (a deep coast). Built where the world has water at every one of its
     * waterloggable blocks (chests, lanterns, slabs, stairs: where the sea would be), none of them is waterlogged (the
     * ruin's liquid_settings: ignore_waterlogging; with vanilla's default they poured the sea into the sealed rooms, seen in
     * the first tide tour), and no water stands in the vault but the cistern's still basin.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideVaultStaysDryInTheSea(GameTestHelper h) {
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        var pool = com.celestialascent.ruins.RuinPlacer.pool(level, TIDE.vaultPool()).orElseThrow();
        var start = com.celestialascent.ruins.RuinPlacer.assemble(level, TIDE.holder(level), pool, new BlockPos(SEA_X, 40, Z), 8, 80);
        h.assertTrue(start.isValid(), "the vault assembles");
        var whole = start.getBoundingBox();
        var area = whole.inflatedBy(4);
        RuinChecks.hold(h, area);
        RuinChecks.restore(level, area);
        RuinChecks.keepLoaded(level, whole);
        // the sea where every waterloggable block of the vault's pieces goes
        java.util.List<BlockPos> wetSpots = new java.util.ArrayList<>();
        for (var piece : start.getPieces()) {
            if (!(piece instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe)) continue;
            var template = level.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse(com.celestialascent.ruins.RuinAudit.name(pe))).orElseThrow();
            for (var info : template.palettes.get(0).blocks()) {
                var wl = net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;
                if (!info.state().hasProperty(wl) || info.state().getValue(wl)) continue; // (the cistern's pickles are wet by design)
                BlockPos at = net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.transform(info.pos(),
                        net.minecraft.world.level.block.Mirror.NONE, pe.getRotation(), BlockPos.ZERO).offset(pe.getPosition());
                wetSpots.add(at);
                level.setBlock(at, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
            }
        }
        h.assertTrue(wetSpots.size() >= 10, "waterloggable blocks in the vault: " + wetSpots.size());
        com.celestialascent.ruins.RuinPlacer.place(level, start);
        java.util.List<String> logged = new java.util.ArrayList<>();
        for (BlockPos q : wetSpots) {
            var st = level.getBlockState(q);
            if (!level.getFluidState(q).isEmpty() && !st.is(net.minecraft.world.level.block.Blocks.WATER) && !st.is(net.minecraft.world.level.block.Blocks.SEAGRASS)
                    && logged.size() < 6) logged.add(q.toShortString() + " " + st);
        }
        CoreTests.eq(h, java.util.List.of(), logged, "vault blocks the sea waterlogged");
        // Right after placing: no water anywhere in the vault but the cistern's still basin.
        java.util.List<String> wet = new java.util.ArrayList<>();
        for (var piece : start.getPieces().subList(1, start.getPieces().size())) {
            String name = com.celestialascent.ruins.RuinAudit.name(piece);
            boolean cistern = name.contains("vault_cistern");
            var b = piece.getBoundingBox();
            // inside its shell (a cap one block thick has no inside: an inverted range would walk off across the world)
            if (b.getXSpan() < 3 || b.getYSpan() < 3 || b.getZSpan() < 3) continue;
            for (BlockPos q : BlockPos.betweenClosed(b.minX() + 1, b.minY() + 1, b.minZ() + 1, b.maxX() - 1, b.maxY() - 1, b.maxZ() - 1)) {
                var f = level.getFluidState(q);
                if (f.isEmpty() || cistern && f.isSource()) continue;
                if (wet.size() < 6) wet.add(name.replaceAll(".*/", "") + " " + q.toShortString() + " " + level.getBlockState(q));
            }
        }
        CoreTests.eq(h, java.util.List.of(), wet, "water inside the vault built over the sea");
        RuinChecks.restore(level, area);
        h.succeed();
    }

    /** Where the path is laid over water ({@link #tidePathIsACausewayOverWater}): a row north of the others. */
    static final int PIER_X = 40000, PIER_Z = 12600;

    /**
     * A tide path over the sea (piers, ruins.PierProcessor): the approach laid over a basin of water 5 deep on the
     * superflat floor lies flush on the water's top, and under it stand piers down to the bed: pillars along its edges,
     * a deck under every other column, no path block left lying on water.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void tidePathIsACausewayOverWater(GameTestHelper h) {
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        var pool = com.celestialascent.ruins.RuinPlacer.pool(level, "ruins/tide/approach").orElseThrow();
        int bed = RuinChecks.ground(level, PIER_X, PIER_Z), top = bed + 5;
        var start = com.celestialascent.ruins.RuinPlacer.assemble(level, TIDE.holder(level), pool, new BlockPos(PIER_X, top, PIER_Z), 1, 80);
        h.assertTrue(start.isValid(), "the approach assembles");
        var path = start.getPieces().get(0).getBoundingBox();
        var area = new net.minecraft.world.level.levelgen.structure.BoundingBox(path.minX() - 8, bed - 4, path.minZ() - 8, path.maxX() + 8, top + 12, path.maxZ() + 8);
        RuinChecks.hold(h, area);
        RuinChecks.restore(level, area);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = area.minX(); x <= area.maxX(); x++)
            for (int z = area.minZ(); z <= area.maxZ(); z++)
                for (int y = bed + 1; y <= top; y++)
                    level.setBlock(p.set(x, y, z), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        // only the path itself (its child, the arrival gate, would stand on its own foundation)
        var only = new net.minecraft.world.level.levelgen.structure.StructureStart(start.getStructure(), start.getChunkPos(), 0,
                new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(java.util.List.of(start.getPieces().get(0))));
        com.celestialascent.ruins.RuinPlacer.place(level, only);
        int laid = 0, decked = 0, pillars = 0;
        java.util.List<String> afloat = new java.util.ArrayList<>();
        for (int x = path.minX(); x <= path.maxX(); x++) {
            for (int z = path.minZ(); z <= path.maxZ(); z++) {
                if (level.getFluidState(p.set(x, top, z)).isEmpty() && level.getBlockState(p).isCollisionShapeFullBlock(level, p)) {
                    laid++;
                    if (!level.getFluidState(p.set(x, top - 1, z)).isEmpty()) {
                        if (afloat.size() < 4) afloat.add(x + " " + z);
                        continue;
                    }
                    decked++;
                    boolean down = true;
                    for (int y = top - 1; y > bed; y--) down &= level.getFluidState(p.set(x, y, z)).isEmpty();
                    if (down) pillars++;
                }
            }
        }
        h.assertTrue(laid >= 60, "the path lies on the water's top: " + laid + " blocks");
        CoreTests.eq(h, java.util.List.of(), afloat, "path blocks lying on water");
        h.assertTrue(pillars >= 6 && pillars < decked, "pillars to the bed along its edges: " + pillars + " of " + decked + " columns");
        RuinChecks.restore(level, area);
        h.succeed();
    }

    /** Where the land side is checked ({@link #tideLandSideIsGradedWithoutLoneColumns}): the deterministic test's row, north. */
    static final int LAND_X = 41000, LAND_Z = 12600;

    /**
     * The tide shrine's land side (fix round): on land rougher than its site rule lets through (hills up to 8 over the
     * floor, trees at chunk borders where the skirt cuts), placed chunk by chunk, no column of natural ground stands 2 or
     * more over all four neighbours (the lone dirt columns of the first tours), no two neighbouring columns of natural
     * ground differ by 3 or more (a cut, not a slope), and no natural column stands 2 or more over the core's floor
     * beside it (a bank round the disc).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideLandSideIsGradedWithoutLoneColumns(GameTestHelper h) {
        CoreTests.eq(h, java.util.List.of(), roughLandAfterPlacing(h, TIDE, LAND_X, LAND_Z), "lone columns and cuts round the tide shrine");
        h.succeed();
    }

    /**
     * Places ruin {@code c} on {@link RuinChecks#sculpt sculpted} land with {@link RuinChecks#plantTrees trees}, chunk by
     * chunk, and lists (at most 8) the columns of natural ground (dirt, sand, stone, gravel at the top) in its box that
     * stand 2 or more over all four neighbours, the neighbouring natural columns 3 or more apart, and the natural columns
     * 2 or more over a neighbouring column of the floor (built, its top at the floor's height). Puts the land back.
     */
    static java.util.List<String> roughLandAfterPlacing(GameTestHelper h, RuinChecks.Case c, int x, int z) {
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        var start = RuinChecks.start(level, c, x, z);
        h.assertTrue(start.isValid(), "the ruin assembles");
        var area = RuinChecks.area(start);
        RuinChecks.hold(h, area);
        var box = start.getBoundingBox();
        int ground = RuinChecks.ground(level, x, z);
        RuinChecks.restore(level, area);
        RuinChecks.sculpt(level, box, ground);
        RuinChecks.plantTrees(level, start, ground);
        com.celestialascent.ruins.RuinPlacer.place(level, start, com.celestialascent.ruins.RuinPlacer.chunks(box));
        // The columns the pieces build on (any block of their templates but air): the ruin's own stone (tuff, andesite and
        // the like in walls and rubble) is not land, and the floor's columns are what a bank stands against.
        java.util.Set<Long> built = new java.util.HashSet<>();
        for (var piece : start.getPieces()) {
            if (!(piece instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe)) continue;
            var template = level.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse(com.celestialascent.ruins.RuinAudit.name(pe))).orElse(null);
            if (template == null || template.palettes.isEmpty()) continue;
            for (var info : template.palettes.get(0).blocks()) {
                if (info.state().isAir()) continue;
                BlockPos at = net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.transform(info.pos(),
                        net.minecraft.world.level.block.Mirror.NONE, pe.getRotation(), BlockPos.ZERO).offset(pe.getPosition());
                built.add(net.minecraft.world.level.ChunkPos.asLong(at.getX(), at.getZ()));
            }
        }
        java.util.List<String> bad = new java.util.ArrayList<>();
        var hm = net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int cx = box.minX() + 1; cx < box.maxX() && bad.size() < 8; cx++) {
            for (int cz = box.minZ() + 1; cz < box.maxZ() && bad.size() < 8; cz++) {
                int top = level.getHeight(hm, cx, cz);
                if (built.contains(net.minecraft.world.level.ChunkPos.asLong(cx, cz)) || !natural(level.getBlockState(p.set(cx, top - 1, cz)))) continue;
                int highest = Integer.MIN_VALUE;
                for (int[] s : sides) {
                    int n = level.getHeight(hm, cx + s[0], cz + s[1]);
                    highest = Math.max(highest, n);
                    boolean floor = built.contains(net.minecraft.world.level.ChunkPos.asLong(cx + s[0], cz + s[1]));
                    boolean land = !floor && natural(level.getBlockState(p.set(cx + s[0], n - 1, cz + s[1])));
                    if (s[0] + s[1] > 0 && Math.abs(n - top) >= 3 && land) bad.add("cut " + cx + " " + cz + ": " + top + " / " + n);
                    if (floor && n == ground + 1 && top >= n + 2) bad.add("bank " + cx + " " + cz + ": " + top + " over the floor");
                }
                if (top >= highest + 2) {
                    StringBuilder col = new StringBuilder();
                    for (int y = top - 3; y <= top + 2; y++) col.append(' ').append(level.getBlockState(p.set(cx, y, cz)).getBlock().getDescriptionId().replace("block.minecraft.", ""));
                    bad.add("lone " + cx + " " + cz + ": " + top + " over " + highest + " [" + col + "]");
                }
            }
        }
        RuinChecks.restore(level, area);
        return bad;
    }

    /** Where the skirt's leaf test builds: the tide band's north row. */
    static final int LEAF_X = 41500, LEAF_Z = 12600;

    /**
     * The skirt's tree check on columns with leaves lying on the ground (RuinSkirtPiece.clearTreeAt; R-2a second fix
     * round), beside a small oak (a log 4 high, a leaf at distance 1 on the ground east of it, persistent leaves west):
     * - world generation (the branch a live world never takes): the natural leaf on the ground goes and its column may be
     *   cut, although a log holds it; the log stays (its own column keeps its trunk); the persistent leaves stay and keep
     *   their column; the trunk's column is kept;
     * - a live world: the natural tree goes whole (log and leaf) from its leaf's column.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void skirtClearsLeavesLyingOnTheGround(GameTestHelper h) {
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        int g = RuinChecks.ground(level, LEAF_X, LEAF_Z);
        var area = new net.minecraft.world.level.levelgen.structure.BoundingBox(LEAF_X - 8, g - 2, LEAF_Z - 8, LEAF_X + 8, g + 12, LEAF_Z + 8);
        RuinChecks.restore(level, area);
        var oak = net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState();
        var leaf = net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 1);
        int flags = net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE;
        Runnable plant = () -> {
            for (int y = 1; y <= 4; y++) level.setBlock(new BlockPos(LEAF_X, g + y, LEAF_Z), oak, flags);
            level.setBlock(new BlockPos(LEAF_X + 1, g + 1, LEAF_Z), leaf, flags);
            level.setBlock(new BlockPos(LEAF_X - 1, g + 1, LEAF_Z), leaf.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), flags);
        };
        int cap = g + 20;
        plant.run();
        h.assertTrue(com.celestialascent.ruins.RuinSkirtPiece.clearTreeAt(level, LEAF_X + 1, LEAF_Z, cap, area, true), "world generation: the leaf on the ground's column may move");
        h.assertTrue(level.getBlockState(new BlockPos(LEAF_X + 1, g + 1, LEAF_Z)).isAir(), "world generation: the natural leaf lying there is gone");
        h.assertTrue(level.getBlockState(new BlockPos(LEAF_X, g + 1, LEAF_Z)).is(net.minecraft.world.level.block.Blocks.OAK_LOG), "world generation: the log stays");
        h.assertFalse(com.celestialascent.ruins.RuinSkirtPiece.clearTreeAt(level, LEAF_X - 1, LEAF_Z, cap, area, true), "world generation: persistent leaves keep their column");
        h.assertTrue(level.getBlockState(new BlockPos(LEAF_X - 1, g + 1, LEAF_Z)).getBlock() instanceof net.minecraft.world.level.block.LeavesBlock, "the persistent leaves stay");
        h.assertFalse(com.celestialascent.ruins.RuinSkirtPiece.clearTreeAt(level, LEAF_X, LEAF_Z, cap, area, true), "world generation: the trunk keeps its column");
        RuinChecks.restore(level, area);
        level.setBlock(new BlockPos(LEAF_X - 1, g + 1, LEAF_Z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), flags);
        for (int y = 1; y <= 4; y++) level.setBlock(new BlockPos(LEAF_X, g + y, LEAF_Z), oak, flags);
        level.setBlock(new BlockPos(LEAF_X + 1, g + 1, LEAF_Z), leaf, flags);
        h.assertTrue(com.celestialascent.ruins.RuinSkirtPiece.clearTreeAt(level, LEAF_X + 1, LEAF_Z, cap, area, false), "a live world: the leaf's column may move");
        h.assertTrue(level.getBlockState(new BlockPos(LEAF_X, g + 1, LEAF_Z)).isAir() && level.getBlockState(new BlockPos(LEAF_X + 1, g + 1, LEAF_Z)).isAir(),
                "a live world: the natural tree goes whole");
        RuinChecks.restore(level, area);
        h.succeed();
    }

    /** Natural ground at a column's top: what the skirt cuts and fills (dirt and grass, sand, stone, gravel). */
    private static boolean natural(net.minecraft.world.level.block.state.BlockState s) {
        return s.is(net.minecraft.tags.BlockTags.DIRT) || s.is(net.minecraft.tags.BlockTags.SAND) || s.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
                || s.is(net.minecraft.world.level.block.Blocks.GRAVEL);
    }

    /** Ticks of a boss's stage change (shared with the framework). */
    static final int TRANSITION = CelestialBoss.TRANSITION_TICKS;
}
