package com.celestialascent.ruins.site;

/**
 * The Abyss citadel (R-2b): a hall it carves itself at fixed_y (RUIN-GUIDE, "The Abyss").
 *
 * <p>R-2: fill in {@link #vault}, {@link #lore}, {@link #arenas} and {@link #tour} here (see FrostSite); never edit
 * {@link RuinSites#ALL}, which names this ruin already.
 */
public final class CitadelSite implements RuinSite {
    public static final CitadelSite SITE = new CitadelSite();

    private CitadelSite() {}

    @Override
    public String key() {
        return "citadel";
    }

    @Override
    public String structure() {
        return "abyss_citadel";
    }
}
