package com.celestialascent.boss;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * The lines a boss speaks under its scene card (spec §2.6; B3b decision I), in one place: by boss path, each scene (and
 * for a TRANSITION the stage index it goes into) with its line's number. The client picks the line from what the scene's
 * payload carries (the boss, the scene, the stage), so neither the payload nor the protocol changes. Only the First
 * Ascendant speaks: his intro (the veterans' and a rush's short one too), his three realm changes, his break, his death.
 * client.SceneOverlay draws it as a fourth row under the card, wrapped at {@link #wrapWidth}; a scene never lasts longer
 * for it. Common code: the texts' tests read the table and measure every line at {@link #MIN_WRAP}.
 */
public final class SceneLines {
    private SceneLines() {}

    /** One line: in {@code scene} (a TRANSITION's into stage index {@code stage}; -1: any stage), line {@code line}. */
    public record Cue(BossScene scene, int stage, int line) {}

    /** The table: each speaking boss's cues, by its entity path. */
    public static final Map<String, List<Cue>> LINES = Map.of("first_ascendant", List.of(
            new Cue(BossScene.INTRO, -1, 1),
            new Cue(BossScene.TRANSITION, 1, 2),
            new Cue(BossScene.TRANSITION, 2, 3),
            new Cue(BossScene.TRANSITION, 3, 4),
            new Cue(BossScene.TRANSITION, 4, 5),
            new Cue(BossScene.DEATH, -1, 6)));

    /** The key of the line {@code boss} speaks in {@code scene} at {@code stage}, or null: "boss.&lt;ns&gt;.&lt;path&gt;.line.&lt;n&gt;". */
    public static @Nullable String key(ResourceLocation boss, BossScene scene, int stage) {
        for (Cue c : LINES.getOrDefault(boss.getPath(), List.of())) {
            if (c.scene() == scene && (c.stage() < 0 || c.stage() == stage)) {
                return "boss." + boss.getNamespace() + "." + boss.getPath() + ".line." + c.line();
            }
        }
        return null;
    }

    /** The space a row of the card leaves for the next (the font's 9 and a gap). */
    public static final int ROW = 11;
    /** A line takes at most this many rows on the narrowest card (its texts' test holds every line to it). */
    public static final int MAX_ROWS = 2;

    /** The width a line wraps at under a card whose band reaches {@code half} to each side: the band less its padding. */
    public static int wrapWidth(int half) {
        return 2 * half - 24;
    }

    /** The narrowest card's wrap: a GUI 320 wide, its band 160 to each side. */
    public static final int MIN_WRAP = wrapWidth(160);
}
