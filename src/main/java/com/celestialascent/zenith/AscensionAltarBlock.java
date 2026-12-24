package com.celestialascent.zenith;

import com.celestialascent.ascendant.Ascendant;
import com.celestialascent.boss.ascension.AscensionAltar;
import com.celestialascent.core.station.StationBlock;
import com.celestialascent.core.station.StationType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * The Ascension Altar (B3a decision I): still the Ascendant armor's station, and the First Ascendant's summoning block. A
 * right-click with a Zenith Sigil in the main hand starts an ascent; sneak + right-click cycles his tier
 * (AscensionAltar.sneakCycle, before this); any other right-click opens the station's menu.
 */
public class AscensionAltarBlock extends StationBlock implements AscensionAltar.SummoningBlock {
    public AscensionAltarBlock(Properties props, Supplier<StationType> type) {
        super(props, type);
    }

    @Override
    public @Nullable ResourceLocation ascensionBoss(BlockState state) {
        return ZenithTerms.BOSS;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                              BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !stack.is(Ascendant.ZENITH_SIGIL.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide && player instanceof ServerPlayer sp) ZenithStart.start(sp, pos);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
