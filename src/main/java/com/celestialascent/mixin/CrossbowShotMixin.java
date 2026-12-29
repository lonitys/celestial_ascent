package com.celestialascent.mixin;

import com.celestialascent.weapons.ranged.Shot;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Whether an arrow came from a crossbow (AbstractArrow.shotFromCrossbow; vanilla asks it only for its advancements for kills
 * with one): a bolt of ours did too. One call; the answer and its test are Shot.fromCrossbow's.
 */
@Mixin(AbstractArrow.class)
public abstract class CrossbowShotMixin {
    @ModifyReturnValue(method = "shotFromCrossbow", at = @At("RETURN"))
    private boolean celestialascent$fromOurs(boolean vanilla) {
        return vanilla || Shot.fromCrossbow((AbstractArrow) (Object) this);
    }
}
