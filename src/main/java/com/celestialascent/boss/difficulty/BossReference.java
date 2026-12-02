package com.celestialascent.boss.difficulty;

import java.util.List;

/**
 * The gear Celestial Ascent gives up to each boss (B1 spec §2), the reference the gear scaling compares players with:
 * the weapons and the armor set of the tier before the boss's region, at evolution stage I. Titans: netherite,
 * Sharpness IV, Protection IV. From the Empire on: Sharpness V, Protection IV (the highest a survival player gets).
 * Empire: the Titan tier, its weapons infused with Frost (neither Empire boss is weak to it or resists it); Stars:
 * Imperial; Void Sovereign: Stellar.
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

    /**
     * @param boss             the boss's id path
     * @param weapons          item ids on the reference hotbar (the best melee DPS of them counts)
     * @param element          the titan element its weapons are infused with ("frost"), or null
     * @param sharpness        Sharpness level of every weapon
     * @param armor            the four armor item ids
     * @param protection       Protection level of every armor piece
     * @param offense          the best melee damage per second of the weapons, enchantments and set bonuses included
     *                         (GearScore.offense)
     * @param armorPoints      the set's armor attribute (GearScore.armor)
     * @param toughness        the set's armor toughness, at most 20 (GearScore.toughness)
     * @param protectionPoints the set's enchantment protection points (4 per Protection IV piece)
     * @param maxHealth        max health in this gear: {@link #BASE_HEALTH} plus a full set's health bonus
     * @param typicalHit       the median of the boss's single hits at damage x1 (the attack survey, plan Task 21)
     * @param targetTicks      its Standard fight length at reference gear, in ticks it can be hurt (the fight bench)
     */
    public record Row(String boss, List<String> weapons, String element, int sharpness, List<String> armor, int protection,
                      double offense, double armorPoints, double toughness, double protectionPoints, double maxHealth,
                      double typicalHit, int targetTicks) {}

    private static final List<String> NETHERITE_WEAPONS = List.of("minecraft:netherite_sword", "minecraft:netherite_axe");
    private static final List<String> NETHERITE_ARMOR = List.of("minecraft:netherite_helmet", "minecraft:netherite_chestplate",
            "minecraft:netherite_leggings", "minecraft:netherite_boots");

    private static List<String> weapons(String set) {
        return List.of("celestialascent:" + set + "_sword", "celestialascent:" + set + "_battleaxe");
    }

    private static List<String> armor(String set) {
        return List.of("celestialascent:" + set + "_helmet", "celestialascent:" + set + "_chestplate",
                "celestialascent:" + set + "_leggings", "celestialascent:" + set + "_boots");
    }

    /** Netherite: the sword with Sharpness IV, (8 + 2.5) x 1.6; armor 3 + 8 + 6 + 3, toughness 4 x 3. */
    private static Row titan(String boss, double typicalHit, int targetTicks) {
        return new Row(boss, NETHERITE_WEAPONS, null, 4, NETHERITE_ARMOR, 4, 16.8, 20, 12, 16, BASE_HEALTH, typicalHit, targetTicks);
    }

    /** A celestial tier's sword and battleaxe with Sharpness V and its armor set with Protection IV. */
    private static Row tier(String boss, String set, String element, double offense, double armor, double toughness,
                            double maxHealth, double typicalHit, int targetTicks) {
        return new Row(boss, weapons(set), element, 5, armor(set), 4, offense, armor, toughness, 16, maxHealth, typicalHit, targetTicks);
    }

    /**
     * Titan tier: the sword (9 + 3) x 1.6, armor 4 + 9 + 7 + 4, toughness 4 x 4. Imperial: (10 + 3) x 1.6, armor
     * 4 + 10 + 8 + 4, toughness 4 x 5. Stellar: (11 + 3) x 1.6, armor 5 + 10 + 8 + 5, toughness 4 x 6 capped at 20.
     * Typical hits and target lengths: estimates until plan Task 21 measures them (BALANCE.md has the numbers).
     */
    public static final List<Row> ROWS = List.of(
            titan("frost_titan", 9.0, 860),
            titan("tide_titan", 9.0, 980),
            titan("storm_titan", 12.0, 940),
            titan("magma_titan", 13.0, 1800),
            tier("sentinel_construct", "titan", "frost", 19.2, 24, 16, BASE_HEALTH, 10.0, 640),
            tier("ender_colossus", "titan", "frost", 19.2, 24, 16, BASE_HEALTH, 12.0, 3080),
            tier("astral_seraph", "imperial", null, 20.8, 26, 20, BASE_HEALTH, 12.0, 1700),
            tier("nebula_leviathan", "imperial", null, 20.8, 26, 20, BASE_HEALTH, 14.0, 2420),
            tier("sun_herald", "imperial", null, 20.8, 26, 20, BASE_HEALTH, 14.5, 3740),
            tier("void_sovereign", "stellar", null, 22.4, 28, 20, BASE_HEALTH, 12.0, 8940));

    /** The row of a boss by its id path, or null: a boss without a row gets no gear scaling and no safety net. */
    public static Row row(String boss) {
        for (Row r : ROWS) if (r.boss().equals(boss)) return r;
        return null;
    }
}
