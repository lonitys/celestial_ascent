package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.perk.BootsPerks;
import com.celestialascent.evolution.perk.DoubleJump;
import com.celestialascent.evolution.perk.PerkId;
import com.celestialascent.evolution.perk.PerkValues;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Double Jump's key (a boots perk, decision E). The jump key, newly pressed while the local player is in the air, sends
 * the DoubleJump payload when its boots have the perk and nothing the client can see is in the way
 * (BootsPerks.mayJumpInAir). It sends at most once every DOUBLE_JUMP_COOLDOWN ticks. The server checks everything again
 * and makes the jump; the client does not predict it, so the jump comes a round trip after the key.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class DoubleJumpClient {
    private DoubleJumpClient() {}

    private static boolean jumpWasDown;
    /** The game time of the last payload sent, or -1. */
    private static long sentAt = -1;

    /** Before the player's own tick: a press that makes this tick's jump from the ground finds the player still on it, so it never counts. */
    @SubscribeEvent
    public static void tick(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        boolean down = mc.options.keyJump.isDown();
        boolean pressed = down && !jumpWasDown;
        jumpWasDown = down;
        LocalPlayer p = mc.player;
        if (!pressed || p == null || mc.level == null || mc.screen != null) return;
        if (!BootsPerks.mayJumpInAir(p) || !Build.of(p).has(PerkId.DOUBLE_JUMP)) return;
        long now = mc.level.getGameTime();
        if (sentAt >= 0 && now >= sentAt && now - sentAt < PerkValues.DOUBLE_JUMP_COOLDOWN) return;
        sentAt = now;
        PacketDistributor.sendToServer(DoubleJump.INSTANCE);
    }
}
