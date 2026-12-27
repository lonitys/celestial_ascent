package com.celestialascent.core;

import com.celestialascent.boss.Telegraph;
import com.celestialascent.boss.WarningZone;
import com.mojang.logging.LogUtils;
import com.mojang.math.Transformation;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Server-side visual effects built from vanilla display entities and particles, plus warning zones ({@link #warn}).
 *
 * <p>Every display entity made here carries the scoreboard tag {@link #TAG}. Displays are saved with their chunk, but
 * their removal lives in the in-memory {@link Scheduler}: a server stop or a chunk unload in the middle of an effect would
 * leave a spike standing forever. So a tagged display read back from disk is dropped as it joins the level
 * ({@link Orphans}): effects never survive a reload, by design.
 */
public final class Fx {
    private Fx() {}

    private static final org.slf4j.Logger LOGGER = LogUtils.getLogger();

    /** Scoreboard tag of every display entity Fx makes ({@code celestialascent_fx}). */
    public static final String TAG = com.celestialascent.CelestialAscent.MODID + "_fx";

    /** Tags a display as Fx's and adds it to the level. */
    private static <T extends Display> T spawn(ServerLevel level, T d) {
        d.addTag(TAG);
        level.addFreshEntity(d);
        return d;
    }

    /** Drops Fx displays read back from disk, which their Scheduler removal no longer reaches. */
    @net.neoforged.fml.common.EventBusSubscriber(modid = com.celestialascent.CelestialAscent.MODID)
    public static final class Orphans {
        private Orphans() {}

        @net.neoforged.bus.api.SubscribeEvent
        public static void onJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) {
            if (e.loadedFromDisk() && e.getEntity() instanceof Display d && d.getTags().contains(TAG)) e.setCanceled(true);
        }
    }

    /**
     * A block that grows out of the ground (scale 0 to full height over {@code riseTicks}),
     * holds, then sinks back and disappears after {@code lifeTicks}.
     *
     * @return the spike, so its owner can take it away early (discard it; a Frost Titan's shatter bursts its spikes)
     */
    public static Display.BlockDisplay spike(ServerLevel level, Vec3 base, BlockState state, float width, float height, float tiltDeg,
                             int riseTicks, int lifeTicks, boolean glow) {
        Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        d.setBlockState(state);
        d.setPos(base.x, base.y, base.z);
        d.setViewRange(2.0f);
        if (glow) d.setBrightnessOverride(new Brightness(15, 15));
        Quaternionf tilt = new Quaternionf().rotateXYZ((float) Math.toRadians(tiltDeg * (level.random.nextFloat() - 0.5f)),
                (float) Math.toRadians(level.random.nextFloat() * 360), (float) Math.toRadians(tiltDeg * (level.random.nextFloat() - 0.5f)));
        d.setTransformation(transform(width, 0.01f, tilt));
        spawn(level, d);
        Scheduler.later(level, 2, () -> {
            d.setTransformationInterpolationDelay(0);
            d.setTransformationInterpolationDuration(riseTicks);
            d.setTransformation(transform(width, height, tilt));
        });
        Scheduler.later(level, Math.max(riseTicks + 3, lifeTicks - 6), () -> {
            d.setTransformationInterpolationDelay(0);
            d.setTransformationInterpolationDuration(6);
            d.setTransformation(transform(width * 0.6f, 0.01f, tilt));
        });
        Scheduler.later(level, lifeTicks, d::discard);
        return d;
    }

    private static Transformation transform(float width, float height, Quaternionf rot) {
        // Centre the block horizontally on the entity position; grow upwards from its base.
        Vector3f t = new Vector3f(-width / 2f, 0, -width / 2f).rotate(rot);
        return new Transformation(t, rot, new Vector3f(width, height, width), new Quaternionf());
    }

    /**
     * A block display shaped by {@code shape} (a slab of a shell, a shard) at {@code pos}, gone after {@code lifeTicks}
     * whatever happens to whoever placed it. Move it with {@link #reshape}.
     */
    public static Display.BlockDisplay block(ServerLevel level, Vec3 pos, BlockState state, Transformation shape, int lifeTicks) {
        Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        d.setBlockState(state);
        d.setPos(pos.x, pos.y, pos.z);
        d.setViewRange(3.0f);
        d.setTransformation(shape);
        spawn(level, d);
        Scheduler.later(level, lifeTicks, d::discard);
        return d;
    }

    /**
     * Eases a display into a new shape over {@code ticks} (the client interpolates); nothing once it is gone. Within 2
     * ticks of the display's spawn it jumps instead: the client has no first state to interpolate from yet (so
     * {@link #spike} and {@link #fly} wait 2 ticks before they move).
     */
    public static void reshape(Display.BlockDisplay d, Transformation to, int ticks) {
        if (d.isRemoved()) return;
        d.setTransformationInterpolationDelay(0);
        d.setTransformationInterpolationDuration(ticks);
        d.setTransformation(to);
    }

    /** A block that falls from {@code height} above {@code impact} over {@code ticks}, then vanishes. */
    public static void fall(ServerLevel level, Vec3 impact, BlockState state, float size, float height, int ticks) {
        Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        d.setBlockState(state);
        d.setPos(impact.x, impact.y, impact.z);
        d.setViewRange(3.0f);
        d.setBrightnessOverride(new Brightness(15, 15));
        Quaternionf spin = new Quaternionf().rotateXYZ(0.4f, level.random.nextFloat() * 6f, 0.3f);
        d.setTransformation(new Transformation(new Vector3f(-size / 2f, height, -size / 2f), spin, new Vector3f(size, size, size), new Quaternionf()));
        spawn(level, d);
        Scheduler.later(level, 2, () -> {
            d.setTransformationInterpolationDelay(0);
            d.setTransformationInterpolationDuration(ticks - 2);
            d.setTransformation(new Transformation(new Vector3f(-size / 2f, 0, -size / 2f), spin, new Vector3f(size, size, size), new Quaternionf()));
        });
        Scheduler.later(level, ticks + 1, d::discard);
    }

    /**
     * A block that flies in a straight line from {@code from} to {@code to} over {@code ticks}, its long side along the
     * flight (an icicle, a thrown shard, a spear), then vanishes. The flight starts 2 ticks after it appears, once the
     * client has its first state, so it arrives on tick {@code ticks}: land the hit it carries then (an attack's
     * {@code later(ticks, ...)}). Nothing for a flight without length or shorter than 3 ticks.
     */
    public static void fly(ServerLevel level, Vec3 from, Vec3 to, BlockState state, float width, float length, int ticks) {
        Vec3 d = to.subtract(from);
        if (d.lengthSqr() < 1e-6 || ticks < 3) return;
        Display.BlockDisplay disp = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        disp.setBlockState(state);
        disp.setPos(from.x, from.y, from.z);
        disp.setViewRange(3.0f);
        Vector3f way = new Vector3f((float) d.x, (float) d.y, (float) d.z);
        Quaternionf rot = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), new Vector3f(way).normalize());
        disp.setTransformation(along(width, length, rot, new Vector3f()));
        spawn(level, disp);
        Scheduler.later(level, 2, () -> {
            disp.setTransformationInterpolationDelay(0);
            disp.setTransformationInterpolationDuration(ticks - 2);
            disp.setTransformation(along(width, length, rot, way));
        });
        Scheduler.later(level, ticks + 1, disp::discard);
    }

    /**
     * A straight beam from {@code from} to {@code to}: a box of {@code state}, {@code width} thick, at full brightness,
     * gone after {@code lifeTicks} whatever happens to whoever made it (a laser, a tether, a zap). Re-aim it every tick
     * with {@link #aimBeam} (the client eases from one aim to the next).
     */
    public static Display.BlockDisplay beam(ServerLevel level, Vec3 from, Vec3 to, BlockState state, float width, int lifeTicks) {
        Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        d.setBlockState(state);
        d.setPos(from.x, from.y, from.z);
        d.setViewRange(3.0f);
        d.setBrightnessOverride(new Brightness(15, 15));
        d.setTransformation(beamShape(Vec3.ZERO, to.subtract(from), width));
        spawn(level, d);
        Scheduler.later(level, lifeTicks, d::discard);
        return d;
    }

    /**
     * Points a {@link #beam} from {@code from} to {@code to} (both in the world: the display stays where it appeared, the
     * shape moves) over {@code ticks}; a beam without length shrinks to nothing. Nothing once it is gone. Within 2 ticks of
     * the beam's spawn it jumps (see {@link #reshape}).
     */
    public static void aimBeam(Display.BlockDisplay d, Vec3 from, Vec3 to, float width, int ticks) {
        if (d.isRemoved()) return;
        Vec3 at = d.position();
        reshape(d, beamShape(from.subtract(at), to.subtract(from), width), ticks);
    }

    /** A box {@code width} thick from {@code start} (relative to the display) along {@code way}, its length along it. */
    private static Transformation beamShape(Vec3 start, Vec3 way, float width) {
        double len = way.length();
        if (len < 1e-4) {
            return new Transformation(new Vector3f((float) start.x, (float) start.y, (float) start.z), new Quaternionf(),
                    new Vector3f(0.001f, 0.001f, 0.001f), new Quaternionf());
        }
        Quaternionf rot = new Quaternionf().rotationTo(0, 0, 1, (float) way.x, (float) way.y, (float) way.z);
        Vector3f t = new Vector3f(-width / 2f, -width / 2f, 0).rotate(rot).add((float) start.x, (float) start.y, (float) start.z);
        return new Transformation(t, rot, new Vector3f(width, width, (float) len), new Quaternionf());
    }

    /** A block {@code width x width x length} centred on {@code at} (relative to the entity), its length along rot's +z. */
    private static Transformation along(float width, float length, Quaternionf rot, Vector3f at) {
        Vector3f t = new Vector3f(-width / 2f, -width / 2f, -length / 2f).rotate(rot).add(at);
        return new Transformation(t, rot, new Vector3f(width, width, length), new Quaternionf());
    }

    /**
     * A flat glowing tile on the ground: the 1.x attack warning. Bosses converted to 2.0 show their telegraphs as warning
     * zones instead ({@link com.celestialascent.boss.CelestialBoss#telegraph}, {@link #warn}); this stays until every
     * boss is converted.
     */
    public static void marker(ServerLevel level, Vec3 center, BlockState state, float size, int lifeTicks) {
        Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        d.setBlockState(state);
        d.setPos(center.x, center.y + 0.02, center.z);
        d.setBrightnessOverride(new Brightness(15, 15));
        d.setTransformation(new Transformation(new Vector3f(-size / 2f, 0, -size / 2f), new Quaternionf(),
                new Vector3f(size, 0.02f, size), new Quaternionf()));
        spawn(level, d);
        Scheduler.later(level, lifeTicks, d::discard);
    }

    /**
     * Spawns the warning zone of a {@link Telegraph} for {@code ticks}: a flat decal (put the telegraph on the ground,
     * e.g. with CelestialBoss#ground) that fills up and is full on its last tick, then disappears. It spawns no
     * particles. Inside an attack prefer {@link com.celestialascent.boss.CelestialBoss#telegraph}: it picks the colour,
     * times the zone to the impact and removes it if the attack is cancelled. A telegraph that should appear later is
     * spawned later, with {@link Scheduler#later}.
     *
     * <p>Timing: make the zone full on the tick the hit lands. An attack starts (and its animation with it) on the tick
     * of startAttack, where onStart runs; onTick(k) runs on tick start + 1 + k, so onImpact lands on start + 1 + windup.
     * A zone spawned in onTick(k) therefore wants {@code ticks = windup - k} (in onTick(0): {@code windup}), and one
     * spawned in onStart wants {@code windup + 1}, or it fills one tick early.
     *
     * <p>Bad values never crash a server: a zone that cannot be shown ({@link Telegraph#problem}) is logged once and
     * drawn fixed ({@link Telegraph#sanitized}; life at least 1), or not at all without a size or with values that
     * are not finite (NaN, infinity). In a development run it
     * throws instead, so the mistake surfaces at once (GameTests run in development). A line or cone without a
     * direction is logged and drawn facing south.
     *
     * @param ticks life in ticks
     * @param color 0xRRGGBB, the boss's accent colour (CelestialBoss#stageColor, CelestialBoss.accentColor)
     * @return the zone, already in the level, or null if it could not be fixed
     */
    public static WarningZone warn(ServerLevel level, Telegraph t, int ticks, int color) {
        String problem = t.problem(ticks);
        if (problem != null) {
            String what = "warning zone " + t + " for " + ticks + " ticks: " + problem;
            LOGGER.warn(what);
            if (!FMLEnvironment.production) throw new IllegalArgumentException(what);
            if (!(t.size() > 0) || !t.isFinite()) return null;
            t = t.sanitized();
            ticks = Math.max(1, ticks);
        }
        if (t.needsDirection()) {
            LOGGER.warn("warning zone {} has no horizontal direction; drawn facing south", t);
            t = t.facing(0);
        }
        WarningZone zone = new WarningZone(level, t, ticks, color);
        level.addFreshEntity(zone);
        Scheduler.later(level, ticks + 1, zone::discard); // backstop, should the zone ever stop ticking
        return zone;
    }

    /**
     * A short jagged lightning arc from {@code a} to {@code b}: a chain of thin white-hot segments with a coloured
     * outline glow, gone after {@code lifeTicks}. Halfway through its life the zigzag jumps once, like a real arc.
     */
    public static void bolt(ServerLevel level, Vec3 a, Vec3 b, int glowColor, int lifeTicks) {
        java.util.List<Display.BlockDisplay> first = zigzag(level, a, b, glowColor);
        int half = Math.max(1, lifeTicks / 2);
        Scheduler.later(level, half, () -> {
            first.forEach(Display.BlockDisplay::discard);
            java.util.List<Display.BlockDisplay> second = zigzag(level, a, b, glowColor);
            Scheduler.later(level, Math.max(1, lifeTicks - half), () -> second.forEach(Display.BlockDisplay::discard));
        });
    }

    private static java.util.List<Display.BlockDisplay> zigzag(ServerLevel level, Vec3 a, Vec3 b, int glowColor) {
        Vec3 d = b.subtract(a);
        double len = d.length();
        int n = Math.max(2, (int) Math.ceil(len / 0.9));
        Vec3 side = d.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(d).normalize();
        java.util.List<Vec3> pts = new java.util.ArrayList<>();
        pts.add(a);
        for (int i = 1; i < n; i++) {
            double j = Math.min(0.45, len * 0.08);
            pts.add(a.add(d.scale(i / (double) n)).add(side.scale((level.random.nextDouble() - 0.5) * 2 * j))
                    .add(up.scale((level.random.nextDouble() - 0.5) * 2 * j)));
        }
        pts.add(b);
        java.util.List<Display.BlockDisplay> out = new java.util.ArrayList<>();
        for (int i = 0; i + 1 < pts.size(); i++) out.add(segment(level, pts.get(i), pts.get(i + 1), 0.06f, glowColor));
        return out;
    }

    /** A thin glowing box from {@code p0} to {@code p1}. */
    private static Display.BlockDisplay segment(ServerLevel level, Vec3 p0, Vec3 p1, float width, int glowColor) {
        Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        d.setBlockState(net.minecraft.world.level.block.Blocks.WHITE_CONCRETE.defaultBlockState());
        d.setPos(p0.x, p0.y, p0.z);
        Vec3 dir = p1.subtract(p0);
        Quaternionf q = new Quaternionf().rotationTo(0, 0, 1, (float) dir.x, (float) dir.y, (float) dir.z);
        Vector3f t = new Vector3f(-width / 2f, -width / 2f, 0).rotate(q);
        d.setTransformation(new Transformation(t, q, new Vector3f(width, width, (float) dir.length()), new Quaternionf()));
        d.setBrightnessOverride(new Brightness(15, 15));
        d.setGlowingTag(true);
        d.setGlowColorOverride(glowColor);
        d.setViewRange(2.0f);
        spawn(level, d);
        return d;
    }

    /**
     * A copy of a block at its own position with a coloured outline that shows through walls (ore sense),
     * removed after {@code lifeTicks}.
     */
    public static Display.BlockDisplay glowBlock(ServerLevel level, net.minecraft.core.BlockPos pos, BlockState state, int glowColor, int lifeTicks) {
        Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        d.setBlockState(state);
        d.setPos(pos.getX(), pos.getY(), pos.getZ());
        d.setTransformation(new Transformation(new Vector3f(0.04f, 0.04f, 0.04f), new Quaternionf(), new Vector3f(0.92f, 0.92f, 0.92f), new Quaternionf()));
        d.setBrightnessOverride(new Brightness(15, 15));
        d.setGlowingTag(true);
        d.setGlowColorOverride(glowColor);
        d.setViewRange(1.5f);
        spawn(level, d);
        Scheduler.later(level, lifeTicks, d::discard);
        return d;
    }

    /** Ring of particles. */
    public static void ring(ServerLevel level, ParticleOptions p, Vec3 c, double radius, int count, double dy) {
        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2 * i / count;
            level.sendParticles(p, c.x + Math.cos(a) * radius, c.y + dy, c.z + Math.sin(a) * radius, 1, 0, 0.02, 0, 0.01);
        }
    }

    /** Line of particles from a to b. */
    public static void line(ServerLevel level, ParticleOptions p, Vec3 a, Vec3 b, double step) {
        Vec3 d = b.subtract(a);
        int n = Math.max(1, (int) (d.length() / step));
        for (int i = 0; i <= n; i++) {
            Vec3 q = a.add(d.scale(i / (double) n));
            level.sendParticles(p, q.x, q.y, q.z, 1, 0.05, 0.05, 0.05, 0);
        }
    }

    /** Cone of particles from origin along dir. */
    public static void cone(ServerLevel level, ParticleOptions p, Vec3 origin, Vec3 dir, double length, double spread, int count) {
        Vec3 n = dir.normalize();
        for (int i = 0; i < count; i++) {
            double t = level.random.nextDouble() * length;
            Vec3 q = origin.add(n.scale(t)).add((level.random.nextDouble() - 0.5) * spread * t / length * 2,
                    (level.random.nextDouble() - 0.5) * spread * t / length * 2, (level.random.nextDouble() - 0.5) * spread * t / length * 2);
            level.sendParticles(p, q.x, q.y, q.z, 1, 0, 0, 0, 0);
        }
    }
}
