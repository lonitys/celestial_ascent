package com.celestialascent.evolution.build;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * An attribute modifier a perk or a power declares (the table's unconditional ones): applied by the build's dispatch under
 * the id {@code Build.modifierId(<owner key>_<name>)}, never baked into a stack.
 */
public record Attr(Holder<Attribute> attribute, String name, double amount, AttributeModifier.Operation operation) {
    /** An amount added to the attribute's value. */
    public static Attr add(Holder<Attribute> attribute, String name, double amount) {
        return new Attr(attribute, name, amount, AttributeModifier.Operation.ADD_VALUE);
    }

    /** A share of the attribute's total: +5 % is 0.05 (ADD_MULTIPLIED_TOTAL, as vanilla's Speed and sprint). */
    public static Attr times(Holder<Attribute> attribute, String name, double share) {
        return new Attr(attribute, name, share, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
