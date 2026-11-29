package com.celestialascent.client.fx;

/**
 * How finely the client draws real effects ({@code fx.quality} in celestialascent-client.toml). Every level draws every
 * effect's silhouette; higher levels add mesh resolution, bolt detail and branches, sparkles, and a larger per-frame
 * vertex budget. Vanilla's "Particles: Minimal" lowers it one step ({@link FxClientConfig#effective}); effects beyond
 * {@link FxRenderer#LOD_DISTANCE} blocks, or past the frame's budget, use {@link #LOW}.
 */
public enum FxQuality {
    LOW(2.0, 6, 10, 3, 2, 15_000, 0.25f),
    MEDIUM(1.3, 10, 14, 4, 3, 30_000, 0.5f),
    HIGH(0.85, 14, 20, 5, 4, 60_000, 1f),
    ULTRA(0.55, 20, 28, 6, 4, 120_000, 1.5f);

    /** Grid cell size of a sheet (blocks). */
    public final double cell;
    /** Rows along a wave's profile. */
    public final int rows;
    /** Segments around funnels, tubes and domes. */
    public final int around;
    /** Bolt subdivisions (2^depth segments on the main channel) and the most side branches drawn. */
    public final int boltDepth, branches;
    /** Vertices per frame for all effects together. */
    public final int budget;
    /** Share of the sparkles drawn. */
    public final float sparkle;

    FxQuality(double cell, int rows, int around, int boltDepth, int branches, int budget, float sparkle) {
        this.cell = cell;
        this.rows = rows;
        this.around = around;
        this.boltDepth = boltDepth;
        this.branches = branches;
        this.budget = budget;
        this.sparkle = sparkle;
    }

    public FxQuality lower() {
        return this == LOW ? LOW : values()[ordinal() - 1];
    }

    /** 1 to 4 (a spec's forced quality) to a level; anything else null. */
    public static FxQuality forced(int level) {
        return level >= 1 && level <= 4 ? values()[level - 1] : null;
    }
}
