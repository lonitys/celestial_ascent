package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.ascendant.realm.VoidRealm;
import com.celestialascent.boss.ArenaEdits;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.zenith.Realm;
import com.celestialascent.zenith.ZenithArena;
import com.celestialascent.zenith.ZenithFallDamage;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * B3a: the Void realm, the shadow trail and skipped realms (spec §2.2 phase 4; decisions E4b, E5, E7, E8): the cracked
 * ring, the hole patterns, Void Grasp and Rift of the Void, the holes that spare a pending landing and his home, the holes
 * across a reload, and the void zones where the arena refuses them.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class VoidRealmTests {
    static final String VOID = "b3a_void";
    /**
     * The void zones' tests: a batch of their own, since they turn arena changes off for the whole server while they run
     * (TrialTestKit.refuseArenaChanges); restored after the batch ({@link #restoreArenaChanges}).
     */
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

    /**
     * Every hit on a player from any source, the player healed each tick (TrialArenaMechanicsTests.tracker counts only
     * his): [0] what he dealt, [1] what anything else dealt, [2] of that, what the fall rescue's zenith_fall dealt.
     */
    private static float[] everyHit(GameTestHelper h, FirstAscendant k, ServerPlayer p) {
        float[] dealt = {0, 0, 0};
        h.onEachTick(() -> {
            float lost = p.getMaxHealth() - p.getHealth();
            if (lost > 0) {
                DamageSource src = p.getLastDamageSource();
                if (src != null && src.getEntity() == k) {
                    dealt[0] += lost;
                } else {
                    dealt[1] += lost;
                    if (src != null && src.is(ZenithFallDamage.TYPE)) dealt[2] += lost;
                }
            }
            p.setHealth(p.getMaxHealth());
        });
        return dealt;
    }

    /** Whether any warning zone stands over {@code at} on the throne round {@code c}. */
    private static boolean warnedOver(ServerLevel level, BlockPos c, Vec3 at) {
        return !level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c), z -> !z.isRemoved() && z.telegraph().contains(at)).isEmpty();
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
        int opens = warned + VoidRealm.HOLE_WARNING; // in this tick's end, after the zones' own tick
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
        int closes = opens + VoidRealm.HOLE_OPEN;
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
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + VoidRealm.SHADOW_DELAY,
                () -> AscendantKitTests.standsOnTheHit(h, b.position(), VoidRealm.SHADOW_COLOUR, "the shadow's warning over b"));
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + VoidRealm.SHADOW_DELAY + 5, () -> {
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
     * The lunge's shadow (decision E5): left on the slide's last tick, over the way he swept and never more. A 3-high wall
     * raised across his clear 12-block line during the windup, after the warning showed all 12, stops his slide before
     * it. A player on the stretch he swept takes the lunge (24) and, 40 ticks after the slide's last tick, its shadow (24),
     * its dark warning standing on the tick before; a player behind the wall, inside the line's drawn 12 but beyond where
     * he stopped, takes neither.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 200)
    public static void lungeShadowTakesOnlyTheWaySwept(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.standing(h, new BlockPos(8, 2, 14), 3);
        ServerPlayer swept = AscendantKitTests.victim(h, new Vec3(8.5, 2, 11.5)); // 3 out: on his way to the wall
        ServerPlayer behind = AscendantKitTests.victim(h, new Vec3(8.5, 2, 4.5)); // 10 out: behind the wall, inside the drawn 12
        AscendantKitTests.target(h, k, behind);
        float[] onSwept = TrialArenaMechanicsTests.tracker(h, k, swept);
        float[] onBehind = TrialArenaMechanicsTests.tracker(h, k, behind);
        h.runAfterDelay(START, () -> {
            k.setNoAi(false);
            k.forceAttack("ascendant_lunge", behind);
        });
        h.runAfterDelay(START + FirstAscendant.LUNGE_WINDUP / 2, () -> {
            AscendantKitTests.near(h, (float) FirstAscendant.LUNGE_LENGTH, (float) k.lungeLength(), "the warning showed the full 12 blocks");
            AscendantKitTests.build(h, new BlockPos(3, 2, 7), new BlockPos(13, 4, 7)); // the wall's south face at z 8
        });
        // Forced at START, his attack's tick 0 comes on START + 1: the slide's last tick on START + LUNGE_WINDUP + LUNGE_ACTIVE.
        int last = START + FirstAscendant.LUNGE_WINDUP + FirstAscendant.LUNGE_ACTIVE;
        h.runAfterDelay(last + 3, () -> {
            double z = h.relativeVec(k.position()).z;
            h.assertTrue(z >= 8 + k.getBbWidth() / 2 - 0.01 && z < 11.5, "stopped before the wall, past the swept player, at z " + z);
            AscendantKitTests.near(h, AscendantDamage.LUNGE, onSwept[0], "the slide on the player on its way");
            AscendantKitTests.near(h, 0, onBehind[0], "nothing behind the wall");
        });
        h.runAfterDelay(last + VoidRealm.SHADOW_DELAY - 1,
                () -> AscendantKitTests.standsOnTheHit(h, swept.position(), VoidRealm.SHADOW_COLOUR, "the shadow's warning over the way swept"));
        h.runAfterDelay(last + VoidRealm.SHADOW_DELAY + 3, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.LUNGE, onSwept[0], "the slide and its shadow on the way swept");
            AscendantKitTests.near(h, 0, onBehind[0], "behind the wall, beyond where he stopped: no slide, no shadow");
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
        int slash = START + 1 + VoidRealm.GRASP_WINDUP + VoidRealm.GRASP_PULL;
        h.runAfterDelay(START + VoidRealm.GRASP_WINDUP + 6, () -> {
            Vec3 middle = Vec3.atBottomCenterOf(c);
            for (ServerPlayer q : List.of(p, out)) {
                Vec3 toHim = middle.subtract(q.position()), v = q.getDeltaMovement();
                h.assertTrue(v.x * toHim.x + v.z * toHim.z > 1e-3, "the pull draws the player towards him: " + v);
            }
        });
        h.runAfterDelay(slash - 4, () -> AscendantKitTests.near(h, 0, onP[0] + onOut[0], "the pull deals nothing"));
        h.runAfterDelay(slash - 1, () -> AscendantKitTests.standsOnTheHit(h, p.position(), Realm.VOID.colour(), "the slash's warning"));
        h.runAfterDelay(slash + VoidRealm.SHADOW_DELAY - 1,
                () -> AscendantKitTests.standsOnTheHit(h, p.position(), VoidRealm.SHADOW_COLOUR, "the shadow's warning"));
        h.runAfterDelay(slash + VoidRealm.SHADOW_DELAY + 5, () -> {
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
     * cave-in): every hit on both players, from any source, is his, and none is the fall rescue's zenith_fall. The realm's
     * moves only in its phase; the cracked ring never changes in place.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 200)
    public static void voidRiftCutsItsLine(GameTestHelper h) {
        FirstAscendant k = AscendantKitTests.knight(h, AscendantKitTests.AT, 3);
        for (String id : VoidRealm.VOID_MOVES) {
            for (int p = 0; p <= 4; p++) CoreTests.eq(h, p == 3, k.attack(id).allowedIn(p), id + " in phase " + p);
        }
        ElementsRealmTests.assertNoChangeInPlace(h, VoidRealm.CRACKS, "the Void realm's cracked ring");
        ServerPlayer p = AscendantKitTests.victim(h, new Vec3(8.5, 2, 4.5));
        ServerPlayer q = AscendantKitTests.victim(h, new Vec3(8.5, 2, 7.5)); // on the line too, behind a shield
        AscendantKitTests.target(h, k, p);
        float[] onP = everyHit(h, k, p);
        float[] onQ = everyHit(h, k, q);
        h.runAfterDelay(START, () -> {
            Bosses2Tests.raiseShield(h, q, k);
            q.setDeltaMovement(Vec3.ZERO); // raising it ticked the player
            k.forceAttack("void_rift", p);
        });
        // Forced at START, his attack's tick 0 comes on START + 1: the impact on START + 1 + RIFT_WINDUP, its shadow 40 later.
        h.runAfterDelay(START + VoidRealm.RIFT_WINDUP + VoidRealm.SHADOW_DELAY,
                () -> AscendantKitTests.standsOnTheHit(h, p.position(), VoidRealm.SHADOW_COLOUR, "the shadow's warning over p"));
        h.runAfterDelay(START + VoidRealm.RIFT_WINDUP + VoidRealm.SHADOW_DELAY + 6, () -> {
            AscendantKitTests.near(h, 2 * AscendantDamage.RIFT, onP[0], "the rift and its shadow");
            AscendantKitTests.near(h, 2 * AscendantDamage.RIFT, onQ[0], "the cave-in and its shadow past the raised shield: hazards");
            CoreTests.eq(h, 0, q.getOffhandItem().getDamageValue(), "the shield took nothing");
            AscendantKitTests.near(h, 0, onP[2] + onQ[2], "no zenith_fall: away from a throne the rift leaves no void zone");
            AscendantKitTests.near(h, 0, onP[1] + onQ[1], "no hit on them but his own");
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
     * He is never left in his own floor: put a block down in the far hole on the tick before it closes, he ends on C with
     * his body clear, not in the floor that closed round him; put a third of a block deep into the floor's top elsewhere
     * (his feet above the guard's depth, his body in the blocks), he is back on C on his next tick.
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
        int verdict = START + VoidRealm.HOLE_WARNING - 10; // its tick 0 on the next, its impact 22 later: pending as the holes open
        h.runAfterDelay(verdict, () -> k.forceAttack("verdict", p));
        h.runAfterDelay(START + VoidRealm.HOLE_WARNING + 3, () -> {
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
        });
        // The far hole opened on START + HOLE_WARNING and closes HOLE_OPEN later, at the end of that tick's level tick.
        int closes = START + VoidRealm.HOLE_WARNING + VoidRealm.HOLE_OPEN;
        h.runAfterDelay(closes - 1, () -> {
            h.assertTrue(open(level, far), "the far hole still open");
            k.teleportTo(far.getX() + 0.5, c.getY() - 1, far.getZ() + 0.5); // a block down in it as it closes
        });
        h.runAfterDelay(closes + 10, () -> {
            h.assertFalse(open(level, far), "the far hole closed");
            Vec3 off = k.position().subtract(Vec3.atBottomCenterOf(c));
            h.assertTrue(off.length() < 0.01, "not left in the floor that closed: back on C, not " + off);
            AscendantKitTests.clearBody(h, k, "on C after the hole closed");
            k.teleportTo(c.getX() + 5.5, c.getY() - 0.3, c.getZ() + 0.5); // into the floor's top, above the guard's depth
        });
        h.runAfterDelay(closes + 11, () -> {
            Vec3 off = k.position().subtract(Vec3.atBottomCenterOf(c));
            h.assertTrue(off.length() < 0.01, "his body in the floor: back on C on his next tick, not " + off);
            AscendantKitTests.clearBody(h, k, "on C");
            h.succeed();
        });
    }

    /**
     * Rift of the Void on a placed throne: from him on C its line runs 16 south, and at the impact the floor column under
     * each whole block of it from 2 out to 15, a block short of its end, opens through all three layers, every one wholly
     * under the warning that showed the line (the four corners of each opened column's top inside it). None under him
     * (the column 1 out keeps its floor), none beside the line, and none beyond the warning: the column 16 out, under the
     * line's end point and reaching half a block past it, stays whole. They stay open as long as a pattern's holes, then
     * close by themselves. The player on the line takes the rift's 20.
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
        int length = (int) VoidRealm.RIFT_LENGTH, last = length - 1; // the last hole a block short of the line's end
        // The floor's three layers round the line, 2 to each side and 2 beyond its end, as they were.
        Map<BlockPos, BlockState> before = new HashMap<>();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-2, -3, 0), c.offset(2, -1, length + 2))) before.put(q.immutable(), level.getBlockState(q));
        Telegraph[] warned = {null};
        h.runAfterDelay(START, () -> k.forceAttack("void_rift", p));
        int impact = START + 1 + VoidRealm.RIFT_WINDUP; // his attack's tick 0 comes on START + 1
        h.runAfterDelay(impact - 1, () -> { // the line's warning, standing on the tick before it opens
            for (WarningZone z : level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c), z -> !z.isRemoved() && !z.isSteady()
                    && z.shape() == Telegraph.Shape.LINE && z.color() == (Realm.VOID.colour() & 0xFFFFFF))) warned[0] = z.telegraph();
            h.assertTrue(warned[0] != null, "the rift's warning line stands");
        });
        h.runAfterDelay(impact + 3, () -> {
            List<BlockPos> opened = new ArrayList<>(), want = new ArrayList<>();
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = 0; dz <= length + 2; dz++) if (open(level, c.offset(dx, 0, dz))) opened.add(new BlockPos(dx, 0, dz));
            }
            for (int s = VoidRealm.RIFT_FIRST_HOLE; s <= last; s++) want.add(new BlockPos(0, 0, s));
            CoreTests.eq(h, want, opened, "the rift's holes: under each whole block of its line from 2 out to 15");
            for (BlockPos o : opened) {
                for (int x = 0; x <= 1; x++) {
                    for (int z = 0; z <= 1; z++) {
                        Vec3 corner = new Vec3(c.getX() + o.getX() + x, c.getY(), c.getZ() + o.getZ() + z);
                        h.assertTrue(warned[0].contains(corner), "the column opened " + o.getZ() + " out lies wholly under the warning: not its corner " + corner.subtract(Vec3.atLowerCornerOf(c)));
                    }
                }
                for (int y = 2; y <= 3; y++) h.assertTrue(level.getBlockState(c.offset(o.getX(), -y, o.getZ())).isAir(), "the rift's hole " + o.getZ() + " out, through layer " + y);
            }
            for (int y = 1; y <= 3; y++) {
                CoreTests.eq(h, before.get(c.offset(0, -y, 1)), level.getBlockState(c.offset(0, -y, 1)), "1 out the floor stays: never under him, layer " + y);
                CoreTests.eq(h, before.get(c.offset(0, -y, length)), level.getBlockState(c.offset(0, -y, length)),
                        length + " out, past the last hole, the floor stays: no column beyond the warning, layer " + y);
                CoreTests.eq(h, before.get(c.offset(1, -y, 5)), level.getBlockState(c.offset(1, -y, 5)), "beside the line the floor stays, layer " + y);
            }
            AscendantKitTests.near(h, AscendantDamage.RIFT, onP[0], "the rift on the player on its line");
        });
        h.runAfterDelay(impact + VoidRealm.HOLE_OPEN + 3, () -> {
            List<BlockPos> changed = new ArrayList<>();
            for (Map.Entry<BlockPos, BlockState> e : before.entrySet()) if (level.getBlockState(e.getKey()) != e.getValue()) changed.add(e.getKey().subtract(c));
            CoreTests.eq(h, List.of(), changed, "the rift's holes closed again");
            h.succeed();
        });
    }

    /**
     * The holes in flight survive a reload (the knight saved and loaded again, as a chunk unload and load do: the same
     * UUID, his edits kept, his warning zones gone, as none is saved): saved with hole a open (100 ticks to go), hole b
     * warned (30 to go) and hole d open with 25 to go, he sets the realm up again, taking a's and d's floor back. a and b
     * come again under a warning of his: a warned for the 12 ticks the cracks take to rise, then open until it would have
     * closed; b warned for the 30 left of its warning, then open its full 120. d would have 13 ticks left after such a
     * warning and would only flicker open: it is not opened again, no warning stands over it, and its floor stays as the
     * reload restored it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID, timeoutTicks = 340)
    public static void aReloadKeepsTheHolesInFlight(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_VOID_RELOAD);
        FirstAscendant k = AscendantKitTests.knightOnThrone(h, c, 3);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds C
        BlockPos a = c.offset(-25, 0, 0), b = c.offset(25, 0, 0), d = c.offset(18, 0, -18);
        FirstAscendant[] now = {k};
        int first = 5 + FirstAscendant.REALM_SPREAD_TICKS; // the realm set up and its cracks risen
        int reload = first + VoidRealm.HOLE_WARNING + VoidRealm.HOLE_OPEN - 25; // d open, 25 ticks to go
        h.runAfterDelay(first, () -> k.openHoles(List.of(d)));
        h.runAfterDelay(reload - VoidRealm.HOLE_WARNING - 20, () -> k.openHoles(List.of(a))); // open 20 ticks at the reload, 100 to go
        h.runAfterDelay(reload - 10, () -> {
            h.assertTrue(open(level, a) && open(level, d), "a and d are open");
            k.openHoles(List.of(b)); // warned 30 more at the reload
        });
        h.runAfterDelay(reload, () -> {
            CompoundTag tag = k.saveWithoutId(new CompoundTag());
            k.setRemoved(Entity.RemovalReason.UNLOADED_TO_CHUNK); // as a chunk unload does: remove() is not called, his edits stay
            // His warning zones go with the chunk (a zone is never saved): only the reloaded knight's warnings stand after it.
            for (WarningZone z : level.getEntitiesOfClass(WarningZone.class, ZenithArena.box(c))) z.discard();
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
            h.assertFalse(open(level, d), "d's floor taken back at the reload");
            AscendantKitTests.standsOnTheHit(h, Vec3.atBottomCenterOf(a), Realm.VOID.colour(), "a warned again");
            AscendantKitTests.standsOnTheHit(h, Vec3.atBottomCenterOf(b), Realm.VOID.colour(), "b warned again");
            h.assertFalse(warnedOver(level, c, Vec3.atBottomCenterOf(d)), "no warning over d: it will not open again");
        });
        h.runAfterDelay(setup + spread - 2, () -> h.assertFalse(open(level, a), "a still warned"));
        h.runAfterDelay(setup + spread + 2, () -> {
            h.assertTrue(open(level, a), "a open again after its warning");
            h.assertFalse(open(level, b), "b still warned");
            h.assertFalse(open(level, d), "d, with 13 ticks left after a warning of 12, not opened again: it would only flicker");
        });
        h.runAfterDelay(setup + 25 + 2, () -> h.assertFalse(open(level, d), "d's floor stays restored past when it would have closed"));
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
     * cracks, no block changes but the Void gate's lamp (no crack, no hole: his edits are refused; the lamp, the throne's
     * own signal of his realm, is lit all the same, his one edit recorded), and the void zones' own hint
     * goes out, not the holes'. A hole is warned as ever, its warning standing on the tick before it would open; then
     * each player standing on its columns pays what the fall would cost, the fall rescue's zenith_fall and no boss damage:
     * a fifth of 100, and from a player with 3 health 2, never the last point. One beside it takes nothing. In a batch of
     * its own, since the config is the server's; restored after the batch, however it ends.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID_REFUSED, timeoutTicks = 200)
    public static void refusedHolesBecomeVoidZones(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = TrialTestKit.zenithArena(h, TrialTestKit.K_REALM_VOID_REFUSED);
        TrialTestKit.refuseArenaChanges();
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
        int bursts = START + VoidRealm.HOLE_WARNING;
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
            CoreTests.eq(h, List.of(ZenithArena.lamp(Realm.VOID)), changed, "blocks of the throne that changed with arena changes refused: the lamp alone");
            CoreTests.eq(h, 1, k.arena().count(), "one edit of his recorded: the lamp");
            h.succeed();
        });
    }

    /** After the refused batch, however its tests ended (a timeout too): arena changes back as they were. */
    @AfterBatch(batch = VOID_REFUSED)
    public static void restoreArenaChanges(ServerLevel level) {
        TrialTestKit.restoreBatchConfig();
    }

    /**
     * The rift's guarantee on a slanted line (pure: no knight, no throne): on a 45 degree line, from a hundred origins
     * across a block and in each of the four diagonal directions, every spot where a player's box (0.6 wide) lies wholly
     * over the columns the rift opens ({@link VoidRealm#riftColumns}) stands under its warning, the line's zone as it is
     * drawn. Exact, not sampled: the columns under the box change only where its edges cross a block's edge, so for its
     * centre at whole blocks plus 0.3 or 0.7; the spots form rectangles between those values, and the warning, a rectangle
     * too, holds all of one when it holds its corners. A half width of 0.9, or a hole more at the line's end, fails it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = VOID)
    public static void riftColumnsStayUnderTheWarningOnADiagonal(GameTestHelper h) {
        double half = 0.3, y = 64; // half a player's box; any height, the warning's own
        for (int q = 0; q < 4; q++) {
            int degrees = 45 + 90 * q;
            double a = Math.toRadians(degrees);
            Vec3 dir = new Vec3(Math.sin(a), 0, Math.cos(a));
            for (int gx = 0; gx < 10; gx++) {
                for (int gz = 0; gz < 10; gz++) {
                    Vec3 from = new Vec3(gx / 10.0, y, gz / 10.0);
                    FirstAscendant.Line line = new FirstAscendant.Line(from, dir, VoidRealm.RIFT_LENGTH, VoidRealm.RIFT_HALF_WIDTH);
                    Telegraph warning = line.zone();
                    Set<Long> open = new HashSet<>();
                    int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
                    for (BlockPos col : VoidRealm.riftColumns(line, (int) y)) {
                        open.add(BlockPos.asLong(col.getX(), 0, col.getZ()));
                        minX = Math.min(minX, col.getX());
                        maxX = Math.max(maxX, col.getX());
                        minZ = Math.min(minZ, col.getZ());
                        maxZ = Math.max(maxZ, col.getZ());
                    }
                    List<Double> xs = boxEdges(minX, maxX), zs = boxEdges(minZ, maxZ);
                    int drops = 0;
                    for (int i = 0; i + 1 < xs.size(); i++) {
                        double x0 = xs.get(i), x1 = xs.get(i + 1), xm = (x0 + x1) / 2;
                        for (int j = 0; j + 1 < zs.size(); j++) {
                            double z0 = zs.get(j), z1 = zs.get(j + 1), zm = (z0 + z1) / 2;
                            boolean over = true; // every column under the box there is open
                            for (double bx : new double[]{xm - half, xm + half}) {
                                for (double bz : new double[]{zm - half, zm + half}) over &= open.contains(BlockPos.asLong((int) Math.floor(bx), 0, (int) Math.floor(bz)));
                            }
                            if (!over) continue;
                            drops++;
                            for (double x : new double[]{x0, x1}) {
                                for (double z : new double[]{z0, z1}) {
                                    if (!warning.contains(new Vec3(x, y, z))) {
                                        h.fail(String.format("a player at (%.2f, %.2f) over the rift's holes stands outside its warning (the line from (%.1f, %.1f) at %d degrees)",
                                                x, z, from.x, from.z, degrees));
                                    }
                                }
                            }
                        }
                    }
                    h.assertTrue(drops > 0, "the check sees spots where a player drops through the rift's holes (at " + degrees + " degrees)");
                }
            }
        }
        h.succeed();
    }

    /** Where a player's box centre crosses a block's edge with its own, from a block before {@code lo} to two past {@code hi}: k + 0.3 and k + 0.7. */
    private static List<Double> boxEdges(int lo, int hi) {
        List<Double> out = new ArrayList<>();
        for (int k = lo - 1; k <= hi + 2; k++) {
            out.add(k + 0.3);
            out.add(k + 0.7);
        }
        return out;
    }
}
