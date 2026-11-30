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
 * leviathan's rim break on the real core, and its arena kept (spec 5: an island rim within 2 blocks of the void near the
 * fight floor, island columns 3 to 16 thick). Its band: X 64000 to 65500, Z 12000. The sanctum floats at its fixed_y (234).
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
            h.assertTrue(names.stream().filter(n -> n.contains("bridge_")).count() >= 3, "three bridges leave the island: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("/isle_")).count() >= 3, "three debris islands: " + names);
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
     * The island's rim on the ruin, as the leviathan reads it (NebulaLeviathan.rimColumns, home at the altar): the torn side
     * gives it columns within 2 blocks of the void, 3 to 16 thick, reaching in to the fight ring's edge; all of them on the
     * core's island (never under the vault hall, a bridge or a debris island). Its six purpur pillars stand.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void leviathanRimLiesAtTheVoidNearTheFloor(GameTestHelper h) {
        SanctumChecks.placed(h, LEVIATHAN, GEN_X + 500, Z, (start, altar) -> {
            var level = h.getLevel();
            CoreTests.eq(h, 6, SanctumChecks.pillars(level, altar, 2, Blocks.PURPUR_PILLAR, 3), "the sanctum's purpur pillars with their crystals");
            NebulaLeviathan boss = SanctumChecks.boss(level, Stars.LEVIATHAN.get(), altar, 2, 3);
            boss.setNoAi(true);
            try {
                List<BlockPos> rim = boss.rimColumns();
                h.assertTrue(rim.size() >= 40, "the torn side's rim: " + rim.size() + " columns");
                double nearest = rim.stream().mapToDouble(p -> Math.hypot(p.getX() - altar.getX(), p.getZ() - altar.getZ())).min().orElse(99);
                h.assertTrue(nearest <= 19, "the rim reaches in near the fight floor: nearest " + nearest);
                for (BlockPos p : rim) h.assertFalse(SanctumChecks.inOtherPiece(start, p), "a rim column under another piece: " + p.toShortString());
            } finally {
                boss.discard();
            }
        });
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
                SanctumChecks.stageChange(0.3f), CelestialBoss.TRANSITION_TICKS + 30, 60);
    }
}
