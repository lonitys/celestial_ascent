package com.celestialascent.evolution.perk;

/**
 * Every perk's numbers (spec §3.2; decisions E, B.6–B.9; answers Q2, Q3): shares as fractions (0.10 is 10 %), times in
 * ticks. The texts (evolution.build.BuildTexts), the Codex and the tests read them from here.
 */
public final class PerkValues {
    private PerkValues() {}

    // ---- helmet
    public static final int HUNTERS_SIGHT_RANGE = 32;
    public static final int HUNTERS_SIGHT_TICKS = 100;
    /** Blindness and Nausea keep this share of their duration. */
    public static final float CLEAR_HEAD_SHARE = 0.5f;
    public static final float HEADHUNTER = 0.10f;
    public static final float VIGILANCE = 0.25f;
    public static final float WEAK_SPOT = 0.10f;
    public static final float WEAK_SPOT_BELOW = 0.30f;
    /** A ward (decision B.6: +4 armour as 4 % less damage). */
    public static final float IRON_WILL = 0.04f;
    public static final float IRON_WILL_BELOW = 0.30f;
    public static final float FOCUS = 0.50f;
    public static final int FOCUS_EVERY = 5;
    /** A hit that takes more than this share of the max health, after armour. */
    public static final float PRESENCE_HEAVY = 0.20f;
    public static final int PRESENCE_TICKS = 40;
    /** Resistance II. */
    public static final int PRESENCE_AMPLIFIER = 1;
    public static final int PRESENCE_COOLDOWN = 600;

    // ---- chestplate
    public static final float BATTLE_LUST = 0.15f;
    public static final int BATTLE_LUST_TICKS = 100;
    public static final double PADDING_HEALTH = 2;
    public static final float LIFESTEAL = 0.03f;
    public static final float BULWARK = 0.25f;
    public static final float BLOODRUSH = 0.05f;
    public static final int BLOODRUSH_TICKS = 200;
    public static final int BLOODRUSH_MAX = 3;
    public static final float SECOND_SKIN = 4;
    public static final int SECOND_SKIN_EVERY = 400;
    public static final float TITAN_HEART = 0.10f;
    public static final float TITAN_HEART_ABOVE = 0.80f;
    public static final double UNBENDING_HEALTH = 4;
    public static final float UNBENDING = 0.15f;
    public static final float UNBENDING_HEAVY = 0.30f;

    // ---- leggings
    public static final double CHARGE = 0.10;
    /** Knockback and boss pushes (answer Q3). */
    public static final float FIRM_STANCE = 0.10f;
    public static final int BREAKTHROUGH_EVERY = 10;
    public static final double BREAKTHROUGH_RADIUS = 1.5;
    /** A sideways push speed, about 1.3 blocks on the ground (the coordinator's ruling on decision E's "0.6"). */
    public static final double BREAKTHROUGH_PUSH = 0.6;
    public static final double BREAKTHROUGH_MAX_WIDTH = 1.0;
    public static final double BREAKTHROUGH_MAX_HEIGHT = 2.0;
    public static final float ENDURANCE = 0.25f;
    public static final double NIMBLE = 0.10;
    public static final int NIMBLE_TICKS = 60;
    public static final float ROCK = 0.15f;
    public static final double HUNTING_FEVER = 0.15;
    /** While sneaking: the factor on a boss's push (the coordinator's ruling B.17; "halved" in the texts, before the ward). */
    public static final float ROOTS_PUSH = 0.5f;
    /** While sneaking: a ward. */
    public static final float ROOTS = 0.02f;

    // ---- boots
    public static final double LIGHT_FOOT = 0.5;
    /** The fall damage multiplier: 50 % less. */
    public static final float SOFT_LANDING = 0.5f;
    /** JUMP_STRENGTH added: vanilla's 0.42 jumps 1.25 blocks, 0.583 jumps 2.25 (gravity 0.08, then x0.98 a tick). */
    public static final double SPRING = 0.163;
    public static final int SPRING_BLOCKS = 1;
    public static final double SURE_FOOTING_EFFICIENCY = 1.0;
    /** Ground at most this slippery for a wearer: vanilla's plain 0.6 (ice is 0.98). */
    public static final float SURE_FOOTING_FRICTION = 0.6f;
    public static final int STOMPER_FROM = 4;
    public static final double STOMPER_RADIUS = 3;
    public static final int STOMPER_MAX = 8;
    /** Blocks taken off a fall (answer Q2): vanilla's 3 safe blocks become 8. */
    public static final float FEATHERFALL = 5;
    /** The fall a wearer takes no damage from, as the text shows it: vanilla's safe 3 blocks plus {@link #FEATHERFALL}. */
    public static final int FEATHERFALL_SAFE = 3 + (int) FEATHERFALL;
    public static final int DOUBLE_JUMP_COOLDOWN = 60;
    public static final double DOUBLE_JUMP_SPEED = 0.5;
    public static final int AIR_STEP_TICKS = 10;

