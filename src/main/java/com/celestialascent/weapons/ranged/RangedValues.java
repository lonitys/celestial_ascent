package com.celestialascent.weapons.ranged;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.SetId;
import com.celestialascent.evolution.StageValues;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkValues;
import com.celestialascent.evolution.perk.Perks;
import com.celestialascent.weapons.WeaponKind;
import com.celestialascent.weapons.WeaponTier;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.apache.commons.lang3.mutable.MutableFloat;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** The numbers of the bows and crossbows; no state. */
public final class RangedValues {
    private RangedValues() {}

    /** What an arrow and a bolt are worth in sword hits of the same set and stage (a bow shoots about every 22 ticks, a crossbow every 33). */
    private static final float ARROW = 1.45f, BOLT = 2f;

    /** What a bolt deals to a player. */
    public static final float PLAYER_BOLT = 0.75f;
    /** What each of Volley's two extra arrows deals. */
    public static final float VOLLEY = 0.5f;
    /** Ticks between two bolts of one player, whichever crossbows of ours they come from. */
    public static final int BOLT_GAP = 15;
    /** Ticks a shot takes besides the draw or the load, with the button held down: vanilla waits 4 ticks before it uses an item again. */
    private static final int BOW_PAUSE = 2, CROSSBOW_PAUSE = 3;

    /** Ticks of a full draw, vanilla's (BowItem.getPowerForTime), and of a load of ours. */
    public static final int DRAW = 20, LOAD = 30;
    /** Ticks of vanilla's load (CrossbowItem.getChargeDuration). */
    private static final int VANILLA_LOAD = 25;
    /** Seconds vanilla's load takes before the enchantments (CrossbowItem.getChargeDuration). */
    private static final float VANILLA_LOAD_SECONDS = VANILLA_LOAD / 20f;
    /**
     * The part of the walking speed a drawn bow of ours leaves, without Light Step; vanilla leaves 0.2 to anyone who uses an
     * item (LocalPlayer.aiStep).
     */
    public static final float DRAW_WALK = 0.6f, USE_WALK = 0.2f;

    /**
     * What this mod gives a player's attack damage or speed beyond what they hold: {@code flat} points, and {@code times} the
     * whole. Set bonuses and constellations; not a held weapon's own numbers or perks, and nothing of vanilla or another mod.
     */
    public record Bonus(float flat, float times) {
        private static final Bonus NONE = new Bonus(0, 1);
    }

    static Bonus bonus(@Nullable LivingEntity shooter, Holder<Attribute> attribute) {
        return bonus(shooter, attribute, id -> true);
    }

    /** {@link #bonus(LivingEntity, Holder)} of the modifiers {@code counted} takes. */
    static Bonus bonus(@Nullable LivingEntity shooter, Holder<Attribute> attribute, Predicate<ResourceLocation> counted) {
        AttributeInstance on = shooter == null ? null : shooter.getAttribute(attribute);
        if (on == null) return Bonus.NONE;
        List<AttributeModifier> ours = on.getModifiers().stream().filter(m -> m.id().getNamespace().equals(CelestialAscent.MODID) && counted.test(m.id())).toList();
        if (ours.isEmpty()) return Bonus.NONE;
        Set<ResourceLocation> held = new HashSet<>();
        for (EquipmentSlot hand : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
            shooter.getItemBySlot(hand).forEachModifier(hand, (attr, mod) -> {
                if (attr.is(attribute)) held.add(mod.id());
            });
        }
        double flat = 0, base = 1, total = 1;
        for (AttributeModifier m : ours) {
            if (held.contains(m.id())) continue;
            switch (m.operation()) {
                case ADD_VALUE -> flat += m.amount();
                case ADD_MULTIPLIED_BASE -> base += m.amount();
                case ADD_MULTIPLIED_TOTAL -> total *= 1 + m.amount();
            }
        }
        return new Bonus((float) flat, (float) (base * total));
    }

    /** {@code ticks} at the shooter's attack speed bonus (its share; the mod gives no flat one), at least 1. */
    private static int faster(int ticks, Bonus speed) {
        return Math.max(1, Math.round(ticks / Math.max(0.1f, speed.times())));
    }

    /** Ticks a full draw of a bow of ours takes: vanilla's 20, less with the mod's attack speed bonuses. Without a shooter, the plain 20. */
    public static int drawTicks(@Nullable LivingEntity shooter) {
        return faster(DRAW, bonus(shooter, Attributes.ATTACK_SPEED));
    }

