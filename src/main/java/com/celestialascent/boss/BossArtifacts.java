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
     * or a corner), and each run gets one zone, {@link Telegraph#grown grown} by reach from the run's line ({@code
     * halfWidth} wide) or, for a single column, from a circle. The line runs along the run's long axis (the principal
     * axis of its column centres) from its first column to its last along that axis, half a block past each: along a
     * wall, a row of pillars or a thick diagonal wall it is the wall's own line; a sprawling blob gets the line along its
     * longest extent. Linear in the number of columns (a grid search for the runs, one pass for the axis, one for its
     * ends), so a big tagged area costs no more than its size. Each zone lies at its run's lowest block.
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
            out.add(runZone(run, lowest, halfWidth, reach));
        }
        return out;
    }

    /** One run's zone ({@link #zonesAround}): a circle for a single column, else the line along its principal axis. */
    private static Telegraph runZone(List<Long> run, Map<Long, Integer> lowest, double halfWidth, double reach) {
        int y = Integer.MAX_VALUE;
        double mx = 0, mz = 0;
        for (long c : run) {
            y = Math.min(y, lowest.get(c));
            mx += BlockPos.getX(c) + 0.5;
            mz += BlockPos.getZ(c) + 0.5;
        }
        mx /= run.size();
        mz /= run.size();
        double sxx = 0, szz = 0, sxz = 0;
        for (long c : run) {
            double dx = BlockPos.getX(c) + 0.5 - mx, dz = BlockPos.getZ(c) + 0.5 - mz;
            sxx += dx * dx;
            szz += dz * dz;
            sxz += dx * dz;
        }
        // The principal axis of the column centres: the direction of their largest spread.
        double angle = 0.5 * Math.atan2(2 * sxz, sxx - szz);
        double ux = Math.cos(angle), uz = Math.sin(angle);
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (long c : run) {
            double along = (BlockPos.getX(c) + 0.5 - mx) * ux + (BlockPos.getZ(c) + 0.5 - mz) * uz;
            lo = Math.min(lo, along);
            hi = Math.max(hi, along);
        }
        if (hi - lo < 1e-6) return Telegraph.circle(new Vec3(mx, y, mz), halfWidth).grown(reach);
        Vec3 a = new Vec3(mx + ux * (lo - 0.5), y, mz + uz * (lo - 0.5));
        Vec3 b = new Vec3(mx + ux * (hi + 0.5), y, mz + uz * (hi + 0.5));
        return Telegraph.line(a, b, halfWidth).grown(reach);
    }
}
