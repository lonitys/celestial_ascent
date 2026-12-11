package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.Constellation;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.ElementsRealm.Element;
import com.celestialascent.ascendant.realm.EnderRealm;
import com.celestialascent.ascendant.realm.StarsRealm;
import com.celestialascent.ascendant.realm.VoidRealm;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithLampBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * B3a Task 20 (decision L): one arena proof per realm on the placed throne, each with a player answering the mechanic,
 * and a skipped realm leaving nothing behind (decision E4b). No proof has a player strike him, so his riposte never
 * refuses a blow here; every knight's realm is held through its setup ({@link AscendantKitTests#knightOnThrone}), so no
 * echoes come (Task 15), and the two proofs that need his realm's own clock let it go just after the setup
 * ({@link #letGo}).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaProofTests {
    private ArenaProofTests() {}

    static final String PROOFS = "b3a_proofs";
    private static final int START = AscendantKitTests.START;
    /**
     * The tick a held realm is let go on ({@link #letGo}), its clock set to {@code LET_GO - 1}: from then on his AI step
     * on tick T reads T - 1, as if the clock had run from a setup on tick 1 (EnderRealmTests.pinClock).
     */
    private static final int LET_GO = 3;

    // ------------------------------------------------------------------ helpers (Task 21 uses lit)

    /** The floor point at (dx, dz) from the middle of C's block. */
    static Vec3 at(BlockPos c, double dx, double dz) {
        return new Vec3(c.getX() + 0.5 + dx, c.getY(), c.getZ() + 0.5 + dz);
    }

    /** A sturdy (100 health) survival player standing still on the throne at (dx, dz) from C; removed when the test ends. */
    static ServerPlayer standing(GameTestHelper h, BlockPos c, double dx, double dz) {
        ServerPlayer p = TrialTestKit.player(h, at(c, dx, dz));
        TrialArenaMechanicsTests.sturdy(p);
        TrialArenaMechanicsTests.stand(p);
        return p;
    }

    /** The player's step to {@code to} (no client walks a mock player: a teleport), standing still there. */
    static void step(GameTestHelper h, ServerPlayer p, Vec3 to) {
        p.teleportTo(h.getLevel(), to.x, to.y, to.z, p.getYRot(), p.getXRot());
        TrialArenaMechanicsTests.stand(p);
    }

    /** Whether the throne's gate lamp of that realm (throne centre C) is lit. */
    static boolean lit(ServerLevel level, BlockPos c, Realm r) {
        BlockState s = level.getBlockState(c.offset(ZenithArena.lamp(r)));
        return s.hasProperty(ZenithLampBlock.LIT) && s.getValue(ZenithLampBlock.LIT);
    }

    /** The knight back on his home C, then his attack {@code id} on {@code target} at once. */
    private static void fromHome(FirstAscendant k, BlockPos c, String id, ServerPlayer target) {
        k.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
        k.forceAttack(id, target);
    }

    /**
     * His realm, held through its setup (knightOnThrone: so it brings no echoes), let go on tick {@link #LET_GO} with its
     * clock set as if it had run from a setup on tick 1: its signature then comes on his own clock, each beat on the tick
     * after its realm tick. Asserts first that the realm of {@code phase} stands by then.
     */
    private static void letGo(GameTestHelper h, FirstAscendant k, int phase) {
        h.runAfterDelay(LET_GO, () -> {
            CoreTests.eq(h, phase, k.realmUp(), "the realm stands by tick " + LET_GO);
            k.realmClock(LET_GO - 1);
            k.quiet(false);
        });
    }

    /** A spot 4 to 16 blocks from {@code middle} (scanning outward, 10 degrees a step) whose 3 x 3 blocks round it lie outside every zone; else null. */
    static @Nullable Vec3 gap(List<Telegraph> zones, Vec3 middle) {
        for (int r = 4; r <= 16; r++) {
            for (int deg = 0; deg < 360; deg += 10) {
                double t = Math.toRadians(deg);
                Vec3 s = middle.add(Math.sin(t) * r, 0, Math.cos(t) * r);
                if (clearOf(zones, s)) return s;
            }
        }
        return null;
    }

    private static boolean clearOf(List<Telegraph> zones, Vec3 s) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Vec3 q = s.add(dx, 0, dz);
                for (Telegraph z : zones) if (z.contains(q)) return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ the proofs

    /**
     * The Elements realm, storm (spec §2.2 phase 1): his lunge hits a, and the blade's storm jumps to b, 3 blocks from a, at
     * half damage. b spreads out to 9 blocks from a; the next lunge's storm finds nobody within 6 to jump to.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 300)
    public static void spreadingBeatsTheStormBlade(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_STORM);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 0);
        ServerPlayer a = standing(h, c, 0, 8);   // on the lunge's line from C
        ServerPlayer b = standing(h, c, 3, 8);   // 3 off the line: the lunge misses b, the storm does not
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        float jump = AscendantDamage.stormJump(AscendantDamage.LUNGE);
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 0, k.realmUp(), "the Elements realm stands");
            k.forceElement(Element.STORM);
            fromHome(k, c, "ascendant_lunge", a);
        });
        h.runAfterDelay(START + 45, () -> {
            AscendantKitTests.near(h, AscendantDamage.LUNGE, onA[0], "a on the lunge's line");
            AscendantKitTests.near(h, jump, onB[0], "b, 3 blocks from a: the storm jumped at half");
            step(h, b, at(c, 9, 8)); // b spreads out: 9 blocks from a
            k.forceElement(Element.STORM);
            fromHome(k, c, "ascendant_lunge", a);
        });
        h.runAfterDelay(START + 90, () -> {
            CoreTests.eq(h, Element.STORM, k.element(), "the blade still carries the storm");
            AscendantKitTests.near(h, 2 * AscendantDamage.LUNGE, onA[0], "a hit again");
            AscendantKitTests.near(h, jump, onB[0], "b, spread out: the storm found nobody");
            h.succeed();
        });
    }

    /**
     * The Ender realm (spec §2.2 phase 2): the player breaks both end rods of pylon 1 and one of pylon 0 with their own
     * blows. Pylon 0, one rod left, still fires at them; pylon 1 falls silent; pylon 0 fires again (they were in reach all
     * along), and the broken rods stay broken through the realm's upkeep. p stands in the open from both pylons (no pillar
     * on either line). Realm ticks: pylon 0 fires at 40 and 200, pylon 1 at 120; each beam strikes 30 ticks after it fires;
     * the afterglow lasts 40. Let go on its clock ({@link #letGo}), each beat comes on the tick after its realm tick.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 300)
    public static void breakingBothRodsSilencesAPylon(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_RODS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        letGo(h, k, 1); // the pylons fire on his clock
        ServerPlayer p = standing(h, c, 6, 8);
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        float[] base = {0};
        List<BlockPos> broken = new ArrayList<>();
        h.runAfterDelay(30, () -> {
            CoreTests.eq(h, 2, k.rods(0).size(), "pylon 0 carries two rods");
            CoreTests.eq(h, 2, k.rods(1).size(), "pylon 1 carries two rods");
            for (BlockPos rod : List.copyOf(k.rods(1))) {
                h.assertTrue(p.gameMode.destroyBlock(rod), "p breaks pylon 1's rod at " + rod);
                broken.add(rod);
            }
            BlockPos rod0 = k.rods(0).get(0);
            h.assertTrue(p.gameMode.destroyBlock(rod0), "p breaks one of pylon 0's rods");
            broken.add(rod0);
            CoreTests.eq(h, 0, k.rods(1).size(), "pylon 1 has no rod left");
            CoreTests.eq(h, 1, k.rods(0).size(), "pylon 0 keeps one");
        });
        h.runAfterDelay(120, () -> {
            base[0] = onP[0];
            h.assertTrue(base[0] >= AscendantDamage.BEAM, "pylon 0, one rod left, still fired: " + base[0]);
        });
        h.runAfterDelay(195, () -> AscendantKitTests.near(h, base[0], onP[0], "pylon 1, both rods broken, fired nothing"));
        h.runAfterDelay(250, () -> {
            h.assertTrue(onP[0] >= base[0] + AscendantDamage.BEAM, "pylon 0 fires on: p was in reach all along (" + onP[0] + ")");
            CoreTests.eq(h, 0, k.rods(1).size(), "pylon 1's rods stayed broken through the upkeep");
            CoreTests.eq(h, 1, k.rods(0).size(), "pylon 0's broken rod stayed broken");
            for (BlockPos rod : broken) h.assertTrue(level.getBlockState(rod).isAir(), "no rod came back at " + rod);
            h.succeed();
        });
    }

    /**
     * The Stars realm (spec §2.2 phase 3): his first constellation is drawn on his own clock (60 ticks in, warned 60). While
     * it is warned, a steps into a gap between its lines (the first constellation is a bare loop of 6 lines: its gap is
     * the loop's inside) and b onto its innermost star; at the ignition the star strikes b and the gap spares a. Let go on
     * its clock ({@link #letGo}): drawn on tick 61, ignited on tick 121.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 300)
    public static void theGapsOfAConstellationAreSafe(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_GAPS);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 2);
        letGo(h, k, 2); // the constellations come on his clock
        ServerPlayer a = standing(h, c, -3, 3);
        ServerPlayer b = standing(h, c, 3, 3);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(StarsRealm.CONSTELLATION_FIRST - 10, () -> h.assertTrue(k.lastConstellation() == null, "none drawn before its time"));
        h.runAfterDelay(StarsRealm.CONSTELLATION_FIRST + 10, () -> {
            Constellation drawn = k.lastConstellation();
            h.assertTrue(drawn != null, "the first constellation is drawn 60 ticks into the realm");
            Vec3 middle = Vec3.atBottomCenterOf(c);
            List<Telegraph> zones = drawn.zones(middle);
            Vec3 gap = gap(zones, middle);
            h.assertTrue(gap != null, "the constellation leaves a gap within 16 blocks");
            Vec3 star = drawn.stars().stream().min(Comparator.comparingDouble(Vec3::horizontalDistance)).map(middle::add).orElseThrow();
            step(h, a, gap);
            step(h, b, star);
        });
        h.runAfterDelay(StarsRealm.CONSTELLATION_FIRST + StarsRealm.CONSTELLATION_WARNING + 10, () -> {
            AscendantKitTests.near(h, 0, onA[0], "a in a gap: nothing");
            AscendantKitTests.near(h, AscendantDamage.CONSTELLATION, onB[0], "b on a star: struck (22)");
            h.succeed();
        });
    }

    /**
     * The Void realm (spec §2.2 phase 4, decision E5): Verdict lands on t; its ring wave hits a and b, each 5 blocks from t.
     * b moves away before the shadow, a stands still; 40 ticks later the ring's shadow hits a again and misses b. The slam
     * leaves no shadow. His realm is held (knightOnThrone), so no hole pattern opens meanwhile.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 300)
    public static void theShadowHitsTheStillAndMissesTheMoving(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_SHADOW);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 3);
        ServerPlayer t = standing(h, c, 0, 6);
        ServerPlayer a = standing(h, c, 0, 11);
        ServerPlayer b = standing(h, c, -5, 6);
        float[] onT = TrialArenaMechanicsTests.tracker(h, k, t);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> {
            CoreTests.eq(h, 3, k.realmUp(), "the Void realm stands");
            fromHome(k, c, "verdict", t);
        });
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + 4, () -> {
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onT[0], "t under the slam");
            AscendantKitTests.near(h, AscendantDamage.VERDICT_RING, onA[0], "a in the ring wave");
            AscendantKitTests.near(h, AscendantDamage.VERDICT_RING, onB[0], "b in the ring wave");
            step(h, b, at(c, -14, 6)); // b moves out of the ring's shadow; a stands still
        });
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + VoidRealm.SHADOW_DELAY + 6, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.VERDICT_RING, onA[0], "a stood still: the shadow struck again");
            AscendantKitTests.near(h, AscendantDamage.VERDICT_RING, onB[0], "b moved: the shadow missed");
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onT[0], "the slam leaves no shadow (the ring wave only)");
            CoreTests.eq(h, List.of(), k.arena().positions(FirstAscendant.TAG_HOLES), "no hole opened under anyone");
            h.succeed();
        });
    }

    /**
     * Decision E4b on the placed throne: one blow from the Elements realm to 50 % crosses three thresholds. The Elements
     * quarters go at the TRANSITION's start; after it the Void realm stands, and nothing of the two skipped realms was ever
     * placed: no pillar, no pylon or rod, no star glass, no edit under their tags, their lamps dark. The Elements quarters
     * spread over REALM_SPREAD_TICKS from his first tick, the Void realm's cracks over as many after the TRANSITION.
     */
    @GameTest(template = CoreTests.FLOOR, batch = PROOFS, timeoutTicks = 300)
    public static void aSkippedRealmLeavesNothingBehind(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_PROOF_SKIP);
        BlockPos south = c.offset(0, -1, 14), glass = c.offset(3, -1, 10), crack = c.offset(0, -1, 25);
        BlockState[] before = {level.getBlockState(south), level.getBlockState(glass)};
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 0);
        int risen = 5 + FirstAscendant.REALM_SPREAD_TICKS; // his first tick sets the realm up; the spread done, with a margin
        int gone = risen + 4;
        h.runAfterDelay(risen, () -> {
            CoreTests.eq(h, List.of(0), k.realmLog(), "the Elements realm stands");
            h.assertTrue(level.getBlockState(south).is(Blocks.PACKED_ICE), "its frost quarter, not " + level.getBlockState(south));
            k.setHealth(k.getMaxHealth() * 0.50f);
        });
        h.runAfterDelay(gone, () -> {
            CoreTests.eq(h, 3, k.phase(), "three thresholds at once: stage 4");
            CoreTests.eq(h, -1, k.realmUp(), "the Elements realm is gone at the TRANSITION's start");
            CoreTests.eq(h, before[0], level.getBlockState(south), "its quarter restored");
            h.assertFalse(lit(level, c, Realm.ELEMENTS), "its lamp dark");
        });
        h.runAfterDelay(gone + 80 + FirstAscendant.REALM_SPREAD_TICKS, () -> {
            CoreTests.eq(h, List.of(0, 3), k.realmLog(), "then the Void realm; the Ender and Stars realms never stood");
            h.assertTrue(level.getBlockState(crack).is(Blocks.CRACKED_DEEPSLATE_TILES), "the Void realm's ring cracked, not " + level.getBlockState(crack));
            CoreTests.eq(h, before[1], level.getBlockState(glass), "no star glass");
            for (int[] s : EnderRealm.PILLARS) h.assertTrue(level.getBlockState(c.offset(s[0], 0, s[1])).isAir(), "no pillar at " + s[0] + "," + s[1]);
            for (int[] p : EnderRealm.PYLONS) {
                for (int y = 0; y <= EnderRealm.PYLON_HEIGHT + 1; y++) {
                    h.assertTrue(level.getBlockState(c.offset(p[0], y, p[1])).isAir(), "no pylon or rod at " + p[0] + "," + p[1] + " row " + y);
                }
            }
            for (String tag : List.of(FirstAscendant.TAG_ELEMENTS, FirstAscendant.TAG_PILLARS, FirstAscendant.TAG_STARS,
                    FirstAscendant.pylonTag(0), FirstAscendant.pylonTag(1), FirstAscendant.rodTag(0), FirstAscendant.rodTag(1))) {
                CoreTests.eq(h, List.of(), k.arena().positions(tag), "no edit left under " + tag);
            }
            for (Realm r : List.of(Realm.ELEMENTS, Realm.ENDER, Realm.STARS)) h.assertFalse(lit(level, c, r), r + "'s lamp dark");
            h.assertTrue(lit(level, c, Realm.VOID), "the Void lamp lit");
            h.succeed();
        });
    }
}
