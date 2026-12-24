package com.celestialascent.client.fx;

/**
 * The sky flash's rules as plain bookkeeping (tested on the server): when a strike may ask for vanilla's own lightning
 * sky flash, and whether our own flashes show at all.
 *
 * <p>Vanilla's flash ({@code ClientLevel#setSkyFlashTime}) does more than brighten the sky: while it runs the lightmap
 * takes full sky light, so at night the whole world lights up. A Storm Titan's stage 3 strikes about twice a second, which
 * would be a full-screen flicker; so only a strong strike near the camera asks for it ({@link #SKY_MIN}), at most once
 * per {@link #SKY_GAP} ticks. Our own flash (the fog colour brightening for two ticks) follows every near strike, but
 * only with {@code fx.flashes} on and vanilla's "Hide Lightning Flashes" off ({@link #allowed}).
 */
public final class FxFlash {
    /** Vanilla's sky flash only for a strike at least this strong (its brightness, faded by distance; 0 to 1). */
    public static final double SKY_MIN = 0.5;
    /** At most one vanilla sky flash per this many ticks (client clock). */
    public static final double SKY_GAP = 36;

    private double lastSky = -1e9;

    /** A strike of {@code power} at clock tick {@code now}: whether it asks for vanilla's sky flash (then counted). */
    public boolean sky(double now, double power) {
        if (power < SKY_MIN || now - lastSky < SKY_GAP && now >= lastSky) return false;
        lastSky = now;
        return true;
    }

    /** Forgets the last sky flash (leaving a level). */
    public void reset() {
        lastSky = -1e9;
    }

    /** Whether our own flashes show: {@code fx.flashes} on and vanilla's "Hide Lightning Flashes" off. */
    public static boolean allowed(boolean setting, boolean hideLightningFlash) {
        return setting && !hideLightningFlash;
    }
}
