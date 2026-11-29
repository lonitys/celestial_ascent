package com.celestialascent.ruins;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * {@code celestialascent:cover}: weathering that adds blocks. On the open tops of full blocks it lays {@code top}
 * (snow layers, moss carpet, grass) with chance {@code top_chance}; on the open sides of full blocks it hangs
 * {@code side} (vines, glow lichen: the face toward the block is switched on) with chance {@code side_chance}. Tops are
 * left out on blocks in {@code not_on} (default: what snow cannot lie on, ice) and, when {@code only_on} is given, on
 * everything else (grass only on dirt). "Open" means template air there, or no template block and air in the world.
 * Only positions inside the chunk being generated are handled; the choice goes by position, so it is the same for the
 * same world and site.
 *
 * <pre>{"processor_type": "celestialascent:cover",
 *  "top": {"type": "minecraft:weighted_state_provider", "entries": [...]}, "top_chance": 0.4,
 *  "side": {"type": "minecraft:simple_state_provider", "state": {"Name": "minecraft:vine"}}, "side_chance": 0.1,
 *  "only_on": "#minecraft:dirt", "not_on": "#minecraft:snow_layer_cannot_survive_on", "max_y": 64}</pre>
 * ({@code max_y}: only template layers up to this height get cover; default all.)
 */
public final class CoverProcessor extends StructureProcessor {
    public static final MapCodec<CoverProcessor> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BlockStateProvider.CODEC.optionalFieldOf("top").forGetter(p -> p.top),
            Codec.floatRange(0, 1).optionalFieldOf("top_chance", 0f).forGetter(p -> p.topChance),
            BlockStateProvider.CODEC.optionalFieldOf("side").forGetter(p -> p.side),
            Codec.floatRange(0, 1).optionalFieldOf("side_chance", 0f).forGetter(p -> p.sideChance),
            RegistryCodecs.homogeneousList(Registries.BLOCK).optionalFieldOf("only_on").forGetter(p -> p.onlyOn),
            RegistryCodecs.homogeneousList(Registries.BLOCK).optionalFieldOf("not_on").forGetter(p -> p.notOn),
            Codec.INT.optionalFieldOf("max_y", 1024).forGetter(p -> p.maxY)
    ).apply(i, CoverProcessor::new));

    private static final long SALT_TOP = 0xC0_7E2L, SALT_SIDE = 0x51DE_C0L;

    private final Optional<BlockStateProvider> top, side;
    private final float topChance, sideChance;
    private final Optional<HolderSet<Block>> onlyOn, notOn;
    private final int maxY;

    public CoverProcessor(Optional<BlockStateProvider> top, float topChance, Optional<BlockStateProvider> side, float sideChance,
                          Optional<HolderSet<Block>> onlyOn, Optional<HolderSet<Block>> notOn, int maxY) {
        this.top = top;
        this.topChance = topChance;
        this.side = side;
        this.sideChance = sideChance;
        this.onlyOn = onlyOn;
        this.notOn = notOn;
        this.maxY = maxY;
    }

    static boolean fullBlock(BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty() && s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** The rotation that turns world directions back into the template's (states are rotated only when placed). */
    static Rotation inverse(Rotation r) {
        return switch (r) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> r;
        };
    }

    private boolean mayCover(BlockState under, BlockState cover) {
        if (onlyOn.isPresent() && !onlyOn.get().contains(under.getBlockHolder())) return false;
        if (notOn.isPresent()) return !notOn.get().contains(under.getBlockHolder());
        return !(cover.is(Blocks.SNOW) && under.is(BlockTags.SNOW_LAYER_CANNOT_SURVIVE_ON));
    }

    @Override
    public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos offset, BlockPos pos, List<StructureBlockInfo> originals,
                                                       List<StructureBlockInfo> processed, StructurePlaceSettings settings) {
        if (top.isEmpty() && side.isEmpty()) return processed;
        BoundingBox box = settings.getBoundingBox();
        Map<BlockPos, Integer> at = new HashMap<>(processed.size() * 2);
        for (int k = 0; k < processed.size(); k++) at.put(processed.get(k).pos(), k);
        List<StructureBlockInfo> out = new ArrayList<>(processed);
        Map<BlockPos, BlockState> added = new HashMap<>();
        Rotation back = inverse(settings.getRotation());
        for (StructureBlockInfo b : processed) {
            BlockPos p = b.pos();
            if (box != null && !box.isInside(p)) continue;
            if (p.getY() - offset.getY() > maxY || !fullBlock(b.state())) continue;
            if (top.isPresent() && topChance > 0) {
                BlockPos up = p.above();
                RandomSource rnd = RandomSource.create(Mth.getSeed(up) ^ SALT_TOP);
                if (rnd.nextFloat() < topChance && open(level, at, out, up, box) && !added.containsKey(up)) {
                    BlockState cover = top.get().getState(rnd, up);
                    if (mayCover(b.state(), cover)) added.put(up, cover);
                }
            }
            if (side.isPresent() && sideChance > 0) {
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockPos n = p.relative(d);
                    RandomSource rnd = RandomSource.create(Mth.getSeed(n) ^ SALT_SIDE ^ d.ordinal());
                    if (rnd.nextFloat() >= sideChance || !open(level, at, out, n, box)) continue;
                    BlockState cover = added.containsKey(n) ? added.get(n) : side.get().getState(rnd, n);
                    // The face toward the block: d seen from n is d.getOpposite()... the block lies in direction -d from n.
                    BooleanProperty face = PipeBlock.PROPERTY_BY_DIRECTION.get(back.rotate(d.getOpposite()));
                    if (face == null || !cover.hasProperty(face)) continue;
                    added.put(n, cover.setValue(face, true));
                }
            }
        }
        for (var e : added.entrySet()) {
            Integer k = at.get(e.getKey());
            StructureBlockInfo info = new StructureBlockInfo(e.getKey(), e.getValue(), null);
            if (k != null) out.set(k, info);
            else out.add(info);
        }
        return out;
    }

    /** Whether a position is free for cover: template air there, or no template block and air in the world (inside the box). */
    private static boolean open(ServerLevelAccessor level, Map<BlockPos, Integer> at, List<StructureBlockInfo> out, BlockPos p, BoundingBox box) {
        Integer k = at.get(p);
        if (k != null) return out.get(k).state().isAir();
        return (box == null || box.isInside(p)) && level.getBlockState(p).isAir();
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return Ruins.COVER.get();
    }
}
