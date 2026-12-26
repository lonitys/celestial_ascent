package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.finale.FinaleMotion;
import com.celestialascent.ascendant.finale.GiantMoves;
import com.celestialascent.ascendant.realm.ElementsRealm.Element;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.SafePush;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The giant variants (spec §2.4; decision G). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GiantMoveTests {
    static final String GIANTS = "b3b_giants";
    static final int START = AscendantKitTests.START;

    /**
     * On a throne, the target on island 1, a block toward C and a quarter toward island 2 off its centre: the four
     * circles cover island 1 (frost, at the impact), then the central island, island 2 and island 6 (each 19 from
     * island 1's centre, so in the order of their distance from the target), each its island's radius and half a block
     * more, so a player on an island's outermost half-block ring stands inside its circle. The target takes 24 and
     * frost's slowness, a player on island 2 24 at the third circle (storm) under its standing warning; the storm does
     * not jump on from them to a player 5.5 away across the gap on island 3, who stands in no circle still warned; a
     * player on island 4, beyond the four, nothing; a flier 4 over island 1, above the circle's reach, nothing. A
     * player on island 6 takes the last circle's 24, and magma's burning patch lies on the floor at their feet though
     * he hovers 20 above it then (as over a flying target): never looked for from his height.
     * <p>Then the giant Starfall on the same target: its islands are 1, 0 and 2 (the target's and the two beside it). Each
     * wave marks a circle under each player there (the target, the player on island 2, the flier through the air) and two
     * at random inside each of those islands, and each of the three takes every wave. The players on islands 3, 4 and 6
     * get no circle and take nothing, nor does a flier 30 over island 2, above the stars' 24: no circle under them either.
     * <p>Beside any island the islands nearest it follow the target's own spot, exact ties at random: beside island 1 the
     * central island and its two neighbours, all 19 away, the one toward island 6 taken for a target on that side. The
     * giant flies over the throne at a far origin, not over the template, so the template keeps its ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS, timeoutTicks = 250)
    public static void theCascadeCoversFourIslands(GameTestHelper h) {
        RandomSource random = RandomSource.create(13);
        CoreTests.eq(h, Set.of(0, 2, 6), Set.copyOf(GiantMoves.islandsBeside(1, 3, 0, 19, random)), "beside an outer island: its three nearest, all 19 away");
        CoreTests.eq(h, List.of(6, 0), GiantMoves.islandsBeside(1, 2, -3, 19, random), "a target on island 1 toward island 6's side: island 6 first");
        CoreTests.eq(h, List.of(2, 0), GiantMoves.islandsBeside(1, 2, 3, 19, random), "toward island 2's side: island 2 first");
        CoreTests.eq(h, List.of(0, 2, 6), GiantMoves.islandsBeside(1, 3, 0.25, 18, random), "the target this test puts on island 1, at (0.25, 18) from C: the nearer first");
        Set<List<Integer>> pairs = new HashSet<>();
        for (int n = 0; n < 40; n++) pairs.add(GiantMoves.islandsBeside(1, 2, 0, 19, random));
        h.assertTrue(pairs.size() > 1, "a target at island 1's centre: its three tie, broken at random: " + pairs);
        List<Integer> south = GiantMoves.islandsBeside(0, 3, 0, 5, random), north = GiantMoves.islandsBeside(0, 3, 0, -5, random);
        CoreTests.eq(h, Set.of(1, 2, 6), Set.copyOf(south), "beside the central island, for a target on its south half: island 1 and its neighbours");
        CoreTests.eq(h, 1, south.get(0), "island 1 first, the nearest");
        CoreTests.eq(h, Set.of(3, 4, 5), Set.copyOf(north), "for a target on its north half: island 4 and its neighbours");
        Set<Set<Integer>> drawn = new HashSet<>();
        for (int n = 0; n < 40; n++) drawn.add(Set.copyOf(GiantMoves.islandsBeside(0, 3, 0, 0, random)));
        h.assertTrue(drawn.size() > 1, "a target at C: all six tie, broken at random: " + drawn);
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_CASCADE_GIANT);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer onTwo = AscendantKitTests.victim(h, new Vec3(9.5, 2, 8.5));
        ServerPlayer onFour = AscendantKitTests.victim(h, new Vec3(10.5, 2, 8.5));
        ServerPlayer flier = AscendantKitTests.victim(h, new Vec3(11.5, 2, 8.5));
        ServerPlayer onSix = AscendantKitTests.victim(h, new Vec3(12.5, 2, 8.5));
        ServerPlayer onThree = AscendantKitTests.victim(h, new Vec3(13.5, 2, 8.5));
        ServerPlayer high = AscendantKitTests.victim(h, new Vec3(14.5, 2, 8.5));
        for (ServerPlayer p : List.of(flier, high)) {
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }
        AscendantKitTests.target(h, k, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] onIslandTwo = TrialArenaMechanicsTests.tracker(h, k, onTwo);
        float[] onIslandFour = TrialArenaMechanicsTests.tracker(h, k, onFour);
        float[] onFlier = TrialArenaMechanicsTests.tracker(h, k, flier);
        float[] onIslandSix = TrialArenaMechanicsTests.tracker(h, k, onSix);
        float[] onIslandThree = TrialArenaMechanicsTests.tracker(h, k, onThree);
        float[] onHigh = TrialArenaMechanicsTests.tracker(h, k, high);
        Vec3 floor = Vec3.atBottomCenterOf(c);
        Vec3 two = floor.add(16.45, 0, 3);      // island 2, 6.5 from its centre toward island 3
        Vec3 three = floor.add(16.45, 0, -2.5); // island 3, 7 from its centre: 5.5 from the player on island 2, across the gap
        Vec3 six = floor.add(-16.45, 0, 9.5);   // island 6's centre
        h.runAfterDelay(3, () -> {
            target.teleportTo(level, c.getX() + 0.75, c.getY(), c.getZ() + 18.5, 0, 0); // (0.25, 18) from C: nearer C than island 2, island 2 than 6
            onTwo.teleportTo(level, two.x, two.y, two.z, 0, 0);
            onFour.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() - 17.5, 0, 0);
            flier.teleportTo(level, c.getX() + 3.5, c.getY() + 4, c.getZ() + 19.5, 0, 0);
            onSix.teleportTo(level, six.x, six.y, six.z, 0, 0);
            onThree.teleportTo(level, three.x, three.y, three.z, 0, 0);
            high.teleportTo(level, floor.x + 16.45, c.getY() + 30, floor.z + 9.5, 0, 0); // over island 2's centre
        });
        h.runAfterDelay(START, () -> k.forceAttack("elemental_cascade_giant", target));
        // The central island's circle (the second, tide's): column (9, 0) is that island's outermost, its far side 9.5 from
        // C, so a player on that column's outer half stands in the circle (CASCADE_RIM).
        h.runAfterDelay(START + 2, () -> {
            CoreTests.eq(h, 0, ZenithArena.island(9, 0), "column (9, 0) is the central island's");
            List<WarningZone> central = level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c), z -> !z.isRemoved()
                    && z.shape() == Telegraph.Shape.CIRCLE && Math.hypot(z.telegraph().origin().x - floor.x, z.telegraph().origin().z - floor.z) < 1e-3);
            CoreTests.eq(h, 1, central.size(), "the central island's circle");
            h.assertTrue(central.get(0).telegraph().contains(floor.add(9.45, 0, 0)), "a player on its outermost half-block ring stands in it");
        });
        // Forced at START, his attack's tick 0 comes on START + 1: circle j strikes on START + 1 + CASCADE_WINDUP + j x 10.
        h.runAfterDelay(START + GiantMoves.CASCADE_WINDUP + 2 * GiantMoves.CASCADE_EVERY,
                () -> AscendantKitTests.standsOnTheHit(h, onTwo.position(), Element.STORM.colour, "island 2's circle, in storm's colour"));
        // The tick before the last circle he is lifted 20 over the floor, where a ground looked for from his height finds none.
        h.runAfterDelay(START + GiantMoves.CASCADE_WINDUP + 3 * GiantMoves.CASCADE_EVERY, () -> k.teleportTo(k.getX(), c.getY() + 20, k.getZ()));
        int cascadeDone = START + GiantMoves.CASCADE_WINDUP + 3 * GiantMoves.CASCADE_EVERY + 2;
        h.runAfterDelay(cascadeDone, () -> {
            AscendantKitTests.near(h, AscendantDamage.CASCADE_GIANT, onTarget[0], "the target on island 1");
            h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "frost rode on it");
            AscendantKitTests.near(h, AscendantDamage.CASCADE_GIANT, onIslandTwo[0], "the player on island 2");
            AscendantKitTests.near(h, 0, onIslandThree[0], "no storm jump across the gap to island 3, into no circle still warned");
            AscendantKitTests.near(h, 0, onIslandFour[0], "island 4 is not among the four");
            AscendantKitTests.near(h, 0, onFlier[0], "a flier above the floor's reach");
            AscendantKitTests.near(h, AscendantDamage.CASCADE_GIANT, onIslandSix[0], "the player on island 6");
            // Magma's patch is a steady zone (a Hazard); the circle's own warning is a filling one.
            List<WarningZone> patch = level.getEntitiesOfClass(WarningZone.class, new AABB(onSix.position(), onSix.position()).inflate(24),
                    z -> !z.isRemoved() && z.isSteady() && z.color() == Element.MAGMA.colour && z.telegraph().contains(onSix.position()));
            h.assertFalse(patch.isEmpty(), "magma's patch on the floor at its victim's feet, not looked for from his height (" + k.getY() + ")");
            AscendedMoveTests.struckBy(h, onTwo, true, "the cascade");
            // Then the starfall on the same target; the player on island 6 steps off magma's patch first (its pulses count).
            onSix.teleportTo(level, six.x - 4, six.y, six.z, 0, 0);
            k.forceAttack("starfall_giant", target);
        });
        int first = cascadeDone + 1 + GiantMoves.STARFALL_WINDUP; // the starfall's first wave
        List<ServerPlayer> followed = List.of(target, onTwo, flier);
        float[] before = new float[7];
        h.runAfterDelay(first - 1, () -> {
            AscendantKitTests.standsOnTheHit(h, target.position(), Realm.STARS.colour(), "the starfall's first wave on the target");
            List<WarningZone> stars = level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c),
                    z -> !z.isRemoved() && !z.isSteady() && z.color() == (Realm.STARS.colour() & 0xFFFFFF));
            for (WarningZone z : stars) {
                Vec3 o = z.telegraph().origin();
                boolean underOne = followed.stream().anyMatch(p -> Math.hypot(p.getX() - o.x, p.getZ() - o.z) < 1e-3);
                boolean inside = false;
                for (int i : List.of(1, 0, 2)) {
                    Vec3 ic = floor.add(ZenithArena.islandCentre(i));
                    inside |= Math.hypot(o.x - ic.x, o.z - ic.z) <= ZenithArena.islandRadius(i) - GiantMoves.STARFALL_RADIUS + 1e-6;
                }
                h.assertTrue(underOne || inside, "a starfall circle under a player over its islands or inside island 1, 0 or 2, at " + o.subtract(floor) + " from C");
                h.assertFalse(Math.hypot(high.getX() - o.x, high.getZ() - o.z) < 1e-3, "no circle under the flier above the stars' reach");
            }
            for (int i = 0; i < followed.size(); i++) {
                ServerPlayer p = followed.get(i);
                h.assertTrue(stars.stream().anyMatch(z -> Math.hypot(p.getX() - z.telegraph().origin().x, p.getZ() - z.telegraph().origin().z) < 1e-3),
                        "a circle under followed player " + i);
            }
            CoreTests.eq(h, followed.size() + 3 * GiantMoves.STARFALL_SCATTER, stars.size(), "a circle under each player over its islands, and its scatter on each island");
            // Nothing lands on this tick: what each has taken so far.
            float[] now = {onTarget[0], onIslandTwo[0], onFlier[0], onIslandFour[0], onIslandSix[0], onIslandThree[0], onHigh[0]};
            System.arraycopy(now, 0, before, 0, now.length);
        });
        h.runAfterDelay(first + (GiantMoves.STARFALL_WAVES - 1) * GiantMoves.STARFALL_EVERY + 2, () -> {
            float all = GiantMoves.STARFALL_WAVES * AscendantDamage.STARFALL_GIANT;
            AscendantKitTests.near(h, all, onTarget[0] - before[0], "the starfall: every wave on the target, on island 1");
            AscendantKitTests.near(h, all, onIslandTwo[0] - before[1], "and on the player on island 2, beside it");
            AscendantKitTests.near(h, all, onFlier[0] - before[2], "and on the flier over island 1, through the air");
            AscendantKitTests.near(h, 0, onIslandFour[0] - before[3], "island 4 is not among the starfall's islands");
            AscendantKitTests.near(h, 0, onIslandSix[0] - before[4], "nor is island 6");
            AscendantKitTests.near(h, 0, onIslandThree[0] - before[5], "nor is island 3");
            AscendantKitTests.near(h, 0, onHigh[0], "the flier 30 over island 2, above the stars' reach: never struck");
            AscendedMoveTests.struckBy(h, onTwo, true, "the starfall");
            h.succeed();
        });
    }

    /**
     * Off a throne the giant Starfall follows each player near: three waves, 17 each, each wave's circles marked where the
     * players stand as the wave before falls and warned to its own fall. The target steps 5 blocks aside just after the
     * first wave: the second falls where it was marked, under the target's old spot, and spares them; the third, marked
     * as the second fell, follows them to their new spot. So the target takes two waves, and the flier 4 above, who stays,
     * all three, through the air. Off a throne it marks every enemy player within 40 of him, so it marks the players of
     * the other tests of its batch beside it too: harmless while each tracker counts only its own knight's hits and no
     * test there reads a hit or a push on a player near it while its waves fall (START + 19 to START + 47, their immunity
     * 10 ticks more); a test added to the batch that does must take a batch of its own. The sky open over the test
     * (skyAccess): the giant hovers above the template's ceiling.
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
        int every = GiantMoves.STARFALL_EVERY;
        Vec3 aside = h.absoluteVec(new Vec3(13.5, 2, 12.5)); // 5 from the target's spot: out of a circle of 3 there
        Vec3[] was = new Vec3[1];
        h.runAfterDelay(START, () -> k.forceAttack("starfall_giant", target));
        h.runAfterDelay(first - 1, () -> AscendantKitTests.standsOnTheHit(h, target.position(), Realm.STARS.colour(), "the first wave's circle"));
        h.runAfterDelay(first + 1, () -> {
            was[0] = target.position();
            target.teleportTo(h.getLevel(), aside.x, aside.y, aside.z, 0, 0);
        });
        h.runAfterDelay(first + every - 1, () -> {
            AscendantKitTests.standsOnTheHit(h, was[0], Realm.STARS.colour(), "the second wave's circle, where the target stood as the first fell");
            h.assertFalse(starCircleAt(h, target.position()), "none yet under the target's new spot");
        });
        h.runAfterDelay(first + 2 * every - 1, () -> {
            AscendantKitTests.standsOnTheHit(h, target.position(), Realm.STARS.colour(), "the third wave's circle, under the target's new spot");
            h.assertTrue(starCircleAt(h, target.position()), "the third wave's circle centred under the target: it followed them");
        });
        h.runAfterDelay(first + 2 * every + 2, () -> {
            AscendantKitTests.near(h, (GiantMoves.STARFALL_WAVES - 1) * AscendantDamage.STARFALL_GIANT, onTarget[0],
                    "the first and the third wave on the target: it stepped out of the second's circle");
            AscendantKitTests.near(h, GiantMoves.STARFALL_WAVES * AscendantDamage.STARFALL_GIANT, onFlier[0], "all three on the flier, through the air");
            AscendedMoveTests.struckBy(h, target, true, "the starfall");
            h.succeed();
        });
    }

    /** Whether a starfall circle (a filling warning in the Stars' colour) is centred under {@code at} (flat). */
    private static boolean starCircleAt(GameTestHelper h, Vec3 at) {
        return !h.getLevel().getEntitiesOfClass(WarningZone.class, new AABB(at, at).inflate(24),
                z -> !z.isRemoved() && !z.isSteady() && z.color() == (Realm.STARS.colour() & 0xFFFFFF)
                        && Math.hypot(z.telegraph().origin().x - at.x, z.telegraph().origin().z - at.z) < 1e-3).isEmpty();
    }

    /**
     * On a throne, the target on island 1, a block toward C and a quarter toward island 2 off its centre (so the
     * central island lies nearer them than island 2, and island 2 nearer than island 6): he blinks over its spot, over
     * the central island, then over island 2, each cutting the line from where he was. He is set on his hover spot for
     * the target (8 from it toward C, 5 up) the tick before the attack, where his flight would bring him, so the first
     * line runs from over the seam inside island 1. A player under a line takes 18 once a line (the target, where the
     * first two meet, twice: 36, within R2); one on island 4, under none, nothing; a flier 8 over the second line takes
     * it (each cut's column reaches up his body, 15 over the floor here), so does one beside it whose Nebula dodge is
     * forced to come up (ruling B.19), one 16 over it, above that, nothing; he ends
     * over island 2's centre, 5 above its floor.
     * <p>Then the giant grasp, begun as he hovers over the seam between islands 2 and 3: its centre is not that seam but
     * island 2's floor nearest it, a block inside its edge (its ring drawn there), and its pull runs toward it across the
     * seam for a player standing on the central island's rim (column (8, 4) from C), who already drifts that way at the
     * pull's settled 0.1127. The test plays their client through the whole pull, as LANE-GUIDE trap 10 models
     * it (mock players never move): each tick the speed the server set keeps 0.546 of itself and moves them, and the server
     * judges where they stood three ticks before (a round trip of 150 ms). They are drawn up to the island's edge and stay
     * on it: the floor under their box all along.
     * <p>The giant flies over the throne at a far origin, not over the template, so the template keeps its ceiling.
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
        ServerPlayer low = AscendantKitTests.victim(h, new Vec3(12.5, 2, 8.5));
        ServerPlayer high = AscendantKitTests.victim(h, new Vec3(13.5, 2, 8.5));
        ServerPlayer edge = AscendantKitTests.victim(h, new Vec3(14.5, 2, 8.5));
        ServerPlayer dodger = AscendantKitTests.victim(h, new Vec3(7.5, 2, 8.5));
        for (ServerPlayer p : List.of(low, high, dodger)) {
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }
        AscendantKitTests.target(h, k, target);
        ArmorPowerTests.wearNebula(dodger);
        h.onEachTick(() -> ArmorPowerTests.forceDodge(dodger));
        float[] onDodger = TrialArenaMechanicsTests.tracker(h, k, dodger);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] on2 = TrialArenaMechanicsTests.tracker(h, k, onSecond);
        float[] on3 = TrialArenaMechanicsTests.tracker(h, k, onThird);
        float[] onAside = TrialArenaMechanicsTests.tracker(h, k, aside);
        float[] onLow = TrialArenaMechanicsTests.tracker(h, k, low);
        float[] onHigh = TrialArenaMechanicsTests.tracker(h, k, high);
        Vec3 floor = Vec3.atBottomCenterOf(c), islandTwo = floor.add(ZenithArena.islandCentre(2));
        h.runAfterDelay(3, () -> {
            target.teleportTo(level, c.getX() + 0.75, c.getY(), c.getZ() + 18.5, 0, 0);    // island 1, (0.25, 18) from C
            onSecond.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 6.5, 0, 0);    // the central island, under the line from island 1 to C
            Vec3 mid = floor.lerp(islandTwo, 0.5);                                          // under the line from C to island 2
            onThird.teleportTo(level, mid.x, mid.y, mid.z, 0, 0);
            aside.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() - 17.5, 0, 0);      // island 4
            low.teleportTo(level, c.getX() + 0.5, c.getY() + 8, c.getZ() + 6.5, 0, 0);     // 8 over the second line
            dodger.teleportTo(level, c.getX() + 0.5, c.getY() + 8, c.getZ() + 6.5, 0, 0);  // beside the first flier
            high.teleportTo(level, c.getX() + 0.5, c.getY() + 16, c.getZ() + 6.5, 0, 0);   // 16 over it, above its column
            edge.teleportTo(level, c.getX() + 3.5, c.getY(), c.getZ() - 17.5, 0, 0);       // island 4, until the grasp
        });
        h.runAfterDelay(START - 1, () -> {
            Vec3 at = k.finale().motion().hoverSpot(target);
            k.teleportTo(at.x, at.y, at.z);
        });
        int first = START + 1 + GiantMoves.BLINK_WINDUP; // his attack's tick 0 comes on START + 1: the first blink's tick
        h.runAfterDelay(START, () -> k.forceAttack("blink_chain_giant", target));
        h.runAfterDelay(first + GiantMoves.BLINK_EVERY - 1, () -> AscendantKitTests.standsOnTheHit(h, onSecond.position(), Realm.ENDER.colour(), "the second line, over the central island"));
        long[] graspAt = {-1};
        h.runAfterDelay(first + 2 * GiantMoves.BLINK_EVERY + 2, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.BLINK_GIANT, onTarget[0], "the first line ends at the target's spot, where the second begins: two lines, each once");
            AscendantKitTests.near(h, AscendantDamage.BLINK_GIANT, on2[0], "the second line");
            AscendantKitTests.near(h, AscendantDamage.BLINK_GIANT, on3[0], "the third line");
            AscendantKitTests.near(h, 0, onAside[0], "nobody under no line");
            AscendantKitTests.near(h, AscendantDamage.BLINK_GIANT, onLow[0], "a flier 8 over the second line: its column reaches up his body");
            AscendantKitTests.near(h, 0, onHigh[0], "a flier 16 over the second line, above its column's 15");
            h.assertTrue(onDodger[0] > 0 && ArmorPowerTests.mists(dodger) == 0, "a flier 8 over the line with the Nebula's dodge, its roll forced:"
                    + " the line's zone bars it at any height: " + onDodger[0]);
            AscendedMoveTests.struckBy(h, onThird, false, "the blink's cut");
            h.assertTrue(k.position().distanceTo(islandTwo.add(0, 5, 0)) < 0.01, "over island 2's centre at the end: " + k.position().subtract(Vec3.atLowerCornerOf(c)));
            Vec3 over = floor.add(ZenithArena.islandCentre(2).x, FinaleMotion.HOVER_HEIGHT, 0.5); // over the seam between islands 2 and 3
            k.teleportTo(over.x, over.y, over.z);
            graspAt[0] = h.getTick();
            k.forceAttack("void_grasp_giant", target);
        });
        // The grasp's ticks counted from the forcing one: its attack tick j comes on the test's tick j + 1, its pull on j 14 to 73.
        int lag = 3, setUp = GiantMoves.GRASP_WINDUP, last = GiantMoves.GRASP_WINDUP + GiantMoves.GRASP_PULL;
        double f = SafePush.LAND_FRICTION, settled = GiantMoves.GRASP_LAND_PULL * f / (1 - f);
        Vec3 rim = floor.add(8, 0, 4); // column (8, 4): the central island's, beside the seams (9, 4) and (8, 5)
        Vec3 centre = islandTwo.add(0, 0, -(ZenithArena.OUTER_RADIUS - 1)); // island 2's floor nearest the seam under him
        List<Vec3> client = new ArrayList<>();
        h.onEachTick(() -> {
            if (graspAt[0] < 0) return;
            long t = h.getTick() - graspAt[0];
            if (t < setUp || t > last + 1) return;
            if (t == setUp) {
                CoreTests.eq(h, "void_grasp_giant", k.currentAttack() == null ? null : k.currentAttack().id, "the grasp runs");
                List<WarningZone> ring = level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c),
                        z -> !z.isRemoved() && z.shape() == Telegraph.Shape.RING && z.color() == (Realm.VOID.colour() & 0xFFFFFF));
                CoreTests.eq(h, 1, ring.size(), "the grasp's ring");
                Vec3 o = ring.get(0).telegraph().origin();
                h.assertTrue(Math.hypot(o.x - centre.x, o.z - centre.z) < 0.01, "its centre on island 2's floor nearest the seam under him, not over the seam: "
                        + o.subtract(floor) + " from C, he over " + k.position().subtract(floor));
                Vec3 out = new Vec3(centre.x - rim.x, 0, centre.z - rim.z).normalize();
                client.add(rim);
                edge.setPos(rim.x, rim.y, rim.z);
                edge.setOnGround(true);
                edge.setDeltaMovement(out.scale(settled)); // drifting toward the seam, as the pull's earlier ticks left them
                return;
            }
            if (t == last + 1) {
                Vec3 end = client.get(client.size() - 1).subtract(floor);
                h.assertTrue(end.x > 8.4, "drawn up to the island's edge (the drift alone would stop at 8.1): " + end);
                return;
            }
            Vec3 v = edge.getDeltaMovement(), u = new Vec3(v.x * f, 0, v.z * f); // the drag of its tick, which a mock never takes
            edge.setDeltaMovement(u);
            Vec3 now = client.get(client.size() - 1).add(u); // the client moves by what it was sent
            client.add(now);
            Vec3 judged = client.get(Math.max(0, client.size() - 1 - lag)); // the server sees it a round trip late
            edge.setPos(judged.x, judged.y, judged.z);
            if (!onTheFloor(level, c, now)) h.fail("pulled off the island at the grasp's tick " + t + ", at " + now.subtract(floor) + " from C");
        });
        h.runAfterDelay(first + 2 * GiantMoves.BLINK_EVERY + 2 + last + 3, h::succeed);
    }

    /** Whether a player's box at {@code at} (its feet, 0.6 wide) stands over the throne's floor: a floor block under one of its corners. */
    private static boolean onTheFloor(ServerLevel level, BlockPos c, Vec3 at) {
        for (double dx : new double[]{-0.3, 0.3}) {
            for (double dz : new double[]{-0.3, 0.3}) {
                if (FirstAscendant.zenithFloor(level.getBlockState(BlockPos.containing(at.x + dx, c.getY() - 1, at.z + dz)))) return true;
            }
        }
        return false;
    }

    /** The blink chain's line warnings (filling, in the Ender realm's colour) standing in the throne's box now. */
    private static int lineWarnings(GameTestHelper h, BlockPos c) {
        return h.getLevel().getEntitiesOfClass(WarningZone.class, ZenithArena.box(c),
                z -> !z.isRemoved() && !z.isSteady() && z.shape() == Telegraph.Shape.LINE && z.color() == (Realm.ENDER.colour() & 0xFFFFFF)).size();
    }

    /**
     * On a throne, the target on island 1 where {@link #theGiantBlinksFromIslandToIsland} puts them, his chain over
     * island 1, the central island and island 2 (as there): all three points fit and all three cuts are warned. A block is then put
     * in his body's way at the second point, over C, after its warning. He blinks over island 1 and cuts the first line
     * (the target takes it, under its standing warning); then the chain breaks off there: no blink to the second point and
     * no cut from that point on (a player under the second line and one under the third take nothing), the warnings of
     * both cuts taken away as it breaks, he stays over island 1, his body clear.
     * <p>Then a chain planned with the second point free again and the third already taken: only the cuts to the points he
     * can reach are warned (two) and made (the target 36, where they meet; the player under the second line 18); the third
     * is neither drawn nor made.
     * <p>Last, with his body's place at the first point taken (the chain's first point: no point of it he could reach),
     * no chain starts: its check refuses it, and one forced past the check ends at once, nothing warned, no Shadow Echo
     * charge taken.
     * <p>The giant flies over the throne at a far origin, not over the template, so the template keeps its ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS, timeoutTicks = 250)
    public static void theGiantBlinkBreaksOffAtAPointTakenAfterItsWarning(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_BLINK_BREAK);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        ServerPlayer onSecond = AscendantKitTests.victim(h, new Vec3(9.5, 2, 8.5));
        ServerPlayer onThird = AscendantKitTests.victim(h, new Vec3(10.5, 2, 8.5));
        AscendantKitTests.target(h, k, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        float[] on2 = TrialArenaMechanicsTests.tracker(h, k, onSecond);
        float[] on3 = TrialArenaMechanicsTests.tracker(h, k, onThird);
        Vec3 floor = Vec3.atBottomCenterOf(c), onIslandOne = floor.add(0.25, 0, 18), islandTwo = floor.add(ZenithArena.islandCentre(2));
        // in his body at the second point (over C) and at the third (over island 2): 5 to 14 over the floor there
        BlockPos second = BlockPos.containing(floor.add(0, FinaleMotion.HOVER_HEIGHT + 3, 0));
        BlockPos third = BlockPos.containing(islandTwo.add(0, FinaleMotion.HOVER_HEIGHT + 3, 0));
        h.runAfterDelay(3, () -> {
            target.teleportTo(level, onIslandOne.x, onIslandOne.y, onIslandOne.z, 0, 0); // island 1, (0.25, 18) from C
            onSecond.teleportTo(level, c.getX() + 0.5, c.getY(), c.getZ() + 6.5, 0, 0);    // under the second line, island 1 to C
            Vec3 mid = floor.lerp(islandTwo, 0.5);                                          // under the third, C to island 2
            onThird.teleportTo(level, mid.x, mid.y, mid.z, 0, 0);
        });
        h.runAfterDelay(START - 1, () -> {
            Vec3 at = k.finale().motion().hoverSpot(target);
            k.teleportTo(at.x, at.y, at.z);
        });
        int first = START + 1 + GiantMoves.BLINK_WINDUP; // his attack's tick 0 comes on START + 1: the first blink's tick
        h.runAfterDelay(START, () -> k.forceAttack("blink_chain_giant", target));
        h.runAfterDelay(START + 3, () -> {
            CoreTests.eq(h, 3, lineWarnings(h, c), "all three cuts warned");
            level.setBlockAndUpdate(second, Blocks.STONE.defaultBlockState()); // then the second point is taken
        });
        h.runAfterDelay(first - 1, () -> AscendantKitTests.standsOnTheHit(h, target.position(), Realm.ENDER.colour(), "the first line, the one cut"));
        h.runAfterDelay(first + GiantMoves.BLINK_EVERY, () -> CoreTests.eq(h, 0, lineWarnings(h, c), "the chain broke off: the warnings of the cuts that will not come are gone"));
        int again = first + 2 * GiantMoves.BLINK_EVERY + 2;
        h.runAfterDelay(again, () -> {
            AscendantKitTests.near(h, AscendantDamage.BLINK_GIANT, onTarget[0], "the first line, the one cut");
            AscendantKitTests.near(h, 0, on2[0], "no blink to the point taken: no second line");
            AscendantKitTests.near(h, 0, on3[0], "nor the third, from it");
            h.assertTrue(k.position().distanceTo(onIslandOne.add(0, FinaleMotion.HOVER_HEIGHT, 0)) < 0.01, "he stays over island 1: " + k.position().subtract(floor));
            AscendantKitTests.clearBody(h, k, "over island 1");
            level.setBlockAndUpdate(second, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(third, Blocks.STONE.defaultBlockState()); // taken before the next chain is planned
            Vec3 at = k.finale().motion().hoverSpot(target); // from his hover spot again, as the first
            k.teleportTo(at.x, at.y, at.z);
            k.forceAttack("blink_chain_giant", target);
        });
        h.runAfterDelay(again + 3, () -> CoreTests.eq(h, 2, lineWarnings(h, c), "planned short: only the cuts to the points he can reach are warned"));
        h.runAfterDelay(again + 1 + GiantMoves.BLINK_WINDUP + 2 * GiantMoves.BLINK_EVERY + 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.BLINK_GIANT + 2 * AscendantDamage.BLINK_GIANT, onTarget[0], "the two planned lines meet at the target");
            AscendantKitTests.near(h, AscendantDamage.BLINK_GIANT, on2[0], "the second line, planned and made");
            AscendantKitTests.near(h, 0, on3[0], "the third, to the point taken, neither drawn nor made");
            h.assertTrue(k.position().distanceTo(floor.add(0, FinaleMotion.HOVER_HEIGHT, 0)) < 0.01, "he ends over C, the last point he could reach: " + k.position().subtract(floor));
        });
        // in his body at the first point (over the target's spot on island 1)
        BlockPos firstPoint = BlockPos.containing(onIslandOne.add(0, FinaleMotion.HOVER_HEIGHT + 3, 0));
        int over = again + 1 + GiantMoves.BLINK_WINDUP + GiantMoves.BLINK_ACTIVE + GiantMoves.BLINK_RECOVERY + 2;
        h.runAfterDelay(over, () -> {
            BossAttack chain = k.attack("blink_chain_giant");
            h.assertTrue(k.currentAttack() == null, "the second chain is over");
            level.setBlockAndUpdate(third, Blocks.AIR.defaultBlockState());
            k.setCooldown(chain, 0);
            h.assertTrue(k.canStart(chain, target), "a chain whose first point he fits at may start");
            level.setBlockAndUpdate(firstPoint, Blocks.STONE.defaultBlockState());
            h.assertFalse(k.canStart(chain, target), "no chain where his body fits at none of its points");
            k.finale().chargeShadows(1);
            k.forceAttack(chain, target); // past its check
            h.assertTrue(k.currentAttack() == null, "forced past its check, it ends at once: no idling");
            CoreTests.eq(h, 1, k.finale().shadowCharges(), "no Shadow Echo charge taken");
            CoreTests.eq(h, 0, lineWarnings(h, c), "nothing warned");
            k.setCooldown(chain, 100_000);
            level.setBlockAndUpdate(firstPoint, Blocks.AIR.defaultBlockState());
            h.succeed();
        });
    }

    /**
     * On a throne, the target on island 1 where {@link #theGiantBlinksFromIslandToIsland} puts them, he hovers exactly at
     * the chain's first point as it begins (over the target's spot, 5 up), so its first cut, from where he is to that
     * point, has no length (a warning zone refuses a line shorter than 0.1). That cut's warning is a short line along the
     * chain's next leg through the point (BLINK_HALF to each side of it), so the blow there stands warned through its hit
     * tick: all three cuts are warned, his first blink keeps him where he was, and the target under him takes the first
     * cut and the second, which begins at their spot: 36, each once. He is held at the point until the attack begins (his
     * flight would take him toward his hover spot, 8 toward C), in the forcing callback too. The cut's line itself
     * ({@link GiantMoves#blinkCut}): a valid zone covering the point and the chain beside it, no wider than a cut; one with
     * no direction to take still valid; points farther apart cut from point to point as before.
     * <p>The giant flies over the throne at a far origin, not over the template, so the template keeps its ceiling.
     */
    @GameTest(template = CoreTests.FLOOR, batch = GIANTS, timeoutTicks = 250)
    public static void theGiantBlinkFromItsFirstPointWarnsUnderHim(GameTestHelper h) {
        Vec3 p0 = new Vec3(0.5, 0, 0.5), leg = new Vec3(-20, 0, 0);
        Telegraph inPlace = GiantMoves.blinkCut(p0, p0, leg);
        CoreTests.eq(h, null, inPlace.problem(GiantMoves.BLINK_WINDUP + 1), "a cut of no length: a valid warning zone");
        for (double dx : new double[]{-1.4, 0, 1.4}) {
            h.assertTrue(inPlace.contains(p0.add(dx, 0, 0)), "it covers the point and the chain beside it: " + dx + " in " + inPlace);
        }
        h.assertFalse(inPlace.contains(p0.add(0, 0, 1.6)), "no wider than a cut: " + inPlace);
        CoreTests.eq(h, null, GiantMoves.blinkCut(p0, p0, Vec3.ZERO).problem(GiantMoves.BLINK_WINDUP + 1), "with no direction to take, still valid");
        Telegraph apart = GiantMoves.blinkCut(p0, p0.add(0, 0, 8), leg);
        h.assertTrue(apart.origin().distanceTo(p0) < 1e-9 && Math.abs(apart.length() - 8) < 1e-5, "farther apart, from point to point: " + apart);
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_BLINK_IN_PLACE);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, FirstAscendant.ASCENDED);
        ServerPlayer target = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        AscendantKitTests.target(h, k, target);
        float[] onTarget = TrialArenaMechanicsTests.tracker(h, k, target);
        Vec3 floor = Vec3.atBottomCenterOf(c), onIslandOne = floor.add(0.25, 0, 18), point = onIslandOne.add(0, FinaleMotion.HOVER_HEIGHT, 0);
        h.runAfterDelay(3, () -> target.teleportTo(level, onIslandOne.x, onIslandOne.y, onIslandOne.z, 0, 0)); // island 1, (0.25, 18) from C
        Runnable hold = () -> {
            k.teleportTo(point.x, point.y, point.z);
            k.setDeltaMovement(Vec3.ZERO);
        };
        h.onEachTick(() -> {
            if (h.getTick() >= START - 2 && h.getTick() <= START) hold.run();
        });
        int first = START + 1 + GiantMoves.BLINK_WINDUP; // his attack's tick 0 comes on START + 1: the first blink's tick
        h.runAfterDelay(START, () -> {
            AiRuleTests.idle(k);
            hold.run();
            k.forceAttack("blink_chain_giant", target);
        });
        h.runAfterDelay(START + 3, () -> {
            CoreTests.eq(h, "blink_chain_giant", k.currentAttack() == null ? null : k.currentAttack().id, "the chain runs");
            CoreTests.eq(h, 3, lineWarnings(h, c), "all three cuts warned, the first too");
        });
        h.runAfterDelay(first - 1, () -> AscendantKitTests.standsOnTheHit(h, target.position(), Realm.ENDER.colour(), "the first cut, under him"));
        h.runAfterDelay(first + 1, () -> h.assertTrue(k.position().distanceTo(point) < 1e-6,
                "the first point is where he hovered: a cut of no length, " + k.position().subtract(point)));
        h.runAfterDelay(first + GiantMoves.BLINK_EVERY + 2, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.BLINK_GIANT, onTarget[0], "the first cut and the second, which begins at the target's spot: each once");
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
     * The giant grasp's slash: a player 5 from him and a flier beside his body take 28; one 11 away nothing. Its pull draws
     * the flier toward his body and the player 11 away along the floor toward its centre (across only). Off a throne its
     * circle is not drawn over the gaps (Telegraph.throughGaps): its column reaches the usual 3 under the floor. The sky
     * open over the test (skyAccess): the giant hovers above the template's ceiling.
     * <p>Off a throne its pull reaches every player standing within 20 of its centre and every flier within 20 of his
     * body, the players of the other tests of its batch beside it too, from START + 15 to START + 74 (attack ticks 14 to
     * 73): harmless while no test there reads a push or a velocity of a player near it in that window (the starfall's
     * test reads damage only, the throne tests stand far off); a test added to the batch that does must take a batch of
     * its own.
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
        h.runAfterDelay(START + 1 + GiantMoves.GRASP_WINDUP + 1, () -> {
            h.assertTrue(flier.getDeltaMovement().x < 0, "the flier pulled toward him: " + flier.getDeltaMovement());
            Vec3 v = far.getDeltaMovement();
            h.assertTrue(v.z < 0 && Math.abs(v.x) < 1e-9 && v.y == 0, "the player 11 away pulled along the floor toward the centre: " + v);
        });
        h.runAfterDelay(slash - 1, () -> h.assertFalse(AscendantKitTests.standsOnTheHit(h, inside.position(), Realm.VOID.colour(), "the slash's circle")
                .isThroughGaps(), "off a throne the slash's circle is not drawn over the gaps: its column reaches the usual 3 under it"));
        h.runAfterDelay(slash + 2, () -> {
            AscendantKitTests.near(h, AscendantDamage.GRASP_GIANT, onInside[0], "5 from him");
            AscendantKitTests.near(h, AscendantDamage.GRASP_GIANT, onFlier[0], "the flier beside his body");
            AscendantKitTests.near(h, 0, onFar[0], "11 away: outside the circle");
            AscendedMoveTests.struckBy(h, inside, false, "the grasp's slash");
            h.succeed();
        });
    }
}
