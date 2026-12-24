package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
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
     * above his target's floor, 8 blocks from it toward his home, and holds there. Saved and loaded again (his tag without
     * vanilla's NoGravity), his first AI step sets him up anew: the ascended form, the sky free, no gravity, the giant. The
     * sky open over the test: the giant, 9 high, hovers above the template's 10.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLIGHT, timeoutTicks = 200, skyAccess = true)
    public static void aKnightLoadedIntoStageFiveIsTheFlyingGiant(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 13.5));
        AscendantKitTests.target(h, k, p);
        FirstAscendant[] back = {null};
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
            CompoundTag tag = k.saveWithoutId(new CompoundTag());
            tag.remove("NoGravity"); // his own setup must take gravity away again
            k.discard();
            FirstAscendant b = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
            b.load(tag);
            h.assertFalse(b.isNoGravity(), "loaded with gravity");
            h.assertTrue(h.getLevel().addFreshEntity(b), "loaded again");
            TrialTestKit.afterTest(h, b::discard);
            AiRuleTests.idle(b);
            back[0] = b;
        });
        h.runAfterDelay(93, () -> {
            FirstAscendant b = back[0];
            h.assertTrue(b.finale().ascended() && b.finale().skyFree(), "loaded: his ascended form, the sky free");
            h.assertTrue(b.isNoGravity(), "loaded: no gravity after his first AI step");
            DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, b.formScale(), 1e-6, "loaded: the giant");
            h.succeed();
        });
    }

    /**
     * Off a throne under a roof too low for the giant, his guard never sets him in blocks. The roof is the template's
     * barrier ceiling at y 11, one block thick (the sky stays closed here on purpose: the ceiling is the case): the giant,
     * 9 high, fits on the floor (y 2 to 11) but nowhere in his bounds (his feet from his home + 2 up). Standing 4 west of
     * his home, below his floor, he is out of his bounds: his guard walks from the nearest spot inside them toward his
     * centre, finds no spot clear and leaves him where he stands, at rest, searching again once a second. He is the giant
     * already (as a giant saved and loaded is): a knight not yet grown is first taken where his grown body fits by his
     * growth's own check (Finale), which would find open sky over the roof; the guard is the case here.
     */
    @GameTest(template = CoreTests.FLOOR, batch = FLIGHT, timeoutTicks = 100)
    public static void underALowRoofHisGuardNeverSetsHimInBlocks(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(4, 2, 8), FirstAscendant.ASCENDED);
        k.setFormScale(FirstAscendant.GIANT_SCALE);
        k.setHome(h.absolutePos(new BlockPos(8, 2, 8)));
        Vec3 stood = h.absoluteVec(new Vec3(4.5, 2, 8.5));
        double roof = h.absolutePos(new BlockPos(0, 11, 0)).getY();
        h.assertFalse(k.finale().motion().inBounds(k.position()), "below his floor: out of his bounds, so his guard looks");
        Runnable clear = () -> {
            h.assertTrue(h.getLevel().noCollision(k), "his body is clear, at " + h.relativeVec(k.position()));
            h.assertTrue(k.getBoundingBox().maxY <= roof + 1e-6, "not into the roof or the ceiling: his top " + (k.getBoundingBox().maxY - roof) + " from it");
            h.assertTrue(k.position().distanceTo(stood) < 1e-6, "where he stood: " + h.relativeVec(k.position()));
            CoreTests.eq(h, Vec3.ZERO, k.getDeltaMovement(), "at rest");
        };
        h.runAfterDelay(3, () -> {
            DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.formScale(), 1e-6, "the giant");
            clear.run();
        });
        h.runAfterDelay(3 + 2 * FinaleMotion.SCENE_GUARD_EVERY, () -> { // after two searches more
            clear.run();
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
