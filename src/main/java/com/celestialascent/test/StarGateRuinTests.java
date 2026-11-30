package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.empire.Empire;
import com.celestialascent.ruins.RuinPlacer;
import com.celestialascent.ruins.site.StarGateSite;
import com.celestialascent.stars.StarGatePedestalBlock;
import com.celestialascent.stars.Stars;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The star gate's own GameTests (Ruins 2.0, R-2c): one short test per shared check ({@link RuinChecks}), and the gate itself
 * on the ruin (a dragon head and the Imperial Seal open the portal where the old gate opened it). Its band: X 60000 to
 * 61500, Z 12000 (RUIN-GUIDE, "Parallel lanes"). No arena round trip: the gate has no boss.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StarGateRuinTests {
    private StarGateRuinTests() {}

    static final String BATCH = "ruins_star_gate";
    static final int GEN_X = 60000, VAULT_X = 60500, DET_X = 61000, Z = 12000;

    static final RuinChecks.Case GATE = RuinChecks.Case.of(StarGateSite.SITE, "ruins/star_gate/vault_hall", "star_gate/sigil");

    /** The star gate generates in full: core, skirt, four paths, two outlying buildings, the archive and the arrival arch. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void starGateRuinGeneratesWithOpenPlazaAndReachablePedestal(GameTestHelper h) {
        RuinChecks.generates(h, GATE, GEN_X, Z, names -> {
            h.assertTrue(names.stream().filter(n -> n.contains("_path_") || n.contains("approach_a") || n.contains("approach_b")).count() >= 4,
                    "four paths leave the gaps: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("vault_hall_")), "the archive stands at the end of the north wing: " + names);
            h.assertTrue(names.stream().filter(n -> n.contains("tower_") || n.contains("chart_house_")).count() == 2, "two outlying buildings: " + names);
            h.assertTrue(names.stream().anyMatch(n -> n.contains("approach_gate")), "the approach ends in an arrival arch: " + names);
        });
        h.succeed();
    }

    /** The star gate's vault: chambers, chests rolling its table, the tablet naming the Imperial Seal, guardians that stay. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void starGateVaultHasChambersChestsTabletsAndGuardians(GameTestHelper h) {
        RuinChecks.vault(h, GATE, VAULT_X, Z);
    }

    /** The star gate comes out the same in any chunk order, on hilly land; another seed, another layout. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void starGateRuinIsTheSameInAnyChunkOrder(GameTestHelper h) {
        RuinChecks.deterministic(h, GATE, DET_X, Z);
        h.succeed();
    }

    /** The star gate's core turns as predicted, and its pedestal lands on the site's middle. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH)
    public static void starGatePedestalLandsWherePredicted(GameTestHelper h) {
        RuinChecks.altarWherePredicted(h, GATE, GEN_X + 160, Z + 160);
        h.succeed();
    }

    /** Over many seeds every star gate has its vault, the sigil tablet and its chests. */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void starGateStartsAlwaysHaveTheirVault(GameTestHelper h) {
        RuinChecks.manyStarts(h, GATE, GEN_X + 200, Z + 200, 64);
        h.succeed();
    }

    /**
     * The gate works on the ruin as it did on the old disc: the pedestal faces the gate, whose sealed 3 x 3 of crying obsidian
     * lies five blocks in front of it and one lower, ringed by the frame with its four pillars; a dragon head, then the
     * Imperial Seal turn exactly that 3 x 3 into the portal. Over several seeds (every core variant and rotation).
     */
    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 200, batch = BATCH)
    public static void starGateOpensOnTheRuin(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (long seed : new long[]{level.getSeed(), 1, 2, 3, 5, 8}) {
            StructureStart start = RuinChecks.start(level, GATE, GEN_X + 500, Z, seed);
            var area = RuinChecks.area(start);
            RuinChecks.restore(level, area);
            RuinPlacer.place(level, start);
            BlockPos pedestal = GATE.main().findAltar(level, start);
            h.assertTrue(pedestal != null, "the pedestal stands in the core (seed " + seed + ")");
            var state = level.getBlockState(pedestal);
            h.assertFalse(state.getValue(StarGatePedestalBlock.HEAD), "no head on it yet");
            BlockPos centre = StarGatePedestalBlock.gateCenter(pedestal, state);
            Direction facing = state.getValue(StarGatePedestalBlock.FACING);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    var at = level.getBlockState(centre.offset(dx, 0, dz));
                    boolean inner = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
                    h.assertTrue(inner ? at.is(Blocks.CRYING_OBSIDIAN) : at.is(Stars.STAR_GATE_FRAME.get()),
                            (inner ? "the sealed centre" : "the frame") + " at " + dx + " " + dz + " (seed " + seed + ", facing " + facing + "): " + at);
                    if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                        for (int y = 1; y <= 4; y++) h.assertTrue(level.getBlockState(centre.offset(dx, y, dz)).is(Stars.STAR_GATE_FRAME.get()), "a frame pillar");
                    } else if (!inner || dx != 0 || dz != 0) {
                        h.assertTrue(level.getBlockState(centre.offset(dx, 1, dz)).isAir() && level.getBlockState(centre.offset(dx, 2, dz)).isAir(),
                                "nothing stands on the gate at " + dx + " " + dz + " (seed " + seed + ")");
                    }
                }
            }
            ServerPlayer p = h.makeMockServerPlayerInLevel();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DRAGON_HEAD));
            level.getBlockState(pedestal).useItemOn(p.getMainHandItem(), level, p, InteractionHand.MAIN_HAND, hit(pedestal));
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Empire.IMPERIAL_SEAL.get()));
            level.getBlockState(pedestal).useItemOn(p.getMainHandItem(), level, p, InteractionHand.MAIN_HAND, hit(pedestal));
            int portal = 0;
            for (BlockPos q : BlockPos.betweenClosed(centre.offset(-3, -1, -3), centre.offset(3, 2, 3))) {
                if (level.getBlockState(q).is(Stars.STAR_PORTAL.get())) portal++;
            }
            CoreTests.eq(h, 9, portal, "the portal's blocks round the gate's centre (seed " + seed + ")");
            h.assertTrue(level.getBlockState(centre).is(Stars.STAR_PORTAL.get()), "the portal fills the sealed centre");
            level.getServer().getPlayerList().remove(p);
            RuinChecks.restore(level, area);
        }
        h.succeed();
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }
}
