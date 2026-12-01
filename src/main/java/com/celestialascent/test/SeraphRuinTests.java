package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.ruins.site.SeraphSite;
import com.celestialascent.stars.AstralSeraph;
import com.celestialascent.stars.Stars;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Seraph sanctum's own GameTests (Ruins 2.0, R-2c): one short test per shared check ({@link RuinChecks}), the seraph's
 * crystal pillars on the real core, and its arena kept (the sanctum's six pillars stand, the floor where the seraph's own
 * pillars rise is open). Its band: X 62000 to 63500, Z 12000. The sanctum floats at its fixed_y (232) here too.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SeraphRuinTests {
    private SeraphRuinTests() {}

    static final String BATCH = "ruins_seraph", ARENA_BATCH = "ruins_seraph_arena";
    static final int GEN_X = 62000, VAULT_X = 62500, DET_X = 63000, ARENA_X = 63500, Z = 12000;

    static final RuinChecks.Case SERAPH = RuinChecks.Case.of(SeraphSite.SITE, "ruins/seraph/vault_hall", "seraph_sanctum/sigil");

    /** The sanctum generates in full: core, three broken bridges out to debris islands (one the arrival), the vault hall. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void seraphSanctumGeneratesWithClearRingAndReachableAltar(GameTestHelper h) {
        RuinChecks.generates(h, SERAPH, GEN_X, Z, names -> {
            h.assertTrue(names.stream().filter(n -> n.contains("bridge_")).count() >= 3, "three bridges leave the island: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("/isle_")).count() >= 3, "three debris islands: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("isle_arrival")), "the approach ends at the arrival landing: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("isle_shrine")), "the chapel's island: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("/stair_")), "the stair down to the plain: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("vault_hall_")), "the vault hall stands on the island: " + names);
        });
        h.succeed();
    }

    /**
     * Only the three sanctums are sky islands ({@code sky_island}, R-2c): every other ruin keeps the base's audit of its
     * core's bottom layer and its place at the test world's ground (the magma shrine and the Abyss citadel have a fixed_y
     * and layers under their floor too).
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void onlyTheSanctumsAreSkyIslands(GameTestHelper h) {
        var registry = h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
        java.util.Set<String> sky = new java.util.TreeSet<>();
        int ruins = 0;
        for (var e : registry.entrySet()) {
            if (!(e.getValue() instanceof com.celestialascent.ruins.RuinStructure r)) continue;
            ruins++;
            if (r.skyIsland()) sky.add(e.getKey().location().getPath());
        }
        h.assertTrue(ruins >= 4, "the ruins are registered: " + ruins);
        CoreTests.eq(h, java.util.Set.of("herald_sanctum", "leviathan_sanctum", "seraph_sanctum"), sky, "the sky islands");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void seraphVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, SERAPH, VAULT_X, Z);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void seraphSanctumIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, SERAPH, DET_X, Z);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void seraphAltarLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, SERAPH, GEN_X + 160, Z + 160);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void seraphStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, SERAPH, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The seraph's arena on the ruin (spec 5, "the sanctum pillars"): its six quartz pillars stand with their crystals, and the
     * floor where its own crystal pillars rise (radius 6.5 to 9.5 round the ground under it) is whole and open; in every core
     * variant and turn (3 x 4 starts, the core alone).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void seraphPillarsStandAndTheirRingIsOpen(GameTestHelper h) {
        var seeds = SanctumChecks.everyCoreAndTurn(h.getLevel(), SERAPH, GEN_X + 500, Z);
        CoreTests.eq(h, 12, seeds.size(), "starts covering every core variant in every turn");
        for (long seed : seeds) SanctumChecks.placedStart(h, SERAPH, SanctumChecks.coreOnly(h.getLevel(), SERAPH, GEN_X + 500, Z, seed), (start, altar) -> {
            var level = h.getLevel();
            CoreTests.eq(h, 6, SanctumChecks.pillars(level, altar, 2, Blocks.QUARTZ_PILLAR, 3), "the sanctum's quartz pillars with their crystals");
            int floor = altar.getY() - 2, cells = 0, open = 0;
            for (int dx = -10; dx <= 10; dx++) {
                for (int dz = -10; dz <= 10; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d < 6.5 || d > 9.5) continue;
                    BlockPos p = new BlockPos(altar.getX() + dx, floor, altar.getZ() + dz);
                    cells++;
                    boolean free = level.getBlockState(p).isFaceSturdy(level, p, Direction.UP);
                    for (int y = 1; y <= AstralSeraph.PILLAR_HEIGHT && free; y++) free = level.getBlockState(p.above(y)).isAir();
                    if (free) open++;
                }
            }
            h.assertTrue(open >= cells * 0.9, "the ring where the seraph's pillars rise is open: " + open + " of " + cells + " (seed " + seed + ")");
        });
        h.succeed();
    }

    /**
     * The stair from the arrival landing down to the plain (R-2c): walked stone by stone by a survival player's rules
     * ({@link SanctumChecks#stairWalk}) in four starts (four turns of the complex).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void seraphStairReachesThePlain(GameTestHelper h) {
        var seeds = SanctumChecks.everyCoreAndTurn(h.getLevel(), SERAPH, GEN_X + 800, Z);
        for (long seed : seeds.subList(0, Math.min(4, seeds.size()))) SanctumChecks.stairWalk(h, SERAPH, GEN_X + 800, Z, seed);
        h.succeed();
    }

    /** The vault stays in its island's rock (R-2c), in three starts. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void seraphVaultStaysInTheRock(GameTestHelper h) {
        for (long seed : new long[]{h.getLevel().getSeed(), 3, 11}) SanctumChecks.vaultInRock(h, SERAPH, GEN_X + 1100, Z, seed);
        h.succeed();
    }


    /**
     * The Astral Seraph on the real sanctum: its stage change raises its three crystal pillars on the ruin's floor (arena
     * edits, none refused), and once it is gone the arena is as before, block for block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void seraphArenaRestoresOnTheRuin(GameTestHelper h) {
        RuinChecks.arenaRoundTrip(h, SERAPH, ARENA_X, Z, (level, altar) -> SanctumChecks.boss(level, Stars.SERAPH.get(), altar, 2, 4),
                SanctumChecks.stageChange(0.6f), CelestialBoss.TRANSITION_TICKS + 30, AstralSeraph.PILLARS * AstralSeraph.PILLAR_HEIGHT);
    }
}
