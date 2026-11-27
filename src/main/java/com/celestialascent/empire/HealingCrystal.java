package com.celestialascent.empire;

import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;

/**
 * An Ender Colossus's healing crystal (its {@code healing_crystals}): an end crystal on an end stone pillar whose beam
 * mends the Colossus while it stands. Drawn as vanilla's end crystal, but it is no vanilla one:
 * <ul>
 *   <li>a hit breaks it with a crack of glass and no explosion (a vanilla crystal's blast would tear the arena outside
 *       its record and hurt everyone around), and it sets no fire under itself in The End;</li>
 *   <li>no boss's or boss minion's damage breaks it (the Colossus's own moves, its guards');</li>
 *   <li>it is never saved: the Colossus keeps where its crystals stand and puts them back when it is loaded again, so
 *       none is left behind without it.</li>
 * </ul>
 * Whether it was broken is its removal reason ({@link RemovalReason#KILLED}).
 */
public class HealingCrystal extends EndCrystal {
    public HealingCrystal(EntityType<? extends EndCrystal> type, Level level) {
        super(type, level);
        setShowBottom(false);
    }

    /** As vanilla's, without the fire it lights under itself in The End and without portals. */
    @Override
    public void tick() {
        time++;
        checkInsideBlocks();
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (isInvulnerableTo(src) || isRemoved()) return false;
        Entity by = src.getEntity() instanceof Projectile p && p.getOwner() != null ? p.getOwner() : src.getEntity();
        if (by instanceof CelestialBoss || by instanceof BossMinion) return false;
        if (!level().isClientSide) shatter();
        return true;
    }

    /** Breaks it: a crack of glass and a burst of light, no blast; its Colossus sees it {@link RemovalReason#KILLED}. */
    public void shatter() {
        if (isRemoved()) return;
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1, getZ(), 14, 0.3, 0.4, 0.3, 0.08);
            sl.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1, getZ(), 20, 0.4, 0.5, 0.4, 0.05);
        }
        playSound(SoundEvents.GLASS_BREAK, 1.5f, 0.7f);
        playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 1.5f, 0.6f);
        remove(RemovalReason.KILLED);
    }

    /** /kill and the like break it too, without vanilla's dragon-fight bookkeeping. */
    @Override
    public void kill() {
        shatter();
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
