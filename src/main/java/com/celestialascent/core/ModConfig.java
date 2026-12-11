package com.celestialascent.core;

import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.difficulty.BossReference;
import com.celestialascent.boss.difficulty.Preset;
import com.electronwill.nightconfig.core.CommentedConfig;
import com.mojang.logging.LogUtils;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.slf4j.Logger;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** Server-side tunables (config/celestialascent-common.toml). */
public final class ModConfig {
    private ModConfig() {}
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue BOSS_HEALTH_MULT;
    public static final ModConfigSpec.DoubleValue BOSS_DAMAGE_MULT;
    public static final ModConfigSpec.DoubleValue BOSS_SCALE_PER_PLAYER;
    /** Whether {@link #migratePerPlayer} has checked this file's scalePerPlayer (set by the mod, {@code bosses.perPlayerMigrated}). */
    public static final ModConfigSpec.BooleanValue BOSS_PER_PLAYER_MIGRATED;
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
    /** Ascension tiers (B2a): on or off, and the health and damage of tiers II to V (AscensionTier reads and validates the lists). */
    public static final ModConfigSpec.BooleanValue ASCENSION_ENABLED;
    public static final ModConfigSpec.ConfigValue<List<? extends Number>> ASCENSION_HEALTH;
    public static final ModConfigSpec.ConfigValue<List<? extends Number>> ASCENSION_DAMAGE;
    /** The Trial (B2b): on or off (trial.TrialConfig reads it). */
    public static final ModConfigSpec.BooleanValue ASCENSION_TRIAL_ENABLED;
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
                        "Relaxed: 70% health and damage, 25% more time between attacks, 15% more health for each extra player; bosses ignore the players' gear, no minimum fight length.",
                        "Standard: 100% health and damage, 20% more health for each extra player; bosses adapt to the players' gear at half strength (gearScaling 0.5), minimum fight length 40%.",
                        "Finale: 125% health, 150% damage, 20% less time between attacks, 25% more health for each extra player; bosses fully adapt to the players' gear, minimum fight length 70%.",
                        "The health per extra player is at the default scalePerPlayer 0.2, which the preset multiplies (Relaxed x0.75, Standard x1, Finale x1.25).",
                        "DE: Schwierigkeitsstufe der Bosse für den ganzen Server: relaxed (Entspannt), standard oder finale (Modpack-Finale). Standard ist voreingestellt.",
                        "DE: Entspannt: 70 % Lebenspunkte und Schaden, 25 % mehr Zeit zwischen den Angriffen, für jeden weiteren Spieler 15 % mehr Lebenspunkte; Bosse achten nicht auf die Ausrüstung, keine Mindestkampfdauer.",
                        "DE: Standard: 100 % Lebenspunkte und Schaden, für jeden weiteren Spieler 20 % mehr Lebenspunkte; Bosse passen sich mit halber Stärke an die Ausrüstung an (gearScaling 0.5), Mindestkampfdauer 40 %.",
                        "DE: Modpack-Finale: 125 % Lebenspunkte, 150 % Schaden, 20 % weniger Zeit zwischen den Angriffen, für jeden weiteren Spieler 25 % mehr Lebenspunkte; Bosse schätzen die Ausrüstung voll ein, Mindestkampfdauer 70 %.",
                        "DE: Die Lebenspunkte je weiterem Spieler gelten beim voreingestellten scalePerPlayer 0.2, den die Schwierigkeitsstufe multipliziert (Entspannt x0.75, Standard x1, Modpack-Finale x1.25).")
                .define("preset", Preset.STANDARD.id, Preset::isId);
        BOSS_HEALTH_MULT = b.comment("Multiplier for every boss's base health, on top of the difficulty preset",
                        "DE: Multiplikator für die Grundlebenspunkte aller Bosse, zusätzlich zur Schwierigkeitsstufe")
                .defineInRange("healthMultiplier", 1.0, 0.1, 20.0);
        BOSS_DAMAGE_MULT = b.comment("Multiplier for every boss's damage (its minions and projectiles too), on top of the difficulty preset",
                        "DE: Multiplikator für den Schaden aller Bosse (auch ihrer Schergen und Geschosse), zusätzlich zur Schwierigkeitsstufe")
                .defineInRange("damageMultiplier", 1.0, 0.1, 20.0);
        BOSS_SCALE_PER_PLAYER = b.comment(
                        "Extra max health per additional player within 64 blocks (0.2 = +20% each); the difficulty preset multiplies it (at 0.2: Relaxed +15%, Standard +20%, Finale +25%).",
                        "Before 2.0 (1.1.0 and the 2.0 previews) the default was 0.5: a file that still holds exactly 0.5 is moved to 0.2 once (perPlayerMigrated); any other value stays, and so does 0.5 set again later.",
                        "A modpack that ships 0.5 on purpose sets perPlayerMigrated = true.",
                        "DE: Zusätzliche Lebenspunkte je weiterem Spieler im Umkreis von 64 Blöcken (0.2 = je +20 %); die Schwierigkeitsstufe multipliziert das (bei 0.2: Entspannt +15 %, Standard +20 %, Modpack-Finale +25 %).",
                        "DE: Vor 2.0 (1.1.0 und die Vorabversionen von 2.0) war 0.5 voreingestellt: Eine Datei, die noch genau 0.5 enthält, wird einmal auf 0.2 gesetzt (perPlayerMigrated); jeder andere Wert bleibt, ebenso ein später wieder gesetztes 0.5.",
                        "DE: Ein Modpack, das 0.5 bewusst ausliefert, setzt perPlayerMigrated = true.")
                .defineInRange("scalePerPlayer", 0.2, 0.0, 5.0);
        BOSS_PER_PLAYER_MIGRATED = b.comment(
                        "Set by the mod; leave as is: true once the mod has checked scalePerPlayer for the old default 0.5 (lowered to 0.2 in 2.0).",
                        "DE: Von der Mod gesetzt; so lassen: true, sobald die Mod scalePerPlayer auf den alten Standardwert 0.5 geprüft hat (in 2.0 auf 0.2 gesenkt).")
                .define("perPlayerMigrated", false);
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
        b.push("ascension");
        ASCENSION_ENABLED = b.comment(
                        "Ascension tiers: a boss you have defeated can be fought again at tier II to V (sneak + right-click its summoning block to choose).",
                        "false turns them off: every boss fights at tier I and the summoning blocks offer only tier I; what players have won stays recorded.",
                        "DE: Aufstiegsstufen: Ein besiegter Boss kann erneut auf Stufe II bis V bekämpft werden (Schleichen + Rechtsklick auf seinen Beschwörungsblock wählt sie).",
                        "DE: false schaltet sie ab: Jeder Boss kämpft auf Stufe I, und die Beschwörungsblöcke bieten nur Stufe I an; was Spieler gewonnen haben, bleibt gespeichert.")
                .define("enabled", true);
        ASCENSION_HEALTH = b.comment(
                        "Health multiplier of tiers II, III, IV and V, on top of the difficulty preset and the boss's own section: four values, each from 1.0 to 20.0.",
                        "A list that breaks this falls back to [1.2, 1.4, 1.6, 1.8].",
                        "DE: Lebenspunkte-Multiplikator der Stufen II, III, IV und V, zusätzlich zur Schwierigkeitsstufe und zum Abschnitt des Bosses: vier Werte, jeder von 1.0 bis 20.0.",
                        "DE: Eine Liste, die das nicht erfüllt, fällt auf [1.2, 1.4, 1.6, 1.8] zurück.")
                .<Number>defineList("healthPerTier", AscensionTier.DEFAULT_HEALTH, () -> 1.0, o -> o instanceof Number);
        ASCENSION_DAMAGE = b.comment(
                        "Damage multiplier of tiers II, III, IV and V (every hit of the boss and its helpers), on top of the preset and the section: four values, each from 1.0 to 20.0.",
                        "A list that breaks this falls back to [1.25, 1.5, 1.75, 2.0].",
                        "DE: Schadensmultiplikator der Stufen II, III, IV und V (jeder Treffer des Bosses und seiner Helfer), zusätzlich zur Schwierigkeitsstufe und zum Abschnitt: vier Werte, jeder von 1.0 bis 20.0.",
                        "DE: Eine Liste, die das nicht erfüllt, fällt auf [1.25, 1.5, 1.75, 2.0] zurück.")
                .<Number>defineList("damagePerTier", AscensionTier.DEFAULT_DAMAGE, () -> 1.0, o -> o instanceof Number);
        ASCENSION_TRIAL_ENABLED = b.comment(
                        "The Trial (boss rush): a Trial Altar sends a group through a rush of bosses in a dimension of its own.",
                        "false turns it off: the altar starts no new runs; runs already going finish.",
                        "DE: Die Prüfung (Boss-Ansturm): Ein Prüfungsaltar schickt eine Gruppe durch einen Ansturm von Bossen in einer eigenen Dimension.",
                        "DE: false schaltet sie ab: Der Altar startet keine neuen Durchgänge; laufende Durchgänge werden zu Ende gespielt.")
                .define("trialEnabled", true);
        b.pop();
        b.push("fights");
        CINEMATIC_SCENES = b.comment("Boss scenes: letterbox bars and a title card when a boss appears, changes stage and dies; the boss cannot be hurt",
                        "while one plays. When false, no intro plays, a stage change pauses the boss for 1.5 s instead of 3.5 s,",
                        "and a defeated boss leaves its loot after 4 s instead of 7 s")
                .define("cinematicScenes", true);
        ARENA_CHANGES = b.comment("Bosses change the terrain of their arena during the fight (every change is restored afterwards; blocks with",
                        "contents such as chests are never touched). When false, those attacks only mark the ground with warning zones and",
                        "damage players there, without changing the terrain. Bosses also change no terrain where mob griefing is not allowed",
                        "(the mobGriefing game rule, or a claim mod protecting the land). Either way a boss's own arena lamps still light",
                        "to show the fight (the First Ascendant's realm gates), and go dark again with it")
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

    // ---- the health per player's migration (user decision of 2026-12-04, B1 spec amendment) ----------------------

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * scalePerPlayer's default up to 2.0: 1.1.0 and every 2.0 preview wrote it into the file. A file that still holds
     * exactly this value counts as untouched by its admin ({@link #migratePerPlayer(PerPlayer)}).
     */
    public static final double OLD_SCALE_PER_PLAYER = 0.5;

    /** The stored pair the migration reads and writes: {@code bosses.scalePerPlayer} and {@code bosses.perPlayerMigrated}. */
    public record PerPlayer(double scalePerPlayer, boolean migrated) {}

    /**
     * The migration's rule. NeoForge keeps a value already written in the file, so a server that ran 1.1.0 or a 2.0
     * preview would never get the new default. Once (while the marker is unset), a stored value equal to the old default
     * 0.5 exactly moves to the new default 0.2; any other value is the admin's choice and stays. Either way the marker is
     * set, so an admin who sets 0.5 again afterwards keeps it. (Renaming the key was rejected: it would silently drop
     * deliberate values.)
     */
    public static PerPlayer migratePerPlayer(PerPlayer stored) {
        if (stored.migrated()) return stored;
        return new PerPlayer(stored.scalePerPlayer() == OLD_SCALE_PER_PLAYER ? BOSS_SCALE_PER_PLAYER.getDefault()
                : stored.scalePerPlayer(), true);
    }

    /**
     * {@link #migratePerPlayer(PerPlayer)} on a loaded config, as FML hands it to the load events: FML has corrected it
     * already ({@code ConfigTracker.loadConfig}), so a file from before the marker has it as false, and a file without
     * scalePerPlayer has its default. Writes the new pair into the config, logs a moved value (naming {@code file}) and
     * runs {@code save}; true if it changed anything. The load events pass FML's save of the loaded config
     * ({@code ILoadedConfig.save}), which writes the file and fires {@code ModConfigEvent.Reloading}: that comes back here
     * and finds the marker set. (FML's ILoadedConfig is sealed, so the tests pass a config and a save of their own.)
     * <p>
     * A save that fails (a read-only file or mount: NightConfig's {@code WritingException}) must not stop the server: it
     * is logged as a warning, the migrated pair stays in memory for this run, and the next start, which reads the file
     * still holding 0.5 and no marker, migrates again.
     */
    public static boolean migratePerPlayer(CommentedConfig c, Runnable save, String file) {
        Object raw = c.get(BOSS_SCALE_PER_PLAYER.getPath());
        PerPlayer stored = new PerPlayer(raw instanceof Number n ? n.doubleValue() : BOSS_SCALE_PER_PLAYER.getDefault(),
                Boolean.TRUE.equals(c.get(BOSS_PER_PLAYER_MIGRATED.getPath())));
        PerPlayer next = migratePerPlayer(stored);
        if (next.equals(stored)) return false;
        c.set(BOSS_SCALE_PER_PLAYER.getPath(), next.scalePerPlayer());
        c.set(BOSS_PER_PLAYER_MIGRATED.getPath(), next.migrated());
        if (next.scalePerPlayer() != stored.scalePerPlayer()) {
            LOGGER.info("{}: bosses.scalePerPlayer was the old default {}, set to the new default {} (2.0: +20% boss health per extra"
                    + " player under Standard). This happens only once: set {} again to keep the old value.", file, stored.scalePerPlayer(),
                    next.scalePerPlayer(), stored.scalePerPlayer());
        }
        SPEC.afterReload(); // a value read since FML loaded the file was cached
        try {
            save.run();
        } catch (RuntimeException e) {
            LOGGER.warn("{}: could not save the migrated bosses.scalePerPlayer and perPlayerMigrated; {} applies in memory for this"
                    + " run, and the next start migrates the file again", file, next.scalePerPlayer(), e);
        }
        return true;
    }

    /** How often the load events reached {@link #migrateOnLoad} for this config (the wiring's GameTest reads it). */
    private static final AtomicInteger PER_PLAYER_CHECKS = new AtomicInteger();

    public static int perPlayerChecks() {
        return PER_PLAYER_CHECKS.get();
    }

    /** Mod bus, registered in the mod's constructor: the file loads after it. */
    public static void onLoading(ModConfigEvent.Loading event) {
        migrateOnLoad(event);
    }

    /** Mod bus: an edited file (FML's watcher), and FML's own save after {@link #migratePerPlayer(CommentedConfig, Runnable, String)}. */
    public static void onReloading(ModConfigEvent.Reloading event) {
        migrateOnLoad(event);
    }

    /**
     * Thread safety: FML fires Loading and Reloading inside {@code ModConfig.setConfig} while it holds the config's lock
     * (a ReentrantLock per mod), and its save fires Reloading under the same lock on the same thread. So the migration's
     * read, write and save happen while no other load, reload or save of this file can run, and the Reloading of its own
     * save re-enters on this thread and finds the marker set.
     * <p>
     * That reasoning holds for FML 4.x (NeoForge 21.1, read from its bytecode). Forge 1.20.x and older NeoForge save
     * without firing Reloading, so the port pass must check the thread safety and the re-entry again on each target.
     */
    private static void migrateOnLoad(ModConfigEvent event) {
        if (event.getConfig().getSpec() != SPEC) return;
        PER_PLAYER_CHECKS.incrementAndGet();
        IConfigSpec.ILoadedConfig loaded = event.getConfig().getLoadedConfig();
        if (loaded != null) migratePerPlayer(loaded.config(), loaded::save, event.getConfig().getFileName());
    }
}
