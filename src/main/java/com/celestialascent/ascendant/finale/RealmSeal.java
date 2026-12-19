package com.celestialascent.ascendant.finale;

import com.celestialascent.ascendant.FirstAscendant;
import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.difficulty.Preset;
import com.celestialascent.zenith.Realm;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * A realm seal of the Last Ascension (spec §2.4; decision G): one of four, each a realm's, orbiting its knight while he
 * charges. A living thing with health that players strike in melee (flying) and with projectiles; no AI, no minion
 * (nothing of a minion's list, death or loot), no gravity, no knockback, no effects, and it shoves no one it passes
 * through. Its type is never saved (a chunk that unloads takes it away) and never summoned, and no portal takes it from
 * its knight's level. It refuses damage from any boss, boss minion, another seal or an ally of its knight, and his own
 * zones pass it by (his isAlly). He keeps the seals he raised ({@link Finale#keepsSeal}); one he keeps no more, or whose
 * knight is gone or dead, is discarded on its next tick. It deals no damage, so no one-shot cap path is needed
 * (decision L).
 */
public class RealmSeal extends LivingEntity {
    /**
     * Its health at tier I, solo, Standard (decision G); {@link #healthFor} scales it by his group, his tier and his
     * preset only. 26: the hardest case (one player, tier V at the default config's x1.8, Finale at x1.25) is 58.5,
     * three of his reference gear's hits (20) a seal, twelve for the four within the charge.
     */
    public static final float SEAL_BASE = 26f;
    /** How far it is drawn, times the client's entity-distance setting: the whole arena, even at that setting's least. */
    private static final double RENDER_DISTANCE = 128;
    /** Its orbit: ORBIT_RADIUS (flat) round its knight, its middle at ORBIT_CHEST of his height, ORBIT_SPEED degrees a tick. */
    public static final double ORBIT_RADIUS = 6, ORBIT_CHEST = 0.6;
    public static final float ORBIT_SPEED = 3f;

    private static final EntityDataAccessor<Byte> REALM = SynchedEntityData.defineId(RealmSeal.class, EntityDataSerializers.BYTE);
    private @Nullable UUID owner;
    private int index;

    public RealmSeal(EntityType<? extends RealmSeal> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return LivingEntity.createLivingAttributes().add(Attributes.MAX_HEALTH, SEAL_BASE).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    /**
     * A seal's health for {@code knight} now (decision G): {@link #SEAL_BASE} times his group's factor (his max health
     * over the max health without the per-player bonus, {@link CelestialBoss#healBase()}), his Ascension tier's health
     * ({@link CelestialBoss#activeTier()}) and his preset's own health ({@link Preset#health}), and nothing else.
     * <p>
     * The seals are a skill check inside the charge's fixed window, not a share of his fight, so his gear scaling and the
     * config's health multipliers stay out. His gear scaling measures a player's offense against him: Celestial Bane
     * counts there, but a seal is no boss (not in {@code #celestialascent:bosses}), so Bane adds nothing to a hit on it,
     * and a Bane player's seals would outgrow what they can deal within the charge. The global {@code healthMultiplier}
     * and his own section's health stretch his fight; on a seal they would make the four unbreakable in the window (an
     * admin's "bosses x3"). Server side.
     */
    public static float healthFor(CelestialBoss knight) {
        double group = knight.healBase() > 0 ? knight.getMaxHealth() / knight.healBase() : 1;
        return (float) (SEAL_BASE * group * knight.activeTier().health() * knight.tuning().preset().health);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(REALM, (byte) 0);
    }

    /** The seal of realm {@code index} (0 Elements to 3 Void) for {@code knight}, with {@code health} as its maximum and its health. */
    public void setUp(FirstAscendant knight, int index, float health) {
        this.owner = knight.getUUID();
        this.index = index;
        entityData.set(REALM, (byte) index);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        setHealth(health);
    }

    public Realm realm() {
        return Realm.byPhase(entityData.get(REALM));
    }

    public @Nullable UUID ownerId() {
        return owner;
    }

    /** Its knight, alive and keeping it, or null. */
    private @Nullable FirstAscendant knight() {
        if (owner == null || !(level() instanceof ServerLevel sl) || !(sl.getEntity(owner) instanceof FirstAscendant k)) return null;
        return k.isAlive() && k.finale().keepsSeal(getUUID()) ? k : null;
    }

    /** Its place on its knight's orbit at its age: a quarter turn from the seal before it. */
    public static Vec3 orbitSpot(Entity knight, int index, int age, double ownHeight) {
        double a = Math.toRadians(age * ORBIT_SPEED + index * 90);
        return knight.position().add(Math.cos(a) * ORBIT_RADIUS, knight.getBbHeight() * ORBIT_CHEST - ownHeight / 2, Math.sin(a) * ORBIT_RADIUS);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || !isAlive()) return;
        FirstAscendant k = knight();
        if (k == null) {
            discard(); // its knight gone, dead, or done with it: no death, nothing dropped
            return;
        }
        Vec3 at = orbitSpot(k, index, tickCount, getBbHeight());
        setPos(at.x, at.y, at.z);
        setDeltaMovement(Vec3.ZERO);
    }

    /**
     * A player's blow or projectile counts; damage from a boss (its knight among them), a boss minion, another seal or an
     * ally of its knight is refused, and so are the ones a seal never meets (a fall, a wall).
     */
    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (level().isClientSide) return false;
        Entity by = src.getEntity();
        if (by instanceof Projectile p && p.getOwner() != null) by = p.getOwner();
        if (by instanceof CelestialBoss || by instanceof BossMinion || by instanceof RealmSeal) return false;
        FirstAscendant k = knight();
        if (k != null && by != null && k.isAlly(by)) return false;
        if (src.is(DamageTypeTags.IS_FALL) || src.is(DamageTypes.IN_WALL)) return false;
        boolean hit = super.hurt(src, amount);
        if (hit && level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.CRIT, getX(), getY() + 0.5, getZ(), 8, 0.3, 0.3, 0.3, 0.1);
        return hit;
    }

    /** It is not knocked away: it keeps its orbit. */
    @Override
    public void knockback(double strength, double x, double z) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    /** It shoves no one it passes through: its orbit runs through players, who keep their footing. */
    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    /**
     * No portal takes it: it stays in its knight's level (as a boss and its minions do), where his count of the seals
     * left finds it.
     */
    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    /**
     * Drawn across the whole arena whatever the client's entity-distance setting: a player on an outer island, or flying
     * at the edge, must see the seals there are to break (a 1-block box alone would cull at 64 times that setting).
     */
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double max = RENDER_DISTANCE * getViewScale();
        return distance < max * max;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    /** A broken seal drops nothing: it has no loot table. */
    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    /** Struck, it rings as amethyst; broken, it shatters as glass. */
    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.GLASS_BREAK;
    }

    @Override
    public Iterable<ItemStack> getArmorSlots() {
        return List.of();
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {}

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
    }
}
