package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ruins.site.FrostSite;
import com.celestialascent.titans.Titans;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The frost shrine's own GameTests (Ruins 2.0 pilot): one short test per shared check ({@link RuinChecks}). R-2: copy this
 * class for your ruin ({@code <Name>RuinTests}), with its own {@link RuinChecks.Case}, batch names and spots (RUIN-GUIDE,
 * "Parallel lanes": every lane has its own coordinate band).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FrostRuinTests {
    private FrostRuinTests() {}

    /** Its batches: unique per ruin (lanes run their ruins' tests side by side). */
    static final String BATCH = "ruins_frost", ARENA_BATCH = "ruins_frost_arena";
    /** Its spots, 500 blocks apart, far from the test grid (frost's band: X 12000 to 14000, Z 12000). */
    static final int GEN_X = 12000, VAULT_X = 12400, DET_X = 13300, ARENA_X = 13800, Z = 12000;

    /** The frost shrine for the shared checks: from its site (structure, loot, arena), its vault pool and sigil inscription. */
    static final RuinChecks.Case FROST = RuinChecks.Case.of(FrostSite.SITE, "ruins/frost/vault_hall", "frost_shrine/sigil");

    /** The frost shrine generates in full: core, skirt, four paths, two outlying buildings, the vault hall and the arrival gate. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void frostRuinGeneratesWithClearRingAndReachableAltar(GameTestHelper h) {
        RuinChecks.generates(h, FROST, GEN_X, Z, names -> {
            h.assertTrue(names.stream().filter(n -> n.contains("_path_") || n.contains("approach_a") || n.contains("approach_b")).count() >= 4,
                    "four paths leave the gates: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("vault_hall_")), "the vault hall stands at the end of a wing: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("watch_post") || n.contains("shrine_house")).count() == 2, "two outlying buildings: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("approach_gate")), "the approach ends in an arrival gate: " + names);
        });
        h.succeed();
    }

    /** The frost vault: chambers, chests rolling the frost vault table, the sigil tablet, guardians that stay. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void frostVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, FROST, VAULT_X, Z);
    }

    /** The frost shrine comes out the same in any chunk order, on hilly land; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void frostRuinIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, FROST, DET_X, Z);
        h.succeed();
    }

    /** The frost core turns as predicted, and its altar lands on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void frostAltarLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, FROST, GEN_X + 160, Z + 160);
        h.succeed();
    }

    /** Over many seeds every frost shrine has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void frostStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, FROST, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The Frost Titan on the real frost core: its stage change freezes the ground and its glacier walls rise (arena edits
     * on the ruin's blocks, none refused), and once it is gone the arena is as before, block for block.
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 400, batch = ARENA_BATCH)
    public static void frostArenaRestoresOnTheRuin(GameTestHelper h) {
        int wallAt = 2 + com.celestialascent.boss.CelestialBoss.TRANSITION_TICKS + 20;
        RuinChecks.arenaRoundTrip(h, FROST, ARENA_X, Z, (level, altar) -> {
            level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            com.celestialascent.titans.FrostTitan titan = Titans.FROST_TITAN.get().create(level);
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("IntroDone", true);
            tag.putBoolean("PersistenceRequired", true);
            titan.load(tag);
            titan.moveTo(altar.getX() + 0.5, altar.getY() - 2, altar.getZ() + 7.5, 180, 0);
            titan.setHome(altar);
            level.addFreshEntity(titan);
            return titan;
        }, (helper, boss, target) -> {
            AiRuleTests.idle(boss); // only what the test forces
            AiRuleTests.pin(boss, target);
            helper.onEachTick(() -> {
                if (boss.isAlive()) boss.setTarget(target);
            });
            helper.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f)); // stage 2: the ground freezes
            helper.runAfterDelay(wallAt, () -> boss.forceAttack("glacier_wall", target));
        }, wallAt + 90, 20);
    }
}
