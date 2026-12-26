package com.celestialascent.evolution.perk;

import com.celestialascent.CelestialAscent;
import com.celestialascent.core.CAReg;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Armor Broken ({@code celestialascent:armor_broken}, the battleaxe's Armorbreaker): {@link PerkValues#ARMORBREAKER} armour
 * off a stack, through the effect's own attribute modifier, which vanilla multiplies by the amplifier plus one (a stack is
 * an amplifier step), at most {@link PerkValues#ARMORBREAKER_MAX} stacks, {@link PerkValues#ARMORBREAKER_TICKS} from the
 * last hit. Never put on a boss (decision B.14): Armorbreaker counts a boss's stacks itself (BattleaxePerks). No listener.
 */
public final class ArmorBrokenEffect extends MobEffect {
    /** A dull steel grey (its particles). */
    public static final int COLOR = 0x8A8F99;
    /** The armour modifier's id (an effect's, as vanilla names them: no build modifier). */
    public static final ResourceLocation MODIFIER = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "effect.armor_broken");

    public static final DeferredHolder<MobEffect, MobEffect> ARMOR_BROKEN = CAReg.MOB_EFFECTS.register("armor_broken", ArmorBrokenEffect::new);

    private ArmorBrokenEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
        addAttributeModifier(Attributes.ARMOR, MODIFIER, -PerkValues.ARMORBREAKER, AttributeModifier.Operation.ADD_VALUE);
    }

    /** Loads the class, so the effect is queued before the registers fire. */
    public static void init() {}

    /**
     * One more stack on {@code target} (at most {@link PerkValues#ARMORBREAKER_MAX}), lasting the full time again from now;
     * the stacks it has after (none on a target that refused the effect). A higher amplifier replaces the effect; vanilla
     * then puts its modifier back at the new amount.
     */
    public static int shred(LivingEntity target, ServerPlayer attacker) {
        int stacks = Math.min(PerkValues.ARMORBREAKER_MAX, stacks(target) + 1);
        target.addEffect(new MobEffectInstance(ARMOR_BROKEN, PerkValues.ARMORBREAKER_TICKS, stacks - 1), attacker);
        return stacks(target);
    }

    /** The stacks on {@code target}: 0 without the effect. */
    public static int stacks(LivingEntity target) {
        MobEffectInstance e = target.getEffect(ARMOR_BROKEN);
        return e == null ? 0 : e.getAmplifier() + 1;
    }
}
