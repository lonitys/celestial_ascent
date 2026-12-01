package com.celestialascent.core;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server-side tunables (config/celestialascent-common.toml). */
public final class ModConfig {
    private ModConfig() {}
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue BOSS_HEALTH_MULT;
    public static final ModConfigSpec.DoubleValue BOSS_DAMAGE_MULT;
    public static final ModConfigSpec.DoubleValue BOSS_SCALE_PER_PLAYER;
    public static final ModConfigSpec.DoubleValue BOSS_LOOT_SHARE;
    public static final ModConfigSpec.BooleanValue CINEMATIC_SCENES;
    /** Read by the arena edits ({@link com.celestialascent.boss.ArenaEdits#enabled()}). */
    public static final ModConfigSpec.BooleanValue ARENA_CHANGES;
    /** Read by {@link com.celestialascent.boss.CelestialBoss#summonMinions} (through minionsEnabled). */
    public static final ModConfigSpec.BooleanValue BOSS_MINIONS;
    public static final ModConfigSpec.DoubleValue WEAKNESS_MULT;
    public static final ModConfigSpec.DoubleValue RESISTANCE_MULT;
    public static final ModConfigSpec.IntValue OIL_SECONDS;
    public static final ModConfigSpec.DoubleValue ABYSS_CRUMBLE_SPEED;
    public static final ModConfigSpec.IntValue EMERALD_TO_COPPER;
    public static final ModConfigSpec.BooleanValue PROJECTE_REPAIR;
    public static final ModConfigSpec.BooleanValue GIVE_CODEX;
    public static final ModConfigSpec.BooleanValue RETROGEN;
    public static final ModConfigSpec.IntValue RETROGEN_RADIUS;
    public static final ModConfigSpec.IntValue RETROGEN_AVOID_MINUTES;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("bosses");
        BOSS_HEALTH_MULT = b.comment("Multiplier for every boss's base health").defineInRange("healthMultiplier", 1.0, 0.1, 20.0);
        BOSS_DAMAGE_MULT = b.comment("Multiplier for every boss's damage").defineInRange("damageMultiplier", 1.0, 0.1, 20.0);
        BOSS_SCALE_PER_PLAYER = b.comment("Extra max health per additional player within 64 blocks (0.5 = +50% each)").defineInRange("scalePerPlayer", 0.5, 0.0, 5.0);
        BOSS_LOOT_SHARE = b.comment("Fraction of a boss's max health a player must deal to receive loot").defineInRange("lootShare", 0.05, 0.0, 1.0);
        b.pop();
        b.push("fights");
        CINEMATIC_SCENES = b.comment("Boss scenes: letterbox bars and a title card when a boss appears, changes stage and dies; the boss cannot be hurt",
                        "while one plays. When false, no intro plays, a stage change pauses the boss for 1.5 s instead of 3.5 s,",
                        "and a defeated boss leaves its loot after 4 s instead of 7 s")
                .define("cinematicScenes", true);
        ARENA_CHANGES = b.comment("Bosses change the terrain of their arena during the fight (every change is restored afterwards; blocks with",
                        "contents such as chests are never touched). When false, those attacks only mark the ground with warning zones and",
                        "damage players there, without changing any block. Bosses also change nothing where mob griefing is not allowed",
                        "(the mobGriefing game rule, or a claim mod protecting the land)")
                .define("arenaChanges", true);
        BOSS_MINIONS = b.comment("Bosses call minions when they change stage and with some attacks (at most 4 per boss at a time)")
                .define("bossMinions", true);
        b.pop();
        b.push("combat");
        WEAKNESS_MULT = b.comment("Damage multiplier when a weapon hits a boss weak to it (element or tier, see the codex)")
                .defineInRange("weaknessMultiplier", 1.5, 1.0, 10.0);
        RESISTANCE_MULT = b.comment("Damage multiplier when a titan weapon hits the titan of its own element")
                .defineInRange("resistanceMultiplier", 0.5, 0.0, 1.0);
        OIL_SECONDS = b.comment("How long Celestial Oil lasts on a weapon, in seconds").defineInRange("oilSeconds", 300, 10, 36000);
        b.pop();
        b.push("abyss");
        ABYSS_CRUMBLE_SPEED = b.comment("Multiplier for how fast abyssal blocks crumble").defineInRange("crumbleSpeed", 1.0, 0.0, 10.0);
        b.pop();
        b.push("economy");
        EMERALD_TO_COPPER = b.comment("Copper Asters a banker pays per emerald").defineInRange("emeraldToCopper", 5, 1, 1000);
        b.pop();
        b.push("projecte");
        PROJECTE_REPAIR = b.comment("When ProjectE is installed, mod armor repairs itself using the wearer's EMC").define("emcRepair", true);
        b.pop();
        b.push("codex");
        GIVE_CODEX = b.comment("Give every player a Celestial Codex (the in-game guide) the first time they join").define("giveOnFirstJoin", true);
        b.pop();
        b.push("existingWorlds");
        RETROGEN = b.comment("Build shrines, cities, the Ruined Capital and the Star Gate into land generated before this mod was installed.",
                "Spots with player builds, other structures or unusable ground are skipped and a free spot nearby is used instead.",
                "The Abyss Citadel (2.0) is carved into the Abyss's rock at height 16: in an existing world it can cut through caves",
                "players have explored there (never through their builds); turn this off to keep explored Abyss land as it is.")
                .define("buildIntoExploredLand", true);
        RETROGEN_RADIUS = b.comment("Around each player who logs in, check this many chunks for structures to build").defineInRange("checkRadiusChunks", 40, 8, 128);
        RETROGEN_AVOID_MINUTES = b.comment("Never build in chunks where players have spent more than this many minutes (bases). 0 turns the check off")
                .defineInRange("avoidChunksVisitedMinutes", 30, 0, 100000);
        b.pop();
        SPEC = b.build();
    }
}
