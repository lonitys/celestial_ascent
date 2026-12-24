package com.celestialascent.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * Something spreading over the ground from a centre, ring by ring (a stage's freeze, cracks running out, a floor
 * crumbling): every block column within the radius, the ring of whole blocks of distance k after {@code k * step} ticks,
 * each handed to a column function that reports what it did. Runs through {@link CelestialBoss#laterUnlessDead}, since a
 * stage change is no attack. Refusal is decided for the whole area, never by its first ring:
 * <ul>
 *   <li>at once, without spreading, when the arena cannot change at all ({@link ArenaEdits#allowed()}: arena changes off,
 *       mob griefing off);</li>
 *   <li>else at the end, when fewer than {@code minShare} of the columns that had something to change could change
 *       (claims over most of it).</li>
 * </ul>
 * On refusal {@code onRefused} runs (the stand-in: a {@link Hazard} over the area), else {@code onDone}.
 *
 * <p>A refusal decided at the end is not all-or-nothing: the columns that did change stay changed, with the stand-in over
 * the whole area on top. That is accepted on purpose: each change is an ordinary arena edit in land that allowed it
 * (restored with the rest after the fight, like any edit), the land that refused is untouched either way, and taking the
 * changed columns back at the end would flicker the ground back mid-scene while the stand-in appears. A column function
 * must therefore leave every column in a state that is fine on its own (a snow layer, packed ice), never one that needs
 * its neighbours (half a structure).
 */
public final class SpreadingRings {
    private SpreadingRings() {}

    /** What a column function did with its column. */
    public enum Result { NOTHING, CHANGED, REFUSED }

    @FunctionalInterface
    public interface Column {
        /** Handles the column at (x, z), whose ground is looked for from height {@code fromY}. */
        Result apply(int x, int z, int fromY);
    }

    /**
     * The ticks per ring so that a spread of {@code radius} rings ends within {@code within} ticks (a stage change's
     * scene), at most {@code preferred} and at least 1.
     */
    public static int step(int radius, int within, int preferred) {
        if (radius <= 0) return preferred;
        return Mth.clamp(within / radius, 1, preferred);
    }

    /** Spreads over every column within {@code radius} of {@code centre} (its height is where the ground is looked for). */
    public static void spread(CelestialBoss boss, BlockPos centre, int radius, int step, double minShare, Column column,
                              Runnable onRefused, Runnable onDone) {
        if (!boss.arena().allowed()) {
            onRefused.run();
            return;
        }
        List<List<BlockPos>> rings = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                int ring = (int) Math.sqrt(dx * dx + dz * dz);
                while (rings.size() <= ring) rings.add(new ArrayList<>());
                rings.get(ring).add(centre.offset(dx, 0, dz));
            }
        }
        int[] counts = new int[2]; // columns with something to change, columns changed
        for (int k = 0; k < rings.size(); k++) {
            List<BlockPos> ring = rings.get(k);
            boolean last = k == rings.size() - 1;
            Runnable run = () -> {
                for (BlockPos c : ring) {
                    Result r = column.apply(c.getX(), c.getZ(), c.getY());
                    if (r != Result.NOTHING) counts[0]++;
                    if (r == Result.CHANGED) counts[1]++;
                }
                if (!last) return;
                if (counts[0] > 0 && counts[1] < counts[0] * minShare) onRefused.run();
                else onDone.run();
            };
            if (k == 0) run.run();
            else boss.laterUnlessDead(k * step, run);
        }
    }
}
