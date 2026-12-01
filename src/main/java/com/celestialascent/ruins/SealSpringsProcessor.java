package com.celestialascent.ruins;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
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
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code celestialascent:seal_springs} (R-2a, the magma shrine): the Nether's lava springs (features placed after most
 * structures) pour from the ceiling and cliffs onto whatever lies below; over a ruin's fight floor that is a lava puddle in
 * the arena. Over every column of the piece's area widened by {@code margin} (inside the chunk being generated), from
 * {@code from} to {@code to} blocks above the piece's bottom, a lava source with air beside or under it (a spring: the
 * lava sea's top has air only above it) becomes {@code plug}, and lava already flowing there becomes air. The margin also
 * takes the falls beside an outer building or a causeway (the fix round: falls poured just outside them).
 *
 * <p>The piece's own blocks count as they will stand (the fix round's re-tour: a ring cut into an overhang opened the
 * lava closed in the rock above it, and two falls poured onto the fight floor; a plug set where the template puts air
 * stood in the fight ring): a source beside or over a block the template makes air is a spring too, and where the
 * template sets a block of its own (air included) nothing is plugged.
 *
 * <p>The springs must exist when the piece is placed: give the ruin a structure step after the fluid springs
 * ({@code "step": "top_layer_modification"}). The choice goes by position, so it is the same in any chunk order.
 *
 * <p>A piece is placed only in the chunks its box touches, so a ruin widens the box of every piece that seals with a
 * margin by that margin ({@link #widen}, R-2a second fix round): the margin's columns in a chunk the piece itself does
 * not reach were never sealed before.
 *
 * <pre>{"processor_type": "celestialascent:seal_springs", "plug": {...}, "from": 2, "to": 100, "margin": 0}</pre>
 */
public final class SealSpringsProcessor extends StructureProcessor {
    public static final MapCodec<SealSpringsProcessor> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("plug").forGetter(p -> p.plug),
            Codec.intRange(0, 384).optionalFieldOf("from", 2).forGetter(p -> p.from),
            Codec.intRange(1, 384).optionalFieldOf("to", 100).forGetter(p -> p.to),
            Codec.intRange(0, 32).optionalFieldOf("margin", 0).forGetter(p -> p.margin)
    ).apply(i, SealSpringsProcessor::new));

    private static final long SALT = 0x5EA1_5EA1L;
    private static final Direction[] OPEN_SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN};

    private final BlockStateProvider plug;
    private final int from, to, margin;

    public SealSpringsProcessor(BlockStateProvider plug, int from, int to, int margin) {
        this.plug = plug;
        this.from = from;
        this.to = to;
        this.margin = margin;
    }

    /** The widest seal_springs margin of a piece's processors (0: none, or not a single pool element). */
    public static int margin(StructurePiece p) {
        if (!(p instanceof PoolElementStructurePiece pe) || !(pe.getElement() instanceof SinglePoolElement se)) return 0;
        int m = 0;
        for (StructureProcessor proc : se.processors.value().list()) if (proc instanceof SealSpringsProcessor s) m = Math.max(m, s.margin);
        return m;
    }

    /**
     * Widens (x and z) the box of every piece that seals springs with a margin by that margin, so the piece is placed (and
     * seals) in every chunk its margin reaches. Placement goes by the piece's position, not its box: its blocks stay
     * where they are. Call it on a start's pieces before the start is made.
     */
    @SuppressWarnings("deprecation") // BoundingBox.encapsulate: the in-place widening is the point
    public static void widen(List<StructurePiece> pieces) {
        for (StructurePiece p : pieces) {
            int m = margin(p);
            if (m <= 0) continue;
            BoundingBox b = p.getBoundingBox();
            b.encapsulate(new BlockPos(b.minX() - m, b.minY(), b.minZ() - m));
            b.encapsulate(new BlockPos(b.maxX() + m, b.maxY(), b.maxZ() + m));
        }
    }

    /** Whether a lava source here would run out: air beside or under it. */
    static boolean spring(ServerLevelAccessor level, BlockPos p) {
        return spring(level, p, new Long2ObjectOpenHashMap<>());
    }

    /**
     * Whether a lava source here would run out once the piece stands: air beside or under it, where {@code piece} (its
     * blocks by position) has a block, the piece's block, else the world's.
     */
    static boolean spring(ServerLevelAccessor level, BlockPos p, Long2ObjectMap<BlockState> piece) {
        for (Direction d : OPEN_SIDES) {
            BlockPos q = p.relative(d);
            BlockState s = piece.get(q.asLong());
            if ((s != null ? s : level.getBlockState(q)).isAir()) return true;
        }
        return false;
    }

    @Override
    public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos offset, BlockPos pos, List<StructureBlockInfo> originals,
                                                       List<StructureBlockInfo> processed, StructurePlaceSettings settings) {
        BoundingBox box = settings.getBoundingBox();
        LongOpenHashSet columns = new LongOpenHashSet();
        if (margin == 0) {
            for (StructureBlockInfo b : processed) {
                int x = b.pos().getX(), z = b.pos().getZ();
                if (box == null || x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ()) columns.add(ChunkPos.asLong(x, z));
            }
        } else if (!processed.isEmpty()) {
            // the piece's area (its blocks' extent) widened by the margin, clipped to the chunk being generated
            int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
            for (StructureBlockInfo b : processed) {
                x0 = Math.min(x0, b.pos().getX());
                z0 = Math.min(z0, b.pos().getZ());
                x1 = Math.max(x1, b.pos().getX());
                z1 = Math.max(z1, b.pos().getZ());
            }
            for (int x = x0 - margin; x <= x1 + margin; x++) {
                for (int z = z0 - margin; z <= z1 + margin; z++) {
                    if (box == null || x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ()) columns.add(ChunkPos.asLong(x, z));
                }
            }
        }
        if (columns.isEmpty()) return processed;
        // the piece's blocks as they will stand (the last one at a position wins, as when they are placed)
        Long2ObjectMap<BlockState> piece = new Long2ObjectOpenHashMap<>(processed.size());
        for (StructureBlockInfo b : processed) piece.put(b.pos().asLong(), b.state());
        List<StructureBlockInfo> out = new ArrayList<>(processed);
        int y0 = offset.getY() + from, y1 = Math.min(level.getMaxBuildHeight() - 1, offset.getY() + to);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (long c : columns) {
            int x = ChunkPos.getX(c), z = ChunkPos.getZ(c);
            for (int y = y0; y <= y1; y++) {
                BlockState s = level.getBlockState(p.set(x, y, z));
                if (!s.getFluidState().is(FluidTags.LAVA) || piece.containsKey(p.asLong())) continue; // the template decides there
                BlockPos at = p.immutable();
                if (!s.getFluidState().isSource()) {
                    out.add(new StructureBlockInfo(at, Blocks.AIR.defaultBlockState(), null));
                } else if (spring(level, at, piece)) {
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
