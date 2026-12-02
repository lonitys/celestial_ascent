package com.celestialascent.boss.difficulty;

import java.util.List;

/**
 * The gear Celestial Ascent gives up to each boss (B1 spec §2), the reference the gear scaling compares players with.
 * <p>
 * <b>The base</b> is the weapons and the armor set of the tier before the boss's region, at evolution stage I: netherite
 * for the Titans, the Titan tier for the Empire (its weapons infused with Frost: neither Empire boss is weak to it or
 * resists it), Imperial for the Stars, Stellar for the Void Sovereign. Sharpness IV in the Titan region, V from the
 * Empire on; Protection IV throughout (the highest a survival player gets). An upgraded item keeps its enchantments.
 * <p>
 * <b>The upgrades:</b> each earlier boss of the same region hands out its region's tier, and the reference holds what
 * their drops make, in this order: the sword first, then the armor pieces by defense (chestplate, leggings, helmet,
 * boots), skipping a piece the drops can't make yet (the Imperial chestplate needs the Colossus's core). Counted are one
 * kill of each earlier boss at its minimum drops, without Looting, trades or chests, less the region's station, which
 * is built from the first drops: the Titan Forge (2 shards), the Imperial Forge (2 plating, 3 ender gears), the Sky
 * Altar (3 stardust). A Titan item takes the cores in ladder order (the first item Frost's).
 * <ul>
 *   <li>Tide: Frost's 3 shards, 1 after the forge: no Titan item (each takes 1 core and 4 shards).</li>
 *   <li>Storm: 6 shards, 4 after the forge: a Frost Titan sword. Magma: 9, 7 after the forge: still only the sword.</li>
 *   <li>Colossus: the Sentinel's 2 plating and 1 gear don't build the Imperial Forge: no Imperial item.</li>
 *   <li>Leviathan: the Seraph's 8 stardust, 5 after the altar; Herald: 16, 13 after it: no Stellar item (1 star core and
 *       16 stardust each, the chestplate 24).</li>
 * </ul>
 * <p>
 * Each row names its items and enchantments, and its numbers are what GearScore reads from them on a player, so
 * BossReferenceTests computes the same numbers from the real items and fails when the table drifts. They include what
 * the gear itself gives: armor floored and capped at 30, toughness capped at 20 (the attributes' ranges: the Stellar
 * set's 4 x 6 counts as 20), and a full armor set's bonuses (ArmorSets), which no reference set has for the score yet
 * (Titan: none; Imperial: reach; Stellar: none); a row wearing the Void set would have 24 health. Pure data with no
 * registry access: the 1.1.0 bench copy (plan Task 22) compiles it unchanged.
 */
public final class BossReference {
    private BossReference() {}

    /** The ten bosses in ladder order (the config's per-boss sections follow it). B3's final boss adds its own row. */
    public static final List<String> BOSSES = List.of("frost_titan", "tide_titan", "storm_titan", "magma_titan",
            "sentinel_construct", "ender_colossus", "astral_seraph", "nebula_leviathan", "sun_herald", "void_sovereign");

    /** A player's max health without bonuses. */
    public static final double BASE_HEALTH = 20;

    /** One item of a row: its id, and the titan element it is infused with ("frost"; titan items only), or null. */
    public record Gear(String id, String element) {}

    /**
     * @param boss             the boss's id path
     * @param weapons          the reference hotbar from slot 0 (the best melee DPS of them counts)
     * @param sharpness        Sharpness level of every weapon
     * @param armor            the four worn armor pieces
     * @param protection       Protection level of every armor piece
     * @param offense          the best melee damage per second of the weapons, enchantments and set bonuses included
     *                         (GearScore.offense)
     * @param armorPoints      the armor attribute (GearScore.armor)
     * @param toughness        the armor toughness, at most 20 (GearScore.toughness)
     * @param protectionPoints the enchantment protection points (4 per Protection IV piece)
     * @param maxHealth        max health in this gear: {@link #BASE_HEALTH} plus a full set's health bonus
     * @param typicalHit       the median of the boss's single hits at damage x1 (the attack survey, plan Task 21)
     * @param targetTicks      its Standard fight length at reference gear, in ticks it can be hurt (the fight bench)
     */
    public record Row(String boss, List<Gear> weapons, int sharpness, List<Gear> armor, int protection, double offense,
                      double armorPoints, double toughness, double protectionPoints, double maxHealth, double typicalHit,
                      int targetTicks) {}

