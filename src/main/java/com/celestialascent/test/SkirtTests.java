package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.RuinSkirtPiece;
import com.celestialascent.ruins.RuinStructure;
import com.celestialascent.ruins.StepsProcessor;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The ruin skirt ({@link RuinSkirtPiece}) on made-up scenes: a disc-shaped core footprint up in the air over the
 * superflat test world (room for a ravine under it), land raised round it so the skirt cuts, then the skirt placed chunk
 * by chunk as world generation does (here in a live world). Each test uses its own spot and puts the land back.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SkirtTests {
    private SkirtTests() {}

    static final String BATCH = "ruins_skirt";
    static final int Z = 12000, WATER_X = 15000, GROUND_X = 15500, TREE_X = 16000, ARCH_X = 16500, RAVINE_X = 17000, LOGS_X = 17500, EDGE_X = 18000,
            SHORE_X = 18500, SPIKES_X = 19000, LAYER_X = 19500, NETHER_X = 20000, CAVE_X = 20500;
    /** The disc's radius and the skirt's margin, cut and fill (the frost shrine's). */
    static final int R = 5, MARGIN = 16, MAX = 16;

    /** A disc-shaped footprint of radius r round (cx, cz), its floor at {@code floor}. */
    static RuinSkirtPiece.Footprint disc(int cx, int cz, int r, int floor, int margin, boolean core) {
        int size = 2 * r + 1;
        long[] mask = new long[(size * size + 63) >> 6];
        for (int i = 0; i < size; i++) {
            for (int j = 0; j < size; j++) {
                if ((i - r) * (i - r) + (j - r) * (j - r) <= r * r) mask[(i * size + j) >> 6] |= 1L << ((i * size + j) & 63);
            }
        }
        return new RuinSkirtPiece.Footprint(cx - r, cz - r, size, size, floor, margin, core, mask, core ? new long[mask.length] : new long[0]);
    }

    /** A scene: the core's disc (its floor of stone bricks) up in the air, the land round it raised to {@code floor + rise}. */
    static final class Scene {
        final ServerLevel level;
        final int cx, cz, floor;
        final RuinSkirtPiece skirt;
        final BoundingBox area;

        Scene(ServerLevel level, int cx, int cz, RuinSkirtPiece.Footprint core) {
            this(level, cx, cz, List.of(core));
        }

        /** A scene with these footprints (the core first). */
        Scene(ServerLevel level, int cx, int cz, List<RuinSkirtPiece.Footprint> footprints) {
            this.level = level;
            this.cx = cx;
            this.cz = cz;
            this.floor = footprints.get(0).floorY();
            this.skirt = new RuinSkirtPiece(footprints, MAX, MAX);
            BoundingBox b = skirt.getBoundingBox();
            this.area = new BoundingBox(b.minX() - 2, RuinChecks.ground(level, cx, cz) - 1, b.minZ() - 2, b.maxX() + 2, floor + 40, b.maxZ() + 2);
            RuinChecks.restore(level, area);
        }

        Scene(ServerLevel level, int cx, int cz) {
            this(level, cx, cz, disc(cx, cz, R, RuinChecks.ground(level, cx, cz) + 30, MARGIN, true));
        }

        void set(int x, int y, int z, BlockState s) {
            level.setBlock(new BlockPos(x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        BlockState get(int x, int y, int z) {
            return level.getBlockState(new BlockPos(x, y, z));
        }

        /** The land: outside the disc, {@code fill} from floor - 4 up, {@code top} at floor + rise; the disc's floor in it. */
        void land(int rise, BlockState top, BlockState fill) {
            var core = skirt.footprints().get(0);
            int half = R + 22;
            for (int x = cx - half; x <= cx + half; x++) {
                for (int z = cz - half; z <= cz + half; z++) {
                    if (core.filled(x, z)) {
                        set(x, floor, z, Blocks.STONE_BRICKS.defaultBlockState());
                        continue;
                    }
                    for (int y = floor - 4; y < floor + rise; y++) set(x, y, z, fill);
                    set(x, floor + rise, z, top);
                }
            }
        }

        /** Places the skirt into every chunk it covers, one chunk at a time. */
        void place() {
            for (ChunkPos cp : RuinPlacer.chunks(skirt.getBoundingBox())) {
                level.getChunk(cp.x, cp.z);
                BoundingBox chunkBox = new BoundingBox(cp.getMinBlockX(), level.getMinBuildHeight(), cp.getMinBlockZ(), cp.getMaxBlockX(),
                        level.getMaxBuildHeight() - 1, cp.getMaxBlockZ());
                skirt.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(0), chunkBox, cp, BlockPos.ZERO);
            }
        }

        /** The height of the first free block over a column (motion blocking, no leaves; a snow layer is free). */
        int height(int x, int z) {
            for (int y = floor + 30; y > floor - 30; y--) {
                BlockState s = get(x, y, z);
                if (!s.isAir() && !s.is(Blocks.SNOW) && !s.is(net.minecraft.tags.BlockTags.LEAVES)) return y + 1;
            }
            return Integer.MIN_VALUE;
        }

        void restore() {
            RuinChecks.restore(level, area);
        }
    }

    // ------------------------------------------------------------------ pure: weights, pads, noise

    /** The distance fields are there as soon as the skirt is made, loaded or moved: no thread ever sees them half made. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void skirtWeightsAreReadyWhenMadeOrLoaded(GameTestHelper h) {
        var core = disc(0, 0, R, 70, MARGIN, true);
        var building = disc(30, 0, 3, 74, 12, false);
        RuinSkirtPiece made = new RuinSkirtPiece(List.of(core, building), MAX, MAX);
        h.assertTrue(made.ready(), "made");
        CompoundTag tag = made.createTag(StructurePieceSerializationContext.fromLevel(h.getLevel()));
        RuinSkirtPiece loaded = new RuinSkirtPiece(tag);
        h.assertTrue(loaded.ready(), "loaded");
        CoreTests.eq(h, made.target(12, 3, 66), loaded.target(12, 3, 66), "the same blend after loading");
        loaded.shiftCore(3);
        h.assertTrue(loaded.ready(), "moved");
        CoreTests.eq(h, 73, loaded.footprints().get(0).floorY(), "the core moved up");
        RuinSkirtPiece single = new RuinSkirtPiece(List.of(core), MAX, MAX);
        single.shiftCore(3);
        CoreTests.eq(h, 73 + MAX, single.getBoundingBox().maxY(), "the box follows the core");
        // One piece, loaded once, read by many threads at the same moment (as world generation threads share a start): all
        // see the same numbers (its fields are final and made before the piece is shared).
        double want = made.target(9, 2, 60);
        RuinSkirtPiece shared = new RuinSkirtPiece(tag);
        List<Thread> threads = new ArrayList<>();
        double[] seen = new double[8];
        java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        for (int i = 0; i < seen.length; i++) {
            int k = i;
            threads.add(new Thread(() -> {
                try {
                    go.await();
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                double t = 0;
                for (int n = 0; n < 200; n++) t = shared.target(9, 2, 60);
                seen[k] = t;
            }));
        }
        threads.forEach(Thread::start);
        go.countDown();
        for (Thread t : threads) {
            try {
                t.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
        for (double s : seen) CoreTests.eq(h, want, s, "a thread's blend");
        h.succeed();
    }

    /**
     * A building 8 blocks over the core's floor, inside the core's margin, gets its own floor as its pad (the mix of the
     * floors, weighted by pull alone, put it 2 blocks low), and the land right beside it lies within a block of it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void skirtGivesEachBuildingItsOwnFloor(GameTestHelper h) {
        var core = disc(0, 0, R, 70, MARGIN, true);
        var building = disc(R + 9, 0, 3, 78, 12, false); // its edge 6 blocks from the core's
        RuinSkirtPiece skirt = new RuinSkirtPiece(List.of(core, building), MAX, MAX);
        for (int x = R + 6; x <= R + 12; x++) {
            for (int z = -3; z <= 3; z++) {
                if (building.filled(x, z)) CoreTests.eq(h, 79.0, skirt.target(x, z, 75), "the building's pad at " + x + " " + z);
            }
        }
        double beside = skirt.target(R + 13, 0, 75);
        h.assertTrue(Math.abs(beside - 79) <= 1, "beside the building, on its outer side: " + beside);
        double between = skirt.target(R + 4, 0, 75);
        h.assertTrue(between > 71 && between < 79, "between the core and the building, between their floors: " + between);
        CoreTests.eq(h, 71.0, skirt.target(R, 0, 75), "the core's own edge: its floor");
        h.succeed();
    }

    /**
     * A building on land rising 6 blocks above its floor keeps a level apron: within 2 blocks of its footprint the land
     * lies at its pad (it rose two blocks within three of a vault hall's wall on frost_1's uphill side), and the land still
     * meets the hill by the margin. The core keeps its blend as it was (no apron).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void skirtKeepsALevelApronRoundBuildings(GameTestHelper h) {
        var core = disc(0, 0, R, 70, MARGIN, true);
        var hall = disc(40, 0, 4, 70, 12, false);
        RuinSkirtPiece skirt = new RuinSkirtPiece(List.of(core, hall), MAX, MAX);
        int pad = 71, hill = pad + 6;
        List<String> high = new ArrayList<>();
        int checked = 0;
        for (int x = 40 - 8; x <= 40 + 8; x++) {
            for (int z = -8; z <= 8; z++) {
                double d = Math.hypot(x - 40, z) - 4;
                if (d <= 0.5 || d > 2) continue;
                checked++;
                long t = Math.round(skirt.target(x, z, hill));
                if (t != pad && high.size() < 6) high.add(x + " " + z + ": " + t);
            }
        }
        h.assertTrue(checked > 20, "apron columns checked: " + checked);
        CoreTests.eq(h, List.of(), high, "apron columns off the pad");
        double far = skirt.target(40 + 4 + 12, 0, hill);
        h.assertTrue(Double.isNaN(far) || Math.round(far) == hill, "the hill by the margin's end: " + far);
        h.assertTrue(Math.round(skirt.target(R + 6, 0, hill)) > pad, "the core has no apron (its blend starts at its edge): " + skirt.target(R + 6, 0, hill));
        h.succeed();
    }

    /**
     * Which buildings get a shore: every one, unless its template name matches the skirt's {@code no_shore} patterns (a
     * pier, a tower standing in a lake by design). The frost shrine names none, so its arrival gate gets one too (it stood
     * on a frozen lake: frost_0_approach).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void skirtShoresEveryBuildingButTheOnesNamedOtherwise(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        StructureStart start = RuinChecks.start(level, RuinTests.FROST, LAYER_X, Z);
        List<net.minecraft.world.level.levelgen.structure.StructurePiece> pieces = new ArrayList<>(start.getPieces());
        pieces.removeIf(p -> p instanceof RuinSkirtPiece);
        var gen = level.getChunkSource().getGenerator();
        var ctx = new Structure.GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(),
                level.getStructureManager(), level.getSeed(), start.getChunkPos(), level, b -> true);
        RuinStructure frost = RuinTests.FROST.ruin(level);
        var rules = frost.skirt().orElseThrow();
        CoreTests.eq(h, List.of(), rules.noShore(), "the frost shrine names no building without a shore");
        var all = RuinStructure.skirt(ctx, pieces, rules, 0).footprints();
        h.assertTrue(!all.get(0).shore() && all.stream().skip(1).allMatch(RuinSkirtPiece.Footprint::shore), "every building has a shore, the core none");
        var noGate = new RuinStructure.SkirtRules(rules.margin(), rules.buildingMargin(), rules.maxCut(), rules.maxFill(), List.of("approach_gate"));
        var some = RuinStructure.skirt(ctx, pieces, noGate, 0).footprints();
        long without = some.stream().skip(1).filter(f -> !f.shore()).count();
        CoreTests.eq(h, 1L, without, "a building named in no_shore gets none (the arrival gate)");
        h.succeed();
    }

    /**
     * The blend is not a set of concentric terraces: the span wanders with the angle and the height is dithered, so many
     * columns differ from the plain blend, by two blocks at most (the steps' edges wander), while the land right at the core
     * stays at its floor, and still no column stands two blocks above its neighbour.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void skirtNoiseBreaksTheTerraces(GameTestHelper h) {
        var core = disc(0, 0, 12, 70, MARGIN, true);
        RuinSkirtPiece skirt = new RuinSkirtPiece(List.of(core), MAX, MAX);
        int n = 12 + MARGIN, band = 0, moved = 0, far = 0;
        int[][] hh = new int[2 * n + 1][2 * n + 1];
        for (int x = -n; x <= n; x++) {
            for (int z = -n; z <= n; z++) {
                double t = skirt.target(x, z, 64), plain = skirt.target(x, z, 64, false); // land 7 under the floor: the skirt fills
                hh[x + n][z + n] = Double.isNaN(t) ? 64 : (int) Math.floor(t + 0.5);
                double d = Math.hypot(x, z) - 12;
                if (d < 2 || Double.isNaN(plain)) continue;
                int diff = hh[x + n][z + n] - (int) Math.floor(plain + 0.5);
                band++;
                if (diff != 0) moved++;
                if (Math.abs(diff) > 2) far++;
            }
        }
        h.assertTrue(moved > band / 8, "columns the noise moved: " + moved + " of " + band);
        CoreTests.eq(h, 0, far, "columns the noise moved more than two blocks");
        CoreTests.eq(h, 71.0, skirt.target(12, 0, 64), "the core's edge keeps its floor");
        int steep = 0;
        for (int x = 0; x < 2 * n; x++) {
            for (int z = 0; z < 2 * n; z++) {
                if (Math.abs(hh[x][z] - hh[x + 1][z]) > 1 || Math.abs(hh[x][z] - hh[x][z + 1]) > 1) steep++;
            }
        }
        CoreTests.eq(h, 0, steep, "columns two blocks above a neighbour");
        h.succeed();
    }

    // ------------------------------------------------------------------ water, natural ground, structures

    /**
     * A building at a lake's edge (a watch post half in a frozen lake, an arrival gate on the ice) gets solid ground under
     * it and within 2 blocks round it, up to its pad (the local shore: grass with snow where it is cold, sand on a sandy
     * bed), even though its pad is the water's own height; the lake farther out stays open, and a building that stands in
     * the water by design (a pier: no shore) keeps the water round it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void skirtGivesBuildingsAShoreInWater(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int cx = SHORE_X, cz = Z, floor = RuinChecks.ground(level, cx, cz) + 30;
        var core = disc(cx, cz, R, floor, MARGIN, true);
        var post = disc(cx + 14, cz, 2, floor, 12, false).withShore(true);
        var pier = disc(cx - 14, cz, 2, floor, 12, false);
        Scene s = new Scene(level, cx, cz, List.of(core, post, pier));
        s.land(0, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        // A lake round each building's outer half: its bed 4 under the pad, water up to the pad's height (the surface), frozen
        // north of the post.
        for (int side : new int[]{1, -1}) {
            int bx = cx + 14 * side;
            for (int x = bx; x != bx + 12 * side; x += side) {
                for (int z = cz - 7; z <= cz + 7; z++) {
                    s.set(x, floor - 4, z, Blocks.SAND.defaultBlockState());
                    for (int y = floor - 3; y <= floor; y++) s.set(x, y, z, Blocks.WATER.defaultBlockState());
                    if (side == 1 && z < cz) s.set(x, floor, z, Blocks.ICE.defaultBlockState());
                }
            }
        }
        s.place();
        int shore = 0, wet = 0, open = 0, openChecked = 0, pierWater = 0, pierChecked = 0;
        List<String> where = new ArrayList<>();
        for (int x = cx + 9; x <= cx + 25; x++) {
            for (int z = cz - 7; z <= cz + 7; z++) {
                double d = Math.hypot(x - (cx + 14), z - cz) - 2;
                if (x < cx + 14) continue;
                if (d <= 2) {
                    shore++;
                    BlockState top = s.get(x, floor, z), above = s.get(x, floor + 1, z);
                    boolean ok = top.isCollisionShapeFullBlock(level, new BlockPos(x, floor, z)) && !top.is(net.minecraft.tags.BlockTags.ICE)
                            && above.getFluidState().isEmpty();
                    for (int y = floor - 3; y < floor; y++) ok &= s.get(x, y, z).getFluidState().isEmpty();
                    if (!ok) {
                        wet++;
                        if (where.size() < 4) where.add(x + " " + z + ": " + top.getBlock() + " / " + above.getBlock());
                    }
                } else if (d >= 5) {
                    openChecked++;
                    if (s.get(x, floor - 1, z).is(Blocks.WATER)) open++;
                }
            }
        }
        for (int x = cx - 25; x <= cx - 14; x++) {
            for (int z = cz - 7; z <= cz + 7; z++) {
                if (Math.hypot(x - (cx - 14), z - cz) - 2 > 2) continue;
                pierChecked++;
                if (s.get(x, floor - 1, z).is(Blocks.WATER)) pierWater++;
            }
        }
        h.assertTrue(shore > 15, "columns of the lake within 2 blocks of the post: " + shore);
        CoreTests.eq(h, 0, wet, "of them, still water or ice up to the pad " + where);
        CoreTests.eq(h, Blocks.GRASS_BLOCK, s.get(cx + 17, floor, cz + 1).getBlock(), "the shore's top beside the post");
        CoreTests.eq(h, openChecked, open, "lake columns 5 or more blocks from the post still open water");
        h.assertTrue(openChecked > 30, "open lake columns checked: " + openChecked);
        CoreTests.eq(h, pierChecked, pierWater, "water round the pier (no shore)");
        s.restore();
        h.succeed();
    }

    /**
     * Snow blocks near the walls (vanilla's ice spikes start on them, placed after structures): on flat land at the floor's
     * height, which the blend does not move, none stays on top within 6 blocks of the core, and within 12 in the
     * ice_spikes biome (a big spike reached a vault hall's wall from 7 blocks); farther out the land keeps them.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void skirtKeepsSnowBlocksOffTheWalls(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Scene s = new Scene(level, SPIKES_X, Z);
        s.land(0, Blocks.SNOW_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        var biomes = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        BlockPos from = new BlockPos(s.cx, s.floor - 2, s.cz - 30), to = new BlockPos(s.cx + 30, s.floor + 6, s.cz + 30);
        var before = level.getBiome(from.offset(8, 3, 30));
        net.minecraft.server.commands.FillBiomeCommand.fill(level, from, to, biomes.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.ICE_SPIKES));
        try {
            h.assertTrue(level.getBiome(new BlockPos(s.cx + 12, s.floor + 1, s.cz)).is(net.minecraft.world.level.biome.Biomes.ICE_SPIKES), "ice spikes east of the core");
            s.place();
        } finally {
            net.minecraft.server.commands.FillBiomeCommand.fill(level, from, to, before);
        }
        int westNear = 0, westFar = 0, eastNear = 0, eastFar = 0, wn = 0, wf = 0, en = 0, ef = 0;
        for (int x = s.cx - 20; x <= s.cx + 20; x++) {
            if (Math.abs(x - s.cx) < 6) continue; // where the biome changes (it is set in 4-block cells)
            for (int z = s.cz - 20; z <= s.cz + 20; z++) {
                double d = Math.hypot(x - s.cx, z - s.cz) - R;
                boolean snowBlock = s.get(x, s.floor, z).is(Blocks.SNOW_BLOCK);
                if (x < s.cx) {
                    if (d >= 1 && d < 5) { wn++; if (snowBlock) westNear++; }
                    if (d > 7 && d < 11) { wf++; if (!snowBlock) westFar++; }
                } else {
                    if (d >= 1 && d < 11) { en++; if (snowBlock) eastNear++; }
                    if (d > 13 && d < 15) { ef++; if (!snowBlock) eastFar++; }
                }
            }
        }
        h.assertTrue(wn > 10 && wf > 10 && en > 10 && ef > 10, "columns checked: " + wn + " " + wf + " " + en + " " + ef);
        CoreTests.eq(h, 0, westNear, "snow blocks on top within 6 blocks (plains)");
        CoreTests.eq(h, 0, westFar, "plains columns 7 to 11 blocks out that lost their snow block");
        CoreTests.eq(h, 0, eastNear, "snow blocks on top within 12 blocks (ice spikes)");
        CoreTests.eq(h, 0, eastFar, "ice spikes columns 13 to 15 blocks out that lost their snow block");
        h.assertTrue(s.get(s.cx - 8, s.floor, s.cz).is(Blocks.GRASS_BLOCK) && s.get(s.cx - 8, s.floor + 1, s.cz).is(Blocks.SNOW),
                "snowy grass with a snow layer instead");
        s.restore();
        h.succeed();
    }

    /**
     * A core partly in a lake: the water over the core's floor stays (it was drained wherever the core's template had
     * nothing above its floor), the natural land over the floor goes, and the lake beside the core stays.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void skirtLeavesTheWaterAtTheCore(GameTestHelper h) {
        Scene s = new Scene(h.getLevel(), WATER_X, Z);
        s.land(3, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        var core = s.skirt.footprints().get(0);
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int x = s.cx - R; x <= s.cx + R; x++) {
            for (int z = s.cz - R; z <= s.cz + R; z++) {
                if (!core.filled(x, z)) continue;
                for (int y = s.floor + 1; y <= s.floor + 2; y++) s.set(x, y, z, x > s.cx ? water : Blocks.DIRT.defaultBlockState());
            }
        }
        // The lake south of the core: its bed 3 under the floor, its top 2 over it.
        for (int x = s.cx - 2; x <= s.cx + 2; x++) {
            for (int z = s.cz + R + 1; z <= s.cz + R + 4; z++) {
                s.set(x, s.floor - 3, z, Blocks.SAND.defaultBlockState());
                for (int y = s.floor - 2; y <= s.floor + 1; y++) s.set(x, y, z, water);
                for (int y = s.floor + 2; y <= s.floor + 3; y++) s.set(x, y, z, Blocks.AIR.defaultBlockState());
            }
        }
        s.place();
        int dry = 0, land = 0, lake = 0;
        for (int x = s.cx - R; x <= s.cx + R; x++) {
            for (int z = s.cz - R; z <= s.cz + R; z++) {
                if (!core.filled(x, z)) continue;
                for (int y = s.floor + 1; y <= s.floor + 2; y++) {
                    if (x > s.cx && !s.get(x, y, z).is(Blocks.WATER)) dry++;
                    if (x < s.cx && !s.get(x, y, z).isAir()) land++;
                }
            }
        }
        for (int x = s.cx - 2; x <= s.cx + 2; x++)
            for (int z = s.cz + R + 1; z <= s.cz + R + 4; z++)
                for (int y = s.floor - 2; y <= s.floor + 1; y++) if (!s.get(x, y, z).is(Blocks.WATER)) lake++;
        CoreTests.eq(h, 0, dry, "water over the core's floor drained");
        CoreTests.eq(h, 0, land, "natural land left standing over the core's floor");
        CoreTests.eq(h, 0, lake, "water of the lake beside the core gone");
        s.restore();
        h.succeed();
    }

    /**
     * Snowy land 5 over the floor, which the skirt cuts: powder snow is never copied (snow blocks, or snowy grass near the
     * core) and no powder snow is left under a new top; a crop, a chest and an igloo-like structure (snow blocks inside
     * another structure's piece) are left alone; a frozen lake counts as water (no cut through its ice); within 6 blocks
     * of the core no snow block stays on top (ice spikes), farther out the cut land keeps its snow blocks.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void skirtCutsAndCopiesOnlyNaturalGround(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Scene s = new Scene(level, GROUND_X, Z);
        BlockState snow = Blocks.SNOW_BLOCK.defaultBlockState(), powder = Blocks.POWDER_SNOW.defaultBlockState();
        s.land(5, snow, Blocks.DIRT.defaultBlockState());
        int top = s.floor + 5, e = s.cx + R; // the core's east edge: features at e + d lie d blocks from it
        // powder snow, near (in the snow free band) and far
        for (int d : new int[]{3, 7}) {
            s.set(e + d, top, s.cz, powder);
            s.set(e + d, top - 1, s.cz, powder);
        }
        // a crop
        s.set(e + 3, top, s.cz + 3, Blocks.FARMLAND.defaultBlockState());
        s.set(e + 3, top + 1, s.cz + 3, Blocks.WHEAT.defaultBlockState());
        // a chest
        s.set(e + 3, top + 1, s.cz - 3, Blocks.CHEST.defaultBlockState());
        // an igloo-like structure: snow blocks over the land, inside another structure's piece
        int ix = e + 4, iz = s.cz + 7;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 1; y <= 2; y++) s.set(ix + dx, top + y, iz + dz, snow);
        Structure other = RuinPlacer.structure(level, "frost_shrine").orElseThrow().value();
        LevelChunk chunk = level.getChunk(ix >> 4, iz >> 4);
        Map<Structure, StructureStart> starts = new HashMap<>(chunk.getAllStarts());
        Map<Structure, LongSet> refs = new HashMap<>();
        chunk.getAllReferences().forEach((k, v) -> refs.put(k, new LongOpenHashSet(v)));
        ChunkPos igloo = new ChunkPos(ix >> 4, iz >> 4);
        chunk.setStartForStructure(other, new StructureStart(other, igloo, 0,
                new PiecesContainer(List.of(new RuinSkirtPiece(List.of(disc(ix, iz, 1, top, 2, false)), 4, 4)))));
        chunk.addReferenceForStructure(other, igloo.toLong());
        // a frozen lake: its bed 2 under the floor, water up to 3 over it, ice on top
        int fx = s.cx, fz = s.cz - R - 3;
        s.set(fx, s.floor - 2, fz, Blocks.SAND.defaultBlockState());
        for (int y = s.floor - 1; y <= s.floor + 3; y++) s.set(fx, y, fz, Blocks.WATER.defaultBlockState());
        s.set(fx, s.floor + 4, fz, Blocks.ICE.defaultBlockState());
        s.set(fx, s.floor + 5, fz, Blocks.AIR.defaultBlockState());
        try {
            s.place();
        } finally {
            chunk.setAllStarts(starts);
            chunk.setAllReferences(refs);
        }
        // powder snow
        for (int d : new int[]{3, 7}) {
            int hh = s.height(e + d, s.cz);
            BlockState t = s.get(e + d, hh - 1, s.cz);
            h.assertTrue(hh < top + 1, "the powder snow column " + d + " out was cut: " + hh);
            h.assertTrue(d < RuinSkirtPiece.SNOW_FREE ? t.is(Blocks.GRASS_BLOCK) : t.is(Blocks.SNOW_BLOCK), "its new top " + d + " out: " + t);
            for (int y = hh - 4; y < hh; y++) h.assertFalse(s.get(e + d, y, s.cz).is(Blocks.POWDER_SNOW), "powder snow under the new top " + d + " out");
        }
        CoreTests.eq(h, Blocks.FARMLAND, s.get(e + 3, top, s.cz + 3).getBlock(), "the farmland stays");
        CoreTests.eq(h, Blocks.WHEAT, s.get(e + 3, top + 1, s.cz + 3).getBlock(), "the wheat stays");
        CoreTests.eq(h, Blocks.CHEST, s.get(e + 3, top + 1, s.cz - 3).getBlock(), "the chest stays");
        CoreTests.eq(h, Blocks.SNOW_BLOCK, s.get(e + 3, top, s.cz - 3).getBlock(), "the land under the chest stays");
        int igloo2 = 0;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 0; y <= 2; y++) if (s.get(ix + dx, top + y, iz + dz).is(Blocks.SNOW_BLOCK)) igloo2++;
        CoreTests.eq(h, 27, igloo2, "the other structure's snow blocks (and the land under them)");
        CoreTests.eq(h, Blocks.ICE, s.get(fx, s.floor + 4, fz).getBlock(), "the frozen lake keeps its ice");
        for (int y = s.floor - 1; y <= s.floor + 3; y++) CoreTests.eq(h, Blocks.WATER, s.get(fx, y, fz).getBlock(), "and its water at " + y);
        // Snow blocks on the cut land: none within 6 of the core, kept farther out.
        int near = 0, nearChecked = 0, far = 0, farChecked = 0;
        for (int x = e + 1; x <= e + 14; x++) {
            for (int z = s.cz - 16; z <= s.cz - 4; z++) {
                if (x >= ix - 2 && x <= ix + 2 && z >= iz - 2 && z <= iz + 2) continue;
                int hh = s.height(x, z);
                double d = Math.hypot(x - s.cx, z - s.cz) - R;
                if (hh > top) continue; // not cut
                boolean snowBlock = s.get(x, hh - 1, z).is(Blocks.SNOW_BLOCK);
                if (d < RuinSkirtPiece.SNOW_FREE - 1.5) {
                    nearChecked++;
                    if (snowBlock) near++;
                } else if (d > RuinSkirtPiece.SNOW_FREE + 1.5) {
                    farChecked++;
                    if (snowBlock) far++;
                }
            }
        }
        h.assertTrue(nearChecked >= 6 && farChecked > 10, "columns checked: " + nearChecked + " near, " + farChecked + " far");
        CoreTests.eq(h, 0, near, "snow blocks on top within the snow free band");
        CoreTests.eq(h, farChecked, far, "snow blocks on top farther out");
        s.restore();
        h.succeed();
    }

    /**
     * Trees on land the skirt cuts, in a live world: a tree goes whole (trunk and leaves, nothing floating) and its column
     * is cut; a tree beside a chest, and one taller than the scanned height (the retrogen's reach), stay with their
     * columns; and a dirt pillar over that height is not cut either.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void skirtRemovesWholeTreesOrNone(GameTestHelper h) {
        Scene s = new Scene(h.getLevel(), TREE_X, Z);
        s.land(5, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        int top = s.floor + 5, e = s.cx + R, cap = s.skirt.getBoundingBox().maxY() + 6;
        tree(s, e + 3, s.cz, top + 1, 5);
        tree(s, e + 3, s.cz + 8, top + 1, 5);
        s.set(e + 4, top + 1, s.cz + 8, Blocks.CHEST.defaultBlockState());
        tree(s, e + 3, s.cz - 8, top + 1, cap - top + 2);
        for (int y = top + 1; y <= cap + 3; y++) s.set(e + 3, y, s.cz - 14, Blocks.DIRT.defaultBlockState());
        s.place();
        int wood = 0, leaves = 0;
        for (int x = e; x <= e + 6; x++)
            for (int z = s.cz - 3; z <= s.cz + 3; z++)
                for (int y = s.floor; y <= top + 9; y++) {
                    BlockState b = s.get(x, y, z);
                    if (b.is(net.minecraft.tags.BlockTags.LOGS)) wood++;
                    if (b.is(net.minecraft.tags.BlockTags.LEAVES)) leaves++;
                }
        CoreTests.eq(h, 0, wood, "logs left of the tree on cut land");
        CoreTests.eq(h, 0, leaves, "leaves left of it");
        h.assertTrue(s.height(e + 3, s.cz) < top, "its column was cut: " + s.height(e + 3, s.cz));
        h.assertTrue(s.get(e + 3, top + 1, s.cz + 8).is(Blocks.OAK_LOG) && s.get(e + 3, top, s.cz + 8).is(Blocks.GRASS_BLOCK), "the tree beside the chest stays on its ground");
        h.assertTrue(s.get(e + 3, top + 1, s.cz - 8).is(Blocks.OAK_LOG) && s.get(e + 3, top, s.cz - 8).is(Blocks.GRASS_BLOCK), "the tall tree stays on its ground");
        CoreTests.eq(h, Blocks.DIRT, s.get(e + 3, cap + 3, s.cz - 14).getBlock(), "the pillar over the scanned height stays");
        CoreTests.eq(h, Blocks.DIRT, s.get(e + 3, top + 1, s.cz - 14).getBlock(), "all of it");
        s.restore();
        h.succeed();
    }

    /** An oak: a trunk {@code height} high from y, leaves round its top two blocks (distances as vanilla counts them). */
    private static void tree(Scene s, int x, int z, int y, int height) {
        tree(s.level, x, z, y, height, Blocks.OAK_LOG.defaultBlockState(), false, -2, 2);
    }

    /**
     * A tree of {@code log}s {@code height} high from y, leaves round its top two blocks from dx {@code west} to {@code east}
     * (distances as vanilla counts them; {@code persistent}: placed by a player).
     */
    static void tree(ServerLevel level, int x, int z, int y, int height, BlockState log, boolean persistent, int west, int east) {
        for (int k = 0; k < height; k++) level.setBlock(new BlockPos(x, y + k, z), log, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        int ty = y + height - 1;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = west; dx <= east; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx == 0 && dz == 0 && dy <= 0) continue;
                    int dist = Math.max(1, Math.abs(dx) + Math.abs(dz) + Math.max(0, dy));
                    if (dist > 3) continue;
                    level.setBlock(new BlockPos(x + dx, ty + dy, z + dz), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, dist)
                            .setValue(LeavesBlock.PERSISTENT, persistent), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
    }

    /**
     * What counts as a tree on land the skirt cuts, in a live world: a palisade of logs without leaves, a "tree" of stripped
     * logs or bark blocks, and a tree with a player's (persistent) leaves beside it are builds: they stay, with their
     * columns. A natural tree goes whole, and so does a bush whose leaves lie on a cut column next to its log's (no
     * one-column bump of leaves is left).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void skirtKeepsLogBuildsButTakesNaturalTrees(GameTestHelper h) {
        Scene s = new Scene(h.getLevel(), LOGS_X, Z);
        s.land(5, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        int top = s.floor + 5, cx = s.cx, cz = s.cz;
        // a palisade east of the core: five logs in a row, three high, no leaves
        for (int dz = -2; dz <= 2; dz++) for (int y = 1; y <= 3; y++) s.set(cx + 8, top + y, cz + dz, Blocks.SPRUCE_LOG.defaultBlockState());
        // stripped logs and bark blocks with leaves on them: builds
        tree(s.level, cx + 6, cz + 7, top + 1, 4, Blocks.STRIPPED_OAK_LOG.defaultBlockState(), false, -2, 2);
        tree(s.level, cx + 6, cz - 7, top + 1, 4, Blocks.OAK_WOOD.defaultBlockState(), false, -2, 2);
        // a natural trunk with a player's hedge (persistent leaves) against it
        tree(s.level, cx - 7, cz + 6, top + 1, 4, Blocks.OAK_LOG.defaultBlockState(), false, -2, 2);
        s.set(cx - 8, top + 1, cz + 6, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        // a natural tree, and a bush: one log, its leaves on the ground round it
        tree(s.level, cx - 7, cz - 6, top + 1, 5, Blocks.OAK_LOG.defaultBlockState(), false, -2, 2);
        s.set(cx, top + 1, cz + 9, Blocks.JUNGLE_LOG.defaultBlockState());
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            s.set(cx + d[0], top + 1, cz + 9 + d[1], Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
        }
        s.set(cx, top + 2, cz + 9, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
        s.place();
        for (int dz = -2; dz <= 2; dz++) {
            for (int y = 1; y <= 3; y++) CoreTests.eq(h, Blocks.SPRUCE_LOG, s.get(cx + 8, top + y, cz + dz).getBlock(), "the palisade at " + dz + " " + y);
            CoreTests.eq(h, Blocks.GRASS_BLOCK, s.get(cx + 8, top, cz + dz).getBlock(), "the palisade's ground at " + dz);
        }
        CoreTests.eq(h, Blocks.STRIPPED_OAK_LOG, s.get(cx + 6, top + 1, cz + 7).getBlock(), "the stripped trunk stays");
        CoreTests.eq(h, Blocks.OAK_WOOD, s.get(cx + 6, top + 1, cz - 7).getBlock(), "the bark trunk stays");
        CoreTests.eq(h, Blocks.OAK_LOG, s.get(cx - 7, top + 1, cz + 6).getBlock(), "the trunk by the hedge stays");
        CoreTests.eq(h, Blocks.OAK_LEAVES, s.get(cx - 8, top + 1, cz + 6).getBlock(), "the hedge stays");
        int natural = 0;
        for (int x = cx - 10; x <= cx - 4; x++)
            for (int z = cz - 9; z <= cz - 3; z++)
                for (int y = s.floor; y <= top + 9; y++) if (s.get(x, y, z).is(net.minecraft.tags.BlockTags.LOGS) || s.get(x, y, z).is(net.minecraft.tags.BlockTags.LEAVES)) natural++;
        CoreTests.eq(h, 0, natural, "logs and leaves left of the natural tree");
        h.assertTrue(s.height(cx - 7, cz - 6) < top, "the natural tree's column was cut: " + s.height(cx - 7, cz - 6));
        int bush = 0;
        for (int x = cx - 1; x <= cx + 1; x++)
            for (int z = cz + 8; z <= cz + 10; z++)
                for (int y = s.floor; y <= top + 3; y++) if (s.get(x, y, z).is(net.minecraft.tags.BlockTags.LOGS) || s.get(x, y, z).is(net.minecraft.tags.BlockTags.LEAVES)) bush++;
        CoreTests.eq(h, 0, bush, "logs and leaves left of the bush");
        h.assertTrue(s.height(cx + 1, cz + 9) < top, "the column under the bush's leaves was cut: " + s.height(cx + 1, cz + 9));
        s.restore();
        h.succeed();
    }

    /**
     * A tree the skirt would take, in a live world, is left alone when any of it reaches a chunk that is not loaded (it
     * would load or generate that chunk on the server thread) or lies beyond the skirt's box plus the player-build scan's
     * reach; the same tree in the middle of a loaded chunk goes.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void skirtLeavesTreesAtUnloadedChunksAlone(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos chunk = new ChunkPos(EDGE_X >> 4, Z >> 4);
        level.getChunk(chunk.x, chunk.z);
        int ground = RuinChecks.ground(level, chunk.getMinBlockX(), Z) + 1, z = chunk.getMinBlockZ() + 8;
        BlockPos east = new BlockPos(chunk.getMaxBlockX(), ground, z), middle = new BlockPos(chunk.getMinBlockX() + 7, ground, z);
        BlockPos beyond = east.east();
        h.assertFalse(level.hasChunkAt(beyond), "the chunk to the east is not loaded (else this test shows nothing)");
        BoundingBox whole = new BoundingBox(chunk.getMinBlockX() - 30, ground - 4, z - 30, chunk.getMaxBlockX() + 30, ground + 30, z + 30);
        int cap = ground + 30;
        // At the chunk's east edge, its crown only toward the west: the search for its logs reads the next chunk.
        tree(level, east.getX(), z, ground, 5, Blocks.OAK_LOG.defaultBlockState(), false, -2, 0);
        h.assertFalse(RuinSkirtPiece.removeTree(level, east, cap, whole), "the tree by the unloaded chunk is not taken");
        CoreTests.eq(h, Blocks.OAK_LOG, level.getBlockState(east).getBlock(), "its trunk stays");
        h.assertFalse(level.hasChunkAt(beyond), "the chunk to the east was not loaded");
        // In the middle, but the skirt's box ends 9 blocks west of it: beyond the scan's reach.
        tree(level, middle.getX(), z, ground, 5, Blocks.OAK_LOG.defaultBlockState(), false, -2, 2);
        BoundingBox short_ = new BoundingBox(middle.getX() - 60, ground - 4, z - 30, middle.getX() - 9 - RuinSkirtPiece.TREE_BEYOND, ground + 30, z + 30);
        h.assertFalse(RuinSkirtPiece.removeTree(level, middle, cap, short_), "a tree beyond the skirt's box and the scan's reach is not taken");
        CoreTests.eq(h, Blocks.OAK_LOG, level.getBlockState(middle).getBlock(), "that trunk stays");
        h.assertTrue(RuinSkirtPiece.removeTree(level, middle, cap, whole), "the same tree inside the box goes");
        int left = 0;
        for (BlockPos q : BlockPos.betweenClosed(middle.getX() - 2, ground, z - 2, middle.getX() + 2, ground + 6, z + 2)) if (!level.getBlockState(q).isAir()) left++;
        CoreTests.eq(h, 0, left, "blocks left of it");
        for (BlockPos q : BlockPos.betweenClosed(east.getX() - 2, ground, z - 2, east.getX(), ground + 6, z + 2)) level.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
        h.succeed();
    }

    /**
     * A core whose template arches over land outside its bottom layer: the arch columns are protected (the old cut deleted
     * the arch where the land under it stood over the floor), even where the arch is of natural stone.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void skirtKeepsTheCoresArches(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int cx = ARCH_X, cz = Z, floor = RuinChecks.ground(level, cx, cz) + 30;
        // A small core template: a disc of radius 5 on its bottom layer and an arch at y 4 from x -8 to 8 (beyond the disc).
        List<StructureBlockInfo> blocks = new ArrayList<>();
        for (int x = -R; x <= R; x++)
            for (int z = -R; z <= R; z++) if (x * x + z * z <= R * R) blocks.add(new StructureBlockInfo(new BlockPos(x + 8, 0, z + 8), Blocks.STONE_BRICKS.defaultBlockState(), null));
        for (int x = -8; x <= 8; x++) blocks.add(new StructureBlockInfo(new BlockPos(x + 8, 4, 8), x % 2 == 0 ? Blocks.STONE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState(), null));
        BlockPos at = new BlockPos(cx - 8, floor, cz - 8);
        var fp = RuinSkirtPiece.footprint(blocks, Rotation.NONE, at, new BoundingBox(at.getX(), floor, at.getZ(), at.getX() + 16, floor + 4, at.getZ() + 16), MARGIN, true, 0);
        h.assertTrue(fp != null && fp.builtAbove(cx + 7, cz) && !fp.filled(cx + 7, cz), "the arch's outer columns are built above, not on the bottom layer");
        Scene s = new Scene(level, cx, cz, fp);
        s.land(3, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        for (StructureBlockInfo b : blocks) s.set(b.pos().getX() + at.getX(), b.pos().getY() + floor, b.pos().getZ() + at.getZ(), b.state());
        s.place();
        int lost = 0;
        for (int x = -8; x <= 8; x++) if (s.get(cx + x, floor + 4, cz).isAir()) lost++;
        CoreTests.eq(h, 0, lost, "arch blocks lost");
        CoreTests.eq(h, Blocks.GRASS_BLOCK, s.get(cx + 7, floor + 3, cz).getBlock(), "the land under the arch is left as it was");
        h.assertTrue(s.height(cx + 7, cz + 3) < floor + 4, "the land beside the arch is blended: " + s.height(cx + 7, cz + 3));
        s.restore();
        h.succeed();
    }

    /**
     * A core whose floor is not its bottom layer ({@code ground_level} 2: two layers of foundation under the floor) has its
     * footprint on the floor layer, at that layer's height: the skirt levels the land to the floor, not to the
     * foundation two blocks under it. The ruin hands its ground level to the skirt (the frost core read with level 2).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void skirtPadLiesOnTheGroundLevelLayer(GameTestHelper h) {
        List<StructureBlockInfo> blocks = new ArrayList<>();
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                int d2 = x * x + z * z;
                if (d2 <= 9) for (int y = 0; y <= 1; y++) blocks.add(new StructureBlockInfo(new BlockPos(x + 5, y, z + 5), Blocks.COBBLESTONE.defaultBlockState(), null));
                if (d2 <= 25) blocks.add(new StructureBlockInfo(new BlockPos(x + 5, 2, z + 5), Blocks.STONE_BRICKS.defaultBlockState(), null));
            }
        }
        blocks.add(new StructureBlockInfo(new BlockPos(5, 3, 5), Blocks.STONE_BRICK_WALL.defaultBlockState(), null));
        BlockPos at = new BlockPos(100, 70, 200);
        BoundingBox box = new BoundingBox(100, 70, 200, 110, 73, 210);
        var floor = RuinSkirtPiece.footprint(blocks, Rotation.NONE, at, box, MARGIN, true, 2);
        h.assertTrue(floor != null, "a footprint");
        CoreTests.eq(h, 72, floor.floorY(), "the floor: the ground level layer's height");
        h.assertTrue(floor.filled(110, 205) && !floor.filled(110, 206), "the floor layer's disc (radius 5)");
        h.assertTrue(floor.builtAbove(105, 205), "the wall over the floor is built above it");
        var bottom = RuinSkirtPiece.footprint(blocks, Rotation.NONE, at, box, MARGIN, true, 0);
        CoreTests.eq(h, 70, bottom.floorY(), "read from the bottom layer instead");
        h.assertFalse(bottom.filled(109, 205), "the bottom layer's smaller disc");
        // The ruin passes its ground level: the frost core read as if its floor were its third layer.
        ServerLevel level = h.getLevel();
        StructureStart start = RuinChecks.start(level, RuinTests.FROST, LAYER_X, Z);
        List<net.minecraft.world.level.levelgen.structure.StructurePiece> pieces = new ArrayList<>(start.getPieces());
        pieces.removeIf(p -> p instanceof RuinSkirtPiece);
        var gen = level.getChunkSource().getGenerator();
        var ctx = new Structure.GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(),
                level.getStructureManager(), level.getSeed(), start.getChunkPos(), level, b -> true);
        RuinStructure frost = RuinTests.FROST.ruin(level);
        var skirt = RuinStructure.skirt(ctx, pieces, frost.skirt().orElseThrow(), 2);
        CoreTests.eq(h, RuinStructure.core(start).getBoundingBox().minY() + 2, skirt.footprints().get(0).floorY(), "the core's pad at ground level 2");
        CoreTests.eq(h, RuinStructure.core(start).getBoundingBox().minY(), RuinStructure.skirtOf(start).footprints().get(0).floorY(), "and at its own (0)");
        h.succeed();
    }

    /**
     * Land the skirt cuts, over a shallow cave (2 blocks of ground over it): the cut goes down to the blend as beside it,
     * no bank of a column or two left over the cave (it stopped above the cave before, leaving the land up to 3 blocks
     * high on a one-block lid: frost_1's vault hall), and the cave stays covered: two blocks of filler under the new top.
     * A chest under the land still stops the cut above it.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void skirtCutsOverCavesAndKeepsThemCovered(GameTestHelper h) {
        Scene s = new Scene(h.getLevel(), CAVE_X, Z);
        s.land(5, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        int surface = s.floor + 6, e = s.cx + R;
        for (int x = e + 2; x <= e + 6; x++)
            for (int z = s.cz - 2; z <= s.cz + 2; z++) for (int y = s.floor + 1; y <= s.floor + 3; y++) s.set(x, y, z, Blocks.CAVE_AIR.defaultBlockState());
        s.set(e + 4, s.floor + 3, s.cz + 6, Blocks.CHEST.defaultBlockState());
        s.place();
        List<String> wrong = new ArrayList<>();
        int checked = 0, caveLeft = 0;
        for (int x = e + 2; x <= e + 6; x++) {
            for (int z = s.cz - 2; z <= s.cz + 2; z++) {
                int want = (int) Math.floor(s.skirt.target(x, z, surface) + 0.5), got = s.height(x, z);
                checked++;
                if (got != want && wrong.size() < 6) wrong.add(x + " " + z + ": " + got + " (blend " + want + ")");
                for (int y = got - 3; y < got; y++) {
                    if (s.get(x, y, z).isAir() && wrong.size() < 6) wrong.add(x + " " + z + ": air under the new top at " + y);
                }
                for (int y = s.floor + 1; y < got - 3; y++) if (s.get(x, y, z).isAir()) caveLeft++;
            }
        }
        CoreTests.eq(h, List.of(), wrong, "cave columns off the blend, or not covered by three blocks (of " + checked + ")");
        h.assertTrue(caveLeft > 0, "the cave is still there under its new lid");
        CoreTests.eq(h, Blocks.CHEST, s.get(e + 4, s.floor + 3, s.cz + 6).getBlock(), "the chest stays");
        h.assertTrue(!s.get(e + 4, s.floor + 4, s.cz + 6).isAir(), "and stays covered");
        s.restore();
        h.succeed();
    }

    /**
     * A ravine 20 deep running out from the core: it is filled near the core, and the fill slopes down along it at a
     * block per block at most (it used to stand up to 16 blocks high, a plug with a cliff at the margin's end).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void skirtFillSlopesDownARavine(GameTestHelper h) {
        Scene s = new Scene(h.getLevel(), RAVINE_X, Z);
        s.land(0, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        int e = s.cx + R, bed = s.floor - 20;
        for (int x = e + 1; x <= e + 24; x++) {
            for (int z = s.cz - 1; z <= s.cz + 1; z++) {
                for (int y = bed + 1; y <= s.floor; y++) s.set(x, y, z, Blocks.AIR.defaultBlockState());
                s.set(x, bed, z, Blocks.STONE.defaultBlockState());
            }
        }
        s.place();
        List<Integer> profile = new ArrayList<>();
        for (int x = e + 1; x <= e + 24; x++) profile.add(s.height(x, s.cz));
        h.assertTrue(profile.get(0) >= bed + 1 + 10, "filled most of the way right at the core: " + profile);
        for (int i = 0; i + 1 < profile.size(); i++) {
            h.assertTrue(profile.get(i) - profile.get(i + 1) <= 1 && profile.get(i + 1) <= profile.get(i), "the fill slopes down along the ravine " + profile);
        }
        CoreTests.eq(h, bed + 1, profile.get(profile.size() - 1), "past the margin the ravine is as it was");
        s.restore();
        h.succeed();
    }

    // ------------------------------------------------------------------ dimensions with a ceiling

    /**
     * In the Nether (a ceiling: the surface heightmap is its roof) the skirt changes nothing and terrain steps leave a path
     * as it is; and the frost shrine, with its skirt and terrain matching paths, is what the server-start check reports.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void skirtAndStepsDoNothingUnderACeiling(GameTestHelper h) {
        ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
        h.assertTrue(nether != null && nether.dimensionType().hasCeiling(), "the Nether has a ceiling");
        int cx = NETHER_X, cz = Z;
        var core = disc(cx, cz, R, 70, MARGIN, true);
        RuinSkirtPiece skirt = new RuinSkirtPiece(List.of(core), MAX, MAX);
        ChunkPos cp = new ChunkPos((cx + R + 4) >> 4, cz >> 4);
        nether.getChunk(cp.x, cp.z);
        int[] before = RuinChecks.read(nether, new BoundingBox(cp.getMinBlockX(), 20, cp.getMinBlockZ(), cp.getMaxBlockX(), 127, cp.getMaxBlockZ()));
        BoundingBox chunkBox = new BoundingBox(cp.getMinBlockX(), nether.getMinBuildHeight(), cp.getMinBlockZ(), cp.getMaxBlockX(), nether.getMaxBuildHeight() - 1, cp.getMaxBlockZ());
        skirt.postProcess(nether, nether.structureManager(), nether.getChunkSource().getGenerator(), RandomSource.create(0), chunkBox, cp, BlockPos.ZERO);
        int[] after = RuinChecks.read(nether, new BoundingBox(cp.getMinBlockX(), 20, cp.getMinBlockZ(), cp.getMaxBlockX(), 127, cp.getMaxBlockZ()));
        h.assertTrue(java.util.Arrays.equals(before, after), "the skirt changed blocks in the Nether");
        var steps = new StepsProcessor(Map.of(Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS), 0);
        BlockPos p = new BlockPos(cp.getMinBlockX(), 40, cp.getMinBlockZ());
        var one = new StructureBlockInfo(p, Blocks.STONE_BRICKS.defaultBlockState(), null);
        var two = new StructureBlockInfo(p.east(), Blocks.STONE_BRICKS.defaultBlockState(), null);
        List<StructureBlockInfo> processed = List.of(one, two);
        var out = steps.finalizeProcessing(nether, p, p, processed, processed, new StructurePlaceSettings()
                .addProcessor(new net.minecraft.world.level.levelgen.structure.templatesystem.GravityProcessor(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, -1)));
        CoreTests.eq(h, processed, out, "the path under a ceiling as it was");
        RuinStructure frost = (RuinStructure) RuinPlacer.structure(h.getLevel(), "frost_shrine").orElseThrow().value();
        List<String> problems = frost.ceilingProblems(h.getLevel().registryAccess(), h.getLevel().getStructureManager());
        h.assertTrue(problems.contains("a skirt") && problems.stream().anyMatch(pr -> pr.startsWith("terrain matching")),
                "the frost shrine needs an open sky: " + problems);
        h.succeed();
    }

    /**
     * The skirt cuts and copies only skirt ground: in the Fallen Stars (starstone) or on abyssal stone it would do nothing,
     * so a ruin with a skirt that can generate there is reported at server start (as one under a ceiling is); sand and
     * gravel of other mods count as skirt ground (#c:sands, #c:gravels). This server's ruins have no such problem.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void skirtsAreReportedWhereTheGroundIsNotSkirtGround(GameTestHelper h) {
        RuinStructure frost = (RuinStructure) RuinPlacer.structure(h.getLevel(), "frost_shrine").orElseThrow().value();
        var starstone = com.celestialascent.stars.Stars.STARSTONE.get().defaultBlockState();
        h.assertFalse(starstone.is(com.celestialascent.ruins.Ruins.SKIRT_GROUND), "starstone is no skirt ground");
        h.assertTrue(frost.groundProblems(starstone).size() == 1 && frost.groundProblems(starstone).get(0).contains("starstone"),
                "a skirt on starstone is reported: " + frost.groundProblems(starstone));
        CoreTests.eq(h, List.of(), frost.groundProblems(Blocks.STONE.defaultBlockState()), "a skirt on stone is fine");
        CoreTests.eq(h, List.of(), frost.groundProblems(Blocks.END_STONE.defaultBlockState()), "and on end stone (End islands)");
        for (var b : new net.minecraft.world.level.block.Block[]{Blocks.SAND, Blocks.RED_SAND, Blocks.GRAVEL}) {
            h.assertTrue(b.defaultBlockState().is(com.celestialascent.ruins.Ruins.SKIRT_GROUND), b + " is skirt ground");
        }
        CoreTests.eq(h, List.of(), com.celestialascent.ruins.Ruins.startProblems(h.getLevel().getServer()), "this server's ruins at start");
        h.succeed();
    }
}
