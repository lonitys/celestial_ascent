package com.celestialascent.boss;

import com.celestialascent.boss.Telegraph.Shape;
import com.celestialascent.core.CAReg;
import com.celestialascent.core.FxClock;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;

/**
 * A boss attack's telegraph: the {@link Telegraph} drawn as a flat decal on the ground that fills up over its life
 * and is full on its last tick, the tick the hit lands. Spawn it with {@link CelestialBoss#telegraph} (owned by the
 * attack) or {@link com.celestialascent.core.Fx#warn}. A {@link Telegraph#steady() steady} zone shows its whole area
 * at once instead (lingering hazards), and a {@link Telegraph#moving() moving} one does so at full strength for its
 * whole short life, handing over to the next step of its sweep ({@link #handedOver()}). It has no hitbox, never
 * moves, is never saved and removes itself after {@link #life()} ticks. Drawn by client/WarningZoneRenderer in the
 * boss's accent colour; it spawns no particles.
 *
 * <p>Both sides count the age themselves (smooth, no packet per tick); a client that starts tracking the zone late
 * gets the server's age in the spawn packet. The client counts it on {@link FxClock#CLIENT}, the clock the real effects
 * (Fx 2.0) run on, so a wave's foot and its zone's fill front stay in step.
 */
public class WarningZone extends Entity {
    /** Farthest a zone is drawn, in blocks (scaled by the entity distance setting). */
    private static final double RENDER_DISTANCE = 96;
    /** The client samples the ground under a big zone again this often (arena edits), staggered by entity id. */
    private static final int GROUND_REFRESH_TICKS = 10;

