package com.celestialascent.client;

import com.celestialascent.CelestialAscent;
import com.celestialascent.stars.Stars;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * A boss shown outside the fight: one display copy per type in the current client level (made once, dropped with the
 * level and on leaving the world), and the size its model really takes. JEI's summon page and the Ascension trophy
 * ({@link TrophyRenderer}) draw it. Client thread only.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID, value = Dist.CLIENT)
public final class BossPreview {
    private BossPreview() {}

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<EntityType<?>, Optional<LivingEntity>> ENTITIES = new HashMap<>();
    private static ClientLevel entityLevel;

    /** The display copy of this type in the current client level (empty if none can be made). */
    public static Optional<LivingEntity> entity(EntityType<?> type) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return Optional.empty();
        if (level != entityLevel) {
            ENTITIES.clear();
            entityLevel = level;
        }
        return ENTITIES.computeIfAbsent(type, t -> {
            try {
                Entity e = t.create(level);
                return e instanceof LivingEntity living ? Optional.of(living) : Optional.empty();
            } catch (RuntimeException ex) {
                LOGGER.warn("cannot create a display copy of {}", t, ex);
                return Optional.empty();
            }
        });
    }

    /** A copy that failed to draw is not tried again in this level. */
    public static void broken(EntityType<?> type) {
        ENTITIES.put(type, Optional.empty());
    }

    /**
     * {width while turning, height, lift} in blocks for a boss whose model reaches well past its hitbox (lift raises the
     * feet of a model that hangs below its origin), or null: its hitbox is its size.
     */
    public static float[] visualSize(EntityType<?> type) {
        if (type == Stars.SERAPH.get()) return new float[]{4.6f, 3.6f, 0f};
        if (type == Stars.LEVIATHAN.get()) return new float[]{6.5f, 3.0f, 0.5f};
        return null;
    }

    /** Leaving a world lets go of its level and the copies made in it (they would keep the whole level alive). */
    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut e) {
        ENTITIES.clear();
        entityLevel = null;
    }
}
