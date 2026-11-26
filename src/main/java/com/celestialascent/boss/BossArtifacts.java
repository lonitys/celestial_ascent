package com.celestialascent.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a boss leaves standing in its arena, by tag ({@link CelestialBoss#artifacts()}): display spikes, groups of arena
 * edits and hazards, each with its own end. One call finds everything of a tag within a reach ({@link #zones}) and one
 * bursts all of it ({@link #burst}): the Frost Titan's shatter, a boss detonating its crystals.
 * <ul>
 *   <li><b>Edit groups</b> are found through the saved arena record ({@link ArenaEdits#positions}, by the tag given to
 *       {@link ArenaEdits#group}): they count after a reload too, and expire there ({@link ArenaEdits#set(BlockPos,
 *       BlockState, String, long)}). Their zones follow the blocks actually standing: each connected run of columns gets
 *       its own zone, so a broken or partly gone wall only reaches from what is left.</li>
 *   <li><b>Spikes</b> ({@link #spikes}) and <b>hazards</b> ({@link #hazard}) live in memory: after a reload they are gone,
 *       by design (Fx displays are dropped as they load, hazards are not saved).</li>
 * </ul>
 */
public final class BossArtifacts {
    private final CelestialBoss boss;
    private final List<Item> items = new ArrayList<>();

    /** Spikes or a hazard of one tag, with the zone they reach and when they are gone by themselves. */
    private record Item(String tag, List<Display.BlockDisplay> spikes, Hazard hazard, Telegraph zone, long until) {
        boolean alive(long now) {
            if (now >= until) return false;
            if (hazard != null) return !hazard.gone();
            if (spikes.isEmpty()) return true; // a wave whose spikes are still to rise
            for (Display.BlockDisplay d : spikes) {
                if (!d.isRemoved()) return true;
            }
            return false;
        }
    }

    BossArtifacts(CelestialBoss boss) {
        this.boss = boss;
    }

    /**
     * Display spikes (Fx.spike's return values) of a tag, standing until {@code until} (game time), reaching over
     * {@code zone} (e.g. {@code Telegraph.circle(c, r).grown(reach)}). The list is kept, not copied: a wave may add its
     * spikes as they rise.
     */
    public void spikes(String tag, List<Display.BlockDisplay> spikes, Telegraph zone, long until) {
        items.add(new Item(tag, spikes, null, zone, until));
    }

    /** A hazard of a tag, reaching {@code reach} blocks past its area. */
    public void hazard(String tag, Hazard hazard, double reach) {
        items.add(new Item(tag, List.of(), hazard, hazard.area().grown(reach), hazard.until()));
    }

    /** Whether anything of that tag stands: live spikes or hazards, or edits of the tag in the arena record. */
    public boolean any(String tag) {
        prune();
        for (Item i : items) {
            if (i.tag.equals(tag)) return true;
        }
        return !boss.arena().positions(tag).isEmpty();
    }

    /**
     * The zones within {@code reach} of everything of that tag standing now: each spike group's and hazard's zone, and
     * for the tag's edits one zone per connected run of standing columns ({@link #zonesAround}).
     */
    public List<Telegraph> zones(String tag, double reach) {
        prune();
        List<Telegraph> out = new ArrayList<>();
        for (Item i : items) {
            if (i.tag.equals(tag)) out.add(i.zone);
        }
        out.addAll(zonesAround(boss.arena().positions(tag), 0.6, reach));
        return out;
    }

    /**
     * Bursts everything of that tag now: spikes shatter (a few ice-like bits each, in their own block), hazards end,
     * and the tag's edits end as if they expired ({@link ArenaEdits#expire}), with the break particles of each column's
     * top block.
     */
    public void burst(String tag) {
        if (!(boss.level() instanceof ServerLevel level)) return;
        prune();
        for (Item i : new ArrayList<>(items)) {
            if (!i.tag.equals(tag)) continue;
            items.remove(i);
            for (Display.BlockDisplay d : i.spikes) {
                if (d.isRemoved()) continue;
                Vec3 p = d.position();
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, d.getBlockState()), p.x, p.y + 0.6, p.z, 8, 0.3, 0.5, 0.3, 0.15);
                d.discard();
            }
            if (i.hazard != null) i.hazard.discard();
        }
        Map<Long, BlockPos> tops = new HashMap<>();
        for (BlockPos p : boss.arena().positions(tag)) tops.merge(BlockPos.asLong(p.getX(), 0, p.getZ()), p, (a, b) -> a.getY() >= b.getY() ? a : b);
        for (BlockPos p : tops.values()) level.levelEvent(2001, p, Block.getId(level.getBlockState(p)));
        boss.arena().expire(tag);
    }

    private void prune() {
        long now = boss.level().getGameTime();
        items.removeIf(i -> !i.alive(now));
    }

    /**
     * The zones within {@code reach} of a set of blocks: the blocks' columns are grouped into runs that touch (by a side
     * or a corner), and each run gets one zone, {@link Telegraph#grown grown} by reach from the run's line (its two
     * farthest columns, {@code halfWidth} wide) or, for a single column, from a circle. Built for walls and rows of
     * pillars; a sprawling blob gets the line through its two farthest columns. Each zone lies at its run's lowest block.
     */
    public static List<Telegraph> zonesAround(List<BlockPos> blocks, double halfWidth, double reach) {
        Map<Long, Integer> lowest = new HashMap<>();
        for (BlockPos p : blocks) lowest.merge(BlockPos.asLong(p.getX(), 0, p.getZ()), p.getY(), Math::min);
        List<Telegraph> out = new ArrayList<>();
        java.util.Set<Long> left = new java.util.HashSet<>(lowest.keySet());
        while (!left.isEmpty()) {
            long start = left.iterator().next();
            left.remove(start);
            List<Long> run = new ArrayList<>();
            ArrayDeque<Long> queue = new ArrayDeque<>(List.of(start));
            while (!queue.isEmpty()) {
                long c = queue.poll();
                run.add(c);
                int x = BlockPos.getX(c), z = BlockPos.getZ(c);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        long n = BlockPos.asLong(x + dx, 0, z + dz);
                        if (left.remove(n)) queue.add(n);
                    }
                }
            }
            int y = Integer.MAX_VALUE;
            for (long c : run) y = Math.min(y, lowest.get(c));
            long a = run.get(0), b = run.get(0);
            double best = -1;
            for (long p : run) {
                for (long q : run) {
                    double d = sq(BlockPos.getX(p) - BlockPos.getX(q)) + sq(BlockPos.getZ(p) - BlockPos.getZ(q));
                    if (d > best) {
                        best = d;
                        a = p;
                        b = q;
                    }
                }
            }
            Vec3 pa = new Vec3(BlockPos.getX(a) + 0.5, y, BlockPos.getZ(a) + 0.5), pb = new Vec3(BlockPos.getX(b) + 0.5, y, BlockPos.getZ(b) + 0.5);
            if (best < 1e-6) {
                out.add(Telegraph.circle(pa, halfWidth).grown(reach));
            } else {
                Vec3 dir = pb.subtract(pa).normalize();
                out.add(Telegraph.line(pa.subtract(dir.scale(0.5)), pb.add(dir.scale(0.5)), halfWidth).grown(reach));
            }
        }
        return out;
    }

    private static double sq(double v) {
        return v * v;
    }
}
