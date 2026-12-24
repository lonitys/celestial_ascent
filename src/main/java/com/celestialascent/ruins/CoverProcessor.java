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
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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
 * (snow layers, moss carpet, grass; kelp, seagrass or sea pickles under water) with chance {@code top_chance}; on the open
 * sides of full blocks it hangs {@code side} (vines, glow lichen: the face toward the block is switched on) with chance
 * {@code side_chance}. Tops are left out on blocks in {@code not_on} (default: what snow cannot lie on, ice) and, when
 * {@code only_on} is given, on everything else (grass only on dirt).
 *
 * <p>"Open" depends on {@code medium}: {@code air} (default) means template air there, or no template block and air in the
 * world; {@code water} means template water there, or no template block and water in the world (cover placed there is
 * waterlogged where it can be). Underwater pieces must use structure void, not air, where the sea should stay: template air
 * replaces the water and leaves a dry pocket.
 *
 * <p>Only positions inside the chunk being generated get cover, but their supporting block may lie in the next chunk (a
 * vine on a wall across a chunk border): the template's blocks one block around the chunk are looked at. The choice goes
 * by position, so it is the same for the same world and site, whatever order the chunks generate in.
 *
 * <pre>{"processor_type": "celestialascent:cover",
 *  "top": {"type": "minecraft:weighted_state_provider", "entries": [...]}, "top_chance": 0.4,
 *  "side": {"type": "minecraft:simple_state_provider", "state": {"Name": "minecraft:vine"}}, "side_chance": 0.1,
 *  "only_on": "#minecraft:dirt", "not_on": "#minecraft:snow_layer_cannot_survive_on", "max_y": 64, "medium": "air"}</pre>
 * ({@code max_y}: only template layers up to this height get cover; default all.)
 */
public final class CoverProcessor extends StructureProcessor {
    /** What cover grows in. */
    public enum Medium implements StringRepresentable {
        AIR("air"), WATER("water");

        public static final Codec<Medium> CODEC = StringRepresentable.fromEnum(Medium::values);
        private final String name;

        Medium(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        boolean holds(BlockState s) {
            return this == AIR ? s.isAir() : s.getFluidState().is(FluidTags.WATER) && s.getFluidState().isSource()
                    && (s.is(Blocks.WATER) || s.canBeReplaced());
        }
    }

