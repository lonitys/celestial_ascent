package com.celestialascent.client.fx;

/**
 * How much of an effect is drawn on top of its {@link FxQuality}. {@link FxRenderer} decides it once per client tick per
 * effect; every form keeps the effect's silhouette, so nothing ever vanishes.
 */
public enum FxForm {
    /** Everything the quality draws: the sheet with its layers, spray, crystals, sparkles, bolt branches. */
    FULL,
    /** No spray and no crystals (low quality, or past {@link FxRenderer#LOD_DISTANCE} blocks); an ice wall's slab stands its full height. */
    PLAIN,
    /**
     * The least that still shows it, when even the low forms do not fit the frame's budget: a sheet's body and depth only
     * (no deep layer, foam, frost or crust, no spray, crystals or sparkles), a bolt's main channel without branches.
     */
    SILHOUETTE
}