    /**
     * Ticks the crossbow takes to load: 30, and half of what its enchantments take off vanilla's 25 (27, 25 and 22 with Quick
     * Charge I to III), less with the mod's attack speed bonuses, and then less with its own Quick Crank, except in the off
     * hand, where a weapon has no perks. Without a shooter (a tooltip), the weapon's own.
     */
    public static int loadTicks(ItemStack crossbow, @Nullable LivingEntity shooter) {
        int ticks = loadTicks(crossbow, shooter != null ? shooter.getRandom() : RandomSource.create(0), bonus(shooter, Attributes.ATTACK_SPEED));
        boolean offHand = shooter != null && crossbow == shooter.getOffhandItem();
        if (offHand || !Perks.reachedPerks(crossbow).contains(PerkId.QUICK_CRANK)) return ticks;
        return Math.max(1, ticks - Math.max(1, (int) Math.round(ticks * PerkValues.QUICK_CRANK)));
    }

    private static int loadTicks(ItemStack crossbow, RandomSource random, Bonus speed) {
        MutableFloat seconds = new MutableFloat(VANILLA_LOAD_SECONDS);
        EnchantmentHelper.runIterationOnItem(crossbow, (enchantment, level) -> enchantment.value().modifyCrossbowChargeTime(random, level, seconds));
        int vanilla = Mth.floor(Math.max(0, seconds.floatValue()) * 20);
        return faster(Mth.floor(LOAD - (VANILLA_LOAD - vanilla) / 2f), speed);
    }

    /**
     * Full shots a second with {@code weapon} at this attack speed bonus, shot after shot: one in 22 ticks from a plain bow, in
     * 33 from a crossbow. No perk of it counts, as none does in a shot's damage (ShotDamage).
     */
    static double perSecond(ItemStack weapon, RandomSource random, Bonus speed) {
        return 20.0 / (weapon.getItem() instanceof CelestialCrossbowItem ? loadTicks(weapon, random, speed) + CROSSBOW_PAUSE : faster(DRAW, speed) + BOW_PAUSE);
    }

    /** What CrossbowItem.getChargeDuration answers: our crossbows' own ticks, vanilla's for any other (CrossbowChargeMixin). */
    public static int chargeDuration(int vanilla, ItemStack crossbow, @Nullable LivingEntity shooter) {
        return crossbow.getItem() instanceof CelestialCrossbowItem ? loadTicks(crossbow, shooter) : vanilla;
    }

    /**
     * What a player's walking input ({@code left}, {@code forward}) is multiplied by before vanilla slows it for using an item:
     * while they draw a bow of ours, so that 60 % of the speed is left, not 20 %, or all of it if the bow is in the main hand
     * and has Light Step; and all of it while they load a crossbow of ours in the main hand that has Running Reload. In every
     * direction: vanilla shortens an input that is longer than 1, as a diagonal one, only after it slowed it, so here it counts
     * as 1 long at most. 1 for a rider, whose input vanilla does not slow, and for anyone else.
     */
    public static float walkFactor(LivingEntity e, float left, float forward) {
        if (!e.isUsingItem() || e.isPassenger()) return 1;
        ItemStack weapon = e.getUseItem();
        boolean bow = weapon.getItem() instanceof CelestialBowItem;
        if (!bow && !(weapon.getItem() instanceof CelestialCrossbowItem)) return 1;
        boolean whole = e.getUsedItemHand() == InteractionHand.MAIN_HAND && Perks.reachedPerks(weapon).contains(bow ? PerkId.LIGHT_STEP : PerkId.RUNNING_RELOAD);
        if (!bow && !whole) return 1;
        return (whole ? 1 : DRAW_WALK) / USE_WALK / Math.max(1, (float) Mth.length(left, forward));
    }

    /** How many sword hits' damage a full shot of the kind deals: what a sword's bonus is multiplied by for an arrow or a bolt. */
    public static float factor(WeaponKind kind) {
        return switch (kind) {
            case BOW -> ARROW;
            case CROSSBOW -> BOLT;
            case SWORD, BATTLEAXE, MULTITOOL -> throw new IllegalArgumentException(kind + " shoots nothing");
        };
    }

    /** The damage D of the set's sword at the stage. */
    static int sword(SetId set, int stage) {
        return WeaponTier.of(set).swordDamage() + StageValues.weaponDamage(set, stage);
    }

    /**
     * The damage of a full shot, from the damage D of the set's sword at the same stage: an arrow 1.45 D rounded, a half up,
     * a bolt 2 D. In whole numbers (1.45 = 29/20), so no float decides which way a half goes.
     */
    public static int damage(SetId set, WeaponKind kind, int stage) {
        int sword = sword(set, stage);
        return switch (kind) {
            case BOW -> (29 * sword + 10) / 20;
            case CROSSBOW -> 2 * sword;
            case SWORD, BATTLEAXE, MULTITOOL -> throw new IllegalArgumentException(kind + " shoots nothing");
        };
    }
}
