package com.celestialascent.mixin;

import com.celestialascent.weapons.ranged.RangedValues;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * How long a crossbow loads (CrossbowItem.getChargeDuration, both sides): static in vanilla, and asked by the item, the hand's
 * animation and the pull model alike, so our crossbows answer here. One call; the numbers and their tests are
 * RangedValues.chargeDuration's.
 */
@Mixin(CrossbowItem.class)
public abstract class CrossbowChargeMixin {
    @ModifyReturnValue(method = "getChargeDuration", at = @At("RETURN"))
    private static int celestialascent$loadTicks(int vanilla, ItemStack stack, LivingEntity shooter) {
        return RangedValues.chargeDuration(vanilla, stack, shooter);
    }
}