    public static final MapCodec<CoverProcessor> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BlockStateProvider.CODEC.optionalFieldOf("top").forGetter(p -> p.top),
            Codec.floatRange(0, 1).optionalFieldOf("top_chance", 0f).forGetter(p -> p.topChance),
            BlockStateProvider.CODEC.optionalFieldOf("side").forGetter(p -> p.side),
            Codec.floatRange(0, 1).optionalFieldOf("side_chance", 0f).forGetter(p -> p.sideChance),
            RegistryCodecs.homogeneousList(Registries.BLOCK).optionalFieldOf("only_on").forGetter(p -> p.onlyOn),
            RegistryCodecs.homogeneousList(Registries.BLOCK).optionalFieldOf("not_on").forGetter(p -> p.notOn),
            Codec.INT.optionalFieldOf("max_y", 1024).forGetter(p -> p.maxY),
            Medium.CODEC.optionalFieldOf("medium", Medium.AIR).forGetter(p -> p.medium)
    ).apply(i, CoverProcessor::new));

    private static final long SALT_TOP = 0xC0_7E2L, SALT_SIDE = 0x51DE_C0L;

    private final Optional<BlockStateProvider> top, side;
    private final float topChance, sideChance;
    private final Optional<HolderSet<Block>> onlyOn, notOn;
    private final int maxY;
    private final Medium medium;

    public CoverProcessor(Optional<BlockStateProvider> top, float topChance, Optional<BlockStateProvider> side, float sideChance,
                          Optional<HolderSet<Block>> onlyOn, Optional<HolderSet<Block>> notOn, int maxY, Medium medium) {
        this.top = top;
        this.topChance = topChance;
        this.side = side;
        this.sideChance = sideChance;
        this.onlyOn = onlyOn;
        this.notOn = notOn;
        this.maxY = maxY;
        this.medium = medium;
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

    /** Cover as placed in the medium: waterlogged under water where the block can be. */
    private BlockState inMedium(BlockState s) {
        if (medium == Medium.WATER && s.hasProperty(BlockStateProperties.WATERLOGGED)) return s.setValue(BlockStateProperties.WATERLOGGED, true);
        return s;
    }

    @Override
    public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos offset, BlockPos pos, List<StructureBlockInfo> originals,
                                                       List<StructureBlockInfo> processed, StructurePlaceSettings settings) {
        if (top.isEmpty() && side.isEmpty()) return processed;
        BoundingBox box = settings.getBoundingBox();
        // Only the template blocks in the chunk and one block around it matter (the core has 25 000; a chunk sees a few).
        List<Integer> near = new ArrayList<>();
        Map<BlockPos, Integer> at = new HashMap<>();
        for (int k = 0; k < processed.size(); k++) {
            BlockPos p = processed.get(k).pos();
            if (box == null || (p.getX() >= box.minX() - 1 && p.getX() <= box.maxX() + 1 && p.getZ() >= box.minZ() - 1 && p.getZ() <= box.maxZ() + 1
                    && p.getY() >= box.minY() - 1 && p.getY() <= box.maxY() + 1)) {
                at.put(p, k);
                near.add(k);
            }
        }
        List<StructureBlockInfo> out = new ArrayList<>(processed);
        Map<BlockPos, BlockState> added = new java.util.LinkedHashMap<>();
        Rotation back = inverse(settings.getRotation());
        for (int k : near) { // in template order: the same order in every chunk
            StructureBlockInfo b = processed.get(k);
            BlockPos p = b.pos();
            if (p.getY() - offset.getY() > maxY || !fullBlock(b.state())) continue;
            if (top.isPresent() && topChance > 0 && (box == null || box.isInside(p))) {
                BlockPos up = p.above();
                RandomSource rnd = RandomSource.create(Mth.getSeed(up) ^ SALT_TOP);
                if (rnd.nextFloat() < topChance && open(level, at, out, up, box) && !added.containsKey(up)) {
                    BlockState cover = top.get().getState(rnd, up);
                    if (mayCover(b.state(), cover)) added.put(up, inMedium(cover));
                }
            }
            if (side.isPresent() && sideChance > 0) {
                // The cell beside the block must be in this chunk; the block itself may be across the border.
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockPos n = p.relative(d);
                    if (box != null && !box.isInside(n)) continue;
                    RandomSource rnd = RandomSource.create(Mth.getSeed(n) ^ SALT_SIDE ^ d.ordinal());
                    if (rnd.nextFloat() >= sideChance || !open(level, at, out, n, box)) continue;
                    BlockState cover = added.containsKey(n) ? added.get(n) : side.get().getState(rnd, n);
                    // The face toward the block: the block lies in direction -d from n.
                    BooleanProperty face = PipeBlock.PROPERTY_BY_DIRECTION.get(back.rotate(d.getOpposite()));
                    if (face == null || !cover.hasProperty(face)) continue;
                    added.put(n, inMedium(cover.setValue(face, true)));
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

    /** Whether a position (in the box) is free for cover: the medium there in the template, or no template block and the medium in the world. */
    private boolean open(ServerLevelAccessor level, Map<BlockPos, Integer> at, List<StructureBlockInfo> out, BlockPos p, BoundingBox box) {
        if (box != null && !box.isInside(p)) return false;
        Integer k = at.get(p);
        if (k != null) return medium.holds(out.get(k).state());
        return medium.holds(level.getBlockState(p));
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return Ruins.COVER.get();
    }
}
