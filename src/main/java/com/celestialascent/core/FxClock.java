package com.celestialascent.core;

/**
 * A monotonic tick count for what a client animates on its own: the real effects ({@link FxStore}) and the warning
 * zones ({@code boss.WarningZone}) share {@link #CLIENT}, so a wave's foot and its zone's fill front can never drift apart.
 *
 * <p>The level's game time cannot be used for this: the server's time packet sets it again every 20 server ticks, so on a
 * server running below 20 ticks a second it jumps back a few ticks every second or so (the effects jumped back while the
 * zones, counting their own ticks, did not, and a bolt could flash twice). This clock only ever counts up: the client
 * advances it once per client tick while the game runs (not paused, not frozen by {@code /tick freeze}), exactly when the
 * level's entities tick, and an effect that arrives with {@code elapsed} ticks starts at {@code ticks() - elapsed}.
 */
public final class FxClock {
    /** The client's clock (client.fx.FxClockTicker advances it); never advanced or read on a dedicated server. */
    public static final FxClock CLIENT = new FxClock();

    private long ticks;

    /** Client ticks counted so far. */
    public long ticks() {
        return ticks;
    }

    /** Now, fractional: the ticks counted plus the partial tick of the frame being drawn. */
    public double now(float partialTick) {
        return ticks + partialTick;
    }

    /** One client tick in which the game ran. */
    public void advance() {
        ticks++;
    }
}
