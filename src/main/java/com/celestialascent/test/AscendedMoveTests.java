package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.AscendedMoves;
import com.celestialascent.ascendant.finale.FinaleMotion;
import com.celestialascent.boss.BossHazardDamage;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.WarningZone;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The ascended form's moves (spec §2.4; decision G): Wing Gale, Crown Dive and their combo. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendedMoveTests {
    static final String MOVES = AscendantDamageTests.MOVES;
    static final int START = AscendantKitTests.START;
    static final int GOLD = FirstAscendant.GOLD;

    /**
     * A knight in his ascended form on the test floor, his home at (8, 2, 8), held over (8.5, 7, 4.5): 5 above the floor and
     * 8 from {@code target} at (8.5, 2, 12.5) toward his home, where his flight keeps him (his hover spot for it). A test
     * that uses it opens the sky over its template (skyAccess): the giant, 9 high, flies above the template's ceiling at 11.
     */
    static FirstAscendant hovering(GameTestHelper h, ServerPlayer target) {
        FirstAscendant k = AscendantKitTests.knight(h, new BlockPos(8, 2, 8), FirstAscendant.ASCENDED);
        AscendantKitTests.target(h, k, target);
        h.runAfterDelay(3, () -> {
            Vec3 at = h.absoluteVec(new Vec3(8.5, 7, 4.5));
            k.teleportTo(at.x, at.y, at.z);
        });
        return k;
    }

    /**
     * {@code p}'s last hit was his hazard ({@code hazard}: BossHazardDamage) or his blow, as BALANCE B3b's table gives each
     * of his stage-5 hits its class. Read within 40 ticks of the hit (a player keeps its last damage source that long).
     */
    static void struckBy(GameTestHelper h, ServerPlayer p, boolean hazard, String what) {
        DamageSource src = p.getLastDamageSource();
        h.assertTrue(src != null && src.is(BossHazardDamage.TYPE) == hazard,
                what + (hazard ? ": a hazard, not a blow: " : ": a blow, not a hazard: ") + src);
    }

    /**
     * His two sky moves and their combo, each only in stage 5; the combo's links in order. Pure: the knight is never added
     * to the level, so the template keeps its ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES)
    public static void theSkyMovesAndTheirCombo(GameTestHelper h) {
        FirstAscendant k = com.celestialascent.ascendant.Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (String id : AscendedMoves.SKY_MOVES) {
            h.assertTrue(k.attack(id) != null, id + " is his");
            h.assertTrue(k.attack(id).allowedIn(FirstAscendant.ASCENDED) && !k.attack(id).allowedIn(FirstAscendant.VOID), id + ": stage 5 only");
        }
        h.assertTrue(k.combo(AscendedMoves.COMBO) != null, "the ascended onslaught");
        // Its links and first stage as the timings file writes them (BossCombo keeps them package-private).
        JsonObject combo = null;
        for (var e : BossTimings.of(k).getAsJsonArray("combos")) {
            if (e.getAsJsonObject().get("id").getAsString().equals(AscendedMoves.COMBO)) combo = e.getAsJsonObject();
        }
        h.assertTrue(combo != null, "the combo in his timings");
        CoreTests.eq(h, "[\"wing_gale\",\"crown_dive\"]", combo.get("links").toString(), "the gale, then the dive");
        CoreTests.eq(h, 5, combo.get("fromStage").getAsInt(), "from stage 5");
        k.discard();
        h.succeed();
    }

    /**
     * Wing Gale: its cone on the floor under him, warned to the impact; it strikes the grounded target and a flier in its
     * column (24 each), never one beside it; the flier is pushed away 0.9 a tick (a flier in Firm Stance leggings 0.9 of it:
     * its build's cut, SafePush.factored, ruling B.17), the grounded one thrown by the gale's own
     * push (at least SafePush's first share of 1.35, never more; a lift of 0.45), not by the blow's knockback (about 0.4
     * each way): the floor round the template is flat, so SafePush keeps the push whole (it shortens it over a gap: the
     * arena proof on the islands). Off a throne its cone is not drawn over the gaps (Telegraph.throughGaps): its column
     * reaches the usual 3 under the floor, the ground there solid. The sky open over the test (skyAccess): the giant
     * hovers above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 200, skyAccess = true)
    public static void wingGaleStrikesAndPushes(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(8.5, 6, 10.5));
        ServerPlayer aside = AscendantKitTests.victim(h, new Vec3(14.5, 2, 4.5));
        ServerPlayer braced = AscendantKitTests.victim(h, new Vec3(7.5, 6, 11.5)); // in the cone's column too, 8 degrees off its axis
        for (ServerPlayer f : List.of(flier, braced)) {
            f.getAbilities().mayfly = true;
            f.getAbilities().flying = true;
            f.onUpdateAbilities();
        }
        BuildTestKit.wear(braced, BuildTestKit.piece(com.celestialascent.empire.Empire.LEGGINGS.get(), 2,
                com.celestialascent.evolution.perk.PerkId.FIRM_STANCE));
        FirstAscendant k = hovering(h, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        float[] onAside = TrialArenaMechanicsTests.tracker(h, k, aside);
        // Forced at START, his attack's tick 0 comes on START + 1: the impact on START + 1 + GALE_WINDUP.
        int hit = START + 1 + AscendedMoves.GALE_WINDUP;
        h.runAfterDelay(START, () -> k.forceAttack("wing_gale", target));
        h.runAfterDelay(hit - 1, () -> {
            WarningZone cone = AscendantKitTests.standsOnTheHit(h, target.position(), GOLD, "the cone over the target");
            AscendantKitTests.standsOnTheHit(h, new Vec3(flier.getX(), target.getY(), flier.getZ()), GOLD, "the cone under the flier");
            h.assertFalse(cone.isThroughGaps(), "off a throne the cone is not drawn over the gaps: its column reaches the usual 3 under it");
        });
        h.runAfterDelay(hit + 1, () -> {
            AscendantKitTests.near(h, AscendantDamage.GALE, onTarget[0], "the target");
            AscendantKitTests.near(h, AscendantDamage.GALE, onFlier[0], "the flier in the cone's column");
            AscendantKitTests.near(h, 0, onAside[0], "nobody beside the cone");
            struckBy(h, target, false, "the gale");
            h.assertTrue(flier.getDeltaMovement().z > AscendedMoves.GALE_PUSH_AIR - 0.05, "the flier pushed away in full: " + flier.getDeltaMovement());
            DifficultyWiringTests.near(h, (1 - com.celestialascent.evolution.perk.PerkValues.FIRM_STANCE) * AscendedMoves.GALE_PUSH_AIR,
                    braced.getDeltaMovement().horizontalDistance(), 1e-6, "a flier in Firm Stance leggings: the gale's push cut to 0.9");
            Vec3 thrown = target.getDeltaMovement();
            h.assertTrue(thrown.z >= 0.75 * AscendedMoves.GALE_PUSH_GROUND, "the grounded one thrown away by the gale's push, not the blow's knockback: " + thrown);
            h.assertTrue(Math.abs(thrown.y - AscendedMoves.GALE_LIFT) < 1e-3, "and lifted by the gale's lift: " + thrown);
            h.assertTrue(thrown.z <= AscendedMoves.GALE_PUSH_GROUND + 1e-6, "never more than the gale's push (SafePush shortens it over a gap: the arena proof on the islands): " + thrown);
            h.succeed();
        });
    }

    /**
     * Crown Dive off a throne: its circle of 6 on the floor at the target, warned from its start to the impact; he rises,
     * then plunges to 2 above the spot; the target and a player 3 from it take 30, one 7 away nothing. The sky open over
     * the test (skyAccess): the giant rises above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 200, skyAccess = true)
    public static void crownDiveLandsInItsCircle(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer near = AscendantKitTests.victim(h, new Vec3(8.5, 2, 15.5));
        ServerPlayer far = AscendantKitTests.victim(h, new Vec3(1.5, 2, 12.5));
        FirstAscendant k = hovering(h, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] onNear = TrialArenaMechanicsTests.tracker(h, k, near);
        float[] onFar = TrialArenaMechanicsTests.tracker(h, k, far);
        int hit = START + 1 + AscendedMoves.DIVE_WINDUP; // his attack's tick 0 comes on START + 1
        double[] top = {0};
        h.runAfterDelay(START, () -> k.forceAttack("crown_dive", target));
        h.runAfterDelay(START + AscendedMoves.DIVE_RISE + 1, () -> top[0] = k.getY());
        h.runAfterDelay(hit - 1, () -> AscendantKitTests.standsOnTheHit(h, near.position(), GOLD, "the dive's circle"));
        h.runAfterDelay(hit + 1, () -> {
            h.assertTrue(top[0] > h.absoluteVec(new Vec3(0, 7, 0)).y + 3, "he rose first: " + top[0]);
            Vec3 landing = h.absoluteVec(new Vec3(8.5, 2 + FinaleMotion.FLIGHT_FLOOR, 12.5));
            h.assertTrue(k.position().distanceTo(landing) < AscendedMoves.DIVE_LAND, "down on the spot: " + h.relativeVec(k.position()));
            AscendantKitTests.near(h, AscendantDamage.DIVE, onTarget[0], "the target");
            AscendantKitTests.near(h, AscendantDamage.DIVE, onNear[0], "3 from it, in the circle");
            AscendantKitTests.near(h, 0, onFar[0], "7 from it: outside");
            struckBy(h, target, false, "the dive");
            h.succeed();
        });
    }

    /**
     * A dive kept from its spot (a block over it) fizzles: no hit, though the target stood in the circle. The sky open over
     * the test (skyAccess): the giant rises above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 200, skyAccess = true)
    public static void aDiveThatCannotLandFizzles(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        AscendantKitTests.build(h, new BlockPos(6, 9, 10), new BlockPos(11, 9, 15)); // a roof over the spot, under his plunge
        FirstAscendant k = hovering(h, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        h.runAfterDelay(START, () -> k.forceAttack("crown_dive", target));
        h.runAfterDelay(START + AscendedMoves.DIVE_WINDUP + 2, () -> {
            AscendantKitTests.near(h, 0, onTarget[0], "no landing, no hit");
            h.succeed();
        });
    }

    /**
     * On a throne, a flier over the seam between the central island and island 1 (closer to island 1's disc): the dive
     * takes island 1, its circle on the island's floor (C.y, never at his height) round the island's spot nearest the
     * flier, a block inside its edge (never round the flier's own column); he comes down over that spot and strikes the
     * flier 5 above the floor.
     */
    @GameTest(template = CoreTests.FLOOR, batch = MOVES, timeoutTicks = 300)
    public static void onAThroneTheDiveTakesTheFliersIsland(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_DIVE_ISLAND);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        AscendantKitTests.target(h, k, flier);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        Vec3 spot = new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 12.5); // island 1 (centre 19 out, radius 8): 7 from its centre
        Vec3 farSide = new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 18.0); // in the circle round the spot, 7.3 from the flier's column
        h.runAfterDelay(3, () -> flier.teleportTo(level, c.getX() + 0.5, c.getY() + 5, c.getZ() + 10.7, 0, 0));
        h.runAfterDelay(START, () -> k.forceAttack("crown_dive", flier));
        // Forced at START, his attack's tick 0 comes on START + 1: the impact on START + 1 + DIVE_WINDUP.
        h.runAfterDelay(START + AscendedMoves.DIVE_WINDUP, () -> {
            AscendantKitTests.standsOnTheHit(h, spot, GOLD, "the circle on island 1's floor");
            AscendantKitTests.standsOnTheHit(h, farSide, GOLD, "the circle on island 1's floor, round the island's spot");
        });
        h.runAfterDelay(START + AscendedMoves.DIVE_WINDUP + 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.DIVE, onFlier[0], "the flier 5 above the floor, in the circle's column");
            h.assertTrue(k.position().distanceTo(spot.add(0, FinaleMotion.FLIGHT_FLOOR, 0)) < AscendedMoves.DIVE_LAND,
                    "down over the island's spot: " + k.position().subtract(Vec3.atLowerCornerOf(c)));
            h.succeed();
        });
    }
}
