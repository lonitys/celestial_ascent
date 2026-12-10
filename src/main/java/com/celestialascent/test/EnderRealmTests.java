package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithLampBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** B3a Task 12: the Ender realm (spec §2.2 phase 2; decisions E7, E8), and its amendment. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class EnderRealmTests {
    static final String ENDER = "b3a_ender";
    private static final int START = AscendantKitTests.START;
    /** The four columns of a pillar, from its north-west corner. */
    private static final int[][] COLUMNS = {{0, 0}, {1, 0}, {0, 1}, {1, 1}};

    /** A sturdy survival player standing still at C + (dx, 0, dz), on the throne's floor; removed when the test ends. */
    private static ServerPlayer onThrone(GameTestHelper h, BlockPos c, double dx, double dz) {
        ServerPlayer p = TrialTestKit.player(h, new Vec3(c.getX() + dx, c.getY(), c.getZ() + dz));
        TrialArenaMechanicsTests.sturdy(p);
        TrialArenaMechanicsTests.stand(p);
        return p;
    }

    /**
     * On a placed throne the four pillars and the two pylons rise, every block of them, each pylon with its two end rods,
     * the Ender lamp lights and the pylons' hint reaches a player near. The amendment: the pillars and the pylons' bodies
     * are fixed edits (TAG_PILLARS, pylonTag), the rods plain (rodTag), so a survival player's break of a pillar block or a
     * pylon block is refused and that of a rod let through (the pylon keeps its other rod); the fall rescue never lands on
     * a pillar, even searched from a pillar's own top (its nearest candidate). Let go at BEAM_FIRST, pylon 0 fires on his
     * clock: its warning, then 20 to the player in the open, the real pylon's own column not in the ray's way. At the next
     * stage change (a fresh beam warned just before it) every block of them is restored, no edit of his is left, no zone
     * of the realm either (the afterglow, the fresh warning whose hit never comes), and the lamp goes dark.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void pylonsAndPillarsRise(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_ENDER);
        ServerPlayer p = onThrone(h, c, 6.5, 8.5); // in the open, a clear line to pylon 0 (east), past every pillar
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        int risen = 5 + FirstAscendant.ENDER_RISE_TICKS; // his first tick sets the realm up; the rods last, with a margin
        h.runAfterDelay(risen, () -> {
            CoreTests.eq(h, 1, k.realmUp(), "the Ender realm stands");
            for (int[] s : FirstAscendant.PILLARS) {
                for (int[] d : COLUMNS) {
                    for (int y = 0; y < s[2]; y++) {
                        BlockPos at = c.offset(s[0] + d[0], y, s[1] + d[1]);
                        h.assertTrue(level.getBlockState(at).is(Blocks.PURPUR_PILLAR), "pillar block at C + " + at.subtract(c) + ": " + level.getBlockState(at));
                    }
                    h.assertTrue(level.getBlockState(c.offset(s[0] + d[0], s[2], s[1] + d[1])).isAir(), "a pillar " + s[2] + " high at " + s[0] + "," + s[1]);
                }
            }
            for (int q = 0; q < FirstAscendant.PYLON_COUNT; q++) {
                BlockPos base = c.offset(FirstAscendant.PYLONS[q][0], 0, FirstAscendant.PYLONS[q][1]);
                for (int y = 0; y < FirstAscendant.PYLON_HEIGHT; y++) h.assertTrue(level.getBlockState(base.above(y)).is(Blocks.PURPUR_BLOCK), "pylon " + q + " row " + y);
                CoreTests.eq(h, 2, k.rods(q).size(), "pylon " + q + " carries two rods");
                h.assertTrue(level.getBlockState(base.above(FirstAscendant.PYLON_HEIGHT)).is(Blocks.END_ROD)
                        && level.getBlockState(base.above(FirstAscendant.PYLON_HEIGHT + 1)).is(Blocks.END_ROD), "pylon " + q + "'s rods on its top");
            }
            h.assertTrue(level.getBlockState(c.offset(ZenithArena.lamp(Realm.ENDER))).getValue(ZenithLampBlock.LIT), "the Ender lamp is lit");
            h.assertTrue(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.hint.ender_pylons"), "the pylons' hint reached the player");

            // The cover is fixed, the rods are not (the amendment).
            BlockPos pillar = c.offset(FirstAscendant.PILLARS[0][0], 1, FirstAscendant.PILLARS[0][1]);
            BlockPos pylon = c.offset(FirstAscendant.PYLONS[0][0], 1, FirstAscendant.PYLONS[0][1]);
            CoreTests.eq(h, FirstAscendant.TAG_PILLARS, k.arena().standingTag(pillar), "a pillar block's tag");
            CoreTests.eq(h, FirstAscendant.pylonTag(0), k.arena().standingTag(pylon), "a pylon block's tag");
            CoreTests.eq(h, FirstAscendant.rodTag(1), k.arena().standingTag(k.rods(1).get(0)), "a rod's tag");
            h.assertFalse(p.gameMode.destroyBlock(pillar), "the survival player breaks no pillar block");
            h.assertFalse(p.gameMode.destroyBlock(pylon), "nor a pylon block");
            h.assertTrue(level.getBlockState(pillar).is(Blocks.PURPUR_PILLAR) && level.getBlockState(pylon).is(Blocks.PURPUR_BLOCK), "both still stand");
            BlockPos rod = k.rods(1).get(0);
            h.assertTrue(p.gameMode.destroyBlock(rod), "the survival player breaks a rod of pylon 1: let through");
            h.assertTrue(level.getBlockState(rod).isAir(), "the rod is gone");
            CoreTests.eq(h, 1, k.rods(1).size(), "pylon 1 keeps its other rod");
            h.assertTrue(ArenaEdits.isFixed(FirstAscendant.TAG_PILLARS) && ArenaEdits.isFixed(FirstAscendant.pylonTag(0))
                    && ArenaEdits.isFixed(FirstAscendant.pylonTag(1)), "the pillars and both pylons' bodies are fixed");
            h.assertFalse(ArenaEdits.isFixed(FirstAscendant.rodTag(0)) || ArenaEdits.isFixed(FirstAscendant.rodTag(1)), "the rods are not");

            // The fall rescue never lands on a pillar (the amendment): not from C, nor searched from a pillar's own top.
            CoreTests.eq(h, Vec3.atBottomCenterOf(c), ZenithArena.safeFloor(level, c), "from C the rescue lands on C");
            for (int[] s : FirstAscendant.PILLARS) {
                Vec3 spot = ZenithArena.safeFloor(level, c.offset(s[0], s[2], s[1]));
                BlockState under = spot == null ? Blocks.AIR.defaultBlockState() : level.getBlockState(BlockPos.containing(spot).below());
                h.assertFalse(under.is(Blocks.PURPUR_PILLAR) || under.is(Blocks.PURPUR_BLOCK),
                        "searched from the top of the pillar at " + s[0] + "," + s[1] + " the rescue lands on a block he raised: " + spot);
            }
        });
        int fire = 41; // the clock at BEAM_FIRST - 1 on tick 40: his AI step on tick 41 reads BEAM_FIRST, and pylon 0 fires
        h.runAfterDelay(fire - 1, () -> {
            k.realmClock(FirstAscendant.BEAM_FIRST - 1);
            k.quiet(false);
        });
        h.runAfterDelay(fire + FirstAscendant.BEAM_WARNING - 2, () -> AscendantKitTests.near(h, 0, onP[0], "nothing during the warning"));
        h.runAfterDelay(fire + FirstAscendant.BEAM_WARNING + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.BEAM, onP[0], "pylon 0's beam on his clock, once");
            h.assertFalse(level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c)).isEmpty(), "the beam's afterglow lies on its line");
            k.quiet(true);
            Vec3 from = Vec3.atBottomCenterOf(c.offset(FirstAscendant.PYLONS[0][0], 0, FirstAscendant.PYLONS[0][1]));
            k.beam(from, new Vec3(p.getX() - from.x, 0, p.getZ() - from.z).normalize()); // a fresh warning, its hit still to come
            k.setHealth(k.getMaxHealth() * 0.65f);
        });
        h.runAfterDelay(fire + FirstAscendant.BEAM_WARNING + 7, () -> {
            CoreTests.eq(h, 2, k.phase(), "stage 3 began");
            CoreTests.eq(h, -1, k.realmUp(), "torn down at the TRANSITION's start");
            for (int[] s : FirstAscendant.PILLARS) {
                for (int[] d : COLUMNS) {
                    for (int y = 0; y < s[2]; y++) h.assertTrue(level.getBlockState(c.offset(s[0] + d[0], y, s[1] + d[1])).isAir(), "pillar gone at " + s[0] + "," + s[1] + " row " + y);
                }
            }
            for (int q = 0; q < FirstAscendant.PYLON_COUNT; q++) {
                BlockPos base = c.offset(FirstAscendant.PYLONS[q][0], 0, FirstAscendant.PYLONS[q][1]);
                for (int y = 0; y < FirstAscendant.PYLON_HEIGHT + 2; y++) h.assertTrue(level.getBlockState(base.above(y)).isAir(), "pylon " + q + " and its rods gone, row " + y);
            }
            CoreTests.eq(h, 0, k.arena().count(), "no edit of his left behind");
            CoreTests.eq(h, List.of(), level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c)),
                    "no zone of his realm left: the afterglow and the fresh beam's warning went with it");
            h.assertFalse(level.getBlockState(c.offset(ZenithArena.lamp(Realm.ENDER))).getValue(ZenithLampBlock.LIT), "the Ender lamp went dark");
            h.succeed();
        });
    }

    /** A beam: warned 30 ticks, then 20 to a player in the open on its line; one behind a pillar takes nothing. */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void beamHitsInTheOpenAndPillarsBlockIt(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 1);
        for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(6, y, 4), Blocks.STONE);
        ServerPlayer open = AscendantKitTests.victim(h, new Vec3(4.5, 2, 4.5));
        ServerPlayer behind = AscendantKitTests.victim(h, new Vec3(10.5, 2, 4.5));
        float[] onOpen = TrialArenaMechanicsTests.tracker(h, k, open);
        float[] onBehind = TrialArenaMechanicsTests.tracker(h, k, behind);
        h.runAfterDelay(START, () -> k.beam(h.absoluteVec(new Vec3(2.5, 2, 4.5)), new Vec3(1, 0, 0)));
        h.runAfterDelay(START + FirstAscendant.BEAM_WARNING - 2, () -> AscendantKitTests.near(h, 0, onOpen[0], "nothing during the warning"));
        h.runAfterDelay(START + FirstAscendant.BEAM_WARNING + 3, () -> {
            AscendantKitTests.near(h, AscendantDamage.BEAM, onOpen[0], "the beam in the open");
            AscendantKitTests.near(h, 0, onBehind[0], "the pillar blocks it");
            h.succeed();
        });
    }

    /**
     * Blink Chain: he blinks through three marked points; a player at the first point is cut by the two lines meeting
     * there, each once (10 ticks apart: past the player's damage immunity), and he ends at the third point, his body clear.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void blinkChainCutsEachLineOnce(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // only his blinks move him
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 8.5));
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("blink_chain", p));
        h.runAfterDelay(START + 70, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.BLINK, dealt[0], "the line to the first point and the line from it");
            h.assertTrue(k.position().distanceTo(p.position()) > 4, "he blinked on through: " + h.relativeVec(k.position()));
            AscendantKitTests.clearBody(h, k, "at the chain's last point");
            h.succeed();
        });
    }

    /** Imperial Lance: three rings pulse round its spot; a player at the spot and one 4 blocks off each take one ring (16). */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void imperialLancePulsesThreeRings(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 1);
        ServerPlayer a = AscendantKitTests.victim(h, new Vec3(8.5, 2, 6.5));
        ServerPlayer b = AscendantKitTests.victim(h, new Vec3(8.5, 2, 2.5));
        AscendantKitTests.target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> k.forceAttack("imperial_lance", a));
        h.runAfterDelay(START + 70, () -> {
            AscendantKitTests.near(h, AscendantDamage.LANCE, onA[0], "the first ring at the spot");
            AscendantKitTests.near(h, AscendantDamage.LANCE, onB[0], "the second ring, 4 blocks off");
            h.succeed();
        });
    }

    /**
     * The realm's moves only in its phase; the pillars inside the platform, the pylons on its rim, none on a gate. What he
     * raises never changes in place (TrialEvents.editGuarded's rule: no tool's change, no wax).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER)
    public static void enderMovesAndPlacesOnlyInTheirRealm(GameTestHelper h) {
        FirstAscendant k = com.celestialascent.ascendant.Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (String id : FirstAscendant.ENDER_MOVES) {
            for (int p = 0; p <= 4; p++) CoreTests.eq(h, p == 1, k.attack(id).allowedIn(p), id + " in phase " + p);
        }
        for (int[] s : FirstAscendant.PILLARS) {
            for (int[] d : COLUMNS) {
                int x = s[0] + d[0], z = s[1] + d[1];
                h.assertTrue(x * x + z * z <= 14 * 14, "pillars inside the platform: " + x + "," + z);
                h.assertTrue(ZenithArena.island(x, z) != ZenithArena.OUTSIDE && ZenithArena.island(x, z) != ZenithArena.GATE, "on the floor: " + x + "," + z);
            }
        }
        for (int[] p : FirstAscendant.PYLONS) {
            double r = Math.sqrt(p[0] * p[0] + p[1] * p[1]);
            h.assertTrue(r >= 20 && r <= 26, "a pylon on the rim: " + r);
            h.assertTrue(ZenithArena.island(p[0], p[1]) != ZenithArena.OUTSIDE && ZenithArena.island(p[0], p[1]) != ZenithArena.GATE, "on the floor");
        }
        for (BlockState s : List.of(FirstAscendant.PILLAR_STATE, FirstAscendant.PYLON_STATE, FirstAscendant.ROD_STATE)) {
            ElementsRealmTests.assertNoChangeInPlace(h, s, "the Ender realm's " + s.getBlock());
        }
        k.discard();
        h.succeed();
    }

    /**
     * The amendment (Task 10's moves are collision-safe since its fixes): his movement never ends inside a pillar. On a
     * placed throne, his lunge east from C, its line across the 2 x 2 pillar 11 out, ends short of it and he stops before
     * its face, his body clear, the player behind it unhit. His Verdict on a player right at another pillar's face (where
     * his body would reach into the pillar) lands him beside that player, his body clear of the pillar (the slam lands: no
     * fizzle).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENDER, timeoutTicks = 200)
    public static void hisMovesNeverEndInsideAPillar(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_PILLAR_MOVES);
        ServerPlayer behind = onThrone(h, c, 16.5, 0.5); // east, behind the pillar at x 11 to 12, z 0 to 1
        // A tenth of a block off the north face (z 11) of the pillar at x 0 to 1, z 11 to 12: touching it, the player's box
        // would reach into that column by a rounding error, and the pillar would rise without it (LineWall rises round a creature).
        ServerPlayer beside = onThrone(h, c, 0.5, 10.6);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 1);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // only his moves move him
        float[] onBehind = TrialArenaMechanicsTests.tracker(h, k, behind);
        float[] onBeside = TrialArenaMechanicsTests.tracker(h, k, beside);
        double half = k.getBbWidth() / 2;
        // From 0.8, not C's block centre: his half-block steps then reach a spot (10.8) with his centre over the floor and
        // his body in the pillar, which only the check of his body refuses (from 0.5 they would stop at its face anyway).
        double startX = 0.8;
        h.runAfterDelay(START, () -> {
            h.assertTrue(h.getLevel().getBlockState(c.offset(11, 0, 0)).is(Blocks.PURPUR_PILLAR)
                    && h.getLevel().getBlockState(c.offset(0, 0, 11)).is(Blocks.PURPUR_PILLAR), "both pillars stand");
            k.moveTo(c.getX() + startX, c.getY(), c.getZ() + 0.5, 0, 0);
            k.forceAttack("ascendant_lunge", behind);
        });
        h.runAfterDelay(START + FirstAscendant.LUNGE_WINDUP + FirstAscendant.LUNGE_ACTIVE + 4, () -> { // his recovery
            double x = k.getX() - c.getX();
            h.assertTrue(k.lungeLength() > 0 && k.lungeLength() <= 11 - half - startX + 1e-6, "his line ends short of the pillar: " + k.lungeLength());
            h.assertTrue(x <= 11 - half + 0.01 && x > 5, "he stopped before the pillar's face (x 11), not in it or past it: x " + x);
            AscendantKitTests.clearBody(h, k, "before the pillar");
            AscendantKitTests.near(h, 0, onBehind[0], "the player behind the pillar takes nothing");
        });
        int verdict = START + 40;
        h.runAfterDelay(verdict, () -> {
            k.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 5.5, 0, 0); // 5 south of C, the pillar's face 5.5 ahead
            k.forceAttack("verdict", beside);
        });
        h.runAfterDelay(verdict + FirstAscendant.VERDICT_WINDUP + FirstAscendant.VERDICT_ACTIVE + 4, () -> { // his recovery
            AscendantKitTests.clearBody(h, k, "where he landed, beside the pillar");
            double z = k.getZ() - c.getZ();
            h.assertTrue(z <= 11 - half + 0.01, "his body short of the pillar's face (z 11): z " + z);
            h.assertTrue(Math.hypot(k.getX() - beside.getX(), k.getZ() - beside.getZ()) < 1.5, "he landed beside his target: " + k.position().subtract(Vec3.atLowerCornerOf(c)));
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onBeside[0], "the slam on the target beside the pillar");
            h.succeed();
        });
    }
}
