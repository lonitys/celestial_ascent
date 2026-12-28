package com.celestialascent.test;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.SetId;
import com.celestialascent.weapons.Enchants;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.ranged.RangedValues;
import com.celestialascent.weapons.ranged.Shot;
import com.celestialascent.weapons.ranged.ShotDamage;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.minecraft.world.item.enchantment.effects.EnchantmentValueEffect;
import net.minecraft.world.item.enchantment.effects.MultiplyValue;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** The enchantments of the mod's bows and crossbows: what each adds to a shot, and which are vanilla's untouched. */
@GameTestHolder(CelestialAscent.MODID)
@PrefixGameTestTemplate(false)
public final class ShotEnchantTests {
    private ShotEnchantTests() {}

    static final String ENCHANT = "d1_enchant", ENCHANT_BOSS = "d1_enchant_boss";
    private static final List<WeaponKind> RANGED = RangedItemTests.RANGED;
    private static final Vec3 AT = new Vec3(7.5, 2, 7.5);

    private static ItemStack weapon(SetId set, WeaponKind kind, int stage) {
        return ShotTests.weapon(set, kind, stage);
    }

    private static Holder<Enchantment> holder(GameTestHelper h, ResourceKey<Enchantment> key) {
        return h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
    }

    /** An enchantment no registry knows, as another mod's data could bring one: this effect on every hit's damage. */
    private static Holder<Enchantment> foreign(EnchantmentValueEffect effect) {
        HolderSet<Item> any = HolderSet.direct(BuiltInRegistries.ITEM.wrapAsHolder(Items.BOW));
        return Holder.direct(Enchantment.enchantment(Enchantment.definition(any, 1, 5, Enchantment.constantCost(1), Enchantment.constantCost(1), 1, EquipmentSlotGroup.ANY))
                .withEffect(EnchantmentEffectComponents.DAMAGE, effect).build(ResourceLocation.fromNamespaceAndPath("test", "foreign")));
    }

