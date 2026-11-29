package com.celestialascent.ruins.site;

/**
 * The Leviathan sanctum (R-2c): a sky island in the Fallen Stars (keep the rim within 2 of the void).
 *
 * <p>R-2: fill in {@link #vault}, {@link #lore}, {@link #arenas} and {@link #tour} here (see FrostSite); never edit
 * {@link RuinSites#ALL}, which names this ruin already.
 */
public final class LeviathanSite implements RuinSite {
    public static final LeviathanSite SITE = new LeviathanSite();

    private LeviathanSite() {}

    @Override
    public String key() {
        return "leviathan";
    }

    @Override
    public String structure() {
        return "leviathan_sanctum";
    }
}
