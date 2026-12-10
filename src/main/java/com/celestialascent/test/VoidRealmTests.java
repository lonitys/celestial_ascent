package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.core.ModConfig;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithFallDamage;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * B3a: the Void realm, the shadow trail and skipped realms (spec §2.2 phase 4; decisions E4b, E5, E7, E8): the cracked
 * ring, the hole patterns, Void Grasp and Rift of the Void, the holes that spare a pending landing and his home, the holes
 * across a reload, and the void zones where the arena refuses them.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class VoidRealmTests {
    static final String VOID = "b3a_void";
    /** The void zones' test: a batch of its own, since it turns arena changes off for the whole server while it runs. */
    static final String VOID_REFUSED = "b3a_void_refused";
    private static final int START = AscendantKitTests.START;

    /** A sturdy survival player standing still at C + (dx, 0, dz), on the throne's floor; removed when the test ends. */
    private static ServerPlayer onThrone(GameTestHelper h, BlockPos c, double dx, double dz) {
        ServerPlayer p = TrialTestKit.player(h, new Vec3(c.getX() + dx, c.getY(), c.getZ() + dz));
        TrialArenaMechanicsTests.sturdy(p);
        TrialArenaMechanicsTests.stand(p);
        return p;
    }

    private static boolean open(ServerLevel level, BlockPos column) {
        return level.getBlockState(column.below()).isAir();
    }

    /** Every block of the throne's floor top and above, up to the gates' lamps. */
    private static Map<BlockPos, BlockState> throneBlocks(ServerLevel level, BlockPos c) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-ZenithArena.HALF, -1, -ZenithArena.HALF), c.offset(ZenithArena.HALF, ZenithArena.GATE_PILLAR_HEIGHT + 1, ZenithArena.HALF))) {
            out.put(p.immutable(), level.getBlockState(p));
        }
        return out;
    }

    /**
     * On a placed throne the outer ring cracks, spreading from 22 out to 30 (fixed edits; inside 22 the floor stays whole),
     * and the holes' hint reaches a player near. A hole is warned 40 ticks, its warning standing, filling, on the tick
     * before it opens; then it is open through all three floor layers, and closes by itself 120 ticks later, the cracked
     * top back in place. Its edge burns: a player beside it takes 6 a pulse once a second while it is open, six pulses
     * (decision E5's table). A second hole, aimed at the Return Beacon on the floor, opens round it but spares the
     * beacon's own column: nothing is left hanging over the void.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 300)
    public static void holesOpenAndClose(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_VOID);
        BlockPos hole = c.offset(-25, 0, 0), beacon = c.offset(ZenithArena.BEACON), beaconHole = beacon.offset(0, 0, 1);
        ServerPlayer edge = onThrone(h, c, -22.5, 0.5); // beside the hole, 2 from its middle: on its burning edge
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 3);
        float[] onEdge = TrialArenaMechanicsTests.tracker(h, k, edge);
        BlockState[] layers = new BlockState[3];
        BlockState beaconBlock = level.getBlockState(beacon);
        int warned = 5 + FirstAscendant.REALM_SPREAD_TICKS; // his first tick sets the realm up; the spread done, with a margin
        h.runAfterDelay(warned, () -> {
            CoreTests.eq(h, 3, k.realmUp(), "the Void realm stands");
            BlockPos ring = c.offset(0, -1, 25);
            h.assertTrue(level.getBlockState(ring).is(Blocks.CRACKED_DEEPSLATE_TILES), "the outer ring cracked, not " + level.getBlockState(ring));
            h.assertTrue(level.getBlockState(c.offset(30, -1, 0)).is(Blocks.CRACKED_DEEPSLATE_TILES), "its outer edge at 30 too: the spread is complete");
            h.assertFalse(level.getBlockState(c.offset(0, -1, 10)).is(Blocks.CRACKED_DEEPSLATE_TILES), "inside 22 it stays whole");
            h.assertFalse(level.getBlockState(c.offset(21, -1, 0)).is(Blocks.CRACKED_DEEPSLATE_TILES), "at 21 too");
            CoreTests.eq(h, FirstAscendant.TAG_CRACKS, k.arena().standingTag(ring), "the cracks' tag");
            h.assertTrue(ArenaEdits.isFixed(FirstAscendant.TAG_CRACKS), "the cracked ring is a fixed edit");
            h.assertTrue(ZenithTestKit.receivedOnActionBar(edge, "message.celestialascent.hint.void_holes"), "the holes' hint reached the player");
            CoreTests.eq(h, 120, k.holeOpenTicks(), "open 6 s at tier I");
            for (int y = 1; y <= 3; y++) layers[y - 1] = level.getBlockState(hole.below(y));
            k.openHoles(List.of(hole, beaconHole));
        });
        int opens = warned + FirstAscendant.HOLE_WARNING; // in this tick's end, after the zones' own tick
        h.runAfterDelay(opens - 2, () -> h.assertFalse(open(level, hole), "still warned, not open"));
        h.runAfterDelay(opens - 1, () -> AscendantKitTests.standsOnTheHit(h, Vec3.atBottomCenterOf(hole), Realm.VOID.colour(), "the hole's warning as it opens"));
        h.runAfterDelay(opens + 3, () -> {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int y = 1; y <= 3; y++) h.assertTrue(level.getBlockState(hole.offset(dx, -y, dz)).isAir(), "open at " + dx + "," + (-y) + "," + dz);
                }
            }
            CoreTests.eq(h, beaconBlock, level.getBlockState(beacon), "the Return Beacon stands");
            for (int y = 1; y <= 3; y++) h.assertFalse(level.getBlockState(beacon.below(y)).isAir(), "the floor kept under the beacon, layer " + y);
            h.assertTrue(open(level, beacon.offset(1, 0, 0)) && open(level, beaconHole), "the rest of the hole by the beacon opened");
        });
        int closes = opens + FirstAscendant.HOLE_OPEN;
        h.runAfterDelay(closes + 3, () -> AscendantKitTests.near(h, 6 * AscendantDamage.HOLE_EDGE, onEdge[0], "six pulses of the edge while it was open, one a second"));
        h.runAfterDelay(closes + 5, () -> {
            for (int y = 1; y <= 3; y++) CoreTests.eq(h, layers[y - 1], level.getBlockState(hole.below(y)), "closed again, layer " + y);
            AscendantKitTests.near(h, 6 * AscendantDamage.HOLE_EDGE, onEdge[0], "no seventh pulse once it closed");
            h.succeed();
        });
    }

    /**
     * The shadow (decision E5): Verdict's ring wave strikes again 40 ticks later, where it was; a still player in it takes
     * 22 twice, its dark warning standing, filling, on the tick before the shadow strikes.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 200)
    public static void shadowRepeatsTheVerdictsRing(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 3);
        ServerPlayer a = AscendantKitTests.victim(h, new Vec3(8.5, 2, 7.5));
        ServerPlayer b = AscendantKitTests.victim(h, new Vec3(8.5, 2, 2.5));
        AscendantKitTests.target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> k.forceAttack("verdict", a));
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + 5, () -> AscendantKitTests.near(h, AscendantDamage.VERDICT_RING, onB[0], "the ring wave"));
        // Forced at START, his attack's tick 0 comes on START + 1: the impact on START + 1 + VERDICT_WINDUP, its shadow 40 later.
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + FirstAscendant.SHADOW_DELAY,
                () -> AscendantKitTests.standsOnTheHit(h, b.position(), FirstAscendant.SHADOW_COLOUR, "the shadow's warning over b"));
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + FirstAscendant.SHADOW_DELAY + 5, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.VERDICT_RING, onB[0], "and its shadow");
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onA[0], "the slam's player is not in the ring's shadow");
            h.succeed();
        });
    }

    /** Crown Strike in the Void realm: 11, 11, 16 and the last strike's shadow 16: 54, within R2. */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 200)
    public static void crownAndItsShadowStayWithinR2(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 3);
        ServerPlayer p = AscendantKitTests.victim(h, AscendantKitTests.FRONT);
        AscendantKitTests.target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("crown_combo", p));
        h.runAfterDelay(START + 100, () -> {
            float want = AscendantDamage.CROWN_1_P4 + AscendantDamage.CROWN_2_P4 + 2 * AscendantDamage.CROWN_3_P4;
            AscendantKitTests.near(h, want, dealt[0], "three lowered strikes and the shadow");
            h.assertTrue(dealt[0] <= 2.5f * AscendantDamage.TYPICAL, "within R2");
            h.succeed();
        });
    }

    /**
     * Void Grasp: 2 s of pull from the impact, drawing every player within 16 towards him and dealing nothing, then the
     * ring slash (26) and its shadow (26) on a player inside 7 who stays; each warning stands, filling, on the tick before
     * its hit. The slash is his blade's, a blow: a player inside 7 with a shield raised toward him blocks it and its shadow
     * (the shield takes them); a player outside 7 is pulled, never slashed. On a far throne of its own
     * (K_REALM_GRASP): the pull reaches every player within 16, a neighbouring test's too in the test area.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 250)
    public static void voidGraspPullsThenSlashes(GameTestHelper h) {
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_GRASP);
        ServerPlayer p = onThrone(h, c, 0.5, 5.5);    // 5 south of him: inside 7
        ServerPlayer s = onThrone(h, c, 4.5, 3.5);    // 5 off him too, behind a shield
        ServerPlayer out = onThrone(h, c, -9.5, 0.5); // 10 west: inside the pull's 16, outside the slash's 7
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 3);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        AscendantKitTests.target(h, k, p);
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        float[] onS = TrialArenaMechanicsTests.tracker(h, k, s);
        float[] onOut = TrialArenaMechanicsTests.tracker(h, k, out);
        h.runAfterDelay(START, () -> {
            Bosses2Tests.raiseShield(h, s, k);
            s.setDeltaMovement(Vec3.ZERO); // raising it ticked the player
            k.forceAttack("void_grasp", p);
        });
        // Forced at START, his attack's tick 0 comes on START + 1: the pull from START + 1 + GRASP_WINDUP, the slash
        // GRASP_PULL later, its shadow SHADOW_DELAY after that.
        int slash = START + 1 + FirstAscendant.GRASP_WINDUP + FirstAscendant.GRASP_PULL;
        h.runAfterDelay(START + FirstAscendant.GRASP_WINDUP + 6, () -> {
            Vec3 middle = Vec3.atBottomCenterOf(c);
            for (ServerPlayer q : List.of(p, out)) {
                Vec3 toHim = middle.subtract(q.position()), v = q.getDeltaMovement();
                h.assertTrue(v.x * toHim.x + v.z * toHim.z > 1e-3, "the pull draws the player towards him: " + v);
            }
        });
        h.runAfterDelay(slash - 4, () -> AscendantKitTests.near(h, 0, onP[0] + onOut[0], "the pull deals nothing"));
        h.runAfterDelay(slash - 1, () -> AscendantKitTests.standsOnTheHit(h, p.position(), Realm.VOID.colour(), "the slash's warning"));
        h.runAfterDelay(slash + FirstAscendant.SHADOW_DELAY - 1,
                () -> AscendantKitTests.standsOnTheHit(h, p.position(), FirstAscendant.SHADOW_COLOUR, "the shadow's warning"));
        h.runAfterDelay(slash + FirstAscendant.SHADOW_DELAY + 5, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.GRASP, onP[0], "the slash and its shadow");
            AscendantKitTests.near(h, 0, onS[0], "the shield toward him blocks the slash and its shadow: blows");
            h.assertTrue(s.getOffhandItem().getDamageValue() > 0, "the shield took them");
            AscendantKitTests.near(h, 0, onOut[0], "outside 7 the slash misses");
            h.succeed();
        });
    }

    /**
     * Rift of the Void: 20 to a player on its line, and its shadow 20, the shadow's warning standing, filling, on the tick
     * before it strikes. The ground caves in: a hazard, so a player on the line with a shield raised toward him takes both
     * too, the shield nothing. Away from a throne its holes stay whole and leave no void zone (the rift's own hit is the
     * cave-in). The realm's moves only in its phase; the cracked ring never changes in place.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 200)
    public static void voidRiftCutsItsLine(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 3);
        for (String id : FirstAscendant.VOID_MOVES) {
            for (int p = 0; p <= 4; p++) CoreTests.eq(h, p == 3, k.attack(id).allowedIn(p), id + " in phase " + p);
        }
        ElementsRealmTests.assertNoChangeInPlace(h, FirstAscendant.CRACKS, "the Void realm's cracked ring");
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 4.5));
        ServerPlayer q = AscendantKitTests.victim(h, new Vec3(8.5, 2, 7.5)); // on the line too, behind a shield
        AscendantKitTests.target(h, k, p);
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        float[] onQ = TrialArenaMechanicsTests.tracker(h, k, q);
        h.runAfterDelay(START, () -> {
            Bosses2Tests.raiseShield(h, q, k);
            q.setDeltaMovement(Vec3.ZERO); // raising it ticked the player
            k.forceAttack("void_rift", p);
        });
        // Forced at START, his attack's tick 0 comes on START + 1: the impact on START + 1 + RIFT_WINDUP, its shadow 40 later.
        h.runAfterDelay(START + FirstAscendant.RIFT_WINDUP + FirstAscendant.SHADOW_DELAY,
                () -> AscendantKitTests.standsOnTheHit(h, p.position(), FirstAscendant.SHADOW_COLOUR, "the shadow's warning over p"));
        h.runAfterDelay(START + FirstAscendant.RIFT_WINDUP + FirstAscendant.SHADOW_DELAY + 6, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.RIFT, onP[0], "the rift and its shadow");
            AscendantKitTests.near(h, 2 * AscendantDamage.RIFT, onQ[0], "the cave-in and its shadow past the raised shield: hazards");
            CoreTests.eq(h, 0, q.getOffhandItem().getDamageValue(), "the shield took nothing");
            h.succeed();
        });
    }

    /** Decision E4b: one blow from the Elements realm into stage 3 tears down the Elements realm and sets up the Stars; the Ender realm never stands. */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 200)
    public static void aJumpFromElementsToStarsSkipsEnder(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 0);
        h.runAfterDelay(5, () -> {
            CoreTests.eq(h, List.of(0), k.realmLog(), "the Elements realm stands");
            k.setHealth(k.getMaxHealth() * 0.60f);
        });
        h.runAfterDelay(8, () -> {
            CoreTests.eq(h, 2, k.phase(), "two thresholds at once: stage 3");
            CoreTests.eq(h, -1, k.realmUp(), "the Elements realm is gone");
        });
        h.runAfterDelay(8 + 80, () -> {
            CoreTests.eq(h, List.of(0, 2), k.realmLog(), "then the Stars realm; the Ender realm never stood");
            CoreTests.eq(h, 2, k.realmUp(), "the Stars realm stands");
            h.succeed();
        });
    }

    /**
     * No hole of his takes a pending Verdict's landing (the warning is its contract), nor his home: a pattern of three
     * holes is warned, one aimed at the spot his Verdict will land on, one at C, where he stands, and the Verdict starts
     * so that its windup runs as they open. The far hole opens; the one at the landing spares every column within 2 of
     * it, all nine, and the one at C every column within 1.5 of C, all nine; the Verdict lands where its warning showed
     * and slams its target. Then, put over the far hole, he drops through it and is put back on his home, C, on its floor.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 260)
    public static void holesSpareHisLandingAndBringHimHome(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_VOID_KEEPS);
        ServerPlayer p = onThrone(h, c, 0.5, 6.5); // 6 south of him: his Verdict lands on p
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 3);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        AscendantKitTests.target(h, k, p);
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        BlockPos landing = c.offset(0, 0, 6), far = c.offset(-25, 0, 0);
        h.runAfterDelay(START, () -> k.openHoles(List.of(landing, far, c)));
        int verdict = START + FirstAscendant.HOLE_WARNING - 10; // its tick 0 on the next, its impact 22 later: pending as the holes open
        h.runAfterDelay(verdict, () -> k.forceAttack("verdict", p));
        h.runAfterDelay(START + FirstAscendant.HOLE_WARNING + 3, () -> {
            Vec3 pending = k.pendingLanding();
            h.assertTrue(pending != null && Math.hypot(pending.x - p.getX(), pending.z - p.getZ()) < 0.01, "the Verdict pending, its landing on p: " + pending);
            h.assertTrue(open(level, far), "the far hole opened");
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int y = 1; y <= 3; y++) {
                        h.assertFalse(level.getBlockState(landing.offset(dx, -y, dz)).isAir(), "the floor kept by the landing at " + dx + "," + (-y) + "," + dz);
                        h.assertFalse(level.getBlockState(c.offset(dx, -y, dz)).isAir(), "the floor kept round his home at " + dx + "," + (-y) + "," + dz);
                    }
                }
            }
        });
        int landed = verdict + 1 + FirstAscendant.VERDICT_WINDUP + 3;
        h.runAfterDelay(landed, () -> {
            AscendantKitTests.near(h, AscendantDamage.VERDICT_SLAM, onP[0], "the Verdict landed where its warning showed and slammed p");
            h.assertTrue(k.pendingLanding() == null, "no landing pending after the impact");
            k.teleportTo(far.getX() + 0.5, c.getY(), far.getZ() + 0.5); // over the far hole, open for 100 ticks more
        });
        h.runAfterDelay(landed + 20, () -> {
            Vec3 off = k.position().subtract(Vec3.atBottomCenterOf(c));
            h.assertTrue(off.length() < 0.01, "he dropped through the hole and is back on C, not " + off);
            h.succeed();
        });
    }

    /**
     * Rift of the Void on a placed throne: from him on C its line runs 16 south, and at the impact the floor column under
     * each block of it from 2 out opens through all three layers (none under him: the column 1 out keeps its floor, as
     * does the column beside the line), for as long as a pattern's holes, then closes by itself. The player on the line
     * takes the rift's 20.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 260)
    public static void riftOpensALineOfHolesOnTheThrone(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_RIFT);
        ServerPlayer p = onThrone(h, c, 0.5, 14.5); // 14 south of him, on the line
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 3);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        AscendantKitTests.target(h, k, p);
        float[] onP = TrialArenaMechanicsTests.tracker(h, k, p);
        Map<BlockPos, BlockState> before = new HashMap<>();
        for (int y = 1; y <= 3; y++) {
            for (int s = 1; s <= (int) FirstAscendant.RIFT_LENGTH; s++) before.put(c.offset(0, -y, s), level.getBlockState(c.offset(0, -y, s)));
            before.put(c.offset(1, -y, 5), level.getBlockState(c.offset(1, -y, 5)));
        }
        h.runAfterDelay(START, () -> k.forceAttack("void_rift", p));
        int impact = START + 1 + FirstAscendant.RIFT_WINDUP; // his attack's tick 0 comes on START + 1
        h.runAfterDelay(impact + 3, () -> {
            for (int s = FirstAscendant.RIFT_FIRST_HOLE; s <= (int) FirstAscendant.RIFT_LENGTH; s++) {
                for (int y = 1; y <= 3; y++) h.assertTrue(level.getBlockState(c.offset(0, -y, s)).isAir(), "the rift's hole " + s + " out, layer " + y);
            }
            for (int y = 1; y <= 3; y++) {
                CoreTests.eq(h, before.get(c.offset(0, -y, 1)), level.getBlockState(c.offset(0, -y, 1)), "1 out the floor stays: never under him, layer " + y);
                CoreTests.eq(h, before.get(c.offset(1, -y, 5)), level.getBlockState(c.offset(1, -y, 5)), "beside the line the floor stays, layer " + y);
            }
            AscendantKitTests.near(h, AscendantDamage.RIFT, onP[0], "the rift on the player on its line");
        });
        h.runAfterDelay(impact + FirstAscendant.HOLE_OPEN + 3, () -> {
            List<BlockPos> changed = new ArrayList<>();
            for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) if (level.getBlockState(e.getKey()) != e.getValue()) changed.add(e.getKey().subtract(c));
            CoreTests.eq(h, List.of(), changed, "the rift's holes closed again");
            h.succeed();
        });
    }

    /**
     * The holes in flight survive a reload (the knight saved and loaded again, as a chunk unload and load do: the same
     * UUID, his edits kept): saved with hole a open (100 ticks to go) and hole b warned (30 to go), he sets the realm up
     * again, taking a's floor back, and both come again under a warning: a warned for the 12 ticks the cracks take to
     * rise, then open until it would have closed; b warned for the 30 left of its warning, then open its full 120.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 300)
    public static void aReloadKeepsTheHolesInFlight(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_VOID_RELOAD);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 3);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        BlockPos a = c.offset(-25, 0, 0), b = c.offset(25, 0, 0);
        FirstAscendant[] now = {k};
        int first = 5 + FirstAscendant.REALM_SPREAD_TICKS; // the realm set up and its cracks risen
        h.runAfterDelay(first, () -> k.openHoles(List.of(a)));
        int second = first + FirstAscendant.HOLE_WARNING + 10;
        h.runAfterDelay(second, () -> {
            h.assertTrue(open(level, a), "a is open");
            k.openHoles(List.of(b));
        });
        int reload = second + 10; // a open for 100 more ticks, b warned for 30 more
        h.runAfterDelay(reload, () -> {
            CompoundTag tag = k.saveWithoutId(new CompoundTag());
            k.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // as a chunk unload does: remove() is not called, his edits stay
            FirstAscendant back = Ascendant.FIRST_ASCENDANT.get().create(level);
            back.load(tag);
            back.retune(BossTuning.legacy().withPerPlayer(0));
            back.quiet(true);
            h.assertTrue(level.addFreshEntity(back), "the knight is loaded again");
            AiRuleTests.idle(back);
            back.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            TrialTestKit.afterTest(h, back::discard);
            now[0] = back;
        });
        int setup = reload + 1; // his first tick after the reload sets the realm up again
        int spread = FirstAscendant.REALM_SPREAD_TICKS;
        h.runAfterDelay(setup + 2, () -> {
            CoreTests.eq(h, k.getUUID(), now[0].getUUID(), "the same knight");
            CoreTests.eq(h, 3, now[0].realmUp(), "the Void realm stands again");
            h.assertFalse(open(level, a), "a's floor taken back at the reload");
            AscendantKitTests.standsOnTheHit(h, Vec3.atBottomCenterOf(a), Realm.VOID.colour(), "a warned again");
            AscendantKitTests.standsOnTheHit(h, Vec3.atBottomCenterOf(b), Realm.VOID.colour(), "b warned again");
        });
        h.runAfterDelay(setup + spread - 2, () -> h.assertFalse(open(level, a), "a still warned"));
        h.runAfterDelay(setup + spread + 2, () -> {
            h.assertTrue(open(level, a), "a open again after its warning");
            h.assertFalse(open(level, b), "b still warned");
        });
        h.runAfterDelay(setup + 30 + 2, () -> h.assertTrue(open(level, b), "b opens when what was left of its warning has run"));
        h.runAfterDelay(setup + 100 - 2, () -> h.assertTrue(open(level, a), "a open until it would have closed"));
        h.runAfterDelay(setup + 100 + 2, () -> h.assertFalse(open(level, a), "a closed when it would have"));
        h.runAfterDelay(setup + 150 - 2, () -> h.assertTrue(open(level, b), "b open its full 120"));
        h.runAfterDelay(setup + 150 + 2, () -> {
            h.assertFalse(open(level, b), "b closed after its 120");
            h.succeed();
        });
    }

    /**
     * Where the arena refuses his changes (fights.arenaChanges off), the hole patterns still run, as void zones: nothing
     * cracks, no block changes (no hole, no lamp: his edits are refused, none is recorded), and the void zones' own hint
     * goes out, not the holes'. A hole is warned as ever, its warning standing on the tick before it would open; then
     * each player standing on its columns pays what the fall would cost, the fall rescue's zenith_fall and no boss damage:
     * a fifth of 100, and from a player with 3 health 2, never the last point. One beside it takes nothing. In a batch of
     * its own, since the config is the server's; restored when the test ends, however it ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID_REFUSED, timeoutTicks = 200)
    public static void refusedHolesBecomeVoidZones(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_VOID_REFUSED);
        boolean before = ModConfig.ARENA_CHANGES.get();
        ModConfig.ARENA_CHANGES.set(false);
        TrialTestKit.afterTest(h, () -> ModConfig.ARENA_CHANGES.set(before));
        Map<BlockPos, BlockState> throne = throneBlocks(level, c);
        BlockPos hole = c.offset(-25, 0, 0);
        ServerPlayer p = onThrone(h, c, -24.5, 0.5); // on the hole's middle column
        ServerPlayer low = TrialTestKit.player(h, new Vec3(c.getX() - 23.5, c.getY(), c.getZ() + 1.5)); // on its corner column
        TrialArenaMechanicsTests.stand(low);
        ServerPlayer beside = onThrone(h, c, -21.5, 0.5); // off its columns
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 3);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        h.runAfterDelay(5 + FirstAscendant.REALM_SPREAD_TICKS, () -> {
            CoreTests.eq(h, 3, k.realmUp(), "the Void realm stands");
            h.assertTrue(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.hint.void_marked"), "the void zones' hint reached the player");
            h.assertFalse(ZenithTestKit.receivedOnActionBar(p, "message.celestialascent.hint.void_holes"), "not the holes'");
        });
        h.runAfterDelay(START, () -> { // past the test players' first 60 ticks, when they cannot be hurt
            low.setHealth(3);
            k.openHoles(List.of(hole));
        });
        int bursts = START + FirstAscendant.HOLE_WARNING;
        h.runAfterDelay(bursts - 2, () -> AscendantKitTests.near(h, 100, p.getHealth(), "nothing during the warning"));
        h.runAfterDelay(bursts - 1, () -> AscendantKitTests.standsOnTheHit(h, Vec3.atBottomCenterOf(hole), Realm.VOID.colour(), "the void zone's warning as it bursts"));
        h.runAfterDelay(bursts + 3, () -> {
            AscendantKitTests.near(h, 80, p.getHealth(), "a fifth of p's 100");
            h.assertTrue(p.getLastDamageSource() != null && p.getLastDamageSource().is(ZenithFallDamage.TYPE),
                    "the fall rescue's zenith_fall, no boss damage: " + p.getLastDamageSource());
            AscendantKitTests.near(h, 1, low.getHealth(), "never the last point: 3 health less 2");
            h.assertTrue(low.isAlive(), "the void zone never kills");
            AscendantKitTests.near(h, 100, beside.getHealth(), "beside it: nothing");
            List<BlockPos> changed = new ArrayList<>();
            for (Map.Entry<BlockPos, BlockState> e : throne.entrySet()) {
                if (level.getBlockState(e.getKey()) != e.getValue()) changed.add(e.getKey().subtract(c));
            }
            CoreTests.eq(h, List.of(), changed, "blocks of the throne that changed with arena changes refused");
            CoreTests.eq(h, 0, k.arena().count(), "no edit of his recorded");
            h.succeed();
        });
    }
}
