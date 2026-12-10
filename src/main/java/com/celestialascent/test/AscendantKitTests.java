package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.AscendantDamage;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.CelestialBoss;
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
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** B3a Task 10: the First Ascendant's base kit, his riposte and his damage-over-time clock (decisions E3, E4e, E6). */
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

    // ------------------------------------------------------------------ helpers (Tasks 11 to 16 use them too)

    /**
     * A knight loaded straight into {@code phase} (no stage change, no intro) at {@code at}, home there, raw damage
     * (legacy tuning, no per-player scaling), every move cooled ({@link AiRuleTests#idle}): tests force what he does.
     * Spawned by the test itself, not by a run's flow, so his AI never runs before the test has cooled his moves; his
     * realm's signature beats held ({@code FirstAscendant.quiet}): a test calls the one it checks. Discarded when the test
     * ends, however it ends.
     */
    static FirstAscendant knight(GameTestHelper h, BlockPos at, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true); // peaceful would cancel his damage to players
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        k.load(tag);
        Vec3 pos = h.absoluteVec(Vec3.atBottomCenterOf(at));
        k.moveTo(pos.x, pos.y, pos.z, 180, 0);
        k.setHome(h.absolutePos(at));
        k.retune(BossTuning.legacy().withPerPlayer(0));
        h.getLevel().addFreshEntity(k);
        AiRuleTests.idle(k);
        k.quiet(true);
        TrialTestKit.afterTest(h, k::discard);
        return k;
    }

    /**
     * A knight on a placed Zenith throne (absolute centre {@code c}, from TrialTestKit.zenithArena), home C, loaded into
     * {@code phase}, raw damage, every move cooled, his realm's signature beats held; discarded when the test ends (his
     * arena edits are restored then).
     */
    static FirstAscendant knightOnThrone(GameTestHelper h, BlockPos c, int phase) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        FirstAscendant k = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase);
        tag.putBoolean("IntroDone", true);
        k.load(tag);
        k.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
        k.setHome(c);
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
        CoreTests.eq(h, 3, AttackSurvey.lastStage(k), "the survey walks his four realm phases (0 to 3), not his break");
        for (String boss : BossReference.BOSSES) {
            if (boss.equals("first_ascendant")) continue;
            CelestialBoss b = (CelestialBoss) type(boss).create(h.getLevel());
            CoreTests.eq(h, 2, AttackSurvey.lastStage(b), boss + " keeps its three stages in the survey");
            b.discard();
        }
        k.discard();
        h.succeed();
    }

    /** Crown Strike: three strikes on a player before him, 14, 14 and 18, each once. */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void crownComboStrikesThreeTimes(GameTestHelper h) {
        FirstAscendant k = knight(h, AT, 0);
        ServerPlayer p = victim(h, FRONT);
        target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("crown_combo", p));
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
     * Ascendant Lunge from a 1-block dais (as every fight starts on the throne's): he steps down onto the floor and slides
     * his full 12 blocks along the warning line, the slide itself carrying him, and ends on the floor with his body clear;
     * a player 8 blocks out on the line takes 24 once, as he passes.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void lungeHitsAlongItsLine(GameTestHelper h) {
        build(h, new BlockPos(5, 2, 13), new BlockPos(11, 2, 15)); // the dais: 7 x 3, a block high
        FirstAscendant k = standing(h, new BlockPos(8, 3, 14), 0);
        ServerPlayer p = victim(h, new Vec3(8.5, 2, 6.5));
        target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        Vec3[] from = {null};
        h.runAfterDelay(START, () -> {
            from[0] = k.position();
            k.setNoAi(false);
            k.forceAttack("ascendant_lunge", p);
        });
        h.runAfterDelay(START + FirstAscendant.LUNGE_WINDUP + FirstAscendant.LUNGE_ACTIVE + 4, () -> { // his recovery
            near(h, (float) FirstAscendant.LUNGE_LENGTH, (float) k.lungeLength(), "his line: the full 12 blocks");
            double went = k.position().subtract(from[0]).horizontalDistance();
            h.assertTrue(Math.abs(went - FirstAscendant.LUNGE_LENGTH) < 0.6, "he slid his 12 blocks: " + went);
            h.assertTrue(Math.abs(h.relativeVec(k.position()).y - 2) < 0.05, "down off the dais, on the floor: " + h.relativeVec(k.position()));
            clearBody(h, k, "at the lunge's end");
            near(h, AscendantDamage.LUNGE, dealt[0], "the lunge, once");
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
        ServerPlayer far = victim(h, new Vec3(8.5, 2, -10.5));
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
