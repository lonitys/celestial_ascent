package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.AscendedMoves;
import com.celestialascent.ascendant.realm.VoidRealm;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Fx2Hits;
import com.celestialascent.zenith.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Four Realm Beam (spec §2.4; decision G): a sweep across the floor and the air, its warning running ahead. Each test
 * flies the giant over its template with his AI on, so each opens the sky over it (skyAccess): the giant, 9 high, hovers
 * above the template's ceiling at 11.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class RealmBeamTests {
    static final String BEAM = "b3b_beam";
    static final int START = AscendantKitTests.START;

    /**
     * As AscendantKitTests.standsOnTheHit, for a sweep's warning, which is a moving zone (steady by nature: no fill; the
     * client draws a band of its newest steps, a newer step taking over from an older one only in that one's last tick,
     * WarningZone.takesOverFrom): one of {@code colour} over {@code at}, with a tick of its life to go.
     */
    static void movingStandsOnTheHit(GameTestHelper h, Vec3 at, int colour, String what) {
        List<WarningZone> over = h.getLevel().getEntitiesOfClass(WarningZone.class, new AABB(at, at).inflate(24),
                z -> !z.isRemoved() && z.telegraph().contains(at));
        for (WarningZone z : over) if (z.isMoving() && z.color() == (colour & 0xFFFFFF) && z.life() - z.age() >= 1) return;
        h.fail(what + ": no moving #" + Integer.toHexString(colour & 0xFFFFFF) + " warning over " + h.relativeVec(at) + " (" + over.size() + " zones there)");
    }

    /**
     * Hovering at (8.5, 7, 4.5), aimed at the target at (8.5, 2, 12.5): the beam's foot runs from his right, (-7.5, 12.5),
     * to his left, (24.5, 12.5), as his blade sweeps. It strikes the target and a player on its path (22 each, once), and a
     * flier the slanting beam passes through 3.6 above the floor; a player behind him never, nor one just beyond the
     * path's middle, (8.5, 2, 13.6), whom the foot passes within the beam's reach (0.8 from its box) but whom no warning
     * line covers (each ends on the path): the hit reads only the columns of the lines drawn. The path's player stands
     * under a standing warning line before the beam reaches it. The beam as drawn is the hit: whole and at the hit's
     * radius from each quarter's first tick to its last, its glow no wider than the warning line. The sky open over the
     * test (skyAccess): the giant hovers above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BEAM, timeoutTicks = 250, skyAccess = true)
    public static void theBeamSweepsTheFloorAndTheAir(GameTestHelper h) {
        Fx2.Spec drawn = AscendedMoves.drawnBeam(Vec3.ZERO, new Vec3(0, 0, 16), 0);
        for (int age = AscendedMoves.BEAM_FX_AGO; age <= AscendedMoves.BEAM_FX_AGO + AscendedMoves.BEAM_QUARTER; age++) {
            h.assertTrue(Math.abs(Fx2Hits.beamRadius(drawn, age) - AscendedMoves.BEAM_RADIUS) < 1e-6 && Fx2Hits.beamReach(drawn, age) >= 1,
                    "the drawn beam whole and at the hit's radius at age " + age + ": " + Fx2Hits.beamRadius(drawn, age) + ", reach " + Fx2Hits.beamReach(drawn, age));
        }
        h.assertTrue(AscendedMoves.BEAM_GLOW <= AscendedMoves.BEAM_WARN_HALF, "the drawn glow no wider than the warning line");
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer onPath = AscendantKitTests.victim(h, new Vec3(12.5, 2, 12.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(3.7, 5.6, 9.3));
        ServerPlayer behind = AscendantKitTests.victim(h, new Vec3(8.5, 2, 1.5));
        ServerPlayer beyond = AscendantKitTests.victim(h, new Vec3(8.5, 2, 13.6));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] onPath2 = TrialArenaMechanicsTests.tracker(h, k, onPath);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        float[] onBehind = TrialArenaMechanicsTests.tracker(h, k, behind);
        float[] onBeyond = TrialArenaMechanicsTests.tracker(h, k, beyond);
        h.runAfterDelay(START, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("four_realm_beam", target);
        });
        // Sweep tick 21 has run (his attack's tick 0 came on START + 1): the foot at x 9.3, not yet at the path's player
        // (x 12.5, its box from 12.2); a line drawn ahead covers it.
        h.runAfterDelay(START + AscendedMoves.BEAM_WINDUP + 22, () -> {
            AscendantKitTests.near(h, 0, onPath2[0], "not reached yet");
            movingStandsOnTheHit(h, onPath.position(), Realm.STARS.colour(), "a warning line over the path's player, ahead of the beam");
        });
        h.runAfterDelay(START + AscendedMoves.BEAM_WINDUP + AscendedMoves.BEAM_SWEEP + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.REALM_BEAM, onTarget[0], "the target, once");
            AscendantKitTests.near(h, AscendantDamage.REALM_BEAM, onPath2[0], "the path's player, once");
            AscendantKitTests.near(h, AscendantDamage.REALM_BEAM, onFlier[0], "the flier the beam passed through");
            AscendantKitTests.near(h, 0, onBehind[0], "nobody behind him");
            AscendantKitTests.near(h, 0, onBeyond[0], "beyond every line's end: no warning, no hit");
            AscendedMoveTests.struckBy(h, onPath, true, "the beam");
            h.succeed();
        });
    }

    /**
     * Straight above his target as the beam starts (as a dive leaves him over the player it struck): the path crosses his
     * own column at its middle, where a line from his column to the foot would have no length (a warning zone refuses
     * it). That sweep tick's warning is a line along the path through the foot (BEAM_WARN_HALF to each side of it; one
     * of some length even for a path of none), so the beam straight down onto his target stands warned there through the
     * middle's hit tick, and the target is struck once. He is held there all along (his flight would take him to his
     * hover spot, 8 toward his home), in the forcing callback too (a tick's callbacks run in no fixed order). The sky open
     * over the test (skyAccess): the giant hovers above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BEAM, timeoutTicks = 200, skyAccess = true)
    public static void theBeamFromStraightAboveWarnsUnderHim(GameTestHelper h) {
        Vec3 apex = new Vec3(0.5, 0, 0.5), path = new Vec3(-32, 0, 0);
        Telegraph under = AscendedMoves.beamLine(apex, apex, path);
        CoreTests.eq(h, null, under.problem(AscendedMoves.BEAM_LEAD + 2), "the line under him a valid warning zone");
        for (double dx : new double[]{-1.4, 0, 1.4}) {
            h.assertTrue(under.contains(apex.add(dx, 0, 0)), "the line under him covers the foot and the path beside it: " + dx + " in " + under);
        }
        h.assertFalse(under.contains(apex.add(0, 0, 1.6)), "no wider than the path's line: " + under);
        CoreTests.eq(h, null, AscendedMoves.beamLine(apex, apex, Vec3.ZERO).problem(AscendedMoves.BEAM_LEAD + 2), "a path of no length still gives a line");
        Telegraph out = AscendedMoves.beamLine(apex, apex.add(0, 0, 8), path);
        h.assertTrue(out.origin().distanceTo(apex) < 1e-9 && Math.abs(out.length() - 8) < 1e-5, "farther out, from his column to the foot: " + out);
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        AscendantKitTests.target(h, k, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        Vec3 above = h.absoluteVec(new Vec3(8.5, 7, 12.5));
        // His attack's tick 0 comes on START + 1: the sweep's middle (the foot under him) on START + 1 + BEAM_WINDUP + 20.
        int middle = START + 1 + AscendedMoves.BEAM_WINDUP + AscendedMoves.BEAM_SWEEP / 2;
        Runnable hold = () -> {
            k.teleportTo(above.x, above.y, above.z);
            k.setDeltaMovement(Vec3.ZERO);
        };
        h.onEachTick(() -> {
            if (h.getTick() >= 3 && h.getTick() <= middle + 2) hold.run();
        });
        h.runAfterDelay(START, () -> {
            AiRuleTests.idle(k);
            hold.run();
            k.forceAttack("four_realm_beam", target);
        });
        // The tick before the middle's hit: its line (the Stars' quarter) stands over the target under him.
        h.runAfterDelay(middle - 1, () -> movingStandsOnTheHit(h, target.position(), Realm.STARS.colour(), "the middle's warning, under him"));
        h.runAfterDelay(START + AscendedMoves.BEAM_WINDUP + AscendedMoves.BEAM_SWEEP + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.REALM_BEAM, onTarget[0], "the target under him, once");
            h.succeed();
        });
    }

    /**
     * After Shadow Echo the beam leaves its last line: a flier over that line three eighths of the way from his column to
     * the foot's end (24.5, 12.5), at (14.5, 8.2, 7.5), takes the sweep's 22 (the slanting beam passes through it as the
     * foot nears the path's end) and the shadow's 22 up the line's column (44, R2), inside its dark warning standing on its
     * hit tick, a hazard as the beam is. A player standing under it takes only the shadow's 22: the sweep crosses that
     * column some 5 above its head, and the shadow strikes the whole column from the floor up. The sky open over the test
     * (skyAccess): the giant hovers above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BEAM, timeoutTicks = 300, skyAccess = true)
    public static void aShadowedBeamStrikesItsLastLineAgain(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer onLast = AscendantKitTests.victim(h, new Vec3(14.5, 8.2, 7.5)); // over the line to the foot's end, (24.5, 12.5)
        onLast.getAbilities().mayfly = true;
        onLast.getAbilities().flying = true;
        onLast.onUpdateAbilities();
        ServerPlayer under = AscendantKitTests.victim(h, new Vec3(14.5, 2, 7.5)); // standing under the flier
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, onLast);
        float[] onUnder = TrialArenaMechanicsTests.tracker(h, k, under);
        int beam = START + 34;
        // Each forced move holds his own picks again first (AiRuleTests.idle): only what the test forces runs.
        h.runAfterDelay(START, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("shadow_echo", target);
        });
        h.runAfterDelay(beam, () -> {
            AiRuleTests.idle(k);
            k.forceAttack("four_realm_beam", target);
        });
        h.runAfterDelay(beam + AscendedMoves.BEAM_WINDUP + AscendedMoves.BEAM_SWEEP + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.REALM_BEAM, dealt[0], "the sweep, through the air");
            AscendantKitTests.near(h, 0, onUnder[0], "the sweep passes over the player under the line");
        });
        // A shadow strikes 40 ticks after its line, from the server tick's end (Scheduler): the tracker sees it a tick
        // later, so it is read 5 ticks after (ShadowEchoTests waits as long).
        h.runAfterDelay(beam + AscendedMoves.BEAM_WINDUP + AscendedMoves.BEAM_SWEEP + VoidRealm.SHADOW_DELAY, () -> AscendantKitTests.standsOnTheHit(h,
                new Vec3(onLast.getX(), target.getY(), onLast.getZ()), VoidRealm.SHADOW_COLOUR, "the beam's shadow under the flier"));
        h.runAfterDelay(beam + AscendedMoves.BEAM_WINDUP + AscendedMoves.BEAM_SWEEP + VoidRealm.SHADOW_DELAY + 5, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.REALM_BEAM, dealt[0], "and its shadow up the last line's column");
            AscendantKitTests.near(h, AscendantDamage.REALM_BEAM, onUnder[0], "the shadow strikes its column from the floor up");
            AscendedMoveTests.struckBy(h, onLast, true, "the beam's shadow");
            h.succeed();
        });
    }
}
