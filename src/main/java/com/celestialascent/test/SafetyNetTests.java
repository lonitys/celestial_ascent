package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.BossTuning;
import com.celestialascent.boss.difficulty.GearScaling;
import com.celestialascent.empire.Empire;
import com.celestialascent.empire.SentinelConstruct;
import com.celestialascent.titans.FrostTitan;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * The safety net (B1 spec §2): a turret-like source is held to the window's share, a short burst gets through, damage
 * that bypasses invulnerability is never held back nor recorded, scenes count for nothing, the poise and the ranged rule
 * still count the whole hit while the loot share counts what got through, the shimmer waits 10 ticks. Magic without an
 * attacker hurts past the titan's armor and adds no poise, so the shares are exact; hits 11 ticks apart miss the boss's
 * damage immunity. That the net cuts after the Magma Titan's shell is {@code MagmaTitanTests.safetyNetCutsAfterTheShell}.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class SafetyNetTests {
    private SafetyNetTests() {}

    static final String BATCH = "b1_net";

    /** A Frost Titan whose minimum fight is 2000 ticks: it may lose 5 % per 100 ticks. */
    private static FrostTitan netBoss(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        int target = BossReference.row("frost_titan").targetTicks();
        boss.retune(BossTuning.DEFAULT.withGearScaling(0).withMinFightShare(2000.0 / target));
        return boss;
    }

    private static void magicHit(FrostTitan boss, double share) {
        boss.hurt(boss.damageSources().magic(), (float) (share * boss.effectiveMaxHealth()));
    }

    private static float lostShare(FrostTitan boss, float start) {
        return (start - boss.getHealth()) / boss.getMaxHealth();
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void safetyNetCapsASteadySource(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        CoreTests.eq(h, 2000, boss.minFightTicks(), "the minimum fight");
        DifficultyWiringTests.near(h, 0.05, boss.paceWindowShare(), 1e-9, "5 % per window");
        float start = boss.getHealth();
        float[] worst = {0};
        for (int k = 0; k < 10; k++) {
            h.runAfterDelay(2 + 11 * k, () -> {
                magicHit(boss, 0.03);
                worst[0] = Math.max(worst[0], boss.paceLost());
            });
        }
        h.runAfterDelay(2 + 11 * 9 + 2, () -> {
            DifficultyWiringTests.near(h, 0.05, lostShare(boss, start), 0.002, "ten 3 % hits within 100 ticks: only 5 % taken");
            h.assertTrue(worst[0] <= 0.0501f, "never more than 5 % in the window: " + worst[0]);
            h.assertTrue(boss.absorbShimmers() >= 1 && boss.absorbShimmers() <= 10, "it shimmered: " + boss.absorbShimmers());
            boss.discard();
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 100)
    public static void safetyNetLetsAShortBurstThrough(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        float start = boss.getHealth();
        h.runAfterDelay(2, () -> magicHit(boss, 0.02));
        h.runAfterDelay(13, () -> magicHit(boss, 0.02));
        h.runAfterDelay(15, () -> {
            DifficultyWiringTests.near(h, 0.04, lostShare(boss, start), 0.001, "both hits whole");
            CoreTests.eq(h, 0, boss.absorbShimmers(), "nothing held back");
            boss.discard();
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 100)
    public static void safetyNetIgnoresBypassDamage(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        h.runAfterDelay(2, () -> magicHit(boss, 0.03));
        h.runAfterDelay(13, () -> magicHit(boss, 0.03));
        h.runAfterDelay(15, () -> boss.hurt(boss.damageSources().genericKill(), Float.MAX_VALUE));
        h.runAfterDelay(16, () -> {
            h.assertTrue(boss.isDeadOrDying(), "/kill went through a full window");
            boss.discard();
            h.succeed();
        });
    }

    /**
     * Damage that bypasses invulnerability (/kill, the void) is not recorded either: it is outside the net, so it leaves
     * the window's whole share to the fight.
     */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 100)
    public static void safetyNetDoesNotRecordBypassDamage(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        float start = boss.getHealth();
        h.runAfterDelay(2, () -> {
            boss.hurt(boss.damageSources().genericKill(), (float) (0.04 * boss.effectiveMaxHealth()));
            DifficultyWiringTests.near(h, 0.04, lostShare(boss, start), 0.001, "the bypass hit whole");
            CoreTests.eq(h, 0f, boss.paceLost(), "the bypass hit not recorded");
        });
        h.runAfterDelay(13, () -> {
            magicHit(boss, 0.05);
            DifficultyWiringTests.near(h, 0.09, lostShare(boss, start), 0.001, "the window still allows its whole 5 %");
            CoreTests.eq(h, 0, boss.absorbShimmers(), "nothing held back");
            boss.discard();
            h.succeed();
        });
    }

    /** Scenes don't count (spec §2): during a stage change's scene the boss takes no hit, records nothing, holds nothing back. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 100)
    public static void safetyNetCountsNothingInAScene(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        boss.setNoAi(false); // the AI step starts the stage change
        h.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.6f));
        h.runAfterDelay(5, () -> {
            h.assertTrue(boss.inTransition(), "the stage change's scene");
            float before = boss.getHealth();
            for (int k = 0; k < 3; k++) {
                boss.invulnerableTime = 0;
                magicHit(boss, 0.04);
            }
            CoreTests.eq(h, before, boss.getHealth(), "no damage in the scene");
            CoreTests.eq(h, 0f, boss.paceLost(), "nothing recorded in the scene");
            CoreTests.eq(h, 0, boss.absorbShimmers(), "nothing held back in the scene");
            boss.discard();
            h.succeed();
        });
    }

    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 200)
    public static void safetyNetIsOffWithoutAShare(GameTestHelper h) {
        FrostTitan boss = DifficultyWiringTests.frost(h);
        boss.retune(BossTuning.legacy());
        CoreTests.eq(h, 0, boss.minFightTicks(), "no minimum fight");
        h.assertTrue(Double.isInfinite(boss.paceWindowShare()), "no minimum fight, no cap");
        float start = boss.getHealth();
        for (int k = 0; k < 10; k++) h.runAfterDelay(2 + 11 * k, () -> magicHit(boss, 0.03));
        h.runAfterDelay(2 + 11 * 9 + 2, () -> {
            DifficultyWiringTests.near(h, 0.30, lostShare(boss, start), 0.002, "all ten hits");
            CoreTests.eq(h, 0, boss.absorbShimmers(), "nothing held back");
            boss.discard();
            h.succeed();
        });
    }

    /** Held back in the same tick twice: one shimmer; ten ticks later another. */
    @GameTest(template = CoreTests.FLOOR, batch = BATCH, timeoutTicks = 100)
    public static void shimmerWaitsTenTicks(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        h.runAfterDelay(2, () -> {
            magicHit(boss, 0.05);
            boss.invulnerableTime = 0;
            magicHit(boss, 0.02);
            boss.invulnerableTime = 0;
            magicHit(boss, 0.03);
            CoreTests.eq(h, 1, boss.absorbShimmers(), "two held-back hits in one tick: one shimmer");
        });
        h.runAfterDelay(13, () -> {
            magicHit(boss, 0.03);
            CoreTests.eq(h, 2, boss.absorbShimmers(), "11 ticks later: another");
            boss.discard();
            h.succeed();
        });
    }

    /**
     * What the net holds back still counts toward the poise (so a stagger stays possible), while the loot share counts
     * only what got through: the share is credited where the hit takes the health, after the net (actuallyHurt).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_net_poise", timeoutTicks = 100)
    public static void absorbedDamageStillCountsForPoise(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        float start = boss.getHealth();
        h.runAfterDelay(2, () -> {
            boss.hurt(boss.damageSources().indirectMagic(p, p), (float) (0.08 * boss.effectiveMaxHealth()));
            DifficultyWiringTests.near(h, 0.05, lostShare(boss, start), 0.002, "the window held 3 % back");
            DifficultyWiringTests.near(h, 0.08, boss.poise(), 0.002, "the poise counts the whole hit");
            DifficultyWiringTests.near(h, 0.05, boss.lootShare(p.getUUID()), 0.002, "the loot share counts what got through");
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /**
     * The ranged rule counts how the boss is attacked, so an arrow the net holds back whole is still ranged evidence (B1
     * changes no AI answer). The magic hit that fills the window has no attacker and counts for nothing there.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_net_poise", timeoutTicks = 100)
    public static void heldBackArrowsStillCountForTheRangedRule(GameTestHelper h) {
        FrostTitan boss = netBoss(h);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        float start = boss.getHealth();
        h.runAfterDelay(2, () -> {
            magicHit(boss, 0.05);
            Arrow arrow = new Arrow(EntityType.ARROW, h.getLevel());
            arrow.setOwner(p);
            boss.invulnerableTime = 0;
            boss.hurt(boss.damageSources().arrow(arrow, p), (float) (0.03 * boss.effectiveMaxHealth()));
            DifficultyWiringTests.near(h, 0.05, lostShare(boss, start), 0.002, "the window held the arrow back whole");
            CoreTests.eq(h, 1, boss.absorbShimmers(), "held back");
            CoreTests.eq(h, 1, boss.ai().projectileHits(), "the ranged rule saw the arrow");
            DifficultyWiringTests.near(h, 1.0, boss.ai().projectileShare(), 1e-6, "all it saw came from projectiles");
            arrow.discard();
            CoreTests.cleanUp(h, boss, p);
            h.succeed();
        });
    }

    /** Six hits in one tick: one of 20 % (the 8 % per-hit cap keeps 8 %) and five of 7.5 %, 45.5 % in all. */
    private static void burst(CelestialBoss b) {
        b.invulnerableTime = 0;
        b.hurt(b.damageSources().magic(), (float) (0.2 * b.effectiveMaxHealth()));
        for (int k = 0; k < 5; k++) {
            b.invulnerableTime = 0;
            b.hurt(b.damageSources().magic(), (float) (0.075 * b.effectiveMaxHealth()));
        }
    }

    /**
     * A minor boss (a guard of the Ender Colossus, marked as the Colossus marks them, before it joins the world) skips
     * the safety net and the gear scaling: a burst that a normal Sentinel holds to its window passes whole (the 8 %
     * per-hit cap still applies), nothing is recorded, and an over-geared player near observes nothing and leaves it at
     * x1, while the same player raises the normal Sentinel next to it. Both on Standard (gear scaling 0.5, net 40 %).
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_minor", timeoutTicks = 100)
    public static void minorBossSkipsTheSafetyNetAndTheGearScaling(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = Bosses2Tests.survivalPlayer(h, new Vec3(8.5, 2, 4.5));
        DifficultyWiringTests.ascendant(h, p, true);
        SentinelConstruct guard = Empire.SENTINEL.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(4.5, 1, 11.5));
        guard.moveTo(at.x, at.y, at.z, 0, 0);
        guard.setMinorBoss(true);
        guard.setNoAi(true);
        h.getLevel().addFreshEntity(guard);
        SentinelConstruct normal = h.spawn(Empire.SENTINEL.get(), new BlockPos(12, 1, 11));
        normal.setNoAi(true);
        normal.skipIntro();
        h.runAfterDelay(2, () -> {
            for (SentinelConstruct s : List.of(guard, normal)) s.retune(BossTuning.DEFAULT);
            h.assertTrue(normal.gearMultipliers().health() > 1.01, "the gear raises a normal Sentinel: x" + normal.gearMultipliers().health());
            CoreTests.eq(h, GearScaling.Multipliers.NONE, guard.gearMultipliers(), "but not a guard");
            h.assertTrue(guard.gearBest(p.getUUID()) == null, "a guard observes no gear");
            CoreTests.eq(h, 0, guard.minFightTicks(), "no minimum fight for a guard");
            h.assertTrue(Double.isInfinite(guard.paceWindowShare()), "no window for a guard");
            h.assertTrue(normal.paceWindowShare() < 0.45, "the burst is more than a normal Sentinel's window: " + normal.paceWindowShare());
            float guardStart = guard.getHealth(), normalStart = normal.getHealth();
            burst(guard);
            burst(normal);
            DifficultyWiringTests.near(h, 0.455, (guardStart - guard.getHealth()) / guard.getMaxHealth(), 0.002,
                    "the guard took the whole burst, each hit under the 8 % cap");
            CoreTests.eq(h, 0f, guard.paceLost(), "nothing recorded for a guard");
            CoreTests.eq(h, 0, guard.absorbShimmers(), "nothing held back from a guard");
            DifficultyWiringTests.near(h, normal.paceWindowShare(), (normalStart - normal.getHealth()) / normal.getMaxHealth(), 0.002,
                    "a normal Sentinel holds the same burst to its window");
            normal.discard();
            CoreTests.cleanUp(h, guard, p);
            h.succeed();
        });
    }
}
