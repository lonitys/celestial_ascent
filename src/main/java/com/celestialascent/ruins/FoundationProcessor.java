package com.celestialascent.ruins;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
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
import java.util.Optional;

/**
 * {@code celestialascent:foundation}: a rigid piece never floats. Below each column of its bottom layer (the lowest
 * {@code layers} template layers) it builds down to the ground: {@code top} for the first {@code top_depth} blocks, then
 * {@code fill}, and {@code bottom} for the last {@code bottom_depth} blocks above the ground (rubble). Where the drop is
 * more than {@code solid_depth} it builds stilts instead of a wall: {@code pillar} columns every {@code stilt_spacing}
 * blocks (and at the edges), with arches between them along the grid lines ({@code arches}) and only the top layers
 * elsewhere. Nothing is built more than {@code max_depth} blocks down: a column that finds no ground within it (a ravine,
 * deep water, a lava sea) gets only its top layers, never a wall or a stilt that ends in mid-air.
 *
 * <p>Open space is air, fluid, replaceable plants and snow, leaves and logs: the column fills through water to the sea
 * floor and replaces a tree trunk it meets. It stops at anything else, including other pieces and block entities.
 * Only columns inside the chunk being generated are handled (the piece is placed chunk by chunk). The blocks are chosen
 * by position, so the result is the same for the same world and site.
 *
 * <pre>{"processor_type": "celestialascent:foundation",
 *  "top": {"type": "minecraft:simple_state_provider", "state": {"Name": "minecraft:stone_bricks"}}, "top_depth": 1,
 *  "fill": {...}, "bottom": {...}, "bottom_depth": 2, "pillar": {...},
 *  "max_depth": 40, "solid_depth": 6, "stilt_spacing": 4, "layers": 1, "arches": true}</pre>
 */
