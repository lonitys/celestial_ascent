package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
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

    // ---- players: offense and defense, read from the items ----------------------------------

    private static ServerPlayer bare(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.getInventory().clearContent();
        p.removeAllEffects();
        return p;
    }

    private static void done(GameTestHelper h, ServerPlayer p) {
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    /** Offense: the best melee damage per second on the hotbar, whichever slot is selected; the main inventory does not count. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void offenseTakesTheBestHotbarItem(GameTestHelper h) {
        ServerPlayer p = bare(h);
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        p.getInventory().setItem(0, new ItemStack(Items.WOODEN_SWORD));
        p.getInventory().setItem(4, BenchGear.enchanted(h.getLevel(), "minecraft:netherite_sword", Enchantments.SHARPNESS, 4));
        p.getInventory().setItem(9, BenchGear.enchanted(h.getLevel(), "celestialascent:ascendant_sword", Enchantments.SHARPNESS, 0)); // off the hotbar
        p.getInventory().selected = 0;
        near(h, 16.8, GearScore.offense(p, boss), 1e-3, "the netherite sword in slot 5 with Sharpness IV: (1 + 7 + 2.5) x 1.6");
        p.getInventory().setItem(4, ItemStack.EMPTY);
        near(h, 6.4, GearScore.offense(p, boss), 1e-3, "the wooden sword: (1 + 3) x 1.6");
        p.getInventory().clearContent();
        near(h, 4.0, GearScore.offense(p, boss), 1e-3, "an empty hotbar: the fist, 1 x 4");
        done(h, p);
    }

    /** Effects count (Strength); the mod's weakness and resistance multipliers do not (a titan weapon of either element). */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void offenseCountsEffectsNotTheModsCounters(GameTestHelper h) {
        ServerPlayer p = bare(h);
        FrostTitan frost = Titans.FROST_TITAN.get().create(h.getLevel());
        MagmaTitan magma = Titans.MAGMA_TITAN.get().create(h.getLevel());
        p.getInventory().setItem(0, BenchGear.enchanted(h.getLevel(), "minecraft:netherite_sword", Enchantments.SHARPNESS, 4));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 600, 0));
        near(h, 21.6, GearScore.offense(p, frost), 1e-3, "Strength I: (8 + 3 + 2.5) x 1.6");
        p.removeAllEffects();
        ItemStack frostSword = BenchGear.enchanted(h.getLevel(), "celestialascent:titan_sword", Enchantments.SHARPNESS, 0);
        frostSword.set(Titans.ELEMENT.get(), Element.FROST);
        p.getInventory().setItem(0, frostSword);
        near(h, 14.4, GearScore.offense(p, magma), 1e-3, "a frost titan sword against the Magma Titan (weak to it): 9 x 1.6");
        near(h, GearScore.offense(p, magma), GearScore.offense(p, frost), 1e-9, "the same against the Frost Titan (resists it)");
        done(h, p);
    }

    /** A real player's held item (its modifiers applied to the attribute) counts once, as on a mock player. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void offenseCountsTheHeldItemOnce(GameTestHelper h) {
        ServerPlayer p = bare(h);
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        p.getInventory().setItem(0, BenchGear.enchanted(h.getLevel(), "minecraft:netherite_sword", Enchantments.SHARPNESS, 4));
        p.getInventory().selected = 0;
        near(h, 16.8, GearScore.offense(p, boss), 1e-3, "before the modifiers are applied");
        BenchGear.applyEquipment(p);
        near(h, 8, p.getAttributeValue(Attributes.ATTACK_DAMAGE), 1e-6, "applied: 8 damage");
        near(h, 1.6, p.getAttributeValue(Attributes.ATTACK_SPEED), 1e-6, "applied: 1.6 attacks per second");
        near(h, 16.8, GearScore.offense(p, boss), 1e-3, "after: still once");
        near(h, 4.0, GearScore.offenseWith(p, boss, ItemStack.EMPTY), 1e-3, "after: the fist in place of the held sword drops its modifiers");
        done(h, p);
    }

    /** Defense: armor, toughness and Protection from the worn items, counted once also when applied; armor floored as vanilla's. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void defenseCountsArmorToughnessAndProtection(GameTestHelper h) {
        ServerPlayer p = bare(h);
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(h.getLevel(), "minecraft:netherite_" + piece, Enchantments.PROTECTION, 4);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
        near(h, 20, GearScore.armor(p), 1e-6, "netherite armor points");
        near(h, 12, GearScore.toughness(p), 1e-6, "netherite toughness");
        near(h, 16, GearScore.protection(p, boss), 1e-6, "Protection IV on four pieces");
        near(h, 20, GearScore.maxHealth(p), 1e-6, "max health");
        near(h, 180 / 0.88128, GearScore.defense(p, boss, 9), 1e-3, "effective health against a 9-damage hit");
        BenchGear.applyEquipment(p);
        near(h, 20, GearScore.armor(p), 1e-6, "applied: still once");
        near(h, p.getArmorValue(), GearScore.armor(p), 1e-9, "applied: vanilla's armor value");
        // A fractional armor modifier: vanilla floors armor (LivingEntity.getArmorValue), not toughness.
        p.getAttribute(Attributes.ARMOR).addTransientModifier(mod("frac_armor", 0.7, AttributeModifier.Operation.ADD_VALUE));
        p.getAttribute(Attributes.ARMOR_TOUGHNESS).addTransientModifier(mod("frac_toughness", 0.5, AttributeModifier.Operation.ADD_VALUE));
        near(h, 20, GearScore.armor(p), 1e-9, "20.7 armor counts as 20");
        near(h, p.getArmorValue(), GearScore.armor(p), 1e-9, "as vanilla's getArmorValue");
        near(h, 12.5, GearScore.toughness(p), 1e-9, "toughness is not floored");
        near(h, GearScore.effectiveHealth(20, 20, 12.5, 16, 9), GearScore.defense(p, boss, 9), 1e-9, "defense uses the floored armor");
        done(h, p);
    }

    /** Without armor the defense is the max health, Health Boost included. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void defenseWithoutArmorIsTheHealth(GameTestHelper h) {
        ServerPlayer p = bare(h);
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        near(h, 20, GearScore.defense(p, boss, 9), 1e-6, "bare");
        p.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, 600, 0));
        near(h, 24, GearScore.defense(p, boss, 9), 1e-6, "Health Boost I: 24");
        done(h, p);
    }
}
