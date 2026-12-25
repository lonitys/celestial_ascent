package com.celestialascent.mixin.client;

import com.celestialascent.client.HuntersSight;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Hunter's Sight's glow (a helmet perk): an entity the local wearer's tracker names glows on this client alone
 * (client.HuntersSight). One call; the glow's rules and its tests are HuntersSight's.
 */
@Mixin(Minecraft.class)
public abstract class HuntersSightMixin {
    @ModifyReturnValue(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
    private boolean celestialascent$huntersSight(boolean glowing, Entity entity) {
        return glowing || HuntersSight.glows(entity);
    }
}
