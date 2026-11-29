package com.celestialascent.ruins;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@code celestialascent:terrain_steps}, for paths with {@code terrain_matching} projection: where the path climbs one
 * block to a neighbouring path block, the lower block becomes a stair facing up the slope, so a path up a hillside reads
 * as steps. {@code stairs} maps each path block to its stair block; {@code layer} is the path's template layer
 * (default 0). Blocks with something on top in the template keep their shape.
 *
 * <pre>{"processor_type": "celestialascent:terrain_steps", "layer": 0,
 *  "stairs": {"minecraft:stone_bricks": "minecraft:stone_brick_stairs", "minecraft:cobblestone": "minecraft:cobblestone_stairs"}}</pre>
 */
public final class StepsProcessor extends StructureProcessor {
    public static final MapCodec<StepsProcessor> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.unboundedMap(BuiltInRegistries.BLOCK.byNameCodec(), BuiltInRegistries.BLOCK.byNameCodec()).fieldOf("stairs").forGetter(p -> p.stairs),
            Codec.intRange(0, 16).optionalFieldOf("layer", 0).forGetter(p -> p.layer)
    ).apply(i, StepsProcessor::new));

    private final Map<Block, Block> stairs;
    private final int layer;

    public StepsProcessor(Map<Block, Block> stairs, int layer) {
        this.stairs = stairs;
        this.layer = layer;
    }

    @Override
    public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos offset, BlockPos pos, List<StructureBlockInfo> originals,
                                                       List<StructureBlockInfo> processed, StructurePlaceSettings settings) {
        if (originals.size() != processed.size()) return processed; // another processor changed the list: positions unknown
        Long2IntOpenHashMap pathY = new Long2IntOpenHashMap();
        pathY.defaultReturnValue(Integer.MIN_VALUE);
        Long2IntOpenHashMap aboveFree = new Long2IntOpenHashMap(); // column -> 1 if the block over the path layer is air
        for (int k = 0; k < processed.size(); k++) {
            StructureBlockInfo o = originals.get(k), b = processed.get(k);
            long key = ChunkPos.asLong(b.pos().getX(), b.pos().getZ());
            if (o.pos().getY() == layer && !b.state().isAir()) pathY.put(key, b.pos().getY());
            if (o.pos().getY() == layer + 1 && !b.state().isAir()) aboveFree.put(key, 0);
        }
        List<StructureBlockInfo> out = new ArrayList<>(processed);
        var box = settings.getBoundingBox();
        net.minecraft.world.level.block.Rotation back = CoverProcessor.inverse(settings.getRotation());
        for (int k = 0; k < processed.size(); k++) {
            StructureBlockInfo o = originals.get(k), b = processed.get(k);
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
