package com.celestialascent.boss.difficulty;

import com.celestialascent.titans.Element;

import java.util.List;

/**
 * The gear Celestial Ascent gives up to each boss (B1 spec §2), the reference the gear scaling compares players with:
 * what a typical player has. A higher reference never punishes; it only lets more gear pass before the scaling starts.
 * <p>
 * <b>The base</b> is the weapons and the armor set of the tier before the boss's region, at evolution stage I: netherite
 * for the Titans, the Titan tier for the Empire, Imperial for the Stars, Stellar for the Void Sovereign. Sharpness IV in
 * the Titan region, V from the Empire on; Protection IV throughout (the highest a survival player gets). An upgraded
 * item keeps its enchantments and replaces the item it was made from.
 * <p>
 * <b>The upgrades:</b> each earlier boss of the same region hands out its region's tier, and the reference holds what
 * their drops make, in this order: the sword first, unless upgrading it would lose the boss's tier weakness (a rational
 * player keeps the weak-tier sword); then the armor pieces by defense (chestplate, leggings, helmet, boots), skipping a
 * piece the drops can't make yet (the Imperial chestplate needs the Colossus's core). Counted are the average base drops
 * (no Looting) of one kill of each earlier boss, after the region's crafting station, which is built from the first
 * drops: the Titan Forge (2 shards), the Imperial Forge (2 plating, 3 ender gears), the Sky Altar (3 stardust). Trades
 * and chests don't count. BossReferenceTests pins these drops and stations: if one changes, re-derive the rows.
 * <ul>
 *   <li>Titan item: 1 core and 4 shards; each Titan drops 1 core and 3-5 shards (4). Tide: 4 - 2 = 2, none. Storm:
 *       8 - 2 = 6, a sword. Magma: 12 - 2 = 10, a sword and a chestplate.</li>
 *   <li>Imperial item: 4 plating and 2 gears; the Sentinel drops 2-4 plating (3) and 1-3 gears (2), short of the
 *       forge's 3 gears. Colossus: none.</li>
 *   <li>Stellar item: 1 star core and 16 stardust (the chestplate 24); each Star boss drops 1 dormant star core and 8-16
 *       stardust (12). Leviathan: 12 - 3 = 9, none. Herald: 24 - 3 = 21; it is weak to the Imperial tier, so its
 *       Imperial sword stays, the chestplate is out of reach (24), and the leggings come (16; no number changes, and
 *       the Imperial set's reach bonus goes).</li>
 * </ul>
 * <p>
 * <b>Elements:</b> no reference item carries an element its row's boss is weak to or resists (BossCounters), so the
 * fight bench measures fights neutral in elements; the tier weaknesses stay (Stars vs Imperial, Void vs Stellar). A Titan
 * item takes the cores available at its row in ladder order (frost, tide, storm, magma), skipping those; armor pieces
 * take them in the order above, starting over when they run out. Storm: a Frost sword (it is weak to Tide). Magma (weak
 * to Frost): a Tide sword, a Storm chestplate. Empire (weak to Storm): Frost weapons; chestplate Frost, leggings Tide,
 * helmet Magma, boots Frost.
 * <p>
 * Each row names its items and enchantments, and its numbers are what GearScore reads from them on a player, so
 * BossReferenceTests computes the same numbers from the real items and fails when the table drifts. They include what
 * the gear itself gives: armor floored and capped at 30, toughness capped at 20 (the attributes' ranges: the Stellar
 * set's 4 x 6 counts as 20), and a set's attribute bonuses (ArmorSets: the full set's and the 2-piece bonus of every set
 * worn with two or more pieces), which no reference set but the Ascendant has for the score (Titan: none; Imperial:
 * reach, not scored; Stellar: none; the Ascendant's 2-piece +4 health is scored); a row wearing the Void set would have
 * 24 health. Elements change no
 * number. Pure data with no registry access (Element is a plain enum, the same in 1.1.0): the 1.1.0 bench copy compiles
 * it unchanged.
 */
public final class BossReference {
    private BossReference() {}

    /**
     * The bosses in ladder order (the config's per-boss sections follow it): the ten of 2.0's ladder, then B3's final boss,
     * the First Ascendant, with his own row, measured as theirs (the attack survey and the fight bench).
     */
    public static final List<String> BOSSES = List.of("frost_titan", "tide_titan", "storm_titan", "magma_titan",
            "sentinel_construct", "ender_colossus", "astral_seraph", "nebula_leviathan", "sun_herald", "void_sovereign",
            "first_ascendant");

    /** A player's max health without bonuses. */
    public static final double BASE_HEALTH = 20;

    /** One item of a row: its id, and the titan element it is infused with (titan items only), or null. */
    public record Gear(String id, Element element) {}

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
     * @param typicalHit       the median of the boss's single hits at damage x1 (the attack survey)
     * @param targetTicks      its Standard fight length at reference gear, in ticks it can be hurt (the fight bench)
     */
    public record Row(String boss, List<Gear> weapons, int sharpness, List<Gear> armor, int protection, double offense,
                      double armorPoints, double toughness, double protectionPoints, double maxHealth, double typicalHit,
                      int targetTicks) {}

    private static final String NETHERITE = "netherite", TITAN = "titan", IMPERIAL = "imperial", STELLAR = "stellar", ASCENDANT = "ascendant";

    private static String id(String tier, String item) {
        return (tier.equals(NETHERITE) ? "minecraft:netherite_" : "celestialascent:" + tier + "_") + item;
    }

    private static Gear sword(String tier, Element element) {
        return new Gear(id(tier, "sword"), element);
    }

