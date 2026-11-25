package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossAttack;
import com.celestialascent.boss.BossAttack.Window;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.WarningZone;
import com.celestialascent.boss.WarningZone.Shape;
import com.celestialascent.core.Fx;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Tests for the boss overhaul (2.0): the attack timeline, warning zones and, later, the rest of the combat framework. */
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

    /**
     * The attack logic runs through WINDUP (telegraphs) and ACTIVE, and stops in RECOVERY: the player's opening.
     * The hit (onImpact) lands once, on the first ACTIVE tick.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void attackTicksFollowWindows(GameTestHelper h) {
        List<Integer> ticked = new ArrayList<>();
        List<Integer> impacts = new ArrayList<>();
        BossAttack a = BossAttack.of("t").windup(10).active(5).recovery(8)
                .onTick((b, t, i) -> ticked.add(i))
                .onImpact((b, t, i) -> impacts.add(i));
        for (int i = 0; i < a.duration(); i++) a.tick(null, null, i);
        CoreTests.eq(h, 15, ticked.size(), "ticks run");
        CoreTests.eq(h, 0, ticked.get(0), "first tick");
        CoreTests.eq(h, 14, ticked.get(ticked.size() - 1), "last tick");
        CoreTests.eq(h, List.of(10), impacts, "impact ticks");
        h.succeed();
    }

    /** Timing mistakes fail when the boss registers its attacks, not as a silent no-op attack in a fight. */
    @GameTest(template = CoreTests.FLOOR)
    public static void attackTimingIsValidated(GameTestHelper h) {
        assertThrows(h, IllegalArgumentException.class, () -> BossAttack.of("x").active(0), "active(0)");
        assertThrows(h, IllegalArgumentException.class, () -> BossAttack.of("x").duration(0), "duration(0)");
        assertThrows(h, IllegalArgumentException.class, () -> BossAttack.of("x").windup(-1), "windup(-1)");
        assertThrows(h, IllegalArgumentException.class, () -> BossAttack.of("x").recovery(-1), "recovery(-1)");
        // duration(n) is the legacy single window: mixing it with windows that are already set is a mistake.
        assertThrows(h, IllegalStateException.class, () -> BossAttack.of("x").windup(5).duration(30), "windup then duration");
        assertThrows(h, IllegalStateException.class, () -> BossAttack.of("x").recovery(5).duration(30), "recovery then duration");

        // The smallest valid timings are accepted.
        BossAttack min = BossAttack.of("x").windup(0).active(1).recovery(0);
        CoreTests.eq(h, 1, min.duration(), "shortest attack");
        CoreTests.eq(h, 1, BossAttack.of("x").windup(0).recovery(0).duration(1).duration(), "duration after zero windows");
        h.succeed();
    }

    private static void assertThrows(GameTestHelper h, Class<? extends RuntimeException> type, Runnable r, String what) {
        try {
            r.run();
        } catch (RuntimeException e) {
            if (type.isInstance(e)) return;
            h.fail(what + ": expected " + type.getSimpleName() + " but got " + e);
        }
        h.fail(what + ": expected " + type.getSimpleName() + " but nothing was thrown");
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

    /**
     * A warning zone fills over its life, removes itself when it is full and is never written to disk: a telegraph
     * must not outlive its attack or come back with a reloaded chunk.
     */
    @GameTest(template = CoreTests.FLOOR)
    public static void warningZoneExpires(GameTestHelper h) {
        WarningZone zone = Fx.warn(h.getLevel(), Shape.CIRCLE, h.absoluteVec(new Vec3(2.5, 1, 2.5)), null, 2f, 0f, 20,
                CelestialBoss.accentColor("frost_titan"));
        h.assertFalse(zone.shouldBeSaved(), "a warning zone is never saved");
        h.assertFalse(zone.save(new CompoundTag()), "a warning zone writes no save data");
        CoreTests.eq(h, 20, zone.life(), "life");
        CoreTests.eq(h, 0x7FE6F5, zone.color(), "colour (frost accent)");
        h.runAtTickTime(10, () -> {
            h.assertTrue(zone.isAlive(), "zone alive halfway through its life");
            h.assertFalse(zone.shouldBeSaved(), "a live warning zone is never saved");
            float fill = zone.fill(0);
            h.assertTrue(fill > 0.3f && fill < 0.7f, "zone about half full halfway through its life, was " + fill);
        });
        h.runAtTickTime(25, () -> {
            h.assertTrue(zone.isRemoved(), "zone removed after its life");
            CoreTests.eq(h, Entity.RemovalReason.DISCARDED, zone.getRemovalReason(), "removal reason");
            h.assertTrue(h.getLevel().getEntity(zone.getId()) == null, "zone gone from the level");
            h.succeed();
        });
    }

    /** A telegraph that could never show (no life, no size, an empty line or cone) fails when the boss spawns it. */
    @GameTest(template = CoreTests.FLOOR)
    public static void warningZoneArgumentsAreValidated(GameTestHelper h) {
        Vec3 at = h.absoluteVec(new Vec3(2.5, 1, 2.5));
        Vec3 dir = new Vec3(0, 0, 1);
        assertThrows(h, IllegalArgumentException.class, () -> Fx.warn(h.getLevel(), Shape.CIRCLE, at, dir, 2f, 0f, 0, 0xFFFFFF), "life 0");
        assertThrows(h, IllegalArgumentException.class, () -> Fx.warn(h.getLevel(), Shape.SQUARE, at, dir, 0f, 0f, 10, 0xFFFFFF), "size 0");
        assertThrows(h, IllegalArgumentException.class, () -> Fx.warn(h.getLevel(), Shape.LINE, at, dir, 1f, 0f, 10, 0xFFFFFF), "line without length");
        assertThrows(h, IllegalArgumentException.class, () -> Fx.warn(h.getLevel(), Shape.CONE, at, dir, 30f, 0f, 10, 0xFFFFFF), "cone without reach");
        assertThrows(h, IllegalArgumentException.class, () -> Fx.warn(h.getLevel(), Shape.CONE, at, dir, 120f, 8f, 10, 0xFFFFFF), "cone wider than 90 degrees");
        assertThrows(h, IllegalArgumentException.class, () -> Fx.warn(h.getLevel(), Shape.RING, at, dir, 3f, 3f, 10, 0xFFFFFF), "ring without width");
        h.assertTrue(h.getLevel().getEntitiesOfClass(WarningZone.class, AABB.ofSize(at, 8, 8, 8)).isEmpty(),
                "rejected zones are not spawned");
        h.succeed();
    }
}
