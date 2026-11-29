package com.celestialascent.client.fx;

/**
 * A volume's local fog as plain numbers (the backend hands them to the game's fog), so the rules are tested on the server:
 * how near it closes in and where it starts, and when it stays out of the way.
 */
public final class FxFog {
    private FxFog() {}

    /** Where a volume's fog starts at full strength (blocks): the nearest few blocks stay clear, the arena readable. */
    public static final float START = 7;

    /**
     * The fog's start and end (blocks) at strength {@code k} (0 none, 1 the most) over the game's own {@code near} and
     * {@code far}: the end closes in toward {@link FxBackend#FOG_NEAREST} (never nearer, never farther than the game's
     * own fog already is; as the eye sees it, strength 0.7 is already a near whiteout), the start toward {@link #START}
     * (never past the end, never farther than the game's own start). Into {@code out}: start, end.
     */
    public static void distances(float near, float far, float k, float[] out) {
        k = Math.max(0, Math.min(1, k));
        float nearest = Math.min(far, FxBackend.FOG_NEAREST);
        float open = (1 - k) * (1 - k) * (1 - k);
        float end = nearest + (far - nearest) * open;
        float start = near + (Math.min(near, START) - near) * k;
        out[0] = Math.min(start, end - 1);
        out[1] = end;
    }

    /**
     * Whether a volume's fog and the sky flash apply this frame: not while the camera is in a fluid or powder snow (the
     * game's own fog of water, lava or snow is the one to see), and not while its entity is blinded or in darkness (their
     * fog must win: a flash must never light a blind player's view).
     */
    public static boolean applies(boolean inFluidOrSnow, boolean blindOrDark) {
        return !inFluidOrSnow && !blindOrDark;
    }
}
