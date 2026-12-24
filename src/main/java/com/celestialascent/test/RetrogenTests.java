package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.retrogen.Retrogen;
import com.celestialascent.retrogen.RetrogenData;
import com.celestialascent.retrogen.SiteCheck;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.RuinStructure;
import com.celestialascent.ruins.SiteRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;

/**
 * Retrogen (building ruins into existing land): a frozen lake is water, a ruin in water measures the sea bed, and a cell's
 * relocation goes on where it stopped (its own spot is not worked out again), per level, forgotten when the server stops.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RetrogenTests {
    private RetrogenTests() {}

    static final int X = 31000, Z = 31000;

    /** A frozen lake reads as water (it read as land, so a dry ruin could be built on its ice); through water, the sea bed. */
    @GameTest(template = CoreTests.FLOOR, batch = "retrogen")
    public static void groundSeesFrozenLakesAndTheSeaBed(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int base = RuinChecks.ground(level, X, Z) + 20;
        BoundingBox area = new BoundingBox(X - 1, base - 22, Z - 1, X + 3, base + 8, Z + 1);
        RuinChecks.restore(level, area);
        BlockState water = Blocks.WATER.defaultBlockState();
        // a lake 5 deep, a frozen lake (3 of water under ice), packed ice on stone
        for (int k = 0; k < 3; k++) set(level, X + k, base, Z, Blocks.STONE.defaultBlockState());
        for (int y = base + 1; y <= base + 5; y++) set(level, X, y, Z, water);
        for (int y = base + 1; y <= base + 3; y++) set(level, X + 1, y, Z, water);
        set(level, X + 1, base + 4, Z, Blocks.ICE.defaultBlockState());
        set(level, X + 2, base + 1, Z, Blocks.PACKED_ICE.defaultBlockState());
        boolean[] w = {false};
        CoreTests.eq(h, base + 6, SiteCheck.groundY(level, X, Z, w), "a lake: its top");
        h.assertTrue(w[0], "a lake is water");
        w[0] = false;
        CoreTests.eq(h, base + 1, SiteCheck.groundY(level, X, Z, w, true), "through the water: its bed");
        h.assertTrue(w[0], "still water");
        w[0] = false;
        CoreTests.eq(h, base + 5, SiteCheck.groundY(level, X + 1, Z, w), "a frozen lake: its ice's top");
        h.assertTrue(w[0], "a frozen lake is water");
        w[0] = false;
        CoreTests.eq(h, base + 1, SiteCheck.groundY(level, X + 1, Z, w, true), "through a frozen lake: its bed");
        w[0] = false;
        CoreTests.eq(h, base + 2, SiteCheck.groundY(level, X + 2, Z, w), "packed ice on stone");
        h.assertFalse(w[0], "packed ice on stone is land");
        RuinChecks.restore(level, area);
        h.succeed();
    }

    private static void set(ServerLevel level, int x, int y, int z, BlockState s) {
        level.setBlock(new BlockPos(x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /**
     * A ruin in water (shore or submerged) has its floor layer at its ground level for the height correction, like a dry
     * one (it had none, so the correction lifted a water core to the surface); a ruin at a fixed height has none.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "retrogen")
    public static void waterRuinsKeepTheirFloorOffset(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var frostHolder = RuinPlacer.structure(level, "frost_shrine").orElseThrow();
        RuinStructure frost = (RuinStructure) frostHolder.value();
        var settings = new Structure.StructureSettings(frost.biomes(), frost.spawnOverrides(), frost.step(), frost.terrainAdaptation());
        var pool = RuinPlacer.pool(level, "ruins/frost/core").orElseThrow();
        SiteRules d = frost.site();
        java.util.function.BiFunction<SiteRules.Water, Optional<Integer>, Holder<Structure>> ruin = (water, fixed) -> Holder.direct(new RuinStructure(settings,
                pool, 10, 88, 2, new SiteRules(d.searchRadius(), d.searchStep(), d.coreRadius(), d.sampleStep(), d.maxSpread(), d.outerRadius(),
                d.maxOuterRise(), d.maxOuterDrop(), water, SiteRules.Level.GROUND, d.biomeShare(), d.minY(), d.maxY(), fixed), Optional.empty()));
        CoreTests.eq(h, Optional.of(0), SiteCheck.floorOffset(frostHolder), "the frost shrine (dry)");
        CoreTests.eq(h, Optional.of(2), SiteCheck.floorOffset(ruin.apply(SiteRules.Water.SUBMERGED, Optional.empty())), "a submerged ruin");
        CoreTests.eq(h, Optional.of(2), SiteCheck.floorOffset(ruin.apply(SiteRules.Water.SHORE, Optional.empty())), "a shore ruin");
        CoreTests.eq(h, Optional.empty(), SiteCheck.floorOffset(ruin.apply(SiteRules.Water.ANY, Optional.of(31))), "a ruin at a fixed height");
        h.succeed();
    }

    /**
     * The whole retrogen check on a ruin in water, end to end: a lake 6 deep over the core's spot, a submerged ruin (level
     * ground: its floor on the lake bed) and one on the water's top (level surface), each built where its site rule puts
     * it; the check passes both without moving them (it lifted a water core to the surface before R-1c).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = "retrogen")
    public static void waterRuinsPassTheRetrogenCheckWhereTheyStand(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int x = X + 1500, z = Z, bed = RuinChecks.ground(level, x, z);
        var frostHolder = RuinPlacer.structure(level, "frost_shrine").orElseThrow();
        RuinStructure frost = (RuinStructure) frostHolder.value();
        // Its own biome (the test world's), so the biome check passes; no skirt (water ruins blend nothing in retrogen).
        var settings = new Structure.StructureSettings(net.minecraft.core.HolderSet.direct(level.getBiome(new BlockPos(x, bed, z))), frost.spawnOverrides(),
                frost.step(), frost.terrainAdaptation());
        var pool = RuinPlacer.pool(level, "ruins/frost/core").orElseThrow();
        SiteRules d = frost.site();
        java.util.function.Function<SiteRules.Level, Holder<Structure>> ruin = lvl -> Holder.direct(new RuinStructure(settings, pool, 10, 88, 0,
                new SiteRules(d.searchRadius(), d.searchStep(), d.coreRadius(), d.sampleStep(), d.maxSpread(), d.outerRadius(), d.maxOuterRise(),
                        d.maxOuterDrop(), SiteRules.Water.SUBMERGED, lvl, 0, d.minY() - 200, d.maxY(), Optional.empty()), Optional.empty()));
        BoundingBox lake = new BoundingBox(x - 50, bed + 1, z - 50, x + 50, bed + 6, z + 50);
        RuinChecks.restore(level, lake.inflatedBy(1));
        for (BlockPos p : BlockPos.betweenClosed(lake.minX(), lake.minY(), lake.minZ(), lake.maxX(), lake.maxY(), lake.maxZ())) {
            level.setBlock(p, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        try {
            var ground = ruin.apply(SiteRules.Level.GROUND);
            var onBed = ((RuinStructure) ground.value()).startAt(level, ground, x, z, bed);
            for (var cp : RuinPlacer.chunks(onBed.getBoundingBox())) level.getChunk(cp.x, cp.z); // the land exists (no part generated)
            SiteCheck.Site a = SiteCheck.evaluate(level, ground, onBed, true);
            CoreTests.eq(h, SiteCheck.Result.OK, a.result(), "the submerged ruin on the lake bed: " + a.reason());
            CoreTests.eq(h, 0, a.dy(), "not moved (" + a.reason() + ")");
            var surface = ruin.apply(SiteRules.Level.SURFACE);
            var onTop = ((RuinStructure) surface.value()).startAt(level, surface, x, z, lake.maxY());
            for (var cp : RuinPlacer.chunks(onTop.getBoundingBox())) level.getChunk(cp.x, cp.z);
            SiteCheck.Site b = SiteCheck.evaluate(level, surface, onTop, true);
            CoreTests.eq(h, SiteCheck.Result.OK, b.result(), "the ruin on the water's top: " + b.reason());
            CoreTests.eq(h, 0, b.dy(), "not moved (" + b.reason() + ")");
        } finally {
            RuinChecks.restore(level, lake.inflatedBy(1));
        }
        h.succeed();
    }

    /**
     * A cell whose spot was refused goes on with its relocation where it stopped: the next steps try its candidates
     * without generating and checking its own spot again (the verdict kept: "test verdict" in the result, and the cell
     * ends blocked, not as whatever its own spot would say now). The relocation belongs to its level only and is
     * forgotten when the server stops.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = "retrogen")
    public static void relocationsGoOnWhereTheyStopped(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        String key = "celestialascent:frost_shrine|9000|9000";
        RetrogenData data = RetrogenData.get(level);
        data.cells().remove(key);
        List<ChunkPos> candidates = List.of(new ChunkPos((X + 600) >> 4, Z >> 4), new ChunkPos((X + 700) >> 4, Z >> 4), new ChunkPos((X + 800) >> 4, Z >> 4));
        for (ChunkPos c : candidates) level.getChunk(c.x, c.z);
        var frostId = RuinPlacer.structure(level, "frost_shrine").orElseThrow().unwrapKey().orElseThrow().location();
        Retrogen.relocations(level).put(key, new Retrogen.Relocation(frostId, new ChunkPos((X + 500) >> 4, Z >> 4), "test verdict", candidates, 0));
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        h.assertFalse(Retrogen.relocations(nether).containsKey(key), "a relocation belongs to its level");
        List<String> said = new java.util.ArrayList<>();
        h.succeedWhen(() -> {
            if (data.entry(key) == null || !data.entry(key).done()) said.add(Retrogen.process(level, key, true));
            h.assertTrue(data.entry(key) != null && data.entry(key).done(), "not decided yet: " + said);
            CoreTests.eq(h, RetrogenData.Status.BLOCKED, data.entry(key).status, "the cell's end " + said);
            h.assertTrue(said.stream().allMatch(s -> s.contains("test verdict")), "every step went on with the kept verdict: " + said);
            h.assertFalse(Retrogen.relocations(level).containsKey(key), "the relocation is over");
            Retrogen.relocations(level).put(key, new Retrogen.Relocation(frostId, candidates.get(0), "x", candidates, 0));
            Retrogen.clearRelocations(); // as when the server stops
            h.assertTrue(Retrogen.relocations(level).isEmpty(), "forgotten when the server stops");
            data.cells().remove(key);
            data.setDirty();
        });
    }
}
