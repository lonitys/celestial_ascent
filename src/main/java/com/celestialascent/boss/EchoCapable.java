package com.celestialascent.boss;

import com.celestialascent.CelestialAscent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * An entity that can be a boss's echo (B3a decision E10): a spectral copy with a synced tint (clients draw it translucent
 * and tinted, client.EchoLook), a lifetime after which it is discarded (no death, no loot, no XP), and half its max health.
 * Off unless {@link #makeEcho} was called: every other use of the entity is unchanged.
 */
public interface EchoCapable {
    /** The half-health modifier on an echo's max health (saved with its attributes). */
    ResourceLocation ECHO_HEALTH = ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, "echo_half_health");

    /** Its tint 0xRRGGBB, or -1 when it is no echo. Synced. */
    int echoTint();

    default boolean isEcho() {
        return echoTint() >= 0;
    }

    /** Makes it an echo: tinted, discarded after {@code lifetime} ticks, its max health halved. Call before it joins the level. */
    void makeEcho(int tint, int lifetime);

    /** Ticks left of an echo's life (0 for none). */
    int echoTicksLeft();

    /** Tests: an echo's life shortened. */
    void setEchoTicksLeft(int ticks);

    /** Halves {@code e}'s max health once and fills it up. */
    static void halve(LivingEntity e) {
        AttributeInstance a = e.getAttribute(Attributes.MAX_HEALTH);
        if (a != null && !a.hasModifier(ECHO_HEALTH)) {
            a.addPermanentModifier(new AttributeModifier(ECHO_HEALTH, -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        e.setHealth(e.getMaxHealth());
    }
}
