package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.site.StormSite;
import com.celestialascent.titans.StormTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * The storm shrine's own GameTests (R-2a): one short test per shared check ({@link RuinChecks}), its own batches and spots
 * (the storm's band: X 42500 to 44500, Z 12000), the ring the Storm Titan's rods need on the real core, and its rods on it.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StormRuinTests {
    private StormRuinTests() {}

    static final String BATCH = "ruins_storm", ARENA_BATCH = "ruins_storm_arena";
    static final int GEN_X = 42500, VAULT_X = 43000, DET_X = 43500, ARENA_X = 44000, RODS_X = 44500, Z = 12000;

    static final RuinChecks.Case STORM = RuinChecks.Case.of(StormSite.SITE, "ruins/storm/vault_hall", "storm_shrine/sigil");

    /** The storm shrine generates in full: core, skirt, four paths, two outlying buildings, the conductor hall and the arrival gate. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void stormRuinGeneratesWithClearRingAndReachableAltar(GameTestHelper h) {
        RuinChecks.generates(h, STORM, GEN_X, Z, names -> {
            h.assertTrue(names.stream().filter(n -> n.contains("_path_") || n.contains("approach_a") || n.contains("approach_b")).count() >= 4,
                    "four paths leave the gates: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("conductor_hall_")), "the conductor hall stands at the end of a wing: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("rod_tower") || n.contains("weather_chapel")).count() == 2, "two outlying buildings: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("storm_gate")), "the approach ends in an arrival gate: " + names);
        });
        h.succeed();
    }

    /** The storm vault: chambers, chests rolling the storm vault table, the sigil tablet, wisps on watch that stay. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void stormVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, STORM, VAULT_X, Z);
    }

    /** The storm shrine comes out the same in any chunk order, on hilly land; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void stormRuinIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, STORM, DET_X, Z);
        h.succeed();
    }

    /** The storm core turns as predicted, and its altar lands on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void stormAltarLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, STORM, GEN_X + 160, Z + 160);
        h.succeed();
    }

    /** Over many seeds every storm shrine has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void stormStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, STORM, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The ring the Storm Titan's rods grow on (spec 5: "rods at radius 7") is open floor on every core variant: round the
     * altar at 7 blocks, every cell is a full floor block at the fight floor's height with two blocks of air over it (a rod
     * is two lightning rods stacked), no fluid.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 100, batch = BATCH)
    public static void stormRodRingIsOpenOnTheCore(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        List<String> bad = new ArrayList<>();
        for (long seed : new long[]{level.getSeed(), 1, 2, 3, 5, 8}) {
            StructureStart start = RuinChecks.start(level, STORM, RODS_X, Z, seed);
            var area = RuinChecks.area(start);
            RuinChecks.restore(level, area);
            RuinPlacer.place(level, start);
            BlockPos altar = RuinChecks.altar(level, start, STORM);
            h.assertTrue(altar != null, "the altar stands");
            int floor = STORM.main().floor(altar);
            for (int k = 0; k < 72; k++) {
                double a = Math.toRadians(k * 5);
                BlockPos p = new BlockPos(altar.getX() + (int) Math.round(Math.cos(a) * StormTitan.ROD_RING), floor,
                        altar.getZ() + (int) Math.round(Math.sin(a) * StormTitan.ROD_RING));
                BlockState ground = level.getBlockState(p);
                boolean ok = ground.isCollisionShapeFullBlock(level, p) && level.getFluidState(p).isEmpty()
                        && level.getBlockState(p.above()).isAir() && level.getBlockState(p.above(2)).isAir();
                if (!ok && bad.size() < 6) bad.add("seed " + seed + " " + p.toShortString() + " " + ground.getBlock() + " / " + level.getBlockState(p.above()).getBlock());
            }
            RuinChecks.restore(level, area);
        }
        CoreTests.eq(h, List.of(), bad, "cells of the rods' ring (7 from the altar) that are not open floor");
        h.succeed();
    }

    /**
     * The storm shrine keeps off villages (its own {@code avoid}: its set's one exclusion zone names the frost shrine): a
     * chunk 3 chunks from a village start whose biome takes a village (the flat test world is plains) gets no storm shrine,
     * the chunk of a village cell farthest from every village start round it is free.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void stormKeepsOffVillages(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var ruin = STORM.ruin(level);
        var set = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET)
                .get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("villages"));
        h.assertTrue(set != null && set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement,
                "vanilla's villages are a random spread set");
        var p = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) set.placement();
        long seed = level.getSeed();
        int sp = p.spacing(), gx = Math.floorDiv(RODS_X >> 4, sp), gz = Math.floorDiv(Z >> 4, sp);
        net.minecraft.world.level.ChunkPos village = p.getPotentialStructureChunk(seed, gx * sp, gz * sp);
        var biome = level.getBiome(new BlockPos(village.getMiddleBlockX(), RuinChecks.ground(level, village.getMiddleBlockX(), village.getMiddleBlockZ()),
                village.getMiddleBlockZ()));
        h.assertTrue(set.structures().stream().anyMatch(e -> e.structure().value().biomes().contains(biome)), "a village could stand in the test world: " + biome);
        h.assertTrue(ruin.avoids(context(level, new net.minecraft.world.level.ChunkPos(village.x + 3, village.z - 2))), "3 chunks from a village start: kept off");
        net.minecraft.world.level.ChunkPos far = null;
        int best = -1;
        for (int dx = 0; dx < sp; dx++) {
            for (int dz = 0; dz < sp; dz++) {
                int cx = gx * sp + dx, cz = gz * sp + dz, near = Integer.MAX_VALUE;
                for (int i = -1; i <= 1; i++) {
                    for (int j = -1; j <= 1; j++) {
                        var v = p.getPotentialStructureChunk(seed, (gx + i) * sp, (gz + j) * sp);
                        near = Math.min(near, Math.max(Math.abs(v.x - cx), Math.abs(v.z - cz)));
                    }
                }
                if (near > best) {
                    best = near;
                    far = new net.minecraft.world.level.ChunkPos(cx, cz);
                }
            }
        }
        h.assertTrue(best > 8, "a chunk of the cell more than 8 chunks from every village start: " + best);
        h.assertFalse(ruin.avoids(context(level, far)), best + " chunks from every village start: free");
        h.succeed();
    }

    private static net.minecraft.world.level.levelgen.structure.Structure.GenerationContext context(ServerLevel level, net.minecraft.world.level.ChunkPos chunk) {
        var gen = level.getChunkSource().getGenerator();
        return new net.minecraft.world.level.levelgen.structure.Structure.GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(), chunk, level, b -> true);
    }

    /**
     * The Storm Titan on the real storm core: its stage change drives its lightning rods into the ruin's floor (arena edits,
     * none refused), and once it is gone the arena is as before, block for block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void stormArenaRestoresOnTheRuin(GameTestHelper h) {
        int settle = 2 + com.celestialascent.boss.CelestialBoss.TRANSITION_TICKS + 30;
        RuinChecks.arenaRoundTrip(h, STORM, ARENA_X, Z, (level, altar) -> {
            level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            StormTitan titan = Titans.STORM_TITAN.get().create(level);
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
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f)); // stage 2: the rods rise
            helper.runAfterDelay(settle - 4, () -> {
                int rods = boss.arena().positions(StormTitan.RODS).size();
                helper.assertTrue(rods >= 2 * 5, "the rods grew on the ruin's floor: " + rods / 2 + " of " + StormTitan.ROD_COUNT);
            });
        }, settle, 10);
    }
}
