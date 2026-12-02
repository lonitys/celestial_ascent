package com.celestialascent.boss.difficulty;

import com.celestialascent.boss.CelestialBoss;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The gear score (B1 spec §2), taken per participant: offense, the best melee damage per second on the hotbar against
 * this boss, and defense, the effective health against the boss's typical hit. The mod's weakness and resistance
 * multipliers, Celestial Oil and Starward are left out (they act in damage events, not in attributes or enchantment
 * effects; a player who brings the right element or tier never makes a boss tougher); ranged and magic damage are not in
 * attributes (the safety net covers them).
 * <p>
 * Equipment is read from the items ({@link #withEquipment}), not from the attribute alone: a mock player never ticks, so
 * its items' modifiers are never applied, and the offense needs each hotbar item as if it were in the main hand.
 */
public final class GearScore {
    private GearScore() {}

    /** Vanilla's attribute value (AttributeInstance.calculateValue): add, then multiply the base, then the total; sanitized. */
    public static double attributeValue(Holder<Attribute> attr, double base, Collection<AttributeModifier> mods) {
        double added = base;
        for (AttributeModifier m : mods) if (m.operation() == AttributeModifier.Operation.ADD_VALUE) added += m.amount();
        double total = added;
        for (AttributeModifier m : mods) if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) total += added * m.amount();
        for (AttributeModifier m : mods) if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) total *= 1 + m.amount();
        return attr.value().sanitizeValue(total);
    }

    /** Vanilla's armor formula (CombatRules.getDamageAfterAbsorb) for a hit without a weapon: the damage left. */
    public static double afterArmor(double damage, double armor, double toughness) {
        double f = 2 + toughness / 4;
        double effective = Mth.clamp(armor - damage / f, armor * 0.2, 20);
        return damage * (1 - effective / 25);
    }

    /**
     * Effective health against one hit: {@code maxHealth * hit / taken}, where {@code taken} is the hit after armor and
     * toughness, then after enchantment protection (vanilla's: capped at 20 points, 4 % each).
     */
    public static double effectiveHealth(double maxHealth, double armor, double toughness, double protection, double hit) {
        double magic = 1 - Mth.clamp(protection, 0, 20) / 25;
        if (hit <= 0) return maxHealth / ((1 - Math.min(armor, 20) / 25) * magic); // the zero-hit limit of the formula below
        double taken = afterArmor(hit, armor, toughness) * magic;
        return maxHealth * hit / taken;
    }

    // ---- players -------------------------------------------------------------------------------

    /**
     * An attribute of {@code e} with its current equipment, one slot ({@code replaced}, may be null) holding {@code with}
     * instead: the attribute's base and its own modifiers (effects, other mods) minus those its equipped items provide
     * (by id), plus the items' modifiers for their slots (ItemStack.forEachModifier: the item's attribute modifiers
     * component or defaults for the slot group, NeoForge's ItemAttributeModifierEvent, enchantment attributes). Equal to
     * the attribute's value for a player whose equipment is applied, as LivingEntity.collectEquipmentChanges applies it.
     */
    public static double withEquipment(LivingEntity e, Holder<Attribute> attr, @Nullable EquipmentSlot replaced, ItemStack with) {
        AttributeInstance inst = e.getAttribute(attr);
        if (inst == null) return attr.value().getDefaultValue();
        Map<ResourceLocation, AttributeModifier> mods = new LinkedHashMap<>();
        for (AttributeModifier m : inst.getModifiers()) mods.put(m.id(), m);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            e.getItemBySlot(slot).forEachModifier(slot, (a, m) -> {
                if (a.value() == attr.value()) mods.remove(m.id());
            });
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack s = slot == replaced ? with : e.getItemBySlot(slot);
            s.forEachModifier(slot, (a, m) -> {
                if (a.value() == attr.value()) mods.put(m.id(), m);
            });
        }
        return attributeValue(attr, inst.getBaseValue(), mods.values());
    }

    /**
     * Melee damage per second with {@code weapon} in the main hand against {@code boss}, as Player.attack computes a fully
     * charged hit: the attack damage the player would have (its base 1 plus the weapon's modifiers, effects such as
     * Strength included), plus the weapon's enchantment damage against this boss (ServerPlayer.getEnchantedDamage, i.e.
     * EnchantmentHelper.modifyDamage with a player attack: Sharpness, Smite, Celestial Bane), times the attack speed with
     * it. Critical hits and an item's own bonus (the mace's fall damage) are left out.
     */
    public static double offenseWith(Player p, CelestialBoss boss, ItemStack weapon) {
        double damage = withEquipment(p, Attributes.ATTACK_DAMAGE, EquipmentSlot.MAINHAND, weapon);
        double speed = withEquipment(p, Attributes.ATTACK_SPEED, EquipmentSlot.MAINHAND, weapon);
        if (boss.level() instanceof ServerLevel sl) {
            damage = EnchantmentHelper.modifyDamage(sl, weapon, boss, p.damageSources().playerAttack(p), (float) damage);
        }
        return damage * speed;
    }

    /** Offense: the best {@link #offenseWith} over the hotbar's slots, whichever is selected (an empty slot is the fist). */
    public static double offense(Player p, CelestialBoss boss) {
        double best = 0;
        for (int i = 0; i < Inventory.getSelectionSize(); i++) best = Math.max(best, offenseWith(p, boss, p.getInventory().getItem(i)));
        return best;
    }

    /** Max health with the current equipment, Health Boost included. */
    public static double maxHealth(LivingEntity e) {
        return withEquipment(e, Attributes.MAX_HEALTH, null, ItemStack.EMPTY);
    }

    /** Armor points with the current equipment, floored as vanilla's LivingEntity.getArmorValue (the value its damage uses). */
    public static double armor(LivingEntity e) {
        return Mth.floor(withEquipment(e, Attributes.ARMOR, null, ItemStack.EMPTY));
    }

    /** Armor toughness with the current equipment; not floored (vanilla passes the attribute value as it is). */
    public static double toughness(LivingEntity e) {
        return withEquipment(e, Attributes.ARMOR_TOUGHNESS, null, ItemStack.EMPTY);
    }

    /**
     * Enchantment protection points against a melee hit of this boss (EnchantmentHelper.getDamageProtection with the
     * boss's mobAttack source, read from the worn items; uncapped here, the cap of 20 is in {@link #effectiveHealth}; 0
     * off the server). Protection counts; Projectile, Fire and Blast Protection earn nothing, also against the Colossus's
     * bullets (a mobProjectile source), an accepted simplification.
     */
    public static double protection(LivingEntity e, CelestialBoss boss) {
        return boss.level() instanceof ServerLevel sl ? EnchantmentHelper.getDamageProtection(sl, e, boss.damageSources().mobAttack(boss)) : 0;
    }

    /** Defense: the effective health against a hit of {@code hit} damage of this boss. */
    public static double defense(Player p, CelestialBoss boss, double hit) {
        return effectiveHealth(maxHealth(p), armor(p), toughness(p), protection(p, boss), hit);
    }
}
