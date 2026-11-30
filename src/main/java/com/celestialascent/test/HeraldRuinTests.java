package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.ruins.site.HeraldSite;
import com.celestialascent.stars.Stars;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Herald sanctum's own GameTests (Ruins 2.0, R-2c): one short test per shared check ({@link RuinChecks}), the herald's sun
 * fire on the real core, and its arena kept (spec 5: the pillars as cover, and its island). Its band: X 66000 to 67500,
 * Z 12000. The sanctum floats at its fixed_y (228).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class HeraldRuinTests {
    private HeraldRuinTests() {}

    static final String BATCH = "ruins_herald", ARENA_BATCH = "ruins_herald_arena";
    static final int GEN_X = 66000, VAULT_X = 66500, DET_X = 67000, ARENA_X = 67500, Z = 12000;

    static final RuinChecks.Case HERALD = RuinChecks.Case.of(HeraldSite.SITE, "ruins/herald/vault_hall", "herald_sanctum/sigil");

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void heraldSanctumGeneratesWithClearRingAndReachableAltar(GameTestHelper h) {
        RuinChecks.generates(h, HERALD, GEN_X, Z, names -> {
            h.assertTrue(names.stream().filter(n -> n.contains("bridge_")).count() >= 4, "the sun road's three bridges and the shrine's: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("isle_pylon")).count() == 2, "two pylon islands on the sun road: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("isle_shrine")), "the sun shrine's island: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("/stair_")), "the stair down to the plain: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("isle_arrival")), "the approach ends at the arrival landing: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("vault_hall_")), "the vault hall stands on the island: " + names);
        });
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void heraldVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, HERALD, VAULT_X, Z);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void heraldSanctumIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, HERALD, DET_X, Z);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void heraldAltarLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, HERALD, GEN_X + 160, Z + 160);
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void heraldStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, HERALD, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The herald's arena on the ruin: its six gold pillars stand with their crystals (the cover from its supernova), and the
     * floor where its sun fire kindles (5 to 11 blocks round it: air over a full block) is open but for the pillars.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void heraldPillarsStandAndItsFireHasRoom(GameTestHelper h) {
        var seeds = SanctumChecks.everyCoreAndTurn(h.getLevel(), HERALD, GEN_X + 500, Z);
        CoreTests.eq(h, 12, seeds.size(), "starts covering every core variant in every turn");
        for (long seed : seeds) SanctumChecks.placedStart(h, HERALD, SanctumChecks.coreOnly(h.getLevel(), HERALD, GEN_X + 500, Z, seed), (start, altar) -> {
            var level = h.getLevel();
            CoreTests.eq(h, 6, SanctumChecks.pillars(level, altar, 2, Blocks.GOLD_BLOCK, 3), "the sanctum's gold pillars with their crystals");
            int floor = altar.getY() - 2, cells = 0, open = 0;
            for (int dx = -11; dx <= 11; dx++) {
                for (int dz = -11; dz <= 11; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d < 5 || d > 11) continue;
                    BlockPos p = new BlockPos(altar.getX() + dx, floor, altar.getZ() + dz);
                    cells++;
                    if (level.getBlockState(p).isFaceSturdy(level, p, Direction.UP) && level.getBlockState(p.above()).isAir()) open++;
                }
            }
            h.assertTrue(open >= cells * 0.9, "the floor where its sun fire kindles: " + open + " of " + cells + " (seed " + seed + ")");
        });
        h.succeed();
    }

    /**
     * The Herald's whole island (spec 5: "its island"; R-2c): round its arena out to 21 blocks every column has its floor and
     * its rock under it (no hole, no torn side; a crater's bowl at most), in every core variant and turn.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void heraldIslandIsWholeRoundItsArena(GameTestHelper h) {
        for (long seed : SanctumChecks.everyCoreAndTurn(h.getLevel(), HERALD, GEN_X + 500, Z)) {
            SanctumChecks.placedStart(h, HERALD, SanctumChecks.coreOnly(h.getLevel(), HERALD, GEN_X + 500, Z, seed), (start, altar) -> {
                var level = h.getLevel();
                int floor = altar.getY() - 2;
                java.util.List<String> holes = new java.util.ArrayList<>();
                for (int dx = -21; dx <= 21; dx++) {
                    for (int dz = -21; dz <= 21; dz++) {
                        if (Math.hypot(dx, dz) > 21) continue;
                        int rock = 0; // a crater's bowl is 2 deep: at least 4 of the 6 blocks from the floor down are there
                        for (int y = 0; y <= 5; y++) if (!level.getBlockState(new BlockPos(altar.getX() + dx, floor - y, altar.getZ() + dz)).isAir()) rock++;
                        if (rock < 4) holes.add(dx + " " + dz);
                    }
                }
                h.assertTrue(holes.isEmpty(), "the island round the arena has no hole (seed " + seed + "): " + holes);
            });
        }
        h.succeed();
    }

    /**
     * The stair from the arrival landing down to the plain (R-2c): walked stone by stone by a survival player's rules
     * ({@link SanctumChecks#stairWalk}) in four starts (four turns of the complex).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void heraldStairReachesThePlain(GameTestHelper h) {
        var seeds = SanctumChecks.everyCoreAndTurn(h.getLevel(), HERALD, GEN_X + 800, Z);
        for (long seed : seeds.subList(0, Math.min(4, seeds.size()))) SanctumChecks.stairWalk(h, HERALD, GEN_X + 800, Z, seed);
        h.succeed();
    }

    /** The vault stays in its island's rock (R-2c), in three starts. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 300, batch = BATCH)
    public static void heraldVaultStaysInTheRock(GameTestHelper h) {
        for (long seed : new long[]{h.getLevel().getSeed(), 3, 11}) SanctumChecks.vaultInRock(h, HERALD, GEN_X + 1100, Z, seed);
        h.succeed();
    }


    /**
     * The Sun Herald on the real sanctum: its stage change kindles its sun fire on the ruin's floor (arena edits, none
     * refused), and once it is gone the arena is as before, block for block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void heraldArenaRestoresOnTheRuin(GameTestHelper h) {
        RuinChecks.arenaRoundTrip(h, HERALD, ARENA_X, Z, (level, altar) -> SanctumChecks.boss(level, Stars.HERALD.get(), altar, 2, 1),
                SanctumChecks.stageChange(0.6f), CelestialBoss.TRANSITION_TICKS + 30, 9);
    }
}
