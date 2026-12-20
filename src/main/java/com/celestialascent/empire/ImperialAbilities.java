package com.celestialascent.empire;

import com.celestialascent.CelestialAscent;
import com.celestialascent.armor.ArmorAbility;
import com.celestialascent.armor.ArmorSets;
import com.celestialascent.armor.PlayerFx;
import com.celestialascent.armor.SetId;
import com.celestialascent.core.Fx2;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Imperial set: ender blink on the ability key. Range and cooldown improve with the set stage
 * (12/16/20/24/28 blocks; 5, 4, 3.2, 2.55, 2.05 s); at stage III the arrival sends out a shockwave. At set stage IV a
 * blink leaves an Afterimage; at V the G key calls two allied sentinels (Imperial Command), every 90 s.
 */
@EventBusSubscriber(modid = CelestialAscent.MODID)
public class ImperialAbilities implements ArmorAbility {
    public static final double RANGE = 12;
    public static final int COOLDOWN = 100;
    /** The blink's cooldown never goes below this (ticks). */
    public static final int COOLDOWN_FLOOR = 20;
    /** Imperial Command's cooldown (ticks): 90 s. */
    public static final int COMMAND_COOLDOWN = 1800;
    private static final Map<UUID, Long> LAST_COMMAND = new HashMap<>();

    /** The blink's range at a set stage: 4 blocks more a stage (spec §2.3: ranges keep growing evenly). */
    public static double range(int setStage) {
        return RANGE + 4 * Math.max(0, setStage - 1);
    }

    /** The blink's cooldown at a set stage: a fifth less a stage, rounded, at least {@link #COOLDOWN_FLOOR} (100, 80, 64, 51, 41). */
    public static int cooldown(int setStage) {
        return com.celestialascent.evolution.StageValues.recast(COOLDOWN, COOLDOWN_FLOOR, setStage);
    }
    private final Map<UUID, Long> lastBlink = new HashMap<>();

    @Override
    public void onKey(ServerPlayer p, int key) {
        if (key == 1) {
            command(p);
            return;
        }
        if (key != 0) return;
        long now = p.level().getGameTime();
        int stage = com.celestialascent.armor.ArmorStages.setStage(p);
        if (now - lastBlink.getOrDefault(p.getUUID(), -1000L) < cooldown(stage)) return;
        Vec3 target = blinkTarget(p, range(stage));
        if (target == null) return;
        lastBlink.put(p.getUUID(), now);
        // Set stage IV of a worn Imperial set: the blink leaves an Ender image where it started (never an Ascendant wearer's).
        if (stage >= 4 && ArmorSets.fullSet(p) == SetId.IMPERIAL) Afterimage.leave(p);
        var level = p.serverLevel();
        level.sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 40, 0.4, 0.8, 0.4, 0.4);
        p.teleportTo(target.x, target.y, target.z);
        p.resetFallDistance();
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, target.x, target.y + 1, target.z, 40, 0.4, 0.8, 0.4, 0.1);
        level.playSound(null, BlockPos.containing(target), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 1.3f);
        if (stage >= 3) {
            // Arrival shockwave: nearby monsters are thrown back.
            level.sendParticles(ParticleTypes.DRAGON_BREATH, target.x, target.y + 0.3, target.z, 60, 1.5, 0.2, 1.5, 0.02);
            for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(3),
                    e -> e != p && e instanceof net.minecraft.world.entity.monster.Enemy)) {
                e.hurt(p.damageSources().playerAttack(p), 6);
                Vec3 away = e.position().subtract(target).normalize();
                e.push(away.x * 1.2, 0.4, away.z * 1.2);
            }
        }
    }

    /** Imperial Command: G at set stage V of a worn Imperial set calls two allied sentinels beside the player, every 90 s. */
    private static void command(ServerPlayer p) {
        if (ArmorSets.fullSet(p) != SetId.IMPERIAL || com.celestialascent.armor.ArmorStages.setStage(p) < 5) return;
        long now = p.level().getGameTime();
        if (now - LAST_COMMAND.getOrDefault(p.getUUID(), -100_000L) < COMMAND_COOLDOWN) return;
        LAST_COMMAND.put(p.getUUID(), now);
        Vec3 side = Vec3.directionFromRotation(0, p.getYRot() + 90).scale(1.6);
        for (Vec3 at : new Vec3[]{p.position().add(side), p.position().subtract(side)}) {
            AlliedSentinel s = Empire.ALLIED_SENTINEL.get().create(p.serverLevel());
            if (s == null) continue;
            s.setUp(p);
            Vec3 spot = p.level().noCollision(s, s.getType().getDimensions().makeBoundingBox(at)) ? at : p.position();
            s.moveTo(spot.x, spot.y, spot.z, p.getYRot(), 0);
            p.serverLevel().addFreshEntity(s);
            PlayerFx.send(p, Fx2.volume(spot, 0.6, AlliedSentinel.HEIGHT + 0.4, 20).material(Fx2.Material.NEBULA).color(Afterimage.COLOR));
        }
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 0.7f);
    }

    /** A player who logs out takes its sentinels and images with it (they also check for their owner every tick). */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        AABB around = p.getBoundingBox().inflate(64);
        for (AlliedSentinel s : p.serverLevel().getEntitiesOfClass(AlliedSentinel.class, around, s -> p.getUUID().equals(s.allyOwner()))) s.discard();
        for (Afterimage a : p.serverLevel().getEntitiesOfClass(Afterimage.class, around, a -> p.getUUID().equals(a.allyOwner()))) a.discard();
    }

    /** Furthest safe spot along the look direction, stopping before solid blocks. */
    static Vec3 blinkTarget(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(range));
        BlockHitResult hit = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 stop = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().subtract(p.getLookAngle().scale(0.6)) : end;
        Vec3 feet = stop.subtract(0, p.getEyeHeight(), 0);
        for (int i = 0; i < 3; i++) {
            if (p.level().noCollision(p, p.getBoundingBox().move(feet.subtract(p.position())))) return feet;
            feet = feet.add(0, 1, 0);
        }
        return null;
    }
}
