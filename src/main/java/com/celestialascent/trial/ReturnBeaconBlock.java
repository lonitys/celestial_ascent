package com.celestialascent.trial;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Return Beacon at the arena's edge (B2b spec §3, decision D14): a dark stone foot and column with a crystal. Its
 * use (give up the trial: two uses; after a win: one) comes with the run's rules (TrialFlow.beacon).
 */
public class ReturnBeaconBlock extends Block {
    public static final MapCodec<ReturnBeaconBlock> CODEC = simpleCodec(ReturnBeaconBlock::new);
    /** The foot (3 pixels), the column, the crystal on top (models/block/return_beacon.json). */
    static final VoxelShape SHAPE = Shapes.or(Shapes.box(3 / 16.0, 0, 3 / 16.0, 13 / 16.0, 3 / 16.0, 13 / 16.0),
            Shapes.box(5 / 16.0, 3 / 16.0, 5 / 16.0, 11 / 16.0, 12 / 16.0, 11 / 16.0),
            Shapes.box(6 / 16.0, 12 / 16.0, 6 / 16.0, 10 / 16.0, 1, 10 / 16.0));

    public ReturnBeaconBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }
}