    /** The tier's battleaxe (netherite: the axe). */
    private static Gear battleaxe(String tier, Element element) {
        return new Gear(id(tier, tier.equals(NETHERITE) ? "axe" : "battleaxe"), element);
    }

    private static List<Gear> weapons(String tier, Element element) {
        return List.of(sword(tier, element), battleaxe(tier, element));
    }

    private static Gear piece(String tier, String piece, Element element) {
        return new Gear(id(tier, piece), element);
    }

    /** A tier's four pieces, helmet first, each with its element (null: none). */
    private static List<Gear> armor(String tier, Element helmet, Element chestplate, Element leggings, Element boots) {
        return List.of(piece(tier, "helmet", helmet), piece(tier, "chestplate", chestplate), piece(tier, "leggings", leggings),
                piece(tier, "boots", boots));
    }

    private static List<Gear> armor(String tier) {
        return armor(tier, null, null, null, null);
    }

    /** A row with Protection IV on its four pieces. */
    private static Row ref(String boss, List<Gear> weapons, int sharpness, List<Gear> armor, double offense, double armorPoints,
                           double toughness, double maxHealth, double typicalHit, int targetTicks) {
        return new Row(boss, weapons, sharpness, armor, 4, offense, armorPoints, toughness, 16, maxHealth, typicalHit, targetTicks);
    }

    private static final List<Gear> EMPIRE_WEAPONS = weapons(TITAN, Element.FROST);
    private static final List<Gear> EMPIRE_ARMOR = armor(TITAN, Element.MAGMA, Element.FROST, Element.TIDE, Element.FROST);

    /**
     * Typical hits from the attack survey, target lengths from the fight bench (Standard, 1 player): BALANCE.md.
     * <p>
     * Offense is the sword's: netherite (8 + 2.5) x 1.6, Titan with Sharpness IV (9 + 2.5) x 1.6, with Sharpness V Titan
     * (9 + 3) x 1.6, Imperial (10 + 3) x 1.6, Stellar (11 + 3) x 1.6. Armor and toughness: netherite 3 + 8 + 6 + 3 and
     * 4 x 3 (a Titan chestplate: 9 and 4 in place of 8 and 3), Titan 4 + 9 + 7 + 4 and 4 x 4, Imperial 4 + 10 + 8 + 4
     * and 4 x 5 (Stellar leggings: 8 and 6 in place of 8 and 5, toughness still capped at 20), Stellar 5 + 10 + 8 + 5
     * and 4 x 6 capped at 20. Every row measured again after the balance pass (one full bench run).
     */
    public static final List<Row> ROWS = List.of(
            ref("frost_titan", weapons(NETHERITE, null), 4, armor(NETHERITE), 16.8, 20, 12, BASE_HEALTH, 10.0, 860),
            ref("tide_titan", weapons(NETHERITE, null), 4, armor(NETHERITE), 16.8, 20, 12, BASE_HEALTH, 8.0, 960),
            ref("storm_titan", List.of(sword(TITAN, Element.FROST), battleaxe(NETHERITE, null)), 4, armor(NETHERITE),
                    18.4, 20, 12, BASE_HEALTH, 12.0, 820),
            ref("magma_titan", List.of(sword(TITAN, Element.TIDE), battleaxe(NETHERITE, null)), 4,
                    List.of(piece(NETHERITE, "helmet", null), piece(TITAN, "chestplate", Element.STORM), piece(NETHERITE, "leggings", null),
                            piece(NETHERITE, "boots", null)),
                    18.4, 21, 13, BASE_HEALTH, 13.0, 1840),
            ref("sentinel_construct", EMPIRE_WEAPONS, 5, EMPIRE_ARMOR, 19.2, 24, 16, BASE_HEALTH, 10.0, 740),
            ref("ender_colossus", EMPIRE_WEAPONS, 5, EMPIRE_ARMOR, 19.2, 24, 16, BASE_HEALTH, 10.0, 3460),
            ref("astral_seraph", weapons(IMPERIAL, null), 5, armor(IMPERIAL), 20.8, 26, 20, BASE_HEALTH, 12.0, 2800),
            ref("nebula_leviathan", weapons(IMPERIAL, null), 5, armor(IMPERIAL), 20.8, 26, 20, BASE_HEALTH, 14.0, 2820),
            ref("sun_herald", weapons(IMPERIAL, null), 5,
                    List.of(piece(IMPERIAL, "helmet", null), piece(IMPERIAL, "chestplate", null), piece(STELLAR, "leggings", null),
                            piece(IMPERIAL, "boots", null)),
                    20.8, 26, 20, BASE_HEALTH, 15.0, 4800),
            ref("void_sovereign", weapons(STELLAR, null), 5, armor(STELLAR), 22.4, 28, 20, BASE_HEALTH, 19.0, 9200),
            // B3b: measured (decision M): the Ascendant set and Stellar weapons, typical hit 24.0 (the survey), target the Standard
            // solo median with his health set for about 12 000 hurtable ticks (BALANCE B3b). Offense: (11 + 6 set + 3) x 1.6 x 1.25
            // set; the set's +20 health and its 2-piece +4 (C1); armor 6 + 9 + 12 + 6, capped at 30.
            ref("first_ascendant", weapons(STELLAR, null), 5, armor(ASCENDANT), 40.0, 30, 20, BASE_HEALTH + 24, 24.0, 12040));

    /** The row of a boss by its id path, or null: a boss without a row gets no gear scaling and no safety net. */
    public static Row row(String boss) {
        for (Row r : ROWS) if (r.boss().equals(boss)) return r;
        return null;
    }
}
