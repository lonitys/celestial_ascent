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
     * the named bones, each about its own z (they face forward), "main" blending 5 ticks so a scene clip shows 6 behind, the
     * spin quickening with the stage, and its own speed in the death, the stagger, a stage change and the intro (each
     * state's, whatever the stage: {@code death}, {@code stagger}, {@code transition}, {@code intro}).
     */
    static void spinsOnItsOwn(GameTestHelper h, CelestialBoss boss, List<String> bones, float death, float stagger, float transition,
                              float intro) {
        net.minecraft.world.entity.EntityType<?> type = boss.getType();
        CoreTests.eq(h, death, inState(h, type, com.celestialascent.boss.BossScene.DEATH, false).spinSpeed(false), "the death's spin");
        CoreTests.eq(h, stagger, inState(h, type, com.celestialascent.boss.BossScene.NONE, true).spinSpeed(false), "the stagger's spin");
        CoreTests.eq(h, transition, inState(h, type, com.celestialascent.boss.BossScene.TRANSITION, false).spinSpeed(false),
                "a stage change's spin");
        CoreTests.eq(h, intro, inState(h, type, com.celestialascent.boss.BossScene.INTRO, false).spinSpeed(false), "the intro's spin");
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

    /**
     * A fresh boss of {@code type} in stage 3, in scene {@code s} as a saved boss resumes it (a DEATH by its death ticks,
     * an INTRO or TRANSITION by its ticks left), or {@code staggered} (the synced flag the renderer reads, set directly:
     * a stagger needs a real fight's poise).
     */
    private static CelestialBoss inState(GameTestHelper h, net.minecraft.world.entity.EntityType<?> type, com.celestialascent.boss.BossScene s,
                                         boolean staggered) {
        CelestialBoss boss = (CelestialBoss) type.create(h.getLevel());
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", 2);
        tag.putBoolean("IntroDone", true);
        if (s == com.celestialascent.boss.BossScene.DEATH) {
            tag.putInt("DeathTicks", 10);
        } else if (s != com.celestialascent.boss.BossScene.NONE) {
            tag.putByte("Scene", (byte) s.ordinal());
            tag.putInt("SceneTicks", 10);
            tag.putInt("SceneLength", 20);
        }
        boss.load(tag);
        CoreTests.eq(h, s, boss.scene(), "loaded into " + s);
        if (staggered) {
            try {
                java.lang.reflect.Field f = CelestialBoss.class.getDeclaredField("STAGGERED");
                f.setAccessible(true);
                @SuppressWarnings("unchecked")
                net.minecraft.network.syncher.EntityDataAccessor<Boolean> flag = (net.minecraft.network.syncher.EntityDataAccessor<Boolean>) f.get(null);
                boss.getEntityData().set(flag, true);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            h.assertTrue(boss.isStaggered(), "staggered");
        }
        boss.discard();
        return boss;
    }

    @GameTest(template = CoreTests.FLOOR)
    public static void seraphHaloSpinsOnItsOwn(GameTestHelper h) {
        spinsOnItsOwn(h, Stars.SERAPH.get().create(h.getLevel()), List.of("halo", "halo_inner"), 0.2f, 0.3f, 4.5f, 2f);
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
        spinsOnItsOwn(h, Stars.HERALD.get().create(h.getLevel()), List.of("halo", "halo_rays"), 0.3f, 0.25f, 5f, 2.5f);
        h.succeed();
    }
}
