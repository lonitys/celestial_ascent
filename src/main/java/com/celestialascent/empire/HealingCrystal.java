package com.celestialascent.empire;

import com.celestialascent.boss.BossMinion;
import com.celestialascent.boss.CelestialBoss;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * An Ender Colossus's healing crystal (its {@code healing_crystals}): a crystal on an end stone pillar whose beam mends
 * the Colossus while it stands. It looks like vanilla's end crystal (client.HealingCrystalRenderer draws vanilla's
 * model, without the bottom), but it is no end crystal:
 * <ul>
 *   <li>no living ender dragon can draw on it: a dragon heals from the nearest {@code EndCrystal} within 32 blocks, and
 *       this is none;</li>
 *   <li>a hit breaks it with a crack of glass and no explosion (a vanilla crystal's blast would tear the arena outside
 *       its record and hurt everyone around), and it sets no fire under itself in The End;</li>
 *   <li>no boss's or boss minion's damage breaks it (the Colossus's own moves, its guards');</li>
 *   <li>it is never saved: the Colossus keeps where its crystals stand and puts them back when it is loaded again, so
 *       none is left behind without it;</li>
 *   <li>it knows its Colossus (not saved: it is never saved itself), and every {@link #OWNER_CHECK_TICKS} ticks it
 *       leaves unless that Colossus is alive and loaded in its level: a chunk unload never calls the Colossus's
 *       {@code remove()}, so a crystal whose chunk stays loaded while the Colossus's unloads goes on its own. As
 *       {@code BossMinion}'s check: one that misses its owner leaves at once when the chunks around where the owner was
 *       have their entities loaded, else on the {@link BossMinion#MAX_MISSED_CHECKS}th miss in a row.</li>
 * </ul>
 * Whether it was broken is its removal reason ({@link RemovalReason#KILLED}).
 */
public class HealingCrystal extends Entity {
    private static final EntityDataAccessor<Optional<BlockPos>> BEAM_TARGET =
            SynchedEntityData.defineId(HealingCrystal.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
    /** Ticks between the checks that its Colossus is alive and loaded. */
    public static final int OWNER_CHECK_TICKS = 20;

    /** Ticks it has existed (from a random start, as vanilla's): its spin and bob on the client. */
    public int time;
    /** Its Colossus, where that was last seen, and checks in a row that missed it (server; not saved). */
    @Nullable
    private UUID owner;
    @Nullable
    private BlockPos ownerPos;
    private int ownerMissed;

    public HealingCrystal(EntityType<? extends HealingCrystal> type, Level level) {
        super(type, level);
        this.blocksBuilding = true;
        this.time = this.random.nextInt(100000);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(BEAM_TARGET, Optional.empty());
    }

    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.NONE;
    }

    /** Makes it this Colossus's crystal: it stays while the Colossus is alive and loaded. */
    public void setOwner(Entity colossus) {
        owner = colossus.getUUID();
        ownerPos = colossus.blockPosition().immutable();
        ownerMissed = 0;
    }

    /** Its Colossus's UUID, or null. */
    @Nullable
    public UUID owner() {
        return owner;
    }

    /** As vanilla's, without the fire it lights under itself in The End and without portals; and its owner check. */
    @Override
    public void tick() {
        time++;
        checkInsideBlocks();
        if (owner != null && level() instanceof ServerLevel sl && tickCount % OWNER_CHECK_TICKS == 0) checkOwner(sl);
    }

    /**
     * Its Colossus alive and loaded keeps it; one there but dead or dying (its death broke the crystals already) or
     * gone takes it away: at once if the 3x3 chunks around where the Colossus was have their entities loaded (it is gone,
     * not just still loading), else on the {@link BossMinion#MAX_MISSED_CHECKS}th miss in a row.
     */
    private void checkOwner(ServerLevel sl) {
        Entity e = sl.getEntity(owner);
        if (e != null && !e.isRemoved()) {
            if (e.isAlive()) {
                ownerPos = e.blockPosition().immutable();
                ownerMissed = 0;
            } else {
                discard();
            }
            return;
        }
        if (ownerPos == null || EnderColossus.entitiesLoadedAround(sl, ownerPos) || ++ownerMissed >= BossMinion.MAX_MISSED_CHECKS) {
            discard();
        }
    }

    @Override
    public boolean isPickable() {
        return true;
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

    /** /kill and the like break it too. */
    @Override
    public void kill() {
        shatter();
    }

    /** Where its beam points (the Colossus's chest), or null; synced, the renderer draws it. */
    public void setBeamTarget(@Nullable BlockPos target) {
        entityData.set(BEAM_TARGET, Optional.ofNullable(target));
    }

    @Nullable
    public BlockPos getBeamTarget() {
        return entityData.get(BEAM_TARGET).orElse(null);
    }

    /** Drawn from as far as vanilla's: its beam reaches farther than its body. */
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return super.shouldRenderAtSqrDistance(distance) || getBeamTarget() != null;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
