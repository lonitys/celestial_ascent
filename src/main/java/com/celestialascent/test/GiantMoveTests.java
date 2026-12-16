package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.GiantMoves;
import com.celestialascent.ascendant.realm.ElementsRealm.Element;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The giant variants (spec §2.4; decision G). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GiantMoveTests {
    static final String GIANTS = "b3b_giants";
    static final int START = AscendantKitTests.START;

    /**
     * On a throne, the target on island 1: the four circles cover island 1 (frost, at the impact), then the central island,
     * island 2 and island 6 (each 19 from island 1's centre, ties to the lower index), each its island's radius. The target
     * takes 24 and frost's slowness, a player on island 2 24 at the third circle (storm) under its standing warning; a
     * player on island 4, beyond the four, nothing; a flier 4 over island 1, above the circle's reach, nothing. A player on
     * island 6 takes the last circle's 24, and magma's burning patch lies on the floor at their feet though he hovers 20
     * above it then (as over a flying target): never looked for from his height. The giant flies over the throne at a far
     * origin, not over the template, so the template keeps its ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS, timeoutTicks = 250)
    public static void theCascadeCoversFourIslands(GameTestHelper h) {
        CoreTests.eq(h, List.of(0, 2, 6), GiantMoves.nearestIslands(1, 3), "island 1's three nearest: all 19 away");
        CoreTests.eq(h, List.of(1, 2, 3), GiantMoves.nearestIslands(0, 3), "the central island's: six at 19, the lowest three");
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_CASCADE_GIANT);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer onTwo = AscendantKitTests.victim(h, new Vec3(9.5, 2, 8.5));
        ServerPlayer onFour = AscendantKitTests.victim(h, new Vec3(10.5, 2, 8.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(11.5, 2, 8.5));
        ServerPlayer onSix = AscendantKitTests.victim(h, new Vec3(12.5, 2, 8.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        AscendantKitTests.target(h, k, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] onIslandTwo = TrialArenaMechanicsTests.tracker(h, k, onTwo);
        float[] onIslandFour = TrialArenaMechanicsTests.tracker(h, k, onFour);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        float[] onIslandSix = TrialArenaMechanicsTests.tracker(h, k, onSix);
        Vec3 two = new Vec3(c.getX() + 0.5 + 16.45, c.getY(), c.getZ() + 0.5 + 9.5);
        Vec3 six = new Vec3(c.getX() + 0.5 - 16.45, c.getY(), c.getZ() + 0.5 + 9.5);
        h.runAfterDelay(3, () -> {
            target.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 19.5, 0, 0);
            onTwo.teleportTo(level, two.x, two.y, two.z, 0, 0);
            onFour.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() - 17.5, 0, 0);
            flier.teleportTo(level, c.getX() + 3.5, c.getY() + 4, c.getZ() + 19.5, 0, 0);
            onSix.teleportTo(level, six.x, six.y, six.z, 0, 0);
        });
        h.runAfterDelay(START, () -> k.forceAttack("elemental_cascade_giant", target));
        // Forced at START, his attack's tick 0 comes on START + 1: circle j strikes on START + 1 + CASCADE_WINDUP + j x 10.
        h.runAfterDelay(START + GiantMoves.CASCADE_WINDUP + 2 * GiantMoves.CASCADE_EVERY,
                () -> AscendantKitTests.standsOnTheHit(h, onTwo.position(), Element.STORM.colour, "island 2's circle, in storm's colour"));
        // The tick before the last circle he is lifted 20 over the floor, where a ground looked for from his height finds none.
        h.runAfterDelay(START + GiantMoves.CASCADE_WINDUP + 3 * GiantMoves.CASCADE_EVERY, () -> k.teleportTo(k.getX(), c.getY() + 20, k.getZ()));
        h.runAfterDelay(START + GiantMoves.CASCADE_WINDUP + 3 * GiantMoves.CASCADE_EVERY + 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.CASCADE_GIANT, onTarget[0], "the target on island 1");
            h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "frost rode on it");
            AscendantKitTests.near(h, AscendantDamage.CASCADE_GIANT, onIslandTwo[0], "the player on island 2");
            AscendantKitTests.near(h, 0, onIslandFour[0], "island 4 is not among the four");
            AscendantKitTests.near(h, 0, onFlier[0], "a flier above the floor's reach");
            AscendantKitTests.near(h, AscendantDamage.CASCADE_GIANT, onIslandSix[0], "the player on island 6");
            // Magma's patch is a steady zone (a Hazard); the circle's own warning is a filling one.
            List<WarningZone> patch = level.getEntitiesOfClass(WarningZone.class, new AABB(onSix.position(), onSix.position()).inflate(24),
                    z -> !z.isRemoved() && z.isSteady() && z.color() == Element.MAGMA.colour && z.telegraph().contains(onSix.position()));
            h.assertFalse(patch.isEmpty(), "magma's patch on the floor at its victim's feet, not looked for from his height (" + k.getY() + ")");
            AscendedMoveTests.struckBy(h, onTwo, true, "the cascade");
            h.succeed();
        });
    }

    /**
     * Off a throne the giant Starfall follows each player near: three waves, 17 each, the flier 4 above struck through the
     * air too. Off a throne it marks every enemy player within 40 of him, so it marks the players of the other tests of
     * its batch beside it too: harmless while each tracker counts only its own knight's hits and no test there reads a
     * hit or a push on a player near it while its waves fall (START + 19 to START + 47, their immunity 10 ticks more); a
     * test added to the batch that does must take a batch of its own. The sky open over the test (skyAccess): the giant
     * hovers above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS, timeoutTicks = 250, skyAccess = true)
    public static void theGiantStarfallFollowsAndFallsThrough(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(3.5, 6, 12.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        int first = START + 1 + GiantMoves.STARFALL_WINDUP; // his attack's tick 0 comes on START + 1: the first wave's tick
        h.runAfterDelay(START, () -> k.forceAttack("starfall_giant", target));
        h.runAfterDelay(first - 1, () -> AscendantKitTests.standsOnTheHit(h, target.position(), Realm.STARS.colour(), "the first wave's circle"));
        h.runAfterDelay(first + 2 * GiantMoves.STARFALL_EVERY + 2, () -> {
            AscendantKitTests.near(h, 3 * AscendantDamage.STARFALL_GIANT, onTarget[0], "three waves on the target");
            AscendantKitTests.near(h, 3 * AscendantDamage.STARFALL_GIANT, onFlier[0], "and on the flier, through the air");
            AscendedMoveTests.struckBy(h, target, true, "the starfall");
            h.succeed();
        });
    }

    /**
     * On a throne, the target on island 1: he blinks over its spot, over the central island, then over island 2, each
     * cutting the line from where he was. A player under a line takes 18 once a line (the target, where the first two
     * meet, twice: 36, within R2); one on island 4, under none, nothing; he ends over island 2's centre, 5 above its floor.
     * The giant flies over the throne at a far origin, not over the template, so the template keeps its ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS, timeoutTicks = 250)
    public static void theGiantBlinksFromIslandToIsland(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_BLINK_GIANT);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer onSecond = AscendantKitTests.victim(h, new Vec3(9.5, 2, 8.5));
        ServerPlayer onThird = AscendantKitTests.victim(h, new Vec3(10.5, 2, 8.5));
        ServerPlayer aside = AscendantKitTests.victim(h, new Vec3(11.5, 2, 8.5));
        AscendantKitTests.target(h, k, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] on2 = TrialArenaMechanicsTests.tracker(h, k, onSecond);
        float[] on3 = TrialArenaMechanicsTests.tracker(h, k, onThird);
        float[] onAside = TrialArenaMechanicsTests.tracker(h, k, aside);
        Vec3 islandTwo = Vec3.atBottomCenterOf(c).add(ZenithArena.islandCentre(2));
        h.runAfterDelay(3, () -> {
            target.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 19.5, 0, 0);     // island 1's centre
            onSecond.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 6.5, 0, 0);    // the central island, under the line from island 1 to C
            Vec3 mid = Vec3.atBottomCenterOf(c).lerp(islandTwo, 0.5);                       // under the line from C to island 2
            onThird.teleportTo(level, mid.x, mid.y, mid.z, 0, 0);
            aside.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() - 17.5, 0, 0);      // island 4
        });
        int first = START + 1 + GiantMoves.BLINK_WINDUP; // his attack's tick 0 comes on START + 1: the first blink's tick
        h.runAfterDelay(START, () -> k.forceAttack("blink_chain_giant", target));
        h.runAfterDelay(first + GiantMoves.BLINK_EVERY - 1, () -> AscendantKitTests.standsOnTheHit(h, onSecond.position(), Realm.ENDER.colour(), "the second line, over the central island"));
        h.runAfterDelay(first + 2 * GiantMoves.BLINK_EVERY + 2, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.BLINK_GIANT, onTarget[0], "the first line ends at the target's spot, where the second begins: two lines, each once");
            AscendantKitTests.near(h, AscendantDamage.BLINK_GIANT, on2[0], "the second line");
            AscendantKitTests.near(h, AscendantDamage.BLINK_GIANT, on3[0], "the third line");
            AscendantKitTests.near(h, 0, onAside[0], "nobody under no line");
            AscendedMoveTests.struckBy(h, onThird, false, "the blink's cut");
            h.assertTrue(k.position().distanceTo(islandTwo.add(0, 5, 0)) < 0.01, "over island 2's centre at the end: " + k.position().subtract(Vec3.atLowerCornerOf(c)));
            h.succeed();
        });
    }

    /**
     * The giant grasp's pull on a player on stone (decision G: a fair margin; LANE-GUIDE trap 10): a pull a tick settles at
     * {@code p f / (1 - f)}, and on land that lies between a walk's push and a sprint's (about 0.1127), so over its 60
     * ticks a walker heading out loses some 0.9 of a block to it and a sprinter gains as much; a flier is drawn toward his
     * body, with a vertical part, and its pull settles at 0.9 of its own sprinting flight (below it). Pure: no knight is
     * made, so the template keeps its ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS)
    public static void theGiantGraspIsFair(GameTestHelper h) {
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        p.setOnGround(true);
        Vec3 body = h.absoluteVec(new Vec3(8.5, 11.5, 4.5)), ground = h.absoluteVec(new Vec3(8.5, 2, 4.5));
        double pull = GiantMoves.graspPull(p, body, ground).length();
        double settled = pull * SafePush.LAND_FRICTION / (1 - SafePush.LAND_FRICTION), ticks = GiantMoves.GRASP_PULL;
        double walk = SafePush.ownPush(p, false), sprint = SafePush.ownPush(p, true);
        h.assertTrue(walk < settled && settled < sprint, "the pull settles at " + settled + ", between a walk's " + walk + " and a sprint's " + sprint);
        h.assertTrue(Math.abs(settled - 0.1127) < 5e-4, "on land the pull settles at about 0.1127: " + settled);
        h.assertTrue((settled - walk) * ticks >= 0.8, "a walker heading out is drawn some " + (settled - walk) * ticks + " in");
        h.assertTrue((sprint - settled) * ticks >= 0.8, "a sprinter gets some " + (sprint - settled) * ticks + " out");
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(14.5, 6, 4.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        flier.setOnGround(false); // in the air (victim stands every player on the ground)
        Vec3 v = GiantMoves.graspPull(flier, body, ground);
        h.assertTrue(v.x < 0 && Math.abs(v.y) > 1e-3, "the flier drawn toward his body, with a vertical part: " + v);
        double air = SafePush.pullFriction(flier), flown = v.length() * air / (1 - air), flight = SafePush.ownPush(flier, true);
        h.assertTrue(flown < flight, "the flier's pull settles at " + flown + ", below its own sprinting flight " + flight);
        h.assertTrue(Math.abs(flown - SafePush.PULL_SHARE * flight) < 1e-4, "at 0.9 of its own sprinting flight: " + flown + " of " + flight);
        h.succeed();
    }

    /**
     * The giant grasp's slash: a player 5 from him and a flier beside his body take 28; one 11 away nothing. The sky open
     * over the test (skyAccess): the giant hovers above the template's ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS, timeoutTicks = 250, skyAccess = true)
    public static void theGiantGraspSlashesUpHisBody(GameTestHelper h) {
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 12.5));
        ServerPlayer inside = AscendantKitTests.victim(h, new Vec3(8.5, 2, 9.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(10.5, 9, 4.5));
        ServerPlayer far = AscendantKitTests.victim(h, new Vec3(8.5, 2, 15.5));
        flier.getAbilities().mayfly = true;
        flier.getAbilities().flying = true;
        flier.onUpdateAbilities();
        flier.setOnGround(false);
        FirstAscendant k = AscendedMoveTests.hovering(h, target);
        float[] onInside = TrialArenaMechanicsTests.tracker(h, k, inside);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        float[] onFar = TrialArenaMechanicsTests.tracker(h, k, far);
        int slash = START + 1 + GiantMoves.GRASP_WINDUP + GiantMoves.GRASP_PULL; // his attack's tick 0 comes on START + 1: the slash's tick
        h.runAfterDelay(START, () -> k.forceAttack("void_grasp_giant", target));
        h.runAfterDelay(START + 1 + GiantMoves.GRASP_WINDUP + 1, () -> h.assertTrue(flier.getDeltaMovement().x < 0, "the flier pulled toward him: " + flier.getDeltaMovement()));
        h.runAfterDelay(slash - 1, () -> AscendantKitTests.standsOnTheHit(h, inside.position(), Realm.VOID.colour(), "the slash's circle"));
        h.runAfterDelay(slash + 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.GRASP_GIANT, onInside[0], "5 from him");
            AscendantKitTests.near(h, AscendantDamage.GRASP_GIANT, onFlier[0], "the flier beside his body");
            AscendantKitTests.near(h, 0, onFar[0], "11 away: outside the circle");
            AscendedMoveTests.struckBy(h, inside, false, "the grasp's slash");
            h.succeed();
        });
    }
}
