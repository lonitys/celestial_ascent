package com.celestialascent.mixin;

import com.celestialascent.evolution.perk.BootsPerks;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sure Footing in cobwebs (a boots perk): a cobweb does not hold a wearer (Player.makeStuckInBlock, both sides; berry
 * bushes and powder snow call it too and still hold). One call; the rule and its tests are BootsPerks.ignoresStuck's.
 */
@Mixin(Player.class)
public abstract class SureFootingWebMixin {
    @Inject(method = "makeStuckInBlock", at = @At("HEAD"), cancellable = true)
    private void celestialascent$sureFooting(BlockState state, Vec3 motionMultiplier, CallbackInfo ci) {
        if (BootsPerks.ignoresStuck((Player) (Object) this, state)) ci.cancel();
    }
}
