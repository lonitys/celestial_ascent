package com.celestialascent.mixin;

import com.celestialascent.evolution.perk.BootsPerks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sure Footing on ice (a boots perk): the ground's friction LivingEntity.travel reads, on both sides (the client moves
 * its own player, the server its copy). One call; the rule and its tests are BootsPerks.friction's.
 */
@Mixin(LivingEntity.class)
public abstract class SureFootingFrictionMixin {
    @ModifyExpressionValue(method = "travel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getFriction(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)F"))
    private float celestialascent$sureFooting(float friction) {
        return BootsPerks.friction((LivingEntity) (Object) this, friction);
    }
}
