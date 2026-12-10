package com.celestialascent.client;

import com.celestialascent.boss.EchoCapable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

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

    /**
     * {@code base}, the colour the renderer would draw {@code e} with (an invisible entity's lowered alpha among it),
     * multiplied by {@link #colour}: tinted for an echo, unchanged otherwise.
     */
    public static int colour(Entity e, int base) {
        return FastColor.ARGB32.multiply(base, colour(e));
    }

    /**
     * The render type: translucent for a visible echo; {@code normal} otherwise, so an invisible echo is drawn (or left
     * out) as the renderer draws any invisible entity.
     */
    public static @Nullable RenderType type(Entity e, ResourceLocation texture, @Nullable RenderType normal) {
        return echo(e) && !e.isInvisible() ? RenderType.entityTranslucent(texture) : normal;
    }
}
