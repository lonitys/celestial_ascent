package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.boss.difficulty.GearScore;
import com.celestialascent.progress.Constellations;
import com.celestialascent.progress.Progress;
import com.celestialascent.titans.Element;
import com.celestialascent.titans.FrostTitan;
import com.celestialascent.titans.MagmaTitan;
import com.celestialascent.titans.Titans;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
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
        if (!(Math.abs(expected - actual) <= eps)) h.fail(what + ": expected " + expected + " but was " + actual); // NaN fails too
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

    /** A non-finite score becomes 0 (NaN would pass Mth.clamp and reach the boss's health), a negative one too. */
    @GameTest(template = CoreTests.FLOOR, batch = TuningTests.PURE)
    public static void saneScoresAreFiniteAndNotNegative(GameTestHelper h) {
        double nanHit = GearScore.effectiveHealth(20, 20, 12, 16, Double.NaN);
        h.assertTrue(Double.isNaN(nanHit), "the raw formula passes a NaN hit on: " + nanHit);
        near(h, 0, GearScore.sane(nanHit), 0, "NaN");
        near(h, 0, GearScore.sane(GearScore.effectiveHealth(20, 20, 12, 16, Double.POSITIVE_INFINITY)), 0, "an infinite hit (Inf / Inf)");
        near(h, 0, GearScore.sane(Double.POSITIVE_INFINITY), 0, "+infinity");
        near(h, 0, GearScore.sane(Double.NEGATIVE_INFINITY), 0, "-infinity");
        near(h, 0, GearScore.sane(-3), 0, "negative");
        near(h, 16.8, GearScore.sane(16.8), 0, "a finite score as it is");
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
        near(h, 2.0, GearScore.offense(p, boss), 1e-3, "an empty hotbar: the fist, 1 x 2 (speed 4, but at most 2 hits a second land)");
        p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.NETHERITE_SWORD));
        near(h, 2.0, GearScore.offense(p, boss), 1e-3, "a sword in the off hand: its main-hand modifiers do not count");
        // Another mod's trinket: +50 attack damage in the main hand (attribute modifiers component), no speed modifier.
        ItemStack trinket = new ItemStack(Items.STICK);
        trinket.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, mod("trinket", 50, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND).build());
        p.getInventory().setItem(8, trinket);
        near(h, 102, GearScore.offense(p, boss), 1e-3, "a +50 trinket: 51 x 2, not 51 x 4");
        done(h, p);
    }

    /** Effects count (Strength); the mod's weakness and resistance multipliers (a titan weapon of either element) and its stages do not. */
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
        frostSword.set(ArmorStages.STAGE.get(), 2);
        near(h, 14.4, GearScore.offense(p, magma), 1e-3, "stage II is earned by kills and left out (its +1 damage too): still 9 x 1.6");
        p.getInventory().clearContent();
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 600, 0));
        near(h, 8.0, GearScore.offense(p, frost), 1e-3, "the fist with Strength I: 2 x its 4 damage");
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
        near(h, 2.0, GearScore.offenseWith(p, boss, ItemStack.EMPTY), 1e-3, "after: the fist in place of the held sword drops its modifiers");
        // BenchGear swaps gear as a tick would: the old item's modifiers come off before the new ones go on.
        p.getInventory().setItem(0, new ItemStack(Items.IRON_AXE));
        BenchGear.applyEquipment(p);
        near(h, 9, p.getAttributeValue(Attributes.ATTACK_DAMAGE), 1e-6, "reapplied with an iron axe: 1 + 8");
        near(h, 0.9, p.getAttributeValue(Attributes.ATTACK_SPEED), 1e-6, "reapplied: 4 - 3.1");
        p.getInventory().setItem(0, ItemStack.EMPTY);
        BenchGear.applyEquipment(p);
        near(h, 1, p.getAttributeValue(Attributes.ATTACK_DAMAGE), 1e-6, "reapplied empty-handed: the base 1");
        near(h, 4, p.getAttributeValue(Attributes.ATTACK_SPEED), 1e-6, "reapplied empty-handed: the base 4");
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
        near(h, 0, GearScore.defense(p, boss, Double.NaN), 0, "a NaN hit: 0, never NaN");
        done(h, p);
    }

    /** The constellations (the mod's own bonuses for bosses beaten) never raise the score: reference gear scores the same. */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void scoreLeavesTheConstellationsOut(GameTestHelper h) {
        ServerPlayer p = bare(h);
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel());
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(h.getLevel(), "minecraft:netherite_" + piece, Enchantments.PROTECTION, 4);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
        p.getInventory().setItem(0, BenchGear.enchanted(h.getLevel(), "minecraft:netherite_sword", Enchantments.SHARPNESS, 4));
        BenchGear.applyEquipment(p);
        double offense = GearScore.offense(p, boss), defense = GearScore.defense(p, boss, 9);
        double health = GearScore.maxHealth(p), armor = GearScore.armor(p), toughness = GearScore.toughness(p);
        for (Constellations.Entry c : Constellations.ALL) Progress.recordKill(p, c.boss()); // applies them as a kill does
        near(h, 28, p.getAttributeValue(Attributes.MAX_HEALTH), 1e-6, "the constellations are on the player: dragon and herald +2 health each, The Crown +4");
        near(h, 21, p.getAttributeValue(Attributes.ARMOR), 1e-6, "frost +1 armor");
        near(h, 13, p.getAttributeValue(Attributes.ARMOR_TOUGHNESS), 1e-6, "colossus +1 toughness");
        near(h, 8.4, p.getAttributeValue(Attributes.ATTACK_DAMAGE), 1e-6, "sovereign +5 % (multiplied base): 8 x 1.05");
        near(h, offense, GearScore.offense(p, boss), 0, "offense unchanged");
        near(h, defense, GearScore.defense(p, boss, 9), 0, "defense unchanged");
        near(h, health, GearScore.maxHealth(p), 0, "max health unchanged");
        near(h, armor, GearScore.armor(p), 0, "armor unchanged");
        near(h, toughness, GearScore.toughness(p), 0, "toughness unchanged");
        done(h, p);
    }

    private static void wearSet(GameTestHelper h, ServerPlayer p, String set) {
        for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
            ItemStack s = BenchGear.enchanted(h.getLevel(), "celestialascent:" + set + "_" + piece, Enchantments.PROTECTION, 0);
            p.setItemSlot(p.getEquipmentSlotForItem(s), s);
        }
    }

    private static void stageAll(ServerPlayer p, int stage) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (ArmorStages.evolves(p.getItemBySlot(slot))) p.getItemBySlot(slot).set(ArmorStages.STAGE.get(), stage);
        }
        for (int i = 0; i < 9; i++) {
            if (ArmorStages.evolves(p.getInventory().getItem(i))) p.getInventory().getItem(i).set(ArmorStages.STAGE.get(), stage);
        }
    }

    /**
     * The evolution stages never raise the score (B1 spec §2): they are earned by killing bosses, like the constellations.
     * A stage III titan sword and a stage III titan armor set score exactly as at stage I, read from the items, with their
     * modifiers applied as a real player's are, and with the sword on the hotbar but not held. A full set's bonuses still
     * count, at any stage (the Void set's +4 max health).
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void scoreLeavesTheStagesOut(GameTestHelper h) {
        ServerPlayer p = bare(h);
        FrostTitan frost = Titans.FROST_TITAN.get().create(h.getLevel());
        MagmaTitan magma = Titans.MAGMA_TITAN.get().create(h.getLevel());
        wearSet(h, p, "titan");
        ItemStack sword = BenchGear.enchanted(h.getLevel(), "celestialascent:titan_sword", Enchantments.SHARPNESS, 0);
        sword.set(Titans.ELEMENT.get(), Element.FROST);
        p.getInventory().setItem(0, sword);
        p.getInventory().selected = 0;
        BenchGear.applyEquipment(p);
        double offense = GearScore.offense(p, magma), defense = GearScore.defense(p, frost, 9);
        double armor = GearScore.armor(p), toughness = GearScore.toughness(p);
        near(h, 14.4, offense, 1e-3, "stage I: 9 x 1.6");
        near(h, 24, armor, 1e-6, "stage I titan armor: 4 + 7 + 9 + 4");
        near(h, 16, toughness, 1e-6, "stage I titan toughness: 4 x 4");
        stageAll(p, 3);
        near(h, offense, GearScore.offense(p, magma), 0, "stage III, read from the items: offense as at stage I");
        near(h, armor, GearScore.armor(p), 0, "stage III, read from the items: armor as at stage I");
        near(h, toughness, GearScore.toughness(p), 0, "stage III, read from the items: toughness as at stage I");
        near(h, defense, GearScore.defense(p, frost, 9), 0, "stage III, read from the items: defense as at stage I");
        BenchGear.applyEquipment(p);
        near(h, 11, p.getAttributeValue(Attributes.ATTACK_DAMAGE), 1e-6, "applied: the stage's +2 damage is on the player");
        near(h, 30, p.getAttributeValue(Attributes.ARMOR), 1e-6, "applied: +2 armor a piece (24 + 8, capped at 30)");
        near(h, 20, p.getAttributeValue(Attributes.ARMOR_TOUGHNESS), 1e-6, "applied: +1 toughness a piece (16 + 4)");
        near(h, offense, GearScore.offense(p, magma), 0, "stage III, applied: offense as at stage I");
        near(h, armor, GearScore.armor(p), 0, "stage III, applied: armor as at stage I");
        near(h, toughness, GearScore.toughness(p), 0, "stage III, applied: toughness as at stage I");
        near(h, defense, GearScore.defense(p, frost, 9), 0, "stage III, applied: defense as at stage I");
        p.getInventory().selected = 4; // an empty slot: the sword is on the hotbar, not held
        BenchGear.applyEquipment(p);
        near(h, offense, GearScore.offense(p, magma), 0, "stage III on the hotbar, not held: offense as at stage I");
        // A full set's bonuses come from the gear itself: they count at every stage.
        wearSet(h, p, "void");
        BenchGear.applyEquipment(p);
        near(h, 24, GearScore.maxHealth(p), 1e-6, "the Void set's +4 max health counts at stage I");
        stageAll(p, 3);
        BenchGear.applyEquipment(p);
        near(h, 24, GearScore.maxHealth(p), 1e-6, "the Void set's +4 max health counts at stage III");
        done(h, p);
    }

    /**
     * A swap the player's own tick has not applied yet (equipment applies in ServerPlayer.doTick, after the level tick in
     * which a boss scores) never leaks the old item: its base attack damage and speed and its stage's modifiers are
     * dropped whatever the slot holds now. With a stage III sword's modifiers still on the player, a bow or nothing in the
     * slot scores as if the sword was never there; with a stage III chestplate's still on it, a stage I chestplate scores
     * as on a player who only ever wore that one.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ITEMS)
    public static void aSwapNotYetAppliedNeverLeaksTheOldItem(GameTestHelper h) {
        ServerPlayer p = bare(h), fresh = bare(h);
        FrostTitan frost = Titans.FROST_TITAN.get().create(h.getLevel());
        MagmaTitan magma = Titans.MAGMA_TITAN.get().create(h.getLevel());
        ItemStack sword = BenchGear.enchanted(h.getLevel(), "celestialascent:titan_sword", Enchantments.SHARPNESS, 0);
        sword.set(Titans.ELEMENT.get(), Element.FROST);
        sword.set(ArmorStages.STAGE.get(), 3);
        p.getInventory().setItem(0, sword);
        p.getInventory().selected = 0;
        BenchGear.applyEquipment(p);
        near(h, 11, p.getAttributeValue(Attributes.ATTACK_DAMAGE), 1e-6, "the stage III sword's modifiers are on the player");
        p.getInventory().setItem(0, new ItemStack(Items.BOW)); // swapped; the player's tick has not applied it
        near(h, 11, p.getAttributeValue(Attributes.ATTACK_DAMAGE), 1e-6, "not applied yet: the sword's damage is still on the player");
        fresh.getInventory().setItem(0, new ItemStack(Items.BOW));
        near(h, 2.0, GearScore.offense(fresh, magma), 1e-3, "a player who never held the sword, a bow in hand: the fist, 1 x 2");
        near(h, GearScore.offense(fresh, magma), GearScore.offense(p, magma), 0, "a bow in the slot: as if the sword was never there");
        p.getInventory().setItem(0, ItemStack.EMPTY);
        near(h, 2.0, GearScore.offense(p, magma), 1e-3, "nothing in the slot: the fist, as if the sword was never there");
        ItemStack staged = BenchGear.enchanted(h.getLevel(), "celestialascent:titan_chestplate", Enchantments.PROTECTION, 0);
        staged.set(ArmorStages.STAGE.get(), 3);
        p.setItemSlot(EquipmentSlot.CHEST, staged);
        BenchGear.applyEquipment(p);
        near(h, 11, p.getAttributeValue(Attributes.ARMOR), 1e-6, "the stage III chestplate's modifiers are on the player: 9 + 2");
        ItemStack plain = BenchGear.enchanted(h.getLevel(), "celestialascent:titan_chestplate", Enchantments.PROTECTION, 0);
        p.setItemSlot(EquipmentSlot.CHEST, plain); // swapped; not applied yet
        fresh.setItemSlot(EquipmentSlot.CHEST, plain.copy());
        near(h, 9, GearScore.armor(fresh), 1e-6, "a player who only ever wore the stage I chestplate: 9 armor");
        near(h, GearScore.armor(fresh), GearScore.armor(p), 0, "the stage I chestplate in the slot: its armor alone");
        near(h, GearScore.toughness(fresh), GearScore.toughness(p), 0, "the stage I chestplate in the slot: its toughness alone");
        near(h, GearScore.defense(fresh, frost, 9), GearScore.defense(p, frost, 9), 0, "the stage I chestplate in the slot: its defense alone");
        h.getLevel().getServer().getPlayerList().remove(fresh);
        done(h, p);
    }

    /**
     * The hit as the world's difficulty scales it, against vanilla's own path: the damage type's scaling function that
     * Player.hurt applies, on a mock player, for every difficulty and hits around Easy's turn (min(hit / 2 + 1, hit) turns
     * at 2). The Frost Titan's melee source scales (mob_attack: "when caused by a living non-player"); a player's attack
     * doesn't. In a batch of its own: it sets the world's difficulty, and puts it back within the tick.
     */
    @GameTest(template = CoreTests.FLOOR, batch = "b1_difficulty_hit")
    public static void difficultyHitIsVanillas(GameTestHelper h) {
        // The rule as the source writes it (IScalingFunction.DEFAULT).
        near(h, 0, GearScore.difficultyHit(9, Difficulty.PEACEFUL, true), 0, "peaceful");
        near(h, 5.5, GearScore.difficultyHit(9, Difficulty.EASY, true), 1e-12, "easy: 9 / 2 + 1");
        near(h, 1, GearScore.difficultyHit(1, Difficulty.EASY, true), 1e-12, "easy: a hit of 1 stays 1");
        near(h, 9, GearScore.difficultyHit(9, Difficulty.NORMAL, true), 0, "normal");
        near(h, 13.5, GearScore.difficultyHit(9, Difficulty.HARD, true), 1e-12, "hard: 1.5 x 9");
        near(h, 9, GearScore.difficultyHit(9, Difficulty.HARD, false), 0, "a source that doesn't scale");
        var server = h.getLevel().getServer();
        Difficulty before = h.getLevel().getDifficulty();
        FrostTitan boss = Titans.FROST_TITAN.get().create(h.getLevel()); // never added to the world: only its damage source
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        DamageSource melee = boss.damageSources().mobAttack(boss), byPlayer = p.damageSources().playerAttack(p);
        try {
            CoreTests.eq(h, DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER, melee.type().scaling(), "mob_attack's scaling");
            h.assertTrue(melee.scalesWithDifficulty(), "a boss's hit scales with difficulty");
            h.assertFalse(byPlayer.scalesWithDifficulty(), "a player's attack doesn't");
            for (Difficulty d : Difficulty.values()) {
                server.setDifficulty(d, true); // the default scaling function reads the target's world, not its argument
                for (double hit : new double[]{0, 0.5, 1, 2, 3, 9, 13.5}) {
                    near(h, vanilla(melee, p, hit, d), GearScore.difficultyHit(boss, hit), 1e-5, d + ", the boss's hit of " + hit);
                    near(h, vanilla(melee, p, hit, d), GearScore.difficultyHit(hit, d, true), 1e-5, d + ", a scaling hit of " + hit);
                    near(h, vanilla(byPlayer, p, hit, d), GearScore.difficultyHit(hit, d, false), 1e-5, d + ", a player's hit of " + hit);
                }
            }
        } finally {
            server.setDifficulty(before, true);
            p.discard();
        }
        h.succeed();
    }

    /** What Player.hurt makes of a hit before armor: the damage type's scaling function, never below 0. */
    private static double vanilla(DamageSource s, Player target, double hit, Difficulty d) {
        return Math.max(0, s.type().scaling().getScalingFunction().scaleDamage(s, target, (float) hit, d));
    }
}
