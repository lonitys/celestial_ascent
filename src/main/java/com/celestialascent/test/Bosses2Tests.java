package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossAttack.Window;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Tests for the boss overhaul (2.0): the attack timeline and, later, the rest of the combat framework. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class Bosses2Tests {
    private Bosses2Tests() {}

    @GameTest(template = CoreTests.FLOOR)
    public static void attackWindowsSplitDuration(GameTestHelper h) {
        BossAttack a = BossAttack.of("t").windup(10).active(5).recovery(8);
        CoreTests.eq(h, Window.WINDUP, a.window(0), "window at 0");
        CoreTests.eq(h, Window.WINDUP, a.window(9), "window at 9");
        CoreTests.eq(h, Window.ACTIVE, a.window(10), "window at 10");
        CoreTests.eq(h, Window.ACTIVE, a.window(14), "window at 14");
        CoreTests.eq(h, Window.RECOVERY, a.window(15), "window at 15");
        CoreTests.eq(h, Window.RECOVERY, a.window(22), "window at 22");
        CoreTests.eq(h, 10, a.impactTick(), "impact tick");
        CoreTests.eq(h, 23, a.duration(), "total duration");

        // Attacks not yet converted keep their old timing: all of duration(n) is ACTIVE.
        BossAttack d = BossAttack.of("d").duration(30);
        CoreTests.eq(h, 0, d.windupTicks(), "legacy windup");
        CoreTests.eq(h, 30, d.activeTicks(), "legacy active");
        CoreTests.eq(h, 0, d.recoveryTicks(), "legacy recovery");
        CoreTests.eq(h, 30, d.duration(), "legacy duration");
        h.succeed();
    }

    /** The attack logic runs through WINDUP (telegraphs) and ACTIVE, and stops in RECOVERY: the player's opening. */
    @GameTest(template = CoreTests.FLOOR)
    public static void recoverySkipsAttackTicks(GameTestHelper h) {
        List<Integer> ticked = new ArrayList<>();
        BossAttack a = BossAttack.of("t").windup(10).active(5).recovery(8).onTick((b, t, i) -> ticked.add(i));
        for (int i = 0; i < a.duration(); i++) a.tick(null, null, i);
        CoreTests.eq(h, 15, ticked.size(), "ticks run");
        CoreTests.eq(h, 0, ticked.get(0), "first tick");
        CoreTests.eq(h, 14, ticked.get(ticked.size() - 1), "last tick");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void attackFlagsAndVariants(GameTestHelper h) {
        BossAttack plain = BossAttack.of("slam");
        h.assertFalse(plain.isGapCloser(), "plain attack is no gap closer");
        h.assertFalse(plain.isAntiAir(), "plain attack is no anti-air move");
        CoreTests.eq(h, "slam", plain.baseId(), "base id of a base attack");

        BossAttack variant = BossAttack.of("slam_triple").variantOf("slam").gapCloser().antiAir();
        h.assertTrue(variant.isGapCloser(), "gap closer flag");
        h.assertTrue(variant.isAntiAir(), "anti-air flag");
        CoreTests.eq(h, "slam", variant.baseId(), "base id of a variant");
        h.succeed();
    }
}
