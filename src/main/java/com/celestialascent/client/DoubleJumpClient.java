package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.evolution.build.Build;
import com.celestialascent.evolution.perk.BootsPerks;
import com.celestialascent.evolution.perk.DoubleJump;
import com.celestialascent.evolution.perk.PerkId;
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
 * (BootsPerks.mayJumpInAir). The server alone decides each jump and keeps its 3 s (DOUBLE_JUMP_COOLDOWN on the server's
 * clock); this key only bounds the packets, one every SEND_GAP client ticks, so a press the server refuses (pressed a
 * tick before its cooldown ends) costs one small packet and the next press goes out. The client does not predict the
 * jump, so it comes a round trip after the key.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class DoubleJumpClient {
    private DoubleJumpClient() {}

    /** Client ticks between two payloads at the least: a rate limit, not the perk's cooldown (the server keeps that). */
    public static final int SEND_GAP = 5;

    private static boolean jumpWasDown;
    /** Client ticks since the last payload went out, counted up to SEND_GAP (the first press goes out). */
    private static int sinceSend = SEND_GAP;

    /** Before the player's own tick: a press that makes this tick's jump from the ground finds the player still on it, so it never counts. */
    @SubscribeEvent
    public static void tick(ClientTickEvent.Pre e) {
        if (sinceSend < SEND_GAP) sinceSend++;
        Minecraft mc = Minecraft.getInstance();
        boolean down = mc.options.keyJump.isDown();
        boolean pressed = down && !jumpWasDown;
        jumpWasDown = down;
        LocalPlayer p = mc.player;
        if (!pressed || p == null || mc.level == null || mc.screen != null) return;
        if (!BootsPerks.mayJumpInAir(p) || !Build.of(p).has(PerkId.DOUBLE_JUMP)) return;
        if (sinceSend < SEND_GAP) return;
        sinceSend = 0;
        PacketDistributor.sendToServer(DoubleJump.INSTANCE);
    }
}
