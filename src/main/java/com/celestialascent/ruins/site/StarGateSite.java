package com.celestialascent.ruins.site;

/**
 * The star gate (R-2c): the outer End, 8 chunks from any capital (its set's exclusion zone).
 *
 * <p>R-2: fill in {@link #vault}, {@link #lore}, {@link #arenas} and {@link #tour} here (see FrostSite); never edit
 * {@link RuinSites#ALL}, which names this ruin already.
 */
public final class StarGateSite implements RuinSite {
    public static final StarGateSite SITE = new StarGateSite();

    private StarGateSite() {}

    @Override
    public String key() {
        return "star_gate";
    }

    @Override
    public String structure() {
        return "star_gate";
    }
}
