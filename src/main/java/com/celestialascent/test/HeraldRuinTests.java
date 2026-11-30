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
 * Z 12000. The sanctum floats at its fixed_y (222).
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
            h.assertTrue(names.stream().filter(n -> n.contains("bridge_")).count() >= 3, "three bridges leave the island: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("/isle_")).count() >= 3, "three debris islands: " + names);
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
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void heraldPillarsStandAndItsFireHasRoom(GameTestHelper h) {
        SanctumChecks.placed(h, HERALD, GEN_X + 500, Z, (start, altar) -> {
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
            h.assertTrue(open >= cells * 0.9, "the floor where its sun fire kindles: " + open + " of " + cells);
        });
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
