package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.SiteRules;
import com.celestialascent.ruins.SiteSearch;
import com.celestialascent.ruins.site.MagmaSite;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The magma shrine's own GameTests (R-2a): one short test per shared check ({@link RuinChecks}), its own batches and spots
 * (the magma's band: X 45000 to 47000, Z 12000), the fight floor the Magma Titan cracks and charges on, its site rule (the
 * lava sea), and its cracks on the real core. The GameTests run in the flat overworld: the Nether's lava sea and ceiling
 * are checked in the tour's shots.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class MagmaRuinTests {
    private MagmaRuinTests() {}

    static final String BATCH = "ruins_magma", ARENA_BATCH = "ruins_magma_arena";
    static final int GEN_X = 45000, VAULT_X = 45500, DET_X = 46000, ARENA_X = 46500, FLOOR_X = 47000, Z = 12000;

    static final RuinChecks.Case MAGMA = RuinChecks.Case.of(MagmaSite.SITE, "ruins/magma/vault_hall", "magma_shrine/sigil");

    /** What MagmaTitan.crackable accepts besides natural ground and magma: its shrine's floor (within SHRINE_RADIUS of home). */
    static final Set<Block> SHRINE_FLOOR = Set.of(Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS,
            Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE);

    /** The magma shrine generates in full: core, four causeways, two outlying buildings, the crucible hall and the arrival gate. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void magmaRuinGeneratesWithClearRingAndReachableAltar(GameTestHelper h) {
        RuinChecks.generates(h, MAGMA, GEN_X, Z, names -> {
            h.assertTrue(names.stream().filter(n -> n.contains("_causeway_") || n.contains("approach_a") || n.contains("approach_b")).count() >= 4,
                    "four causeways leave the gates: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("crucible_hall_")), "the crucible hall stands at the end of a wing: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("forge_tower") || n.contains("forge_shrine")).count() == 2, "two outlying buildings: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("magma_gate")), "the approach ends in an arrival gate: " + names);
        });
        h.succeed();
    }

    /** The magma vault: sealed chambers, chests rolling the magma vault table, the sigil tablet, guardians that stay. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void magmaVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, MAGMA, VAULT_X, Z);
    }

    /** The magma shrine comes out the same in any chunk order; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void magmaRuinIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, MAGMA, DET_X, Z);
        h.succeed();
    }

    /** The magma core turns as predicted, and its altar lands on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void magmaAltarLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, MAGMA, GEN_X + 160, Z + 160);
        h.succeed();
    }

    /** Over many seeds every magma shrine has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void magmaStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, MAGMA, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The fight floor the Magma Titan needs (spec 5), on every core variant: within its shrine radius (16) the open floor is
     * its shrine's own stone or natural ground (its stage-2 cracks take it), beyond it to the ring's edge natural ground or
     * magma; and the floor is solid without a hole out to 29 blocks (its fist charge runs on ground, knockback lands on it).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void magmaFightFloorCracksAndHoldsTheCharge(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        List<String> bad = new ArrayList<>();
        for (long seed : new long[]{level.getSeed(), 1, 2, 3, 5, 8}) {
            StructureStart start = RuinChecks.start(level, MAGMA, FLOOR_X, Z, seed);
            var area = RuinChecks.area(start);
            RuinChecks.hold(h, area);
            RuinChecks.restore(level, area);
            RuinPlacer.place(level, start);
            BlockPos altar = RuinChecks.altar(level, start, MAGMA);
            h.assertTrue(altar != null, "the altar stands");
            int floor = MAGMA.main().floor(altar);
            for (int dx = -29; dx <= 29; dx++) {
                for (int dz = -29; dz <= 29; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d > 29) continue;
                    BlockPos p = new BlockPos(altar.getX() + dx, floor, altar.getZ() + dz);
                    BlockState s = level.getBlockState(p);
                    if (!s.isCollisionShapeFullBlock(level, p)) {
                        if (bad.size() < 8) bad.add("seed " + seed + " hole at " + p.toShortString() + " " + s.getBlock());
                        continue;
                    }
                    if (d > MAGMA.main().ringOuter() || !level.getBlockState(p.above()).isAir()) continue; // covered: a pillar, the dais, rubble
                    boolean natural = s.is(ArenaEdits.NATURAL_GROUND) || s.is(Blocks.MAGMA_BLOCK);
                    boolean ok = d <= MagmaTitan.SHRINE_RADIUS ? natural || SHRINE_FLOOR.contains(s.getBlock()) : natural;
                    if (!ok && bad.size() < 8) bad.add("seed " + seed + " uncrackable at " + p.toShortString() + " (" + String.format("%.1f", d) + ") " + s.getBlock());
                }
            }
            RuinChecks.restore(level, area);
        }
        CoreTests.eq(h, List.of(), bad, "fight floor cells the titan cannot crack, or holes in the floor");
        h.succeed();
    }

    /**
     * A lava spring over the fight floor is sealed as the core is placed ({@code seal_springs}): a source hanging under a
     * stone ceiling 40 blocks over the floor (air below it, as the Nether's springs hang) becomes netherrack, a lava
     * source enclosed in the ceiling stays, and no lava is left anywhere over the floor.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void magmaSealsTheSpringsOverItsFloor(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StructureStart start = RuinChecks.start(level, MAGMA, SPRING_X, SPRING_Z);
        var area = RuinChecks.area(start);
        RuinChecks.hold(h, area);
        RuinChecks.restore(level, area);
        int floor = RuinChecks.ground(level, SPRING_X, SPRING_Z);
        BlockPos spring = new BlockPos(SPRING_X + 5, floor + 40, SPRING_Z + 3), enclosed = spring.east(3).above();
        for (int dx = -2; dx <= 5; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 0; dy <= 2; dy++)
            level.setBlock(spring.offset(dx, dy, dz), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(spring, Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS); // its underside open: a spring
        level.setBlock(enclosed, Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS); // closed all round: no spring
        RuinPlacer.place(level, start);
        h.assertTrue(level.getBlockState(spring).is(Blocks.NETHERRACK), "the spring over the floor is sealed: " + level.getBlockState(spring));
        h.assertTrue(level.getFluidState(enclosed).isSource(), "lava closed in the rock stays");
        int lava = 0;
        for (BlockPos q : BlockPos.betweenClosed(SPRING_X - 20, floor + 1, SPRING_Z - 20, SPRING_X + 20, floor + 39, SPRING_Z + 20)) {
            if (level.getFluidState(q).is(net.minecraft.tags.FluidTags.LAVA)) lava++;
        }
        CoreTests.eq(h, 0, lava, "lava blocks over the fight floor");
        RuinChecks.restore(level, area);
        for (int dx = -2; dx <= 5; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 0; dy <= 2; dy++)
            level.setBlock(spring.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        h.succeed();
    }

    /**
     * Lava the core's own cut opens is sealed too (the fix round's re-tour: the ring's air, cut into an overhang, opened
     * lava closed in the rock just over it, and two falls poured onto the fight floor; a plug set where the template puts
     * air stood in the fight ring): a source closed in stone right over the ring's template air (its underside open only
     * once the core stands) becomes netherrack; a source at a height the template clears becomes air, not a plug; no lava
     * and no netherrack is left in the ring.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void magmaSealsTheLavaItsOwnCutOpens(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StructureStart start = RuinChecks.start(level, MAGMA, CUT_X, SPRING_Z);
        var area = RuinChecks.area(start);
        RuinChecks.hold(h, area);
        RuinChecks.restore(level, area);
        var core = (net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece) start.getPieces().get(0);
        var t = level.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse(com.celestialascent.ruins.RuinAudit.name(core))).orElseThrow();
        java.util.Map<BlockPos, BlockState> blocks = new java.util.HashMap<>();
        for (var info : t.palettes.get(0).blocks()) blocks.put(info.pos(), info.state());
        // a ring cell (20 east of the middle) whose template air ends under a cell the template leaves to the world
        int c = t.getSize().getX() / 2, top = 1;
        while (blocks.get(new BlockPos(c + 20, top + 1, c)) != null && blocks.get(new BlockPos(c + 20, top + 1, c)).isAir()) top++;
        h.assertTrue(top >= 15 && blocks.get(new BlockPos(c + 20, top + 1, c)) == null, "the ring cell's air ends under the world's cell: top " + top);
        java.util.function.Function<BlockPos, BlockPos> world = l -> net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.transform(l,
                net.minecraft.world.level.block.Mirror.NONE, core.getRotation(), BlockPos.ZERO).offset(core.getPosition());
        BlockPos closed = world.apply(new BlockPos(c + 20, top + 1, c)), cleared = world.apply(new BlockPos(c + 20, top - 4, c));
        for (BlockPos q : BlockPos.betweenClosed(closed.offset(-2, -6, -2), closed.offset(2, 1, 2)))
            level.setBlock(q, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(closed, Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS); // closed in stone: opened by the cut under it
        level.setBlock(cleared, Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(cleared.east(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS); // open beside: a spring the template clears
        RuinPlacer.place(level, start);
        h.assertTrue(level.getBlockState(closed).is(Blocks.NETHERRACK), "the lava the cut opens is sealed: " + level.getBlockState(closed));
        h.assertTrue(level.getBlockState(cleared).isAir(), "where the template clears, its air stands, not a plug: " + level.getBlockState(cleared));
        int floor = RuinChecks.ground(level, CUT_X, SPRING_Z);
        List<String> left = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(closed.offset(-3, 0, -3).atY(floor + 2), closed.offset(3, 0, 3).atY(closed.getY() - 1))) {
            BlockState s = level.getBlockState(q);
            if ((s.is(Blocks.NETHERRACK) || !level.getFluidState(q).isEmpty()) && left.size() < 6) left.add(q.toShortString() + " " + s);
        }
        CoreTests.eq(h, List.of(), left, "lava or netherrack in the ring under the cut");
        RuinChecks.restore(level, area);
        h.succeed();
    }

    /**
     * A spring seal's margin reaches chunks the piece itself does not (R-2a second fix round): the core's box is widened
     * by its margin (6), so the core is placed in the chunk off its north-west corner, which only the margin reaches (no
     * piece's own blocks touch it; the spot is chosen so the core's corner lies 2 blocks inside a chunk), and a spring
     * hanging there 20 over the floor is sealed. Before, that chunk got no piece and the spring stayed.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void magmaSealsItsMarginInChunksNoPieceReaches(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StructureStart start = RuinChecks.start(level, MAGMA, GAP_X, GAP_Z);
        var area = RuinChecks.area(start);
        RuinChecks.hold(h, area);
        RuinChecks.restore(level, area);
        var core = start.getPieces().get(0);
        int m = com.celestialascent.ruins.SealSpringsProcessor.margin(core);
        CoreTests.eq(h, 6, m, "the core's seal margin");
        var box = core.getBoundingBox();
        CoreTests.eq(h, 71 + 2 * m, box.getXSpan(), "the core's box widened by its margin (x)");
        int ownX = box.minX() + m, ownZ = box.minZ() + m; // the template's own corner
        h.assertTrue((ownX & 15) == 2 && (ownZ & 15) == 2, "the core's corner 2 blocks inside a chunk: " + ownX + " " + ownZ);
        int sx = ownX - 4, sz = ownZ - 4; // in the chunk off the corner, inside the margin
        var gap = new net.minecraft.world.level.ChunkPos(sx >> 4, sz >> 4);
        for (var piece : start.getPieces()) {
            int pm = com.celestialascent.ruins.SealSpringsProcessor.margin(piece);
            var b = piece.getBoundingBox();
            boolean touches = b.minX() + pm <= gap.getMaxBlockX() && b.maxX() - pm >= gap.getMinBlockX() && b.minZ() + pm <= gap.getMaxBlockZ()
                    && b.maxZ() - pm >= gap.getMinBlockZ();
            h.assertFalse(touches, "no piece's own blocks reach the corner chunk: " + com.celestialascent.ruins.RuinAudit.name(piece));
        }
        int floor = RuinChecks.ground(level, GAP_X, GAP_Z);
        BlockPos spring = new BlockPos(sx, floor + 20, sz);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = 0; dy <= 1; dy++)
            level.setBlock(spring.offset(dx, dy, dz), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(spring, Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS); // its underside open: a spring
        RuinPlacer.place(level, start);
        h.assertTrue(level.getBlockState(spring).is(Blocks.NETHERRACK), "the spring in the margin's own chunk is sealed: " + level.getBlockState(spring));
        RuinChecks.restore(level, area);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = 0; dy <= 1; dy++)
            level.setBlock(spring.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        h.succeed();
    }

    /** Where the margin test builds: the core's corner (35 from its middle) 2 blocks into a chunk, in the north row. */
    static final int GAP_X = 46501, GAP_Z = 12597;

    /** Where the cut test builds: beside the spring test, in the magma band's north row. */
    static final int CUT_X = 46000;

    /** Where the spring test builds: in the magma band, a row north of the others (Z 12600). */
    static final int SPRING_X = 45000, SPRING_Z = 12600;

    /**
     * The magma shrine's set keeps 8 chunks from the bastions' and fortresses' (minecraft:nether_complexes): in the test
     * server's real Nether, over a block of magma cells, some potential starts lie within the zone of a nether complex's
     * start and are refused, and no magma start the placement allows has one within 8 chunks (Chebyshev).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void magmaKeepsClearOfNetherComplexes(GameTestHelper h) {
        ServerLevel nether = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        h.assertTrue(nether != null, "the test server's Nether");
        var sets = nether.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        var magma = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) sets.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "magma_shrine")).placement();
        var complexes = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) sets.get(
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("nether_complexes")).placement();
        var state = nether.getChunkSource().getGeneratorState();
        long seed = state.getLevelSeed();
        int refused = 0, allowed = 0;
        List<String> bad = new ArrayList<>();
        for (int i = -6; i <= 6; i++) {
            for (int j = -6; j <= 6; j++) {
                var c = magma.getPotentialStructureChunk(seed, i * magma.spacing(), j * magma.spacing());
                if (!magma.isStructureChunk(state, c.x, c.z)) {
                    refused++;
                    continue;
                }
                allowed++;
                for (int a = -1; a <= 1; a++) {
                    for (int b = -1; b <= 1; b++) {
                        var n = complexes.getPotentialStructureChunk(seed, Math.floorDiv(c.x, complexes.spacing()) * complexes.spacing() + a * complexes.spacing(),
                                Math.floorDiv(c.z, complexes.spacing()) * complexes.spacing() + b * complexes.spacing());
                        if (Math.max(Math.abs(n.x - c.x), Math.abs(n.z - c.z)) <= 8 && bad.size() < 4) bad.add(c + " near " + n);
                    }
                }
            }
        }
        h.assertTrue(refused > 0 && allowed > 0, "where they meet, magma cells are refused: " + refused + " refused, " + allowed + " allowed");
        CoreTests.eq(h, List.of(), bad, "allowed magma starts within 8 chunks of a nether complex's start");
        h.succeed();
    }

    /**
     * The start a structure set places in a chunk, as vanilla's ChunkGenerator.createStructures draws it (by weight, the
     * next one where the drawn one gives no start), or null; the chunk must be one of the set's (isStructureChunk).
     */
    static StructureStart setStart(ServerLevel level, net.minecraft.world.level.levelgen.structure.StructureSet set, net.minecraft.world.level.ChunkPos c) {
        var gen = level.getChunkSource().getGenerator();
        long seed = level.getChunkSource().getGeneratorState().getLevelSeed();
        var entries = new ArrayList<>(set.structures());
        var random = new net.minecraft.world.level.levelgen.WorldgenRandom(new net.minecraft.world.level.levelgen.LegacyRandomSource(0L));
        random.setLargeFeatureSeed(seed, c.x, c.z);
        int total = entries.stream().mapToInt(net.minecraft.world.level.levelgen.structure.StructureSet.StructureSelectionEntry::weight).sum();
        while (!entries.isEmpty()) {
            int j = entries.size() == set.structures().size() && entries.size() == 1 ? 0 : random.nextInt(total), k = 0;
            for (var e : entries) {
                j -= e.weight();
                if (j < 0) break;
                k++;
            }
            var structure = entries.get(k).structure().value();
            StructureStart start = structure.generate(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(),
                    level.getStructureManager(), seed, c, 0, level, structure.biomes()::contains);
            if (start.isValid()) return start;
            total -= entries.get(k).weight();
            entries.remove(k);
        }
        return null;
    }

    /**
     * The magma shrine keeps clear of the nether complexes' pieces, not only of their starts (R-2a second fix round): in
     * the test server's real Nether (841 magma cells), every magma start the placement allows next to a fortress or
     * bastion start (up to 12 chunks off) is generated, and the complex there as vanilla draws it; no block the magma
     * ruin places (its templates' blocks, the air it carves included, every piece) lies in a piece of the complex. With a
     * zone of 6 chunks two fortresses' bridges crossed a core's box at 7 chunks; with 8 one fortress bridge still crosses
     * a core's box (at 9 chunks), but 17 blocks over the floor, in the box's empty corner beyond the disc: no block of
     * the ruin goes there (the box overlaps are logged with the nearest one).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = BATCH)
    public static void magmaCoreTouchesNoNetherComplexPiece(GameTestHelper h) {
        ServerLevel nether = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        var sets = nether.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        var magmaSet = sets.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "magma_shrine"));
        var complexSet = sets.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("nether_complexes"));
        var magma = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) magmaSet.placement();
        var complexes = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) complexSet.placement();
        var state = nether.getChunkSource().getGeneratorState();
        long seed = state.getLevelSeed();
        java.util.Map<Long, StructureStart> complexStarts = new java.util.HashMap<>();
        int pairs = 0, sites = 0, nearest = Integer.MAX_VALUE, boxOverlaps = 0;
        List<String> bad = new ArrayList<>();
        for (int i = -14; i <= 14; i++) {
            for (int j = -14; j <= 14; j++) {
                var c = magma.getPotentialStructureChunk(seed, i * magma.spacing(), j * magma.spacing());
                if (!magma.isStructureChunk(state, c.x, c.z)) continue;
                List<StructureStart> near = new ArrayList<>();
                for (int a = -1; a <= 1; a++) {
                    for (int b = -1; b <= 1; b++) {
                        var n = complexes.getPotentialStructureChunk(seed, Math.floorDiv(c.x, complexes.spacing()) * complexes.spacing() + a * complexes.spacing(),
                                Math.floorDiv(c.z, complexes.spacing()) * complexes.spacing() + b * complexes.spacing());
                        if (Math.max(Math.abs(n.x - c.x), Math.abs(n.z - c.z)) > 12 || !complexes.isStructureChunk(state, n.x, n.z)) continue;
                        var start = complexStarts.computeIfAbsent(n.toLong(), k -> setStart(nether, complexSet, n));
                        if (start != null) near.add(start);
                    }
                }
                if (near.isEmpty()) continue;
                StructureStart m = setStart(nether, magmaSet, c);
                if (m == null) continue;
                sites++;
                var core = m.getPieces().get(0);
                int margin = com.celestialascent.ruins.SealSpringsProcessor.margin(core);
                var cb = core.getBoundingBox();
                var own = new net.minecraft.world.level.levelgen.structure.BoundingBox(cb.minX() + margin, cb.minY(), cb.minZ() + margin, cb.maxX() - margin, cb.maxY(), cb.maxZ() - margin);
                for (StructureStart complex : near) {
                    pairs++;
                    for (var piece : complex.getPieces()) {
                        var pb = piece.getBoundingBox();
                        int gapX = Math.max(0, Math.max(pb.minX() - own.maxX(), own.minX() - pb.maxX()));
                        int gapZ = Math.max(0, Math.max(pb.minZ() - own.maxZ(), own.minZ() - pb.maxZ()));
                        nearest = Math.min(nearest, Math.max(gapX, gapZ));
                        if (pb.intersects(own)) boxOverlaps++;
                    }
                    // the blocks the ruin places, against the complex's pieces
                    for (var mp : m.getPieces()) {
                        if (!(mp instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece pe)) continue;
                        var hit = complex.getPieces().stream().filter(q -> q.getBoundingBox().intersects(pe.getBoundingBox())).toList();
                        if (hit.isEmpty()) continue;
                        var t = nether.getStructureManager().get(net.minecraft.resources.ResourceLocation.parse(com.celestialascent.ruins.RuinAudit.name(pe))).orElseThrow();
                        for (var info : t.palettes.get(0).blocks()) {
                            BlockPos at = net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.transform(info.pos(),
                                    net.minecraft.world.level.block.Mirror.NONE, pe.getRotation(), BlockPos.ZERO).offset(pe.getPosition());
                            var q = hit.stream().filter(x -> x.getBoundingBox().isInside(at)).findFirst();
                            if (q.isPresent() && bad.size() < 4) {
                                bad.add(c + " " + com.celestialascent.ruins.RuinAudit.name(pe) + " " + at.toShortString() + " " + info.state().getBlock() + " in "
                                        + complex.getStructure().getClass().getSimpleName() + " at " + complex.getChunkPos() + " " + q.get().getBoundingBox());
                                break;
                            }
                        }
                    }
                }
            }
        }
        com.mojang.logging.LogUtils.getLogger().info("[ruins] magma beside nether complexes: {} magma sites next to a complex, {} pairs, nearest piece {} blocks off a core, {} piece boxes overlapping a core's box",
                sites, pairs, nearest, boxOverlaps);
        h.assertTrue(pairs > 0, "magma sites next to a nether complex to compare: " + sites + " sites, " + pairs + " pairs");
        CoreTests.eq(h, List.of(), bad, "blocks of a magma ruin in a nether complex's piece");
        h.succeed();
    }

    /**
     * The magma core's template keeps the whole fight ring open to the arena's headroom (an overhang of the Nether's rock
     * cannot reach in): on every variant, every ring cell from 2 to 15 over the floor is template air.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void magmaRingIsAirToItsHeadroom(GameTestHelper h) {
        List<String> bad = new ArrayList<>();
        for (String v : List.of("a", "b", "c")) {
            var t = h.getLevel().getStructureManager().get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID,
                    "ruins/magma/core_" + v)).orElseThrow();
            java.util.Map<BlockPos, BlockState> blocks = new java.util.HashMap<>();
            for (var info : t.palettes.get(0).blocks()) blocks.put(info.pos(), info.state());
            int c = t.getSize().getX() / 2;
            for (int x = 0; x < t.getSize().getX(); x++) {
                for (int z = 0; z < t.getSize().getZ(); z++) {
                    double d = Math.hypot(x - c, z - c);
                    if (d <= MAGMA.main().fightFloor() || d > MAGMA.main().ringOuter()) continue;
                    for (int y = 2; y <= 15; y++) {
                        BlockState s = blocks.get(new BlockPos(x, y, z));
                        if ((s == null || !s.isAir()) && bad.size() < 6) bad.add(v + " " + x + " " + y + " " + z + " " + (s == null ? "void" : s.getBlock()));
                    }
                }
            }
        }
        CoreTests.eq(h, List.of(), bad, "ring cells that are not template air up to 15 over the floor");
        h.succeed();
    }

    /**
     * The open rule's real terrain (SiteSearch.terrain, the generator's own column) against the test server's real Nether:
     * over a grid of columns, what it reads at 31 (lava or air with 8 of air over it) matches the generated blocks there on
     * nearly every column, and the grid holds both (lava sea and rock).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void magmaOpenRuleReadsTheRealNether(GameTestHelper h) {
        ServerLevel nether = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        var gen = nether.getChunkSource().getGenerator();
        var ctx = new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(nether.registryAccess(), gen, gen.getBiomeSource(),
                nether.getChunkSource().randomState(), nether.getStructureManager(), nether.getSeed(), new net.minecraft.world.level.ChunkPos(0, 0), nether, b -> true);
        var terrain = SiteSearch.terrain(ctx);
        int open = 0, closed = 0, agree = 0, n = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 10; i++) {
            for (int j = 0; j < 10; j++) {
                int x = 6000 + i * 48 + 7, z = 6000 + j * 48 + 7;
                boolean read = terrain.open(x, 31, z, 8);
                nether.getChunk(x >> 4, z >> 4); // generated now (the Nether's own terrain)
                BlockState at = nether.getBlockState(p.set(x, 31, z));
                boolean real = at.isAir() || !at.getFluidState().isEmpty();
                for (int dy = 1; dy <= 8 && real; dy++) {
                    BlockState s = nether.getBlockState(p.set(x, 31 + dy, z));
                    real = s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty(); // fire, fungi and roots count as open
                }
                n++;
                if (read) open++;
                else closed++;
                if (read == real) agree++;
            }
        }
        h.assertTrue(open > 0 && closed > 0, "the grid holds lava sea and rock: " + open + " open, " + closed + " closed");
        h.assertTrue(agree >= n * 0.9, "the open rule reads the generated Nether: " + agree + " of " + n + " columns agree");
        h.succeed();
    }

    /** The open rule needs fixed_y: the codec refuses it without (it reads the land at that height). */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void openRuleNeedsAFixedHeight(GameTestHelper h) {
        var json = com.google.gson.JsonParser.parseString("{\"open\": {\"above\": 8, \"core_share\": 0.8}}");
        h.assertTrue(SiteRules.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).error().isPresent(), "open without fixed_y is refused");
        var ok = com.google.gson.JsonParser.parseString("{\"fixed_y\": 31, \"open\": {\"above\": 8, \"core_share\": 0.8}}");
        h.assertTrue(SiteRules.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, ok).result().isPresent(), "with fixed_y it is read");
        h.succeed();
    }

    /** A synthetic Nether: the lava sea (open over its top) east of x = 40, netherrack west of it; the biome fits everywhere. */
    private static SiteSearch.Terrain lavaSea(int shore) {
        return new SiteSearch.Terrain() {
            @Override
            public int ground(int x, int z) {
                return 127; // the roof: heightmaps read it in the Nether
            }

            @Override
            public int surface(int x, int z) {
                return 127;
            }

            @Override
            public boolean biome(int x, int y, int z) {
                return true;
            }

            @Override
            public boolean open(int x, int y, int z, int above) {
                return x > shore;
            }
        };
    }

    /**
     * The magma shrine's site rule ({@code open} at {@code fixed_y}): out on the lava sea it is found at the sea's top (31),
     * the search moving toward the open sea; in the netherrack it is refused (the floor would be carved into rock); the
     * codec reads the rule from the structure's JSON.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void magmaSiteWantsTheLavaSea(GameTestHelper h) {
        SiteRules r = MAGMA.ruin(h.getLevel()).site();
        h.assertTrue(r.open().on() && r.fixedY().equals(Optional.of(31)), "the magma shrine asks for the open lava sea at 31: " + r);
        var sea = SiteSearch.find(lavaSea(-1000), r, 0, 0, null);
        h.assertTrue(sea.isPresent() && sea.get().y() == 31, "the open sea is a site, its floor at the lava's top: " + sea);
        h.assertTrue(SiteSearch.find(lavaSea(1000), r, 0, 0, null).isEmpty(), "solid netherrack is refused");
        var shore = SiteSearch.find(lavaSea(-10), r, 0, 0, null);
        h.assertTrue(shore.isPresent() && shore.get().x() > 0, "near a shore the search moves out onto the sea: " + shore);
        h.succeed();
    }

    /**
     * The Magma Titan on the real magma core: its stage change cracks the shrine's floor into magma (arena edits on the
     * ruin's blocks, none refused), and once it is gone the arena is as before, block for block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void magmaArenaRestoresOnTheRuin(GameTestHelper h) {
        int settle = 2 + com.celestialascent.boss.CelestialBoss.TRANSITION_TICKS + 30;
        RuinChecks.arenaRoundTrip(h, MAGMA, ARENA_X, Z, (level, altar) -> {
            level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            MagmaTitan titan = Titans.MAGMA_TITAN.get().create(level);
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            titan.load(tag);
            titan.moveTo(altar.getX() + 0.5, altar.getY() - 2, altar.getZ() + 7.5, 180, 0);
            titan.setHome(altar);
            level.addFreshEntity(titan);
            return titan;
        }, (helper, boss, target) -> {
            AiRuleTests.idle(boss);
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
            });
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f)); // stage 2: the floor cracks
            helper.runAfterDelay(settle - 4, () -> {
                int cracks = boss.arena().positions(MagmaTitan.CRACKS).size();
                helper.assertTrue(cracks >= 20, "the cracks ran over the ruin's floor: " + cracks + " cells");
            });
        }, settle, 20);
    }
}
