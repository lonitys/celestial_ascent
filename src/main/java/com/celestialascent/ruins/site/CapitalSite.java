package com.celestialascent.ruins.site;

/**
 * The ruined capital (R-2b): the outer End. Two arenas: the Sentinel Construct on the core, the Ender
 * Colossus in the throne hall (a {@code RuinArena} with its piece and the Empty Throne as its altar).
 *
 * <p>R-2: fill in {@link #vault}, {@link #lore}, {@link #arenas} and {@link #tour} here (see FrostSite); never edit
 * {@link RuinSites#ALL}, which names this ruin already.
 */
public final class CapitalSite implements RuinSite {
    public static final CapitalSite SITE = new CapitalSite();

    private CapitalSite() {}

    @Override
    public String key() {
        return "capital";
    }

    @Override
    public String structure() {
        return "ruined_capital";
    }
}
