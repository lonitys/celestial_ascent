package com.celestialascent.ruins;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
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
 * {@code celestialascent:seal_springs} (R-2a, the magma shrine): the Nether's lava springs (features placed after most
 * structures) pour from the ceiling and cliffs onto whatever lies below; over a ruin's fight floor that is a lava puddle in
 * the arena. Over every column of the piece (inside the chunk being generated), from {@code from} to {@code to} blocks
 * above the piece's bottom, a lava source with air beside or under it (a spring: the lava sea's top has air only above
 * it) becomes {@code plug}, and lava already flowing there becomes air.
 *
 * <p>The springs must exist when the piece is placed: give the ruin a structure step after the fluid springs
 * ({@code "step": "top_layer_modification"}). The choice goes by position, so it is the same in any chunk order.
 *
 * <pre>{"processor_type": "celestialascent:seal_springs", "plug": {...}, "from": 2, "to": 100}</pre>
 */
public final class SealSpringsProcessor extends StructureProcessor {
    public static final MapCodec<SealSpringsProcessor> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("plug").forGetter(p -> p.plug),
            Codec.intRange(0, 384).optionalFieldOf("from", 2).forGetter(p -> p.from),
            Codec.intRange(1, 384).optionalFieldOf("to", 100).forGetter(p -> p.to)
    ).apply(i, SealSpringsProcessor::new));

    private static final long SALT = 0x5EA1_5EA1L;
    private static final Direction[] OPEN_SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN};

    private final BlockStateProvider plug;
    private final int from, to;

    public SealSpringsProcessor(BlockStateProvider plug, int from, int to) {
        this.plug = plug;
        this.from = from;
        this.to = to;
    }

    /** Whether a lava source here would run out: air beside or under it. */
    static boolean spring(ServerLevelAccessor level, BlockPos p) {
        for (Direction d : OPEN_SIDES) if (level.getBlockState(p.relative(d)).isAir()) return true;
        return false;
    }

    @Override
    public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos offset, BlockPos pos, List<StructureBlockInfo> originals,
                                                       List<StructureBlockInfo> processed, StructurePlaceSettings settings) {
        BoundingBox box = settings.getBoundingBox();
        LongOpenHashSet columns = new LongOpenHashSet();
        for (StructureBlockInfo b : processed) {
            int x = b.pos().getX(), z = b.pos().getZ();
            if (box == null || x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ()) columns.add(ChunkPos.asLong(x, z));
        }
        if (columns.isEmpty()) return processed;
        List<StructureBlockInfo> out = new ArrayList<>(processed);
        int y0 = offset.getY() + from, y1 = Math.min(level.getMaxBuildHeight() - 1, offset.getY() + to);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (long c : columns) {
            int x = ChunkPos.getX(c), z = ChunkPos.getZ(c);
            for (int y = y0; y <= y1; y++) {
                BlockState s = level.getBlockState(p.set(x, y, z));
                if (!s.getFluidState().is(FluidTags.LAVA)) continue;
                BlockPos at = p.immutable();
                if (!s.getFluidState().isSource()) {
                    out.add(new StructureBlockInfo(at, Blocks.AIR.defaultBlockState(), null));
                } else if (spring(level, at)) {
                    RandomSource rnd = RandomSource.create(Mth.getSeed(at) ^ SALT);
                    out.add(new StructureBlockInfo(at, plug.getState(rnd, at), null));
                }
            }
        }
        return out;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return Ruins.SEAL_SPRINGS.get();
    }
}
