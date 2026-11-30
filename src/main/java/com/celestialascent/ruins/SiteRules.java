package com.celestialascent.ruins;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;

import java.util.Optional;

/**
 * Where a ruin may stand ({@link RuinStructure}, the {@code "site"} object of its structure JSON). Every field is
 * optional; the defaults suit a dry overworld ruin on fairly flat land.
 *
 * <ul>
 *   <li>{@code search_radius}, {@code search_step}: the core may move this far (blocks) from the chunk's middle, in steps
 *       of this size, to the flattest acceptable spot.</li>
 *   <li>{@code core_radius}, {@code sample_step}: the ground under the core is sampled within this radius on a grid of
 *       this step.</li>
 *   <li>{@code max_spread}: the ground under the core may vary by at most this much (10th to 90th percentile, so a lone
 *       tree or hole does not count).</li>
 *   <li>{@code outer_radius}, {@code max_outer_rise}, {@code max_outer_drop}: around the core, out to this radius, the
 *       land may rise at most so far above the core's ground (no mountain face behind it) and fall at most so far below
 *       it (no cliff edge in front of it); 90th and 10th percentile. The ring between core_radius and outer_radius must
 *       hold at least one sample of its grid (twice sample_step), or the codec refuses the rules; outer_radius equal to
 *       core_radius (or less) turns the check off.</li>
 *   <li>{@code water}: {@code dry} (at most 10 % of the core's samples under water), {@code shore} (25 to 75 %),
 *       {@code submerged} (at least 90 %) or {@code any}.</li>
 *   <li>{@code level}: the core's floor goes at the median {@code ground} (the solid floor, also under water) or at the
 *       median {@code surface} (the water's top where there is water).</li>
 *   <li>{@code biome_share}: at least this share of the core's samples must be in the structure's biomes (the biome at
 *       the core's middle alone is checked by vanilla too).</li>
 *   <li>{@code min_y}, {@code max_y}: the core's floor must lie in this range (highland ruins: a high {@code min_y}).</li>
 *   <li>{@code fixed_y}: the floor goes at exactly this height and the terrain is not sampled (the Nether's lava sea:
 *       31); only the biome share is checked.</li>
 *   <li>{@code void} ({@link VoidRule}, End islands): {@code {"mode": "ignore", "depth": 24, "min_solid": 0.8}} counts a
 *       sample with no ground within {@code depth} blocks under the solid samples' median (the void reads as the world's
 *       bottom) as missing, not as a drop: the spread, rise and drop are taken over the solid samples only, and at least
 *       {@code min_solid} of the core's samples must be solid. The default ({@code "drop"}) counts every sample, so a site
 *       near an island's edge is refused as a cliff.</li>
 *   <li>{@code open} ({@link OpenRule}, with {@code fixed_y}: the Nether's lava sea, R-2a): {@code {"above": 8,
 *       "core_share": 0.85, "outer_share": 0.5}} wants the generator's block at {@code fixed_y} to be a fluid or air with
 *       {@code above} blocks of air over it (the lava sea, not the netherrack round it) on at least {@code core_share} of
 *       the core's samples and {@code outer_share} of the ring's out to {@code outer_radius}. Off by default; only with
 *       {@code fixed_y} (the codec refuses it without).</li>
 *   <li>{@code high_ground} ({@link HighGround}, R-2a fix round: the storm shrine on a ridge or a shoulder):
 *       {@code {"max_below": 1, "weight": 1.5}} refuses a site whose core's median ground lies more than {@code max_below}
 *       under the median of the ring round it (out to {@code outer_radius}: in a hollow or at a slope's foot), and prefers
 *       the higher candidates by {@code weight} per block of height over the ring's median. Off by default.</li>
 * </ul>
 */
