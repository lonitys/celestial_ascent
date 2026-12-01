package com.celestialascent.ruins.site;

import com.celestialascent.ruins.RuinArena;
import com.celestialascent.ruins.RuinLoot;

import java.util.List;

/**
 * One boss ruin's own registrations, in its own file (Ruins 2.0): its vault loot, its lore tablets' inscriptions, its
 * arenas and its showcase tour. The shared lists are made from {@link RuinSites#ALL}, which names every planned ruin once,
 * so a lane that builds a ruin edits its own file only (no merge conflicts in shared lists):
 * <ul>
 *   <li>{@link RuinLoot#ALL} (datagen writes {@code chests/ruins/<key>_vault});</li>
 *   <li>{@code guide.LoreEntries} (the codex's lore chapter; texts in EN and DE, LangGen writes the lang files);</li>
 *   <li>{@code client.RuinTour} (the showcase's ruin tour, steps named {@code ruin_<key>_...});</li>
 *   <li>the audit of {@code /celestialascent ruins find} and the showcase ({@link #arenas}).</li>
 * </ul>
 * The GameTests of a ruin go in its own test class ({@code test.<Name>RuinTests}), with its own batch names and spots.
 */
public interface RuinSite {
    /** The short key: pools under {@code ruins/<key>/}, the vault table {@code chests/ruins/<key>_vault}, the tour's shots. */
    String key();

    /** The structure id ({@code frost_shrine}), also the id of its group of inscriptions. */
    String structure();

    /** Other structures of this ruin (a compact fallback in its set: {@code storm_shrine_compact}), with its site's data. */
    default List<String> fallbacks() {
        return List.of();
    }

    /** Its vault chests' loot, or null while it has none (datagen writes no table then). */
    default RuinLoot.Vault vault() {
        return null;
    }

    /**
     * Registers its inscriptions: {@code LoreEntries.ruin(...)} once (heading and hint), then a {@code LoreEntries.entry(...)}
     * per tablet, EN and DE. Called once, when the codex's lore is first used.
     */
    default void lore() {}

    /** Its arenas (the core's first), for the audit and the showcase; the tests take them too. */
    default List<RuinArena> arenas() {
        return List.of();
    }

    /** Its showcase tour, or null while it has none. */
    default Tour tour() {
        return null;
    }

    /**
     * A showcase tour: the dimension, far-out origins in the dev world (seed 1448277976, land nobody generated yet; each
     * search takes the nearest ruin, found with {@code /celestialascent ruins find}), the pieces the camera visits, and the
     * boss check on the last site (or null).
     */
    record Tour(String dimension, int[][] origins, TourPieces pieces, BossCheck boss, List<BossCheck> moreBosses) {
        public Tour(String dimension, int[][] origins, TourPieces pieces, BossCheck boss) {
            this(dimension, origins, pieces, boss, List.of());
        }

        /** Every boss check of the tour: the main arena's first, then those of the other arenas (the ruined capital's throne hall). */
        public List<BossCheck> bosses() {
            List<BossCheck> out = new java.util.ArrayList<>();
            if (boss != null) out.add(boss);
            out.addAll(moreBosses);
            return out;
        }
    }

    /**
     * The pieces the tour photographs, as regular expressions on their template names: an outer building, the vault hall
     * (from above and from the ground), the vault's entry chamber (its tablet is read for the codex shot) and its other
     * rooms, the approach's end (the arrival gate) and its paths, and the vault's stair shaft. A null name skips its shot.
     */
    record TourPieces(String outer, String hall, String vaultEntry, String vaultRooms, String approachEnd, String approachPaths, String shaft) {}

    /**
     * The boss on the real ruin: its entity id, summoned at the altar of the site's arena number {@code arena} (0: the main
     * arena; intro done, home at the altar; 7 blocks before an altar that faces somewhere, such as the Empty Throne, else 7
     * south of it), then brought to {@code stage2Health} of its health (its stage change), then made to use
     * {@code attack}; after its death the arena must be as before.
     */
    record BossCheck(String entity, float stage2Health, String attack, int arena) {
        /** The boss check on the main arena (the site's first). */
        public BossCheck(String entity, float stage2Health, String attack) {
            this(entity, stage2Health, attack, 0);
        }
    }
}
