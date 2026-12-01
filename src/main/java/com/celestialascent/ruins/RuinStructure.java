package com.celestialascent.ruins;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

/**
 * A ruin complex ({@code "type": "celestialascent:ruin"}): a jigsaw structure around a rigid core (the start pool: the
 * boss's arena and its surroundings) that first looks for a fitting site ({@link SiteRules}, {@link SiteSearch}) within a
 * small radius of the chunk's middle, then centres the core there, whatever rotation the jigsaw draws.
 *
 * <p>Structure JSON fields (besides the usual biomes, step, spawn_overrides and terrain_adaptation):
 * <ul>
 *   <li>{@code start_pool}: the core's pool (variants of the same footprint, or footprints centred the same way);</li>
 *   <li>{@code size}: jigsaw depth (core 0, its paths 1, buildings 2, ...);</li>
 *   <li>{@code max_distance_from_center}: as in vanilla jigsaws; with the site search radius and the terrain margin
 *       (12: the beard or the skirt) it must stay within 128 (the structure reference range);</li>
 *   <li>{@code ground_level} (default 0): the template layer of the core that lies at the site's ground height (the floor
 *       layer), also at {@code fixed_y}; the skirt's pad is that layer too. Layers under it are in the ground (a
 *       foundation), under the sky island or under the hall's floor. Keep it 0 on land unless the core needs a basement;
 *       sky islands and the Abyss hall need it above 0 (RUIN-GUIDE, "ground_level and fixed_y");</li>
 *   <li>{@code sky_island} (default false; R-2c): the core is an island hanging in the air at {@code fixed_y} with its own
 *       underside (the sanctums over the Fallen Stars): its bottom layer is not audited as floating ({@link RuinAudit}),
 *       and the GameTests place it at its {@code fixed_y}, not at the test world's ground;</li>
 *   <li>{@code site}: the site rules ({@link SiteRules});</li>
 *   <li>{@code skirt} (optional, {@link SkirtRules}): blends the land into the core and the outer buildings
 *       ({@link RuinSkirtPiece}). Use it with {@code "terrain_adaptation": "none"}: vanilla's beard falls off within
 *       about 4 blocks and leaves banks; the skirt slopes over its margin and keeps the local surface blocks.</li>
 *   <li>{@code avoid} (optional, {@link Avoid}; R-2a): other structure sets to keep away from, besides the one exclusion
 *       zone a structure set has (the storm shrine's names the frost shrine, so it keeps off villages here).</li>
 *   <li>{@code liquid_settings} (optional, as vanilla's jigsaw structures; R-2a): {@code apply_waterlogging} (default)
 *       waterlogs a waterloggable template block placed where the world has water; {@code ignore_waterlogging} does not.
 *       A ruin whose dry vault can lie in the sea needs the latter: a chest or a lantern placed where the sea was would
 *       pour water into the sealed rooms (the tide shrine's vault flooded so).</li>
 * </ul>
 *
 * <p>The start's pieces: the core first ({@link #core}), then the skirt (if any), then the paths, buildings and vault in
 * jigsaw order. Site search results are cached per chunk ({@link #site}): world generation, structure checks (maps,
 * /locate) and retrogen all ask for the same chunks, and a search costs up to a few hundred milliseconds.
 */
public final class RuinStructure extends Structure {
    /**
     * The terrain skirt's settings: margins (blocks) around the core and around the outer buildings (the wider, the gentler
     * a high rise blends; the largest counts toward the 128-block range), how far it may cut or fill, and the buildings that
     * get no shore ({@code no_shore}: regular expressions found in their template names; a pier or a tower standing in the
     * water by design). Every other building at the water's edge gets one ({@link RuinSkirtPiece#SHORE_BAND}).
     */
    public record SkirtRules(int margin, int buildingMargin, int maxCut, int maxFill, List<String> noShore) {
        public SkirtRules(int margin, int buildingMargin, int maxCut, int maxFill) {
            this(margin, buildingMargin, maxCut, maxFill, List.of());
        }

