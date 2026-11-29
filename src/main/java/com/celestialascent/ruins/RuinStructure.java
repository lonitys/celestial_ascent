package com.celestialascent.ruins;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

import java.util.Optional;

/**
 * A ruin complex ({@code "type": "celestialascent:ruin"}): a jigsaw structure around a rigid core (the start pool: the
 * boss's arena and its surroundings) that first looks for a fitting site ({@link SiteRules}, {@link SiteSearch}) within a
 * small radius of the chunk's middle, then centres the core there, whatever rotation the jigsaw draws.
 *
 * <p>Structure JSON fields (besides the usual biomes, step, spawn_overrides and terrain_adaptation):
 * <ul>
 *   <li>{@code start_pool}: the core's pool (variants of the same footprint, or footprints centred the same way);</li>
 *   <li>{@code size}: jigsaw depth (core 0, its paths 1, buildings 2, ...);</li>
 *   <li>{@code max_distance_from_center}: as in vanilla jigsaws; with the site search radius and the terrain adaptation
 *       margin (12) it must stay within 128 (the structure reference range);</li>
 *   <li>{@code ground_level} (default 0): the template layer of the core that lies at the site's ground height (the floor
 *       layer). Keep the floor as the template's bottom layer (0): beard terrain adaptation levels the land to the
 *       bottom layer plus one, so a floor higher up leaves a moat around the core;</li>
 *   <li>{@code site}: the site rules ({@link SiteRules}).</li>
 * </ul>
 */
public final class RuinStructure extends Structure {
    public static final MapCodec<RuinStructure> CODEC = RecordCodecBuilder.<RuinStructure>mapCodec(i -> i.group(
            settingsCodec(i),
            StructureTemplatePool.CODEC.fieldOf("start_pool").forGetter(s -> s.startPool),
            Codec.intRange(0, 20).fieldOf("size").forGetter(s -> s.size),
            Codec.intRange(1, 128).fieldOf("max_distance_from_center").forGetter(s -> s.maxDistance),
            Codec.intRange(0, 32).optionalFieldOf("ground_level", 0).forGetter(s -> s.groundLevel),
            SiteRules.CODEC.optionalFieldOf("site", SiteRules.DEFAULT).forGetter(s -> s.site)
    ).apply(i, RuinStructure::new)).validate(RuinStructure::verifyRange);

    private final Holder<StructureTemplatePool> startPool;
    private final int size, maxDistance, groundLevel;
    private final SiteRules site;

    public RuinStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool, int size, int maxDistance, int groundLevel,
                         SiteRules site) {
        super(settings);
        this.startPool = startPool;
        this.size = size;
        this.maxDistance = maxDistance;
        this.groundLevel = groundLevel;
        this.site = site;
    }

    private static DataResult<RuinStructure> verifyRange(RuinStructure s) {
        int margin = s.terrainAdaptation() == TerrainAdjustment.NONE ? 0 : 12;
        return s.maxDistance + s.site.searchRadius() + margin > 128
                ? DataResult.error(() -> "Ruin size (max_distance_from_center + site.search_radius + 12 for terrain adaptation) must not exceed 128")
                : DataResult.success(s);
    }

    public SiteRules site() {
        return site;
    }

    public int groundLevel() {
        return groundLevel;
    }

    public int size() {
        return size;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        ChunkPos c = ctx.chunkPos();
        Optional<SiteSearch.Site> found = SiteSearch.find(SiteSearch.terrain(ctx), site, c.getMiddleBlockX(), c.getMiddleBlockZ(), SiteSearch.STATS);
        return found.flatMap(s -> {
            long t0 = System.nanoTime();
            Optional<GenerationStub> stub = assemble(ctx, s.x(), s.z(), s.y());
            SiteSearch.STATS.assembleNanos.addAndGet(System.nanoTime() - t0);
            SiteSearch.STATS.assembled.incrementAndGet();
            return stub;
        });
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
                PoolAliasLookup.EMPTY, DimensionPadding.ZERO, LiquidSettings.APPLY_WATERLOGGING);
    }

    /**
     * The structure as it would generate with its core centred on (x, z) and its ground layer at {@code groundY}, with
     * no site check and no biome check (tests, the showcase, the place command). The start belongs to the chunk at
     * (x, z); its layout comes from the level's seed and that chunk, like natural generation.
     */
    public StructureStart startAt(ServerLevel level, Holder<Structure> self, int x, int z, int groundY) {
        var gen = level.getChunkSource().getGenerator();
        ChunkPos chunk = new ChunkPos(x >> 4, z >> 4);
        GenerationContext ctx = new GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(),
                level.getStructureManager(), level.getChunkSource().getGeneratorState().getLevelSeed(), chunk, level, b -> true);
        return assemble(ctx, x, z, groundY)
                .map(stub -> new StructureStart(self.value(), chunk, 0, stub.getPiecesBuilder().build()))
                .orElse(StructureStart.INVALID_START);
    }

    @Override
    public StructureType<?> type() {
        return Ruins.RUIN.get();
    }
}
