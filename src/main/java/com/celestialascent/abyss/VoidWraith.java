package com.celestialascent.abyss;

import com.celestialascent.boss.BossKnockback;
import com.celestialascent.boss.CelestialBoss;
import com.celestialascent.boss.EchoCapable;
import com.celestialascent.boss.difficulty.BossTuning;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Void Wraith: a phasing spirit of the Abyss that drains light from those it touches.
 *
 * <p>The Void Sovereign calls its own ({@link VoidSovereign#wraiths}): such a wraith knows its Sovereign (saved), fights
 * at its side (its attacks spare it), dies with it (no loot, no XP) and leaves once it is gone: every
 * {@link #CHECK_TICKS} ticks it looks for its Sovereign, alive and loaded; without it, it leaves at once when the chunks
 * around where the Sovereign was have their entities loaded, else on the {@link #MAX_MISSED}th miss in a row (a chunk
 * unload does not remove the Sovereign through {@code remove()}: trap 11). The wraith of a Sovereign in the Trial's
 * rush drops nothing at all, as its Sovereign ({@link #inRush}, B2b). Wraiths of the Abyss's own spawning have no
 * Sovereign and are as before.
 *
 * <p>A ruin vault's guardian ({@code "Guardian": 1b} in the Abyss citadel's structure NBT, Ruins 2.0) has no Sovereign
 * either: it keeps watch where it was placed (its post, saved), drifting at most {@link #GUARD_LEASH} blocks from it
 * before it turns back, until it has someone to fight.
 *
 * <p>Its Sovereign never has more than {@link VoidSovereign#wraithCap()} (B1 spec §4): an unloaded wraith keeps its slot
 * for {@link VoidSovereign#WRAITH_GRACE} ticks, one removed for good frees it at once ({@link #remove}), and one that
 * comes back from a long unload while the Sovereign already has the cap loaded leaves (a discard, no loot, no XP) at its
 * check.
 *
 * <p>Another boss may own it too ({@link #setBoss}, B3a: the First Ascendant's Void echo, {@link #makeEcho}): it fights
 * for that boss with its damage factor and its row in the per-hit cap, and leaves once it is gone through the same
 * checks as a Sovereign's wraith, without the Sovereign's cap and bookkeeping. As an echo it is tinted, at half health,
 * and discarded when its life runs out (no death, no loot, no XP), all of it saved.
 */
public class VoidWraith extends Vex implements BossKnockback.Ally, EchoCapable {
    /** How often a boss's wraith looks for its owner, and how many misses in a row it waits while the owner's chunks load. */
    public static final int CHECK_TICKS = 20, MAX_MISSED = 5;

    @Nullable
    private UUID sovereign;
    @Nullable
    private BlockPos sovereignPos;
    private int missed;
    private boolean diesWithSovereign;
    /**
     * A wraith of a Sovereign in the Trial's rush (B2b final fix: {@code CelestialBoss.inRush}, read as it joins its
     * Sovereign): it drops nothing, no loot and no XP, as its Sovereign drops nothing. Saved.
     */
    private boolean rush;
    /** A ruin vault's guardian: no Sovereign, it keeps watch at its post (where it was placed). */
    private boolean guardian;
    @Nullable
    private BlockPos post;
    /** How far a guardian drifts from its post before it turns back (blocks), while it has no target. */
    public static final double GUARD_LEASH = 4;
    /** An echo's tint 0xRRGGBB, -1 for no echo ({@link #echoTint}): synced, its renderer draws an echo translucent and tinted. */
    private static final EntityDataAccessor<Integer> ECHO = SynchedEntityData.defineId(VoidWraith.class, EntityDataSerializers.INT);
    /** Ticks left of an echo's life ({@link #makeEcho}). Saved ("EchoTicks"). */
    private int echoTicks;
    /** The path of its owner when that is no Void Sovereign ({@link #setBoss}), else null. Saved ("OwnerType"). */
    @Nullable
    private String ownerPath;

    public VoidWraith(EntityType<? extends Vex> type, Level level) {
        super(type, level);
        this.xpReward = 12;
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.FLYING_SPEED, 0.6).add(Attributes.MOVEMENT_SPEED, 0.6).add(Attributes.FOLLOW_RANGE, 32);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ECHO, -1);
    }

    /**
     * Its melee hit, as vanilla's ({@code Mob.doHurtTarget}): its damage (a boss's wraith's times its owner's damage
     * factor, {@link #bossDamageFactor}), its knockback, the weapon's after-effects; then Darkness.
     * A boss's wraith fights on its owner's side ({@link BossKnockback.Ally}): the hit's own knockback is made safe by the
     * framework's listener, and its knockback on top of the hit (a Knockback weapon) goes through
     * {@link BossKnockback#knockback}, so neither carries a player off an edge of the Abyss into the void. A wild wraith
     * hits and knocks back as vanilla.
     */
    @Override
    public boolean doHurtTarget(Entity target) {
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
        damage *= (float) bossDamageFactor();
        DamageSource src = damageSources().mobAttack(this);
        if (level() instanceof ServerLevel sl) damage = EnchantmentHelper.modifyDamage(sl, getWeaponItem(), target, src, damage);
        boolean hit = target.hurt(src, damage);
        if (!hit) return false;
        float knockback = getKnockback(target, src);
        if (knockback > 0 && target instanceof LivingEntity l) {
            double rx = Mth.sin(getYRot() * Mth.DEG_TO_RAD), rz = -Mth.cos(getYRot() * Mth.DEG_TO_RAD);
            if (fightsForBoss()) BossKnockback.knockback(l, knockback * 0.5, rx, rz);
            else l.knockback(knockback * 0.5, rx, rz);
            setDeltaMovement(getDeltaMovement().multiply(0.6, 1, 0.6));
        }
        if (level() instanceof ServerLevel sl) EnchantmentHelper.doPostAttackEffects(sl, target, src);
        setLastHurtMob(target);
        playAttackSound();
        if (target instanceof LivingEntity l) l.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0), this);
        return true;
    }

    /** A boss's wraith (a Sovereign's or another owner's) fights on its owner's side: its knockback is a boss's, made safe ({@link BossKnockback}). */
    @Override
    public boolean fightsForBoss() {
        return sovereign != null;
    }

    /**
     * The multiplier on its hit (B1 spec §1): a boss's wraith hits with its owner's damage factor
     * ({@code CelestialBoss.damageFactor}: preset, config, gear scaling); while its owner is not loaded or dead (it leaves
     * on its own checks) with the owner type's tuning without gear scaling ({@link #ownerPath()}). A wild one hits as
     * vanilla (1). Server side, as damage is.
     */
    private double bossDamageFactor() {
        if (sovereign == null) return 1.0;
        CelestialBoss o = owner();
        return o != null ? o.damageFactor() : BossTuning.forBoss(ownerPath()).damage();
    }

    /**
     * Despawns far from players as every monster, but never as an echo ({@link #makeEcho}): an echo leaves only when its
     * life runs out or its owner is gone (its checks), as a boss's minion, which never despawns far from players. The
     * Void Sovereign's wraiths and the wild ones are as before. In peaceful an echo still goes, like every monster.
     */
    @Override
    public boolean removeWhenFarAway(double dist) {
        return !isEcho();
    }

    // ---- its Sovereign -------------------------------------------------------------------------

    /** Makes it this Sovereign's wraith (it counts toward the Sovereign's cap from now on). */
    public void setSovereign(VoidSovereign s) {
        sovereign = s.getUUID();
        sovereignPos = s.blockPosition();
        missed = 0;
        rush = s.inRush();
        s.trackWraith(this);
    }

    /**
     * Makes it the wraith of any boss (B3a: the First Ascendant's Void echo). A Void Sovereign takes the Sovereign's own path
     * ({@link #setSovereign}, its cap and bookkeeping); another boss only owns it: its damage factor, its checks, its row in
     * the per-hit cap.
     */
    public void setBoss(CelestialBoss b) {
        if (b instanceof VoidSovereign s) {
            setSovereign(s);
            return;
        }
        sovereign = b.getUUID();
        sovereignPos = b.blockPosition();
        missed = 0;
        rush = b.inRush();
        ownerPath = b.bossId().getPath();
    }

    /** Its owner (a Sovereign or another boss) if alive and loaded here, else null (always for a wild wraith). Server only. */
    @Nullable
    public CelestialBoss owner() {
        if (sovereign == null || !(level() instanceof ServerLevel sl)) return null;
        return sl.getEntity(sovereign) instanceof CelestialBoss b && b.isAlive() ? b : null;
    }

    /** The reference path of the boss it fights for: its owner's; the Void Sovereign's for a Sovereign's (and an old save's). */
    public String ownerPath() {
        return ownerPath != null ? ownerPath : Abyss.VOID_SOVEREIGN.getId().getPath();
    }

    /** Whether it is the wraith of a Sovereign in the Trial's rush: it drops nothing. */
    public boolean inRush() {
        return rush;
    }

    /** The UUID of the Sovereign that called it (or of the boss that owns it, {@link #setBoss}), or null for a wraith of the Abyss's own. */
    @Nullable
    public UUID sovereignId() {
        return sovereign;
    }

    /** Its Sovereign if that is alive and loaded in this level, else null (always for a wild wraith). Server only. */
    @Nullable
    public VoidSovereign sovereign() {
        if (sovereign == null || !(level() instanceof ServerLevel sl)) return null;
        return sl.getEntity(sovereign) instanceof VoidSovereign s && s.isAlive() ? s : null;
    }

    /** Dies with its Sovereign: no loot, no XP. */
    public void dieWithSovereign() {
        diesWithSovereign = true;
        kill();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && sovereign != null && !isDeadOrDying() && !isRemoved() && tickCount % CHECK_TICKS == 0) checkSovereign();
        // An echo whose life runs out is discarded: no death, no loot.
        if (!level().isClientSide && isEcho() && !isRemoved() && !isDeadOrDying() && --echoTicks <= 0) discard();
        // A guardian with no one to fight drifts back to its post (a vex wanders through walls otherwise): beyond its leash it
        // flies straight back at a steady pace, so it never strays far past it.
        if (!level().isClientSide && guardian && post != null && getTarget() == null) {
            net.minecraft.world.phys.Vec3 home = net.minecraft.world.phys.Vec3.atCenterOf(post), to = home.subtract(position());
            if (to.lengthSqr() > GUARD_LEASH * GUARD_LEASH) {
                getMoveControl().setWantedPosition(home.x, home.y, home.z, 0.6);
                setDeltaMovement(to.normalize().scale(0.3));
            }
        }
    }

    /** Whether it is a ruin vault's guardian (it keeps watch at its post, no Sovereign). */
    public boolean isGuardian() {
        return guardian;
    }

    /** Its post as a guardian, or null. */
    @Nullable
    public BlockPos post() {
        return post;
    }

    private void checkSovereign() {
        ServerLevel sl = (ServerLevel) level();
        VoidSovereign s = sovereign();
        if (s != null) {
            sovereignPos = s.blockPosition();
            missed = 0;
            // Counts toward its cap again after a time in an unloaded chunk; a wraith the Sovereign had forgotten (a long
            // unload) and replaced leaves instead of going over the cap (no loot, no XP: a discard).
            if (!s.reportWraith(this)) {
                sl.sendParticles(net.minecraft.core.particles.ParticleTypes.SCULK_SOUL, getX(), getY() + 0.5, getZ(), 8, 0.3, 0.3, 0.3, 0.05);
                playSound(net.minecraft.sounds.SoundEvents.VEX_DEATH, 0.3f, 0.6f);
                discard();
            }
            return;
        }
        CelestialBoss o = owner();
        if (o != null) { // another boss's wraith: its owner's spot kept for the next check, no Sovereign bookkeeping
            sovereignPos = o.blockPosition();
            missed = 0;
            return;
        }
        if (sovereignPos == null || entitiesLoadedAround(sl, sovereignPos) || ++missed >= MAX_MISSED) discard();
    }

    /** Removed for good (killed, discarded): its Sovereign frees its slot at once. An unload keeps it (a grace, {@link VoidSovereign#WRAITH_GRACE}). */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && sovereign != null && reason.shouldDestroy()) {
            VoidSovereign s = sovereign();
            if (s != null) s.untrackWraith(this);
        }
        super.remove(reason);
    }

    private static boolean entitiesLoadedAround(ServerLevel sl, BlockPos pos) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!sl.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(cx + dx, cz + dz))) return false;
            }
        }
        return true;
    }

    /** Dying with its Sovereign credits no one with its kill (no kill stat, score or trigger), as a boss's guards. */
    @Override
    public LivingEntity getKillCredit() {
        return diesWithSovereign ? null : super.getKillCredit();
    }

    @Override
    protected boolean shouldDropLoot() {
        return !diesWithSovereign && !rush && !isEcho() && super.shouldDropLoot();
    }

    @Override
    public boolean shouldDropExperience() {
        return !diesWithSovereign && !rush && !isEcho() && super.shouldDropExperience();
    }

    // ---- an echo (B3a decision E10) --------------------------------------------------------------

    @Override
    public int echoTint() {
        return entityData.get(ECHO);
    }

    @Override
    public void makeEcho(int tint, int lifetime) {
        entityData.set(ECHO, tint & 0xFFFFFF);
        echoTicks = lifetime;
        EchoCapable.halve(this);
    }

    @Override
    public int echoTicksLeft() {
        return isEcho() ? echoTicks : 0;
    }

    @Override
    public void setEchoTicksLeft(int ticks) {
        echoTicks = ticks;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (sovereign != null) tag.putUUID("Sovereign", sovereign);
        if (sovereignPos != null) tag.put("SovereignPos", NbtUtils.writeBlockPos(sovereignPos));
        if (rush) tag.putBoolean("Rush", true);
        if (guardian) {
            tag.putBoolean("Guardian", true);
            if (post != null) tag.put("GuardPos", NbtUtils.writeBlockPos(post));
        }
        if (ownerPath != null) tag.putString("OwnerType", ownerPath);
        if (isEcho()) {
            tag.putInt("Echo", echoTint());
            tag.putInt("EchoTicks", echoTicks);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        sovereign = tag.hasUUID("Sovereign") ? tag.getUUID("Sovereign") : null;
        sovereignPos = NbtUtils.readBlockPos(tag, "SovereignPos").orElse(null);
        rush = tag.getBoolean("Rush");
        ownerPath = tag.contains("OwnerType", Tag.TAG_STRING) ? tag.getString("OwnerType") : null;
        entityData.set(ECHO, tag.contains("Echo", Tag.TAG_INT) ? tag.getInt("Echo") : -1);
        echoTicks = tag.getInt("EchoTicks");
        guardian = tag.getBoolean("Guardian");
        if (guardian) {
            // Placed by a structure, its position is set before this runs: its post is where it stands now.
            post = NbtUtils.readBlockPos(tag, "GuardPos").orElse(blockPosition());
            setBoundOrigin(post);
        }
    }
}