        public static final Codec<SkirtRules> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(2, 24).optionalFieldOf("margin", 12).forGetter(SkirtRules::margin),
                Codec.intRange(2, 24).optionalFieldOf("building_margin", 8).forGetter(SkirtRules::buildingMargin),
                Codec.intRange(0, 32).optionalFieldOf("max_cut", 16).forGetter(SkirtRules::maxCut),
                Codec.intRange(0, 32).optionalFieldOf("max_fill", 16).forGetter(SkirtRules::maxFill),
                Codec.STRING.listOf().optionalFieldOf("no_shore", List.of()).forGetter(SkirtRules::noShore)
        ).apply(i, SkirtRules::new));

        /** Whether a building (by its template name) gets a shore. */
        public boolean shore(String piece) {
            for (String p : noShore) if (java.util.regex.Pattern.compile(p).matcher(piece).find()) return false;
            return true;
        }
    }

    /**
     * Keep away from another structure set ({@code "avoid": [{"set": "minecraft:villages", "chunks": 8}]}): no start
     * where one of that set's random spread starts would lie within {@code chunks} chunks (Chebyshev, as vanilla's
     * exclusion zone) and the biome at that start's middle lets one of its structures stand there (a village cell in
     * the sea or on a peak does not count, unlike vanilla's zone, which takes every cell of the other grid).
     *
     * <p>With {@code "box_margin"} (blocks; the merge, for the ruined capital against end cities) the distance is
     * measured between the boxes instead: every start of that set whose potential chunk lies within {@code chunks}
     * chunks (only how far to look) is generated as vanilla would (its own biome and terrain checks), and the ruin keeps
     * off if that start's box comes within {@code box_margin} blocks of the ruin's assembled box (skirt included). The
     * start-chunk rule cannot do that: the capital and an end city are both large, and at 6 chunks an end city's box
     * still overlapped a capital's. Meant for vanilla sets: another ruin of that set is not generated (its own avoid
     * would assemble this one in turn).
     */
    public record Avoid(net.minecraft.resources.ResourceLocation set, int chunks, Optional<Integer> boxMargin) {
        public static final Codec<Avoid> CODEC = RecordCodecBuilder.create(i -> i.group(
                net.minecraft.resources.ResourceLocation.CODEC.fieldOf("set").forGetter(Avoid::set),
                Codec.intRange(1, 16).fieldOf("chunks").forGetter(Avoid::chunks),
                Codec.intRange(0, 64).optionalFieldOf("box_margin").forGetter(Avoid::boxMargin)
        ).apply(i, Avoid::new));

        public Avoid(net.minecraft.resources.ResourceLocation set, int chunks) {
            this(set, chunks, Optional.empty());
        }
    }

    /**
     * A part of the core that must stand on ground ({@code "solid_zones"}): a rectangle in the core's frame (x east, z
     * south of the core's middle, as the template is authored), turned with the core. Every site sample in it must find
     * ground no deeper than the void rule's depth under the site's height (the ruined capital's throne hall, which reaches
     * beyond the core's sampled radius).
     */
    public record Zone(int x0, int z0, int x1, int z1) {
        public static final Codec<Zone> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x0").forGetter(Zone::x0), Codec.INT.fieldOf("z0").forGetter(Zone::z0),
                Codec.INT.fieldOf("x1").forGetter(Zone::x1), Codec.INT.fieldOf("z1").forGetter(Zone::z1)
        ).apply(i, Zone::new));
    }

    public static final MapCodec<RuinStructure> CODEC = RecordCodecBuilder.<RuinStructure>mapCodec(i -> i.group(
            settingsCodec(i),
            StructureTemplatePool.CODEC.fieldOf("start_pool").forGetter(s -> s.startPool),
            Codec.intRange(0, 20).fieldOf("size").forGetter(s -> s.size),
            Codec.intRange(1, 128).fieldOf("max_distance_from_center").forGetter(s -> s.maxDistance),
            Codec.intRange(0, 32).optionalFieldOf("ground_level", 0).forGetter(s -> s.groundLevel),
            Codec.BOOL.optionalFieldOf("sky_island", false).forGetter(s -> s.skyIsland),
            SiteRules.CODEC.optionalFieldOf("site", SiteRules.DEFAULT).forGetter(s -> s.site),
            SkirtRules.CODEC.optionalFieldOf("skirt").forGetter(s -> s.skirt),
            Avoid.CODEC.listOf().optionalFieldOf("avoid", List.of()).forGetter(s -> s.avoid),
            LiquidSettings.CODEC.optionalFieldOf("liquid_settings", LiquidSettings.APPLY_WATERLOGGING).forGetter(s -> s.liquids),
            Zone.CODEC.listOf().optionalFieldOf("solid_zones", List.of()).forGetter(s -> s.solidZones)
    ).apply(i, RuinStructure::new)).validate(RuinStructure::verifyRange);

    private final Holder<StructureTemplatePool> startPool;
    private final int size, maxDistance, groundLevel;
    private final boolean skyIsland;
    private final SiteRules site;
    private final Optional<SkirtRules> skirt;
    private final List<Avoid> avoid;
    private final LiquidSettings liquids;
    private final List<Zone> solidZones;
    /** Site search results per generator (weak, by identity) and chunk: bounded, safe for world generation threads. */
    private final Cache<ChunkGenerator, Cache<Long, Found>> sites = CacheBuilder.newBuilder().weakKeys().build();
    /** Chunks per generator whose site search runs off the server thread now ({@link #prefetch}). */
    private final Cache<ChunkGenerator, java.util.Set<Long>> pending = CacheBuilder.newBuilder().weakKeys().build();

    /** At most this many site results are kept per generator (a few kilobytes; a world asks for far fewer per session). */
    static final int SITE_CACHE = 4096;

    public RuinStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool, int size, int maxDistance, int groundLevel,
                         SiteRules site, Optional<SkirtRules> skirt) {
        this(settings, startPool, size, maxDistance, groundLevel, false, site, skirt, List.of(), LiquidSettings.APPLY_WATERLOGGING, List.of());
    }

    /** R-2c's constructor (with {@code sky_island}). */
    public RuinStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool, int size, int maxDistance, int groundLevel,
                         boolean skyIsland, SiteRules site, Optional<SkirtRules> skirt) {
        this(settings, startPool, size, maxDistance, groundLevel, skyIsland, site, skirt, List.of(), LiquidSettings.APPLY_WATERLOGGING, List.of());
    }

    /** R-2a's constructor (with {@code avoid} and {@code liquid_settings}). */
    public RuinStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool, int size, int maxDistance, int groundLevel,
                         SiteRules site, Optional<SkirtRules> skirt, List<Avoid> avoid, LiquidSettings liquids) {
        this(settings, startPool, size, maxDistance, groundLevel, false, site, skirt, avoid, liquids, List.of());
    }

    /** R-2b's constructor (with {@code solid_zones}). */
    public RuinStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool, int size, int maxDistance, int groundLevel,
                         SiteRules site, Optional<SkirtRules> skirt, List<Zone> solidZones) {
        this(settings, startPool, size, maxDistance, groundLevel, false, site, skirt, List.of(), LiquidSettings.APPLY_WATERLOGGING, solidZones);
    }

    /** The canonical constructor, in the codec's order. */
    public RuinStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool, int size, int maxDistance, int groundLevel,
                         boolean skyIsland, SiteRules site, Optional<SkirtRules> skirt, List<Avoid> avoid, LiquidSettings liquids,
                         List<Zone> solidZones) {
        super(settings);
        this.avoid = avoid;
        this.liquids = liquids;
        this.solidZones = List.copyOf(solidZones);
        this.startPool = startPool;
        this.size = size;
        this.maxDistance = maxDistance;
        this.groundLevel = groundLevel;
        this.skyIsland = skyIsland;
        this.site = site;
        this.skirt = skirt;
    }

    private static DataResult<RuinStructure> verifyRange(RuinStructure s) {
        int margin = s.terrainAdaptation() == TerrainAdjustment.NONE ? 0 : 12;
        if (s.skirt.isPresent()) margin = Math.max(margin, Math.max(s.skirt.get().margin(), s.skirt.get().buildingMargin()));
        int m = margin;
        return s.maxDistance + s.site.searchRadius() + m > 128
                ? DataResult.error(() -> "Ruin size (max_distance_from_center + site.search_radius + " + m + " for the terrain margin) must not exceed 128")
                : DataResult.success(s);
    }

    public SiteRules site() {
        return site;
    }

    public Optional<SkirtRules> skirt() {
        return skirt;
    }

    public int groundLevel() {
        return groundLevel;
    }

    /** Whether the core is a sky island with its own underside ({@code sky_island}). */
    public boolean skyIsland() {
        return skyIsland;
    }

    /** How template blocks placed where the world has water are waterlogged ({@code liquid_settings}). */
    public LiquidSettings liquids() {
        return liquids;
    }

    public List<Zone> solidZones() {
        return solidZones;
    }

    /**
     * Whether every sample of the solid zones has ground under it for a core of this rotation at this site: on the site
     * rules' sample grid, ground over the world's bottom and at most the void rule's depth under the site's height.
     */
    public static boolean zonesSolid(SiteSearch.Terrain t, SiteRules r, List<Zone> zones, SiteSearch.Site s, Rotation rot) {
        int step = r.sampleStep(), depth = r.voids().depth();
        for (Zone z : zones) {
            for (int dx = z.x0(); dx <= z.x1(); dx = dx == z.x1() ? dx + 1 : Math.min(z.x1(), dx + step)) {
                for (int dz = z.z0(); dz <= z.z1(); dz = dz == z.z1() ? dz + 1 : Math.min(z.z1(), dz + step)) {
                    BlockPos o = StructureTemplateTransform.turn(dx, dz, rot);
                    int g = t.ground(s.x() + o.getX(), s.z() + o.getZ());
                    if (g <= t.bottom() || g < s.y() - depth) return false;
                }
            }
        }
        return true;
    }

    /** The search's extra test for this ruin in a chunk: its solid zones, turned as the core will be there. */
    public java.util.function.Predicate<SiteSearch.Site> zoneTest(SiteSearch.Terrain t, long seed, ChunkPos chunk) {
        if (solidZones.isEmpty()) return s -> true;
        Rotation rot = predictedRotation(seed, chunk);
        return s -> zonesSolid(t, site, solidZones, s, rot);
    }

    /** Offsets in the core's frame turned as {@code StructureTemplate.transform} turns a template position. */
    static final class StructureTemplateTransform {
        static BlockPos turn(int dx, int dz, Rotation rot) {
            return net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.transform(new BlockPos(dx, 0, dz),
                    net.minecraft.world.level.block.Mirror.NONE, rot, BlockPos.ZERO);
        }
    }

    public int size() {
        return size;
    }

    // ------------------------------------------------------------------ dimensions with a ceiling

    /**
     * What this ruin has that only works under an open sky (the Nether and the Abyss have a ceiling, and the surface
     * heightmap is their roof): a skirt, and terrain matching pieces (found by following the jigsaws from the start pool).
     * Empty if none. Logged as an error at server start for every ruin that can generate in such a dimension.
     */
    public List<String> ceilingProblems(net.minecraft.core.RegistryAccess access, net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates) {
        List<String> out = new ArrayList<>();
        if (skirt.isPresent()) out.add("a skirt");
        var pools = access.registryOrThrow(net.minecraft.core.registries.Registries.TEMPLATE_POOL);
        java.util.Set<Object> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<Holder<StructureTemplatePool>> queue = new java.util.ArrayDeque<>(List.of(startPool));
        while (!queue.isEmpty() && seen.size() < 256) {
            Holder<StructureTemplatePool> pool = queue.poll();
            if (!seen.add(pool.unwrapKey().map(Object.class::cast).orElse(pool))) continue;
            queue.add(pool.value().getFallback());
            for (StructurePoolElement e : new java.util.LinkedHashSet<>(pool.value().getShuffledTemplates(net.minecraft.util.RandomSource.create(0)))) {
                if (e.getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING) {
                    out.add("terrain matching " + e + " in " + pool.unwrapKey().map(k -> k.location().toString()).orElse("?"));
                }
                for (var jigsaw : e.getShuffledJigsawBlocks(templates, BlockPos.ZERO, Rotation.NONE, net.minecraft.util.RandomSource.create(0))) {
                    if (jigsaw.nbt() == null) continue;
                    var id = net.minecraft.resources.ResourceLocation.tryParse(jigsaw.nbt().getString("pool"));
                    if (id != null) pools.getHolder(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.TEMPLATE_POOL, id))
                            .ifPresent(queue::add);
                }
            }
        }
        return out;
    }

    /**
     * What makes this ruin's skirt useless in a dimension whose natural ground (its generator's default block) is
     * {@code ground}: the skirt cuts and copies only {@code #celestialascent:skirt_ground}, so on starstone (the Fallen
     * Stars) or abyssal stone it does nothing. Empty if fine. Logged as an error at server start for every ruin that can
     * generate in such a dimension ({@link Ruins}).
     */
    public List<String> groundProblems(net.minecraft.world.level.block.state.BlockState ground) {
        if (skirt.isEmpty() || ground.is(Ruins.SKIRT_GROUND)) return List.of();
        return List.of("a skirt on " + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(ground.getBlock())
                + ", which is not #celestialascent:skirt_ground (it would cut and copy nothing)");
    }

    // ------------------------------------------------------------------ sites

    private Cache<Long, Found> sitesFor(ChunkGenerator gen) {
        try {
            return sites.get(gen, () -> CacheBuilder.newBuilder().maximumSize(SITE_CACHE).build());
        } catch (ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * What a chunk's search found: its site, and whether a {@code box_margin} avoid set refuses a start there (the ruin
     * assembled at that site, its box against the set's starts: {@link #avoidsBox}). Both are worked out together in
     * {@link #found}, so a prefetch ({@link #prefetch}) does the costly part off the server thread too.
     */
    record Found(Optional<SiteSearch.Site> site, boolean boxRefused) {
        static final Found NONE = new Found(Optional.empty(), false);
    }

    /** The site for the context's chunk, searched once per chunk and generator (any thread). */
    public Optional<SiteSearch.Site> site(GenerationContext ctx) {
        return found(ctx).site();
    }

    /**
     * The chunk's site and box verdict, worked out once per chunk and generator (any thread; {@link #prefetch} runs it on
     * the background executor). The verdict assembles the ruin with a fresh context: the jigsaw draws from the context's
     * random, which the caller's own assembly must find untouched.
     */
    Found found(GenerationContext ctx) {
        ChunkPos c = ctx.chunkPos();
        try {
            return sitesFor(ctx.chunkGenerator()).get(c.toLong(),
                    () -> {
                        SiteSearch.Terrain t = SiteSearch.terrain(ctx);
                        Optional<SiteSearch.Site> s = SiteSearch.find(t, site, c.getMiddleBlockX(), c.getMiddleBlockZ(), SiteSearch.STATS,
                                zoneTest(t, ctx.seed(), c));
                        return new Found(s, s.isPresent() && avoidsByBox() && boxRefused(fresh(ctx), s.get()));
                    });
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        }
    }

    /** A context like {@code ctx} with its random as new (the jigsaw's draws start over). */
    static GenerationContext fresh(GenerationContext ctx) {
        return new GenerationContext(ctx.registryAccess(), ctx.chunkGenerator(), ctx.biomeSource(), ctx.randomState(), ctx.structureTemplateManager(),
                ctx.seed(), ctx.chunkPos(), ctx.heightAccessor(), ctx.validBiome());
    }

    /** Whether the ruin assembled at {@code s} (pieces and skirt) comes too near a {@code box_margin} avoid set's start. */
    private boolean boxRefused(GenerationContext ctx, SiteSearch.Site s) {
        var stub = assemble(ctx, s.x(), s.z(), s.y());
        if (stub.isEmpty()) return false;
        List<StructurePiece> pieces = pieces(ctx, stub.get());
        return !pieces.isEmpty() && avoidsBox(ctx, box(pieces));
    }

    /** Whether the site of a chunk is known already (its search is done), so asking for it costs nothing. */
    public boolean siteKnown(ChunkGenerator gen, ChunkPos chunk) {
        return sitesFor(gen).getIfPresent(chunk.toLong()) != null;
    }

    /**
     * Starts the site search for a chunk off the server thread (the background executor), unless it is known or already
     * running. Returns whether the site is known now. Callers on the server thread ask again later (a few ticks).
     */
    public boolean prefetch(ServerLevel level, ChunkPos chunk) {
        ChunkGenerator gen = level.getChunkSource().getGenerator();
        if (siteKnown(gen, chunk)) return true;
        java.util.Set<Long> running;
        try {
            running = pending.get(gen, java.util.concurrent.ConcurrentHashMap::newKeySet);
        } catch (ExecutionException e) {
            throw new IllegalStateException(e);
        }
        if (!running.add(chunk.toLong())) return false;
        GenerationContext ctx = new GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(),
                level.getStructureManager(), level.getChunkSource().getGeneratorState().getLevelSeed(), chunk, level, biomes()::contains);
        net.minecraft.Util.backgroundExecutor().execute(() -> {
            try {
                found(ctx);
            } catch (RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().error("Ruin site search failed at {}", chunk, e);
                sitesFor(gen).put(chunk.toLong(), Found.NONE);
            } finally {
                running.remove(chunk.toLong());
            }
        });
        return false;
    }

    /**
     * Whether a start in the context's chunk would come too near one of the {@link #avoid} sets' structures: one of their
     * random spread starts within the set's chunks, where the biome at that start's middle (at the generator's surface)
     * lets one of its structures stand. Costs a terrain sample per nearby cell of the other grid.
     */
    public boolean avoids(GenerationContext ctx) {
        if (avoid.isEmpty()) return false;
        var sets = ctx.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        ChunkPos at = ctx.chunkPos();
        for (Avoid a : avoid) {
            if (a.boxMargin().isPresent()) continue; // measured between the boxes, once the ruin is assembled (avoidsBox)
            var set = sets.get(a.set());
            if (set == null || !(set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement p)) continue;
            int sp = p.spacing();
            for (int gx = Math.floorDiv(at.x - a.chunks(), sp); gx <= Math.floorDiv(at.x + a.chunks(), sp); gx++) {
                for (int gz = Math.floorDiv(at.z - a.chunks(), sp); gz <= Math.floorDiv(at.z + a.chunks(), sp); gz++) {
                    ChunkPos c = p.getPotentialStructureChunk(ctx.seed(), gx * sp, gz * sp);
                    if (Math.max(Math.abs(c.x - at.x), Math.abs(c.z - at.z)) > a.chunks()) continue;
                    int mx = c.getMiddleBlockX(), mz = c.getMiddleBlockZ();
                    int y = ctx.chunkGenerator().getFirstOccupiedHeight(mx, mz, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,
                            ctx.heightAccessor(), ctx.randomState());
                    var biome = ctx.biomeSource().getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(mx), net.minecraft.core.QuartPos.fromBlock(y),
                            net.minecraft.core.QuartPos.fromBlock(mz), ctx.randomState().sampler());
                    if (set.structures().stream().anyMatch(e -> e.structure().value().biomes().contains(biome))) return true;
                }
            }
        }
        return false;
    }

    /** Whether one of the {@link #avoid} sets keeps its distance by box ({@code box_margin}). */
    public boolean avoidsByBox() {
        return avoid.stream().anyMatch(a -> a.boxMargin().isPresent());
    }

    /**
     * Whether a start of one of the {@code box_margin} avoid sets comes within its margin of {@code box} (the ruin's
     * assembled pieces): each of the set's starts whose potential chunk lies within {@code chunks} chunks of the context's
     * chunk, generated as vanilla generates it.
     */
    public boolean avoidsBox(GenerationContext ctx, BoundingBox box) {
        return avoidsBox(ctx, avoid, box);
    }

    /** {@link #avoidsBox(GenerationContext, BoundingBox)} for a given avoid list (tests). */
    public static boolean avoidsBox(GenerationContext ctx, List<Avoid> avoid, BoundingBox box) {
        var sets = ctx.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE_SET);
        ChunkPos at = ctx.chunkPos();
        for (Avoid a : avoid) {
            if (a.boxMargin().isEmpty()) continue;
            var set = sets.get(a.set());
            if (set == null || !(set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement p)) continue;
            BoundingBox near = box.inflatedBy(a.boxMargin().get());
            int sp = p.spacing();
            for (int gx = Math.floorDiv(at.x - a.chunks(), sp); gx <= Math.floorDiv(at.x + a.chunks(), sp); gx++) {
                for (int gz = Math.floorDiv(at.z - a.chunks(), sp); gz <= Math.floorDiv(at.z + a.chunks(), sp); gz++) {
                    ChunkPos c = p.getPotentialStructureChunk(ctx.seed(), gx * sp, gz * sp);
                    if (Math.max(Math.abs(c.x - at.x), Math.abs(c.z - at.z)) > a.chunks()) continue;
                    for (var e : set.structures()) {
                        Structure other = e.structure().value();
                        if (other instanceof RuinStructure) continue;
                        StructureStart s = other.generate(ctx.registryAccess(), ctx.chunkGenerator(), ctx.biomeSource(), ctx.randomState(),
                                ctx.structureTemplateManager(), ctx.seed(), c, 0, ctx.heightAccessor(), other.biomes()::contains);
                        if (s.isValid() && s.getBoundingBox().intersects(near)) return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Whether the ruin keeps off its {@link #avoid} sets at this site (the start-chunk rule, then, for a {@code box_margin}
     * set, the boxes: the ruin is assembled for that). For sitebench and the tests; world generation does the same in
     * {@link #findGenerationPoint}.
     */
    public boolean avoidsAt(GenerationContext ctx, SiteSearch.Site s) {
        if (avoids(ctx)) return true;
        if (!avoidsByBox()) return false;
        Found f = found(ctx);
        // the chunk's own site: its cached verdict (the one world generation uses); another site (sitebench with given
        // rules): worked out for that site
        return f.site().equals(Optional.of(s)) ? f.boxRefused() : boxRefused(fresh(ctx), s);
    }

    /** The box round every piece (the skirt's included). */
    static BoundingBox box(List<StructurePiece> pieces) {
        return BoundingBox.encapsulatingBoxes(pieces.stream().map(StructurePiece::getBoundingBox).toList()).orElseThrow();
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        if (!avoid.isEmpty() && site(ctx).isPresent() && avoids(ctx)) return Optional.empty();
        // the box verdict comes with the site (found: cached, prefetched off the server thread); the jigsaw stays lazy, so
        // a structure check (/locate, maps, the Star Compass) builds no pieces
        Found f = found(ctx);
        if (f.boxRefused()) return Optional.empty();
        return f.site().flatMap(s -> assemble(ctx, s.x(), s.z(), s.y()).map(stub -> new GenerationStub(stub.position(), b -> {
            for (StructurePiece piece : pieces(ctx, stub)) b.addPiece(piece);
        })));
    }

    /**
     * The jigsaw's pieces (built now: the jigsaw expands lazily, so this is where its cost is), timed into the stats, with
     * the skirt inserted right after the core.
     */
    private List<StructurePiece> pieces(GenerationContext ctx, GenerationStub stub) {
        long t0 = System.nanoTime();
        List<StructurePiece> pieces = new ArrayList<>(stub.getPiecesBuilder().build().pieces());
        SiteSearch.STATS.assembleNanos.addAndGet(System.nanoTime() - t0);
        SiteSearch.STATS.assembled.incrementAndGet();
        SealSpringsProcessor.widen(pieces); // placed in every chunk a spring seal's margin reaches (R-2a)
        if (skirt.isPresent() && !pieces.isEmpty()) {
            RuinSkirtPiece s = skirt(ctx, pieces, skirt.get(), groundLevel);
            if (s != null) pieces.add(1, s);
        }
        return pieces;
    }

    /**
     * The skirt over the core and every outer building ({@link #surfacePiece}), or null if no footprint could be read. The
     * core's pad is its {@code groundLevel} layer (the one at the site's height), a building's its bottom layer.
     */
    public static RuinSkirtPiece skirt(GenerationContext ctx, List<StructurePiece> pieces, SkirtRules rules, int groundLevel) {
        List<RuinSkirtPiece.Footprint> fps = new ArrayList<>();
        for (int k = 0; k < pieces.size(); k++) {
            if (!(pieces.get(k) instanceof PoolElementStructurePiece pe) || !surfacePiece(pe, k == 0)) continue;
            var f = RuinSkirtPiece.footprint(ctx.structureTemplateManager(), pe, k == 0 ? rules.margin() : rules.buildingMargin(), k == 0,
                    k == 0 ? groundLevel : 0);
            if (f != null && k != 0) f = f.withShore(rules.shore(RuinAudit.name(pe)));
            if (f != null) fps.add(f);
            else if (k == 0) return null;
        }
        return fps.isEmpty() ? null : new RuinSkirtPiece(fps, rules.maxCut(), rules.maxFill());
    }

    /**
     * Whether a piece stands on the surface: rigid, and the core or attached to a terrain matching piece (a path). Rigid
     * pieces hanging off other rigid pieces (a vault under its hall) are not. Works for any ruin: no names involved.
     */
    public static boolean surfacePiece(StructurePiece p, boolean core) {
        if (!(p instanceof PoolElementStructurePiece pe) || pe.getElement().getProjection() != StructureTemplatePool.Projection.RIGID) return false;
        return core || pe.getJunctions().stream().anyMatch(j -> j.getDestProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING);
    }

    /** The core of a ruin's start (its first piece), or null for an empty start. */
    public static PoolElementStructurePiece core(StructureStart start) {
        return start.getPieces().isEmpty() || !(start.getPieces().get(0) instanceof PoolElementStructurePiece pe) ? null : pe;
    }

    /** The skirt of a ruin's start, or null. */
    public static RuinSkirtPiece skirtOf(StructureStart start) {
        for (StructurePiece p : start.getPieces()) if (p instanceof RuinSkirtPiece s) return s;
        return null;
    }

    /** Where a map or compass should point for this start: the middle of its core (the arena), at the core's floor. */
    public static BlockPos target(StructureStart start) {
        PoolElementStructurePiece core = core(start);
        if (core == null) return start.getChunkPos().getMiddleBlockPosition(64);
        BoundingBox b = core.getBoundingBox();
        return new BlockPos(b.getCenter().getX(), b.minY(), b.getCenter().getZ());
    }

    /**
     * Builds the pieces with the core centred on (x, z) and its ground layer at height {@code groundY}.
     * JigsawPlacement rotates the start piece around its origin corner with the first draw of the context's random,
     * then draws the core variant: both are predicted here (same seeding as the context) to centre the core.
     */
    Optional<GenerationStub> assemble(GenerationContext ctx, int x, int z, int groundY) {
        WorldgenRandom predict = new WorldgenRandom(new LegacyRandomSource(0L));
        predict.setLargeFeatureSeed(ctx.seed(), ctx.chunkPos().x, ctx.chunkPos().z);
        Rotation rot = Rotation.getRandom(predict);
        StructurePoolElement core = startPool.value().getRandomTemplate(predict);
        BoundingBox bb = core.getBoundingBox(ctx.structureTemplateManager(), BlockPos.ZERO, rot);
        int mx = (bb.minX() + bb.maxX()) / 2, mz = (bb.minZ() + bb.maxZ()) / 2;
        // With no heightmap projection the piece's lowest layer ends up one below the start y: the template layer
        // ground_level then lies at groundY, replacing the top ground block.
        BlockPos start = new BlockPos(x - mx, groundY + 1 - groundLevel, z - mz);
        return JigsawPlacement.addPieces(ctx, startPool, Optional.empty(), size, start, false, Optional.empty(), maxDistance,
                PoolAliasLookup.EMPTY, DimensionPadding.ZERO, liquids);
    }

    /** The rotation the core gets in the context's chunk (the jigsaw's first draw), as {@link #assemble} predicts it. */
    public static Rotation predictedRotation(long seed, ChunkPos chunk) {
        WorldgenRandom predict = new WorldgenRandom(new LegacyRandomSource(0L));
        predict.setLargeFeatureSeed(seed, chunk.x, chunk.z);
        return Rotation.getRandom(predict);
    }

    /**
     * The structure as it would generate with its core centred on (x, z) and its ground layer at {@code groundY}, with
     * no site check and no biome check (tests, the showcase, the place command). The start belongs to the chunk at
     * (x, z); its layout comes from the level's seed and that chunk, like natural generation.
     */
    public StructureStart startAt(ServerLevel level, Holder<Structure> self, int x, int z, int groundY) {
        return startAt(level, self, x, z, groundY, level.getChunkSource().getGeneratorState().getLevelSeed());
    }

    /** As {@link #startAt(ServerLevel, Holder, int, int, int)}, its layout drawn as in a world of seed {@code seed} (tests). */
    public StructureStart startAt(ServerLevel level, Holder<Structure> self, int x, int z, int groundY, long seed) {
        var gen = level.getChunkSource().getGenerator();
        ChunkPos chunk = new ChunkPos(x >> 4, z >> 4);
        GenerationContext ctx = new GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(),
                level.getStructureManager(), seed, chunk, level, b -> true);
        return assemble(ctx, x, z, groundY)
                .map(stub -> new StructureStart(self.value(), chunk, 0, new PiecesContainer(pieces(ctx, stub))))
                .orElse(StructureStart.INVALID_START);
    }

    /**
     * The start as {@link #startAt} builds it, but for a given generation context (tests: a context whose generator has
     * the ground at a real ruin's height, so the vault has room under it).
     */
    public StructureStart startWith(GenerationContext ctx, Holder<Structure> self, int x, int z, int groundY) {
        return assemble(ctx, x, z, groundY)
                .map(stub -> new StructureStart(self.value(), ctx.chunkPos(), 0, new PiecesContainer(pieces(ctx, stub))))
                .orElse(StructureStart.INVALID_START);
    }

    @Override
    public StructureType<?> type() {
        return Ruins.RUIN.get();
    }
}
