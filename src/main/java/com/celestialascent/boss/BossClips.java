package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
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
 *
 * <p>A converted boss's file is large (the Frost Titan's is about 350 KB), so the converted bosses' files are read as the
 * server starts ({@link #warm}), never by a death or stage change mid-fight. A missing or unreadable file is logged once
 * and counts as no clips (length 0: the scene's clip plays at speed 1, its effects at speed 1's ticks).
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public final class BossClips {
    private BossClips() {}

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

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

    /**
     * {@link #read}, cached: the files do not change while the game runs. A missing or unreadable file is logged once (it
     * is cached as empty) and gives no clips.
     */
    public static Map<String, Float> of(String model) {
        return CACHE.computeIfAbsent(model, m -> {
            try {
                Map<String, Float> clips = read(m);
                if (clips != null) return Map.copyOf(clips);
                LOGGER.warn("No animation file for {} in the mod: its scene clips count as 0 ticks long", m);
            } catch (IllegalStateException e) {
                LOGGER.error("Unreadable animation file for {}: its scene clips count as 0 ticks long", m, e);
            }
            return Map.of();
        });
    }

    /**
     * Reads the animation files of the bosses with the full 2.0 set ({@link CelestialBoss#fullAnimationSet}) as the server
     * starts, so the first death or stage change of a fight does not parse a large file on the server thread.
     */
    @SubscribeEvent
    public static void warm(ServerStartedEvent e) {
        int warmed = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            String model = EntityType.getKey(type).getPath();
            if (!EntityType.getKey(type).getNamespace().equals(CelestialAscent.MODID)) continue;
            if (!(type.create(e.getServer().overworld()) instanceof CelestialBoss boss)) continue;
            boolean converted = boss.fullAnimationSet();
            boss.discard();
            if (converted && !of(model).isEmpty()) warmed++;
        }
        LOGGER.debug("Read the animation files of {} converted bosses", warmed);
    }

    /** Test hook: whether a model's clips are read already. */
    public static boolean cached(String model) {
        return CACHE.containsKey(model);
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
