package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossTimings;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.BossReference;
import com.google.gson.JsonArray;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** His ascended form (spec §2.3, §4.3; decision C): the giant's scale and what follows it. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class AscendedFormTests {
    static final String SCALE = "b3b_scale";

    /**
     * His scale is his own synced value (not the vanilla attribute): his hitbox and eye height follow it at once, kept
     * between 1 and the giant's 3 (0.9 x 3 to 2.7 x 9); it is saved as Scale and a load grows the box again; his model's
     * size (stageSize) is the scale, and his timings carry the giant's size as their fifth stage_size. Placed in the level,
     * he ticks, so his drawn scale and his shadow (shadowScale) follow the scale from his next tick.
     */
    @GameTest(template = CoreTests.FLOOR, batch = SCALE)
    public static void hisHitboxAndEyesFollowHisScale(GameTestHelper h) {
        FirstAscendant k = MoreAddsTests.inStage(h, Ascendant.FIRST_ASCENDANT.get(), 0, new BlockPos(8, 2, 8));
        TrialTestKit.afterTest(h, k::discard);
        float eye = k.getType().getDimensions().eyeHeight();
        DifficultyWiringTests.near(h, 1, k.formScale(), 1e-6, "the knight's scale");
        DifficultyWiringTests.near(h, 0.9, k.getBbWidth(), 1e-6, "0.9 wide");
        DifficultyWiringTests.near(h, 3.0, k.getBbHeight(), 1e-6, "3 high");
        k.setFormScale(2f);
        DifficultyWiringTests.near(h, 1.8, k.getBbWidth(), 1e-5, "twice as wide at once");
        DifficultyWiringTests.near(h, 6.0, k.getBoundingBox().getYsize(), 1e-5, "his box twice as high");
        DifficultyWiringTests.near(h, 2 * eye, k.getEyeHeight(), 1e-5, "his eyes twice as high");
        DifficultyWiringTests.near(h, 2, k.stageSize(), 1e-6, "the model's size is the scale");
        k.setFormScale(FirstAscendant.GIANT_SCALE);
        DifficultyWiringTests.near(h, 2.7, k.getBbWidth(), 1e-5, "the giant: 2.7 wide");
        DifficultyWiringTests.near(h, 9.0, k.getBbHeight(), 1e-5, "and 9 high");
        k.setFormScale(10f);
        DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.formScale(), 1e-6, "never past the giant");
        k.setFormScale(0.2f);
        DifficultyWiringTests.near(h, 1, k.formScale(), 1e-6, "never under the knight");
        k.setFormScale(FirstAscendant.GIANT_SCALE);
        h.runAfterDelay(2, () -> {
            DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.stageScale(1f), 1e-6, "his drawn scale follows his scale");
            DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, k.shadowScale(1f), 1e-6, "his shadow follows his scale");
            h.succeed();
        });
        CompoundTag tag = k.saveWithoutId(new CompoundTag());
        DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, tag.getFloat("Scale"), 1e-6, "saved as Scale");
        FirstAscendant loaded = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        TrialTestKit.afterTest(h, loaded::discard);
        loaded.load(tag);
        DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, loaded.formScale(), 1e-6, "loaded back");
        DifficultyWiringTests.near(h, 9.0, loaded.getBbHeight(), 1e-5, "and his box grown with it");
        CompoundTag old = new CompoundTag();
        old.putInt("Phase", 2);
        FirstAscendant b3a = Ascendant.FIRST_ASCENDANT.get().create(h.getLevel());
        TrialTestKit.afterTest(h, b3a::discard);
        b3a.load(old);
        DifficultyWiringTests.near(h, 1, b3a.formScale(), 1e-6, "a save without Scale is the knight");
        JsonArray size = BossTimings.of(k).getAsJsonObject("points").getAsJsonArray("stage_size");
        CoreTests.eq(h, 5, size.size(), "five stage sizes");
        DifficultyWiringTests.near(h, 1, size.get(3).getAsDouble(), 1e-9, "the Void realm's: 1");
        DifficultyWiringTests.near(h, FirstAscendant.GIANT_SCALE, size.get(4).getAsDouble(), 1e-6, "the ascended form's: the giant");
    }

    /** The shadow hook: every other boss's shadow as it always was (1). His follows his scale (hisHitboxAndEyesFollowHisScale). */
    @GameTest(template = CoreTests.FLOOR, batch = SCALE)
    public static void theTenCastTheirShadowsAsBefore(GameTestHelper h) {
        for (String id : BossReference.BOSSES) {
            CelestialBoss b = (CelestialBoss) AscendantKitTests.type(id).create(h.getLevel());
            try {
                if (!(b instanceof FirstAscendant)) {
                    DifficultyWiringTests.near(h, 1, b.shadowScale(0.5f), 1e-9, id + ": its shadow unchanged");
                }
            } finally {
                b.discard();
            }
        }
        h.succeed();
    }
}
