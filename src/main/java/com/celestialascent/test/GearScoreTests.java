package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.GearScore;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The gear score (B1 spec §2): the math against vanilla's, and the offense and defense of players. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class GearScoreTests {
    private GearScoreTests() {}

    static final String ITEMS = "b1_items";

    static void near(GameTestHelper h, double expected, double actual, double eps, String what) {
        if (Math.abs(expected - actual) > eps) h.fail(what + ": expected " + expected + " but was " + actual);
    }

    private static AttributeModifier mod(String id, double amount, AttributeModifier.Operation op) {
        return new AttributeModifier(ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id), amount, op);
    }

    private static void attrCase(GameTestHelper h, String what, Holder<Attribute> attr, double base, List<AttributeModifier> mods) {
        AttributeInstance real = new AttributeInstance(attr, i -> {});
        real.setBaseValue(base);
        for (AttributeModifier m : mods) real.addTransientModifier(m);
        near(h, real.getValue(), GearScore.attributeValue(attr, base, mods), 1e-9, what);
    }

    /** The attribute formula is vanilla's: compared with a real AttributeInstance carrying the same modifiers. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void attributeValueFollowsVanilla(GameTestHelper h) {
        Holder<Attribute> attr = Attributes.ATTACK_DAMAGE;
        List<AttributeModifier> mods = List.of(
                mod("a", 7, AttributeModifier.Operation.ADD_VALUE),
                mod("b", 3, AttributeModifier.Operation.ADD_VALUE),
                mod("c", 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                mod("d", 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        attrCase(h, "one of each", attr, 1, mods);
        near(h, 18.15, GearScore.attributeValue(attr, 1, mods), 1e-9, "(1+7+3) +50% of 11, then +10%");
        near(h, 1, GearScore.attributeValue(attr, 1, List.of()), 1e-9, "no modifiers");
        List<AttributeModifier> many = List.of(
                mod("a", 4, AttributeModifier.Operation.ADD_VALUE),
                mod("b1", 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                mod("b2", 0.25, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                mod("t1", 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL),
                mod("t2", 0.2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        attrCase(h, "two base, two total", attr, 2, many);
        near(h, 6 * 1.75 * 1.1 * 1.2, GearScore.attributeValue(attr, 2, many), 1e-9, "bases add, totals multiply");
        attrCase(h, "clamps to the minimum", attr, 1, List.of(mod("n", -10, AttributeModifier.Operation.ADD_VALUE)));
        near(h, 0, GearScore.attributeValue(attr, 1, List.of(mod("n", -10, AttributeModifier.Operation.ADD_VALUE))), 1e-9, "attack damage floor");
        attrCase(h, "clamps to the maximum", Attributes.MAX_HEALTH, 20, List.of(mod("m", 5000, AttributeModifier.Operation.ADD_VALUE)));
        near(h, 1024, GearScore.attributeValue(Attributes.MAX_HEALTH, 20, List.of(mod("m", 5000, AttributeModifier.Operation.ADD_VALUE))), 1e-9, "health cap");
        h.succeed();
    }

    /** The armor formula is vanilla's (CombatRules.getDamageAfterAbsorb for a hit without a weapon). */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void afterArmorFollowsVanilla(GameTestHelper h) {
        LivingEntity p = EntityType.ZOMBIE.create(h.getLevel()); // never added to the level; the no-weapon path ignores it
        DamageSource src = h.getLevel().damageSources().generic();
        double[][] cases = {{9, 20, 12}, {9, 0, 0}, {40, 24, 16}, {3, 30, 40}, {100, 20, 12}, {14.5, 26, 20}};
        for (double[] c : cases) {
            float vanilla = CombatRules.getDamageAfterAbsorb(p, (float) c[0], src, (float) c[1], (float) c[2]);
            near(h, vanilla, GearScore.afterArmor(c[0], c[1], c[2]), 1e-4, "hit " + c[0] + ", armor " + c[1] + ", toughness " + c[2]);
        }
        h.succeed();
    }

    /** Effective health: max health times hit over damage taken; Protection caps at 20 points as vanilla's. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void effectiveHealthOfTheNetheriteReference(GameTestHelper h) {
        // Netherite with Protection IV against a 9-damage hit: 9 x (1 - 18.2/25) = 2.448, x (1 - 16/25) = 0.88128.
        near(h, 180 / 0.88128, GearScore.effectiveHealth(20, 20, 12, 16, 9), 1e-6, "netherite, Protection IV");
        near(h, 20, GearScore.effectiveHealth(20, 0, 0, 0, 9), 1e-9, "no armor: just the health");
        near(h, GearScore.effectiveHealth(20, 0, 0, 20, 10), GearScore.effectiveHealth(20, 0, 0, 40, 10), 1e-9, "Protection caps at 20");
        near(h, 100, GearScore.effectiveHealth(20, 0, 0, 20, 10), 1e-9, "20 points: 80% less");
        near(h, 2.0 * GearScore.effectiveHealth(20, 20, 12, 16, 9), GearScore.effectiveHealth(40, 20, 12, 16, 9), 1e-9,
                "twice the health, twice the effective health");
        // Protection against vanilla's getDamageAfterMagicAbsorb, on top of the armor step.
        for (double prot : new double[] {0, 16, 20, 25, 40}) {
            double armored = GearScore.afterArmor(9, 20, 12);
            double vanilla = CombatRules.getDamageAfterMagicAbsorb((float) armored, (float) prot);
            near(h, 180 * 9 / vanilla, GearScore.effectiveHealth(20 * 9, 20, 12, prot, 9), 1e-3, "protection " + prot);
        }
        h.succeed();
    }

    /** A zero (or negative) hit gives the finite limit of the same formula, never infinity or NaN. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void effectiveHealthOfAZeroHitIsFinite(GameTestHelper h) {
        near(h, 20 / ((1 - 20 / 25.0) * (1 - 16 / 25.0)), GearScore.effectiveHealth(20, 20, 12, 16, 0), 1e-9, "zero hit");
        near(h, 20 / (1 - 10 / 25.0), GearScore.effectiveHealth(20, 10, 0, 0, 0), 1e-9, "armor 10, zero hit");
        near(h, 20, GearScore.effectiveHealth(20, 0, 0, 0, 0), 1e-9, "no armor");
        near(h, GearScore.effectiveHealth(20, 20, 12, 16, 0), GearScore.effectiveHealth(20, 20, 12, 16, -3), 1e-9, "negative hit");
        near(h, GearScore.effectiveHealth(20, 20, 12, 16, 1e-6), GearScore.effectiveHealth(20, 20, 12, 16, 0), 1e-3, "continuous at zero");
        h.succeed();
    }
}
