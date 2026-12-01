package com.celestialascent.ruins.site;

import java.util.List;
import java.util.Optional;

/**
 * Every boss ruin, one line each (Ruins 2.0). The lines for the R-2 ruins are here already: a lane fills in its ruin's own
 * file ({@code ruins/site/<Name>Site.java}) and never edits this list, so the lanes never collide here.
 */
public final class RuinSites {
    private RuinSites() {}

    public static final List<RuinSite> ALL = List.of(
            FrostSite.SITE,       // R-1: the pilot
            TideSite.SITE,        // R-2a
            StormSite.SITE,       // R-2a
            MagmaSite.SITE,       // R-2a
            CapitalSite.SITE,     // R-2b: the ruined capital, two arenas (Sentinel on the core, Colossus in the throne hall)
            CitadelSite.SITE,     // R-2b: the Abyss citadel
            StarGateSite.SITE,    // R-2c
            StarGateSite.COMPACT, // R-2c fix round: the compact gate, in the star gate's set
            StarGateSite.MEDIUM,  // R-2c second fix round: the medium gate, in the star gate's set
            SeraphSite.SITE,      // R-2c
            LeviathanSite.SITE,   // R-2c
            HeraldSite.SITE);     // R-2c

    /** The site of a structure id ({@code frost_shrine}, or a fallback of one: {@code storm_shrine_compact}), if it is a boss ruin. */
    public static Optional<RuinSite> byStructure(String structure) {
        return ALL.stream().filter(s -> s.structure().equals(structure) || s.fallbacks().contains(structure)).findFirst();
    }
}