public record SiteRules(int searchRadius, int searchStep, int coreRadius, int sampleStep, int maxSpread, int outerRadius,
                        int maxOuterRise, int maxOuterDrop, Water water, Level level, float biomeShare, int minY, int maxY,
                        Optional<Integer> fixedY, VoidRule voids, OpenRule open, HighGround highGround) {

    /** The rules without a high ground rule. */
    public SiteRules(int searchRadius, int searchStep, int coreRadius, int sampleStep, int maxSpread, int outerRadius, int maxOuterRise,
                     int maxOuterDrop, Water water, Level level, float biomeShare, int minY, int maxY, Optional<Integer> fixedY, VoidRule voids,
                     OpenRule open) {
        this(searchRadius, searchStep, coreRadius, sampleStep, maxSpread, outerRadius, maxOuterRise, maxOuterDrop, water, level, biomeShare, minY,
                maxY, fixedY, voids, open, HighGround.NONE);
    }

    /** The rules without an open rule (no openness asked at a fixed height). */
    public SiteRules(int searchRadius, int searchStep, int coreRadius, int sampleStep, int maxSpread, int outerRadius, int maxOuterRise,
                     int maxOuterDrop, Water water, Level level, float biomeShare, int minY, int maxY, Optional<Integer> fixedY, VoidRule voids) {
        this(searchRadius, searchStep, coreRadius, sampleStep, maxSpread, outerRadius, maxOuterRise, maxOuterDrop, water, level, biomeShare, minY,
                maxY, fixedY, voids, OpenRule.NONE);
    }

    /** The rules without a void rule (every sample counts, as before islands were known). */
    public SiteRules(int searchRadius, int searchStep, int coreRadius, int sampleStep, int maxSpread, int outerRadius, int maxOuterRise,
                     int maxOuterDrop, Water water, Level level, float biomeShare, int minY, int maxY, Optional<Integer> fixedY) {
        this(searchRadius, searchStep, coreRadius, sampleStep, maxSpread, outerRadius, maxOuterRise, maxOuterDrop, water, level, biomeShare, minY,
                maxY, fixedY, VoidRule.DROP);
    }

    /**
     * How samples over the void count ({@code "void"}): {@code drop} (default) takes every sample's height, the void's
     * as the world's bottom; {@code ignore} leaves out samples whose ground lies at the world's bottom or more than
     * {@code depth} under the median of the others, and wants at least {@code min_solid} of the core's samples solid.
     */
    public record VoidRule(boolean ignore, int depth, float minSolid) {
        public static final VoidRule DROP = new VoidRule(false, 24, 0.8f);

        public static final Codec<VoidRule> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.validate(m -> m.equals("drop") || m.equals("ignore") ? com.mojang.serialization.DataResult.success(m)
                        : com.mojang.serialization.DataResult.error(() -> "void mode must be drop or ignore: " + m))
                        .optionalFieldOf("mode", "drop").forGetter(v -> v.ignore ? "ignore" : "drop"),
                Codec.intRange(1, 256).optionalFieldOf("depth", DROP.depth).forGetter(VoidRule::depth),
                Codec.floatRange(0, 1).optionalFieldOf("min_solid", DROP.minSolid).forGetter(VoidRule::minSolid)
        ).apply(i, (mode, depth, minSolid) -> new VoidRule(mode.equals("ignore"), depth, minSolid)));
    }

    /**
     * How open the land must be at {@code fixed_y} ({@code "open"}; R-2a, the magma shrine on the Nether's lava sea): the
     * generator's block at the floor's height a fluid or air, and the {@code above} blocks over it air, on at least
     * {@code coreShare} of the core's samples and {@code outerShare} of the ring's. {@link #NONE} (above 0) asks nothing.
     */
    public record OpenRule(int above, float coreShare, float outerShare) {
        public static final OpenRule NONE = new OpenRule(0, 0f, 0f);

        public static final Codec<OpenRule> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 64).optionalFieldOf("above", 8).forGetter(OpenRule::above),
                Codec.floatRange(0, 1).optionalFieldOf("core_share", 0.8f).forGetter(OpenRule::coreShare),
                Codec.floatRange(0, 1).optionalFieldOf("outer_share", 0f).forGetter(OpenRule::outerShare)
        ).apply(i, OpenRule::new));

        /** Whether the rule asks anything. */
        public boolean on() {
            return above > 0;
        }
    }

    /**
     * High ground ({@code "high_ground"}): the core's median ground at most {@code maxBelow} under the median of the ring
     * round it, and a candidate's score lowered by {@code weight} per block it stands over the ring's median (higher
     * candidates first). {@link #NONE} asks nothing.
     */
    public record HighGround(int maxBelow, float weight) {
        public static final HighGround NONE = new HighGround(Integer.MAX_VALUE / 4, 0f);

        public static final Codec<HighGround> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(-64, 256).optionalFieldOf("max_below", 1).forGetter(HighGround::maxBelow),
                Codec.floatRange(0, 16).optionalFieldOf("weight", 1f).forGetter(HighGround::weight)
        ).apply(i, HighGround::new));

        public boolean on() {
            return maxBelow < NONE.maxBelow || weight > 0;
        }
    }

    public enum Water implements StringRepresentable {
        DRY("dry"), SHORE("shore"), SUBMERGED("submerged"), ANY("any");

        public static final Codec<Water> CODEC = StringRepresentable.fromEnum(Water::values);
        private final String name;

        Water(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        /** Whether a site with this share of its core samples under water is acceptable. */
        public boolean accepts(float share) {
            return switch (this) {
                case DRY -> share <= 0.1f;
                case SHORE -> share >= 0.25f && share <= 0.75f;
                case SUBMERGED -> share >= 0.9f;
                case ANY -> true;
            };
        }
    }

    public enum Level implements StringRepresentable {
        GROUND("ground"), SURFACE("surface");

        public static final Codec<Level> CODEC = StringRepresentable.fromEnum(Level::values);
        private final String name;

        Level(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final SiteRules DEFAULT = new SiteRules(24, 12, 24, 6, 5, 40, 14, 12, Water.DRY, Level.GROUND, 0.7f,
            -64, 320, Optional.empty(), VoidRule.DROP, OpenRule.NONE, HighGround.NONE);

    /** The open and high ground rules, read as one part of the codec (a codec group takes at most 16 fields). */
    private record Extras(OpenRule open, HighGround highGround) {}

    private static final com.mojang.serialization.MapCodec<Extras> EXTRAS = RecordCodecBuilder.mapCodec(i -> i.group(
            OpenRule.CODEC.optionalFieldOf("open", OpenRule.NONE).forGetter(Extras::open),
            HighGround.CODEC.optionalFieldOf("high_ground", HighGround.NONE).forGetter(Extras::highGround)
    ).apply(i, Extras::new));

    public static final Codec<SiteRules> CODEC = RecordCodecBuilder.<SiteRules>create(i -> i.group(
            Codec.intRange(0, 48).optionalFieldOf("search_radius", DEFAULT.searchRadius).forGetter(SiteRules::searchRadius),
            Codec.intRange(2, 32).optionalFieldOf("search_step", DEFAULT.searchStep).forGetter(SiteRules::searchStep),
            Codec.intRange(4, 64).optionalFieldOf("core_radius", DEFAULT.coreRadius).forGetter(SiteRules::coreRadius),
            Codec.intRange(2, 16).optionalFieldOf("sample_step", DEFAULT.sampleStep).forGetter(SiteRules::sampleStep),
            Codec.intRange(0, 64).optionalFieldOf("max_spread", DEFAULT.maxSpread).forGetter(SiteRules::maxSpread),
            Codec.intRange(0, 96).optionalFieldOf("outer_radius", DEFAULT.outerRadius).forGetter(SiteRules::outerRadius),
            Codec.intRange(0, 256).optionalFieldOf("max_outer_rise", DEFAULT.maxOuterRise).forGetter(SiteRules::maxOuterRise),
            Codec.intRange(0, 256).optionalFieldOf("max_outer_drop", DEFAULT.maxOuterDrop).forGetter(SiteRules::maxOuterDrop),
            Water.CODEC.optionalFieldOf("water", DEFAULT.water).forGetter(SiteRules::water),
            Level.CODEC.optionalFieldOf("level", DEFAULT.level).forGetter(SiteRules::level),
            Codec.floatRange(0, 1).optionalFieldOf("biome_share", DEFAULT.biomeShare).forGetter(SiteRules::biomeShare),
            Codec.INT.optionalFieldOf("min_y", DEFAULT.minY).forGetter(SiteRules::minY),
            Codec.INT.optionalFieldOf("max_y", DEFAULT.maxY).forGetter(SiteRules::maxY),
            Codec.INT.optionalFieldOf("fixed_y").forGetter(SiteRules::fixedY),
            VoidRule.CODEC.optionalFieldOf("void", VoidRule.DROP).forGetter(SiteRules::voids),
            EXTRAS.forGetter(r -> new Extras(r.open(), r.highGround()))
    ).apply(i, (sr, ss, cr, st, sp, or, ri, dr, wa, le, bs, mi, ma, fy, vo, ex) ->
            new SiteRules(sr, ss, cr, st, sp, or, ri, dr, wa, le, bs, mi, ma, fy, vo, ex.open(), ex.highGround()))).validate(SiteRules::check);

    /**
     * Refuses rules the search cannot rate: an outer ring (outer_radius over core_radius) too narrow to hold one sample
     * of its grid (every other sample step) would have no heights to take percentiles of.
     */
    static com.mojang.serialization.DataResult<SiteRules> check(SiteRules r) {
        if (r.open().on() && r.fixedY().isEmpty()) {
            return com.mojang.serialization.DataResult.error(() -> "site: open needs fixed_y (it reads the land at that height)");
        }
        if (r.outerRadius() > r.coreRadius() && SiteSearch.ring(r.sampleStep() * 2, r.coreRadius(), r.outerRadius()).isEmpty()) {
            return com.mojang.serialization.DataResult.error(() -> "site: outer_radius " + r.outerRadius() + " leaves no sample between core_radius "
                    + r.coreRadius() + " and it on a grid of " + r.sampleStep() * 2 + " (twice sample_step); widen it or set it to core_radius");
        }
        return com.mojang.serialization.DataResult.success(r);
    }

    /** The search step, rounded to a whole number of sample steps (candidates then share their samples). */
    public int alignedSearchStep() {
        return Math.max(sampleStep, Math.round(searchStep / (float) sampleStep) * sampleStep);
    }
}
