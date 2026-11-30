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

    /** Where the spring test builds: in the magma band, a row north of the others (Z 12600). */
    static final int SPRING_X = 45000, SPRING_Z = 12600;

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