    private static final String NETHERITE = "netherite", TITAN = "titan", IMPERIAL = "imperial", STELLAR = "stellar";

    private static String id(String tier, String item) {
        return (tier.equals(NETHERITE) ? "minecraft:netherite_" : "celestialascent:" + tier + "_") + item;
    }

    private static Gear sword(String tier, String element) {
        return new Gear(id(tier, "sword"), element);
    }

    /** The tier's battleaxe (netherite: the axe). */
    private static Gear battleaxe(String tier, String element) {
        return new Gear(id(tier, tier.equals(NETHERITE) ? "axe" : "battleaxe"), element);
    }

    private static List<Gear> weapons(String tier, String element) {
        return List.of(sword(tier, element), battleaxe(tier, element));
    }

    private static List<Gear> armor(String tier) {
        return List.of(new Gear(id(tier, "helmet"), null), new Gear(id(tier, "chestplate"), null),
                new Gear(id(tier, "leggings"), null), new Gear(id(tier, "boots"), null));
    }

    /** A row with Protection IV on its four pieces. */
    private static Row ref(String boss, List<Gear> weapons, int sharpness, List<Gear> armor, double offense, double armorPoints,
                           double toughness, double maxHealth, double typicalHit, int targetTicks) {
        return new Row(boss, weapons, sharpness, armor, 4, offense, armorPoints, toughness, 16, maxHealth, typicalHit, targetTicks);
    }

    /**
     * Offense is the sword's: netherite (8 + 2.5) x 1.6, Titan with Sharpness IV (9 + 2.5) x 1.6, with Sharpness V Titan
     * (9 + 3) x 1.6, Imperial (10 + 3) x 1.6, Stellar (11 + 3) x 1.6. Armor and toughness: netherite 3 + 8 + 6 + 3 and
     * 4 x 3, Titan 4 + 9 + 7 + 4 and 4 x 4, Imperial 4 + 10 + 8 + 4 and 4 x 5, Stellar 5 + 10 + 8 + 5 and 4 x 6 capped
     * at 20. Typical hits and target lengths: estimates until plan Task 21 measures them (BALANCE.md has the numbers).
     */
    public static final List<Row> ROWS = List.of(
            ref("frost_titan", weapons(NETHERITE, null), 4, armor(NETHERITE), 16.8, 20, 12, BASE_HEALTH, 9.0, 860),
            ref("tide_titan", weapons(NETHERITE, null), 4, armor(NETHERITE), 16.8, 20, 12, BASE_HEALTH, 9.0, 980),
            ref("storm_titan", List.of(sword(TITAN, "frost"), battleaxe(NETHERITE, null)), 4, armor(NETHERITE),
                    18.4, 20, 12, BASE_HEALTH, 12.0, 940),
            ref("magma_titan", List.of(sword(TITAN, "frost"), battleaxe(NETHERITE, null)), 4, armor(NETHERITE),
                    18.4, 20, 12, BASE_HEALTH, 13.0, 1800),
            ref("sentinel_construct", weapons(TITAN, "frost"), 5, armor(TITAN), 19.2, 24, 16, BASE_HEALTH, 10.0, 640),
            ref("ender_colossus", weapons(TITAN, "frost"), 5, armor(TITAN), 19.2, 24, 16, BASE_HEALTH, 12.0, 3080),
            ref("astral_seraph", weapons(IMPERIAL, null), 5, armor(IMPERIAL), 20.8, 26, 20, BASE_HEALTH, 12.0, 1700),
            ref("nebula_leviathan", weapons(IMPERIAL, null), 5, armor(IMPERIAL), 20.8, 26, 20, BASE_HEALTH, 14.0, 2420),
            ref("sun_herald", weapons(IMPERIAL, null), 5, armor(IMPERIAL), 20.8, 26, 20, BASE_HEALTH, 14.5, 3740),
            ref("void_sovereign", weapons(STELLAR, null), 5, armor(STELLAR), 22.4, 28, 20, BASE_HEALTH, 12.0, 8940));

    /** The row of a boss by its id path, or null: a boss without a row gets no gear scaling and no safety net. */
    public static Row row(String boss) {
        for (Row r : ROWS) if (r.boss().equals(boss)) return r;
        return null;
    }
}
