package com.celestialascent.core;

import com.mojang.math.Transformation;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Server-side visual effects built from vanilla display entities and particles. */
public final class Fx {
    private Fx() {}

    /**
     * A block that grows out of the ground (scale 0 to full height over {@code riseTicks}),
     * holds, then sinks back and disappears after {@code lifeTicks}.
     */
    public static void spike(ServerLevel level, Vec3 base, BlockState state, float width, float height, float tiltDeg,
                             int riseTicks, int lifeTicks, boolean glow) {
        Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        d.setBlockState(state);
        d.setPos(base.x, base.y, base.z);
        d.setViewRange(2.0f);
        if (glow) d.setBrightnessOverride(new Brightness(15, 15));
        Quaternionf tilt = new Quaternionf().rotateXYZ((float) Math.toRadians(tiltDeg * (level.random.nextFloat() - 0.5f)),
                (float) Math.toRadians(level.random.nextFloat() * 360), (float) Math.toRadians(tiltDeg * (level.random.nextFloat() - 0.5f)));
        d.setTransformation(transform(width, 0.01f, tilt));
        level.addFreshEntity(d);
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
    }

    private static Transformation transform(float width, float height, Quaternionf rot) {
        // Centre the block horizontally on the entity position; grow upwards from its base.
        Vector3f t = new Vector3f(-width / 2f, 0, -width / 2f).rotate(rot);
        return new Transformation(t, rot, new Vector3f(width, height, width), new Quaternionf());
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
        level.addFreshEntity(d);
        Scheduler.later(level, 2, () -> {
            d.setTransformationInterpolationDelay(0);
            d.setTransformationInterpolationDuration(ticks - 2);
            d.setTransformation(new Transformation(new Vector3f(-size / 2f, 0, -size / 2f), spin, new Vector3f(size, size, size), new Quaternionf()));
        });
        Scheduler.later(level, ticks + 1, d::discard);
    }

    /** A flat glowing tile on the ground used as an attack warning marker. */
    public static void marker(ServerLevel level, Vec3 center, BlockState state, float size, int lifeTicks) {
        Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        d.setBlockState(state);
        d.setPos(center.x, center.y + 0.02, center.z);
        d.setBrightnessOverride(new Brightness(15, 15));
        d.setTransformation(new Transformation(new Vector3f(-size / 2f, 0, -size / 2f), new Quaternionf(),
                new Vector3f(size, 0.02f, size), new Quaternionf()));
        level.addFreshEntity(d);
        Scheduler.later(level, lifeTicks, d::discard);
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
        level.addFreshEntity(d);
        return d;
    }

    /**
     * A copy of a block at its own position with a coloured outline that shows through walls (ore sense),
     * removed after {@code lifeTicks}.
     */
    public static void glowBlock(ServerLevel level, net.minecraft.core.BlockPos pos, BlockState state, int glowColor, int lifeTicks) {
        Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        d.setBlockState(state);
        d.setPos(pos.getX(), pos.getY(), pos.getZ());
        d.setTransformation(new Transformation(new Vector3f(0.04f, 0.04f, 0.04f), new Quaternionf(), new Vector3f(0.92f, 0.92f, 0.92f), new Quaternionf()));
        d.setBrightnessOverride(new Brightness(15, 15));
        d.setGlowingTag(true);
        d.setGlowColorOverride(glowColor);
        d.setViewRange(1.5f);
        level.addFreshEntity(d);
        Scheduler.later(level, lifeTicks, d::discard);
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
