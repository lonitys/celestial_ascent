package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.ascension.AscensionProgress;
import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.trial.TrialRun;
import com.celestialascent.trial.TrialRuns;
import com.celestialascent.trial.TrialTimings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** His finale at the Ascension tiers and his payout's trophy claims (spec §3.4, §3.5; decision L). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class FinaleTierTests {
    static final String TIERS = "b3b_tiers";

    /**
     * An ascent at tier II, both players' first win there: his death claims a trophy for each. One leaves the arena during
     * his DEATH scene: the payout refuses them (decision H) and gives their claim back, so their next win at tier II
     * pays it; the one who stayed is paid and keeps theirs.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS, timeoutTicks = 500)
    public static void aRefusedParticipantsTrophyClaimIsReleased(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        GlobalPos altar = TrialTestKit.ascensionAltar(h);
        ServerPlayer stays = ZenithTestKit.worthy(h, new Vec3(8.5, 2, 6.5), 0);
        ServerPlayer gone = ZenithTestKit.worthy(h, new Vec3(6.5, 2, 6.5), 0);
        for (ServerPlayer p : List.of(stays, gone)) AscensionProgress.set(p, ZenithTestKit.KNIGHT, 1); // tier I won: tier II open
        TrialTestKit.zenithArena(h, TrialTestKit.K_TROPHY_RELEASE);
        TrialRun run = TrialTestKit.zenithRun(h, TrialTestKit.K_TROPHY_RELEASE, altar, AscensionTier.II, TrialTimings.ZENITH_FAST, List.of(), stays, gone);
        boolean[] struck = {false}, claimed = {false};
        h.onEachTick(() -> {
            FirstAscendant k = ZenithTestKit.knight(h, run);
            if (k != null && !k.isNoAi()) k.setNoAi(true);
            if (struck[0] || k == null || k.tickCount < 1) return;
            struck[0] = true;
            ZenithTestKit.defeat(k, stays, gone);
            claimed[0] = AscensionProgress.hasTrophy(stays, ZenithTestKit.KNIGHT, AscensionTier.II)
                    && AscensionProgress.hasTrophy(gone, ZenithTestKit.KNIGHT, AscensionTier.II);
            gone.teleportTo(level, altar.pos().getX() + 0.5, altar.pos().getY() + 1, altar.pos().getZ() + 0.5, 0, 0);
        });
        h.succeedWhen(() -> {
            h.assertTrue(struck[0] && claimed[0], "his death claimed a tier II trophy for both");
            h.assertTrue(TrialRuns.get(level.getServer()).byId(run.id()) == null, "the run is over");
            h.assertTrue(AscensionProgress.hasTrophy(stays, ZenithTestKit.KNIGHT, AscensionTier.II), "the one paid keeps the claim");
            h.assertFalse(AscensionProgress.hasTrophy(gone, ZenithTestKit.KNIGHT, AscensionTier.II), "the one refused has it back, unspent");
        });
    }

    /**
     * Tier III leaves the finale as it is: in stage 5 he draws only his stage-5 moves (the stage-4/5 boundary itself is
     * AscendantTierTests.theVoidRealmGetsNothingExtraAndCombosStay's). At tier IV his ascended form sets up no realm (so
     * no echo comes), and the cascade giant's magma patch lasts 9 s (x1.5).
     */
    @GameTest(template = CoreTests.FLOOR, batch = TIERS, timeoutTicks = 150)
    public static void theFinaleAtTiersThreeAndFour(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_TIERS_FINALE);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        k.setAscensionTier(AscensionTier.III);
        for (BossAttack a : k.moveset()) {
            boolean drawn = a.allowedIn(k.phaseFor(a));
            CoreTests.eq(h, a.minPhase() == FirstAscendant.ASCENDED, drawn, a.id + " drawn in stage 5 at tier III");
        }
        k.setAscensionTier(AscensionTier.IV);
        CoreTests.eq(h, 180, k.magmaTicks(), "the magma patch: 9 s at tier IV");
        h.runAfterDelay(100, () -> {
            CoreTests.eq(h, -1, k.realmUp(), "no realm in his ascended form");
            h.succeed();
        });
    }
}
