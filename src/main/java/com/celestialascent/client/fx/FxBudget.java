package com.celestialascent.client.fx;

import com.celestialascent.core.Fx2.Spec;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Which quality and form each effect is drawn at, decided once per client tick ({@link FxRenderer}), never per frame:
 * pure bookkeeping, so the rules are tested on the server (Fx2PaintTests).
 * <ul>
 *   <li>the client's setting, or the spec's forced quality (the showcase's), which is never lowered;</li>
 *   <li>low past {@link #LOD_FAR} blocks, back only under {@link #LOD_NEAR} (one standing at 64 does not flip);</li>
 *   <li>the frame's budget ({@link FxQuality#budget}) over the effects seen last frame: more than {@link #OVER} of it and
 *       the farthest go low, then to a silhouette ({@link FxForm#SILHOUETTE}), until it fits; less than {@link #UNDER}
 *       and the nearest get back what they lost while it still fits. In between nothing changes, so effects near the cut
 *       keep their quality. Lowering for distance or a lower setting happens at once; nothing is ever left out.</li>
 * </ul>
 */
public final class FxBudget {
    /** Past this many blocks an effect goes low; it comes back under {@link #LOD_NEAR}. */
    public static final double LOD_FAR = FxRenderer.LOD_DISTANCE + 4, LOD_NEAR = FxRenderer.LOD_DISTANCE - 4;
    /** The decision keeps while the effects together are within these shares of the budget. */
    public static final double OVER = 1.1, UNDER = 0.8;

    /** What an effect costs at a quality and form (vertices: {@link FxPainters#estimate}). */
    @FunctionalInterface
    public interface Estimator {
        int estimate(Spec spec, FxQuality quality, FxForm form);
    }

    /** One effect's standing between ticks. */
    public static final class Item {
        public final Spec spec;
        /** Its distance from the camera (blocks, to its box), set before each decision. */
        public double distance;
        /** Seen in the last frame (only those count against the budget); still running (not fading out). */
        public boolean visible = true, live = true;
        boolean far, silhouette;
        FxQuality quality, wanted;
        private final int[] costs = new int[FxQuality.values().length * FxForm.values().length];

        public Item(Spec spec) {
            this.spec = spec;
            Arrays.fill(costs, -1);
        }

        /** Drawn at (null before its first decision). */
        public FxQuality quality() {
            return quality;
        }

        /** What it would be drawn at with room in the budget. */
        public FxQuality wanted() {
            return wanted;
        }

        public boolean far() {
            return far;
        }

        public boolean silhouette() {
            return silhouette;
        }

        /** The form it is drawn in: a silhouette, the low form (low quality or far), or all of it. */
        public FxForm form() {
            return silhouette ? FxForm.SILHOUETTE : quality == FxQuality.LOW || far ? FxForm.PLAIN : FxForm.FULL;
        }

        boolean forced() {
            return spec.quality() != 0;
        }

        /** Its cost now, each estimate worked out once. */
        int cost(Estimator est) {
            FxForm form = form();
            int k = quality.ordinal() * FxForm.values().length + form.ordinal();
            if (costs[k] < 0) costs[k] = est.estimate(spec, quality, form);
            return costs[k];
        }

        /** Its quality before the first decision (it came between two ticks): the setting, the distance, its own. */
        public void first(FxQuality base) {
            far = distance > LOD_FAR;
            FxQuality forced = FxQuality.forced(spec.quality());
            wanted = quality = forced != null ? forced : far ? FxQuality.LOW : base;
        }
    }

    private final List<Item> order = new ArrayList<>();
    private static final Comparator<Item> NEAREST = Comparator.comparingDouble(i -> i.distance);
    private long total;

    /** The cost of the effects counted at the last decision (after it). */
    public long total() {
        return total;
    }

    /** One decision over every effect, with the client's quality {@code base} (its budget). */
    public void decide(Iterable<Item> items, FxQuality base, Estimator est) {
        order.clear();
        for (Item it : items) {
            it.far = it.far ? it.distance > LOD_NEAR : it.distance > LOD_FAR;
            FxQuality forced = FxQuality.forced(it.spec.quality());
            it.wanted = forced != null ? forced : it.far ? FxQuality.LOW : base;
            // lower right away (farther, a lower setting, a new effect); higher only when the budget has room, below
            if (it.quality == null || forced != null || it.wanted.ordinal() < it.quality.ordinal()) it.quality = it.wanted;
            if (forced != null) it.silhouette = false;
            if (it.visible && it.live) order.add(it);
        }
        order.sort(NEAREST);
        long sum = 0;
        for (Item it : order) sum += it.cost(est);
        int budget = base.budget;
        if (sum > budget * OVER) {
            for (int i = order.size() - 1; i >= 0 && sum > budget; i--) { // the farthest go low
                Item it = order.get(i);
                if (it.forced() || it.quality == FxQuality.LOW) continue;
                sum -= it.cost(est);
                it.quality = FxQuality.LOW;
                sum += it.cost(est);
            }
            for (int i = order.size() - 1; i >= 0 && sum > budget; i--) { // then to a silhouette
                Item it = order.get(i);
                if (it.forced() || it.silhouette) continue;
                sum -= it.cost(est);
                it.silhouette = true;
                sum += it.cost(est);
            }
        } else if (sum < budget * UNDER) {
            raise:
            for (int pass = 0; pass < 2; pass++) { // silhouettes back first, then qualities; the nearest first
                for (Item it : order) {
                    if (pass == 0 ? !it.silhouette : it.quality == it.wanted) continue;
                    long before = it.cost(est);
                    FxQuality q = it.quality;
                    if (pass == 0) it.silhouette = false;
                    else it.quality = it.wanted;
                    long delta = it.cost(est) - before;
                    if (sum + delta > budget) { // the nearest that does not fit holds the rest back
                        if (pass == 0) it.silhouette = true;
                        else it.quality = q;
                        break raise;
                    }
                    sum += delta;
                }
            }
        }
        total = sum;
    }
}
