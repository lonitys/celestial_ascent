package com.celestialascent.boss;

import com.celestialascent.core.CAReg;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A boss attack's telegraph: a flat decal on the ground that fills up over its life and is full on its last tick,
 * the tick the hit lands. Spawn it with {@link com.celestialascent.core.Fx#warn}. It has no hitbox, never moves, is
 * never saved and removes itself after {@link #life()} ticks. Drawn by client/WarningZoneRenderer in the boss's
 * accent colour; it spawns no particles.
 *
 * <p>Both sides count the age themselves (smooth, no packet per tick); a client that starts tracking the zone late
 * gets the server's age in the spawn packet.
 */
public class WarningZone extends Entity {
    /**
     * The zone's outline, in zone space where +z is its direction. {@code size} is always a half measure, so it
     * matches the hit check: a radius, a half side, a half width or a half angle.
     * <ul>
     *   <li>CIRCLE: radius {@code size}.</li>
     *   <li>RING: outer radius {@code size}; {@code length} is the inner radius, the safe hole.</li>
     *   <li>LINE: from the position along the direction, {@code length} long and {@code size} wide on each side.</li>
     *   <li>CONE: from its apex at the position along the direction, reaching {@code length}, with the half opening
     *       angle {@code size} in degrees (at most 90).</li>
     *   <li>SQUARE: half side {@code size}, turned with the direction.</li>
     * </ul>
     */
    public enum Shape { CIRCLE, RING, LINE, CONE, SQUARE }

    /** Farthest a zone is drawn, in blocks (scaled by the entity distance setting). */
    private static final double RENDER_DISTANCE = 96;

    private static final EntityDataAccessor<Byte> DATA_SHAPE = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> DATA_SIZE = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_LENGTH = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_YAW = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_LIFE = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_COLOR = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.INT);

    /** Ticks lived. */
    private int age;

    public WarningZone(EntityType<? extends WarningZone> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /**
     * A zone ready to be added to the level; see {@link Shape} for what size and length mean.
     *
     * @throws IllegalArgumentException for a zone that could never show: life under 1 tick, no size, a line or cone
     *                                  without length, a cone wider than 90 degrees, a ring without width
     */
    public WarningZone(Level level, Shape shape, Vec3 pos, float yaw, float size, float length, int life, int color) {
        this(CAReg.WARNING_ZONE.get(), level);
        if (life < 1) throw new IllegalArgumentException("warning zone life must be at least 1 tick, was " + life);
        if (!(size > 0)) throw new IllegalArgumentException("warning zone size must be positive, was " + size);
        switch (shape) {
            case LINE -> require(length > 0, "a line needs a length, was " + length);
            case CONE -> {
                require(length > 0, "a cone needs a reach, was " + length);
                require(size <= 90, "a cone's half angle is at most 90 degrees, was " + size);
            }
            case RING -> require(length >= 0 && length < size, "a ring's inner radius lies in [0, " + size + "), was " + length);
            default -> {}
        }
        setPos(pos);
        entityData.set(DATA_SHAPE, (byte) shape.ordinal());
        entityData.set(DATA_SIZE, size);
        entityData.set(DATA_LENGTH, length);
        entityData.set(DATA_YAW, yaw);
        entityData.set(DATA_LIFE, life);
        entityData.set(DATA_COLOR, color & 0xFFFFFF);
    }

    private static void require(boolean ok, String what) {
        if (!ok) throw new IllegalArgumentException("warning zone: " + what);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SHAPE, (byte) 0);
        builder.define(DATA_SIZE, 1f);
        builder.define(DATA_LENGTH, 0f);
        builder.define(DATA_YAW, 0f);
        builder.define(DATA_LIFE, 20);
        builder.define(DATA_COLOR, 0xFFFFFF);
    }

    public Shape shape() {
        Shape[] all = Shape.values();
        return all[Mth.clamp(entityData.get(DATA_SHAPE), 0, all.length - 1)];
    }

    public float size() { return entityData.get(DATA_SIZE); }
    public float length() { return entityData.get(DATA_LENGTH); }
    /** Direction of the zone in degrees, like an entity's yaw (0 = south, +z). */
    public float yaw() { return entityData.get(DATA_YAW); }
    public int life() { return entityData.get(DATA_LIFE); }
    /** 0xRRGGBB. */
    public int color() { return entityData.get(DATA_COLOR); }
    public int age() { return age; }

    /** How full the zone is, from 0 when spawned to 1 on its last tick, smooth between ticks. */
    public float fill(float partialTick) {
        return Mth.clamp((age + partialTick) / life(), 0f, 1f);
    }

    @Override
    public void tick() {
        age++;
        if (!level().isClientSide && age >= life()) discard();
    }

    // ------------------------------------------------------------------ spawn packet: carries the age

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity serverEntity) {
        return new ClientboundAddEntityPacket(this, serverEntity, age);
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        age = packet.getData();
    }

    // ------------------------------------------------------------------ rendering bounds

    /** Farthest horizontal distance of the outline from the zone's position, in blocks. */
    public float reach() {
        return switch (shape()) {
            case CIRCLE, RING -> size();
            case SQUARE -> size() * Mth.SQRT_OF_TWO;
            case LINE -> (float) Math.hypot(length(), size());
            case CONE -> length();
        };
    }

    /** The decal reaches well past the (empty) hitbox: cull by the whole outline. */
    @Override
    public AABB getBoundingBoxForCulling() {
        double r = reach() + 1;
        return new AABB(getX() - r, getY() - 0.5, getZ() - r, getX() + r, getY() + 0.5, getZ() + r);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double max = RENDER_DISTANCE * getViewScale();
        return distance < max * max;
    }

    // ------------------------------------------------------------------ not a real thing in the world

    /** Never written to disk: a telegraph must not come back with a reloaded chunk (the type is noSave too). */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }
}