    private static final EntityDataAccessor<Byte> DATA_SHAPE = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> DATA_SIZE = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_LENGTH = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_YAW = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_LIFE = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_COLOR = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_STEADY = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_MOVING = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_BORN = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.INT);
    /** Drawn over the gaps too ({@link #isThroughGaps}). Defined last, so the ids before it stay as they were. */
    private static final EntityDataAccessor<Boolean> DATA_THROUGH_GAPS = SynchedEntityData.defineId(WarningZone.class, EntityDataSerializers.BOOLEAN);
    /** How far (blocks) the next step of a sweep may lie from a moving zone, horizontally and vertically, to take over. */
    private static final double HANDOVER_DISTANCE = 8, HANDOVER_HEIGHT = 4;

    /** Server: ticks lived. */
    private int age;
    /**
     * Client: the {@link FxClock#CLIENT} tick it was born on (its age counts on that clock, as the effects' do). Not the
     * synced {@link #born()} (server game time), which a moving zone's handover compares.
     */
    private transient long clientBorn;
    /** Client only: the ground the renderer lays a big zone on ({@link #ground()}); never used on the server. */
    private transient ZoneGround ground;
    /** Client only: a small zone's lift onto snow or carpet at its origin ({@link #originLift()}), and when it was looked up. */
    private transient float originLift;
    private transient int liftSampledAge;
    private transient boolean liftSampled;
    /** A newer step of this moving zone's sweep took over ({@link #handedOver()}). */
    private transient boolean handedOver;

    public WarningZone(EntityType<? extends WarningZone> type, Level level) {
        super(type, level);
        noPhysics = true;
        clientBorn = FxClock.CLIENT.ticks();
    }

    /**
     * A zone ready to be added to the level. Strict: {@link com.celestialascent.core.Fx#warn} is the forgiving way in.
     *
     * @throws IllegalArgumentException for a zone that cannot be shown ({@link Telegraph#problem}) or a line or cone
     *                                  without a direction
     */
    public WarningZone(Level level, Telegraph t, int life, int color) {
        this(CAReg.WARNING_ZONE.get(), level);
        String problem = t.problem(life);
        if (problem != null) throw new IllegalArgumentException("warning zone " + t + ", life " + life + ": " + problem);
        if (t.needsDirection()) throw new IllegalArgumentException("warning zone " + t + ": a line or cone needs a horizontal direction");
        setPos(t.origin());
        entityData.set(DATA_SHAPE, (byte) t.shape().ordinal());
        entityData.set(DATA_SIZE, t.size());
        entityData.set(DATA_LENGTH, t.length());
        entityData.set(DATA_YAW, t.yaw());
        entityData.set(DATA_LIFE, life);
        entityData.set(DATA_COLOR, color & 0xFFFFFF);
        entityData.set(DATA_STEADY, t.isSteady());
        entityData.set(DATA_MOVING, t.isMoving());
        entityData.set(DATA_BORN, (int) level.getGameTime());
        entityData.set(DATA_THROUGH_GAPS, t.isThroughGaps());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SHAPE, (byte) 0);
        builder.define(DATA_SIZE, 1f);
        builder.define(DATA_LENGTH, 0f);
        builder.define(DATA_YAW, 0f);
        builder.define(DATA_LIFE, 20);
        builder.define(DATA_COLOR, 0xFFFFFF);
        builder.define(DATA_STEADY, false);
        builder.define(DATA_MOVING, false);
        builder.define(DATA_BORN, 0);
        builder.define(DATA_THROUGH_GAPS, false);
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
    /** A lingering hazard: the whole area shows at once, without fill or flash. */
    public boolean isSteady() { return entityData.get(DATA_STEADY); }
    /**
     * Ticks lived: the server counts them, the client reads them off {@link FxClock#CLIENT} (from {@link #clientBorn}).
     * Not {@link #born()}, the server's game time it was made on, which only orders the steps of a sweep.
     */
    public int age() {
        return level().isClientSide ? (int) (FxClock.CLIENT.ticks() - clientBorn) : age;
    }
    /** One step of a sweep ({@link Telegraph#moving()}): steady, at full strength from its first tick to its last. */
    public boolean isMoving() { return entityData.get(DATA_MOVING); }
    /** The server's game time it was made on (its low 32 bits; compare by subtracting), the same on the client. */
    public int born() { return entityData.get(DATA_BORN); }
    /**
     * Drawn over the gaps in the ground too ({@link Telegraph#throughGaps()}): a big zone's columns with no ground within
     * its reach below are drawn flat at its own height (client/WarningZoneRenderer), so it is seen from under them. Synced
     * with the rest of its data; false for every zone made without it.
     */
    public boolean isThroughGaps() { return entityData.get(DATA_THROUGH_GAPS); }

    /**
     * Whether this zone takes over from {@code older} as the next step of its sweep: both moving, the same shape and
     * colour, this one's origin within {@value #HANDOVER_DISTANCE} blocks (and {@value #HANDOVER_HEIGHT} up or down) of
     * the older one's, and made in the older one's last tick or later ({@link #born()}, server ticks, so packet timing
     * changes nothing). Zones made on the same tick (parts of one step) and a zone made earlier in the older one's life
     * do not.
     */
    public boolean takesOverFrom(WarningZone older) {
        int since = born() - older.born();
        return older != this && isMoving() && older.isMoving() && since > 0 && since >= older.life() - 1
                && shape() == older.shape() && color() == older.color()
                && Math.abs(getY() - older.getY()) <= HANDOVER_HEIGHT
                && Mth.lengthSquared(getX() - older.getX(), getZ() - older.getZ()) <= HANDOVER_DISTANCE * HANDOVER_DISTANCE;
    }

    /**
     * Whether a newer zone took over from this moving one ({@link #takesOverFrom}): the renderer then no longer draws it,
     * so consecutive steps of a sweep that overlap by a tick never show twice. Once true it stays true. Meant for the
     * client (the renderer asks every frame until a newer zone comes); it answers the same on the server.
     */
    public boolean handedOver() {
        if (handedOver || !isMoving()) return handedOver;
        AABB near = new AABB(getX() - HANDOVER_DISTANCE, getY() - HANDOVER_HEIGHT, getZ() - HANDOVER_DISTANCE,
                getX() + HANDOVER_DISTANCE, getY() + HANDOVER_HEIGHT, getZ() + HANDOVER_DISTANCE);
        for (WarningZone z : level().getEntitiesOfClass(WarningZone.class, near)) {
            if (z.takesOverFrom(this)) return handedOver = true;
        }
        return false;
    }

    /** The area this zone shows, at its position. */
    public Telegraph telegraph() {
        return new Telegraph(shape(), position(), yaw(), size(), length(), isSteady(), isMoving(), isThroughGaps());
    }

    /** How full the zone is, from 0 when spawned to 1 on its last tick, smooth between ticks (steady zones: 1). */
    public float fill(float partialTick) {
        return isSteady() ? 1f : Mth.clamp((age() + partialTick) / life(), 0f, 1f);
    }

    @Override
    public void tick() {
        if (level().isClientSide) return; // the client's age is the shared clock's
        age++;
        if (age >= life()) discard();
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
        clientBorn = FxClock.CLIENT.ticks() - age;
    }

    // ------------------------------------------------------------------ rendering bounds

    /** Farthest horizontal distance of the outline from the zone's position, in blocks. */
    public float reach() {
        return Telegraph.reach(shape(), size(), length());
    }

    /**
     * Client: the ground under the zone, one height per block column, sampled on first use and again every
     * {@value #GROUND_REFRESH_TICKS} ticks (zones refresh on different ticks, by entity id).
     */
    public ZoneGround ground() {
        if (ground == null) {
            ground = new ZoneGround(telegraph());
            ground.sample(level(), age());
        } else if (age() != ground.sampledAge() && Math.floorMod(age() + getId(), GROUND_REFRESH_TICKS) == 0) {
            ground.sample(level(), age());
        }
        return ground;
    }

    /**
     * Client: how far a small zone (drawn flat, not laid on the columns) is lifted to show on top of snow layers or a
     * carpet on its origin's column, for origins not placed with CelestialBoss#ground (ZoneGround#originLift). One
     * lookup, refreshed like {@link #ground()}.
     */
    public float originLift() {
        int age = age();
        if (!liftSampled || (age != liftSampledAge && Math.floorMod(age + getId(), GROUND_REFRESH_TICKS) == 0)) {
            originLift = ZoneGround.originLift(level(), Mth.floor(getX()), Mth.floor(getZ()), getY());
            liftSampledAge = age;
            liftSampled = true;
        }
        return originLift;
    }

    /** The decal reaches well past the (empty) hitbox and may follow the ground up or down: cull by all of it. */
    @Override
    public AABB getBoundingBoxForCulling() {
        double r = Math.min(reach(), Telegraph.MAX_REACH) + 1, h = Telegraph.HEIGHT_RANGE + 0.5;
        return new AABB(getX() - r, getY() - h, getZ() - r, getX() + r, getY() + h, getZ() + r);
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
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        return true;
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
