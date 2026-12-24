package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.GearScaling;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Gear scaling (B1 spec §2): the formulas, the clamps, only up, the ratchet and a player leaving. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GearScalingTests {
    private GearScalingTests() {}

    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void multiplierFormulasAndClamps(GameTestHelper h) {
        TuningTests.near(h, 1.31, GearScaling.health(1.62, 0.5), "1 + 0.62 x 0.5");
        TuningTests.near(h, 1.18, GearScaling.damage(1.36, 0.5), "1 + 0.36 x 0.5");
        TuningTests.near(h, 1.0, GearScaling.health(0.4, 1.0), "weaker gear never makes it weaker");
        TuningTests.near(h, 4.0, GearScaling.health(10, 1.0), "health clamps at 4");
        TuningTests.near(h, 2.5, GearScaling.damage(10, 1.0), "damage clamps at 2.5");
        TuningTests.near(h, 1.0, GearScaling.health(3, 0), "strength 0: off");
        TuningTests.near(h, 1.0, GearScaling.health(Double.POSITIVE_INFINITY, 1), "a non-finite ratio counts as 1");
        h.succeed();
    }

    /** Review note: NaN or infinity must never reach Mth.clamp; every multiplier stays finite and in range. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void nonFiniteInputsStayFinite(GameTestHelper h) {
        double nan = Double.NaN, inf = Double.POSITIVE_INFINITY;
        TuningTests.near(h, 1.0, GearScaling.health(nan, 1), "NaN ratio counts as 1");
        TuningTests.near(h, 1.0, GearScaling.damage(nan, 1), "NaN ratio counts as 1");
        TuningTests.near(h, 1.0, GearScaling.damage(Double.NEGATIVE_INFINITY, 1), "-inf ratio counts as 1");
        TuningTests.near(h, 1.0, GearScaling.health(-5, 1), "a negative ratio counts as 0, then only-up floors it");
        TuningTests.near(h, 1.0, GearScaling.health(3, nan), "NaN strength: off");
        TuningTests.near(h, 1.0, GearScaling.health(1, inf), "infinite strength: off, not 0 x inf");
        TuningTests.near(h, 4.0, GearScaling.health(Double.MAX_VALUE, 1), "a huge finite ratio clamps");
        GearScaling g = new GearScaling();
        g.observe(A, new GearScaling.Ratios(nan, inf));
        CoreTests.eq(h, new GearScaling.Ratios(1, 1), g.best(A), "non-finite observed as 1");
        g.observe(B, new GearScaling.Ratios(Double.MAX_VALUE, Double.MAX_VALUE));
        GearScaling.Multipliers m = g.multipliers(List.of(A, B), 1.0);
        TuningTests.near(h, 4.0, m.health(), "a huge ratio cannot overflow the mean");
        TuningTests.near(h, 2.5, m.damage(), "a huge ratio cannot overflow the mean");
        CoreTests.eq(h, GearScaling.Multipliers.NONE, g.multipliers(List.of(A, B), nan), "NaN strength");
        // a NaN in a saved tag loads as a sane ratio, and what is saved is always finite
        CompoundTag tag = g.save();
        CompoundTag first = tag.getList("Players", Tag.TAG_COMPOUND).getCompound(0);
        first.putDouble("Offense", nan);
        first.putDouble("Defense", -3);
        GearScaling copy = new GearScaling();
        copy.load(tag);
        for (UUID id : List.of(A, B)) {
            GearScaling.Ratios r = copy.best(id);
            if (r == null || !Double.isFinite(r.offense()) || !Double.isFinite(r.defense()) || r.offense() < 0 || r.defense() < 0) {
                h.fail("loaded ratios must be finite and not negative: " + r);
                return;
            }
        }
        for (Tag t : g.save().getList("Players", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (!Double.isFinite(c.getDouble("Offense")) || !Double.isFinite(c.getDouble("Defense"))) {
                h.fail("saved ratios must be finite");
                return;
            }
        }
        h.succeed();
    }

    /** Each player counts with the best ratios shown in the fight; the mean is over the players present. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void ratchetKeepsEachPlayersBest(GameTestHelper h) {
        GearScaling g = new GearScaling();
        CoreTests.eq(h, new GearScaling.Ratios(1.0, 1.2), g.observe(A, new GearScaling.Ratios(1.0, 1.2)), "first observation");
        CoreTests.eq(h, new GearScaling.Ratios(1.6, 1.2), g.observe(A, new GearScaling.Ratios(1.6, 0.9)), "stronger offense raises, weaker defense keeps");
        CoreTests.eq(h, new GearScaling.Ratios(1.6, 1.2), g.observe(A, new GearScaling.Ratios(1.1, 1.0)), "weaker observation returns the kept max");
        CoreTests.eq(h, new GearScaling.Ratios(1.6, 1.2), g.best(A), "the best of each");
        g.observe(B, new GearScaling.Ratios(1.2, 1.0));
        GearScaling.Multipliers m = g.multipliers(List.of(A, B), 1.0);
        TuningTests.near(h, 1.4, m.health(), "mean offense 1.4");
        TuningTests.near(h, 1.1, m.damage(), "mean defense 1.1");
        h.succeed();
    }

    /** A player who leaves drops out of the mean; coming back, they count with their best again. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void leaverDropsOutOfTheMean(GameTestHelper h) {
        GearScaling g = new GearScaling();
        g.observe(A, new GearScaling.Ratios(1.6, 1.2));
        g.observe(B, new GearScaling.Ratios(1.2, 1.0));
        GearScaling.Multipliers onlyB = g.multipliers(List.of(B), 1.0);
        TuningTests.near(h, 1.2, onlyB.health(), "B alone");
        TuningTests.near(h, 1.0, onlyB.damage(), "B alone");
        TuningTests.near(h, 1.4, g.multipliers(List.of(A, B), 1.0).health(), "A is back with its best");
        CoreTests.eq(h, GearScaling.Multipliers.NONE, g.multipliers(List.of(), 1.0), "nobody present");
        CoreTests.eq(h, GearScaling.Multipliers.NONE, new GearScaling().multipliers(List.of(A), 1.0), "nobody observed");
        h.succeed();
    }

    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void ratchetSavesAndLoads(GameTestHelper h) {
        GearScaling g = new GearScaling();
        g.observe(A, new GearScaling.Ratios(1.6, 1.2));
        g.observe(B, new GearScaling.Ratios(0.8, 1.4));
        GearScaling copy = new GearScaling();
        copy.load(g.save());
        CoreTests.eq(h, g.best(A), copy.best(A), "A");
        CoreTests.eq(h, g.best(B), copy.best(B), "B");
        h.succeed();
    }

    /**
     * Gear below the reference counts as reference gear (review fix): each player's ratio counts as at least 1 in the
     * mean, per component, so an idle companion in no armor dilutes a tank's scaling no more than a companion in
     * reference gear would.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void belowReferenceGearCountsAsReference(GameTestHelper h) {
        GearScaling g = new GearScaling();
        g.observe(A, new GearScaling.Ratios(2.0, 1.6));
        g.observe(B, new GearScaling.Ratios(0.2, 0.3));
        GearScaling.Multipliers m = g.multipliers(List.of(A, B), 1.0);
        TuningTests.near(h, 1.5, m.health(), "(2.0 + 1) / 2, not (2.0 + 0.2) / 2");
        TuningTests.near(h, 1.3, m.damage(), "(1.6 + 1) / 2, not (1.6 + 0.3) / 2");
        CoreTests.eq(h, GearScaling.Multipliers.NONE, g.multipliers(List.of(B), 1.0), "B alone: x1");
        h.succeed();
    }

    /**
     * The boss's referenceGear divides the stored ratios when the mean is taken (review fix), so a change applies at once
     * to every player already seen; the ratchet keeps the ratios before it. One that is not finite or not above 0 counts
     * as 1, as the resolver reads the config.
     */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void referenceGearDividesWhenTheMeanIsTaken(GameTestHelper h) {
        GearScaling g = new GearScaling();
        g.observe(A, new GearScaling.Ratios(2.0, 1.6));
        g.observe(B, new GearScaling.Ratios(1.0, 1.0));
        GearScaling.Multipliers m = g.multipliers(List.of(A), 1.0, 1.25);
        TuningTests.near(h, 1.6, m.health(), "2.0 / 1.25");
        TuningTests.near(h, 1.28, m.damage(), "1.6 / 1.25");
        TuningTests.near(h, 1.3, g.multipliers(List.of(A, B), 1.0, 1.25).health(), "B's 1.0 / 1.25 counts as 1: (1.6 + 1) / 2");
        CoreTests.eq(h, GearScaling.Multipliers.NONE, g.multipliers(List.of(A), 1.0, 2.5), "2.0 / 2.5 and 1.6 / 2.5 count as 1");
        CoreTests.eq(h, new GearScaling.Ratios(2.0, 1.6), g.best(A), "the ratchet keeps the ratios before reference gear");
        GearScaling.Multipliers one = g.multipliers(List.of(A), 1.0, 1.0);
        CoreTests.eq(h, one, g.multipliers(List.of(A), 1.0), "the overload without reference gear: 1");
        for (double broken : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            CoreTests.eq(h, one, g.multipliers(List.of(A), 1.0, broken), "reference gear " + broken + " counts as 1");
        }
        TuningTests.near(h, 4.0, g.multipliers(List.of(A), 1.0, Double.MIN_VALUE).health(), "a tiny reference gear clamps, no overflow");
        h.succeed();
    }
}
