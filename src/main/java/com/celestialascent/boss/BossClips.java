package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The clips of the mod's GeckoLib entities and their lengths in ticks (animation_length x 20), read from the animation
 * files in the mod's own resources (assets/celestialascent/animations/entity/&lt;model&gt;.animation.json). The files ship
 * in the mod jar, so the server can read them too: it times what it does in step with a scene's clip by them
 * ({@link CelestialBoss#sceneTickOf}). The client plays the baked files GeckoLib loaded, the same files
 * ({@link BossAnimations#length}).
 */
public final class BossClips {
    private BossClips() {}

    /** Clip lengths per model, read once (a model without a file: an empty map). */
    private static final Map<String, Map<String, Float>> CACHE = new ConcurrentHashMap<>();

    /** The clips in a model's animation file and their lengths in ticks, read now; null without a file. */
    @Nullable
    public static Map<String, Float> read(String model) {
        Path file = ModList.get().getModFileById(CelestialAscent.MODID).getFile()
                .findResource("assets", CelestialAscent.MODID, "animations", "entity", model + ".animation.json");
        if (!Files.exists(file)) return null;
        try {
            JsonObject animations = JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonObject("animations");
            Map<String, Float> clips = new HashMap<>();
            for (String name : animations.keySet()) {
                JsonObject a = animations.getAsJsonObject(name);
                clips.put(name, a.has("animation_length") ? a.get("animation_length").getAsFloat() * 20 : 0f);
            }
            return clips;
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("unreadable animation file of " + model + ": " + e, e);
        }
    }

    /** {@link #read}, cached: the files do not change while the game runs. */
    public static Map<String, Float> of(String model) {
        return CACHE.computeIfAbsent(model, m -> {
            Map<String, Float> clips = read(m);
            return clips == null ? Map.of() : Map.copyOf(clips);
        });
    }

    /**
     * Length in ticks of the first clip of {@code chain} that the model's file has (the fallback rule of
     * {@link BossAnimations#pick}), or 0 when it has none.
     */
    public static float length(String model, List<String> chain) {
        Map<String, Float> clips = of(model);
        String found = BossAnimations.pick(chain, clips::containsKey);
        return found == null ? 0 : clips.get(found);
    }
}
