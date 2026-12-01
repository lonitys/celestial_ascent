package com.celestialascent.ruins;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code celestialascent:piers}, for {@code terrain_matching} paths that may cross water (the tide shrine's paths on a
 * shore). Vanilla's projection and {@code terrain_steps} put a path over water on the water's top, where it would lie on
 * nothing: this builds piers under it, down through the water to the bed. On land it does nothing (the path lies on the
 * ground already). Put it right after {@code terrain_steps} (it pairs blocks with their template positions by index, as
 * the steps do).
 *
 * <p>Only the path's layer ({@code layer}, default 0) is looked at, and only its blocks with water (any fluid) right
 * under them. The path's edge columns (a neighbour in the template layer has no path block) get {@code pillar} columns
 * every {@code spacing} blocks along the path, with arches between them ({@code deck} under the path, deeper toward each
 * pillar); the inner columns get one block of {@code deck}. A column finding no bed within {@code max_depth} gets only the
 * deck. The choice goes by template position and the column's own blocks, so it is the same in any chunk order; only
 * columns inside the chunk being generated are built.
 *
 * <p>A waterloggable path block (a step, a slab) placed where the world holds a water source is waterlogged (fix round:
 * with the tide's {@code ignore_waterlogging} it stood dry in the sea, an air pocket at the water's top).
 *
 * <pre>{"processor_type": "celestialascent:piers", "pillar": {...}, "deck": {...}, "max_depth": 24, "spacing": 4, "layer": 0}</pre>
 */
public final class PierProcessor extends StructureProcessor {
    public static final MapCodec<PierProcessor> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("pillar").forGetter(p -> p.pillar),
            BlockStateProvider.CODEC.fieldOf("deck").forGetter(p -> p.deck),
            Codec.intRange(1, 64).optionalFieldOf("max_depth", 24).forGetter(p -> p.maxDepth),
            Codec.intRange(2, 16).optionalFieldOf("spacing", 4).forGetter(p -> p.spacing),
            Codec.intRange(0, 16).optionalFieldOf("layer", 0).forGetter(p -> p.layer)
    ).apply(i, PierProcessor::new));

    private static final long SALT = 0x9E7_D0C4L;

    private final BlockStateProvider pillar, deck;
    private final int maxDepth, spacing, layer;

    public PierProcessor(BlockStateProvider pillar, BlockStateProvider deck, int maxDepth, int spacing, int layer) {
        this.pillar = pillar;
        this.deck = deck;
        this.maxDepth = maxDepth;
        this.spacing = spacing;
        this.layer = layer;
    }

    /** Whether the column goes on down through this world block: a fluid, or a plant in it (seagrass, kelp). */
    static boolean wet(BlockState s) {
        return !s.getFluidState().isEmpty() && !s.blocksMotion();
    }

    @Override
    public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos offset, BlockPos pos, List<StructureBlockInfo> originals,
                                                       List<StructureBlockInfo> processed, StructurePlaceSettings settings) {
        int n = originals.size();
        if (processed.size() < n) return processed; // an earlier processor removed blocks: no pairing (terrain_steps logs it)
        // The template layer's path cells (template x, z), to find the edges.
        LongOpenHashSet cells = new LongOpenHashSet();
        for (int k = 0; k < n; k++) {
            StructureBlockInfo o = originals.get(k);
            if (o.pos().getY() == layer && FoundationProcessor.supports(o.state())) cells.add(ChunkPos.asLong(o.pos().getX(), o.pos().getZ()));
        }
        BoundingBox box = settings.getBoundingBox();
        List<StructureBlockInfo> out = new ArrayList<>(processed);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int half = spacing / 2;
        for (int k = 0; k < n; k++) {
            StructureBlockInfo o = originals.get(k), b = processed.get(k);
            if (o.pos().getY() != layer) continue;
            BlockPos at = b.pos();
            if (box != null && !box.isInside(at)) continue;
            boolean holds = FoundationProcessor.supports(b.state()); // (a waterlogged step holds water: judged as placed)
            if (b.state().hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                    && level.getFluidState(at).is(net.minecraft.world.level.material.Fluids.WATER)) {
                b = new StructureBlockInfo(at, b.state().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true), b.nbt());
                out.set(k, b);
            }
            if (!holds) continue;
            p.set(at.getX(), at.getY() - 1, at.getZ());
            if (!wet(level.getBlockState(p))) continue; // on the ground: nothing to do
            int drop = 0;
            while (drop < maxDepth && p.getY() >= level.getMinBuildHeight() && (wet(level.getBlockState(p)) || level.getBlockState(p).isAir())) {
                drop++;
                p.move(0, -1, 0);
            }
            boolean grounded = drop < maxDepth && p.getY() >= level.getMinBuildHeight();
            int tx = o.pos().getX(), tz = o.pos().getZ();
            boolean edge = !cells.contains(ChunkPos.asLong(tx + 1, tz)) || !cells.contains(ChunkPos.asLong(tx - 1, tz))
                    || !cells.contains(ChunkPos.asLong(tx, tz + 1)) || !cells.contains(ChunkPos.asLong(tx, tz - 1));
            int depth;
            boolean isPillar = false;
            if (!grounded || !edge) {
                depth = 1;
            } else {
                int along = Math.floorMod(tx + tz, spacing), t = Math.min(along, spacing - along);
                if (t == 0) {
                    depth = drop;
                    isPillar = true;
                } else {
                    int kk = half - Math.min(t, half);
                    depth = Math.min(drop, 1 + (kk * kk + 1) / 2);
                }
            }
            for (int i = 1; i <= depth; i++) {
                BlockPos q = new BlockPos(at.getX(), at.getY() - i, at.getZ());
                RandomSource rnd = RandomSource.create(Mth.getSeed(q) ^ SALT);
                out.add(new StructureBlockInfo(q, (isPillar ? pillar : deck).getState(rnd, q), null));
            }
        }
        return out;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return Ruins.PIERS.get();
    }
}
