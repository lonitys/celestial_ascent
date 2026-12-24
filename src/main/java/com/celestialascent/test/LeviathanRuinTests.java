package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.ruins.site.LeviathanSite;
import com.celestialascent.stars.NebulaLeviathan;
import com.celestialascent.stars.Stars;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * The Leviathan sanctum's own GameTests (Ruins 2.0, R-2c): one short test per shared check ({@link RuinChecks}), the
 * leviathan's rim break on the real core, and its arena kept (spec 5: the arena's own round island, its rim within 2 blocks
 * of the void all round, columns 3 to 16 thick). Its band: X 64000 to 65500, Z 12000. The sanctum floats at its fixed_y (236).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class LeviathanRuinTests {
    private LeviathanRuinTests() {}

    static final String BATCH = "ruins_leviathan", ARENA_BATCH = "ruins_leviathan_arena";
    static final int GEN_X = 64000, VAULT_X = 64500, DET_X = 65000, ARENA_X = 65500, Z = 12000;

    static final RuinChecks.Case LEVIATHAN = RuinChecks.Case.of(LeviathanSite.SITE, "ruins/leviathan/vault_hall", "leviathan_sanctum/sigil");

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void leviathanSanctumGeneratesWithClearRingAndReachableAltar(GameTestHelper h) {
        RuinChecks.generates(h, LEVIATHAN, GEN_X, Z, names -> {
            h.assertTrue(names.stream().filter(n -> n.contains("bridge_")).count() == 4, "four bridges leave the arena's island: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("/isle_")).count() == 4, "four islands of the torn observatory: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("isle_observatory")), "the observatory's island: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("/stair_")), "the stair down to the plain: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("isle_arrival")), "the approach ends at the arrival landing: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("vault_hall_")), "the vault hall stands on the island: " + names);
        });
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void leviathanVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, LEVIATHAN, VAULT_X, Z);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void leviathanSanctumIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, LEVIATHAN, DET_X, Z);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void leviathanAltarLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, LEVIATHAN, GEN_X + 160, Z + 160);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void leviathanStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, LEVIATHAN, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The arena's own round island on the ruin, as the leviathan reads it (NebulaLeviathan.rimColumns, home at the altar;
     * R-2c: it fights on an island of the old sanctum's size, so its rim break runs all the way round, as designed): rim
     * columns (within 2 blocks of the void, 3 to 16 thick) in every twelfth of the circle, in every core variant and turn
     * (3 x 4 starts, the core alone). Its six purpur pillars stand.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void leviathanRimRunsAllRoundItsIsland(GameTestHelper h) {
        var seeds = SanctumChecks.everyCoreAndTurn(h.getLevel(), LEVIATHAN, GEN_X + 500, Z);
        CoreTests.eq(h, 12, seeds.size(), "starts covering every core variant in every turn");
        for (long seed : seeds) SanctumChecks.placedStart(h, LEVIATHAN, SanctumChecks.coreOnly(h.getLevel(), LEVIATHAN, GEN_X + 500, Z, seed), (start, altar) -> {
            var level = h.getLevel();
            CoreTests.eq(h, 6, SanctumChecks.pillars(level, altar, 2, Blocks.PURPUR_PILLAR, 3), "the sanctum's purpur pillars with their crystals (seed " + seed + ")");
            NebulaLeviathan boss = SanctumChecks.boss(level, Stars.LEVIATHAN.get(), altar, 2, 3);
            boss.setNoAi(true);
            try {
                List<BlockPos> rim = boss.rimColumns();
                int[] sectors = new int[12];
                for (BlockPos p : rim) {
                    double a = Math.toDegrees(Math.atan2(p.getZ() - altar.getZ(), p.getX() - altar.getX()));
                    sectors[(int) Math.floor(((a % 360) + 360) % 360 / 30.0) % 12]++;
                }
                h.assertTrue(rim.size() >= 100, "the rim all round: " + rim.size() + " columns (seed " + seed + ")");
                for (int k = 0; k < 12; k++) h.assertTrue(sectors[k] >= 3, "rim columns between " + k * 30 + " and " + (k * 30 + 30) + " degrees: " + sectors[k] + " (seed " + seed + ")");
            } finally {
                boss.discard();
            }
        });
        h.succeed();
    }

    /**
     * On the whole sanctum no other piece hangs on the arena's island (R-2c): no rim column lies under another piece, and the
     * bridges start a block or two off the island's edge (a jump; the break takes nothing they rest on); in every core
     * variant and turn (3 x 4 whole starts).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 900, batch = BATCH)
    public static void leviathanBridgesHangOnNoRimColumn(GameTestHelper h) {
        for (long seed : SanctumChecks.everyCoreAndTurn(h.getLevel(), LEVIATHAN, GEN_X + 500, Z))
        SanctumChecks.placedStart(h, LEVIATHAN, RuinChecks.start(h.getLevel(), LEVIATHAN, GEN_X + 500, Z, seed), (start, altar) -> {
            var level = h.getLevel();
            NebulaLeviathan boss = SanctumChecks.boss(level, Stars.LEVIATHAN.get(), altar, 2, 3);
            boss.setNoAi(true);
            try {
                List<BlockPos> rim = boss.rimColumns();
                h.assertTrue(rim.size() >= 100, "the rim: " + rim.size());
                for (BlockPos p : rim) {
                    h.assertFalse(SanctumChecks.inOtherPiece(start, p), "a rim column under another piece: " + p.toShortString());
                    for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                        h.assertFalse(SanctumChecks.inOtherPiece(start, p.relative(d)), "a piece beside a rim column: " + p.toShortString());
                    }
                }
            } finally {
                boss.discard();
            }
        });
        h.succeed();
    }

    /**
     * The stair from the arrival landing down to the plain (R-2c): walked stone by stone by a survival player's rules
     * ({@link SanctumChecks#stairWalk}) in four starts (four turns of the complex).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void leviathanStairReachesThePlain(GameTestHelper h) {
        var seeds = SanctumChecks.everyCoreAndTurn(h.getLevel(), LEVIATHAN, GEN_X + 800, Z);
        for (long seed : seeds.subList(0, Math.min(4, seeds.size()))) SanctumChecks.stairWalk(h, LEVIATHAN, GEN_X + 800, Z, seed);
        h.succeed();
    }

    /** The vault stays in its island's rock (R-2c), in three starts. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void leviathanVaultStaysInTheRock(GameTestHelper h) {
        for (long seed : new long[]{h.getLevel().getSeed(), 3, 11}) SanctumChecks.vaultInRock(h, LEVIATHAN, GEN_X + 1100, Z, seed);
        h.succeed();
    }


    /**
     * The Nebula Leviathan on the real sanctum: its last stage change breaks the torn side's rim away (arena edits on the
     * ruin's island, none refused), and once it is gone the island is as before, block for block (20 deep: the rim's
     * columns are up to 16 thick).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void leviathanArenaRestoresOnTheRuin(GameTestHelper h) {
        RuinChecks.arenaRoundTrip(h, LEVIATHAN, ARENA_X, Z, (level, altar) -> SanctumChecks.boss(level, Stars.LEVIATHAN.get(), altar, 2, 3),
                SanctumChecks.stageChange(0.3f), CelestialBoss.TRANSITION_TICKS + 30, 100);
    }
}
