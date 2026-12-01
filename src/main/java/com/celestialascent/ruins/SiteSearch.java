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
 * so it also works before a chunk exists, and off the server thread), rates the candidate spots and returns the flattest
 * acceptable one, or none. A terrain sample costs about a millisecond, so every candidate first gets a coarse look from 9
 * samples ({@link #coarse}) and only the promising ones the full rating; {@link RuinStructure} caches the result per
 * chunk, so world generation, structure checks (maps, /locate) and retrogen share one search.
 *
 * <p>A candidate is refused when the ground under its core is too uneven ({@link Reject#STEEP}), the land around rises
 * too high behind it ({@link Reject#MOUNTAIN_FACE}) or falls away too far ({@link Reject#CLIFF}), the water share does not
 * fit the rule ({@link Reject#WATER}), its height is out of range ({@link Reject#HEIGHT}) or too few of its samples lie in
 * the structure's biomes ({@link Reject#BIOME}); with {@code void: ignore} (End islands) also when too few of its core's
 * samples are solid ground ({@link Reject#VOID}), while void samples are left out of the spread, rise and drop. Of the
 * rest the one with the lowest score wins: the spread counts most, then a rise or drop around it, then its distance from
 * the chunk's middle.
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

        /** The world's bottom: a column over the void reads its ground at or under it. */
        default int bottom() {
            return Integer.MIN_VALUE / 2;
        }

        /**
         * Whether the generator's block at height {@code y} is a fluid or air and the {@code above} blocks over it are air
         * (the {@code open} rule at a fixed height: the Nether's lava sea, not its rock). Open everywhere unless told.
         */
        default boolean open(int x, int y, int z, int above) {
            return true;
        }
    }

    /**
     * Why a candidate was refused; {@code CLOSED}: at its fixed height the land is rock, not open (the {@code open} rule);
     * {@code LOW}: the core lies under the land round it (the {@code high_ground} rule).
     */
    public enum Reject { STEEP, MOUNTAIN_FACE, CLIFF, WATER, HEIGHT, BIOME, VOID, CLOSED, LOW }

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
                    .append(samples.get() / n).append(" samples avg, ")
                    .append(String.format(java.util.Locale.ROOT, "%.1f", candidates.get() / (double) n)).append(" fully rated avg; refused:");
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

            @Override
            public int bottom() {
                return ctx.heightAccessor().getMinBuildHeight();
            }

            private final it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap open = new it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap();

            @Override
            public boolean open(int x, int y, int z, int above) {
                return open.computeIfAbsent(ChunkPos.asLong(x, z), k -> {
                    STATS.samples.incrementAndGet();
                    var column = ctx.chunkGenerator().getBaseColumn(x, z, ctx.heightAccessor(), ctx.randomState());
                    var at = column.getBlock(y);
                    if (!at.isAir() && at.getFluidState().isEmpty()) return false;
                    for (int dy = 1; dy <= above; dy++) if (!column.getBlock(y + dy).isAir()) return false;
                    return true;
                });
            }
        };
    }

    /** The share of the given sample offsets round (cx, cz) that are open at height y ({@link Terrain#open}). */
    static float openShare(Terrain t, SiteRules r, int cx, int cz, int y, List<int[]> offsets) {
        if (offsets.isEmpty()) return 1;
        int n = 0;
        for (int[] o : offsets) if (t.open(cx + o[0], y, cz + o[1], r.open().above())) n++;
        return n / (float) offsets.size();
    }

    /**
     * The solid samples of a set of heights, sorted ({@code void: ignore}): those over the world's bottom and at most
     * {@code depth} under the median of those. Every sample, sorted, when the rule counts the void as a drop.
     */
    static int[] solid(Terrain t, SiteRules r, int[] heights) {
        int[] sorted = heights.clone();
        Arrays.sort(sorted);
        if (!r.voids().ignore()) return sorted;
        int bottom = t.bottom(), from = 0;
        while (from < sorted.length && sorted[from] <= bottom) from++;
        if (from == sorted.length) return new int[0];
        int median = sorted[from + (sorted.length - from) / 2];
        while (from < sorted.length && sorted[from] < median - r.voids().depth()) from++;
        return Arrays.copyOfRange(sorted, from, sorted.length);
    }

    /** Whether a sample is over the void ({@code void: ignore}) next to land whose median height is {@code median}. */
    static boolean overVoid(Terrain t, SiteRules r, int height, int median) {
        return r.voids().ignore() && (height <= t.bottom() || height < median - r.voids().depth());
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

    /** The value at a percentile of a sorted array (which must not be empty: the rules' codec makes sure every ring has samples). */
    static int pct(int[] sorted, double p) {
        if (sorted.length == 0) throw new IllegalArgumentException("no samples to take a percentile of");
        return sorted[Math.min(sorted.length - 1, (int) (sorted.length * p))];
    }

    /** One rated candidate: the site, or why it was refused. */
    record Rated(Site site, Reject reject) {}

    /**
     * Rates the candidate whose core is centred on (cx, cz). A candidate whose middle is off the structure's biomes is
     * refused (BIOME) as soon as its floor height is known: vanilla checks the biome there (Structure.isValidBiome at the
     * start's position) and would drop the whole cell; refused here, the search moves on to its next candidate (R-2a,
     * second fix round).
     */
    static Rated rate(Terrain t, SiteRules r, int cx, int cz, int ox, int oz) {
        int step = r.sampleStep();
        if (r.fixedY().isPresent()) {
            int y = r.fixedY().get();
            if (r.biomeShare() > 0 && !t.biome(cx, y, cz)) return new Rated(null, Reject.BIOME);
            if (biomeShare(t, r, cx, cz, y) < r.biomeShare()) return new Rated(null, Reject.BIOME);
            if (!r.open().on()) return new Rated(new Site(cx, cz, y, 0, 0, 0, 0, 0), null);
            // The open rule (the lava sea): enough of the core open at the floor's height, and of the ring round it.
            float core = openShare(t, r, cx, cz, y, ring(step, -1, r.coreRadius()));
            if (core < r.open().coreShare()) return new Rated(null, Reject.CLOSED);
            float outer = r.outerRadius() > r.coreRadius() ? openShare(t, r, cx, cz, y, ring(step * 2, r.coreRadius(), r.outerRadius())) : 1;
            if (outer < r.open().outerShare()) return new Rated(null, Reject.CLOSED);
            float score = (float) ((1 - core) * 20 + (1 - outer) * 8 + Math.hypot(cx - ox, cz - oz) / 8);
            return new Rated(new Site(cx, cz, y, 0, 0, 0, 0, score), null);
        }
        List<int[]> core = ring(step, -1, r.coreRadius());
        int[] h = new int[core.size()];
        boolean surfaceLevel = r.level() == SiteRules.Level.SURFACE;
        for (int k = 0; k < h.length; k++) {
            int x = cx + core.get(k)[0], z = cz + core.get(k)[1];
            h[k] = surfaceLevel ? t.surface(x, z) : t.ground(x, z);
        }
        // Over the void (void: ignore) only the solid samples count, and there must be enough of them.
        int[] sorted = solid(t, r, h);
        if (sorted.length == 0 || r.voids().ignore() && sorted.length < r.voids().minSolid() * h.length) return new Rated(null, Reject.VOID);
        int median = pct(sorted, 0.5), spread = pct(sorted, 0.9) - pct(sorted, 0.1);
        if (spread > r.maxSpread()) return new Rated(null, Reject.STEEP);
        // The water share on a coarser grid (a second terrain query per sample: only every other one).
        float water = 0;
        if (r.water() != SiteRules.Water.ANY) {
            List<int[]> coarse = ring(step * 2, -1, r.coreRadius());
            int wet = 0, counted = 0;
            for (int[] o : coarse) {
                int g = t.ground(cx + o[0], cz + o[1]);
                if (overVoid(t, r, g, median)) continue;
                counted++;
                if (t.surface(cx + o[0], cz + o[1]) > g) wet++;
            }
            water = wet / (float) Math.max(1, counted);
        }
        if (!r.water().accepts(water)) return new Rated(null, Reject.WATER);
        if (median < r.minY() || median > r.maxY()) return new Rated(null, Reject.HEIGHT);
        if (r.biomeShare() > 0 && !t.biome(cx, median, cz)) return new Rated(null, Reject.BIOME);
        int rise = 0, drop = 0, above = 0;
        // Coarser: only rises and drops matter here. Empty (no check) when the ring holds no sample (the codec refuses that).
        List<int[]> outer = r.outerRadius() > r.coreRadius() ? ring(step * 2, r.coreRadius(), r.outerRadius()) : List.of();
        if (!outer.isEmpty()) {
            int[] o = new int[outer.size()];
            int n = 0;
            for (int[] off : outer) {
                int x = cx + off[0], z = cz + off[1];
                int v = r.level() == SiteRules.Level.SURFACE ? t.surface(x, z) : t.ground(x, z);
                if (!overVoid(t, r, v, median)) o[n++] = v; // void: ignore leaves the island's edge out, it is no cliff
            }
            if (n > 0) {
                o = Arrays.copyOf(o, n);
                Arrays.sort(o);
                rise = Math.max(0, pct(o, 0.9) - median);
                drop = Math.max(0, median - pct(o, 0.1));
                if (rise > r.maxOuterRise()) return new Rated(null, Reject.MOUNTAIN_FACE);
                if (drop > r.maxOuterDrop()) return new Rated(null, Reject.CLIFF);
                above = median - pct(o, 0.5); // the high ground rule: over (or under) the ring's median
                if (-above > r.highGround().maxBelow()) return new Rated(null, Reject.LOW);
            }
        }
        if (biomeShare(t, r, cx, cz, median) < r.biomeShare()) return new Rated(null, Reject.BIOME);
        double dist = Math.hypot(cx - ox, cz - oz);
        float score = (float) (spread * 4 + Math.max(0, rise - 4) + Math.max(0, drop - 4) + dist / 8 - r.highGround().weight() * above);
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
     * A first look at a candidate from {@link #COARSE} samples (a 3 x 3 grid inside its core, on the full rating's sample
     * grid, so the full rating reuses them): refused (with the reason) when it is clearly too steep, too wet or dry, out of
     * height or out of the biomes; else its rough score (lower is better). Lenient on purpose: the full rating decides.
     */
    static Rated coarse(Terrain t, SiteRules r, int cx, int cz, int ox, int oz) {
        if (r.fixedY().isPresent() && r.open().on()) {
            // The open rule's first look: 9 samples inside the core (leniently: the full rating decides).
            int step = r.sampleStep() * 2, a = step * Math.max(1, Math.round(r.coreRadius() * 0.55f / step)), open = 0;
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (t.open(cx + i * a, r.fixedY().get(), cz + j * a, r.open().above())) open++;
            if (open < Math.floor((r.open().coreShare() - 0.25f) * COARSE)) return new Rated(null, Reject.CLOSED);
            if (biomeShare(t, r, cx, cz, r.fixedY().get()) < r.biomeShare()) return new Rated(null, Reject.BIOME);
            return new Rated(new Site(cx, cz, r.fixedY().get(), 0, 0, 0, 0, (float) ((COARSE - open) * 2 + Math.hypot(cx - ox, cz - oz) / 8)), null);
        }
        if (r.fixedY().isPresent()) return rate(t, r, cx, cz, ox, oz); // no terrain sampled anyway
        int step = r.sampleStep() * 2; // on the water grid too (every other sample)
        int a = step * Math.max(1, Math.round(r.coreRadius() * 0.55f / step));
        boolean surfaceLevel = r.level() == SiteRules.Level.SURFACE;
        int[] h = new int[COARSE];
        int wet = 0, k = 0;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                int x = cx + i * a, z = cz + j * a;
                int g = t.ground(x, z);
                if (r.water() != SiteRules.Water.ANY || surfaceLevel) {
                    int sf = t.surface(x, z);
                    if (sf > g) wet++;
                    h[k++] = surfaceLevel ? sf : g;
                } else {
                    h[k++] = g;
                }
            }
        }
        int[] sorted = solid(t, r, h);
        // void: ignore: enough solid samples (leniently: the full rating decides), the spread over those.
        if (sorted.length == 0 || r.voids().ignore() && sorted.length < Math.max(1, Math.floor((r.voids().minSolid() - 0.25f) * COARSE))) {
            return new Rated(null, Reject.VOID);
        }
        int n = sorted.length;
        int trimmed = n >= 5 ? sorted[n - 2] - sorted[1] : sorted[n - 1] - sorted[0], median = sorted[n / 2];
        if (trimmed > r.maxSpread() + 2) return new Rated(null, Reject.STEEP);
        boolean waterOff = switch (r.water()) {
            case DRY -> wet >= 3;
            case SUBMERGED -> COARSE - wet >= 3;
            default -> false;
        };
        if (waterOff) return new Rated(null, Reject.WATER);
        if (median < r.minY() - r.maxSpread() || median > r.maxY() + r.maxSpread()) return new Rated(null, Reject.HEIGHT);
        if (r.biomeShare() > 0) {
            int ok = 0;
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (t.biome(cx + i * a, median, cz + j * a)) ok++;
            if (ok < Math.floor((r.biomeShare() - 0.34f) * COARSE)) return new Rated(null, Reject.BIOME);
        }
        float score = (float) (trimmed * 4 + Math.hypot(cx - ox, cz - oz) / 8);
        return new Rated(new Site(cx, cz, median, trimmed, 0, 0, wet / (float) COARSE, score), null);
    }

    /** Samples of the coarse first look ({@link #coarse}). */
    static final int COARSE = 9;
    /** Once a site is accepted, at most this many candidates get the full rating (best coarse scores first). */
    static final int MAX_FULL = 3;

    /**
     * The best site around (ox, oz) (a chunk's middle), or empty. Every candidate first gets the coarse look
     * ({@link #coarse}); those that pass get the full rating in order of their coarse score, until one is as good as it
     * gets, or {@link #MAX_FULL} have been rated with a site among them. Counts into {@code stats} when given (rejects
     * are counted only for checks that find no site at all: the reason of the nearest candidate).
     */
    public static Optional<Site> find(Terrain t, SiteRules r, int ox, int oz, Stats stats) {
        return find(t, r, ox, oz, stats, s -> true);
    }

    /**
     * {@link #find(Terrain, SiteRules, int, int, Stats)} with one more test of a rated site ({@code also}: the ruin's solid
     * zones, {@link RuinStructure#zonesSolid}): a site it refuses counts as refused for the void.
     */
    public static Optional<Site> find(Terrain t, SiteRules r, int ox, int oz, Stats stats, java.util.function.Predicate<Site> also) {
        long t0 = System.nanoTime();
        Site best = null;
        Reject first = null;
        int tried = 0;
        List<int[]> candidates = candidates(r);
        if (r.biomeShare() > 0 && !anyBiome(t, r, candidates, ox, oz)) {
            candidates = List.of(); // quick refusal: not one candidate's middle lies in a fitting biome
            first = Reject.BIOME;
        }
        List<Site> passed = new ArrayList<>();
        for (int[] c : candidates) {
            Rated rough = coarse(t, r, ox + c[0], oz + c[1], ox, oz);
            if (rough.site() == null) {
                if (first == null) first = rough.reject();
                continue;
            }
            passed.add(rough.site());
        }
        passed.sort(Comparator.comparingDouble(Site::score));
        for (Site c : passed) {
            if (best != null && tried >= MAX_FULL) break;
            tried++;
            Rated rated = rate(t, r, c.x(), c.z(), ox, oz);
            if (rated.site() != null && !also.test(rated.site())) rated = new Rated(null, Reject.VOID);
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
