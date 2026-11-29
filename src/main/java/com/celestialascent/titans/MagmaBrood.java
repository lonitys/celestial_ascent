package com.celestialascent.titans;

import com.celestialascent.boss.BossMinion;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;

/**
 * Magma Brood: the Magma Titan's minion, a knee-high lava beetle. A domed shell of the titan's cracked basalt with lava
 * glowing in its seams, a horned head with burning eyes, mandibles it snaps shut. About 0.6 blocks tall, 26 health; its
 * bite hits for 5 and sears ({@link #SEAR_TICKS} ticks of Weakness I: blows struck back are weaker). It never burns: fire,
 * lava and the titan's magma cannot hurt it (its type is fire immune), and it walks over magma as over stone. It sets
 * nothing alight either.
 */
public class MagmaBrood extends BossMinion {
    /** Ticks of Weakness its bite leaves. */
    public static final int SEAR_TICKS = 60;

    public MagmaBrood(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        // Magma blocks and fire are nothing to it (it is fire immune): it paths over the titan's cracks and streams.
        setPathfindingMalus(PathType.DAMAGE_FIRE, 0f);
        setPathfindingMalus(PathType.DANGER_FIRE, 0f);
    }

    public static AttributeSupplier.Builder attributes() {
        return minionAttributes(26, 5, 0.27, 8)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(Attributes.ATTACK_KNOCKBACK, 0.3)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void onHit(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, SEAR_TICKS, 0), this);
    }

    @Override
    protected SoundEvent spawnSound() {
        return SoundEvents.LAVA_POP;
    }

    @Override
    protected SoundEvent swingSound() {
        return SoundEvents.EVOKER_FANGS_ATTACK;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.SILVERFISH_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return SoundEvents.MAGMA_CUBE_HURT_SMALL;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.MAGMA_CUBE_DEATH_SMALL;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.SILVERFISH_STEP, 0.4f, 0.6f + random.nextFloat() * 0.2f);
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }

    @Override
    public float getVoicePitch() {
        return 0.55f + random.nextFloat() * 0.1f;
    }
}
