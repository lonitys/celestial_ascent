package com.celestialascent.ruins.site;

/**
 * The Seraph sanctum (R-2c): a sky island in the Fallen Stars.
 *
 * <p>R-2: fill in {@link #vault}, {@link #lore}, {@link #arenas} and {@link #tour} here (see FrostSite); never edit
 * {@link RuinSites#ALL}, which names this ruin already.
 */
public final class SeraphSite implements RuinSite {
    public static final SeraphSite SITE = new SeraphSite();

    private SeraphSite() {}

    @Override
    public String key() {
        return "seraph";
    }

    @Override
    public String structure() {
        return "seraph_sanctum";
    }
}
