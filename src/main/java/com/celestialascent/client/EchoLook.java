package com.celestialascent.client;

import com.celestialascent.boss.EchoCapable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * The echoes' look (B3a decision E10), one hook for every renderer that draws an echo: translucent, tinted in its realm's
 * colour. The GeckoLib minions take it through their renderer's colour and render type (MinionRenderer), the vanilla-drawn
 * Void Wraith through its model (VoidWraithRenderer).
 */
public final class EchoLook {
    private EchoLook() {}

    /** An echo's opacity. */
    public static final int ALPHA = 0x99;

    public static boolean echo(Entity e) {
        return e instanceof EchoCapable c && c.isEcho();
    }

    /** ARGB to draw {@code e} with: its tint at {@link #ALPHA} for an echo, opaque white (no change) otherwise. */
    public static int colour(Entity e) {
        return e instanceof EchoCapable c && c.isEcho() ? (ALPHA << 24) | (c.echoTint() & 0xFFFFFF) : 0xFFFFFFFF;
    }

    /** The render type: translucent for an echo, {@code normal} otherwise. */
    public static RenderType type(Entity e, ResourceLocation texture, RenderType normal) {
        return echo(e) ? RenderType.entityTranslucent(texture) : normal;
    }
}
