package com.celestialascent.evolution.perk;

import com.celestialascent.core.CAReg;
import com.celestialascent.evolution.build.SideHits;
import net.minecraft.Util;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Bleeding ({@code celestialascent:bleeding}, the sword's Bleed perk): while it lasts the target bleeds
 * {@link PerkValues#BLEED_DAMAGE} every {@link #EVERY} ticks as a side hit of the player who made the wound
 * (evolution.build.SideHits: its own damage type, through the hurt cooldown and without knockback, the player its cause,
 * so the kill, a boss's poise and its loot share are that player's; on a CelestialBoss each bleed goes through its hurt
 * and its 8 % cap). Vanilla's effect instance keeps no source, so the wound (its player, its next bleed) is an attachment
 * beside it, as the Supernova's blind keeps its end (stars.StellarAbilities). The rhythm is the wound's own: a fresh wound
 * bleeds at its first tick, then every second; a new hit while it bleeds lasts the full time again and keeps the rhythm,
 * so a quick sword neither stops nor doubles the bleeding. A wound whose player is no longer in the target's level bleeds
 * no more (a side hit is a player's), and so does one reloaded from disk (the effect is saved with the mob, the
 * attachment is not). Server side; no listener.
 */
public final class BleedingEffect extends MobEffect {
    /** A dark blood red (its particles). */
    public static final int COLOR = 0x9A1B1B;
    /** Ticks between two bleeds. */
    public static final int EVERY = 20;

    public static final DeferredHolder<MobEffect, MobEffect> BLEEDING = CAReg.MOB_EFFECTS.register("bleeding", BleedingEffect::new);

    /** Who made a wound and the game time of its next bleed. */
    private record Wound(UUID attacker, long next) {}

    private static final Wound NONE = new Wound(Util.NIL_UUID, Long.MAX_VALUE);
    private static final Supplier<AttachmentType<Wound>> WOUND = CAReg.ATTACHMENTS.register("bleeding_wound",
            () -> AttachmentType.builder(() -> NONE).build());

    private BleedingEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
    }

    /** Loads the class, so the effect and its attachment are queued before the registers fire. */
    public static void init() {}

    /**
     * {@code attacker}'s hit wounds {@code target} for {@link PerkValues#BLEED_TICKS}: a fresh wound bleeds at its first
     * tick; a wound still bleeding keeps its next bleed, takes the new attacker and lasts the full time again.
     */
    public static void bleed(LivingEntity target, ServerPlayer attacker) {
        Wound was = target.getExistingDataOrNull(WOUND);
        boolean bleeding = was != null && target.hasEffect(BLEEDING);
        target.setData(WOUND, new Wound(attacker.getUUID(), bleeding ? was.next() : target.level().getGameTime()));
        target.addEffect(new MobEffectInstance(BLEEDING, PerkValues.BLEED_TICKS, 0), attacker);
    }

    /** The player whose wound {@code target} bleeds from, if it bleeds and that player is alive in its level; else null. */
    public static @Nullable ServerPlayer attacker(LivingEntity target) {
        Wound w = target.getExistingDataOrNull(WOUND);
        if (w == null || !target.hasEffect(BLEEDING)) return null;
        Player p = target.level().getPlayerByUUID(w.attacker());
        return p instanceof ServerPlayer sp && sp.isAlive() ? sp : null;
    }

    /** Every tick: the wound's own rhythm decides when it bleeds ({@link #applyEffectTick}). */
    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public boolean applyEffectTick(LivingEntity target, int amplifier) {
        if (target.level().isClientSide) return true;
        Wound w = target.getExistingDataOrNull(WOUND);
        long now = target.level().getGameTime();
        if (w == null || now < w.next()) return true;
        target.setData(WOUND, new Wound(w.attacker(), now + EVERY));
        ServerPlayer p = attacker(target);
        if (p != null) SideHits.hit(p, target, PerkValues.BLEED_DAMAGE);
        return true;
    }
}
