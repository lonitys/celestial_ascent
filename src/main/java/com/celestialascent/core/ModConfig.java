package com.celestialascent.core;

import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.Preset;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Server-side tunables (config/celestialascent-common.toml). */
public final class ModConfig {
    private ModConfig() {}
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue BOSS_HEALTH_MULT;
    public static final ModConfigSpec.DoubleValue BOSS_DAMAGE_MULT;
    public static final ModConfigSpec.DoubleValue BOSS_SCALE_PER_PLAYER;
    public static final ModConfigSpec.DoubleValue BOSS_LOOT_SHARE;
    /** relaxed, standard or finale (Preset); read through BossTuning.forBoss. */
    public static final ModConfigSpec.ConfigValue<String> BOSS_PRESET;
    public static final ModConfigSpec.BooleanValue BOSS_SHOW_SCALING;

    /** One boss's own section ([bosses.&lt;id&gt;]); -1 takes the preset's value. */
    public record BossSection(ModConfigSpec.DoubleValue health, ModConfigSpec.DoubleValue damage, ModConfigSpec.DoubleValue attackPace,
                              ModConfigSpec.DoubleValue gearScaling, ModConfigSpec.DoubleValue minFightShare,
                              ModConfigSpec.DoubleValue referenceGear) {}

    /** The per-boss sections by boss id path, in ladder order (BossReference.BOSSES). */
    public static final Map<String, BossSection> BOSS_SECTIONS;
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
        BOSS_PRESET = b.comment(
                        "Boss difficulty for the whole server: relaxed, standard or finale (Modpack Finale). Standard is the default.",
                        "Relaxed: 70% health and damage, 25% more time between attacks; bosses ignore the players' gear, no minimum fight length.",
                        "Standard: 100% health and damage; bosses adapt to the players' gear at half strength (gearScaling 0.5), minimum fight length 40%.",
                        "Finale: 125% health, 150% damage, 20% less time between attacks; bosses fully adapt to the players' gear, minimum fight length 70%.",
                        "DE: Schwierigkeitsstufe der Bosse für den ganzen Server: relaxed (Entspannt), standard oder finale (Modpack-Finale). Standard ist voreingestellt.",
                        "DE: Entspannt: 70 % Lebenspunkte und Schaden, 25 % mehr Zeit zwischen den Angriffen; Bosse achten nicht auf die Ausrüstung, keine Mindestkampfdauer.",
                        "DE: Standard: 100 % Lebenspunkte und Schaden; Bosse passen sich mit halber Stärke an die Ausrüstung an (gearScaling 0.5), Mindestkampfdauer 40 %.",
                        "DE: Modpack-Finale: 125 % Lebenspunkte, 150 % Schaden, 20 % weniger Zeit zwischen den Angriffen; Bosse schätzen die Ausrüstung voll ein, Mindestkampfdauer 70 %.")
                .define("preset", Preset.STANDARD.id, Preset::isId);
        BOSS_HEALTH_MULT = b.comment("Multiplier for every boss's base health, on top of the difficulty preset",
                        "DE: Multiplikator für die Grundlebenspunkte aller Bosse, zusätzlich zur Schwierigkeitsstufe")
                .defineInRange("healthMultiplier", 1.0, 0.1, 20.0);
        BOSS_DAMAGE_MULT = b.comment("Multiplier for every boss's damage (its minions and projectiles too), on top of the difficulty preset",
                        "DE: Multiplikator für den Schaden aller Bosse (auch ihrer Schergen und Geschosse), zusätzlich zur Schwierigkeitsstufe")
                .defineInRange("damageMultiplier", 1.0, 0.1, 20.0);
        BOSS_SCALE_PER_PLAYER = b.comment("Extra max health per additional player within 64 blocks (0.5 = +50% each); the difficulty preset multiplies it",
                        "DE: Zusätzliche Lebenspunkte je weiterem Spieler im Umkreis von 64 Blöcken (0.5 = je +50 %); die Schwierigkeitsstufe multipliziert das")
                .defineInRange("scalePerPlayer", 0.5, 0.0, 5.0);
        BOSS_LOOT_SHARE = b.comment("Fraction of a boss's max health a player must deal to receive loot",
                        "DE: Anteil der maximalen Lebenspunkte eines Bosses, den ein Spieler als Schaden verursachen muss, um Beute zu erhalten")
                .defineInRange("lootShare", 0.05, 0.0, 1.0);
        BOSS_SHOW_SCALING = b.comment("Tell the players in chat when a boss adapts to their gear",
                        "DE: Den Spielern im Chat sagen, wenn sich ein Boss an ihre Ausrüstung anpasst")
                .define("showScaling", true);
        Map<String, BossSection> sections = new LinkedHashMap<>();
        for (String id : BossReference.BOSSES) {
            b.comment("Values for this boss only; -1 takes the difficulty preset's value (see each key)",
                    "DE: Werte nur für diesen Boss; -1 übernimmt den Wert der Schwierigkeitsstufe (siehe die einzelnen Werte)").push(id);
            sections.put(id, new BossSection(
                    b.comment("Health multiplier instead of the difficulty preset's (the global healthMultiplier still applies); -1 (or 0) takes the preset's",
                                    "DE: Lebenspunkte-Multiplikator anstelle des Werts der Schwierigkeitsstufe (der globale healthMultiplier gilt weiter); -1 (oder 0) übernimmt deren Wert")
                            .defineInRange("healthMultiplier", -1.0, -1.0, 20.0),
                    b.comment("Damage multiplier instead of the difficulty preset's (the global damageMultiplier still applies); -1 (or 0) takes the preset's",
                                    "DE: Schadensmultiplikator anstelle des Werts der Schwierigkeitsstufe (der globale damageMultiplier gilt weiter); -1 (oder 0) übernimmt deren Wert")
                            .defineInRange("damageMultiplier", -1.0, -1.0, 20.0),
                    b.comment("Multiplies the time between its attacks (0.8 = 20% less); windups and warnings never change; -1 (or 0) takes the preset's",
                                    "DE: Multipliziert die Zeit zwischen seinen Angriffen (0.8 = 20 % weniger); Ausholen und Warnungen bleiben gleich; -1 (oder 0) übernimmt den Wert der Schwierigkeitsstufe")
                            .defineInRange("attackPace", -1.0, -1.0, 4.0),
                    b.comment("How strongly it adapts to the players' gear, 0 to 1; 0 is a real value (off), -1 takes the preset's",
                                    "DE: Wie stark er sich an die Ausrüstung der Spieler anpasst, 0 bis 1; 0 ist ein echter Wert (aus), -1 übernimmt den Wert der Schwierigkeitsstufe")
                            .defineInRange("gearScaling", -1.0, -1.0, 1.0),
                    b.comment("Share of its target fight length it lasts at least, 0 to 1; 0 is a real value (off), -1 takes the preset's",
                                    "DE: Anteil seiner Ziel-Kampfdauer, den er mindestens hält, 0 bis 1; 0 ist ein echter Wert (aus), -1 übernimmt den Wert der Schwierigkeitsstufe")
                            .defineInRange("minFightShare", -1.0, -1.0, 1.0),
                    b.comment("Multiplies the gear it expects (2.0 = expect gear twice as strong); -1 (or 0) means the reference as is (1.0), presets have no value for this",
                                    "DE: Multipliziert die Ausrüstung, die er erwartet (2.0 = doppelt so starke Ausrüstung); -1 (oder 0) bedeutet die Referenz unverändert (1.0), die Schwierigkeitsstufen haben hier keinen Wert")
                            .defineInRange("referenceGear", -1.0, -1.0, 10.0)));
            b.pop();
        }
        BOSS_SECTIONS = Collections.unmodifiableMap(sections);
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
