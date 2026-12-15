package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.GiantMoves;
import com.celestialascent.ascendant.realm.ElementsRealm.Element;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.zenith.Realm;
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
}
