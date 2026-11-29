package com.celestialascent.ruins;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The ruin site check ({@link SiteRules}): around a chunk's middle it samples the generator's terrain (never the world,
 * so it also works before a chunk exists), rates every candidate spot and returns the flattest acceptable one, or none.
 *
 * <p>A candidate is refused when the ground under its core is too uneven ({@link Reject#STEEP}), the land around rises
 * too high behind it ({@link Reject#MOUNTAIN_FACE}) or falls away too far ({@link Reject#CLIFF}), the water share does not
 * fit the rule ({@link Reject#WATER}), its height is out of range ({@link Reject#HEIGHT}) or too few of its samples lie in
 * the structure's biomes ({@link Reject#BIOME}). Of the rest the one with the lowest score wins: the spread counts most,
 * then a rise or drop around it, then its distance from the chunk's middle.
 */
public final class SiteSearch {
    private SiteSearch() {}

    /** The terrain as the site check sees it. */
    public interface Terrain {
        /** Height of the top solid block (water ignored). */
        int ground(int x, int z);

        /** Height of the top block, water included. */
        int surface(int x, int z);

        /** Whether the biome there is one the structure may stand in. */
        boolean biome(int x, int y, int z);
    }

    public enum Reject { STEEP, MOUNTAIN_FACE, CLIFF, WATER, HEIGHT, BIOME }

    /** A chosen spot: the core's middle, the floor height and how it rated. */
    public record Site(int x, int z, int y, int spread, int rise, int drop, float water, float score) {}

    /** Running totals over all site checks of this session (world generation cost, /celestialascent ruins stats). */
    public static final class Stats {
        public final AtomicLong nanos = new AtomicLong(), assembleNanos = new AtomicLong();
        public final AtomicInteger assembled = new AtomicInteger();
        public final AtomicInteger checks = new AtomicInteger(), accepted = new AtomicInteger(), samples = new AtomicInteger(),
                candidates = new AtomicInteger();
        public final Map<Reject, AtomicInteger> rejects = new EnumMap<>(Reject.class);

        public Stats() {
            for (Reject r : Reject.values()) rejects.put(r, new AtomicInteger());
        }

        @Override
        public String toString() {
            int n = Math.max(1, checks.get());
            StringBuilder sb = new StringBuilder();
            sb.append(checks.get()).append(" checks, ").append(accepted.get()).append(" accepted, ")
                    .append(String.format(java.util.Locale.ROOT, "%.2f ms avg, ", nanos.get() / 1e6 / n))
                    .append(samples.get() / n).append(" samples avg, ").append(candidates.get() / n).append(" candidates avg; refused:");
            rejects.forEach((r, c) -> sb.append(' ').append(r.name().toLowerCase(java.util.Locale.ROOT)).append('=').append(c.get()));
            sb.append(String.format(java.util.Locale.ROOT, "; %d jigsaw assemblies, %.2f ms avg", assembled.get(),
                    assembleNanos.get() / 1e6 / Math.max(1, assembled.get())));
            return sb.toString();
        }
    }

    public static final Stats STATS = new Stats();

    /** The generator's terrain for a structure context, sampled lazily and cached per column. */
    public static Terrain terrain(Structure.GenerationContext ctx) {
        return new Terrain() {
            private final Long2IntOpenHashMap ground = new Long2IntOpenHashMap(), surface = new Long2IntOpenHashMap();

            @Override
            public int ground(int x, int z) {
                return ground.computeIfAbsent(ChunkPos.asLong(x, z), k -> {
                    STATS.samples.incrementAndGet();
                    return ctx.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, ctx.heightAccessor(), ctx.randomState());
                });
            }

            @Override
            public int surface(int x, int z) {
                return surface.computeIfAbsent(ChunkPos.asLong(x, z), k ->
                        ctx.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, ctx.heightAccessor(), ctx.randomState()));
            }

            @Override
            public boolean biome(int x, int y, int z) {
                return ctx.validBiome().test(ctx.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z),
                        ctx.randomState().sampler()));
            }
        };
    }

    /** Candidate offsets from the chunk's middle, nearest first. */
    static List<int[]> candidates(SiteRules r) {
        int step = r.alignedSearchStep(), n = r.searchRadius() / step;
        List<int[]> out = new ArrayList<>();
        for (int i = -n; i <= n; i++) {
            for (int j = -n; j <= n; j++) {
                int dx = i * step, dz = j * step;
                if (dx * dx + dz * dz <= r.searchRadius() * r.searchRadius()) out.add(new int[]{dx, dz});
            }
        }
        out.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
        return out;
    }

    /** Grid offsets within a ring (rMin exclusive, rMax inclusive) on the sample grid. */
    static List<int[]> ring(int step, int rMin, int rMax) {
        int n = rMax / step;
        List<int[]> out = new ArrayList<>();
        for (int i = -n; i <= n; i++) {
            for (int j = -n; j <= n; j++) {
                int d2 = (i * i + j * j) * step * step;
                if (d2 <= rMax * rMax && (rMin < 0 || d2 > rMin * rMin)) out.add(new int[]{i * step, j * step});
            }
        }
        return out;
    }

    /** The value at a percentile of a sorted array. */
    static int pct(int[] sorted, double p) {
        return sorted[Math.min(sorted.length - 1, (int) (sorted.length * p))];
    }

    /** One rated candidate: the site, or why it was refused. */
    record Rated(Site site, Reject reject) {}

    /** Rates the candidate whose core is centred on (cx, cz). */
    static Rated rate(Terrain t, SiteRules r, int cx, int cz, int ox, int oz) {
        int step = r.sampleStep();
        if (r.fixedY().isPresent()) {
            int y = r.fixedY().get();
            return biomeShare(t, r, cx, cz, y) < r.biomeShare() ? new Rated(null, Reject.BIOME)
                    : new Rated(new Site(cx, cz, y, 0, 0, 0, 0, 0), null);
        }
        List<int[]> core = ring(step, -1, r.coreRadius());
        int[] h = new int[core.size()];
        boolean surfaceLevel = r.level() == SiteRules.Level.SURFACE;
        for (int k = 0; k < h.length; k++) {
            int x = cx + core.get(k)[0], z = cz + core.get(k)[1];
            h[k] = surfaceLevel ? t.surface(x, z) : t.ground(x, z);
        }
        int[] sorted = h.clone();
        Arrays.sort(sorted);
        int median = pct(sorted, 0.5), spread = pct(sorted, 0.9) - pct(sorted, 0.1);
        if (spread > r.maxSpread()) return new Rated(null, Reject.STEEP);
        // The water share on a coarser grid (a second terrain query per sample: only every other one).
        float water = 0;
        if (r.water() != SiteRules.Water.ANY) {
            List<int[]> coarse = ring(step * 2, -1, r.coreRadius());
            int wet = 0;
            for (int[] o : coarse) if (t.surface(cx + o[0], cz + o[1]) > t.ground(cx + o[0], cz + o[1])) wet++;
            water = wet / (float) coarse.size();
        }
        if (!r.water().accepts(water)) return new Rated(null, Reject.WATER);
        if (median < r.minY() || median > r.maxY()) return new Rated(null, Reject.HEIGHT);
        int rise = 0, drop = 0;
        if (r.outerRadius() > r.coreRadius()) {
            List<int[]> outer = ring(step * 2, r.coreRadius(), r.outerRadius()); // coarser: only rises and drops matter here
            int[] o = new int[outer.size()];
            for (int k = 0; k < o.length; k++) {
                int x = cx + outer.get(k)[0], z = cz + outer.get(k)[1];
                o[k] = r.level() == SiteRules.Level.SURFACE ? t.surface(x, z) : t.ground(x, z);
            }
            Arrays.sort(o);
            rise = Math.max(0, pct(o, 0.9) - median);
            drop = Math.max(0, median - pct(o, 0.1));
            if (rise > r.maxOuterRise()) return new Rated(null, Reject.MOUNTAIN_FACE);
            if (drop > r.maxOuterDrop()) return new Rated(null, Reject.CLIFF);
        }
        if (biomeShare(t, r, cx, cz, median) < r.biomeShare()) return new Rated(null, Reject.BIOME);
        double dist = Math.hypot(cx - ox, cz - oz);
        float score = (float) (spread * 4 + Math.max(0, rise - 4) + Math.max(0, drop - 4) + dist / 8);
        return new Rated(new Site(cx, cz, median, spread, rise, drop, water, score), null);
    }

    /** Share of the core's samples (every other one) whose biome fits, at height y. */
    static float biomeShare(Terrain t, SiteRules r, int cx, int cz, int y) {
        if (r.biomeShare() <= 0) return 1;
        List<int[]> core = ring(r.sampleStep() * 2, -1, r.coreRadius());
        int ok = 0;
        for (int[] o : core) if (t.biome(cx + o[0], y, cz + o[1])) ok++;
        return ok / (float) core.size();
    }

    /** Heights the quick biome check looks at (no terrain sampled: a biome reaches from the lowlands to the peaks). */
    static final int[] QUICK_Y = {64, 96, 140};

    /**
     * Whether the biome fits at the middle of any candidate, at a few fixed heights (or the fixed height): most chunks
     * are refused here cheaply, before any terrain is sampled.
     */
    static boolean anyBiome(Terrain t, SiteRules r, List<int[]> candidates, int ox, int oz) {
        for (int[] c : candidates) {
            int x = ox + c[0], z = oz + c[1];
            if (r.fixedY().isPresent()) {
                if (t.biome(x, r.fixedY().get(), z)) return true;
                continue;
            }
            for (int y : QUICK_Y) if (y >= r.minY() && y <= r.maxY() && t.biome(x, y, z)) return true;
        }
        return false;
    }

    /**
     * The best site around (ox, oz) (a chunk's middle), or empty. Counts into {@code stats} when given (rejects are
     * counted only for checks that find no site at all: the reason of the nearest candidate).
     */
    public static Optional<Site> find(Terrain t, SiteRules r, int ox, int oz, Stats stats) {
        long t0 = System.nanoTime();
        Site best = null;
        Reject first = null;
        int tried = 0;
        List<int[]> candidates = candidates(r);
        if (r.biomeShare() > 0 && !anyBiome(t, r, candidates, ox, oz)) {
            candidates = List.of(); // quick refusal: not one candidate's middle lies in a fitting biome
            first = Reject.BIOME;
        }
        for (int[] c : candidates) {
            tried++;
            Rated rated = rate(t, r, ox + c[0], oz + c[1], ox, oz);
            if (rated.site() == null) {
                if (first == null) first = rated.reject();
                continue;
            }
            if (best == null || rated.site().score() < best.score()) best = rated.site();
            if (best.spread() <= 1 && best.rise() <= 4 && best.drop() <= 4) break; // as good as it gets: stop looking
        }
        if (stats != null) {
            stats.nanos.addAndGet(System.nanoTime() - t0);
            stats.checks.incrementAndGet();
            stats.candidates.addAndGet(tried);
            if (best != null) stats.accepted.incrementAndGet();
            else if (first != null) stats.rejects.get(first).incrementAndGet();
        }
        return Optional.ofNullable(best);
    }
}
