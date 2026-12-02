package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.stars.Stars;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Animation hooks of the Stars bosses (Bosses 2.0, phase 3 round C): the parts that spin on their own and the blend they
 * allow. That no clip keys a spinning bone's rotation is checked for every boss in AnimationTests.spinningBonesAreNeverKeyed.
 * The Herald walks: its exported walk speed is its speed in game (TitanAnimTests.walks; the fliers have no walk).
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class StarsAnimTests {
    private StarsAnimTests() {}

    /**
     * The checks every boss with renderer-spun parts shares (the Storm Titan's, StormTitanTests.spinningPartsSpinOnTheirOwn):
     * the named bones, each about its own z (they face forward), "main" blending 5 ticks so a scene clip shows 6 behind, and
     * the spin quickening with the stage.
     */
    static void spinsOnItsOwn(GameTestHelper h, CelestialBoss boss, List<String> bones) {
        h.assertTrue(boss.fullAnimationSet(), "the full 2.0 set");
        CoreTests.eq(h, 5, boss.mainBlendTicks(), "\"main\" blends 5 ticks");
        CoreTests.eq(h, 6, boss.clipLag(), "the scene lag of a 5-tick blend");
        CoreTests.eq(h, bones, boss.spinningBones().stream().map(CelestialBoss.SpinningBone::bone).toList(), "the spinning parts");
        for (CelestialBoss.SpinningBone b : boss.spinningBones()) {
            CoreTests.eq(h, Direction.Axis.Z, b.axis(), b.bone() + " spins about its own z");
            h.assertTrue(b.degreesPerTick() != 0, b.bone() + " spins");
        }
        float calm = boss.spinSpeed(false);
        CompoundTag tag = new CompoundTag();
        boss.saveWithoutId(tag);
        tag.putInt("Phase", 2);
        boss.load(tag);
        CoreTests.eq(h, 2, boss.phase(), "stage 3 (loaded)");
        h.assertTrue(boss.spinSpeed(false) > calm, "the spin quickens in stage 3: " + boss.spinSpeed(false) + " vs " + calm);
        boss.discard();
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void seraphHaloSpinsOnItsOwn(GameTestHelper h) {
        spinsOnItsOwn(h, Stars.SERAPH.get().create(h.getLevel()), List.of("halo", "halo_inner"));
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = TitanAnimTests.WALK)
    public static void heraldWalkSpeedIsTheTimings(GameTestHelper h) {
        TitanAnimTests.walks(h, Stars.HERALD.get(), 0);
    }

    @GameTest(template = CoreTests.FLOOR, timeoutTicks = 120, batch = TitanAnimTests.WALK)
    public static void heraldStageThreeWalkSpeedIsTheTimings(GameTestHelper h) {
        TitanAnimTests.walks(h, Stars.HERALD.get(), 2);
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void heraldHaloSpinsOnItsOwn(GameTestHelper h) {
        spinsOnItsOwn(h, Stars.HERALD.get().create(h.getLevel()), List.of("halo", "halo_rays"));
        h.succeed();
    }
}
