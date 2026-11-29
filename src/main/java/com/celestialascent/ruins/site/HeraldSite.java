package com.celestialascent.ruins.site;

/**
 * The Herald sanctum (R-2c): a sky island in the Fallen Stars.
 *
 * <p>R-2: fill in {@link #vault}, {@link #lore}, {@link #arenas} and {@link #tour} here (see FrostSite); never edit
 * {@link RuinSites#ALL}, which names this ruin already.
 */
public final class HeraldSite implements RuinSite {
    public static final HeraldSite SITE = new HeraldSite();

    private HeraldSite() {}

    @Override
    public String key() {
        return "herald";
    }

    @Override
    public String structure() {
        return "herald_sanctum";
    }
}
