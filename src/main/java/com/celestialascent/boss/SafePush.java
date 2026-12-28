package com.celestialascent.boss;

import com.celestialascent.evolution.perk.BootsPerks;
import com.celestialascent.evolution.perk.BowPerks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Pushes that never throw anyone off solid ground into the void (the Stars sanctums float over it, the Ender Colossus
 * fights in The End), nor into lava, fire or onto a magma block (the Magma Titan's arena). A push is a velocity set on a
 * living thing; {@link #pull} shortens it until it lands on safe ground, {@link #knockback} is vanilla's knockback made
 * safe the same way.
 *
 * <p>A boss's push is {@link #of}: first cut by the victim's build ({@link #factored}: evolution.build.Build.pushFactor,
 * Bulwark, Firm Stance, Roots while sneaking, never below half), then made safe by {@link #pull}. A pull (the giant's and
 * the Void realm's grasp, the Sovereign's chain) and a knockback event's velocity go to {@link #pull} alone: no build cuts
 * a pull, and the knockback event's own listeners already cut a knockback. A push set on a flier without a safety check
 * (the First Ascendant's gale and his last wave, aloft) takes {@link #factored} alone; a throw aimed at checked ground (the
 * Ender Colossus's) checks the ground at its factored reach and is set through {@link #pull}.
 *
 * <p>A player's push never makes a hit weaker (ruling B.20): {@link #onTop} adds as much of it as is safe to the motion its
 * target has, and all of it to one that {@link #flies}, which no push can throw off its ground.
 *
 * <p>Where a push lands follows vanilla's flight (LivingEntity.travel): each tick the thing moves by its velocity, then
 * its vertical speed loses its gravity and keeps {@link #VERTICAL_DRAG} of it, and its horizontal speed keeps
 * {@link #AIR_DRAG} (on its first tick, if it starts on the ground, the ground's friction times 0.91 instead: 0.546 on
 * most blocks). {@link #landing(Vec3, Vec3)} is the plain guess: {@link #GRAVITY}, air drag from the first tick, back
 * down at its launch height. {@link #landing(LivingEntity, Vec3)} follows the thing itself: its gravity attribute, Slow
 * Falling, and down to the ground under it when it is in the air already (a jump); {@link #nearLanding} adds the
 * ground friction. A push counts as safe only when both land on safe ground: the player's own input and the moment the
 * push comes put the real landing between them, and a coast that bends (a bay) can lie between a near and a far shore.
 */
public final class SafePush {
    private SafePush() {}

    /** Vanilla's gravity on a living thing, per tick (the default of its gravity attribute). */
    public static final double GRAVITY = 0.08;
    /** At most this much gravity, per tick, pulls a falling thing with Slow Falling. */
    public static final double SLOW_FALLING_GRAVITY = 0.01;
    /** Share of its vertical speed a living thing in the air keeps each tick. */
    public static final double VERTICAL_DRAG = 0.98;
    /** Share of its horizontal speed a living thing in the air keeps each tick. */
    public static final double AIR_DRAG = 0.91;
    /** Share of its vertical speed a living thing in water keeps each tick (it sinks at a 16th of its gravity). */
    private static final double WATER_DRAG = 0.8;
    /** What flowing water adds to the speed of a living thing in it each tick. */
    private static final double WATER_PUSH = 0.014;
    /** Share of its falling speed a chicken in the air keeps each tick besides the drag (it flaps). */
    private static final double CHICKEN_FALL = 0.6;
    /** How far under the feet vanilla looks for the block whose friction and speed factor count, and for the one that bounces. */
    private static final double FRICTION_DEPTH = 0.5000001, BOUNCE_DEPTH = 0.2;
    /** How much smaller than the body the box is that vanilla's fluids ask, on every side. */
    private static final double FLUID_MARGIN = 1e-3;
    /** Ticks of flight {@link #landing(Vec3, Vec3)} follows at most: one still higher than its launch then lands where it is. */
    public static final int FLIGHT_TICKS = 20;
    /** Ticks of flight {@link #landing(LivingEntity, Vec3)} follows at most (Slow Falling floats down for long). */
    public static final int LONG_FLIGHT_TICKS = 100;
    /** A push lands on ground if there is ground under its landing point at most this many blocks below its launch. */
    public static final int GROUND_DROP = 3;
    /** Horizontal speed (blocks a tick) below which a living thing on the ground stands still (vanilla drops it to 0). */
    public static final double REST_SPEED = 0.003;
    /** Shares of a push's horizontal part tried in turn, strongest first; the last is the smallest push there is. */
    private static final double[] SCALES = {1, 0.75, 0.5, 0.3, 0.15};

    /**
     * Where a push of {@code v} from {@code from} lands: the first tick it is back at its launch height (or lower),
     * without collisions, after at most {@link #FLIGHT_TICKS} ticks. Made for pushes with lift; one without lands after
     * a tick here, while it would slide along the ground. The plain guess; {@link #landing(LivingEntity, Vec3)} follows a
     * living thing itself.
     */
    public static Vec3 landing(Vec3 from, Vec3 v) {
        double x = from.x, y = from.y, z = from.z, vx = v.x, vy = v.y, vz = v.z;
        for (int t = 0; t < FLIGHT_TICKS; t++) {
            x += vx;
            y += vy;
            z += vz;
            if (y <= from.y) break;
            vy = (vy - GRAVITY) * VERTICAL_DRAG;
            vx *= AIR_DRAG;
            vz *= AIR_DRAG;
        }
        return new Vec3(x, y, z);
    }

    /**
     * Where {@code e} pushed with {@code v} lands, the far bound: its flight followed from where it is with its own
     * gravity (its gravity attribute; Slow Falling: at most {@link #SLOW_FALLING_GRAVITY} while it falls) and air drag
     * from the first tick, until it comes down to its {@link #landingLevel} (at most {@link #LONG_FLIGHT_TICKS} ticks).
     * Without collisions.
     */
    public static Vec3 landing(LivingEntity e, Vec3 v) {
        return flight(e, v, AIR_DRAG);
    }

    /**
     * {@link #landing(LivingEntity, Vec3)} with the ground's friction on the first tick when {@code e} stands on ground
     * (vanilla keeps the friction times 0.91 of its horizontal speed then, 0.546 on most blocks): where a push from the
     * ground really comes down, about a third nearer. The same as the far bound for one in the air.
     */
    public static Vec3 nearLanding(LivingEntity e, Vec3 v) {
        if (!e.onGround()) return landing(e, v);
        return flight(e, v, groundDrag(e, BlockPos.containing(e.getX(), e.getBoundingBox().minY - FRICTION_DEPTH, e.getZ())));
    }

    /**
     * The gravity that brings {@code e} down: its gravity attribute's. A player Air Step holds up for a moment
     * (BootsPerks.hovers) has none, and one who glides with Skyhunter (BowPerks.glides) a fifth, but every push or hit ends
     * both (ruling B.31), so it is judged by the gravity it falls with then. With none its flight would never come down, and
     * a push would pass that lands it in the gap it hovers over, for ground far behind it. Of such a player only the
     * attribute's base value counts: no other modifier on it, and not the no-gravity flag.
     */
    public static double gravity(LivingEntity e) {
        return BootsPerks.hovers(e) || BowPerks.glides(e) ? e.getAttributeBaseValue(Attributes.GRAVITY) : e.getGravity();
    }

    /** Share of its horizontal speed {@code e} keeps a tick on the block at {@code below}: that block's friction, times 0.91. */
    private static double groundDrag(LivingEntity e, BlockPos below) {
        return e.level().getBlockState(below).getFriction(e.level(), below, e) * AIR_DRAG;
    }

    /**
     * The height {@code e} lands at: where it stands when it is on ground; in the air (a jump, a fall), the top of the
     * ground under it within {@link #GROUND_DROP} + 4 blocks below its feet ({@link ZoneGround#groundY}); with none,
     * its own height.
     */
    public static double landingLevel(LivingEntity e) {
        if (e.onGround()) return e.getY();
        double ground = ZoneGround.groundY(e.level(), Mth.floor(e.getX()), Mth.floor(e.getZ()), e.getY() - 2, GROUND_DROP + 4);
        return Double.isNaN(ground) ? e.getY() : ground;
    }

    private static Vec3 flight(LivingEntity e, Vec3 v, double firstDrag) {
        double level = landingLevel(e);
        double g = gravity(e), falling = e.hasEffect(MobEffects.SLOW_FALLING) ? Math.min(g, SLOW_FALLING_GRAVITY) : g;
        double x = e.getX(), y = e.getY(), z = e.getZ(), vx = v.x, vy = v.y, vz = v.z;
        for (int t = 0; t < LONG_FLIGHT_TICKS; t++) {
            double pull = vy <= 0 ? falling : g; // vanilla picks Slow Falling's gravity by the speed it starts the tick with
            x += vx;
            y += vy;
            z += vz;
            if (y <= level) break;
            vy = (vy - pull) * VERTICAL_DRAG;
            double drag = t == 0 ? firstDrag : AIR_DRAG;
            vx *= drag;
            vz *= drag;
        }
        return new Vec3(x, Math.max(y, level), z);
    }

    /**
     * Whether a push of {@code v} from {@code from} lands on safe ground: under its {@link #landing(Vec3, Vec3)}, as
     * {@link #safeGround} judges it from the launch height.
     */
    public static boolean landsOnGround(Level level, Vec3 from, Vec3 v) {
        Vec3 at = landing(from, v);
        return safeGround(level, at.x, at.z, from.y);
    }

    /**
     * Whether {@code e} pushed with {@code v} lands on safe ground: under both its far and its near landing
     * ({@link #landing(LivingEntity, Vec3)}, {@link #nearLanding}), each judged by {@link #safeGround} from its
     * {@link #landingLevel}.
     */
    public static boolean landsOnGround(LivingEntity e, Vec3 v) {
        double level = landingLevel(e);
        Vec3 far = landing(e, v);
        if (!safeGround(e.level(), far.x, far.z, level)) return false;
        Vec3 near = nearLanding(e, v);
        return near.equals(far) || safeGround(e.level(), near.x, near.z, level);
    }

    /**
     * Whether one coming down at {@code x, z} to the height {@code y} lands on safe ground. Going down the column from
     * two blocks above {@code y}, for at most {@link #GROUND_DROP} blocks below it, the first block that matters decides:
     * a block one can stand on (as {@link ZoneGround#groundY} finds it; also a step or a wall it runs into) or a water
     * source to fall into is safe; lava, fire or a magma block ({@link #burns}) is not, as the void is not. Flowing water
     * (water running off an edge) does not decide: what is under it does. Not where the chunk is not loaded.
     */
    public static boolean safeGround(Level level, double x, double z, double y) {
        int bx = Mth.floor(x), bz = Mth.floor(z), top = Mth.floor(y) + 2;
        if (!level.hasChunk(SectionPos.blockToSectionCoord(bx), SectionPos.blockToSectionCoord(bz))) return false;
        return safeColumn(level, bx, bz, top, top - GROUND_DROP - 3);
    }

    /** {@link #safeGround}'s look down a column of a loaded chunk, from the block at {@code top} to the one at {@code bottom}. */
    private static boolean safeColumn(Level level, int bx, int bz, int top, int bottom) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(bx, top, bz);
        for (int y = top; y >= bottom; y--) {
            p.setY(y);
            if (burns(level, p)) return false;
            FluidState fluid = level.getFluidState(p);
            if (ZoneGround.standable(level, p) || fluid.is(FluidTags.WATER) && fluid.isSource()) return true;
        }
        return false;
    }

    /**
     * Ground that burns whoever lands on it, so no landing spot: what is in {@link #UNSAFE_LANDING} (lava, fire and soul
     * fire, magma, the Sun Herald's sun fire, campfires; datagen's {@code BlockTagGen} fills it), but not an unlit
     * campfire, and any lava fluid.
     */
    public static boolean burns(BlockGetter level, BlockPos pos) {
        return unsafe(level, pos, UNSAFE_LANDING);
    }

    /**
     * Whether a block is one of {@code blocks}, a tag of unsafe ones, or any lava fluid; never an unlit campfire. (The Ender
     * Colossus's dodge asks it with a tag of its own for the spot it steps to, evolution.socket.ArmorPowers.)
     */
    public static boolean unsafe(BlockGetter level, BlockPos pos, TagKey<Block> blocks) {
        BlockState state = level.getBlockState(pos);
        if (state.getFluidState().is(FluidTags.LAVA)) return true;
        if (!state.is(blocks)) return false;
        return !(state.getBlock() instanceof CampfireBlock) || state.getValue(CampfireBlock.LIT);
    }

    /**
     * {@code celestialascent:unsafe_landing}: blocks a push or a descent must never come down on (a lane adds its own
     * burning blocks in datagen, the framework names none). A campfire in it counts only while lit.
     */
    public static final TagKey<Block> UNSAFE_LANDING = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(com.celestialascent.CelestialAscent.MODID, "unsafe_landing"));

    /**
     * A boss's push {@code push} for {@code e}, cut by the victim's build ({@link #factored}) and made safe
     * ({@link #pull}). A pull, and the velocity of a knockback event, go to {@link #pull}: no factor cuts them.
     */
    public static Vec3 of(Entity e, Vec3 push) {
        return pull(e, factored(e, push));
    }

    /**
     * A boss's push {@code push} for {@code e}, cut by the victim's build and not made safe: the build's factor
     * (evolution.build.Build.pushFactor: Bulwark, Firm Stance, Roots while sneaking; at least 0.5; 1 for anything but a
     * player with one; answers Q3 and Q4, ruling B.17) scales only the push's horizontal change,
     * {@code cur + (push - cur) * f}, with {@code cur} the velocity {@code e} has. So a push on top of it
     * ({@code getDeltaMovement().add(...)}) and a velocity set outright shrink alike, and the lift is kept. {@link #of}
     * makes it safe; a push on a flier (the First Ascendant's aloft pushes) is set as it comes from here.
     */
    public static Vec3 factored(Entity e, Vec3 push) {
        double f = com.celestialascent.evolution.build.Build.pushFactor(e);
        if (f == 1) return push;
        Vec3 cur = e.getDeltaMovement();
        return new Vec3(cur.x + (push.x - cur.x) * f, push.y, cur.z + (push.z - cur.z) * f);
    }

    /**
     * {@code v} for {@code e}, made safe: unchanged if it lands on safe ground ({@link #landsOnGround(LivingEntity, Vec3)}
     * for a living thing, {@link #landsOnGround(Level, Vec3, Vec3)} for anything else); else its horizontal part shortened
     * to the first share that does (3/4, 1/2, 0.3, 0.15); else none at all, so {@code e} only hops. The lift is kept. It
     * never pushes anyone off solid ground into the void, nor into lava, fire or onto magma. No build's factor touches it.
     * It serves a boss's pull (the giant's grasp, the Void realm's grasp, the Sovereign's chain, answer Q4),
     * {@link #knockback}, whose strength the knockback event's listeners already set, the build's knockback parts among
     * them, and a throw its boss already cut by the factor and aimed at ground it checked (the Ender Colossus's).
     */
    public static Vec3 pull(Entity e, Vec3 v) {
        for (double s : SCALES) {
            Vec3 w = s == 1 ? v : new Vec3(v.x * s, v.y, v.z * s);
            if (e instanceof LivingEntity living ? landsOnGround(living, w) : landsOnGround(e.level(), e.position(), w)) return w;
        }
        return new Vec3(0, v.y, 0);
    }

    /**
     * The velocity vanilla's knockback ({@code LivingEntity.knockback}) would give {@code e}, made safe by {@link #pull}
     * (no build's factor: the event's strength already carries the build's knockback parts): {@code strength} (a float,
     * as NeoForge's knockback event hands it on) less its knockback resistance, away from the direction
     * {@code ratioX, ratioZ} (a random one when that is next to nothing), on top of half its velocity, with a lift (at
     * most 0.4) when it stands on ground. Its velocity unchanged when the resistance takes it all. Fires no event and sets
     * nothing: a knockback listener cancels the knockback and sets this as the velocity itself (and {@code hasImpulse}).
     */
    public static Vec3 knockback(LivingEntity e, double strength, double ratioX, double ratioZ) {
        if ((float) strength * (1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)) <= 0) return e.getDeltaMovement();
        return pull(e, vanillaKnockback(e, strength, ratioX, ratioZ));
    }

    /** The velocity vanilla's knockback gives {@code e} ({@link #knockback}), not made safe. */
    private static Vec3 vanillaKnockback(LivingEntity e, double strength, double ratioX, double ratioZ) {
        strength = (float) strength * (1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        Vec3 v = e.getDeltaMovement();
        if (strength <= 0) return v;
        while (ratioX * ratioX + ratioZ * ratioZ < 1.0E-5F) {
            ratioX = (Math.random() - Math.random()) * 0.01;
            ratioZ = (Math.random() - Math.random()) * 0.01;
        }
        return knocked(e, v, new Vec3(ratioX, 0, ratioZ).normalize().scale(-strength));
    }

    /** What a knockback of {@code by} (horizontal) makes of {@code e}'s velocity {@code v}: vanilla halves it and lifts one on ground. */
    private static Vec3 knocked(LivingEntity e, Vec3 v, Vec3 by) {
        return new Vec3(v.x / 2 + by.x, e.onGround() ? Math.min(0.4, v.y / 2 + by.horizontalDistance()) : v.y, v.z / 2 + by.z);
    }

    // ---- a player's push

    /**
     * Whether {@code e} flies, monster or not, so that a push throws it off no ground: a boss in flight
     * ({@link CelestialBoss#flies}), a {@link FlyingMob} (a Ghast, a Phantom), the Wither, the Ender Dragon, a
     * Vex (the Void wraiths), a Blaze, one a {@link FlyingMoveControl} moves (the storm wisps, the shield drones, a parrot),
     * or one that never falls ({@link #falls}). The one list of fliers: the Astral Seraph's weapon power asks it too
     * (evolution.socket.WeaponPowers.flying).
     */
    public static boolean flies(LivingEntity e) {
        if (e instanceof CelestialBoss boss && boss.flies()) return true;
        if (e instanceof FlyingMob || e instanceof Vex || e instanceof Blaze || e instanceof WitherBoss || e instanceof EnderDragon) return true;
        return e instanceof Mob m && m.getMoveControl() instanceof FlyingMoveControl || !falls(e);
    }

    /**
     * {@code e}'s velocity with a player's {@code push} on top of it (the Tide weapon power's): all of it on one that
     * {@link #flies}, with no landing check (over a drop none would ever pass); else the strongest share of the push
     * (1, 3/4, 1/2, 0.3, 0.15) with which it still lands on safe ground and comes to rest on it ({@link #restsSafe}), its own
     * velocity untouched; none when no share does. So the push itself sends nothing into the void, lava or fire: not by the
     * slide after the landing, not into a gap before the wall it runs into, not out from under a low roof. And the hit it
     * comes with is never made weaker.
     */
    public static Vec3 onTop(LivingEntity e, Vec3 push) {
        Vec3 now = e.getDeltaMovement();
        return now.add(push.scale(safeShare(e, now, push)));
    }

    /**
     * The strength of a knockback event on {@code e} with a player's push of {@code more} on top, as much of it as
     * {@link #onTop} would add to the velocity the plain {@code strength} gives: for a target whose velocity must come with
     * the knockback itself (a player's; its resistance then cuts the push as well). {@code after}: what throws it on right
     * after this knockback (an arrow's Punch), which counts to where it lands.
     */
    public static float strengthOnTop(LivingEntity e, float strength, double more, double ratioX, double ratioZ, Vec3 after) {
        Vec3 plain = vanillaKnockback(e, strength, ratioX, ratioZ);
        Vec3 pushed = vanillaKnockback(e, strength + more, ratioX, ratioZ);
        return (float) (strength + more * safeShare(e, plain.add(after), pushed.subtract(plain)));
    }

    /**
     * {@code e}'s velocity with the push taken out of the knockback it has just had: {@code before} is its velocity before
     * that knockback, {@code share} the push's share of the event's strength. Whatever cut the strength after the push joined
     * it (the target's build, its resistance) cut both alike. Unchanged if the knockback moved nothing.
     */
    public static Vec3 withoutPush(LivingEntity e, Vec3 before, double share) {
        Vec3 now = e.getDeltaMovement();
        return now.equals(before) ? now : knocked(e, before, new Vec3(now.x - before.x / 2, 0, now.z - before.z / 2).scale(1 - share));
    }

    /** The share of {@code push} that goes on top of {@code e}'s velocity {@code now} ({@link #onTop}): 0 to 1. */
    private static double safeShare(LivingEntity e, Vec3 now, Vec3 push) {
        if (flies(e)) return 1;
        for (double s : SCALES) {
            Vec3 v = now.add(push.scale(s));
            if (landsOnGround(e, v) && restsSafe(e, v)) return s;
        }
        return 0;
    }

    /**
     * Whether {@code e} with the velocity {@code v} comes to rest on safe ground: its own body followed tick by tick as
     * vanilla moves it ({@link #moved}: a wall behind a gap, a low roof and a step stop it or lift it as they really would),
     * its flight and then its slide. A strong push slides about 2 blocks after its landing, on ice many more
     * ({@link #groundDrag}), on soul sand and honey hardly at all ({@link #blockSpeed}); slime and beds throw it up again
     * ({@link #bounce}). All three are those of the block that carries it ({@link #support}), which at an edge is another than
     * the one under its middle. Water keeps the water's share of its speed ({@link #waterFriction}) and a current carries it
     * on ({@link #current}) as soon as its box is in it; a chicken comes down slower ({@link #CHICKEN_FALL}).
     *
     * <p>Every tick it touches the ground, or is no higher than the ground it last stood on, there must be safe ground under its
     * middle at most {@link #GROUND_DROP} blocks below that ({@link #carries}); where the ground steps down it falls on to
     * the lower one. Its box must never be in lava ({@link #fluidIn}), whatever carries it: off a low shore (soul sand, a slab)
     * its edge would reach into it. One that is not at rest after {@link #LONG_FLIGHT_TICKS} ticks is judged where it is.
     *
     * <p>Left out, as rare: other entities in its way, Levitation, cobwebs, ladders, and a spider that climbs the wall it is
     * pushed against.
     */
    private static boolean restsSafe(LivingEntity e, Vec3 v) {
        Level level = e.level();
        double floor = landingLevel(e);
        double g = gravity(e), falling = e.hasEffect(MobEffects.SLOW_FALLING) ? Math.min(g, SLOW_FALLING_GRAVITY) : g;
        double vx = v.x, vy = v.y, vz = v.z;
        AABB body = e.getBoundingBox();
        boolean ground = e.onGround();
        BlockPos on = e.mainSupportingBlockPos.orElse(e.blockPosition());
        TagKey<Fluid> in = fluidIn(level, body);
        for (int t = 0; t < LONG_FLIGHT_TICKS; t++) {
            Vec3 at = body.getBottomCenter();
            boolean water = in == FluidTags.WATER;
            double pull = vy <= 0 ? falling : g, drag = water ? waterFriction(e, ground) : ground ? groundDrag(e, under(on, at, FRICTION_DEPTH)) : AIR_DRAG;
            Vec3 speed = water ? current(e, body).add(vx, vy, vz) : new Vec3(vx, vy, vz), way = moved(e, body, speed, ground);
            body = body.move(way);
            in = fluidIn(level, body);
            if (in == FluidTags.LAVA) return false;
            at = body.getBottomCenter();
            ground = speed.y < 0 && way.y > speed.y;
            on = ground ? support(e, body, way) : BlockPos.containing(at);
            drag *= blockSpeed(e, on, at);
            vx = way.x == speed.x ? speed.x * drag : 0;
            vy = way.y == speed.y ? speed.y : ground ? -speed.y * bounce(e, on, at) : 0;
            vz = way.z == speed.z ? speed.z * drag : 0;
            vy = water ? vy * WATER_DRAG - pull / 16 : (vy - pull) * VERTICAL_DRAG;
            if (e instanceof Chicken && !ground && vy < 0) vy *= CHICKEN_FALL;
            if (water) floor = at.y;
            if (!ground && at.y > floor) continue;
            if (!carries(level, at, floor)) return false;
            if (!ground) continue;
            floor = at.y;
            if (vx * vx + vz * vz < REST_SPEED * REST_SPEED) return true;
        }
        return carries(level, body.getBottomCenter(), floor);
    }

    /**
     * How far {@code e} gets in a tick with its body at {@code body} and the velocity {@code v}, as vanilla's move has it
     * (Entity.collide): up to the blocks in its way, and from the ground, or coming down on it, over what is no higher than its
     * step. Blocks alone, no entities.
     */
    private static Vec3 moved(LivingEntity e, AABB body, Vec3 v, boolean ground) {
        Vec3 way = Entity.collideBoundingBox(e, v, body, e.level(), List.of());
        boolean lands = v.y < 0 && way.y > v.y;
        if (way.x == v.x && way.z == v.z || !ground && !lands) return way;
        double down = lands ? way.y : 0;
        AABB from = body.move(0, down, 0);
        double up = Entity.collideBoundingBox(e, new Vec3(0, e.maxUpStep(), 0), from, e.level(), List.of()).y;
        Vec3 over = Entity.collideBoundingBox(e, new Vec3(v.x, 0, v.z), from.move(0, up, 0), e.level(), List.of());
        if (over.horizontalDistanceSqr() <= way.horizontalDistanceSqr()) return way;
        double back = Entity.collideBoundingBox(e, new Vec3(0, -up, 0), from.move(over.x, up, over.z), e.level(), List.of()).y;
        return new Vec3(over.x, down + up + back, over.z);
    }

    /**
     * Whether safe ground carries one whose feet's middle is {@code at}: down its column from its feet, never from over them
     * (as {@link #safeGround} looks, which takes a low roof over a gap for ground), to {@link #GROUND_DROP} blocks below
     * {@code floor}, the first block that matters is one it can stand on or a water source, not one that {@link #burns}.
     */
    private static boolean carries(Level level, Vec3 at, double floor) {
        int bx = Mth.floor(at.x), bz = Mth.floor(at.z);
        return level.hasChunk(SectionPos.blockToSectionCoord(bx), SectionPos.blockToSectionCoord(bz))
                && safeColumn(level, bx, bz, Mth.floor(at.y + 1e-3), Mth.floor(floor + 1e-3) - GROUND_DROP - 1);
    }

    /** The blocks the box of {@code body} reaches into, from its feet to its head, as vanilla's fluids ask it. */
    private static Iterable<BlockPos> inside(AABB body) {
        AABB box = body.deflate(FLUID_MARGIN);
        return BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ));
    }

    /** The fluid of the block at {@code p}, empty where its surface is under the feet of {@code body}. */
    private static FluidState fluidAt(Level level, BlockPos p, AABB body) {
        FluidState fluid = level.getFluidState(p);
        return fluid.isEmpty() || p.getY() + fluid.getHeight(level, p) >= body.minY + FLUID_MARGIN ? fluid : Fluids.EMPTY.defaultFluidState();
    }

    /** What {@code body} is in as vanilla has it, with any part of its box and not its middle alone: lava, else water, else null. */
    private static @Nullable TagKey<Fluid> fluidIn(Level level, AABB body) {
        TagKey<Fluid> in = null;
        for (BlockPos p : inside(body)) {
            FluidState fluid = fluidAt(level, p, body);
            if (fluid.is(FluidTags.LAVA)) return FluidTags.LAVA;
            if (fluid.is(FluidTags.WATER)) in = FluidTags.WATER;
        }
        return in;
    }

    /** What a tick in the water {@code body} is in adds to {@code e}'s velocity: vanilla's push the way it flows. */
    private static Vec3 current(LivingEntity e, AABB body) {
        if (!e.isPushedByFluid()) return Vec3.ZERO;
        Vec3 flow = Vec3.ZERO;
        for (BlockPos p : inside(body)) {
            FluidState fluid = fluidAt(e.level(), p, body);
            if (fluid.is(FluidTags.WATER)) flow = flow.add(fluid.getFlow(e.level(), p));
        }
        return flow.normalize().scale(WATER_PUSH);
    }

    /**
     * The block that carries {@code e} on the ground with its body at {@code body}, moved there by {@code way}, as vanilla picks
     * it (Entity.checkSupportingBlock): of the blocks under its sole the nearest to its middle; with none (it has just left an
     * edge), of those under the sole before that move; else the one at its middle.
     */
    private static BlockPos support(LivingEntity e, AABB body, Vec3 way) {
        Vec3 at = body.getBottomCenter();
        AABB sole = new AABB(body.minX, body.minY - 1e-6, body.minZ, body.maxX, body.minY, body.maxZ);
        BlockPos on = nearest(e, sole, at);
        if (on == null) on = nearest(e, sole.move(-way.x, 0, -way.z), at);
        return on == null ? BlockPos.containing(at) : on;
    }

    /** The block {@code e} would collide with in {@code box} whose middle is nearest to {@code at}, or null (CollisionGetter.findSupportingBlock). */
    private static @Nullable BlockPos nearest(LivingEntity e, AABB box, Vec3 at) {
        BlockPos nearest = null;
        double least = Double.MAX_VALUE;
        for (BlockCollisions<BlockPos> hit = new BlockCollisions<>(e.level(), e, box, false, (p, shape) -> p); hit.hasNext(); ) {
            BlockPos p = hit.next();
            double d = p.distToCenterSqr(at);
            if (d < least || d == least && (nearest == null || nearest.compareTo(p) < 0)) {
                nearest = p.immutable();
                least = d;
            }
        }
        return nearest;
    }

    /** The block {@code depth} under the feet at {@code at}, in the column of the block {@code on} that carries them. */
    private static BlockPos under(BlockPos on, Vec3 at, double depth) {
        return on.atY(Mth.floor(at.y - depth));
    }

    /**
     * The share of its speed across that the block {@code e} is in at {@code at}, or the one that carries it ({@code on}),
     * leaves it besides the friction (vanilla's block speed factor: 0.4 on soul sand and honey, 1 on most blocks and in
     * water; Soul Speed brings it back to 1).
     */
    private static double blockSpeed(LivingEntity e, BlockPos on, Vec3 at) {
        BlockState in = e.level().getBlockState(BlockPos.containing(at));
        float f = in.getBlock().getSpeedFactor();
        if (f == 1 && !in.is(Blocks.WATER)) f = e.level().getBlockState(under(on, at, FRICTION_DEPTH)).getBlock().getSpeedFactor();
        return f == 1 ? 1 : Mth.lerp(e.getAttributeValue(Attributes.MOVEMENT_EFFICIENCY), f, 1);
    }

    /**
     * The share of its falling speed the block that carries {@code e} ({@code on}) throws it up again with, as vanilla has it
     * for a living thing: slime all of it, a bed 0.66, any other block nothing; nothing for one that sneaks.
     */
    private static double bounce(LivingEntity e, BlockPos on, Vec3 at) {
        if (e.isSuppressingBounce()) return 0;
        Block under = e.level().getBlockState(under(on, at, BOUNCE_DEPTH)).getBlock();
        return under instanceof SlimeBlock ? 1 : under instanceof BedBlock ? 0.66 : 0;
    }

    // ---- a fall from the sky: all the way down

    /**
     * Whether {@code e} falls at all: its gravity is above 0 (no gravity, or a gravity attribute of 0 or less, keeps it
     * up: a Vex) and it is no {@link FlyingMob} (a Ghast or a Phantom, which moves without gravity). One that never falls
     * never lands either: a safe descent ({@link BossAi#groundTarget}) is never started for it.
     */
    public static boolean falls(LivingEntity e) {
        return gravity(e) > 0 && !(e instanceof FlyingMob);
    }

    /** Ticks of a fall {@link #descent} follows at most: a minute (Slow Falling floats down from the build limit in less). */
    public static final int DESCENT_TICKS = 1200;

    /**
     * Where a fall down the column at {@code bx, bz} from the height {@code fromY} comes down, if that is safe ground:
     * the first block that decides it, going down at most to the bottom of the world, as {@link #safeGround} judges
     * blocks. A block one can stand on gives its standing height, a water source its top; lava, fire or a magma block,
     * nothing at all down to the bottom (the void) or an unloaded chunk give NaN. Flowing water does not decide. It
     * starts at the column's motion-blocking heightmap (just above its top block or fluid, where fire sits) when that
     * is lower than {@code fromY}: a void column costs one read.
     */
    public static double fallGround(Level level, int bx, int bz, double fromY) {
        if (!level.hasChunk(SectionPos.blockToSectionCoord(bx), SectionPos.blockToSectionCoord(bz))) return Double.NaN;
        int start = Math.min(Mth.floor(fromY), level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz));
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(bx, start, bz);
        for (int y = start; y >= level.getMinBuildHeight(); y--) {
            double top = decides(level, p.setY(y));
            if (!Double.isInfinite(top)) return top;
        }
        return Double.NaN;
    }

    /**
     * Where {@code e}, given the velocity {@code v}, comes down, if that is on safe ground; else null. Made for a flier
     * pulled out of the sky ({@link BossAi#groundTarget}): unlike {@link #landing(LivingEntity, Vec3)} it looks all the
     * way down. Its fall is followed tick by tick as vanilla's air moves it (its gravity attribute, at most
     * {@link #SLOW_FALLING_GRAVITY} while it falls with {@code slowFalling}, {@link #VERTICAL_DRAG}, {@link #AIR_DRAG}),
     * without collisions, and each tick the blocks it passes on its column decide as in {@link #fallGround}: a block one
     * can stand on or a water source is where it comes down; lava, fire or a magma block is not safe, nor is falling out
     * of the world (the void), nor still falling after {@link #DESCENT_TICKS} ticks, nor an unloaded chunk.
     */
    public static @Nullable Vec3 descent(LivingEntity e, Vec3 v, boolean slowFalling) {
        Level level = e.level();
        double g = gravity(e), falling = slowFalling ? Math.min(g, SLOW_FALLING_GRAVITY) : g;
        double x = e.getX(), y = e.getY(), z = e.getZ(), vx = v.x, vy = v.y, vz = v.z;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int t = 0; t < DESCENT_TICKS; t++) {
            double pull = vy <= 0 ? falling : g;
            double ny = y + vy;
            x += vx;
            z += vz;
            int bx = Mth.floor(x), bz = Mth.floor(z);
            if (!level.hasChunk(SectionPos.blockToSectionCoord(bx), SectionPos.blockToSectionCoord(bz))) return null;
            for (int by = Mth.floor(y); by >= Mth.floor(ny); by--) {
                double top = decides(level, p.set(bx, by, bz));
                if (Double.isNaN(top)) return null;
                if (!Double.isInfinite(top)) return new Vec3(x, top, z);
            }
            y = ny;
            if (y < level.getMinBuildHeight()) return null;
            vy = (vy - pull) * VERTICAL_DRAG;
            vx *= AIR_DRAG;
            vz *= AIR_DRAG;
        }
        return null;
    }

    /** Blocks {@link #fallGround} and {@link #descent} have looked at, all told (server thread; GameTest hook). */
    private static long blocksLookedAt;

    /**
     * How many blocks {@link #fallGround} and {@link #descent} have looked at so far, all told: a test reads it before and
     * after a search to count what the search costs (GameTest hook; counted, not timed, so it holds on a busy machine).
     */
    public static long blocksLookedAt() {
        return blocksLookedAt;
    }

    /**
     * What a block does to a fall that reaches it: NaN for lava, fire or magma ({@link #burns}); the height one comes to
     * rest at for a block one can stand on (its standing height) or a water source (its top); infinity where the fall
     * goes on through it (air, flowing water, a plant).
     */
    private static double decides(Level level, BlockPos p) {
        blocksLookedAt++;
        if (burns(level, p)) return Double.NaN;
        if (ZoneGround.standable(level, p)) return ZoneGround.standingHeight(level, p);
        FluidState fluid = level.getFluidState(p);
        if (fluid.is(FluidTags.WATER) && fluid.isSource()) return p.getY() + 1;
        return Double.POSITIVE_INFINITY;
    }

    // ---- pulls: walkable in every medium

    /** Share of its speed a living thing keeps a tick on most ground (a block friction of 0.6, times 0.91): land. */
    public static final double LAND_FRICTION = 0.546;
    /** The most a pull may settle at, as a share of its victim's own push ({@link #ownPush}): walking out always wins. */
    public static final double PULL_SHARE = 0.9;
    /**
     * The friction {@link #walkablePull} works with is kept within these: a block a mod gives no friction would ask for
     * an endless pull, one with a friction of 1 or more for a negative one (every pull piles up there: next to none).
     */
    public static final double MIN_PULL_FRICTION = 0.01, MAX_PULL_FRICTION = 0.99;
    /** The sprint's modifier of the movement speed (vanilla's {@code LivingEntity.SPRINTING_MODIFIER_ID}). */
    private static final ResourceLocation SPRINTING = ResourceLocation.withDefaultNamespace("sprinting");
    /** The sprint's share of the movement speed (vanilla's sprint modifier, multiplied on the total). */
    public static final double SPRINT_SHARE = 0.3F;
    /** A sprinting player's push a tick in the air before the input (vanilla's {@code Player.getFlyingSpeed}: 0.02 walking). */
    private static final float SPRINT_AIR = 0.025999999F;

    /**
     * THE way to write a pull: the push to give {@code victim} toward the pull's centre this tick, for a pull tuned as
     * {@code landPush} a tick on land. Call it every tick for every victim (where it is changes), and set the result as
     * a push with {@code hurtMarked}.
     * <p>
     * Trap 10: a pulled player's velocity is set by the server every tick, worked out from the pull and the drag alone,
     * {@code u' = (u + p) f}, so it settles at {@code p f / (1 - f)}, and the player's own push counts for one tick
     * only: it walks out while that settled velocity is below its own push. On land ({@link #LAND_FRICTION}) a pull
     * settles at 1.2 times itself; with the same {@code p}, on ice (f 0.892), in water (0.8) and in the air (0.91) it
     * settles far above what the victim can push back (a sprint-jump loses blocks). So the pull settles at what
     * {@code landPush} settles at on land, at most {@link #PULL_SHARE} of the victim's own push where it is
     * ({@link #ownPush}), and this returns the push that settles there with the victim's friction ({@link #pullFriction}):
     * {@code min(landPush 0.546 / 0.454, 0.9 own) (1 - f) / f}.
     * <p>
     * On most ground it is {@code landPush} itself up to 0.0733 (a player's walk there is 0.098); a stronger land pull is
     * cut to 0.0733. Slow Falling and the gravity attribute change nothing: they act on the fall, not across. A glider
     * keeps 0.99 of its speed and has no push of its own: it is not pulled (Grounded is the answer to gliders). A
     * passenger is not pulled either: pull its vehicle. The friction is kept within {@link #MIN_PULL_FRICTION} and
     * {@link #MAX_PULL_FRICTION}.
     */
    public static double walkablePull(LivingEntity victim, double landPush) {
        return pull(victim, landPush, false);
    }

    /**
     * {@link #walkablePull} for a pull meant to be sprinted out of, not walked out of (the Tide Titan's undertow): the
     * same formula with the victim's own push sprinting where it is ({@link #ownPush(LivingEntity, boolean)}), so it
     * settles at what {@code landPush} settles at on land, at most {@link #PULL_SHARE} of a sprinter's push there:
     * {@code min(landPush 0.546 / 0.454, 0.9 sprint) (1 - f) / f}, with the victim's friction as it is
     * ({@link #pullFriction}: 0.9 sprint-swimming).
     * <p>
     * On most ground it is {@code landPush} itself up to 0.0953 (a player's sprint there is 0.127, its walk 0.098: a land
     * pull settling between the two draws a walker in and lets a sprinter go). On packed ice a sprinter pushes 0.029, in
     * the air 0.0255 (a sprint-jump), so there too it settles above a walker's push (0.0225, 0.0196) and below a
     * sprinter's. In water a swimmer pushes 0.0196 sprinting or not (the sprint only keeps more of its speed, 0.9 for
     * 0.8): it settles at 0.0176, and swimming out always gets away. A glider and a passenger are not pulled.
     */
    public static double sprintablePull(LivingEntity victim, double landPush) {
        return pull(victim, landPush, true);
    }

    /** The pull of {@link #walkablePull} ({@code sprint} false) and {@link #sprintablePull} (true). */
    private static double pull(LivingEntity victim, double landPush, boolean sprint) {
        if (victim.isPassenger()) return 0; // its vehicle is pulled
        double f = Mth.clamp(pullFriction(victim), MIN_PULL_FRICTION, MAX_PULL_FRICTION);
        double settled = Math.min(landPush * LAND_FRICTION / (1 - LAND_FRICTION), PULL_SHARE * ownPush(victim, sprint));
        return settled * (1 - f) / f;
    }

    /**
     * The share of its speed across that {@code victim} keeps a tick where it is now, as vanilla's travel
     * ({@code LivingEntity.travel}) takes it off: in water 0.8, 0.9 swimming with the sprint (Depth Strider brings it
     * toward 0.546, Dolphin's Grace makes it 0.96), in lava 0.5, gliding 0.99, on the ground its block's friction times 0.91 (0.546 on most blocks, 0.892 on
     * ice), in the air 0.91.
     */
    public static double pullFriction(LivingEntity victim) {
        if (victim.isInWater()) return waterFriction(victim, victim.onGround());
        if (victim.isInLava()) return 0.5;
        if (victim.isFallFlying()) return 0.99F;
        if (victim.onGround()) return blockFriction(victim) * 0.91F;
        return 0.91F;
    }

    /**
     * {@code v}, the whole velocity across a grounded {@code e} will carry (its own drift with this tick's pull or push),
     * kept on its ground (LANE-GUIDE trap 10 and its rule for a push after a hit: judge the velocity the push lands on,
     * not the push alone): {@code v} itself where the drift comes to rest on safe ground ({@link #safeGround}), judged
     * {@code v / (1 - f)} ahead with its friction f ({@link #pullFriction}, kept within {@link #MIN_PULL_FRICTION} and
     * {@link #MAX_PULL_FRICTION}; the drag lets it carry no farther), else the first of the shares {@link #of} tries
     * (3/4, 1/2, 0.3, 0.15) that does, else none. A pull judged one tick of itself ahead slides a player standing at an
     * edge off it once the server judges where their client stood two ticks ago (a round trip of 100 ms), riding the
     * drift the pull has built; judged so, they stay on their ground with a round trip of three ticks (150 ms).
     */
    public static Vec3 keptOnGround(LivingEntity e, Vec3 v) {
        double f = Mth.clamp(pullFriction(e), MIN_PULL_FRICTION, MAX_PULL_FRICTION);
        for (double s : SCALES) {
            Vec3 w = v.scale(s);
            if (safeGround(e.level(), e.getX() + w.x / (1 - f), e.getZ() + w.z / (1 - f), e.getY())) return w;
        }
        return Vec3.ZERO;
    }

    /**
     * How much {@code victim} adds to its own speed a tick walking forward where it is now (vanilla's travel, with the
     * input's 0.98 for a full forward key): on the ground its walk's speed times 0.216 / its block's friction cubed
     * (0.098 for a player on most blocks, about a fifth of it on ice), 0.02 in water (Depth Strider brings it toward its
     * walk) and in lava, 0.02 in the air (its flying speed in a player's flight), nothing gliding. Its walk is its
     * movement speed without the sprint's share (Slowness and Speed count): the cap holds for one who only walks.
     */
    public static double ownPush(LivingEntity victim) {
        return ownPush(victim, false);
    }

    /**
     * {@link #ownPush(LivingEntity)} walking ({@code sprint} false) or sprinting, whether it sprints now or not: the
     * sprint adds its share ({@link #SPRINT_SHARE}) to the walk on the ground (0.127 for a player on most blocks) and to
     * Depth Strider's part of a swim; a player's push in the air is 0.026 for 0.02, twice its flying speed in creative
     * flight (vanilla's {@code Player.getFlyingSpeed}); a plain swim, lava and gliding are the same.
     */
    public static double ownPush(LivingEntity victim, boolean sprint) {
        float input = 0.98F;
        double speed = walk(victim) * (sprint ? 1 + SPRINT_SHARE : 1);
        if (victim.isInWater()) {
            float push = 0.02F, efficiency = waterEfficiency(victim, victim.onGround());
            if (efficiency > 0) push += (float) ((speed - push) * efficiency);
            AttributeInstance swim = victim.getAttribute(NeoForgeMod.SWIM_SPEED);
            return push * (swim == null ? 1 : swim.getValue()) * input;
        }
        if (victim.isInLava()) return 0.02F * input;
        if (victim.isFallFlying()) return 0;
        if (victim.onGround()) {
            float friction = blockFriction(victim);
            return speed * (0.21600002F / (friction * friction * friction)) * input;
        }
        if (victim instanceof Player p) {
            if (p.getAbilities().flying) return p.getAbilities().getFlyingSpeed() * (sprint ? 2 : 1) * input;
            if (sprint) return SPRINT_AIR * input;
        }
        return 0.02F * input;
    }

    /** {@link #pullFriction} in water, standing on its ground ({@code ground}) or not. */
    private static double waterFriction(LivingEntity victim, boolean ground) {
        if (victim.hasEffect(MobEffects.DOLPHINS_GRACE)) return 0.96F;
        float f = victim.isSprinting() ? 0.9F : 0.8F, efficiency = waterEfficiency(victim, ground);
        return efficiency > 0 ? f + (0.54600006F - f) * efficiency : f;
    }

    /** The friction of the block under {@code victim} that moves it (vanilla's choice of block). */
    private static float blockFriction(LivingEntity victim) {
        BlockPos below = victim.getBlockPosBelowThatAffectsMyMovement();
        return victim.level().getBlockState(below).getFriction(victim.level(), below, victim);
    }

    /** Its water movement efficiency (Depth Strider), halved off the ground, as vanilla's swim takes it. */
    private static float waterEfficiency(LivingEntity victim, boolean ground) {
        float efficiency = (float) victim.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY);
        return ground ? efficiency : efficiency * 0.5F;
    }

    /** Its movement speed without the sprint's share: its walk. */
    private static double walk(LivingEntity victim) {
        AttributeInstance speed = victim.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return 0;
        AttributeModifier sprint = speed.getModifier(SPRINTING);
        return sprint == null ? speed.getValue() : speed.getValue() / (1 + sprint.amount());
    }
}