    // ---- sword
    public static final float EDGE = 0.05f;
    public static final double FLOW = 0.05;
    public static final float KEEN_EDGE = 0.15f;
    public static final float BLEED_DAMAGE = 1;
    public static final int BLEED_TICKS = 60;
    public static final float EXECUTION = 0.20f;
    public static final float EXECUTION_BOSS = 0.10f;
    public static final float EXECUTION_BELOW = 0.25f;
    /** The sweep's area grows by this share: its box by sqrt(1.5) in x and z. */
    public static final float SCYTHE = 0.5f;
    /** A share of the held weapon's attack damage. */
    public static final float STAR_BLADE = 0.5f;
    public static final int STAR_BLADE_EVERY = 4;
    public static final double STAR_BLADE_RANGE = 6;
    public static final double STAR_BLADE_WIDTH = 1.5;
    /** Health a kill heals (2 hearts). */
    public static final float SOUL_HARVEST = 4;

    // ---- battleaxe
    public static final float HEFT = 0.05f;
    public static final float WOODCUTTER = 0.5f;
    public static final float CLEAVER = 0.10f;
    public static final int CONCUSSION_TICKS = 20;
    public static final float QUAKE = 0.30f;
    public static final double QUAKE_RADIUS = 3;
    /** Armour a stack takes off a target that is no boss. */
    public static final double ARMORBREAKER = 2;
    public static final int ARMORBREAKER_TICKS = 100;
    public static final int ARMORBREAKER_MAX = 3;
    /** Against a boss: damage a stack adds (decision B.14), inside the +30 %. */
    public static final float ARMORBREAKER_BOSS = 0.02f;
    public static final float EXECUTIONERS_AXE = 0.25f;
    public static final float WHIRLWIND = 0.60f;
    public static final double WHIRLWIND_RADIUS = 3;
    public static final int WHIRLWIND_COOLDOWN = 120;

    // ---- multitool
    public static final double EFFICIENCY = 0.15;
    public static final int FORTUNES_FAVOR = 1;
    public static final double LONG_REACH = 1;
    public static final int LUMBERJACK_MAX = 128;
    public static final int VEIN_FINDER_MAX = 16;
    public static final double MAGNET_RADIUS = 6;

    // ---- bow (the damage of Volley's arrows: weapons.ranged.RangedValues)
    public static final float TAUT_STRING = 0.05f;
    /** For each full block between the bow and the target, up to {@link #EAGLE_EYE_MAX}. */
    public static final float EAGLE_EYE = 0.01f;
    public static final float EAGLE_EYE_MAX = 0.15f;
    public static final double SWIFT_ESCAPE = 0.15;
    public static final int SWIFT_ESCAPE_TICKS = 40;
    public static final int VOLLEY_EVERY = 4;
    /** Degrees Volley's two arrows fly to the left and right of the shot's own. */
    public static final float VOLLEY_ANGLE = 10;
    /** The share an arrow's speed grows by. */
    public static final double GALE_ARROW = 0.5;
    public static final int COMET_EVERY = 5;
    /** A share of the weapon's own damage. */
    public static final float COMET = 0.60f;
    public static final double COMET_RADIUS = 3;
    /** The share of gravity taken off. */
    public static final double SKYHUNTER = 0.8;
    public static final int SKYHUNTER_TICKS = 40;

    // ---- crossbow
    public static final float HEAVY_BOLT = 0.05f;
    public static final double QUICK_CRANK = 0.05;
    public static final float ARMOR_PIERCER = 0.10f;
    public static final int NAIL_BOLT_TICKS = 20;
    /** Ticks between two nails in the same target. */
    public static final int NAIL_BOLT_EVERY = 100;
    /** A share of the weapon's own damage. */
    public static final float BLAST_BOLT = 0.35f;
    public static final double BLAST_BOLT_RADIUS = 2.5;
    public static final float SIEGE_BOLT = 0.25f;
    public static final float COVER = 0.20f;
}
