package com.celestialascent.abyss;

import com.celestialascent.armor.ArmorAbility;
import com.celestialascent.armor.PlayerStamps;
import com.celestialascent.core.Travel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Void set: void dash on the ability key (brief invulnerability), immunity to wither and darkness,
 * and the void cannot claim you: falling out of the world returns you to your last footing.
 */
public class VoidAbilities implements ArmorAbility {
    public static final int DASH_COOLDOWN = 80;
    /** Ticks the dash makes the wearer invulnerable. */
    public static final int DASH_INVULNERABLE = 12;
    /** The dash's cooldown never goes below this: above its invulnerable ticks. */
    public static final int DASH_FLOOR = DASH_INVULNERABLE + 1;

    /** The dash's cooldown at a set stage: a fifth less a stage, rounded, at least {@link #DASH_FLOOR} (80, 64, 51, 41, 33). */
    public static int dashCooldown(int setStage) {
        return com.celestialascent.evolution.StageValues.recast(DASH_COOLDOWN, DASH_FLOOR, setStage);
    }
    /** Each wearer's last dash: its cooldown, and its {@link #DASH_INVULNERABLE} invulnerable ticks from then. */
    private final PlayerStamps lastDash = new PlayerStamps();
    /** Where each wearer last stood, and in which level: a footing is the way back only in its own level. */
    private final Map<UUID, Footing> lastFooting = new HashMap<>();

    private record Footing(ResourceKey<Level> level, BlockPos pos) {}

    @Override
    public void tick(ServerPlayer p) {
        if (p.hasEffect(MobEffects.WITHER)) p.removeEffect(MobEffects.WITHER);
        if (p.hasEffect(MobEffects.DARKNESS)) p.removeEffect(MobEffects.DARKNESS);
        if (p.onGround()) lastFooting.put(p.getUUID(), new Footing(p.level().dimension(), p.blockPosition()));
        boolean intoVoid = p.getY() < p.level().getMinBuildHeight() - 8;
        // In the Fallen Stars the void is the way into the Abyss, so it is left alone there.
        if (intoVoid && p.level().dimension() != Travel.FALLEN_STARS) {
            BlockPos back = rescueSpot(p);
            if (back == null) return;
            p.teleportTo(back.getX() + 0.5, back.getY() + 1, back.getZ() + 0.5);
            p.resetFallDistance();
            p.setDeltaMovement(Vec3.ZERO);
            p.serverLevel().playSound(null, back, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 0.5f);
        }
    }

    /**
     * Where the void rescue puts a wearer back: its last footing if it stood in this level; with none here, the shared
     * spawn position, but only in the overworld, whose spawn it is; else nowhere, and the void claims the wearer as it would
     * anyone. A footing (or the spawn) of another level lies over this level's void, and the rescue would loop until the
     * void's damage killed the wearer. One footing per wearer, with its level: the last ground it stood on anywhere. So in a
     * level where it has no footing (but the overworld, with its spawn) there is no rescue: an Ascendant wearer, immune to the
     * void's damage, flies back up.
     */
    private BlockPos rescueSpot(ServerPlayer p) {
        Footing f = lastFooting.get(p.getUUID());
        if (f != null && f.level() == p.level().dimension()) return f.pos();
        return p.level().dimension() == Level.OVERWORLD ? p.level().getSharedSpawnPos() : null;
    }

    @Override
    public void onKey(ServerPlayer p, int key) {
        if (key != 0) return;
        long now = p.level().getGameTime();
        int stage = com.celestialascent.armor.ArmorStages.setStage(p);
        if (!lastDash.ready(p, now, dashCooldown(stage))) return;
        lastDash.stamp(p, now);
        Vec3 look = p.getLookAngle();
        p.setDeltaMovement(look.x * 2.4, Math.max(0.2, look.y * 1.4), look.z * 2.4);
        p.hurtMarked = true;
        p.resetFallDistance();
        p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 1, p.getZ(), 40, 0.4, 0.8, 0.4, 0.2);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.8f, 1.6f);
        if (stage >= 3) {
            // Set stage III: the dash tears through the monsters it passes.
            java.util.Set<UUID> hit = new java.util.HashSet<>();
            for (int t = 1; t <= 8; t++) {
                com.celestialascent.core.Scheduler.later(p.serverLevel(), t, () -> {
                    if (!p.isAlive()) return;
                    for (var e : p.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(1.2),
                            e -> e != p && e instanceof net.minecraft.world.entity.monster.Enemy && hit.add(e.getUUID()))) {
                        e.hurt(p.damageSources().playerAttack(p), 5);
                        p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY() + 1, e.getZ(), 20, 0.3, 0.5, 0.3, 0.2);
                    }
                });
            }
        }
    }

    /**
     * Invulnerable for a moment after the dash, as vanilla's invulnerability is: to everything but what bypasses it
     * (falling out of the world, {@code /kill}) and a creative player's hits. Never from a dash stamp of a later clock
     * (another world's).
     */
    @Override
    public boolean invulnerableTo(ServerPlayer p, DamageSource source) {
        return lastDash.within(p, p.level().getGameTime(), DASH_INVULNERABLE)
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !source.isCreativePlayer();
    }

    /** The Void 2-piece (spec §2.1): immune to Darkness (removed each tick, as the full set does). */
    public static class TwoPiece implements ArmorAbility {
        @Override
        public void tick(ServerPlayer p) {
            if (p.hasEffect(MobEffects.DARKNESS)) p.removeEffect(MobEffects.DARKNESS);
        }
    }
}
