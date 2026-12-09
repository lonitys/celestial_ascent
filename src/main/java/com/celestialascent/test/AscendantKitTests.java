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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** B3a Task 10: the First Ascendant's base kit, his riposte and his damage-over-time clock (decisions E3, E4e, E6). */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendantKitTests {
    static final String KIT = AscendantDamageTests.KIT;
    /** In the floor, so he cannot walk (VoidSovereignTests.AT); he faces north, towards lower z. */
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

    /** Verdict: he lands on his target; the slam hits there (30), the ring wave a player 5 blocks off (22), each once. */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void verdictSlamsAndRings(GameTestHelper h) {
        FirstAscendant k = knight(h, AT, 0);
        ServerPlayer a = victim(h, new Vec3(8.5, 2, 7.5));
        ServerPlayer b = victim(h, new Vec3(8.5, 2, 2.5));
        target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        h.runAfterDelay(START, () -> k.forceAttack("verdict", a));
        h.runAfterDelay(START + 60, () -> {
            near(h, AscendantDamage.VERDICT_SLAM, onA[0], "the slam on his landing spot");
            near(h, AscendantDamage.VERDICT_RING, onB[0], "the ring wave");
            // On his target's spot, at his own height: the test floor holds him under its stone, a block or two below the players.
            h.assertTrue(Math.hypot(k.getX() - a.getX(), k.getZ() - a.getZ()) < 1.5, "he landed on his target: " + k.position()
                    + ", the target at " + a.position());
            h.succeed();
        });
    }

    /** Ascendant Lunge: a player 8 blocks before him on the warning line takes 24 once. */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 200)
    public static void lungeHitsAlongItsLine(GameTestHelper h) {
        FirstAscendant k = knight(h, AT, 0);
        ServerPlayer p = victim(h, new Vec3(8.5, 2, 4.5));
        target(h, k, p);
        float[] dealt = TrialArenaMechanicsTests.tracker(h, k, p);
        h.runAfterDelay(START, () -> k.forceAttack("ascendant_lunge", p));
        h.runAfterDelay(START + 50, () -> {
            near(h, AscendantDamage.LUNGE, dealt[0], "the lunge");
            h.succeed();
        });
    }

    /**
     * Riposte (decision E6): in the 30-tick window a player's hit is refused (no health lost) and its attacker recorded
     * once; at the window's end each recorded player within 16 blocks takes 36 once, one farther away nothing; damage
     * without a player attacker still lands; and the stance never comes twice in a row.
     */
    @GameTest(template = CoreTests.FLOOR, batch = KIT, timeoutTicks = 300)
    public static void riposteRefusesHitsAndCountersEachHitterOnce(GameTestHelper h) {
        FirstAscendant k = knight(h, AT, 0);
        ServerPlayer a = victim(h, FRONT);
        ServerPlayer b = victim(h, new Vec3(6.5, 2, 11.5));
        ServerPlayer far = victim(h, new Vec3(8.5, 2, -10.5));
        target(h, k, a);
        float[] onA = TrialArenaMechanicsTests.tracker(h, k, a);
        float[] onB = TrialArenaMechanicsTests.tracker(h, k, b);
        float[] onFar = TrialArenaMechanicsTests.tracker(h, k, far);
        BossAttack riposte = k.attack("riposte_stance");
        h.runAfterDelay(START, () -> k.forceAttack(riposte, a));
        h.runAfterDelay(START + FirstAscendant.RIPOSTE_WINDUP + 6, () -> {
            h.assertTrue(k.riposteOpen(), "the window is open");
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
            k.invulnerableTime = 0;
            h.assertTrue(k.hurt(h.getLevel().damageSources().magic(), 4), "damage without a player attacker lands");
        });
        h.runAfterDelay(START + FirstAscendant.RIPOSTE_WINDUP + FirstAscendant.RIPOSTE_WINDOW + 10, () -> {
            near(h, AscendantDamage.RIPOSTE, onA[0], "a's counter, once");
            near(h, AscendantDamage.RIPOSTE, onB[0], "b's counter, once for two blows");
            near(h, 0, onFar[0], "no counter beyond 16 blocks");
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
