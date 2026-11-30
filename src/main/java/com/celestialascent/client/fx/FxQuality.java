package com.celestialascent.client.fx;

/**
 * How finely the client draws real effects ({@code fx.quality} in celestialascent-client.toml). Every level draws every
 * effect; higher levels add mesh resolution, bolt detail and branches, glints, and a larger per-frame vertex budget, and
 * from medium up the spray and ice crystals ({@link FxForm}). Vanilla's "Particles: Minimal" lowers it one step
 * ({@link FxClientConfig#effective}); effects beyond {@link FxBudget#LOD_DISTANCE} blocks use {@link #LOW}, and past
 * the frame's budget the farthest go low, then to a silhouette (decided once per client tick, {@link FxRenderer}).
 */
public enum FxQuality {
    // the budgets count estimates (upper bounds: a sheet's grid with the share of its extra layers it is measured to draw
    // at most, a volume's flakes a camera in it can see, its slices and the cells it visits). High's is set by the fx_perf
    // gate (the stage-3 full load within 2 ms at the 99th percentile, its GPU time too); every boss's stage-3 mix holds at
    // high (Fx2PaintTests.bossStageThreeMixesHoldAtHigh), a single effect or a light mix stays well under every budget
    LOW(2.0, 6, 10, 3, 2, 40_000, 0.25f),
    MEDIUM(1.3, 10, 14, 4, 3, 56_000, 0.5f),
    HIGH(0.85, 14, 20, 5, 4, 70_000, 1f),
    ULTRA(0.55, 20, 28, 6, 4, 200_000, 1.5f);

    /** Grid cell size of a sheet (blocks). */
    public final double cell;
    /** Rows along a wave's profile. */
    public final int rows;
    /** Segments around funnels, tubes and domes. */
    public final int around;
    /** Bolt subdivisions (2^depth segments on the main channel) and the most side branches drawn. */
    public final int boltDepth, branches;
    /** Vertices per frame for all effects together (their estimates: true upper bounds). */
    public final int budget;
    /** Share of the glints and spray drawn (ultra's share is all of them). */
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
