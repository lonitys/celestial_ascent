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
 *       the backdrop volumes go low, then to a silhouette ({@link FxForm#SILHOUETTE}), then the hero sheets, the
 *       farthest first, until it fits; less than {@link #UNDER} and the heroes, then the backdrops, the nearest first, get
 *       back what they lost while it still fits. In between nothing changes, so effects near the cut keep their quality.
 *       Lowering for distance or a lower setting happens at once;</li>
 *   <li>a hard ceiling, {@link #CEILING} times the budget: silhouettes are never dropped by the budget, so a flood of
 *       effects (64 arena-wide pools) could still cost millions of vertices; past the ceiling the farthest are left out
 *       ({@link Item#dropped}), forced ones too, until the rest fits under it. Only then is anything left out.</li>
 * </ul>
 */
public final class FxBudget {
    /** Beyond this many blocks effects are drawn in their low form (no spray or crystals), with a band around it. */
    public static final double LOD_DISTANCE = 64;
    /** Past this many blocks an effect goes low; it comes back under {@link #LOD_NEAR}. */
    public static final double LOD_FAR = LOD_DISTANCE + 4, LOD_NEAR = LOD_DISTANCE - 4;
    /** The decision keeps while the effects together are within these shares of the budget. */
    public static final double OVER = 1.1, UNDER = 0.8;
    /** The most the effects in view may cost, as a share of the budget: past it the farthest are not drawn at all. */
    public static final double CEILING = 3;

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
        boolean far, silhouette, dropped;
        FxQuality quality, wanted;
        private final int[] costs = new int[FxQuality.values().length * FxForm.values().length];

        public Item(Spec spec) {
            this.spec = spec;
            Arrays.fill(costs, -1);
        }

        /**
         * The same effect with new ends ({@code spec}: re-aimed, {@code Fx2.Handle#aim}): what was decided for it so far
         * (its quality, form, distance, whether it was seen) carries over, so a beam re-aimed every tick keeps the quality
         * the budget gave it; only its cost is worked out again (it follows its ends).
         */
        public Item reaimed(Spec spec) {
            Item it = new Item(spec);
            it.distance = distance;
            it.visible = visible;
            it.live = live;
            it.far = far;
            it.silhouette = silhouette;
            it.dropped = dropped;
            it.quality = quality;
            it.wanted = wanted;
            return it;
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

        /** Left out this tick: even as silhouettes the effects in view cost more than the {@link #CEILING}. */
        public boolean dropped() {
            return dropped;
        }

        /** The form it is drawn in: a silhouette, the low form (low quality or far), or all of it. */
        public FxForm form() {
            return silhouette ? FxForm.SILHOUETTE : quality == FxQuality.LOW || far ? FxForm.PLAIN : FxForm.FULL;
        }

        boolean forced() {
            return spec.quality() != 0;
        }

        /**
         * A backdrop: a volume (snow, rain, embers round the arena): lowered before any hero sheet, raised after them. A
         * camera standing in one has it at distance 0, so by distance alone it was never the first to go.
         */
        public boolean backdrop() {
            return spec.kind() == com.celestialascent.core.Fx2.Kind.VOLUME;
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
    private int dropped;

    /** The cost of the effects counted at the last decision (after it), the ones left out not counted. */
    public long total() {
        return total;
    }

    /** How many effects the last decision left out ({@link #CEILING}). */
    public int dropped() {
        return dropped;
    }

    /** One decision over every effect, with the client's quality {@code base} (its budget). */
    public void decide(Iterable<Item> items, FxQuality base, Estimator est) {
        order.clear();
        dropped = 0;
        for (Item it : items) {
            it.dropped = false;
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
            // the backdrop (volumes: the camera often stands in one, at distance 0) goes low, then to a silhouette, before
            // any hero sheet; then the heroes, the farthest first, low and then silhouettes
            for (int pass = 0; pass < 2; pass++) {
                boolean backdrop = pass == 0;
                for (int i = order.size() - 1; i >= 0 && sum > budget; i--) {
                    Item it = order.get(i);
                    if (it.backdrop() != backdrop || it.forced() || it.quality == FxQuality.LOW) continue;
                    sum -= it.cost(est);
                    it.quality = FxQuality.LOW;
                    sum += it.cost(est);
                }
                for (int i = order.size() - 1; i >= 0 && sum > budget; i--) {
                    Item it = order.get(i);
                    if (it.backdrop() != backdrop || it.forced() || it.silhouette) continue;
                    sum -= it.cost(est);
                    it.silhouette = true;
                    sum += it.cost(est);
                }
            }
            for (int i = order.size() - 1; i >= 0 && sum > budget * CEILING; i--) { // past the ceiling: the farthest go
                Item it = order.get(i);
                sum -= it.cost(est);
                it.dropped = true;
                dropped++;
            }
        } else if (sum < budget * UNDER) {
            raise:
            for (int pass = 0; pass < 4; pass++) { // silhouettes back first, then qualities; the heroes first, the nearest first
                for (Item it : order) {
                    boolean backdropPass = pass == 1 || pass == 3;
                    if (it.backdrop() != backdropPass) continue;
                    boolean silhouettes = pass < 2;
                    if (silhouettes ? !it.silhouette : it.quality == it.wanted) continue;
                    long before = it.cost(est);
                    FxQuality q = it.quality;
                    if (silhouettes) it.silhouette = false;
                    else it.quality = it.wanted;
                    long delta = it.cost(est) - before;
                    if (sum + delta > budget) { // the nearest that does not fit holds the rest back
                        if (silhouettes) it.silhouette = true;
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
