package com.celestialascent.boss.difficulty;

import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.util.Collection;

/**
 * The gear score (B1 spec §2), taken per participant: offense, the best melee damage per second on the hotbar against
 * this boss, and defense, the effective health against the boss's typical hit. The mod's weakness and resistance
 * multipliers are left out (a player who brings the right element or tier never makes a boss tougher); ranged and magic
 * damage are not in attributes (the safety net covers them). The world-facing part comes with Task 4.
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
}
