package com.celestialascent.trial;

import com.celestialascent.boss.ascension.AscensionTier;
import com.celestialascent.boss.ascension.TrophyBlock;
import com.celestialascent.core.FacingBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A rush trophy (B2b decision F): the first win of a rush at a tier. B2a's stepped starstone pedestal (its textures) with
 * the rush's emblem on a medallion ({@link #RUSH}: one model each); its rim, its band and the medallion's bezel in the
 * tier's colour ({@link #TIER}, {@link #frameColor}: a block colour, client.TrialClient). Both travel with its item in the
 * block-state component; no block entity.
 */
public class RushTrophyBlock extends FacingBlock {
    public static final IntegerProperty TIER = IntegerProperty.create("tier", 1, AscensionTier.MAX);
    public static final EnumProperty<Rush> RUSH = EnumProperty.create("rush", Rush.class);
    /** Tier I's frame: the Fallen Stars' starstone (B2a's trophies start at II). */
    public static final int STARSTONE = 0x4A5E9E;
    /**
     * The pedestal and the medallion (models/block/rush_trophy_base.json): the base with its rim, the foot, the column, the
     * band and the cap (its top 8 pixels up), the medallion standing on it.
     */
    static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 2, 16), Block.box(2, 2, 2, 14, 3, 14), Block.box(3, 3, 3, 13, 6, 13),
            Block.box(2, 6, 2, 14, 8, 14), Block.box(3, 8, 7, 13, 16, 9));

    public RushTrophyBlock(Properties props) {
        super(props, SHAPE);
        registerDefaultState(defaultBlockState().setValue(TIER, 1).setValue(RUSH, Rush.TITANS));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(RushTrophyBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(TIER, RUSH);
    }

    /** The frame's colour (0xRRGGBB) of a tier: starstone at I, then the boss trophy's bronze, silver, gold, starlight. */
    public static int frameColor(int tier) {
        return Mth.clamp(tier, 1, AscensionTier.MAX) <= 1 ? STARSTONE : TrophyBlock.frameColor(tier);
    }

    /** Pick-block gives the trophy as it stands, its rush and its tier (as B2a's TrophyBlock). */
    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return TrialItems.rushTrophy(state.getValue(RUSH), AscensionTier.of(state.getValue(TIER)));
    }
}
