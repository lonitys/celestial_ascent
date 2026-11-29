package com.celestialascent.ruins;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.GravityProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@code celestialascent:terrain_steps}, for paths with {@code terrain_matching} projection. Put it FIRST in the path's
 * processor list (before cover or anything else that adds blocks when it finalizes).
 *
 * <p>It does two things:
 * <ol>
 *   <li>It puts each column of the path on the real ground. Vanilla's terrain matching reads the world surface heightmap:
 *       in a live world (retrogen, /place, tests) that counts snow layers, plants and leaves, so a path would sit a block
 *       up on a snow layer; in world generation it reads the generation heightmap, which knows nothing of what the ruin's
 *       skirt ({@link RuinSkirtPiece}) cut or filled. This moves every column to the first free block above the ground
 *       (air, plants, snow layers, leaves and logs looked through; water counts as ground, as in vanilla).</li>
 *   <li>Where the path climbs one block to a neighbouring path block, the lower block becomes a stair facing up the
 *       slope, so a path up a hillside reads as steps. {@code stairs} maps each path block to its stair block;
 *       {@code layer} is the path's template layer (default 0). Blocks with something on top in the template keep their
 *       shape.</li>
 * </ol>
 *
 * <p>It pairs each block with its template position by list index, which holds while earlier processors only replace or
 * append blocks when they finalize. If one removed blocks it logs an error and leaves the path as it is.
 *
 * <pre>{"processor_type": "celestialascent:terrain_steps", "layer": 0,
 *  "stairs": {"minecraft:stone_bricks": "minecraft:stone_brick_stairs", "minecraft:cobblestone": "minecraft:cobblestone_stairs"}}</pre>
 */
public final class StepsProcessor extends StructureProcessor {
    public static final MapCodec<StepsProcessor> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.unboundedMap(BuiltInRegistries.BLOCK.byNameCodec(), BuiltInRegistries.BLOCK.byNameCodec()).fieldOf("stairs").forGetter(p -> p.stairs),
            Codec.intRange(0, 16).optionalFieldOf("layer", 0).forGetter(p -> p.layer)
    ).apply(i, StepsProcessor::new));

    private static final org.slf4j.Logger LOG = LogUtils.getLogger();
    private static boolean warned, warnedCeiling;

    private final Map<Block, Block> stairs;
    private final int layer;

    public StepsProcessor(Map<Block, Block> stairs, int layer) {
        this.stairs = stairs;
        this.layer = layer;
    }

    /** The first free block above the ground of a column: air, plants, snow layers, leaves and logs looked through. */
    static int groundHeight(ServerLevelAccessor level, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
        while (p.getY() > level.getMinBuildHeight() && RuinSkirtPiece.open(level.getBlockState(p))) p.move(0, -1, 0);
        return p.getY() + 1;
    }

    /** The height vanilla's gravity processor (terrain matching) put a column at. */
    static int gravityHeight(ServerLevelAccessor level, int x, int z) {
        return level.getHeight(level instanceof ServerLevel ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG, x, z);
    }

    @Override
    public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos offset, BlockPos pos, List<StructureBlockInfo> originals,
                                                       List<StructureBlockInfo> processed, StructurePlaceSettings settings) {
        int n = originals.size();
        if (level.dimensionType().hasCeiling()) {
            // The surface heightmap is the roof there: no real ground to put the path on. Ruins under a ceiling use rigid
            // causeways and stairs (RUIN-GUIDE); RuinStructure logs a ruin with terrain matching pieces there at server start.
            if (!warnedCeiling) {
                warnedCeiling = true;
                LOG.error("celestialascent:terrain_steps in a dimension with a ceiling does nothing: use rigid paths there");
            }
            return processed;
        }
        if (processed.size() < n) {
            if (!warned) {
                warned = true;
                LOG.error("celestialascent:terrain_steps must come before processors that remove blocks when they finalize; this path keeps its shape");
            }
            return processed;
        }
        List<StructureBlockInfo> out = new ArrayList<>(processed);
        var box = settings.getBoundingBox();
        // 1. Each column onto the real ground (only terrain matching pieces were projected).
        boolean projected = settings.getProcessors().stream().anyMatch(p -> p instanceof GravityProcessor);
        if (projected) {
            Long2IntOpenHashMap shift = new Long2IntOpenHashMap();
            for (int k = 0; k < n; k++) {
                BlockPos b = out.get(k).pos();
                if (box != null && (b.getX() < box.minX() || b.getX() > box.maxX() || b.getZ() < box.minZ() || b.getZ() > box.maxZ())) continue;
                long key = ChunkPos.asLong(b.getX(), b.getZ());
                int d = shift.containsKey(key) ? shift.get(key) : groundHeight(level, b.getX(), b.getZ()) - gravityHeight(level, b.getX(), b.getZ());
                shift.put(key, d);
                if (d != 0) out.set(k, new StructureBlockInfo(b.above(d), out.get(k).state(), out.get(k).nbt()));
            }
        }
        // 2. Climbs become steps. Only columns inside the box count: a neighbour in another chunk may or may not have its
        //    skirt yet, and the result must not depend on the order chunks generate in (no step across a chunk border).
        Long2IntOpenHashMap pathY = new Long2IntOpenHashMap();
        pathY.defaultReturnValue(Integer.MIN_VALUE);
        Long2IntOpenHashMap aboveFree = new Long2IntOpenHashMap(); // column -> 0 if the block over the path layer is not air
        for (int k = 0; k < n; k++) {
            StructureBlockInfo o = originals.get(k), b = out.get(k);
            if (box != null && (b.pos().getX() < box.minX() || b.pos().getX() > box.maxX() || b.pos().getZ() < box.minZ() || b.pos().getZ() > box.maxZ())) continue;
            long key = ChunkPos.asLong(b.pos().getX(), b.pos().getZ());
            if (o.pos().getY() == layer && !b.state().isAir()) pathY.put(key, b.pos().getY());
            if (o.pos().getY() == layer + 1 && !b.state().isAir()) aboveFree.put(key, 0);
        }
        net.minecraft.world.level.block.Rotation back = CoverProcessor.inverse(settings.getRotation());
        for (int k = 0; k < n; k++) {
            StructureBlockInfo o = originals.get(k), b = out.get(k);
            if (o.pos().getY() != layer) continue;
            Block stair = stairs.get(b.state().getBlock());
            if (stair == null || (box != null && !box.isInside(b.pos()))) continue;
            long key = ChunkPos.asLong(b.pos().getX(), b.pos().getZ());
            if (aboveFree.getOrDefault(key, 1) == 0) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int ny = pathY.get(ChunkPos.asLong(b.pos().getX() + d.getStepX(), b.pos().getZ() + d.getStepZ()));
                if (ny != b.pos().getY() + 1) continue;
                BlockState s = stair.defaultBlockState();
                if (!s.hasProperty(StairBlock.FACING)) break;
                s = s.setValue(StairBlock.FACING, back.rotate(d)).setValue(StairBlock.HALF, Half.BOTTOM);
                out.set(k, new StructureBlockInfo(b.pos(), s, null));
                break;
            }
        }
        return out;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return Ruins.STEPS.get();
    }
}
