package com.celestialascent.stars;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.AbilityTargets;
import com.celestialascent.armor.ArmorAbility;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.ArmorStages;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.armor.SetId;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.Fx;
import com.celestialascent.core.Fx2;
import com.celestialascent.core.Scheduler;
import com.celestialascent.core.Travel;
import com.celestialascent.effects.GroundedEffect;
import com.celestialascent.evolution.build.SideHits;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Stellar set: star glide while falling, regeneration under the night sky, toggleable night vision (G); falling stars on
 * attackers at set stage III (under the night sky), IV (under the open sky by day too, half as often); the Supernova on H
 * at V.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public class StellarAbilities implements ArmorAbility {
    /** Falling stars: the least gap between two (ticks), under the night sky and by day (set stage IV, Daylight Stars). */
    public static final int STAR_GAP = 40, STAR_GAP_DAY = 80;
    /** Supernova (set stage V, H): reach, damage, blindness and cooldown (ticks). */
    public static final double NOVA_RADIUS = 6;
    public static final float NOVA_DAMAGE = 6;
    public static final int NOVA_BLIND = 60, NOVA_COOLDOWN = 800;
    private static final int NOVA_COLOR = 0xFFF6DC;
    private static final PlayerStamps LAST_NOVA = new PlayerStamps();
    /**
     * Until when (game time) a monster a Supernova blinded takes no new target ({@link #blind}, {@link #holdBlind}). It lives on the monster, so
     * it goes with it (a death, an unload); neither saved nor synced.
     */
    private static final Supplier<AttachmentType<Long>> BLINDED = CAReg.ATTACHMENTS.register("supernova_blinded",
            () -> AttachmentType.builder(() -> 0L).build());

    private final Set<UUID> nightVisionOff = new HashSet<>();
    /** Each wearer's last falling star: the gap between two. */
    private final PlayerStamps lastStar = new PlayerStamps();

    /** Whether the wearer stands under the open sky: no roof between it and the sky. */
    private static boolean openSky(ServerPlayer p) {
        return p.serverLevel().canSeeSky(p.blockPosition().above());
    }

    public static boolean underNightSky(ServerPlayer p) {
        var level = p.serverLevel();
        return Travel.starryNight(level.dimension()) || (Stars.nightSky(level) && openSky(p));
    }

    @Override
    public void tick(ServerPlayer p) {
        if (!p.onGround() && !p.isShiftKeyDown() && p.getDeltaMovement().y < -0.35 && !p.getAbilities().flying) {
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 10, 0, true, false, true));
        }
        if (p.tickCount % 40 == 0 && underNightSky(p)) {
            int amp = ArmorStages.setStage(p) >= 2 ? 1 : 0;
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, amp, true, false, true));
        }
        if (!nightVisionOff.contains(p.getUUID())) {
            MobEffectInstance nv = p.getEffect(MobEffects.NIGHT_VISION);
            if (nv == null || nv.getDuration() < 240) p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, true, false, true));
        }
    }

    @Override
    public void onKey(ServerPlayer p, int key) {
        if (key == 0) {
            nova(p);
            return;
        }
        if (key != 1) return;
        if (!nightVisionOff.remove(p.getUUID())) {
            nightVisionOff.add(p.getUUID());
            p.removeEffect(MobEffects.NIGHT_VISION);
            p.displayClientMessage(Component.translatable("message.celestialascent.night_vision_off"), true);
        } else {
            p.displayClientMessage(Component.translatable("message.celestialascent.night_vision_on"), true);
        }
    }

    /**
     * Supernova: H at set stage V of a worn Stellar set. A ring of starlight: {@link #NOVA_DAMAGE} to every monster within
     * {@link #NOVA_RADIUS} blocks, and those that are no boss and live on blinded for {@link #NOVA_BLIND} ticks (Blindness,
     * their target dropped, no new one taken: {@link #blind}); every {@link #NOVA_COOLDOWN} ticks.
     */
    static void nova(ServerPlayer p) {
        if (ArmorSets.fullSet(p) != SetId.STELLAR || ArmorStages.setStage(p) < 5) return;
        long now = p.level().getGameTime();
        if (!LAST_NOVA.ready(p, now, NOVA_COOLDOWN)) return;
        LAST_NOVA.stamp(p, now);
        Vec3 c = p.position();
        List<LivingEntity> struck = AbilityTargets.monstersNear(p, c, NOVA_RADIUS);
        for (LivingEntity e : struck) e.hurt(p.damageSources().indirectMagic(p, p), NOVA_DAMAGE);
        // Then the blind, once every hurt is done: a hoglin's hurt sets its brain's target and the herd's it sees
        // (HoglinAi), so a mob blinded before the next one's hurt would take the player back.
        for (LivingEntity e : struck) blindFor(p, e, NOVA_BLIND); // what the nova killed needs nothing more; a boss is never blinded
        PlayerFx.send(p, Fx2.dome(c, NOVA_RADIUS, 6).height(NOVA_RADIUS * 0.5).material(Fx2.Material.LIGHT).color(NOVA_COLOR).with(Fx2.SPREAD));
        PlayerFx.send(p, Fx2.pool(c, NOVA_RADIUS, 14).inner(NOVA_RADIUS - 1.5).material(Fx2.Material.LIGHT).color(NOVA_COLOR).with(Fx2.SPREAD));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.2f, 1.6f);
    }

    /**
     * The Supernova's blind for {@code ticks} on a living monster that is no boss (a boss is never blinded): Blindness, its
     * target dropped, and no new target until the blind ends ({@link #blind}, {@link #holdBlind}); a later end already
     * holding is kept. The Nebula Leviathan's weapon power blinds with it too (evolution.socket.WeaponPowers).
     */
    public static void blindFor(ServerPlayer by, LivingEntity e, int ticks) {
        if (!e.isAlive() || AbilityTargets.boss(e)) return;
        e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, ticks, 0), by);
        if (e instanceof Mob m) {
            long until = by.level().getGameTime() + ticks;
            Long held = m.getExistingDataOrNull(BLINDED);
            m.setData(BLINDED, held == null ? until : Math.max(held, until));
            AbilityTargets.dropTarget(m);
        }
    }

    /**
     * A monster a Supernova blinded takes no new target until its blindness ends (vanilla's Blindness alone does little to a
     * mob); its target may always be dropped. The brain's own picks (a hoglin's) ask this too (NeoForge's StartAttacking).
     */
    @SubscribeEvent
    public static void blind(LivingChangeTargetEvent e) {
        LivingEntity m = e.getEntity();
        if (m.level().isClientSide()) return;
        Long until = m.getExistingDataOrNull(BLINDED);
        if (until == null) return;
        if (until <= m.level().getGameTime()) {
            m.removeData(BLINDED);
            return;
        }
        if (e.getNewAboutToBeSetTarget() != null) e.setCanceled(true);
    }

    /**
     * Holds a Supernova's blind against the brain writes no target event sees (a hoglin's or a zoglin's hurt and the herd
     * it calls in write the brain's attack target directly): while a mob carries {@link #BLINDED}, its brain's attack target
     * is erased before each of its ticks (AbilityTargets.dropBrainTarget; never a Warden's). A mob without it returns at once.
     */
    @SubscribeEvent
    public static void holdBlind(EntityTickEvent.Pre e) {
        if (!(e.getEntity() instanceof Mob m)) return;
        Long until = m.getExistingDataOrNull(BLINDED);
        if (until == null || m.level().isClientSide()) return;
        if (until <= m.level().getGameTime()) {
            m.removeData(BLINDED);
            return;
        }
        AbilityTargets.dropBrainTarget(m);
    }

    /**
     * Set stage III: under the night sky a falling star strikes whoever hurts you, every 2 s at most; from IV (Daylight
     * Stars, a worn Stellar set) under the open sky by day too, every 4 s at most. Both ask the wearer's sky, not the
     * attacker's: no star falls on a wearer under a roof, by day or by night.
     */
    @Override
    public void onHurt(ServerPlayer p, LivingIncomingDamageEvent e) {
        int stage = ArmorStages.setStage(p);
        boolean night = underNightSky(p);
        // Daylight Stars: from set stage IV a worn Stellar set calls them under the open sky by day too, half as often.
        if (stage < 3 || (!night && (stage < 4 || ArmorSets.fullSet(p) != SetId.STELLAR || !openSky(p)))) return;
        if (!(e.getSource().getEntity() instanceof LivingEntity attacker) || attacker == p) return;
        long now = p.level().getGameTime();
        if (!lastStar.ready(p, now, night ? STAR_GAP : STAR_GAP_DAY)) return;
        lastStar.stamp(p, now);
        var level = p.serverLevel();
        var at = attacker.position();
        Fx.fall(level, at, Stars.STAR_CRYSTAL.get().defaultBlockState(), 1.0f, 12f, 10);
        Scheduler.later(level, 10, () -> {
            if (!attacker.isAlive()) return;
            attacker.hurt(SideHits.star(p), 8);
            level.sendParticles(ParticleTypes.WAX_ON, at.x, at.y + 1, at.z, 25, 0.5, 0.6, 0.5, 0.3);
            level.playSound(null, attacker.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1f, 1.2f);
        });
    }

    @Override
    public void onUnequip(ServerPlayer p) {
        p.removeEffect(MobEffects.NIGHT_VISION);
    }

    /**
     * The Stellar 2-piece (spec §2.1): slow falling while sneaking in the air and falling. Never while Grounded
     * (GroundedEffect removes slow falling on every refresh, so it would flicker) nor in creative flight. Idle while the
     * full Stellar set is worn: its glide works while not sneaking, so sneaking is how its wearer drops fast, which the slow
     * fall would take away (the set's tooltip and the Codex say "sneak to drop").
     */
    public static class TwoPiece implements ArmorAbility {
        @Override
        public void tick(ServerPlayer p) {
            if (ArmorSets.fullSet(p) == SetId.STELLAR) return;
            if (!p.onGround() && p.isShiftKeyDown() && p.getDeltaMovement().y < 0 && !p.getAbilities().flying
                    && !p.hasEffect(GroundedEffect.GROUNDED)) {
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 10, 0, true, false, true));
            }
        }
    }
}
