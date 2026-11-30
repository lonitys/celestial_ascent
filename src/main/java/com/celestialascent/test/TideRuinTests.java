package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.ruins.site.TideSite;
import com.celestialascent.titans.TideTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The tide shrine's own GameTests (R-2a): one short test per shared check ({@link RuinChecks}), its own batches and spots
 * (the tide's band: X 40000 to 42000, Z 12000), and the Tide Titan's pool on the real core.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class TideRuinTests {
    private TideRuinTests() {}

    static final String BATCH = "ruins_tide", ARENA_BATCH = "ruins_tide_arena";
    static final int GEN_X = 40000, VAULT_X = 40500, DET_X = 41000, ARENA_X = 41500, Z = 12000;

    static final RuinChecks.Case TIDE = RuinChecks.Case.of(TideSite.SITE, "ruins/tide/vault_hall", "tide_shrine/sigil");

    /** The tide shrine generates in full: core, skirt, four paths, two outlying buildings, the cistern hall and the arrival gate. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideRuinGeneratesWithClearRingAndReachableAltar(GameTestHelper h) {
        RuinChecks.generates(h, TIDE, GEN_X, Z, names -> {
            h.assertTrue(names.stream().filter(n -> n.contains("_path_") || n.contains("approach_a") || n.contains("approach_b")).count() >= 4,
                    "four paths leave the gates: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("cistern_hall_")), "the cistern hall stands at the end of a wing: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("lighthouse") || n.contains("sea_shrine")).count() == 2, "two outlying buildings: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("tide_gate")), "the approach ends in an arrival gate: " + names);
        });
        h.succeed();
    }

    /** The tide vault: sealed chambers, chests rolling the tide vault table, the sigil tablet, guardians that stay. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, TIDE, VAULT_X, Z);
    }

    /** The tide shrine comes out the same in any chunk order, on hilly land; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideRuinIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, TIDE, DET_X, Z);
        h.succeed();
    }

    /** The tide core turns as predicted, and its altar lands on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void tideAltarLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, TIDE, GEN_X + 160, Z + 160);
        h.succeed();
    }

    /** Over many seeds every tide shrine has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void tideStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, TIDE, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The Tide Titan on the real tide core: its stage change raises the tide (a pool of water behind its reef wall, arena
     * edits on the ruin's floor, none refused), and the pool has its room there: the core's floor is whole, dry and of
     * full blocks, so the pool round the titan fills most of its circle (radius 10) and no water flows. Once the titan is
     * gone the arena is as before, block for block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void tideArenaRestoresOnTheRuin(GameTestHelper h) {
        TideTitan[] titan = {null};
        int surge = 2 + Titans.TIDE_TITAN.get().create(h.getLevel()).tideSurgeTick();
        RuinChecks.arenaRoundTrip(h, TIDE, ARENA_X, Z, (level, altar) -> {
            level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            TideTitan t = Titans.TIDE_TITAN.get().create(level);
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            t.load(tag);
            t.moveTo(altar.getX() + 0.5, altar.getY() - 2, altar.getZ() + 7.5, 180, 0);
            t.setHome(altar);
            level.addFreshEntity(t);
            titan[0] = t;
            return t;
        }, (helper, boss, target) -> {
            AiRuleTests.idle(boss); // only what the test forces
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
            });
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f)); // stage 2: the tide rises
            helper.runAfterDelay(surge + 30, () -> {
                TideTitan t = titan[0];
                helper.assertTrue(t.hasTide(), "the tide rose on the ruin's floor");
                int water = t.tideWater().size();
                // A circle of radius 10 holds about 330 cells; the dais and a pillar base take some.
                helper.assertTrue(water >= 220, "the pool has its room on the core: " + water + " water blocks");
                int flowing = 0;
                for (BlockPos p : BlockPos.betweenClosed(t.blockPosition().offset(-13, -2, -13), t.blockPosition().offset(13, 3, 13))) {
                    var f = helper.getLevel().getFluidState(p);
                    if (!f.isEmpty() && !f.isSource()) flowing++;
                }
                CoreTests.eq(helper, 0, flowing, "flowing water round the pool");
                helper.assertTrue(t.tideReef().stream().allMatch(q -> helper.getLevel().getBlockState(q).is(TideTitan.REEF.getBlock())), "the reef wall stands");
                helper.assertTrue(t.tideWater().stream().allMatch(q -> helper.getLevel().getFluidState(q).is(Fluids.WATER)), "its water stands");
            });
        }, surge + 40, 100);
    }

    /** Ticks of a boss's stage change (shared with the framework). */
    static final int TRANSITION = CelestialBoss.TRANSITION_TICKS;
}
