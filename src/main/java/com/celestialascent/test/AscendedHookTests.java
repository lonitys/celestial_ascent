package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.BossScene;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.google.gson.JsonObject;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The framework's hooks for the First Ascendant's finale (decisions B1 and B5): a TRANSITION's length per stage and a
 * poise lock. Every other boss answers exactly as before.
 */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendedHookTests {
    static final String HOOKS = "b3b_hooks";

    /**
     * The ten other bosses, into every stage: a TRANSITION of 70 ticks with cinematic scenes and 30 without, a saved one
     * read back at most 70 long (a crafted tag of 200 ticks is clamped to it), no poise lock, and no per-stage transitions
     * in their timings, so their timings files stay as they are.
     */
    @GameTest(template = CoreTests.FLOOR, batch = HOOKS)
    public static void theTenKeepTheirTransitionsAndPoise(GameTestHelper h) {
        int checked = 0;
        for (String id : BossReference.BOSSES) {
            if (id.equals("first_ascendant")) continue;
            int stages = CelestialBoss.stagesOf(id).length;
            for (int p = 1; p <= stages; p++) {
                CelestialBoss b = (CelestialBoss) AscendantKitTests.type(id).create(h.getLevel());
                try {
                    CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS, b.transitionTicks(p, true), id + ": cinematic, into stage index " + p);
                    CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS_PLAIN, b.transitionTicks(p, false), id + ": plain, into stage index " + p);
                    CompoundTag tag = new CompoundTag();
                    tag.putInt("Phase", p);
                    tag.putBoolean("IntroDone", true);
                    tag.putByte("Scene", (byte) BossScene.TRANSITION.ordinal());
                    tag.putInt("SceneTicks", 200);
                    tag.putInt("SceneLength", 200);
                    b.load(tag);
                    CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS, b.sceneTicksLeft(), id + ": a saved TRANSITION resumes for at most 70 ticks");
                    CoreTests.eq(h, CelestialBoss.TRANSITION_TICKS, b.sceneLength(), id + ": and is 70 long");
                    h.assertFalse(b.poiseLocked(), id + ": no poise lock");
                    checked++;
                } finally {
                    b.discard();
                }
            }
            CelestialBoss b = (CelestialBoss) AscendantKitTests.type(id).create(h.getLevel());
            JsonObject scenes = BossTimings.of(b).getAsJsonObject("scenes");
            b.discard();
            h.assertFalse(scenes.has("transitionByStage"), id + ": no per-stage transitions in its timings");
        }
        CoreTests.eq(h, 20, checked, "ten bosses, two stage changes each");
        h.succeed();
    }
}
