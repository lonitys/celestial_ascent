package com.celestialascent.trial;

import com.celestialascent.core.FacingBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * The Trial Altar (B2b spec §3, decision G): it opens the Trial's menu (TrialAltarMenu); a run is keyed by its position
 * (one run per altar), and its players come back to it ({@link #standBeside}). No block entity.
 */
public class TrialAltarBlock extends FacingBlock {
    /** The base, the body and the top slab (models/block/trial_altar.json). */
    static final VoxelShape SHAPE = Shapes.or(Shapes.box(0, 0, 0, 1, 4 / 16.0, 1),
            Shapes.box(2 / 16.0, 4 / 16.0, 2 / 16.0, 14 / 16.0, 10 / 16.0, 14 / 16.0),
            Shapes.box(1 / 16.0, 10 / 16.0, 1 / 16.0, 15 / 16.0, 12 / 16.0, 15 / 16.0));

    public TrialAltarBlock(Properties props) {
        super(props, SHAPE);
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(TrialAltarBlock::new);
    }

    /** A right-click opens the Trial's menu at this altar (decision G). */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) TrialAltarMenu.open(sp, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * Where a player comes back to the altar at {@code altar} (a return, a respawn after a death in the trial): in front of
     * it, else to its right, its left or behind it, where two blocks are free (passable and dry: never into water or lava)
     * over something to stand on; else on top.
     */
    public static Vec3 standBeside(ServerLevel level, BlockPos altar) {
        BlockState s = level.getBlockState(altar);
        Direction front = s.hasProperty(FACING) ? s.getValue(FACING) : Direction.NORTH;
        for (Direction d : List.of(front, front.getClockWise(), front.getCounterClockWise(), front.getOpposite())) {
            BlockPos spot = altar.relative(d);
            if (free(level, spot) && free(level, spot.above()) && ground(level, spot.below())) return Vec3.atBottomCenterOf(spot);
        }
        return Vec3.atBottomCenterOf(altar.above());
    }

    /** Passable and without a fluid. */
    private static boolean free(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty();
    }

    /** Something to stand on (a fluid is not). */
    private static boolean ground(ServerLevel level, BlockPos p) {
        return !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }
}
