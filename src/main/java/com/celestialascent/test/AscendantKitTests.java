package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossCombo;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** B3a: the First Ascendant's base kit, his riposte and his damage-over-time clock (decisions E3, E4e, E6). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantKitTests {
    static final String KIT = AscendantDamageTests.KIT;
    /**
     * In the floor, so he cannot walk (VoidSovereignTests.AT), for the tests where he must stay put; he faces north, towards
     * lower z. His moves that walk the ground (the lunge, Verdict, Crown Strike's steps) are tested standing on it
     * ({@link #standing}).
     */
    static final BlockPos AT = new BlockPos(8, 1, 12);
    /** Two blocks north of him: in every melee cone of his. */
    static final Vec3 FRONT = new Vec3(8.5, 2, 10.5);
    /** The first tick a survival test player can be hurt, with a margin. */
    static final int START = 65;

    // ------------------------------------------------------------------ helpers (the realms' and the finale's tests use them too)

    /**
     * A knight loaded straight into {@code phase} (no stage change, no intro) at {@code at}, home there, facing north, raw
     * damage (legacy tuning, no per-player scaling), every move cooled ({@link AiRuleTests#idle}): tests force what he does.
     * Spawned by the test itself, not by a run's flow, so his AI never runs before the test has cooled his moves. His realm
     * held ({@code FirstAscendant.quiet}): its signature beats wait for the test to call the one it checks, and its clock
     * stands still, so in the Elements realm his blade stays frost for the whole test (Slowness rides on his hits, never
     * the tide's push or a storm jump) unless the test turns it ({@code forceElement}). Discarded when the test ends,
     * however it ends.
     */
    static FirstAscendant knight(GameTestHelper h, BlockPos at, int phase) {
        return spawn(h, h.absolutePos(at), h.absoluteVec(Vec3.atBottomCenterOf(at)), 180, phase, null);
    }

    /**
     * A knight on a placed Zenith throne (absolute centre {@code c}, from TrialTestKit.zenithArena), home C, facing south,
     * as {@link #knight} otherwise (his realm held: its beats wait, its clock stands still, the blade stays frost);
     * discarded when the test ends (his arena edits are restored then).
     */
    static FirstAscendant knightOnThrone(GameTestHelper h, BlockPos c, int phase) {
        return spawn(h, c, Vec3.atBottomCenterOf(c), 0, phase, null);
    }

    /**
     * {@link #knightOnThrone}, loaded as from a save with his standing realm in it: {@code realm} is the {@code Realm}
     * compound his save writes (FirstAscendant.addAdditionalSaveData), which his first tick's setup takes up.
     */
    static FirstAscendant knightOnThrone(GameTestHelper h, BlockPos c, int phase, CompoundTag realm) {
        return spawn(h, c, Vec3.atBottomCenterOf(c), 0, phase, realm);
    }

    /** {@link #knight} and {@link #knightOnThrone}: home and position absolute, his yaw, his phase, a saved realm or none. */
    private static FirstAscendant spawn(GameTestHelper h, BlockPos home, Vec3 pos, float yaw, int phase, @Nullable CompoundTag realm) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful would cancel his damage to players
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        if (realm != null) tag.put("Realm", realm);
        k.load(tag);
        k.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        k.setHome(home);
        k.retune(BossTuning.legacy().withPerPlayer(0));
        h.getLevel().addFreshEntity(k);
        AiRuleTests.idle(k);
        k.quiet(true);
        TrialTestKit.afterTest(h, k::discard);
        return k;
    }

    /**
     * {@link #knight} standing on the test floor (its top, y 2, or a block built on it) instead of in it, his AI held
     * ({@code setNoAi}) until the test lets him go as it forces his attack (StormTitanTests.dashGoesPastItsTarget): his
     * lunge, his Verdict and his steps walk the ground, so he must stand on it, and must not walk off before the start.
     */
    static FirstAscendant standing(GameTestHelper h, BlockPos at, int phase) {
        FirstAscendant k = knight(h, at, phase);
        k.setNoAi(true);
        return k;
    }

    /** Stone bricks from {@code from} to {@code to} (both included, relative), cleared quietly when the test ends, however it ends. */
    static void build(GameTestHelper h, BlockPos from, BlockPos to) {
        List<BlockPos> placed = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            h.setBlock(p, Blocks.STONE_BRICKS);
            placed.add(p.immutable());
        }
        TrialTestKit.afterTest(h, () -> {
            int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            for (BlockPos p : placed) h.getLevel().setBlock(h.absolutePos(p), Blocks.AIR.defaultBlockState(), quiet);
        });
    }

    /** His box touches no block (nor anything else that collides): never inside the floor, a wall, a pillar. */
    static void clearBody(GameTestHelper h, FirstAscendant k, String where) {
        h.assertTrue(h.getLevel().noCollision(k, k.getBoundingBox()), "his body is clear " + where + ", at " + h.relativeVec(k.position()));
    }

    /** A sturdy (100 health) survival player standing still at {@code rel}, removed when the test ends. */
    static ServerPlayer victim(GameTestHelper h, Vec3 rel) {
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, rel);
        TrialArenaMechanicsTests.sturdy(p);
        TrialArenaMechanicsTests.stand(p);
        TrialTestKit.afterTest(h, () -> CoreTests.removePlayers(h, p));
        return p;
    }

    /** Pins the knight on the player, each tick. */
    static void target(GameTestHelper h, CelestialBoss boss, ServerPlayer p) {
        AiRuleTests.pin(boss, p);
        boss.setTarget(p);
        h.onEachTick(() -> {
            if (boss.isAlive()) boss.setTarget(p);
        });
        TrialTestKit.afterTest(h, () -> AiRuleTests.unpin(boss));
    }

    static void near(GameTestHelper h, float expected, float actual, String what) {
        if (Math.abs(expected - actual) > 0.01f) h.fail(what + ": expected " + expected + " but was " + actual);
    }

    /**
     * Called on the tick before one of his hits: fails unless a warning of his over {@code at} holds to that hit, a filling
     * zone in {@code colour} (not a steady channel, which has no fill or pulse and fades out over its last ticks) with at
     * least one tick of its life to go. It still stands, filled and pulsing, as his next tick deals the hit: he ticks
     * before the zones he spawned, and a zone's own tick takes it away only at the end of its life. Returns that zone.
     */
    static WarningZone standsOnTheHit(GameTestHelper h, Vec3 at, int colour, String what) {
        List<WarningZone> over = h.getLevel().getEntitiesOfClass(WarningZone.class, new AABB(at, at).inflate(24),
                z -> !z.isRemoved() && z.telegraph().contains(at));
        for (WarningZone z : over) if (!z.isSteady() && z.color() == (colour & 0xFFFFFF) && z.life() - z.age() >= 1) return z;
        StringBuilder seen = new StringBuilder();
        for (WarningZone z : over) {
            seen.append(String.format(" [%s %s #%06X age %d of %d]", z.shape(), z.isSteady() ? "steady" : "filling", z.color(), z.age(), z.life()));
        }
        h.fail(String.format("%s: no filling #%06X warning over %s; there:%s", what, colour & 0xFFFFFF, h.relativeVec(at), seen.length() == 0 ? " none" : seen));
        return null; // not reached: fail throws
    }

    /**
     * Every warning zone that joins the test's level inside {@code box} from now until the test ends, in the order they
     * came (a listener of the test's own, taken off the bus when the test ends, however it ends).
     */
    static List<WarningZone> zonesMadeIn(GameTestHelper h, AABB box) {
        List<WarningZone> made = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.EntityJoinLevelEvent> note = e -> {
            if (e.getLevel() == h.getLevel() && e.getEntity() instanceof WarningZone z && box.contains(z.position())) made.add(z);
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, false,
                net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, note);
        TrialTestKit.afterTest(h, () -> net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(note));
        return made;
    }

    /** The registered boss type of a ladder id. */
    static net.minecraft.world.entity.EntityType<?> type(String boss) {
        return BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, boss));
    }

    // ------------------------------------------------------------------ tests

    /**
     * The base kit on every realm phase and never in stage 5, the lunge his gap closer, the combo, and the survey walking
     * his four realm phases while the other ten keep their three stages (decision E4h).
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT)
    public static void baseKitInEveryRealmAndTheCombo(GameTestHelper h) {
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        for (String id : FirstAscendant.BASE_KIT) {
            BossAttack a = k.attack(id);
            h.assertTrue(a != null, id + " registered");
            for (int p = 0; p <= 3; p++) h.assertTrue(a.allowedIn(p), id + " in realm phase " + p);
            h.assertFalse(a.allowedIn(FirstAscendant.ASCENDED), id + " stays out of stage 5 (B3b's finale)");
        }
        h.assertTrue(k.attack("ascendant_lunge").isGapCloser(), "the lunge answers ranged play");
        h.assertTrue(k.combo(FirstAscendant.COMBO) != null, "lunge, crown, verdict as a combo");
        CoreTests.eq(h, 4, AttackSurvey.lastStage(k), "the survey walks his four realm phases and his ascended form (0 to 4)");
        for (String boss : BossReference.BOSSES) {
            if (boss.equals("first_ascendant")) continue;
            CelestialBoss b = (CelestialBoss) type(boss).create(h.getLevel());
            CoreTests.eq(h, 2, AttackSurvey.lastStage(b), boss + " keeps its three stages in the survey");
            b.discard();
        }
        k.discard();
        h.succeed();
    }

    /**
     * Crown Strike: three strikes on a player before him, 14, 14 and 18, each once. The warning of each later strike holds
     * to it: on the tick before the second and the third strike a filling gold cone stands over the player.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void crownComboStrikesThreeTimes(GameTestHelper h) {
        FirstAscendant k = knight(h, AT, 0);
        ServerPlayer p = victim(h, FRONT);
        target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("crown_combo", p));
        // Forced at START, his attack's tick 0 comes on START + 1: strike n on START + 1 + CROWN_WINDUP + n x STRIKE_EVERY.
        for (int n = 1; n <= 2; n++) {
            int strike = n;
            h.runAfterDelay(START + FirstAscendant.CROWN_WINDUP + n * FirstAscendant.STRIKE_EVERY,
                    () -> standsOnTheHit(h, p.position(), FirstAscendant.GOLD, "the warning of strike " + (strike + 1)));
        }
        h.runAfterDelay(START + 60, () -> {
            near(h, AscendantDamage.CROWN_1 + AscendantDamage.CROWN_2 + AscendantDamage.CROWN_3, dealt[0], "three strikes");
            h.succeed();
        });
    }

    /**
     * Crown Strike in the Void realm (phase index 3): the lowered strikes, 11, 11 and 16, so that the attack and its shadow
     * keep R2, each once. Standing on the floor, he steps forward with his second and third strikes (0.6 each), and each
     * strike comes from the cone its warning showed.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void crownComboIsLoweredInTheVoidRealm(GameTestHelper h) {
        FirstAscendant k = standing(h, new BlockPos(8, 2, 12), 3);
        ServerPlayer p = victim(h, new Vec3(8.5, 2, 9.5));
        target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        Vec3[] from = {null};
        h.runAfterDelay(START, () -> {
            from[0] = k.position();
            k.setNoAi(false);
            k.forceAttack("crown_combo", p);
        });
        h.runAfterDelay(START + FirstAscendant.CROWN_WINDUP + FirstAscendant.CROWN_ACTIVE + 4, () -> { // his recovery: he holds still
            CoreTests.eq(h, 3, k.phase(), "the Void realm's stage");
            near(h, AscendantDamage.CROWN_1_P4 + AscendantDamage.CROWN_2_P4 + AscendantDamage.CROWN_3_P4, dealt[0], "three lowered strikes");
            double went = k.position().subtract(from[0]).horizontalDistance();
            h.assertTrue(Math.abs(went - 2 * FirstAscendant.CROWN_STEP) < 0.05, "two steps of 0.6 forward: " + went);
            clearBody(h, k, "after his steps");
            h.succeed();
        });
    }

    /**
     * Crown Strike's blocked step: a 3-high pillar right before him, in the way of his 0.6 steps. He never
     * steps; every cone his warnings draw has its apex where he stands, and the hits are the drawn cones': a player inside
     * them, beside the pillar, takes all three strikes, and his target 5 out (beyond the drawn reach of 4.5, inside a cone
     * a step further on) takes nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void crownStepBlockedKeepsTheConeWhereHeStands(GameTestHelper h) {
        build(h, new BlockPos(8, 2, 11), new BlockPos(8, 4, 11)); // the pillar: its south face at z 12, his front at 12.05
        FirstAscendant k = standing(h, new BlockPos(8, 2, 12), 0);
        ServerPlayer out = victim(h, new Vec3(8.5, 2, 7.5)); // straight ahead, 5 out
        ServerPlayer in = victim(h, new Vec3(6.5, 2, 10.5)); // 2.8 out, 45 degrees off his aim
        target(h, k, out);
        float[] onOut = TrialArenaMechanicsTests.tracker(h, k, out);
        float[] onIn = TrialArenaMechanicsTests.tracker(h, k, in);
        Vec3[] from = {null};
        Set<Integer> cones = new HashSet<>();
        h.onEachTick(() -> {
            if (from[0] == null) return;
            for (WarningZone z : h.getLevel().getEntitiesOfClass(WarningZone.class, k.getBoundingBox().inflate(8),
                    z -> z.shape() == Telegraph.Shape.CONE && !z.isRemoved())) {
                cones.add(z.getId());
                double off = Math.hypot(z.getX() - k.getX(), z.getZ() - k.getZ());
                if (off > 1e-3) h.fail("a cone drawn " + off + " from where he stands");
            }
        });
        h.runAfterDelay(START, () -> {
            from[0] = k.position();
            k.setNoAi(false);
            k.forceAttack("crown_combo", out);
        });
        h.runAfterDelay(START + FirstAscendant.CROWN_WINDUP + FirstAscendant.CROWN_ACTIVE + 4, () -> { // his recovery
            double went = k.position().subtract(from[0]).horizontalDistance();
            h.assertTrue(went < 1e-3, "no step into the pillar: " + went);
            clearBody(h, k, "before the pillar");
            CoreTests.eq(h, 3, cones.size(), "three cones drawn, one a strike");
            near(h, AscendantDamage.CROWN_1 + AscendantDamage.CROWN_2 + AscendantDamage.CROWN_3, onIn[0], "three strikes inside the drawn cones");
            near(h, 0, onOut[0], "nothing outside them");
            h.succeed();
        });
    }

    /**
     * Crown Strike's rim check: at the edge of a 4-high platform, facing out over it, his steps never take
     * him off. He may stand out over the edge as far as his box still rests on the platform (as vanilla holds him), never
     * farther: his feet stay on the platform's top all through the attack, his body clear.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void crownStepNeverLeavesTheEdge(GameTestHelper h) {
        build(h, new BlockPos(5, 2, 10), new BlockPos(11, 5, 15)); // the platform: 4 high, its top at y 6, its north edge at z 10
        FirstAscendant k = standing(h, new BlockPos(8, 6, 10), 0); // his centre half a block from the edge
        ServerPlayer p = victim(h, new Vec3(8.5, 2, 6.5)); // down on the floor, before him
        target(h, k, p);
        boolean[] going = {false};
        h.onEachTick(() -> {
            if (!going[0]) return;
            Vec3 at = h.relativeVec(k.position());
            if (Math.abs(at.y - 6) > 0.05) h.fail("he left the platform's top: " + at);
        });
        h.runAfterDelay(START, () -> {
            going[0] = true;
            k.setNoAi(false);
            k.forceAttack("crown_combo", p);
        });
        h.runAfterDelay(START + FirstAscendant.CROWN_WINDUP + FirstAscendant.CROWN_ACTIVE + 4, () -> { // his recovery
            Vec3 at = h.relativeVec(k.position());
            h.assertTrue(at.z > 10 - k.getBbWidth() / 2 + 0.01, "his box still rests on the platform: " + at);
            clearBody(h, k, "at the edge");
            h.succeed();
        });
    }

    /**
     * Crown Strike's step is checked again as he takes it (a Void hole opens on its own beat, so the ground can go between
     * a step being decided and taken): on a 4-high platform he stands across the line between two blocks, his centre on
     * it, facing out over the one before him. His first strike decides his next 0.6 step over intact ground; before his
     * second strike the ground before him goes, the block under his front half and the one beyond it, down to the floor.
     * The step, checked again, is not taken: he holds his place (the block behind still bears him) and his feet stay on
     * the platform's top all through the attack. Taken unchecked, it would leave his whole box over the gap.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void crownStepRechecksTheGroundAsHeTakesIt(GameTestHelper h) {
        build(h, new BlockPos(5, 2, 9), new BlockPos(11, 5, 15)); // the platform: 4 high, its top at y 6
        FirstAscendant k = standing(h, new BlockPos(8, 6, 13), 0);
        Vec3 at = h.absoluteVec(new Vec3(8.5, 6, 13.0)); // his box from z 12.55 to 13.45: on the blocks at z 12 and 13
        k.moveTo(at.x, at.y, at.z, 180, 0);
        ServerPlayer p = victim(h, new Vec3(8.5, 2, 4.5)); // down on the floor, before him
        target(h, k, p);
        boolean[] going = {false};
        h.onEachTick(() -> {
            if (!going[0]) return;
            Vec3 now = h.relativeVec(k.position());
            if (Math.abs(now.y - 6) > 0.05) h.fail("he left the platform's top: " + now);
        });
        Vec3[] from = {null};
        h.runAfterDelay(START, () -> {
            from[0] = k.position();
            going[0] = true;
            k.setNoAi(false);
            k.forceAttack("crown_combo", p);
        });
        // After his first strike (START + 1 + CROWN_WINDUP) decided the step, before his second takes it: the ground before
        // him goes, the blocks at z 11 and 12 under the platform's whole width, its four layers.
        h.runAfterDelay(START + FirstAscendant.CROWN_WINDUP + FirstAscendant.STRIKE_EVERY / 2, () -> {
            for (BlockPos q : BlockPos.betweenClosed(new BlockPos(5, 2, 11), new BlockPos(11, 5, 12))) h.setBlock(q, Blocks.AIR);
        });
        h.runAfterDelay(START + FirstAscendant.CROWN_WINDUP + FirstAscendant.CROWN_ACTIVE + 4, () -> { // his recovery
            double went = k.position().subtract(from[0]).horizontalDistance();
            h.assertTrue(went < 1e-3, "no step over the ground that went: " + went);
            h.assertTrue(Math.abs(h.relativeVec(k.position()).y - 6) < 0.05, "his feet still on the platform's top: " + h.relativeVec(k.position()));
            clearBody(h, k, "where he holds");
            h.succeed();
        });
    }

    /**
     * Verdict from a 1-block dais (as every fight starts on the throne's): he leaps down onto his target on the floor and
     * lands there, his body clear; the slam hits there (30), the ring wave a player 5 blocks off (22), each once.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void verdictSlamsAndRings(GameTestHelper h) {
        build(h, new BlockPos(5, 2, 11), new BlockPos(11, 2, 13)); // the dais: 7 x 3, a block high
        FirstAscendant k = standing(h, new BlockPos(8, 3, 12), 0);
        ServerPlayer a = victim(h, new Vec3(8.5, 2, 7.5));
        ServerPlayer b = victim(h, new Vec3(8.5, 2, 2.5));
        target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> {
            k.setNoAi(false);
            k.forceAttack("verdict", a);
        });
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + FirstAscendant.VERDICT_ACTIVE + 4, () -> { // his recovery
            near(h, AscendantDamage.VERDICT_SLAM, onA[0], "the slam on his landing spot");
            near(h, AscendantDamage.VERDICT_RING, onB[0], "the ring wave");
            h.assertTrue(k.position().distanceTo(a.position()) < 1.5, "he landed on his target, down on the floor: " + h.relativeVec(k.position()));
            clearBody(h, k, "where he landed");
            h.succeed();
        });
    }

    /**
     * Verdict on a player standing on a 2-high block: he lands on top of it, his feet on its top and his body clear, never
     * in the block; the slam hits the player there.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void verdictLandsOnARaisedTarget(GameTestHelper h) {
        build(h, new BlockPos(8, 2, 7), new BlockPos(8, 3, 7)); // a column two blocks high, its top at y 4
        FirstAscendant k = standing(h, new BlockPos(8, 2, 12), 0);
        ServerPlayer a = victim(h, new Vec3(8.5, 4, 7.5));
        target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        h.runAfterDelay(START, () -> {
            k.setNoAi(false);
            k.forceAttack("verdict", a);
        });
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + FirstAscendant.VERDICT_ACTIVE + 4, () -> { // his recovery
            Vec3 at = h.relativeVec(k.position());
            h.assertTrue(Math.abs(at.y - 4) < 0.05, "his feet on the column's top (y 4), not at his own height: " + at);
            h.assertTrue(Math.hypot(k.getX() - a.getX(), k.getZ() - a.getZ()) < 1.0, "on his target's spot: " + at);
            clearBody(h, k, "on the column");
            near(h, AscendantDamage.VERDICT_SLAM, onA[0], "the slam on the raised target");
            h.succeed();
        });
    }

    /**
     * The warning is Verdict's contract (the coordinator's decision): a block put where his body would
     * land, during the windup, after the warning was drawn there. At the impact the landing no longer fits: he stays where
     * he stands and the slam fizzles, dust and sound only. Nobody is hit: not the target on the drawn spot, nor a player
     * beside him (within a slam's reach of him, and inside the drawn ring).
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void verdictFizzlesWhenItsLandingIsTaken(GameTestHelper h) {
        FirstAscendant k = standing(h, new BlockPos(8, 2, 12), 0);
        ServerPlayer a = victim(h, new Vec3(8.5, 2, 7.5)); // his target, 5 out: the landing
        ServerPlayer beside = victim(h, new Vec3(10.5, 2, 12.5)); // 2 east of him, 5.4 from the landing
        target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onBeside = TrialArenaMechanicsTests.tracker(h, k, beside);
        Vec3[] from = {null};
        h.runAfterDelay(START, () -> {
            from[0] = k.position();
            k.setNoAi(false);
            k.forceAttack("verdict", a);
        });
        // Over a's head (a stands up to 3.8), where his body (3 high from the floor at 2) would be.
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP / 2, () -> build(h, new BlockPos(8, 4, 7), new BlockPos(8, 4, 7)));
        h.runAfterDelay(START + FirstAscendant.VERDICT_WINDUP + FirstAscendant.VERDICT_ACTIVE + 4, () -> { // his recovery
            h.assertTrue(k.position().distanceTo(from[0]) < 1e-3, "he stayed where he stands: " + h.relativeVec(k.position()));
            clearBody(h, k, "where he stands");
            near(h, 0, onA[0], "the slam fizzled: nothing on the drawn spot");
            near(h, 0, onBeside[0], "nothing on the player beside him");
            h.succeed();
        });
    }

    /**
     * Ascendant Lunge from a 1-block dais (as every fight starts on the throne's): he steps down onto the floor and slides
     * his full 12 blocks along the warning line, the slide itself carrying him, and ends on the floor with his body clear;
     * a player 8 blocks out on the line takes 24 once, as he passes. Only the way swept so far is hit: a
     * player 11 blocks out is still unhit after his first active tick, and is hit only once he has swept to them. The
     * line's warning stands through the slide: on the tick before that player is hit (the slide's last) a filling gold line
     * still stands over them.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void lungeHitsAlongItsLine(GameTestHelper h) {
        build(h, new BlockPos(5, 2, 13), new BlockPos(11, 2, 15)); // the dais: 7 x 3, a block high
        FirstAscendant k = standing(h, new BlockPos(8, 3, 14), 0);
        ServerPlayer p = victim(h, new Vec3(8.5, 2, 6.5));
        ServerPlayer far = victim(h, new Vec3(8.5, 2, 3.5)); // 11 blocks out on the line
        target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        float[] onFar = TrialArenaMechanicsTests.tracker(h, k, far);
        Vec3[] from = {null};
        // Each tick: how far he has gone along the line (north), and whether the far player is hit by now. The hit counts
        // whether the tracker's heal ran before this callback this tick (its count) or not yet (the health lost).
        double[] firstMove = {-1}, firstHit = {-1};
        boolean[] hitOnFirstMove = {false};
        h.onEachTick(() -> {
            if (from[0] == null) return;
            double went = from[0].z - k.getZ();
            boolean hit = onFar[0] > 0 || far.getHealth() < far.getMaxHealth();
            if (firstMove[0] < 0 && went > 0.5) {
                firstMove[0] = went;
                hitOnFirstMove[0] = hit;
            }
            if (firstHit[0] < 0 && hit) firstHit[0] = went;
        });
        h.runAfterDelay(START, () -> {
            from[0] = k.position();
            k.setNoAi(false);
            k.forceAttack("ascendant_lunge", p);
        });
        // Forced at START, his attack's tick 0 comes on START + 1: the slide's last tick, 2 blocks a tick from the impact,
        // reaches 12 (and the player 11 out) on START + 1 + LUNGE_WINDUP + LUNGE_ACTIVE - 1.
        h.runAfterDelay(START + FirstAscendant.LUNGE_WINDUP + FirstAscendant.LUNGE_ACTIVE - 1,
                () -> standsOnTheHit(h, far.position(), FirstAscendant.GOLD, "the line's warning as the slide reaches the player 11 out"));
        h.runAfterDelay(START + FirstAscendant.LUNGE_WINDUP + FirstAscendant.LUNGE_ACTIVE + 4, () -> { // his recovery
            near(h, (float) FirstAscendant.LUNGE_LENGTH, (float) k.lungeLength(), "his line: the full 12 blocks");
            double went = k.position().subtract(from[0]).horizontalDistance();
            h.assertTrue(Math.abs(went - FirstAscendant.LUNGE_LENGTH) < 0.6, "he slid his 12 blocks: " + went);
            h.assertTrue(Math.abs(h.relativeVec(k.position()).y - 2) < 0.05, "down off the dais, on the floor: " + h.relativeVec(k.position()));
            clearBody(h, k, "at the lunge's end");
            near(h, AscendantDamage.LUNGE, dealt[0], "the lunge, once");
            h.assertTrue(firstMove[0] > 0 && firstMove[0] < 11 - 1, "his first active tick took him part of the way: " + firstMove[0]);
            h.assertFalse(hitOnFirstMove[0], "the player 11 out is still unhit after his first active tick");
            h.assertTrue(firstHit[0] >= 11 - 0.01, "the player 11 out is hit only once he has swept to them, not at " + firstHit[0]);
            near(h, AscendantDamage.LUNGE, onFar[0], "the player 11 out, once");
            h.succeed();
        });
    }

    /**
     * The live re-walk: a 3-high wall raised across his clear 12-block line during the windup, after the
     * warning showed all 12. The warning stays the 12 it showed; his slide, walked again each tick, stops before the wall
     * with his body clear, and the player behind it takes nothing: nothing past where he got is hit.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void lungeStopsAtAWallRaisedInItsWindup(GameTestHelper h) {
        FirstAscendant k = standing(h, new BlockPos(8, 2, 14), 0);
        ServerPlayer behind = victim(h, new Vec3(8.5, 2, 4.5));
        target(h, k, behind);
        float[] onBehind = TrialArenaMechanicsTests.tracker(h, k, behind);
        h.runAfterDelay(START, () -> {
            k.setNoAi(false);
            k.forceAttack("ascendant_lunge", behind);
        });
        h.runAfterDelay(START + FirstAscendant.LUNGE_WINDUP / 2, () -> {
            near(h, (float) FirstAscendant.LUNGE_LENGTH, (float) k.lungeLength(), "the warning showed the full 12 blocks");
            build(h, new BlockPos(3, 2, 7), new BlockPos(13, 4, 7)); // the wall's south face at z 8
        });
        h.runAfterDelay(START + FirstAscendant.LUNGE_WINDUP + FirstAscendant.LUNGE_ACTIVE + 4, () -> { // his recovery
            near(h, (float) FirstAscendant.LUNGE_LENGTH, (float) k.lungeLength(), "the warning is the 12 blocks it showed");
            double z = h.relativeVec(k.position()).z;
            h.assertTrue(z >= 8 + k.getBbWidth() / 2 - 0.01, "stopped before the wall, at z " + z);
            h.assertTrue(z < 14.5 - 4, "he slid up to the wall, at z " + z);
            clearBody(h, k, "before the wall");
            near(h, 0, onBehind[0], "the player behind the wall takes nothing");
            h.succeed();
        });
    }

    /**
     * The live re-walk over ground that goes (the Void realm's holes rely on it): his lunge along
     * a 3-high causeway, a 3-wide trench cut across it during the windup, after the warning showed all 12. Walked again
     * each tick, his slide stops at the trench's edge, his centre still over the causeway, his feet on its top and his
     * body clear; the player across the trench takes nothing. (A slide that only moved him would carry him on: vanilla's
     * collision stops him at a wall, but not at a hole.)
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void lungeStopsAtAHoleOpenedInItsWindup(GameTestHelper h) {
        build(h, new BlockPos(6, 2, 0), new BlockPos(10, 4, 15)); // the causeway: 5 wide, 3 high, its top at y 5
        FirstAscendant k = standing(h, new BlockPos(8, 5, 14), 0);
        ServerPlayer across = victim(h, new Vec3(8.5, 5, 3.5));
        target(h, k, across);
        float[] onAcross = TrialArenaMechanicsTests.tracker(h, k, across);
        h.runAfterDelay(START, () -> {
            k.setNoAi(false);
            k.forceAttack("ascendant_lunge", across);
        });
        h.runAfterDelay(START + FirstAscendant.LUNGE_WINDUP / 2, () -> {
            near(h, (float) FirstAscendant.LUNGE_LENGTH, (float) k.lungeLength(), "the warning showed the full 12 blocks");
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(6, 2, 6), new BlockPos(10, 4, 8))) h.setBlock(p, Blocks.AIR); // the trench, z 6 to 8
        });
        h.runAfterDelay(START + FirstAscendant.LUNGE_WINDUP + FirstAscendant.LUNGE_ACTIVE + 4, () -> { // his recovery
            Vec3 at = h.relativeVec(k.position());
            h.assertTrue(Math.abs(at.y - 5) < 0.05, "his feet still on the causeway's top: " + at);
            h.assertTrue(at.z >= 9 - 0.01, "stopped at the trench's edge, his centre over the causeway: " + at);
            h.assertTrue(at.z < 14.5 - 4, "he slid up to the trench: " + at);
            clearBody(h, k, "at the trench's edge");
            near(h, 0, onAcross[0], "the player across the trench takes nothing");
            h.succeed();
        });
    }

    /**
     * An exact 3-block gap is room: under a ceiling exactly his 3 blocks over the floor, over him and his
     * whole line, he may lunge (as vanilla lets him stand there): its condition lets it start, his line is the full 12
     * blocks, and he slides them with his body clear.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void lungeFitsUnderAnExactThreeBlockCeiling(GameTestHelper h) {
        build(h, new BlockPos(6, 5, 1), new BlockPos(10, 5, 15)); // the ceiling: its underside at y 5, 3 over the floor's top
        FirstAscendant k = standing(h, new BlockPos(8, 2, 14), 0);
        ServerPlayer p = victim(h, new Vec3(8.5, 2, 1.5));
        target(h, k, p);
        Vec3[] from = {null};
        h.runAfterDelay(START, () -> {
            BossAttack lunge = k.attack("ascendant_lunge");
            k.setCooldown(lunge, 0);
            h.assertTrue(k.canStart(lunge, p), "room for the lunge under the exact 3-block ceiling");
            from[0] = k.position();
            k.setNoAi(false);
            k.forceAttack(lunge, p);
        });
        h.runAfterDelay(START + FirstAscendant.LUNGE_WINDUP + FirstAscendant.LUNGE_ACTIVE + 4, () -> { // his recovery
            near(h, (float) FirstAscendant.LUNGE_LENGTH, (float) k.lungeLength(), "his line: the full 12 blocks under the ceiling");
            double went = k.position().subtract(from[0]).horizontalDistance();
            h.assertTrue(Math.abs(went - FirstAscendant.LUNGE_LENGTH) < 0.6, "he slid his 12 blocks: " + went);
            clearBody(h, k, "under the ceiling");
            h.succeed();
        });
    }

    /**
     * No lunge without room: a 3-high wall a block before him, his target beyond it. The lunge, and the
     * combo it leads, cannot start; his AI, free to pick with only those two off cooldown, never starts it (he holds his
     * place meanwhile). Once the wall goes, the lunge may start, and his AI starts it.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 300)
    public static void noLungeWithoutRoom(GameTestHelper h) {
        BlockPos wallFrom = new BlockPos(3, 2, 10), wallTo = new BlockPos(13, 4, 10);
        build(h, wallFrom, wallTo); // its south face at z 11, a block before his front (12.05)
        FirstAscendant k = standing(h, new BlockPos(8, 2, 12), 0);
        k.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0); // he holds his place while his AI picks
        ServerPlayer p = victim(h, new Vec3(8.5, 2, 2.5)); // 10 out: in the lunge's range and the combo's
        target(h, k, p);
        BossAttack lunge = k.attack("ascendant_lunge");
        BossCombo combo = k.combo(FirstAscendant.COMBO);
        int open = START + 55; // a fresh boss's 40-tick global cooldown first: his AI picks for the last 15 of these
        long[] started = {-1};
        h.onEachTick(() -> {
            BossAttack a = k.currentAttack();
            if (started[0] < 0 && a != null && a.id.equals(lunge.id)) started[0] = h.getTick();
        });
        h.runAfterDelay(START, () -> {
            k.setCooldown(lunge, 0);
            h.assertFalse(k.canStart(lunge, p), "no lunge with a block of room");
            h.assertFalse(k.canStart(combo, p), "nor the combo it leads");
            k.setNoAi(false);
        });
        h.runAfterDelay(open, () -> {
            h.assertTrue(started[0] < 0, "never started with the wall before him, at tick " + started[0]);
            near(h, 0, (float) k.lungeLength(), "no lunge line was ever drawn");
            for (BlockPos q : BlockPos.betweenClosed(wallFrom, wallTo)) h.setBlock(q, Blocks.AIR);
            h.assertTrue(k.canStart(lunge, p), "with the wall gone, room for the lunge");
        });
        h.runAfterDelay(open + 15, () -> {
            h.assertTrue(started[0] >= open, "with the wall gone his AI starts it: at tick " + started[0]);
            h.succeed();
        });
    }

    /**
     * A 3-high wall across the lunge's way: his line ends short of it (the warning shows the shortened line), he stops
     * before it with his body clear, never in it or past it; the player before the wall is hit, the one behind it takes
     * nothing.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void lungeStopsShortOfAWall(GameTestHelper h) {
        build(h, new BlockPos(3, 2, 7), new BlockPos(13, 4, 7)); // the wall's south face at z 8
        FirstAscendant k = standing(h, new BlockPos(8, 2, 14), 0);
        ServerPlayer before = victim(h, new Vec3(8.5, 2, 10.5));
        ServerPlayer behind = victim(h, new Vec3(8.5, 2, 4.5));
        target(h, k, behind);
        float[] onBefore = TrialArenaMechanicsTests.tracker(h, k, before);
        float[] onBehind = TrialArenaMechanicsTests.tracker(h, k, behind);
        h.runAfterDelay(START, () -> {
            k.setNoAi(false);
            k.forceAttack("ascendant_lunge", behind);
        });
        h.runAfterDelay(START + FirstAscendant.LUNGE_WINDUP + FirstAscendant.LUNGE_ACTIVE + 4, () -> { // his recovery
            double clear = 14.5 - 8 - k.getBbWidth() / 2; // from his start to where his front meets the wall
            h.assertTrue(k.lungeLength() > 0 && k.lungeLength() <= clear + 1e-6, "his line ends short of the wall: " + k.lungeLength());
            double z = h.relativeVec(k.position()).z;
            h.assertTrue(z >= 8 + k.getBbWidth() / 2 - 0.01, "stopped before the wall, at z " + z);
            clearBody(h, k, "before the wall");
            near(h, AscendantDamage.LUNGE, onBefore[0], "the player before the wall is hit");
            near(h, 0, onBehind[0], "the player behind the wall takes nothing");
            h.succeed();
        });
    }

    /**
     * Riposte (decision E6): in the 30-tick window a player's hit is refused (no health lost) and its attacker recorded
     * once. A trident a player throws at him is refused the same way and its thrower recorded, and the trident is left to
     * vanilla: it bounces off and is still there the tick after its hit (never deleted with its item). At the window's end
     * each recorded player within 16 blocks takes 36 once (their damage immunity reset every tick, so a second counter
     * would show), the thrower as a melee hitter; one farther away, and a bystander who never struck him, take nothing.
     * Damage without a player attacker still lands; and the stance never comes twice in a row.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 300)
    public static void riposteRefusesHitsAndCountersEachHitterOnce(GameTestHelper h) {
        FirstAscendant k = knight(h, AT, 0);
        ServerPlayer a = victim(h, FRONT);
        ServerPlayer b = victim(h, new Vec3(6.5, 2, 11.5));
        // On a pillar in the floor's corner, 16.5 blocks from him (more than COUNTER_REACH 16): on this test's own floor.
        build(h, new BlockPos(0, 2, 0), new BlockPos(0, 8, 0));
        ServerPlayer far = victim(h, new Vec3(0.5, 9, 0.5));
        ServerPlayer thrower = victim(h, new Vec3(14.5, 2, 12.5));
        ServerPlayer bystander = victim(h, new Vec3(10.5, 2, 14.5));
        target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        float[] onFar = TrialArenaMechanicsTests.tracker(h, k, far);
        float[] onThrower = TrialArenaMechanicsTests.tracker(h, k, thrower);
        float[] onBystander = TrialArenaMechanicsTests.tracker(h, k, bystander);
        BossAttack riposte = k.attack("riposte_stance");
        int open = START + FirstAscendant.RIPOSTE_WINDUP + 2;
        int countered = START + FirstAscendant.RIPOSTE_WINDUP + FirstAscendant.RIPOSTE_WINDOW + 10;
        ThrownTrident[] trident = {null};
        float[] atThrow = {0};
        long[] hitAt = {-1};
        h.onEachTick(() -> {
            long now = h.getTick();
            if (now < open || now > countered) return;
            for (ServerPlayer p : List.of(a, b, thrower, bystander)) p.invulnerableTime = 0; // a second counter would land
            if (trident[0] == null) return;
            if (hitAt[0] < 0) {
                if (k.riposteHitters().contains(thrower.getUUID())) hitAt[0] = now;
            } else if (now == hitAt[0] + 1) {
                h.assertFalse(trident[0].isRemoved(), "the trident is not deleted: it bounced off (the tick after its hit)");
            }
        });
        h.runAfterDelay(START, () -> k.forceAttack(riposte, a));
        h.runAfterDelay(open, () -> {
            h.assertTrue(k.riposteOpen(), "the window is open");
            atThrow[0] = k.getHealth();
            // Thrown from the east at his chest, clear of the other players.
            ThrownTrident t = new ThrownTrident(h.getLevel(), thrower, new ItemStack(Items.TRIDENT));
            t.setPos(k.getX() + 2.5, k.getY() + k.getBbHeight() * 0.8, k.getZ());
            t.setDeltaMovement(-1.5, 0, 0);
            h.getLevel().addFreshEntity(t);
            trident[0] = t;
            TrialTestKit.afterTest(h, t::discard);
        });
        h.runAfterDelay(open + 8, () -> {
            h.assertTrue(hitAt[0] >= 0, "the trident hit him and its thrower is recorded");
            near(h, atThrow[0], k.getHealth(), "no health lost to the refused trident");
            h.assertFalse(trident[0].isRemoved(), "the trident is still there");
            float before = k.getHealth();
            k.invulnerableTime = 0;
            h.assertFalse(k.hurt(a.damageSources().playerAttack(a), 10), "a's blow is refused");
            k.invulnerableTime = 0;
            h.assertFalse(k.hurt(b.damageSources().playerAttack(b), 10), "b's blow is refused");
            k.invulnerableTime = 0;
            h.assertFalse(k.hurt(b.damageSources().playerAttack(b), 10), "b's second blow too");
            k.invulnerableTime = 0;
            h.assertFalse(k.hurt(far.damageSources().playerAttack(far), 10), "the far player's blow too");
            near(h, before, k.getHealth(), "no health lost to refused blows");
            CoreTests.eq(h, 4, k.riposteHitters().size(), "a, b (once for two blows), the far player and the thrower recorded");
            h.assertFalse(k.riposteHitters().contains(bystander.getUUID()), "the bystander never struck him");
            k.invulnerableTime = 0;
            h.assertTrue(k.hurt(h.getLevel().damageSources().magic(), 4), "damage without a player attacker lands");
        });
        h.runAfterDelay(countered, () -> {
            near(h, AscendantDamage.RIPOSTE, onA[0], "a's counter, once");
            near(h, AscendantDamage.RIPOSTE, onB[0], "b's counter, once for two blows");
            near(h, AscendantDamage.RIPOSTE, onThrower[0], "the thrower's counter, once, as a melee hitter's");
            near(h, 0, onFar[0], "no counter beyond 16 blocks");
            near(h, 0, onBystander[0], "no counter for a bystander who never struck him");
            h.assertFalse(k.riposteOpen(), "the window closed");
        });
        h.runAfterDelay(START + 80, () -> {
            k.setCooldown(riposte, 0);
            h.assertFalse(k.canStart(riposte, a), "never twice in a row");
            k.forceAttack("crown_combo", a);
        });
        h.runAfterDelay(START + 140, () -> {
            k.setCooldown(riposte, 0);
            h.assertTrue(k.canStart(riposte, a), "after another attack it may come again");
            h.succeed();
        });
    }

    /**
     * One damage-over-time clock (decision E4e): a pulse lands, a second one in the same 20 ticks does not, from any
     * source of his; after 20 ticks one lands again.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void dotGateSharesOneClock(GameTestHelper h) {
        FirstAscendant k = knight(h, AT, 0);
        ServerPlayer p = victim(h, new Vec3(2.5, 2, 2.5));
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> {
            p.invulnerableTime = 0;
            h.assertTrue(k.dot().strike(k, p, AscendantDamage.MAGMA_PULSE), "the first pulse lands");
            p.invulnerableTime = 0;
            h.assertFalse(k.dot().strike(k, p, AscendantDamage.HOLE_EDGE), "another source in the same second does not");
        });
        h.runAfterDelay(START + AscendantDamage.DOT_GATE - 5, () -> {
            p.invulnerableTime = 0;
            h.assertFalse(k.dot().strike(k, p, AscendantDamage.MAGMA_PULSE), "still inside the gate");
        });
        h.runAfterDelay(START + AscendantDamage.DOT_GATE + 1, () -> {
            p.invulnerableTime = 0;
            h.assertTrue(k.dot().strike(k, p, AscendantDamage.AFTERGLOW), "past the gate a pulse lands again");
        });
        h.runAfterDelay(START + AscendantDamage.DOT_GATE + 4, () -> {
            near(h, AscendantDamage.MAGMA_PULSE + AscendantDamage.AFTERGLOW, dealt[0], "two pulses landed");
            h.succeed();
        });
    }
}
