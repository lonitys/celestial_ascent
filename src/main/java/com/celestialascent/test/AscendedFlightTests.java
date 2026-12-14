package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.FinaleMotion;
import com.celestialascent.boss.BossAi;
import com.celestialascent.effects.GroundedEffect;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** His flight in his ascended form (spec §2.4; decision F). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendedFlightTests {
    static final String FLIGHT = "b3b_flight";

    /**
     * A knight loaded straight into stage 5 is the ascended form at his first AI step (no break ran): no gravity, the
     * giant's scale, the sky free, flying (the AI's flying rule off), saved as such. He does not walk: he drifts to about 5
     * above his target's floor, 8 blocks from it toward his home, and holds there. The sky open over the test: the giant,
     * 9 high, hovers above the template's 10.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLIGHT, timeoutTicks = 200, skyAccess = true)
    public static void aKnightLoadedIntoStageFiveIsTheFlyingGiant(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 13.5));
        AscendantKitTests.target(h, k, p);
        h.runAfterDelay(3, () -> {
            h.assertTrue(k.isNoGravity(), "no gravity in his ascended form");
            h.assertTrue(k.flies(), "he flies: the AI's flying rule is off");
            h.assertTrue(k.finale().ascended() && k.finale().skyFree(), "his form complete: the sky free");
            DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.formScale(), 1e-6, "the giant");
            CompoundTag t = k.saveWithoutId(new CompoundTag());
            h.assertTrue(t.getBoolean("Ascended") && t.getBoolean("SkyFree"), "saved as Ascended and SkyFree");
        });
        h.runAfterDelay(90, () -> {
            // Home's centre (8.5, 8.5); the target at (8.5, 13.5) on the floor (its top y 2): 8 toward home, 5 up.
            Vec3 spot = h.absoluteVec(new Vec3(8.5, 2 + FinaleMotion.HOVER_HEIGHT, 13.5 - FinaleMotion.HOVER_OFFSET));
            h.assertTrue(k.position().distanceTo(spot) < 0.5, "hovering at " + h.relativeVec(k.position()) + ", not near " + h.relativeVec(spot));
            h.assertTrue(k.getNavigation().isDone(), "no path walked: his chase goal stays off");
            h.succeed();
        });
    }

    /**
     * On a throne: with nothing to chase he holds where he is (no gravity: he never sinks); put out of his bounds he is back
     * inside at his next AI step: within 28 (flat) of C, his feet from C.y + 2 to C.y + 24, his body clear.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLIGHT, timeoutTicks = 200)
    public static void heNeverFallsAndStaysInHisBounds(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_FLIGHT_BOUNDS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        double[] y = new double[1];
        h.runAfterDelay(3, () -> {
            k.teleportTo(c.getX() + 0.5, c.getY() + 10, c.getZ() + 0.5);
            y[0] = k.getY();
        });
        h.runAfterDelay(43, () -> {
            DifficultyWiringTests.near(h, y[0], k.getY(), 0.05, "held 10 up for 40 ticks: no fall");
            // 30.5 out: past his 28, still inside the arena's forced chunks (to C.x + 31), where he ticks. 30 up: over his
            // ceiling, yet within the framework's home leash (48 from C), so his guard, not the leash, brings him back.
            k.teleportTo(c.getX() + 30.5, c.getY() + 30, c.getZ() + 0.5);
        });
        h.runAfterDelay(46, () -> {
            double flat = Math.hypot(k.getX() - (c.getX() + 0.5), k.getZ() - (c.getZ() + 0.5));
            h.assertTrue(flat <= FinaleMotion.FLIGHT_RADIUS + 1e-6, "back within 28 of C: " + flat);
            h.assertTrue(k.getY() <= c.getY() + FinaleMotion.FLIGHT_CEILING + 1e-6, "under his ceiling: " + (k.getY() - c.getY()));
            AscendantKitTests.clearBody(h, k, "after the guard");
            k.teleportTo(c.getX() + 0.5, c.getY() - 20, c.getZ() + 0.5);
        });
        h.runAfterDelay(49, () -> {
            h.assertTrue(k.getY() >= c.getY() + FinaleMotion.FLIGHT_FLOOR - 1e-6, "above his floor again: " + (k.getY() - c.getY()));
            h.succeed();
        });
    }

    /**
     * In stage 5 a flying player near him is left to fly: no grounding pulse, no Grounded, however long it flies (the AI's
     * flying rule would answer it in the realms: he has no anti-air move). The sky open over the test, as he hovers over the
     * flier.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLIGHT, timeoutTicks = 200, skyAccess = true)
    public static void noGroundingPulseForAFlierInStageFive(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 6, 13.5));
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        AscendantKitTests.target(h, k, p);
        h.runAfterDelay(BossAi.HIGH_TICKS + 60, () -> {
            h.assertFalse(p.hasEffect(GroundedEffect.GROUNDED), "no Grounded for a flier in his stage 5");
            h.assertTrue(p.getAbilities().flying, "still flying");
            h.succeed();
        });
    }
}