public final class FoundationProcessor extends StructureProcessor {
    public static final MapCodec<FoundationProcessor> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("top").forGetter(p -> p.top),
            Codec.intRange(0, 16).optionalFieldOf("top_depth", 1).forGetter(p -> p.topDepth),
            BlockStateProvider.CODEC.fieldOf("fill").forGetter(p -> p.fill),
            BlockStateProvider.CODEC.optionalFieldOf("bottom").forGetter(p -> p.bottom),
            Codec.intRange(0, 16).optionalFieldOf("bottom_depth", 2).forGetter(p -> p.bottomDepth),
            BlockStateProvider.CODEC.optionalFieldOf("pillar").forGetter(p -> p.pillar),
            Codec.intRange(1, 256).optionalFieldOf("max_depth", 40).forGetter(p -> p.maxDepth),
            Codec.intRange(0, 256).optionalFieldOf("solid_depth", 6).forGetter(p -> p.solidDepth),
            Codec.intRange(2, 32).optionalFieldOf("stilt_spacing", 4).forGetter(p -> p.stiltSpacing),
            Codec.intRange(1, 16).optionalFieldOf("layers", 1).forGetter(p -> p.layers),
            Codec.BOOL.optionalFieldOf("arches", true).forGetter(p -> p.arches)
    ).apply(i, FoundationProcessor::new));

    private static final long SALT = 0x5EED_F0DAL;

    private final BlockStateProvider top, fill;
    private final Optional<BlockStateProvider> bottom, pillar;
    private final int topDepth, bottomDepth, maxDepth, solidDepth, stiltSpacing, layers;
    private final boolean arches;

    public FoundationProcessor(BlockStateProvider top, int topDepth, BlockStateProvider fill, Optional<BlockStateProvider> bottom, int bottomDepth,
                               Optional<BlockStateProvider> pillar, int maxDepth, int solidDepth, int stiltSpacing, int layers, boolean arches) {
        this.top = top;
        this.topDepth = topDepth;
        this.fill = fill;
        this.bottom = bottom;
        this.bottomDepth = bottomDepth;
        this.pillar = pillar;
        this.maxDepth = maxDepth;
        this.solidDepth = solidDepth;
        this.stiltSpacing = stiltSpacing;
        this.layers = layers;
        this.arches = arches;
    }

    /** Whether a template block needs support from below: anything solid, not plants, fluids or air. */
    static boolean supports(BlockState s) {
        return !s.isAir() && s.blocksMotion() && s.getFluidState().isEmpty();
    }

    /** Whether the foundation may build into this world block (and keeps looking for ground below it). */
    static boolean open(BlockState s) {
        if (s.hasBlockEntity()) return false;
        return s.isAir() || !s.getFluidState().isEmpty() || s.canBeReplaced() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS);
    }

    /**
     * What goes at depth {@code i} (1 = right under the piece) of a column with a drop of {@code drop} blocks, or null
     * for nothing. {@code grounded}: the column reaches the ground (else it stops at max_depth). {@code kind}: 0 solid,
     * 1 stilt, 2 arch of depth {@code arch}, 3 open between stilts.
     */
    BlockStateProvider layer(int i, int drop, boolean grounded, int kind, int arch) {
        if (i <= topDepth) return top;
        switch (kind) {
            case 0, 1 -> {
                if (grounded && bottom.isPresent() && i > drop - bottomDepth) return bottom.get();
                return kind == 1 ? pillar.orElse(fill) : fill;
            }
            case 2 -> {
                return i <= arch ? fill : null;
            }
            default -> {
                return null;
            }
        }
    }

    /** Depth of an arch column {@code t} blocks from the nearest stilt along its grid line (half: half the spacing). */
    static int archDepth(int t, int half, int topDepth) {
        int k = half - t; // 0 mid-span, larger near a stilt
        return Math.max(topDepth, 1) + (k * k + 1) / 2;
    }

    @Override
    public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos offset, BlockPos pos, List<StructureBlockInfo> originals,
                                                       List<StructureBlockInfo> processed, StructurePlaceSettings settings) {
        BoundingBox box = settings.getBoundingBox();
        int bottomY = offset.getY();
        Long2IntOpenHashMap lowest = new Long2IntOpenHashMap();
        lowest.defaultReturnValue(Integer.MAX_VALUE);
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (StructureBlockInfo b : processed) {
            int ly = b.pos().getY() - bottomY;
            if (ly < 0 || ly >= layers || !supports(b.state())) continue;
            int x = b.pos().getX(), z = b.pos().getZ();
            minX = Math.min(minX, x);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxZ = Math.max(maxZ, z);
            if (box != null && (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ())) continue;
            long key = ChunkPos.asLong(x, z);
            if (b.pos().getY() < lowest.get(key)) lowest.put(key, b.pos().getY());
        }
        if (lowest.isEmpty()) return processed;
        List<StructureBlockInfo> out = new ArrayList<>(processed);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int s = stiltSpacing, half = s / 2;
        int fMinX = minX, fMinZ = minZ, fMaxX = maxX, fMaxZ = maxZ;
        for (var e : lowest.long2IntEntrySet()) {
            int x = ChunkPos.getX(e.getLongKey()), z = ChunkPos.getZ(e.getLongKey()), y0 = e.getIntValue();
            int drop = 0;
            p.set(x, y0 - 1, z);
            while (drop < maxDepth && p.getY() >= level.getMinBuildHeight() && open(level.getBlockState(p))) {
                drop++;
                p.move(0, -1, 0);
            }
            if (drop == 0) continue;
            boolean grounded = drop < maxDepth && p.getY() >= level.getMinBuildHeight();
            int kind = 0, arch = 0;
            if (drop > solidDepth) {
                int lx = x - fMinX, lz = z - fMinZ;
                boolean gx = lx % s == 0 || x == fMaxX, gz = lz % s == 0 || z == fMaxZ;
                if (gx && gz) {
                    kind = 1;
                } else if (arches && (gx || gz)) {
                    kind = 2;
                    int along = gx ? lz : lx, end = gx ? fMaxZ - fMinZ : fMaxX - fMinX;
                    int t = Math.min(along % s, s - along % s);
                    t = Math.min(t, Math.abs(end - along)); // the edge column is a stilt too
                    arch = archDepth(Math.min(t, half), half, topDepth);
                } else {
                    kind = 3;
                }
            }
            int depth = grounded ? drop : Math.min(drop, Math.max(1, topDepth)); // no ground: only the top layers
            for (int i = 1; i <= depth; i++) {
                BlockStateProvider provider = layer(i, drop, grounded, kind, arch);
                if (provider == null) break;
                BlockPos at = new BlockPos(x, y0 - i, z);
                RandomSource rnd = RandomSource.create(Mth.getSeed(at) ^ SALT);
                out.add(new StructureBlockInfo(at, provider.getState(rnd, at), null));
            }
        }
        return out;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return Ruins.FOUNDATION.get();
    }
}
