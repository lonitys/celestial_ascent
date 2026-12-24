package com.celestialascent.boss.ascension;

import com.celestialascent.core.FacingBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * An Ascension trophy (B2a spec §2): a stepped starstone pedestal with the boss in miniature on its cap
 * (client.TrophyRenderer), its rim and the band under its cap in the tier's colour ({@link #TIER}, {@link #frameColor}:
 * a block colour, client.AscensionClient). Its boss is in its block entity; both travel with the item.
 */
public class TrophyBlock extends FacingBlock implements EntityBlock {
    /** The tier the trophy was won at: 2 to 5. */
    public static final IntegerProperty TIER = IntegerProperty.create("tier", 2, AscensionTier.MAX);
    /**
     * The pedestal, roughly (the block model, models/block/ascension_trophy.json): the base with its rim, 2 pixels; the
     * column on its foot; the cap with its band, its top 10 pixels up (client.TrophyRenderer#CAP_TOP).
     */
    static final VoxelShape SHAPE = Shapes.or(Shapes.box(0, 0, 0, 1, 2 / 16.0, 1),
            Shapes.box(3 / 16.0, 2 / 16.0, 3 / 16.0, 13 / 16.0, 8 / 16.0, 13 / 16.0),
            Shapes.box(2 / 16.0, 8 / 16.0, 2 / 16.0, 14 / 16.0, 10 / 16.0, 14 / 16.0));

    public TrophyBlock(Properties props) {
        super(props, SHAPE);
        registerDefaultState(defaultBlockState().setValue(TIER, 2));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(TrophyBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(TIER);
    }

    /** Facing the player who places it, at the item's tier. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        int tier = ctx.getItemInHand().getOrDefault(AscensionItems.TIER.get(), 2);
        return super.getStateForPlacement(ctx).setValue(TIER, Mth.clamp(tier, 2, AscensionTier.MAX));
    }

    /**
     * Pick-block gives the trophy as it stands, its boss and its tier (the client's copy has the boss: the update tag);
     * a trophy without a boss, or without its block entity, gives the plain trophy.
     */
    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof TrophyBlockEntity be && be.boss() != null)
            return AscensionItems.trophy(be.boss(), AscensionTier.of(state.getValue(TIER)));
        return super.getCloneItemStack(level, pos, state);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TrophyBlockEntity(pos, state);
    }

    /** The frame's colour (0xRRGGBB) of a tier: bronze II, silver III, gold IV, starlight V. */
    public static int frameColor(int tier) {
        return switch (Mth.clamp(tier, 2, AscensionTier.MAX)) {
            case 2 -> 0xCD7F32;
            case 3 -> 0xC9D1D9;
            case 4 -> 0xF2C53D;
            default -> 0xBDE6FF;
        };
    }
}
