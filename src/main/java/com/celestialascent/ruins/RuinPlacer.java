package com.celestialascent.ruins;

import com.celestialascent.CelestialAscent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.DimensionPadding;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

import java.util.Optional;

/** Builds ruins or parts of them on demand: GameTests, the place command and the showcase. */
public final class RuinPlacer {
    private RuinPlacer() {}

    public static Optional<Holder.Reference<Structure>> structure(ServerLevel level, String id) {
        return level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .getHolder(ResourceKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)));
    }

    public static Optional<Holder.Reference<StructureTemplatePool>> pool(ServerLevel level, String id) {
        return level.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL)
                .getHolder(ResourceKey.create(Registries.TEMPLATE_POOL, ResourceLocation.fromNamespaceAndPath(CelestialAscent.MODID, id)));
    }

    /**
     * The jigsaw assembled from {@code pool} alone (rigid pieces need no terrain): its first piece's bottom layer at
     * {@code bottom}'s height, its origin corner at bottom's x and z, as part of {@code owner}. For example a vault, from
     * the hall pool, anywhere in the air.
     */
    public static StructureStart assemble(ServerLevel level, Holder<Structure> owner, Holder<StructureTemplatePool> pool, BlockPos bottom,
                                          int size, int maxDistance) {
        var gen = level.getChunkSource().getGenerator();
        ChunkPos chunk = new ChunkPos(bottom);
        Structure.GenerationContext ctx = new Structure.GenerationContext(level.registryAccess(), gen, gen.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), level.getChunkSource().getGeneratorState().getLevelSeed(),
                chunk, level, b -> true);
        return JigsawPlacement.addPieces(ctx, pool, Optional.empty(), size, bottom.above(), false, Optional.empty(), maxDistance,
                        PoolAliasLookup.EMPTY, DimensionPadding.ZERO, owner.value() instanceof RuinStructure r ? r.liquids() : LiquidSettings.APPLY_WATERLOGGING)
                .map(stub -> new StructureStart(owner.value(), chunk, 0, stub.getPiecesBuilder().build()))
                .orElse(StructureStart.INVALID_START);
    }

    /** Places a start into every chunk it covers, loading (generating) them; returns its box. */
    public static BoundingBox place(ServerLevel level, StructureStart start) {
        return place(level, start, chunks(start.getBoundingBox()));
    }

    /** The chunks a box covers, west to east, north to south. */
    public static java.util.List<ChunkPos> chunks(BoundingBox box) {
        java.util.List<ChunkPos> out = new java.util.ArrayList<>();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++)
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) out.add(new ChunkPos(cx, cz));
        return out;
    }

    /**
     * Places a start into the given chunks in that order (as world generation does, one chunk at a time). Every chunk is
     * loaded first, so the skirt judges a tree across a chunk border the same whichever chunk comes first (it never loads
     * a chunk itself).
     */
    public static BoundingBox place(ServerLevel level, StructureStart start, java.util.List<ChunkPos> order) {
        var gen = level.getChunkSource().getGenerator();
        for (ChunkPos cp : order) level.getChunk(cp.x, cp.z);
        for (ChunkPos cp : order) {
            BoundingBox chunkBox = new BoundingBox(cp.getMinBlockX(), level.getMinBuildHeight(), cp.getMinBlockZ(),
                    cp.getMaxBlockX(), level.getMaxBuildHeight() - 1, cp.getMaxBlockZ());
            start.placeInChunk(level, level.structureManager(), gen, level.getRandom(), chunkBox, cp);
        }
        return start.getBoundingBox();
    }
}