    /** Power gives a full shot 1 damage a level, whatever the arrow's speed, not vanilla's 0.5 times it. */
    @GameTest(template = CoreTests.FLOOR, batch = ENCHANT)
    public static void powerAddsOneALevel(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        try {
            for (SetId set : SetId.values()) for (int level = 1; level <= 5; level++) {
                AbstractArrow a = ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, weapon(set, WeaponKind.BOW, 1), Enchantments.POWER, level));
                CoreTests.eq(h, (float) RangedValues.damage(set, WeaponKind.BOW, 1) + level, ShotTestKit.damage(a, target), set.key + " bow with Power " + level);
                h.assertTrue(a.getBaseDamage() >= 0, "its base damage, " + a.getBaseDamage());
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * Celestial Bane counts what it adds to a sword's hit on a boss, 2.5 a level, x1.45 for an arrow and x2 for a bolt: +18
     * and +25 at V; nothing on anything else. The arrow's base damage never turns negative for it. On an arrow that is no
     * shot of ours (a vanilla bow enchanted by command) it works as it always did.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENCHANT_BOSS)
    public static void celestialBaneByLevelAndKind(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity husk = ShotTestKit.dummy(h, new Vec3(3.5, 2, 5.5));
        WitherBoss wither = ShotTestKit.dummy(h.spawnWithNoFreeWill(EntityType.WITHER, new Vec3(8.5, 2, 9.5)));
        wither.setNoAi(true);
        int[] arrow = {4, 7, 11, 15, 18}, bolt = {5, 10, 15, 20, 25};
        List<String> wrong = new ArrayList<>();
        try {
            for (SetId set : new SetId[]{SetId.TITAN, SetId.STELLAR}) for (WeaponKind kind : RANGED) for (int level = 1; level <= 5; level++) {
                ItemStack s = ShotTestKit.enchant(h, weapon(set, kind, 1), Enchants.CELESTIAL_BANE, level);
                int plain = RangedValues.damage(set, kind, 1), want = plain + (kind == WeaponKind.BOW ? arrow : bolt)[level - 1];
                String what = set.key + " " + kind.key + " with Bane " + level;
                AbstractArrow a = ShotTestKit.shoot(h, p, s);
                float dealt = ShotTestKit.damage(a, wither);
                if (dealt != want || a.getBaseDamage() < 0) wrong.add(what + ": " + dealt + " for " + want + ", base damage " + a.getBaseDamage());
                a = ShotTestKit.shoot(h, p, s);
                dealt = ShotTestKit.damage(a, wither, new Vec3(0, 0, 9));
                if (dealt != want || a.getBaseDamage() < 0) wrong.add(what + ", three times as fast: " + dealt + " for " + want + ", base damage " + a.getBaseDamage());
                a = ShotTestKit.shoot(h, p, s);
                dealt = ShotTestKit.damage(a, husk);
                if (dealt != plain) wrong.add(what + " on a husk: " + dealt);
            }
            CoreTests.eq(h, List.of(), wrong, "shots with Celestial Bane");
            AbstractArrow a = ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, new ItemStack(Items.BOW), Enchants.CELESTIAL_BANE, 5), InteractionHand.MAIN_HAND, 10, new ItemStack(Items.ARROW)).get(0);
            CoreTests.eq(h, 15f, ShotTestKit.damage(a, wither, new Vec3(0, 0, 1)), "a half-drawn vanilla bow's at 1 block a tick: 2 + 12.5, rounded up");
        } finally {
            ShotTestKit.done(h, p);
            wither.discard();
        }
        h.succeed();
    }

    /** Celestial Bane and Power exclude each other, asked either way, as Bane and Sharpness always did; Stage Breaker goes with both. */
    @GameTest(template = CoreTests.FLOOR, batch = ENCHANT)
    public static void baneAndPowerExcludeEachOther(GameTestHelper h) {
        Holder<Enchantment> bane = holder(h, Enchants.CELESTIAL_BANE), power = holder(h, Enchantments.POWER), breaker = holder(h, Enchants.STAGE_BREAKER);
        for (ResourceKey<Enchantment> other : List.of(Enchantments.POWER, Enchantments.SHARPNESS, Enchantments.SMITE, Enchantments.BANE_OF_ARTHROPODS, Enchantments.IMPALING)) {
            h.assertFalse(Enchantment.areCompatible(bane, holder(h, other)), "Bane with " + other.location());
            h.assertFalse(Enchantment.areCompatible(holder(h, other), bane), other.location() + " with Bane");
        }
        for (ResourceKey<Enchantment> other : List.of(Enchantments.PUNCH, Enchantments.FLAME, Enchantments.INFINITY, Enchantments.UNBREAKING)) {
            h.assertTrue(Enchantment.areCompatible(bane, holder(h, other)) && Enchantment.areCompatible(power, holder(h, other)), "both with " + other.location());
        }
        h.assertTrue(Enchantment.areCompatible(breaker, bane) && Enchantment.areCompatible(breaker, power), "Stage Breaker with both");
        h.assertTrue(Enchantment.areCompatible(power, holder(h, Enchantments.SHARPNESS)), "vanilla's own rules stay: Power and Sharpness");
        h.succeed();
    }

    /**
     * Any other damage enchantment counts what it adds to a sword's hit of the same set and stage, x1.45 or x2: Sharpness V's
     * +3, a foreign one's half again. Vanilla's formula still ends at the total, whether effects add, multiply or both.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENCHANT)
    public static void otherDamageEnchantments(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        Holder<Enchantment> half = foreign(new MultiplyValue(LevelBasedValue.constant(1.5f))), third = foreign(new MultiplyValue(LevelBasedValue.constant(1 / 3f)));
        try {
            // titan, stage I: the sword's hit is 9
            check(h, p, target, WeaponKind.BOW, 17, s -> ShotTestKit.enchant(h, s, Enchantments.SHARPNESS, 5));
            check(h, p, target, WeaponKind.CROSSBOW, 24, s -> ShotTestKit.enchant(h, s, Enchantments.SHARPNESS, 5));
            check(h, p, target, WeaponKind.BOW, 20, s -> s.enchant(half, 1)); // 13 + 4.5 x 1.45
            check(h, p, target, WeaponKind.CROSSBOW, 27, s -> s.enchant(half, 1)); // 18 + 4.5 x 2
            check(h, p, target, WeaponKind.BOW, 4, s -> s.enchant(third, 1)); // 13 - 6 x 1.45
            check(h, p, target, WeaponKind.BOW, 25, s -> { // 13 + 5 + 4.5 x 1.45
                s.enchant(half, 1);
                ShotTestKit.enchant(h, s, Enchantments.POWER, 5);
            });
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** A shot of a titan weapon at stage I with these enchantments: the total says {@code want}, and so does the hit, at three speeds. */
    private static void check(GameTestHelper h, ServerPlayer p, LivingEntity target, WeaponKind kind, float want, java.util.function.Consumer<ItemStack> enchant) {
        ItemStack s = weapon(SetId.TITAN, kind, 1);
        enchant.accept(s);
        for (double v : new double[]{3, 1.2, 4.5}) {
            AbstractArrow a = ShotTestKit.shoot(h, p, s);
            CoreTests.eq(h, want, ShotDamage.total(a, Shot.of(a), s, target), kind.key + " with " + s.getTagEnchantments() + ": its total");
            CoreTests.eq(h, want, ShotTestKit.damage(a, target, new Vec3(0, 0, v)), kind.key + " with " + s.getTagEnchantments() + " at " + v + " a tick");
            h.assertTrue(a.getBaseDamage() >= 0, "its base damage, " + a.getBaseDamage());
        }
    }

    /**
     * The total is exact at any speed, also where vanilla's own part for Power (2.5 times the speed at V) is more than the
     * whole: a fast arrow from a fast flier. An arrow that is no shot any more has vanilla's base damage again.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENCHANT)
    public static void theTotalIsExactAtAnySpeed(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT), second = ShotTestKit.dummy(h, new Vec3(3.5, 2, 7.5));
        try {
            for (int stage : new int[]{1, 4}) for (int speed : new int[]{3, 6, 9, 12}) {
                String what = "stage " + stage + " at " + speed + " blocks a tick";
                float want = RangedValues.damage(SetId.TITAN, WeaponKind.BOW, stage) + 5;
                ItemStack s = ShotTestKit.enchant(h, weapon(SetId.TITAN, WeaponKind.BOW, stage), Enchantments.POWER, 5);
                AbstractArrow a = ShotTestKit.shoot(h, p, ShotTestKit.enchant(h, s, Enchantments.PIERCING, 1));
                CoreTests.eq(h, want, ShotTestKit.damage(a, target, new Vec3(0, 0, speed)), what);
                CoreTests.eq(h, want, ShotTestKit.damage(a, second, new Vec3(0, 0, 1)), what + ", slow on the second it pierces");
                Shot.forget(a);
                CoreTests.eq(h, 2.0, a.getBaseDamage(), what + ": its base damage as a plain arrow");
                a.discard();
            }
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /**
     * Loading: 30 ticks, 27/25/22 with Quick Charge I to III, half of what it saves on vanilla's crossbow; loaded at that
     * tick and not before, in every set. Vanilla's own keeps 25 and 20/15/10, in Ascendant armour too.
     */
    @GameTest(template = CoreTests.FLOOR, batch = ENCHANT)
    public static void loadingWithQuickCharge(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        int[] ours = {30, 27, 25, 22}, vanilla = {25, 20, 15, 10};
        try {
            p.getInventory().setItem(9, new ItemStack(Items.ARROW, 64));
            for (int level = 0; level <= 3; level++) {
                for (SetId set : SetId.values()) {
                    ItemStack s = weapon(set, WeaponKind.CROSSBOW, 1);
                    if (level > 0) ShotTestKit.enchant(h, s, Enchantments.QUICK_CHARGE, level);
                    String what = set.key + " crossbow with Quick Charge " + level;
                    CoreTests.eq(h, ours[level], CrossbowItem.getChargeDuration(s, p), what);
                    CoreTests.eq(h, List.of(ours[level], ours[level]), List.of(RangedValues.loadTicks(s, p), RangedValues.loadTicks(s, null)), what + ", with and without a shooter");
                    CoreTests.eq(h, ours[level] + 3, s.getUseDuration(p), what + ": its use lasts vanilla's 3 ticks longer");
                    BuildTestKit.hold(p, s);
                    for (int held : new int[]{ours[level] - 1, ours[level]}) {
                        s.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
                        s.releaseUsing(h.getLevel(), p, s.getUseDuration(p) - held);
                        p.stopUsingItem();
                        CoreTests.eq(h, held == ours[level], CrossbowItem.isCharged(s), what + ": loaded after " + held + " ticks");
                    }
                }
            }
            ShotTests.ascend(p);
            for (int level = 0; level <= 3; level++) {
                ItemStack s = new ItemStack(Items.CROSSBOW);
                if (level > 0) ShotTestKit.enchant(h, s, Enchantments.QUICK_CHARGE, level);
                CoreTests.eq(h, vanilla[level], CrossbowItem.getChargeDuration(s, p), "vanilla's crossbow with Quick Charge " + level);
            }
            ItemStack s = ShotTestKit.enchant(h, weapon(SetId.ASCENDANT, WeaponKind.CROSSBOW, 1), Enchantments.QUICK_CHARGE, 3);
            CoreTests.eq(h, 18, CrossbowItem.getChargeDuration(s, p), "Quick Charge III in Ascendant armour: 22 / 1.25");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }

    /** Punch, Flame, Infinity, Multishot and Piercing do on ours what they do on vanilla's own weapons. */
    @GameTest(template = CoreTests.FLOOR, batch = ENCHANT)
    public static void theOthersAreVanillas(GameTestHelper h) {
        ServerPlayer p = ShotTestKit.archer(h);
        LivingEntity target = ShotTestKit.dummy(h, AT);
        target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        List<List<Object>> seen = new ArrayList<>();
        try {
            for (Item bow : List.of(Items.BOW, RangedItemTests.item(SetId.TITAN, WeaponKind.BOW))) {
                ItemStack s = new ItemStack(bow);
                ShotTestKit.enchant(h, ShotTestKit.enchant(h, ShotTestKit.enchant(h, s, Enchantments.PUNCH, 2), Enchantments.FLAME, 1), Enchantments.INFINITY, 1);
                AbstractArrow a = ShotTestKit.shoot(h, p, s);
                target.clearFire();
                target.setDeltaMovement(Vec3.ZERO);
                ShotTestKit.damage(a, target, new Vec3(0, 0, 3));
                Vec3 push = target.getDeltaMovement();
                h.assertTrue(push.z > 1, bow + ": Punch II pushes, " + push);
                seen.add(List.of(a.pickup, p.getInventory().getItem(9).getCount(), target.getRemainingFireTicks(), Math.round(push.z * 1000), Math.round(push.y * 1000)));
            }
            CoreTests.eq(h, seen.get(0), seen.get(1), "Infinity's pickup and quiver, Flame's fire, Punch's push");
            target.clearFire();
            seen.clear();
            for (Item crossbow : List.of(Items.CROSSBOW, RangedItemTests.item(SetId.TITAN, WeaponKind.CROSSBOW))) {
                ItemStack s = ShotTestKit.enchant(h, ShotTestKit.enchant(h, new ItemStack(crossbow), Enchantments.MULTISHOT, 1), Enchantments.PIERCING, 4);
                List<AbstractArrow> bolts = ShotTestKit.shoot(h, p, s, InteractionHand.MAIN_HAND, ShotTestKit.fullTicks(p, s), new ItemStack(Items.ARROW));
                seen.add(List.of(bolts.size(), bolts.stream().map(AbstractArrow::getPierceLevel).toList(), bolts.stream().map(a -> a.pickup).sorted().toList(),
                        p.getInventory().getItem(9).getCount(), bolts.stream().map(a -> Math.round(Math.toDegrees(Math.atan2(a.getDeltaMovement().x, a.getDeltaMovement().z)) / 10)).sorted().toList()));
                if (crossbow != Items.CROSSBOW) {
                    CoreTests.eq(h, List.of(false, true, true), bolts.stream().map(a -> Shot.of(a).extra()).toList(), "one bolt is the shot's own");
                    GearScoreTests.near(h, 0, Math.toDegrees(Math.atan2(bolts.get(0).getDeltaMovement().x, bolts.get(0).getDeltaMovement().z)), 5, "the middle one");
                    for (AbstractArrow a : bolts) {
                        boolean extra = Shot.of(a).extra();
                        CoreTests.eq(h, 18f, ShotTestKit.damage(a, target, new Vec3(0, 0, 3.15)), "every bolt's full damage");
                        CoreTests.eq(h, !extra, Shot.of(a).main(target), "the main target is the middle bolt's alone");
                    }
                }
                bolts.forEach(AbstractArrow::discard);
            }
            CoreTests.eq(h, seen.get(0), seen.get(1), "Multishot's bolts and angles, Piercing's level");
        } finally {
            ShotTestKit.done(h, p);
        }
        h.succeed();
    }
}
